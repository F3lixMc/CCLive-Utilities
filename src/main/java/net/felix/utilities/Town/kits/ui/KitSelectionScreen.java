package net.felix.utilities.Town.kits.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Aincraft.blueprints.viewer.BPViewerUtility;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Town.kits.data.CustomKit;
import net.felix.utilities.Town.kits.data.CustomKitManager;
import net.felix.utilities.Town.kits.editor.CustomKitEditorScreen;
import net.felix.utilities.Town.kits.editor.CustomKitPreviewFactory;
import net.felix.utilities.Town.kits.filter.KitFilterUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Screen für die Auswahl eines Kits und seiner Stufe
 * Zeigt 5 Kits (Reihen) mit jeweils 7 Stufen (Spalten)
 */
public class KitSelectionScreen extends Screen {

	private final int buttonIndex; // Welcher Button wurde geklickt (0, 1, oder 2)

	// Speichere den vorherigen Screen, um zurückzukehren
	private final Screen previousScreen;

	// Grid-Positionen
	private static final int SLOT_SIZE = 18;
	private static final int GRID_SPACING_X = SLOT_SIZE + 2;
	private static final int GRID_SPACING_Y = SLOT_SIZE + 2;

	// Berechnete Grid-Positionen (werden in layoutMetrics() gesetzt)
	private int gridStartX = 0;
	private int gridStartY = 0;
	private int kitNameStartX = 0;
	private int maxKitNameWidth = 0;

	// Anzahl Kits und Stufen
	private static final int KIT_COUNT = 5; // 5 Kits
	private static final int LEVEL_COUNT = 7; // 7 Stufen pro Kit
	private static final int CUSTOM_COLUMNS = 7;
	private static final String[] TAB_LABELS = {"Alt", "Neu", "Eigene", "Kopiert"};

	private static final int TAB_ALT = 0;
	private static final int TAB_NEU = 1;
	private static final int TAB_EIGENE = 2;
	private static final int TAB_KOPIERT = 3;
	private static final int TOOLTIP_ACTION_GREEN = 0xFF16A80C;
	private static final int PANEL_PREFERRED_HEIGHT = 200;

	private int activeTab = TAB_ALT;

	// Aktuell ausgewähltes Kit und Stufe
	private KitFilterUtility.KitType selectedKitType = null;
	private int selectedLevel = -1;
	private boolean selectedNeuKit = false;
	private String selectedCustomKitId = null;

	// Hover-Informationen für Tooltip
	private KitFilterUtility.KitType hoveredKitType = null;
	private int hoveredLevel = -1;
	private boolean hoveredNeuKit = false;
	private CustomKit hoveredCustomKit = null;
	private boolean hoveredPlusSlot = false;

	private final UiScrollArea scrollArea = new UiScrollArea();
	private final List<UiButton> tabButtons = new ArrayList<>();
	private final KitTooltipHelper tooltipHelper = new KitTooltipHelper();

	public KitSelectionScreen(int buttonIndex) {
		super(Component.literal("Kit Auswahl"));
		this.buttonIndex = buttonIndex;

		// Speichere den aktuellen Screen (Schmied-Inventar) bevor wir den Kit-Auswahl-Screen öffnen
		this.previousScreen = Minecraft.getInstance().gui.screen();

		// Lade die aktuelle Auswahl für diesen Button
		KitFilterUtility.KitSelection currentSelection = KitFilterUtility.getKitSelection(buttonIndex);
		if (currentSelection != null) {
			if (currentSelection.isCustom()) {
				CustomKit selected = CustomKitManager.getKit(currentSelection.customKitId);
				this.activeTab = selected != null && selected.isCopied() ? TAB_KOPIERT : TAB_EIGENE;
				this.selectedCustomKitId = currentSelection.customKitId;
			} else if (currentSelection.neuKit) {
				this.activeTab = TAB_NEU;
				this.selectedKitType = currentSelection.kitType;
				this.selectedLevel = currentSelection.level;
				this.selectedNeuKit = true;
			} else {
				this.selectedKitType = currentSelection.kitType;
				this.selectedLevel = currentSelection.level;
			}
		}
	}

	public void switchToCustomTab() {
		switchToCustomTab(false);
	}

