package net.felix.utilities.Overall.stats;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.itemviewer.data.ItemCatalog;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

/**
 * Own CactusClicker statistics screen using the flat dark UI kit.
 */
public final class CcStatisticsScreen extends Screen {

	private static final long REFRESH_INTERVAL_MS = 1000L;
	private static final int ICON_SIZE = 16;
	private static final int CARD_ICON_SIZE = StatisticsLayout.CARD_ICON_SIZE;
	private static final int CARD_PADDING_X = StatisticsLayout.CARD_PADDING_X;
	private static final int CARD_PADDING_Y = 5;
	private static final int ERROR_BG = 0xFF28191C;
	private static final int CONFIRM_MODAL_W = 280;
	private static final int CONFIRM_MODAL_H = 92;

	private static String lastSelectedCategoryId = "overview";

	private final Screen parent;
	private final StatCategoryRegistry registry;
	private final UiScrollArea sidebarScroll = new UiScrollArea();
	private final UiScrollArea contentScroll = new UiScrollArea();
	private final Map<StatIcon, ItemStack> iconCache = new EnumMap<>(StatIcon.class);
	private final Map<String, ItemStack> itemIconCache = new HashMap<>();

	private UiSearchField searchField;
	private UiButton vanillaStatsButton;
	private UiButton resetSeasonButton;
	private UiButton backButton;
	private UiButton confirmResetYesButton;
	private UiButton confirmResetNoButton;
	private boolean confirmResetOpen;

	private List<StatisticsLayout.ResolvedCategory> categories = List.of();
	private List<StatisticsLayout.ResolvedSection> visibleSections = List.of();
	private StatisticsLayout.ContentPlan contentPlan = new StatisticsLayout.ContentPlan(List.of(), List.of(), 0);
	private String selectedCategoryId;
	private String searchQuery = "";
	private long lastRefreshMs;

	public CcStatisticsScreen(Screen parent) {
		this(parent, StatCategoryRegistry.defaults());
	}

	public CcStatisticsScreen(Screen parent, StatCategoryRegistry registry) {
		super(Component.literal("CCLive Statistiken"));
		this.parent = parent;
		this.registry = Objects.requireNonNull(registry, "registry");
		this.selectedCategoryId = lastSelectedCategoryId;
	}

	public static boolean isEnabled() {
		return CCLiveUtilitiesConfig.isModRuntimeEnabled()
				&& CCLiveUtilitiesConfig.HANDLER.instance().statisticsTabEnabled;
	}

	public static boolean shouldReplaceVanillaPauseButton() {
		return isEnabled() && CCLiveUtilitiesConfig.HANDLER.instance().ccStatisticsReplaceVanilla;
	}

	@Override
	protected void init() {
		super.init();
		clearWidgets();

		if (searchField == null) {
			searchField = new UiSearchField(this.font, 0, 0, 100, StatisticsLayout.SEARCH_HEIGHT,
					Component.literal("Suche"));
			searchField.setPlaceholder("Statistiken durchsuchen...");
			searchField.setValue(searchQuery);
			searchField.setResponder(value -> {
				String next = value == null ? "" : value;
				if (!next.equals(searchQuery)) {
					searchQuery = next;
					contentScroll.setScrollOffset(0);
					rebuildVisibleContent();
				}
			});
		}
		addRenderableWidget(searchField);

		vanillaStatsButton = new UiButton(0, 0, 136, UiTheme.BUTTON_HEIGHT,
				Component.literal("Minecraft-Statistiken"), UiButton.Variant.NORMAL, this::openVanillaStats);
		resetSeasonButton = new UiButton(0, 0, 184, UiTheme.BUTTON_HEIGHT,
				Component.literal("Saison-Statistiken zurücksetzen"), UiButton.Variant.NORMAL, this::openConfirmReset);
		backButton = new UiButton(0, 0, 84, UiTheme.BUTTON_HEIGHT,
				Component.literal("Zurück"), UiButton.Variant.PRIMARY, this::onClose);
		addRenderableWidget(vanillaStatsButton);
		addRenderableWidget(resetSeasonButton);
		addRenderableWidget(backButton);

		confirmResetYesButton = new UiButton(0, 0, 104, UiTheme.BUTTON_HEIGHT,
				Component.literal("Zurücksetzen"), UiButton.Variant.DANGER, this::performSeasonReset);
		confirmResetNoButton = new UiButton(0, 0, 104, UiTheme.BUTTON_HEIGHT,
				Component.literal("Abbrechen"), UiButton.Variant.NORMAL, this::closeConfirmReset);

		refreshData();
		layoutChrome();
		rebuildVisibleContent();
	}