	public void switchToCustomTab(boolean copied) {
		this.activeTab = copied ? TAB_KOPIERT : TAB_EIGENE;
		tooltipHelper.clear();
		scrollArea.setScrollOffset(0);
		syncTabButtonVariants();
	}

	@Override
	protected void init() {
		super.init();
		clearWidgets();
		tabButtons.clear();

		this.maxKitNameWidth = 0;
		for (KitFilterUtility.KitType kitType : KitFilterUtility.KitType.values()) {
			this.maxKitNameWidth = Math.max(this.maxKitNameWidth, this.font.width(kitType.getDisplayName()));
		}
		this.maxKitNameWidth += 10;

		int x = contentX();
		int w = contentWidth();
		int tabY = tabsY();
		int tabW = Math.max(24, (w - UiTheme.GAP * (TAB_LABELS.length - 1)) / TAB_LABELS.length);
		int[] tabIds = {TAB_ALT, TAB_NEU, TAB_EIGENE, TAB_KOPIERT};
		for (int i = 0; i < TAB_LABELS.length; i++) {
			int tabId = tabIds[i];
			int bx = x + i * (tabW + UiTheme.GAP);
			int bw = i == TAB_LABELS.length - 1 ? Math.max(24, w - (tabW + UiTheme.GAP) * i) : tabW;
			UiButton btn = new UiButton(bx, tabY, bw, UiTheme.BUTTON_HEIGHT, Component.literal(TAB_LABELS[i]),
				activeTab == tabId ? UiButton.Variant.PRIMARY : UiButton.Variant.NORMAL, () -> selectTab(tabId));
			tabButtons.add(btn);
			addRenderableWidget(btn);
		}

		int footerY = footerY();
		int doneW = Math.max(60, this.font.width("Auswählen") + 16);
		int cancelW = Math.max(60, this.font.width("Abbrechen") + 16);
		int totalButtonsWidth = doneW + UiTheme.GAP + cancelW;
		if (totalButtonsWidth > w) {
			doneW = Math.max(20, (w - UiTheme.GAP) / 2);
			cancelW = Math.max(20, w - doneW - UiTheme.GAP);
			totalButtonsWidth = w;
		}
		int buttonsStartX = panelX() + (panelWidth() - totalButtonsWidth) / 2;

		addRenderableWidget(new UiButton(buttonsStartX, footerY, doneW, UiTheme.BUTTON_HEIGHT,
			Component.literal("Auswählen"), UiButton.Variant.PRIMARY, this::onDone));
		addRenderableWidget(new UiButton(buttonsStartX + doneW + UiTheme.GAP, footerY, cancelW, UiTheme.BUTTON_HEIGHT,
			Component.literal("Abbrechen"), UiButton.Variant.NORMAL, this::onCancel));

		updateGridMetrics();
	}

	private void selectTab(int tabId) {
		activeTab = tabId;
		if (tabId == TAB_ALT) {
			selectedCustomKitId = null;
			selectedNeuKit = false;
		} else if (tabId == TAB_NEU) {
			selectedCustomKitId = null;
			if (!selectedNeuKit) {
				selectedKitType = null;
				selectedLevel = -1;
			}
		} else {
			selectedKitType = null;
			selectedLevel = -1;
			selectedNeuKit = false;
		}
		scrollArea.setScrollOffset(0);
		syncTabButtonVariants();
	}

	private void syncTabButtonVariants() {
		int[] tabIds = {TAB_ALT, TAB_NEU, TAB_EIGENE, TAB_KOPIERT};
		for (int i = 0; i < tabButtons.size(); i++) {
			tabButtons.get(i).setVariant(activeTab == tabIds[i] ? UiButton.Variant.PRIMARY : UiButton.Variant.NORMAL);
		}
	}

	private void updateGridMetrics() {
		int actualGridWidth = (LEVEL_COUNT - 1) * GRID_SPACING_X + SLOT_SIZE;
		int vx = viewX();
		int vw = viewWidth();
		int vy = viewY();
		int vh = viewHeight();
		scrollArea.setViewHeight(vh);
		scrollArea.setContentHeight(gridContentHeight());
		scrollArea.setScrollOffset(scrollArea.getScrollOffset());

		if (activeTab == TAB_ALT || activeTab == TAB_NEU) {
			int totalW = maxKitNameWidth + actualGridWidth;
			int blockStartX = vx + Math.max(0, (vw - totalW) / 2);
			this.kitNameStartX = blockStartX;
			this.gridStartX = blockStartX + maxKitNameWidth;
		} else {
			this.kitNameStartX = vx;
			this.gridStartX = vx + Math.max(0, (vw - actualGridWidth) / 2);
		}
		this.gridStartY = vy + 2 - scrollArea.getScrollOffset();
	}

	private int gridContentHeight() {
		if (activeTab == TAB_ALT) {
			return Math.min(KIT_COUNT, KitFilterUtility.KitType.values().length) * GRID_SPACING_Y;
		}
		if (activeTab == TAB_NEU) {
			return KitFilterUtility.NEU_KIT_TYPES.length * GRID_SPACING_Y;
		}
		CustomKit.Origin origin = activeTab == TAB_KOPIERT ? CustomKit.Origin.COPIED : CustomKit.Origin.MANUAL;
		boolean showPlus = activeTab == TAB_EIGENE;
		int count = CustomKitManager.getKitsByOrigin(origin).size() + (showPlus ? 1 : 0);
		int rows = Math.max(1, (count + CUSTOM_COLUMNS - 1) / CUSTOM_COLUMNS);
		return rows * GRID_SPACING_Y;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		UiPanel.drawBackdrop(context, this.width, this.height);
		UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

		updateGridMetrics();
		int vx = viewX();
		int vy = viewY();
		int vw = viewWidth();
		int vh = viewHeight();
		boolean pointerInView = scrollArea.isMouseInViewport(mouseX, mouseY, vx, vy, vw, vh);

		context.enableScissor(vx, vy, vx + vw, vy + vh);
		if (maxKitNameWidth > 0) {
			if (activeTab == TAB_ALT) {
				renderKitGrid(context, mouseX, mouseY, pointerInView);
			} else if (activeTab == TAB_NEU) {
				renderNeuKitGrid(context, mouseX, mouseY, pointerInView);
			} else if (activeTab == TAB_KOPIERT) {
				renderCustomKitGrid(context, mouseX, mouseY, CustomKit.Origin.COPIED, false, pointerInView);
			} else {
				renderCustomKitGrid(context, mouseX, mouseY, CustomKit.Origin.MANUAL, true, pointerInView);
			}
		}
		context.disableScissor();

		scrollArea.drawScrollbar(context, contentX() + contentWidth() - UiScrollArea.scrollbarWidth(), vy, vh);
		super.extractRenderState(context, mouseX, mouseY, delta);

		// Tooltip nach Widgets rendern, damit er nicht verdeckt wird
		if (hoveredKitType != null && hoveredLevel > 0) {
			renderTooltip(context, mouseX, mouseY, hoveredNeuKit);
		} else if (hoveredCustomKit != null) {
			renderCustomKitTooltip(context, mouseX, mouseY);
		} else if (hoveredPlusSlot) {
			renderPlusSlotTooltip(context, mouseX, mouseY);
		}
	}

	/**
	 * Prüft, ob der BPViewer-Status angezeigt werden soll
	 * (nur wenn BPViewer aktiviert ist und wir nicht im Shop sind)
	 * Hinweis: Die Prüfung auf das spezielle Inventar (mit "㬉") wurde entfernt,
	 * damit der Status auch im Kit-Selection-Tooltip angezeigt wird
	 */
	private boolean shouldShowBPViewerStatus() {
		if (!CCLiveUtilitiesConfig.HANDLER.instance().blueprintViewerEnabled) {
			return false;
		}

		Minecraft client = Minecraft.getInstance();
		if (client == null || client.gui.screen() == null) {
			return false;
		}

		if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
			String title = screen.getTitle().getString();
			String cleanTitle = title.replaceAll("[\\u3400-\\u4DBF\\u4E00-\\u9FFF]", "");
			cleanTitle = cleanTitle.replaceAll("§[0-9a-fk-or]", "");

			boolean isInShop = cleanTitle.contains("Bauplan [Shop]") ||
			                  cleanTitle.contains("Bauplan Shop") ||
			                  (cleanTitle.contains("Bauplan") && cleanTitle.contains("Shop"));

			if (isInShop) {
				return false;
			}
		}