	@Override
	public void tick() {
		super.tick();
		long now = System.currentTimeMillis();
		if (now - lastRefreshMs >= REFRESH_INTERVAL_MS) {
			refreshData();
			rebuildVisibleContent();
		}
	}

	private void refreshData() {
		lastRefreshMs = System.currentTimeMillis();
		categories = StatisticsLayout.resolveAll(registry.buildAll());
		if (categories.isEmpty()) {
			selectedCategoryId = null;
		} else if (categories.stream().noneMatch(c -> Objects.equals(c.id(), selectedCategoryId))) {
			selectedCategoryId = categories.get(0).id();
		}
		if (selectedCategoryId != null) {
			lastSelectedCategoryId = selectedCategoryId;
		}
	}

	private void rebuildVisibleContent() {
		visibleSections = StatisticsLayout.visibleSections(categories, selectedCategoryId, searchQuery);
		contentScroll.setViewHeight(bodyHeight());
		contentPlan = StatisticsLayout.planContent(visibleSections, rightContentWidth(), this::cardTextWidth);
		contentScroll.setContentHeight(contentPlan.totalHeight());
	}

	private void layoutChrome() {
		int px = panelX();
		int py = panelY();
		int pw = panelWidth();
		int ph = panelHeight();
		int cx = px + UiTheme.PADDING;
		int cw = Math.max(1, pw - UiTheme.PADDING * 2);

		int searchY = py + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
		searchField.setX(cx);
		searchField.setY(searchY);
		searchField.setWidth(cw);
		searchField.setHeight(StatisticsLayout.SEARCH_HEIGHT);

		int bottomY = py + ph - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
		int backW = Math.min(84, Math.max(54, cw / 5));
		int remaining = Math.max(80, cw - backW - UiTheme.GAP * 2);
		int vanillaW = Math.min(136, Math.max(60, (remaining * 2) / 5));
		int resetW = Math.min(184, Math.max(60, remaining - vanillaW));

		vanillaStatsButton.setX(cx);
		vanillaStatsButton.setY(bottomY);
		vanillaStatsButton.setWidth(vanillaW);
		vanillaStatsButton.setHeight(UiTheme.BUTTON_HEIGHT);
		vanillaStatsButton.active = !confirmResetOpen && this.minecraft != null && this.minecraft.player != null;

		resetSeasonButton.setX(cx + vanillaW + UiTheme.GAP);
		resetSeasonButton.setY(bottomY);
		resetSeasonButton.setWidth(resetW);
		resetSeasonButton.setHeight(UiTheme.BUTTON_HEIGHT);
		resetSeasonButton.active = !confirmResetOpen;

		backButton.setX(px + pw - UiTheme.PADDING - backW);
		backButton.setY(bottomY);
		backButton.setWidth(backW);
		backButton.setHeight(UiTheme.BUTTON_HEIGHT);
		backButton.active = !confirmResetOpen;

		searchField.active = !confirmResetOpen;

		int modalW = Math.min(CONFIRM_MODAL_W, Math.max(180, pw - UiTheme.PADDING * 2));
		int modalX = px + (pw - modalW) / 2;
		int modalY = py + (ph - CONFIRM_MODAL_H) / 2;
		int modalBtnW = Math.max(70, (modalW - UiTheme.PADDING * 2 - UiTheme.GAP) / 2);
		int modalBtnY = modalY + CONFIRM_MODAL_H - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
		confirmResetYesButton.setX(modalX + UiTheme.PADDING);
		confirmResetYesButton.setY(modalBtnY);
		confirmResetYesButton.setWidth(modalBtnW);
		confirmResetYesButton.setHeight(UiTheme.BUTTON_HEIGHT);

		confirmResetNoButton.setX(modalX + modalW - UiTheme.PADDING - modalBtnW);
		confirmResetNoButton.setY(modalBtnY);
		confirmResetNoButton.setWidth(modalBtnW);
		confirmResetNoButton.setHeight(UiTheme.BUTTON_HEIGHT);
	}

	private void openConfirmReset() {
		confirmResetOpen = true;
		if (searchField != null) {
			searchField.setFocused(false);
		}
		layoutChrome();
	}

	private void closeConfirmReset() {
		confirmResetOpen = false;
		layoutChrome();
	}

	private void performSeasonReset() {
		StatRecords.get().resetSeason();
		confirmResetOpen = false;
		contentScroll.setScrollOffset(0);
		refreshData();
		layoutChrome();
		rebuildVisibleContent();
	}

	private void openVanillaStats() {
		if (this.minecraft != null && this.minecraft.player != null) {
			this.minecraft.gui.setScreen(new StatsScreen(this, this.minecraft.player.getStats()));
		}
	}

	@Override
	public void onClose() {
		if (confirmResetOpen) {
			closeConfirmReset();
			return;
		}
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (confirmResetOpen) {
			if (event.key() == InputConstants.KEY_ESCAPE) {
				closeConfirmReset();
				return true;
			}
			if (confirmResetYesButton.keyPressed(event) || confirmResetNoButton.keyPressed(event)) {
				return true;
			}
			return true;
		}
		if (event.key() == InputConstants.KEY_ESCAPE) {
			if (searchField != null && searchField.isFocused() && !searchQuery.isEmpty()) {
				searchField.setValue("");
				searchField.setFocused(false);
				return true;
			}
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		layoutChrome();
		contentScroll.setViewHeight(bodyHeight());

		UiPanel.drawBackdrop(context, this.width, this.height);
		UiPanel.drawPanel(context, this.font, this.title.getString(),
				panelX(), panelY(), panelWidth(), panelHeight(),
				confirmResetOpen ? -1 : mouseX, confirmResetOpen ? -1 : mouseY);

		int effectiveMouseX = confirmResetOpen ? -1 : mouseX;
		int effectiveMouseY = confirmResetOpen ? -1 : mouseY;
		super.extractRenderState(context, effectiveMouseX, effectiveMouseY, delta);

		String tooltip = null;
		if (sidebarWidth() > 0) {
			tooltip = renderSidebar(context, effectiveMouseX, effectiveMouseY);
		}
		String cardTooltip = renderCards(context, effectiveMouseX, effectiveMouseY);
		if (tooltip == null) {
			tooltip = cardTooltip;
		}

		if (confirmResetOpen) {
			renderConfirmModal(context, mouseX, mouseY, delta);
			return;
		}

		if (tooltip != null && !tooltip.isBlank()) {
			int maxTipW = Math.min(240, Math.max(120, this.width - 24));
			context.setTooltipForNextFrame(this.font, this.font.split(Component.literal(tooltip), maxTipW),
					mouseX, mouseY);
		}
	}

	private void renderConfirmModal(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		UiPanel.drawBackdrop(context, this.width, this.height);
		int pw = panelWidth();
		int modalW = Math.min(CONFIRM_MODAL_W, Math.max(180, pw - UiTheme.PADDING * 2));
		int modalX = panelX() + (pw - modalW) / 2;
		int modalY = panelY() + (panelHeight() - CONFIRM_MODAL_H) / 2;

		context.fill(modalX, modalY, modalX + modalW, modalY + CONFIRM_MODAL_H, UiTheme.PANEL);
		UiPanel.drawBorder(context, modalX, modalY, modalW, CONFIRM_MODAL_H, UiTheme.ACCENT);

		int titleBarBottom = modalY + UiPanel.TITLE_BAR_HEIGHT;
		context.fill(modalX + 1, modalY + 1, modalX + modalW - 1, titleBarBottom, UiTheme.SURFACE);
		context.fill(modalX + 1, titleBarBottom - 1, modalX + modalW - 1, titleBarBottom, UiTheme.BORDER);
		context.text(this.font, Component.literal("Saison zurücksetzen").withStyle(ChatFormatting.BOLD),
				modalX + UiTheme.PADDING, modalY + 8, UiTheme.TEXT, false);

		String msg = trim("Saison-Materialien auf 0 setzen?", modalW - UiTheme.PADDING * 2);
		context.text(this.font, msg, modalX + UiTheme.PADDING, titleBarBottom + 10, UiTheme.TEXT_MUTED, false);

		confirmResetYesButton.extractRenderState(context, mouseX, mouseY, delta);
		confirmResetNoButton.extractRenderState(context, mouseX, mouseY, delta);
	}

	private String renderSidebar(GuiGraphicsExtractor context, int mouseX, int mouseY) {
		int sx = sidebarX();
		int sy = bodyTop();
		int sw = sidebarWidth();
		int sh = bodyHeight();

		sidebarScroll.setViewHeight(sh);
		sidebarScroll.setContentHeight(categories.size() * StatisticsLayout.SIDEBAR_ROW_HEIGHT);

		int trackW = sidebarScroll.isScrollable() ? UiScrollArea.scrollbarWidth() + 2 : 0;
		int listW = Math.max(1, sw - trackW);
		int scroll = sidebarScroll.getScrollOffset();

		int dividerX = sx + sw + 4;
		context.fill(dividerX, sy, dividerX + 1, sy + sh, UiTheme.BORDER);

		String hoveredTooltip = null;
		context.enableScissor(sx, sy, sx + listW, sy + sh);
		for (int i = 0; i < categories.size(); i++) {
			int rowY = sy + i * StatisticsLayout.SIDEBAR_ROW_HEIGHT - scroll;
			if (rowY + StatisticsLayout.SIDEBAR_ROW_HEIGHT <= sy || rowY >= sy + sh) {
				continue;
			}
			StatisticsLayout.ResolvedCategory category = categories.get(i);
			boolean searching = searchQuery != null && !searchQuery.isBlank();
			boolean active = !searching && Objects.equals(category.id(), selectedCategoryId);
			boolean hovered = inside(mouseX, mouseY, sx, rowY, listW, StatisticsLayout.SIDEBAR_ROW_HEIGHT)
					&& mouseY >= sy && mouseY < sy + sh;

			if (active) {
				context.fill(sx, rowY, sx + listW, rowY + StatisticsLayout.SIDEBAR_ROW_HEIGHT, UiTheme.SURFACE);
				context.fill(sx, rowY + 2, sx + 2, rowY + StatisticsLayout.SIDEBAR_ROW_HEIGHT - 2, UiTheme.ACCENT);
			} else if (hovered) {
				context.fill(sx, rowY, sx + listW, rowY + StatisticsLayout.SIDEBAR_ROW_HEIGHT, UiTheme.SURFACE_HOVER);
			}

			int iconX = sx + 5;
			int iconY = rowY + (StatisticsLayout.SIDEBAR_ROW_HEIGHT - ICON_SIZE) / 2;
			context.item(iconStack(category.icon()), iconX, iconY, 0);

			int textX = iconX + ICON_SIZE + 4;
			int maxTextW = Math.max(0, sx + listW - textX - 4);
			String label = trim(category.title(), maxTextW);
			int textY = rowY + (StatisticsLayout.SIDEBAR_ROW_HEIGHT - this.font.lineHeight) / 2;
			context.text(this.font, label, textX, textY, active ? UiTheme.TEXT : UiTheme.TEXT_MUTED, false);

			if (hovered && !label.equals(category.title())) {
				hoveredTooltip = category.title();
			}
		}
		context.disableScissor();

		if (sidebarScroll.isScrollable()) {
			sidebarScroll.drawScrollbar(context, sx + listW + 2, sy, sh);
		}
		return hoveredTooltip;
	}

	private String renderCards(GuiGraphicsExtractor context, int mouseX, int mouseY) {
		int rx = rightX();
		int ry = bodyTop();
		int totalW = rightTotalWidth();
		int viewW = rightContentWidth();
		int viewH = bodyHeight();
		int viewBottom = ry + viewH;
		int scroll = contentScroll.getScrollOffset();

		if (contentPlan.cards().isEmpty()) {
			String empty = (searchQuery != null && !searchQuery.isBlank())
					? "Keine passenden Statistiken gefunden."
					: "Keine Statistiken verfügbar.";
			context.text(this.font, empty, rx + 4, ry + 6, UiTheme.TEXT_MUTED, false);
			return null;
		}

		String hoveredTooltip = null;
		context.enableScissor(rx, ry, rx + viewW, viewBottom);

		for (StatisticsLayout.HeaderPlacement header : contentPlan.headers()) {
			int hy = ry + header.y() - scroll;
			if (hy + header.height() <= ry || hy >= viewBottom) {
				continue;
			}
			boolean hasSub = header.subTitle() != null && !header.subTitle().isBlank();
			int titleY = hasSub ? hy + 2 : hy + (header.height() - this.font.lineHeight) / 2 - 1;
			context.text(this.font, Component.literal(header.title()).withStyle(ChatFormatting.BOLD),
					rx, titleY, UiTheme.ACCENT, false);
			if (hasSub) {
				int subY = titleY + this.font.lineHeight + 1;
				context.text(this.font, header.subTitle(), rx, subY, UiTheme.TEXT_MUTED, false);
			}
			context.fill(rx, hy + header.height() - 2, rx + viewW, hy + header.height() - 1, UiTheme.BORDER);
		}

		for (StatisticsLayout.CardPlacement card : contentPlan.cards()) {
			int cx = rx + card.x();
			int cy = ry + card.y() - scroll;
			int cw = card.width();
			int ch = card.height();
			if (cy + ch <= ry || cy >= viewBottom) {
				continue;
			}
			StatEntry.Resolved entry = card.entry();
			boolean hovered = inside(mouseX, mouseY, cx, cy, cw, ch)
					&& mouseY >= ry && mouseY < viewBottom;

			int bg = entry.error() ? ERROR_BG : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
			int border = entry.error() ? UiTheme.DANGER : (hovered ? UiTheme.ACCENT : UiTheme.BORDER);
			context.fill(cx, cy, cx + cw, cy + ch, bg);
			UiPanel.drawBorder(context, cx, cy, cw, ch, border);

			int iconX = cx + CARD_PADDING_X;
			int iconY = cy + (ch - CARD_ICON_SIZE) / 2;
			drawScaledItem(context, resolveCardIcon(entry), iconX, iconY, CARD_ICON_SIZE);

			int textX = iconX + CARD_ICON_SIZE + StatisticsLayout.CARD_TEXT_GAP;
			int textMaxW = Math.max(10, cx + cw - CARD_PADDING_X - textX);
			boolean hasSub = entry.subLine() != null && !entry.subLine().isBlank();

			String trimmedLabel = trim(entry.label(), textMaxW);
			String trimmedValue = trim(entry.value(), textMaxW);
			String trimmedSub = hasSub ? trim(entry.subLine(), textMaxW) : "";

			int labelY = hasSub ? cy + CARD_PADDING_Y : cy + CARD_PADDING_Y + 4;
			int valueY = labelY + this.font.lineHeight + 2;
			int subY = valueY + this.font.lineHeight + 2;

			context.text(this.font, trimmedLabel, textX, labelY,
					entry.error() ? UiTheme.DANGER : UiTheme.TEXT_MUTED, false);
			context.text(this.font, Component.literal(trimmedValue).withStyle(ChatFormatting.BOLD),
					textX, valueY, entry.error() ? UiTheme.DANGER : UiTheme.TEXT, false);
			if (hasSub && !entry.subSegments().isEmpty()) {
				drawSegments(context, entry.subSegments(), textX, subY, textMaxW);
			} else if (hasSub) {
				context.text(this.font, trimmedSub, textX, subY, UiTheme.TEXT_MUTED, false);
			}

			if (hovered && (!trimmedLabel.equals(entry.label())
					|| !trimmedValue.equals(entry.value())
					|| (hasSub && !trimmedSub.equals(entry.subLine())))) {
				hoveredTooltip = entry.label() + ": " + entry.value()
						+ (hasSub ? "\n" + entry.subLine() : "");
			}
		}

		context.disableScissor();

		if (contentScroll.isScrollable()) {
			contentScroll.drawScrollbar(context, rx + totalW - UiScrollArea.scrollbarWidth(), ry, viewH);
		}
		return hoveredTooltip;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mouseX = event.x();
		double mouseY = event.y();
		int button = KeyBindingUtility.legacyMouseButton(event.button());

		if (confirmResetOpen) {
			if (confirmResetYesButton.mouseClicked(event, doubled)
					|| confirmResetNoButton.mouseClicked(event, doubled)) {
				return true;
			}
			if (button == 0) {
				int pw = panelWidth();
				int modalW = Math.min(CONFIRM_MODAL_W, Math.max(180, pw - UiTheme.PADDING * 2));
				int modalX = panelX() + (pw - modalW) / 2;
				int modalY = panelY() + (panelHeight() - CONFIRM_MODAL_H) / 2;
				if (!inside(mouseX, mouseY, modalX, modalY, modalW, CONFIRM_MODAL_H)) {
					closeConfirmReset();
				}
			}
			return true;
		}

		if (button == 0) {
			if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
				onClose();
				return true;
			}
			int sx = sidebarX();
			int sy = bodyTop();
			int sw = sidebarWidth();
			int sh = bodyHeight();
			if (sw > 0 && inside(mouseX, mouseY, sx, sy, sw, sh)) {
				if (sidebarScroll.isScrollable()) {
					int trackW = UiScrollArea.scrollbarWidth() + 2;
					int trackX = sx + sw - trackW + 2;
					if (sidebarScroll.mouseClicked(mouseX, mouseY, button, trackX, sy, sh)) {
						return true;
					}
				}
				int index = (int) ((mouseY - sy + sidebarScroll.getScrollOffset()) / StatisticsLayout.SIDEBAR_ROW_HEIGHT);
				if (index >= 0 && index < categories.size()) {
					selectedCategoryId = categories.get(index).id();
					lastSelectedCategoryId = selectedCategoryId;
					if (searchField != null) {
						searchField.setFocused(false);
						if (searchQuery != null && !searchQuery.isBlank()) {
							searchField.setValue("");
							searchQuery = "";
						}
					}
					contentScroll.setScrollOffset(0);
					rebuildVisibleContent();
					return true;
				}
			}

			int rx = rightX();
			int ry = bodyTop();
			int totalW = rightTotalWidth();
			int viewH = bodyHeight();
			int trackX = rx + totalW - UiScrollArea.scrollbarWidth();
			if (contentScroll.mouseClicked(mouseX, mouseY, button, trackX, ry, viewH)) {
				if (searchField != null) {
					searchField.setFocused(false);
				}
				return true;
			}
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (confirmResetOpen) {
			return true;
		}
		int button = KeyBindingUtility.legacyMouseButton(event.button());
		if (sidebarScroll.mouseDragged(event.x(), event.y(), button, bodyTop(), bodyHeight())) {
			return true;
		}
		if (contentScroll.mouseDragged(event.x(), event.y(), button, bodyTop(), bodyHeight())) {
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (confirmResetOpen) {
			return true;
		}
		int button = KeyBindingUtility.legacyMouseButton(event.button());
		boolean handled = sidebarScroll.mouseReleased(button);
		handled |= contentScroll.mouseReleased(button);
		return handled || super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (confirmResetOpen) {
			return true;
		}
		if (sidebarWidth() > 0 && sidebarScroll.mouseScrolled(
				mouseX, mouseY, vertical, sidebarX(), bodyTop(), sidebarWidth(), bodyHeight())) {
			return true;
		}
		if (contentScroll.mouseScrolled(
				mouseX, mouseY, vertical, rightX(), bodyTop(), rightTotalWidth(), bodyHeight())) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	// ------------------------------------------------------------------ geometry & icons

	private int panelWidth() {
		return StatisticsLayout.panelWidth(this.width);
	}

	private int panelHeight() {
		return StatisticsLayout.panelHeight(this.height);
	}

	private int panelX() {
		return UiPanel.centeredOrigin(this.width, panelWidth());
	}

	private int panelY() {
		return UiPanel.centeredOrigin(this.height, panelHeight());
	}

	private int bodyTop() {
		return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + StatisticsLayout.SEARCH_HEIGHT + UiTheme.PADDING;
	}

	private int bodyBottom() {
		return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT - UiTheme.PADDING;
	}

	private int bodyHeight() {
		return Math.max(0, bodyBottom() - bodyTop());
	}

	private int sidebarX() {
		return panelX() + UiTheme.PADDING;
	}

	private int sidebarWidth() {
		return StatisticsLayout.sidebarWidth(panelWidth(), this.width, categories.size());
	}

	private int rightX() {
		int sw = sidebarWidth();
		return sw > 0 ? sidebarX() + sw + 9 : panelX() + UiTheme.PADDING;
	}

	private int rightTotalWidth() {
		return Math.max(0, panelX() + panelWidth() - UiTheme.PADDING - rightX());
	}

	private int rightContentWidth() {
		int track = contentScroll.isScrollable() ? UiScrollArea.scrollbarWidth() + UiTheme.GAP : 0;
		return Math.max(1, rightTotalWidth() - track);
	}

	/** Widest text line of a card as drawn: label, bold value and sub-line. */
	private int cardTextWidth(StatEntry.Resolved entry) {
		int width = this.font.width(entry.label() == null ? "" : entry.label());
		if (entry.value() != null) {
			width = Math.max(width, this.font.width(Component.literal(entry.value()).withStyle(ChatFormatting.BOLD)));
		}
		if (!entry.subSegments().isEmpty()) {
			int segments = 0;
			for (StatEntry.Segment segment : entry.subSegments()) {
				segments += this.font.width(segment.text());
			}
			width = Math.max(width, segments);
		} else if (entry.subLine() != null) {
			width = Math.max(width, this.font.width(entry.subLine()));
		}
		return width;
	}

	private String trim(String value, int maxWidth) {
		if (value == null || maxWidth <= 0) {
			return "";
		}
		if (this.font.width(value) <= maxWidth) {
			return value;
		}
		String ellipsis = "...";
		int ellipsisW = this.font.width(ellipsis);
		if (maxWidth <= ellipsisW) {
			return this.font.plainSubstrByWidth(value, maxWidth);
		}
		return this.font.plainSubstrByWidth(value, maxWidth - ellipsisW) + ellipsis;
	}

	private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	private void drawScaledItem(GuiGraphicsExtractor context, ItemStack stack, int x, int y, int targetSize) {
		if (targetSize == ICON_SIZE) {
			context.item(stack, x, y, 0);
			return;
		}
		float scale = targetSize / (float) ICON_SIZE;
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		context.item(stack, 0, 0, 0);
		pose.popMatrix();
	}

	/** Colored sub-line pieces side by side, cut off at the card edge. */
	private void drawSegments(GuiGraphicsExtractor context, List<StatEntry.Segment> segments, int x, int y, int maxWidth) {
		int cursor = x;
		for (StatEntry.Segment segment : segments) {
			String text = trim(segment.text(), x + maxWidth - cursor);
			if (text.isEmpty()) {
				break;
			}
			context.text(this.font, text, cursor, y, 0xFF000000 | segment.color(), false);
			cursor += this.font.width(text);
			if (!text.equals(segment.text())) {
				break;
			}
		}
	}

	private ItemStack resolveCardIcon(StatEntry.Resolved entry) {
		String itemName = entry.itemIconName();
		if (itemName != null && !itemName.isBlank()) {
			if (!ItemCatalog.areItemsLoaded()) {
				ItemCatalog.loadItemsAsync();
			} else {
				ItemStack resolved = itemIconCache.computeIfAbsent(itemName, ItemCatalog::createDisplayStackForItemName);
				if (resolved != null && !resolved.isEmpty()) {
					return resolved;
				}
			}
		}
		return iconStack(entry.icon());
	}

	private ItemStack iconStack(StatIcon icon) {
		StatIcon key = icon == null ? StatIcon.OVERVIEW : icon;
		return iconCache.computeIfAbsent(key, k -> new ItemStack(switch (k) {
			case OVERVIEW -> Items.NETHER_STAR;
			case SMITH -> Items.ANVIL;
			case STAR -> Items.NETHER_STAR;
			case CRAFT_ITEM -> Items.CRAFTING_TABLE;
			case SWORD -> Items.IRON_SWORD;
			case SKULL -> Items.WITHER_SKELETON_SKULL;
			case COINS -> Items.GOLD_INGOT;
			case SOULS -> Items.SOUL_LANTERN;
			case CACTUS -> Items.CACTUS;
			case SHRED -> Items.PAPER;
			case BLUEPRINT -> Items.FILLED_MAP;
			case CHEST -> Items.CHEST;
			case MATERIAL -> Items.AMETHYST_SHARD;
			case RESOURCE -> Items.RAW_IRON;
			case ESSENCE -> Items.BLAZE_POWDER;
			case FACTORY -> Items.PISTON;
			case WAVE -> Items.EXPERIENCE_BOTTLE;
			case PICKAXE -> Items.DIAMOND_PICKAXE;
			case AXE -> Items.DIAMOND_AXE;
			case COLLECTION -> Items.BOOK;
			case TIME -> Items.CLOCK;
			case CARDS -> Items.PAINTING;
			case THORN -> Items.PRISMARINE_SHARD;
			case PRICKLET -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("copper_golem_statue"));
			case WARNING -> Items.BARRIER;
		}));
	}
}