		return true;
	}

	/**
	 * Prüft, ob ein Blueprint gefunden wurde (verwendet BPViewerUtility)
	 * Normalisiert den Namen (entfernt Farbcodes, ignoriert Groß-/Kleinschreibung) für den Vergleich
	 */
	private boolean isBlueprintFound(String blueprintName) {
		if (blueprintName == null || blueprintName.isEmpty()) {
			return false;
		}

		try {
			BPViewerUtility bpViewer = BPViewerUtility.getInstance();

			String lookupName = KitTooltipHelper.blueprintLookupName(blueprintName);
			String normalizedName = lookupName.replaceAll("§[0-9a-fk-or]", "").trim();

			if (bpViewer.isBlueprintFoundAnywhere(normalizedName)) {
				return true;
			}

			if (!normalizedName.equals(blueprintName)) {
				return bpViewer.isBlueprintFoundAnywhere(blueprintName);
			}

			return false;
		} catch (Exception e) {
			return false;
		}
	}

	private void renderTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean neuKit) {
		if (hoveredKitType == null || hoveredLevel <= 0) {
			return;
		}
		String tooltipHeader = hoveredKitType.getDisplayName() + " " + hoveredLevel;
		java.util.Set<KitFilterUtility.ItemInfo> itemInfosSet =
				KitFilterUtility.getKitItemInfos(hoveredKitType, hoveredLevel, neuKit);
		renderCachedItemInfosTooltip(
				context,
				mouseX,
				mouseY,
				"kit:" + hoveredKitType.name() + ":" + hoveredLevel + ":" + neuKit + tooltipBpCacheSuffix(),
				tooltipHeader,
				itemInfosSet,
				false,
				false
		);
	}

	private void renderCustomKitTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY) {
		if (hoveredCustomKit == null) {
			return;
		}
		String kitName = hoveredCustomKit.name;
		if (kitName == null || kitName.isEmpty()) {
			kitName = "Neues Kit";
		}
		boolean showBpStatus = shouldShowBPViewerStatus();
		KitTooltipHelper.CachedTooltip cached = tooltipHelper.getOrBuildSections(
				"custom:" + KitFilterUtility.getCustomKitItemCacheKey(hoveredCustomKit)
					+ tooltipBpCacheSuffix() + ":" + this.width + "x" + this.height,
				this.font,
				kitName,
				KitFilterUtility.getCustomKitHoverSections(hoveredCustomKit),
				true,
				true,
				showBpStatus,
				this::isBlueprintFound,
				net.felix.utilities.Farmworld.fishing.found.FishingComponentFoundUtility::isFound,
				net.felix.Community.profile.ProfileStatsManager::isCardUnlockedLocally
		);
		KitTooltipHelper.ExtraPanel extra = KitTooltipHelper.buildExtraPanel(this.font, hoveredCustomKit);
		KitTooltipHelper.render(
			context, this.font, cached, extra, mouseX, mouseY, this.width, this.height,
			KitTooltipHelper.isShiftHeld());
	}

	private String tooltipBpCacheSuffix() {
		return ":bp" + (shouldShowBPViewerStatus() ? 1 : 0);
	}

	private void renderCachedItemInfosTooltip(
			GuiGraphicsExtractor context,
			int mouseX,
			int mouseY,
			String cacheKey,
			String tooltipHeader,
			java.util.Collection<KitFilterUtility.ItemInfo> itemInfos,
			boolean showSelectActionHint,
			boolean showEditActionHint
	) {
		boolean showBpStatus = shouldShowBPViewerStatus();
		KitTooltipHelper.CachedTooltip cached = tooltipHelper.getOrBuild(
				cacheKey,
				this.font,
				tooltipHeader,
				itemInfos,
				showSelectActionHint,
				showEditActionHint,
				showBpStatus,
				this::isBlueprintFound
		);
		KitTooltipHelper.render(context, this.font, cached, mouseX, mouseY, this.width, this.height);
	}

	private void renderPlusSlotTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY) {
		renderSingleActionHintTooltip(context, mouseX, mouseY, "Linksklick", "Kit Erstellen");
	}

	private void renderSingleActionHintTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY,
			String bracketContent, String actionText) {
		int padding = 4;
		int offset = 10;
		int textHeight = this.font.lineHeight;
		int totalWidth = this.font.width("[" + bracketContent + "]: " + actionText);
		int totalHeight = textHeight + padding * 2;
		int tooltipWidth = totalWidth + padding * 2;

		int tooltipX = mouseX + offset;
		if (tooltipX + tooltipWidth > this.width) {
			tooltipX = mouseX - tooltipWidth - offset;
			if (tooltipX < padding) {
				tooltipX = padding;
			}
		}
		if (tooltipX + tooltipWidth > this.width) {
			tooltipX = this.width - tooltipWidth - padding;
		}

		int tooltipY = mouseY - totalHeight - offset;
		if (tooltipY < padding) {
			tooltipY = mouseY + offset;
			if (tooltipY + totalHeight > this.height - padding) {
				tooltipY = this.height - totalHeight - padding;
			}
		}
		if (tooltipY + totalHeight > this.height - padding) {
			tooltipY = this.height - totalHeight - padding;
		}
		if (tooltipY < padding) {
			tooltipY = padding;
		}

		int bgX1 = tooltipX - padding;
		int bgY1 = tooltipY - padding;
		int bgX2 = tooltipX + totalWidth + padding;
		int bgY2 = tooltipY + totalHeight - padding;

		context.fill(bgX1, bgY1, bgX2, bgY2, UiTheme.PANEL);
		UiPanel.drawBorder(context, bgX1, bgY1, bgX2 - bgX1, bgY2 - bgY1, UiTheme.BORDER);

		drawActionHintLine(context, tooltipX, tooltipY, bracketContent, actionText);
	}

	private void drawActionHintLine(GuiGraphicsExtractor context, int x, int y, String bracketContent, String actionText) {
		int cursor = x;
		context.text(this.font, "[", cursor, y, TOOLTIP_ACTION_GREEN, true);
		cursor += this.font.width("[");
		context.text(this.font, bracketContent, cursor, y, TOOLTIP_ACTION_GREEN, true);
		cursor += this.font.width(bracketContent);
		context.text(this.font, "]", cursor, y, TOOLTIP_ACTION_GREEN, true);
		cursor += this.font.width("]");
		context.text(this.font, ":", cursor, y, TOOLTIP_ACTION_GREEN, true);
		cursor += this.font.width(":");
		context.text(this.font, " " + actionText, cursor, y, UiTheme.TEXT, true);
	}

	private void drawSlot(GuiGraphicsExtractor context, int slotX, int slotY, boolean selected, boolean hovered) {
		int backgroundColor = selected ? 0xFF285E34 : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
		int borderColor = selected ? UiTheme.SUCCESS : UiTheme.BORDER;
		context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, backgroundColor);
		UiPanel.drawBorder(context, slotX, slotY, SLOT_SIZE, SLOT_SIZE, borderColor);
	}

	/**
	 * Rendert das Kit-Grid (5 Kits x 7 Stufen)
	 */
	private void renderKitGrid(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean pointerInView) {
		KitFilterUtility.KitType[] kitTypes = KitFilterUtility.KitType.values();

		hoveredKitType = null;
		hoveredLevel = -1;
		hoveredNeuKit = false;
		hoveredCustomKit = null;
		hoveredPlusSlot = false;

		for (int kitIndex = 0; kitIndex < KIT_COUNT && kitIndex < kitTypes.length; kitIndex++) {
			KitFilterUtility.KitType kitType = kitTypes[kitIndex];
			ItemStack kitIcon = KitFilterUtility.getKitTypeIcon(kitType);

			int kitNameY = gridStartY + (kitIndex * GRID_SPACING_Y) + (SLOT_SIZE / 2) - 4;
			int kitNameWidth = this.font.width(kitType.getDisplayName());
			int kitNameX = kitNameStartX + (this.maxKitNameWidth - kitNameWidth - 6);
			context.text(this.font, kitType.getDisplayName(), kitNameX, kitNameY, UiTheme.TEXT, false);

			for (int level = 1; level <= LEVEL_COUNT; level++) {
				int slotX = gridStartX + ((level - 1) * GRID_SPACING_X);
				int slotY = gridStartY + (kitIndex * GRID_SPACING_Y);

				boolean isSelected = (!selectedNeuKit && kitType == selectedKitType && level == selectedLevel);
				boolean isHovered = pointerInView && (mouseX >= slotX && mouseX < slotX + SLOT_SIZE &&
									 mouseY >= slotY && mouseY < slotY + SLOT_SIZE);

				if (isHovered) {
					hoveredKitType = kitType;
					hoveredLevel = level;
				}

				drawSlot(context, slotX, slotY, isSelected, isHovered);

				if (!kitIcon.isEmpty()) {
					context.item(kitIcon, slotX + 1, slotY + 1, 0);
				}

				String levelText = String.valueOf(level);
				int textX = slotX + SLOT_SIZE - this.font.width(levelText) - 2;
				int textY = slotY + SLOT_SIZE - 8;
				int textColor = isSelected ? UiTheme.SUCCESS : UiTheme.TEXT;
				context.text(this.font, levelText, textX, textY, textColor, false);
			}
		}
	}

	private void renderNeuKitGrid(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean pointerInView) {
		KitFilterUtility.KitType[] kitTypes = KitFilterUtility.NEU_KIT_TYPES;

		hoveredKitType = null;
		hoveredLevel = -1;
		hoveredNeuKit = false;
		hoveredCustomKit = null;
		hoveredPlusSlot = false;

		for (int kitIndex = 0; kitIndex < kitTypes.length; kitIndex++) {
			KitFilterUtility.KitType kitType = kitTypes[kitIndex];
			ItemStack kitIcon = KitFilterUtility.getKitTypeIcon(kitType);

			int kitNameY = gridStartY + (kitIndex * GRID_SPACING_Y) + (SLOT_SIZE / 2) - 4;
			int kitNameWidth = this.font.width(kitType.getDisplayName());
			int kitNameX = kitNameStartX + (this.maxKitNameWidth - kitNameWidth - 6);
			context.text(this.font, kitType.getDisplayName(), kitNameX, kitNameY, UiTheme.TEXT, false);

			for (int level = 1; level <= KitFilterUtility.getNeuLevelCount(kitType); level++) {
				int slotX = gridStartX + ((level - 1) * GRID_SPACING_X);
				int slotY = gridStartY + (kitIndex * GRID_SPACING_Y);

				boolean isSelected = selectedNeuKit && kitType == selectedKitType && level == selectedLevel;
				boolean isHovered = pointerInView && mouseX >= slotX && mouseX < slotX + SLOT_SIZE
						&& mouseY >= slotY && mouseY < slotY + SLOT_SIZE;

				if (isHovered) {
					hoveredKitType = kitType;
					hoveredLevel = level;
					hoveredNeuKit = true;
				}

				drawSlot(context, slotX, slotY, isSelected, isHovered);

				if (!kitIcon.isEmpty()) {
					context.item(kitIcon, slotX + 1, slotY + 1, 0);
				}

				String levelText = String.valueOf(level);
				int textX = slotX + SLOT_SIZE - this.font.width(levelText) - 2;
				int textY = slotY + SLOT_SIZE - 8;
				int textColor = isSelected ? UiTheme.SUCCESS : UiTheme.TEXT;
				context.text(this.font, levelText, textX, textY, textColor, false);
			}
		}
	}

	private void drawCenteredPlusInSlot(GuiGraphicsExtractor context, int slotX, int slotY, int color) {
		int centerX = slotX + SLOT_SIZE / 2;
		int centerY = slotY + SLOT_SIZE / 2;
		int armLength = 4;
		context.fill(centerX - armLength, centerY - 1, centerX + armLength, centerY + 1, color);
		context.fill(centerX - 1, centerY - armLength, centerX + 1, centerY + armLength, color);
	}

	private void renderCustomKitGrid(GuiGraphicsExtractor context, int mouseX, int mouseY,
			CustomKit.Origin origin, boolean showPlus, boolean pointerInView) {
		hoveredCustomKit = null;
		hoveredPlusSlot = false;
		hoveredKitType = null;
		hoveredLevel = -1;

		List<CustomKit> kits = CustomKitManager.getKitsByOrigin(origin);
		int slotIndex = 0;

		for (CustomKit kit : kits) {
			int col = slotIndex % CUSTOM_COLUMNS;
			int row = slotIndex / CUSTOM_COLUMNS;
			int slotX = gridStartX + col * GRID_SPACING_X;
			int slotY = gridStartY + row * GRID_SPACING_Y;

			boolean isSelected = kit.id != null && kit.id.equals(selectedCustomKitId);
			boolean isHovered = pointerInView && mouseX >= slotX && mouseX < slotX + SLOT_SIZE
					&& mouseY >= slotY && mouseY < slotY + SLOT_SIZE;
			if (isHovered) {
				hoveredCustomKit = kit;
			}

			drawSlot(context, slotX, slotY, isSelected, isHovered);

			ItemStack icon = kit.createIconStack();
			if (!icon.isEmpty()) {
				context.item(icon, slotX + 1, slotY + 1, 0);
			}
			slotIndex++;
		}

		if (!showPlus) {
			return;
		}
		int plusCol = slotIndex % CUSTOM_COLUMNS;
		int plusRow = slotIndex / CUSTOM_COLUMNS;
		int plusX = gridStartX + plusCol * GRID_SPACING_X;
		int plusY = gridStartY + plusRow * GRID_SPACING_Y;
		boolean plusHovered = pointerInView && mouseX >= plusX && mouseX < plusX + SLOT_SIZE
				&& mouseY >= plusY && mouseY < plusY + SLOT_SIZE;
		if (plusHovered) {
			hoveredPlusSlot = true;
		}
		drawSlot(context, plusX, plusY, false, plusHovered);
		drawCenteredPlusInSlot(context, plusX, plusY, UiTheme.TEXT);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		updateGridMetrics();
		double mouseX = event.x();
		double mouseY = event.y();
		int button = KeyBindingUtility.legacyMouseButton(event.button());
		if (button == 0) {
			if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
				onCancel();
				return true;
			}
			int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
			if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, viewY(), viewHeight())) {
				return true;
			}
		}

		if (scrollArea.isMouseInViewport(mouseX, mouseY, viewX(), viewY(), viewWidth(), viewHeight())) {
			if (activeTab == TAB_NEU && button == 0) {
				KitFilterUtility.KitType[] kitTypes = KitFilterUtility.NEU_KIT_TYPES;
				for (int kitIndex = 0; kitIndex < kitTypes.length; kitIndex++) {
					KitFilterUtility.KitType kitType = kitTypes[kitIndex];
					for (int level = 1; level <= KitFilterUtility.getNeuLevelCount(kitType); level++) {
						int slotX = gridStartX + ((level - 1) * GRID_SPACING_X);
						int slotY = gridStartY + (kitIndex * GRID_SPACING_Y);
						if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE
								&& mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
							selectedKitType = kitType;
							selectedLevel = level;
							selectedNeuKit = true;
							selectedCustomKitId = null;
							return true;
						}
					}
				}
			} else if (activeTab == TAB_EIGENE || activeTab == TAB_KOPIERT) {
				List<CustomKit> kits = CustomKitManager.getKitsByOrigin(
					activeTab == TAB_KOPIERT ? CustomKit.Origin.COPIED : CustomKit.Origin.MANUAL);
				int slotIndex = 0;
				for (CustomKit kit : kits) {
					int col = slotIndex % CUSTOM_COLUMNS;
					int row = slotIndex / CUSTOM_COLUMNS;
					int slotX = gridStartX + col * GRID_SPACING_X;
					int slotY = gridStartY + row * GRID_SPACING_Y;
					if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE
							&& mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
						if (button == 0) {
							if (isControlHeld()) {
								openKitPreview(kit);
								return true;
							}
							selectedCustomKitId = kit.id;
							selectedKitType = null;
							selectedLevel = -1;
							selectedNeuKit = false;
							return true;
						}
						if (button == 1) {
							openCustomKitEditor(kit);
							return true;
						}
					}
					slotIndex++;
				}

				if (button == 0 && activeTab == TAB_EIGENE) {
					int plusCol = slotIndex % CUSTOM_COLUMNS;
					int plusRow = slotIndex / CUSTOM_COLUMNS;
					int plusX = gridStartX + plusCol * GRID_SPACING_X;
					int plusY = gridStartY + plusRow * GRID_SPACING_Y;
					if (mouseX >= plusX && mouseX < plusX + SLOT_SIZE
							&& mouseY >= plusY && mouseY < plusY + SLOT_SIZE) {
						openCustomKitEditor(null);
						return true;
					}
				}
			} else if (activeTab == TAB_ALT && button == 0) {
				KitFilterUtility.KitType[] kitTypes = KitFilterUtility.KitType.values();
				for (int kitIndex = 0; kitIndex < KIT_COUNT && kitIndex < kitTypes.length; kitIndex++) {
					KitFilterUtility.KitType kitType = kitTypes[kitIndex];
					for (int level = 1; level <= LEVEL_COUNT; level++) {
						int slotX = gridStartX + ((level - 1) * GRID_SPACING_X);
						int slotY = gridStartY + (kitIndex * GRID_SPACING_Y);
						if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE &&
							mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
							selectedKitType = kitType;
							selectedLevel = level;
							selectedNeuKit = false;
							selectedCustomKitId = null;
							return true;
						}
					}
				}
			}
		}

		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), viewY(), viewHeight())) {
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, viewX(), viewY(), contentWidth(), viewHeight())) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	/**
	 * Wird aufgerufen wenn "Auswählen" geklickt wird
	 */
	private void onDone() {
		if (activeTab == TAB_EIGENE || activeTab == TAB_KOPIERT) {
			if (selectedCustomKitId != null && !selectedCustomKitId.isEmpty()) {
				KitFilterUtility.setCustomKitSelection(buttonIndex, selectedCustomKitId);
				this.onClose();
			}
		} else if (activeTab == TAB_NEU && selectedNeuKit && selectedKitType != null && selectedLevel > 0) {
			KitFilterUtility.setNeuKitSelection(buttonIndex, selectedKitType, selectedLevel);
			this.onClose();
		} else if (activeTab == TAB_ALT && selectedKitType != null && selectedLevel > 0) {
			KitFilterUtility.setKitSelection(buttonIndex, selectedKitType, selectedLevel);
			this.onClose();
		}
	}

	private void openKitPreview(CustomKit kit) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || kit == null) {
			return;
		}
		client.gui.setScreen(new net.felix.Community.chat.buildshare.BuildShareViewScreen(
			CustomKitPreviewFactory.fromKit(kit), this, true));
	}

	private static boolean isControlHeld() {
		return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
			|| InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
	}

	private void openCustomKitEditor(CustomKit existing) {
		Minecraft client = Minecraft.getInstance();
		if (client == null) {
			return;
		}
		AbstractContainerScreen<?> itemViewerScreen = KitFilterUtility.resolveKitEditorItemViewerBackground(previousScreen);
		if (existing == null) {
			client.gui.setScreen(new CustomKitEditorScreen(buttonIndex, this, itemViewerScreen));
		} else {
			client.gui.setScreen(new CustomKitEditorScreen(buttonIndex, this, itemViewerScreen, existing));
		}
	}

	/**
	 * Wird aufgerufen wenn "Abbrechen" geklickt wird
	 */
	private void onCancel() {
		this.onClose();
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE) {
			onCancel();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		KitFilterUtility.closeKitSelectionScreen();

		Minecraft client = Minecraft.getInstance();
		if (client != null && previousScreen != null) {
			client.gui.setScreen(previousScreen);
		} else {
			super.onClose();
		}
	}

	private int preferredPanelWidth() {
		int actualGridWidth = (LEVEL_COUNT - 1) * GRID_SPACING_X + SLOT_SIZE;
		int needed = maxKitNameWidth + actualGridWidth + UiScrollArea.scrollbarWidth() + UiTheme.GAP + UiTheme.PADDING * 2;
		return Math.max(260, needed);
	}

	private int panelWidth() {
		return UiPanel.fitSize(preferredPanelWidth(), this.width);
	}

	private int panelHeight() {
		return UiPanel.fitSize(PANEL_PREFERRED_HEIGHT, this.height);
	}

	private int panelX() {
		return UiPanel.centeredOrigin(this.width, panelWidth());
	}

	private int panelY() {
		return UiPanel.centeredOrigin(this.height, panelHeight());
	}

	private int contentX() {
		return panelX() + UiTheme.PADDING;
	}

	private int contentWidth() {
		return Math.max(40, panelWidth() - UiTheme.PADDING * 2);
	}

	private int tabsY() {
		return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
	}

	private int viewX() {
		return contentX();
	}

	private int viewY() {
		return tabsY() + UiTheme.BUTTON_HEIGHT + UiTheme.GAP;
	}

	private int footerY() {
		return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
	}

	private int viewWidth() {
		return Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP);
	}

	private int viewHeight() {
		return Math.max(20, footerY() - UiTheme.GAP - viewY());
	}
}

