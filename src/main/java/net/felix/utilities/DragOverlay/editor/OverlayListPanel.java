package net.felix.utilities.DragOverlay.editor;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.felix.CCLiveUtilities;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.language.ModTexts;
import net.felix.utilities.Overall.npcalerts.ui.NpcAlertsSettingsScreen;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiSearchIndex;
import net.felix.utilities.Overall.ui.UiSearchSources;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Kit-styled overlay picker panel with search, UiToggle rows, row-click detail opening, and scrolling.
 */
public final class OverlayListPanel {

    public record Entry(String displayName, boolean enabled, DraggableOverlay overlay,
                        boolean kitFilterGroup, boolean hasDetails) {
    }

    private static final int PANEL_PREFERRED_WIDTH = 320;
    private static final int PANEL_PREFERRED_HEIGHT = 360;
    private static final int ROW_HEIGHT = UiTheme.ROW;
    private static final int HEADING_HEIGHT = 18;
    private static final int SEARCH_HEIGHT = 20;
    private static final int GEAR_SIZE = 12;
    private static final Identifier SETTINGS_ICON = Identifier.fromNamespaceAndPath(
        CCLiveUtilities.MOD_ID, "textures/alert_icons/alert_icons_settings.png");

    private final UiScrollArea scrollArea = new UiScrollArea();
    private final UiSearchIndex extraIndex = new UiSearchIndex();
    private final List<Entry> allEntries = new ArrayList<>();
    private final List<UiToggle> rowToggles = new ArrayList<>();
    private OverlayEditorScreen host;
    private UiSearchField searchField;
    private String searchQuery = "";
    private boolean extraIndexLoaded = false;
    private boolean open = false;

    public void setHost(OverlayEditorScreen host) {
        this.host = host;
    }

    public void focusSearch(Consumer<UiSearchField> screenFocusSetter) {
        if (searchField != null) {
            if (screenFocusSetter != null) {
                screenFocusSetter.accept(searchField);
            }
            searchField.setFocused(true);
            searchField.moveCursorToEnd(false);
            searchField.setHighlightPos(0);
        }
    }

    public boolean keyPressed(KeyEvent event) {
        if (!open || !isSearchFocused()) {
            return false;
        }
        if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)
                && searchQuery != null && !searchQuery.isBlank()) {
            List<UiSearchIndex.SearchResult> extraResults = currentSecondaryResults();
            if (!extraResults.isEmpty()) {
                Runnable openAction = extraResults.get(0).entry().open();
                if (openAction != null) {
                    openAction.run();
                }
                return true;
            }
        }
        return false;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
        if (!open) {
            clearFocus();
        }
    }

    public boolean isSearchFocused() {
        return open && searchField != null && searchField.isFocused();
    }

    public void clearFocus() {
        if (searchField != null) {
            searchField.setFocused(false);
        }
        for (UiToggle toggle : rowToggles) {
            toggle.setFocused(false);
        }
    }

    public void attachWidgets(Font font, int screenWidth, int screenHeight,
                              Supplier<List<Entry>> entrySupplier,
                              Consumer<Entry> onToggle,
                              Consumer<AbstractWidget> widgetRegistrar,
                              Consumer<AbstractWidget> widgetRemover) {
        if (searchField == null) {
            searchField = new UiSearchField(font, 0, 0, 10, SEARCH_HEIGHT, Component.literal("Suche"));
            searchField.setPlaceholder("Suchen...");
            searchField.setResponder(value -> {
                searchQuery = value == null ? "" : value;
                scrollArea.setScrollOffset(0);
                syncLayout(screenWidth, screenHeight, false);
            });
        }
        widgetRegistrar.accept(searchField);

        refreshEntries(entrySupplier.get(), onToggle, widgetRegistrar, widgetRemover);
        syncLayout(screenWidth, screenHeight, false);
    }

    public void refreshEntries(List<Entry> entries, Consumer<Entry> onToggle,
                               Consumer<AbstractWidget> widgetRegistrar,
                               Consumer<AbstractWidget> widgetRemover) {
        if (widgetRemover != null) {
            for (UiToggle toggle : rowToggles) {
                widgetRemover.accept(toggle);
            }
        }
        allEntries.clear();
        allEntries.addAll(entries);
        rowToggles.clear();
        for (Entry entry : allEntries) {
            UiToggle toggle = new UiToggle(0, 0, 10, ROW_HEIGHT, Component.literal(entry.displayName()),
                entry.enabled(), value -> onToggle.accept(entry));
            rowToggles.add(toggle);
            widgetRegistrar.accept(toggle);
        }
    }

    public void syncEnabledStates(List<Entry> latestEntries) {
        if (latestEntries.size() != allEntries.size()) {
            return;
        }
        for (int i = 0; i < latestEntries.size(); i++) {
            Entry latest = latestEntries.get(i);
            allEntries.set(i, latest);
            rowToggles.get(i).setValue(latest.enabled(), false);
        }
    }

    public void syncLayout(int screenWidth, int screenHeight, boolean detailPanelOpen) {
        if (searchField == null) {
            return;
        }
        boolean activePanel = open && !detailPanelOpen;
        searchField.visible = activePanel;
        searchField.active = activePanel;
        if (!activePanel) {
            searchField.setFocused(false);
            for (UiToggle toggle : rowToggles) {
                toggle.visible = false;
                toggle.active = false;
                toggle.setFocused(false);
            }
            return;
        }

        int px = panelX(screenWidth);
        int py = panelY(screenHeight);
        int pw = panelWidth(screenWidth);
        int ph = panelHeight(screenHeight);
        int contentX = px + UiTheme.PADDING;
        int contentW = pw - UiTheme.PADDING * 2;
        int searchY = py + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        searchField.setX(contentX);
        searchField.setY(searchY);
        searchField.setWidth(contentW);
        searchField.setHeight(SEARCH_HEIGHT);

        int top = listTop(screenHeight);
        int viewH = listViewportHeight(screenHeight);
        int trackW = UiScrollArea.scrollbarWidth();
        List<Integer> visibleIndices = visibleEntryIndices();
        List<UiSearchIndex.SearchResult> extraResults = currentSecondaryResults();

        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(totalContentHeight(visibleIndices.size(), extraResults.size()));
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        for (int i = 0; i < allEntries.size(); i++) {
            Entry entry = allEntries.get(i);
            UiToggle toggle = rowToggles.get(i);
            int visiblePos = visibleIndices.indexOf(i);
            int gearSpace = entry.hasDetails() ? GEAR_SIZE + UiTheme.GAP * 2 : 0;
            toggle.setWidth(Math.max(40, contentW - trackW - gearSpace));
            toggle.setHeight(ROW_HEIGHT);
            toggle.setX(contentX);
            if (visiblePos < 0) {
                toggle.setY(top - ROW_HEIGHT * 2);
                toggle.visible = false;
                toggle.active = false;
                continue;
            }
            int rowY = top + visiblePos * ROW_HEIGHT - scrollArea.getScrollOffset();
            toggle.setY(rowY);
        }
        scrollArea.updateWidgetVisibility(contentX, top, contentW - trackW, viewH, rowToggles);
    }

    public void render(GuiGraphicsExtractor context, Font font, int screenWidth, int screenHeight,
                       int mouseX, int mouseY, float delta, List<Entry> latestEntries) {
        if (!open) {
            return;
        }
        syncEnabledStates(latestEntries);
        syncLayout(screenWidth, screenHeight, false);

        int px = panelX(screenWidth);
        int py = panelY(screenHeight);
        int pw = panelWidth(screenWidth);
        int ph = panelHeight(screenHeight);

        UiPanel.drawBackdrop(context, screenWidth, screenHeight);
        UiPanel.drawPanel(context, font, ModTexts.get("cclive.f6.overlay_settings"), px, py, pw, ph, mouseX, mouseY);

        if (searchField != null) {
            searchField.extractRenderState(context, mouseX, mouseY, delta);
        }

        int x = contentX(screenWidth);
        int w = contentWidth(screenWidth);
        int top = listTop(screenHeight);
        int bottom = listBottom(screenHeight);
        int viewH = listViewportHeight(screenHeight);
        int rowWidth = w - UiScrollArea.scrollbarWidth();
        int scroll = scrollArea.getScrollOffset();
        List<Integer> visibleIndices = visibleEntryIndices();
        List<UiSearchIndex.SearchResult> extraResults = currentSecondaryResults();

        context.enableScissor(x, top, x + rowWidth, bottom);
        for (int pos = 0; pos < visibleIndices.size(); pos++) {
            int rowY = top + pos * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= top || rowY >= bottom) {
                continue;
            }
            if (isInside(mouseX, mouseY, x, rowY, rowWidth, ROW_HEIGHT)
                    && scrollArea.isMouseInViewport(mouseX, mouseY, x, top, rowWidth, viewH)) {
                context.fill(x, rowY, x + rowWidth, rowY + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }
        }
        context.disableScissor();

        scrollArea.renderWidgets(context, mouseX, mouseY, delta, x, top, rowWidth, viewH, rowToggles);

        context.enableScissor(x, top, x + w, bottom);
        for (int pos = 0; pos < visibleIndices.size(); pos++) {
            Entry entry = allEntries.get(visibleIndices.get(pos));
            int rowY = top + pos * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= top || rowY >= bottom) {
                continue;
            }
            if (entry.hasDetails()) {
                int gearX = x + w - UiScrollArea.scrollbarWidth() - GEAR_SIZE - 2;
                int gearY = rowY + (ROW_HEIGHT - GEAR_SIZE) / 2;
                drawGearIcon(context, gearX, gearY, GEAR_SIZE);
                if (isInside(mouseX, mouseY, gearX - 1, gearY - 1, GEAR_SIZE + 2, GEAR_SIZE + 2)) {
                    context.fill(gearX - 1, gearY - 1, gearX + GEAR_SIZE + 1, gearY + GEAR_SIZE + 1, 0x40FFFFFF);
                }
            }
        }
        if (!extraResults.isEmpty()) {
            renderSecondarySection(context, font, x, top, bottom, rowWidth, viewH, scroll,
                    mouseX, mouseY, visibleIndices.size(), extraResults);
        }
        context.disableScissor();

        int trackX = x + w - UiScrollArea.scrollbarWidth();
        scrollArea.drawScrollbar(context, trackX, top, viewH);
    }

    public boolean handleMouseClicked(MouseButtonEvent event, boolean doubled,
                                      int screenWidth, int screenHeight,
                                      Consumer<Entry> onOpenDetails,
                                      Supplier<Boolean> superClick) {
        if (!open) {
            return false;
        }
        syncLayout(screenWidth, screenHeight, false);
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());

        int px = panelX(screenWidth);
        int py = panelY(screenHeight);
        int pw = panelWidth(screenWidth);
        int ph = panelHeight(screenHeight);

        if (!isInside(mouseX, mouseY, px, py, pw, ph)) {
            if (button == 0) {
                setOpen(false);
                syncLayout(screenWidth, screenHeight, false);
            }
            return true;
        }

        if (button == 0) {
            if (UiPanel.isCloseHovered(px, py, pw, mouseX, mouseY)) {
                setOpen(false);
                syncLayout(screenWidth, screenHeight, false);
                return true;
            }
            int trackX = contentX(screenWidth) + contentWidth(screenWidth) - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, listTop(screenHeight),
                    listViewportHeight(screenHeight))) {
                syncLayout(screenWidth, screenHeight, false);
                return true;
            }
        }

        if (!scrollArea.isMouseInViewport(mouseX, mouseY, contentX(screenWidth), listTop(screenHeight),
                contentWidth(screenWidth) - UiScrollArea.scrollbarWidth(), listViewportHeight(screenHeight))) {
            rowToggles.forEach(widget -> widget.active = false);
        }

        if (superClick.get()) {
            return true;
        }

        if (button == 0) {
            int x = contentX(screenWidth);
            int top = listTop(screenHeight);
            int rowWidth = contentWidth(screenWidth) - UiScrollArea.scrollbarWidth();
            int viewH = listViewportHeight(screenHeight);
            List<Integer> visibleIndices = visibleEntryIndices();
            int pos = NpcAlertsSettingsScreen.rowIndexAt(
                mouseX, mouseY,
                x, top,
                rowWidth, listBottom(screenHeight),
                ROW_HEIGHT, scrollArea.getScrollOffset(), visibleIndices.size());
            if (pos >= 0) {
                Entry entry = allEntries.get(visibleIndices.get(pos));
                if (entry.hasDetails()) {
                    onOpenDetails.accept(entry);
                    return true;
                }
                // Rows without a settings page do nothing on a row click.
                return true;
            }
            if (scrollArea.isMouseInViewport(mouseX, mouseY, x, top, rowWidth, viewH)) {
                List<UiSearchIndex.SearchResult> extraResults = currentSecondaryResults();
                if (!extraResults.isEmpty()) {
                    int firstExtraY = firstExtraRowOffset(visibleIndices.size());
                    int relY = (int) Math.floor(mouseY - top + scrollArea.getScrollOffset()) - firstExtraY;
                    int extraPos = relY >= 0 ? relY / ROW_HEIGHT : -1;
                    if (extraPos >= 0 && extraPos < extraResults.size()) {
                        Runnable openAction = extraResults.get(extraPos).entry().open();
                        if (openAction != null) {
                            openAction.run();
                        }
                        return true;
                    }
                }
            }
        }
        return true;
    }

    public boolean mouseDragged(MouseButtonEvent event, int screenWidth, int screenHeight) {
        if (!open) {
            return false;
        }
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseDragged(event.x(), event.y(), button, listTop(screenHeight),
                listViewportHeight(screenHeight))) {
            syncLayout(screenWidth, screenHeight, false);
            return true;
        }
        return false;
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        if (!open) {
            return false;
        }
        return scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()));
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double vertical,
                                 int screenWidth, int screenHeight) {
        if (!open) {
            return false;
        }
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, contentX(screenWidth), listTop(screenHeight),
                contentWidth(screenWidth), listViewportHeight(screenHeight))) {
            syncLayout(screenWidth, screenHeight, false);
            return true;
        }
        return false;
    }

    private List<UiSearchIndex.SearchResult> currentSecondaryResults() {
        if (searchQuery == null || searchQuery.isBlank()) {
            return List.of();
        }
        if (!extraIndexLoaded && host != null) {
            extraIndexLoaded = true;
            UiSearchSources.addOverlayListSources(extraIndex, host);
        }
        return UiSearchSources.secondaryResults(extraIndex, searchQuery);
    }

    private static int headingOffset(int widgetCount) {
        return widgetCount * ROW_HEIGHT + (widgetCount > 0 ? UiTheme.GAP : 0);
    }

    private static int firstExtraRowOffset(int widgetCount) {
        return headingOffset(widgetCount) + HEADING_HEIGHT;
    }

    private static int totalContentHeight(int widgetCount, int extraCount) {
        if (extraCount <= 0) {
            return widgetCount * ROW_HEIGHT;
        }
        return firstExtraRowOffset(widgetCount) + extraCount * ROW_HEIGHT;
    }

    private void renderSecondarySection(GuiGraphicsExtractor context, Font font, int x, int top, int bottom,
                                        int rowWidth, int viewH, int scroll, double mouseX, double mouseY,
                                        int widgetCount, List<UiSearchIndex.SearchResult> extraResults) {
        int headingY = top + headingOffset(widgetCount) - scroll;
        if (headingY + HEADING_HEIGHT > top && headingY < bottom) {
            int textY = headingY + (HEADING_HEIGHT - font.lineHeight) / 2;
            context.text(font, "Weitere Treffer", x + 2, textY, UiTheme.ACCENT_HOVER, false);
            context.fill(x + 2, headingY + HEADING_HEIGHT - 2, x + rowWidth - 2,
                    headingY + HEADING_HEIGHT - 1, UiTheme.BORDER);
        }

        int firstExtraY = firstExtraRowOffset(widgetCount);
        for (int pos = 0; pos < extraResults.size(); pos++) {
            int rowY = top + firstExtraY + pos * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= top || rowY >= bottom) {
                continue;
            }
            UiSearchIndex.Entry entry = extraResults.get(pos).entry();
            boolean hovered = isInside(mouseX, mouseY, x, rowY, rowWidth, ROW_HEIGHT)
                    && scrollArea.isMouseInViewport(mouseX, mouseY, x, top, rowWidth, viewH);
            if (hovered) {
                context.fill(x, rowY, x + rowWidth, rowY + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }

            int chevronX = x + rowWidth - 8;
            int chevronY = rowY + (ROW_HEIGHT - 5) / 2;
            drawRightChevron(context, chevronX, chevronY, hovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT);

            String badge = UiSearchSources.rightLabel(entry);
            String shownBadge = trim(font, badge, Math.max(20, rowWidth / 2));
            int badgeW = font.width(shownBadge);
            int badgeX = chevronX - 5 - badgeW;
            int textY = rowY + (ROW_HEIGHT - font.lineHeight) / 2;
            if (!shownBadge.isEmpty()) {
                context.text(font, shownBadge, badgeX, textY, UiTheme.TEXT_MUTED, false);
            }

            int titleX = x + 4;
            int limitX = shownBadge.isEmpty() ? chevronX - 5 : badgeX - 5;
            int maxTitleW = Math.max(0, limitX - titleX);
            String title = entry.title();
            String shownTitle = trim(font, title, maxTitleW);
            context.text(font, shownTitle, titleX, textY, UiTheme.TEXT, false);

            if ((entry.sourceType() == UiSearchIndex.SourceType.F6_WIDGET
                    || entry.sourceType() == UiSearchIndex.SourceType.CONFIG_OPTION)
                    && !entry.path().isBlank()) {
                int usedW = font.width(shownTitle);
                int pathX = titleX + usedW;
                int remainingW = limitX - pathX;
                if (remainingW > 18) {
                    String suffix = trim(font, " · " + entry.path(), remainingW);
                    if (!suffix.isEmpty()) {
                        context.text(font, suffix, pathX, textY, UiTheme.TEXT_MUTED, false);
                    }
                }
            }
        }
    }

    private static void drawRightChevron(GuiGraphicsExtractor context, int x, int y, int color) {
        context.fill(x + 1, y, x + 2, y + 5, color);
        context.fill(x + 2, y + 1, x + 3, y + 4, color);
        context.fill(x + 3, y + 2, x + 4, y + 3, color);
    }

    private static String trim(Font font, String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisW = font.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return font.plainSubstrByWidth(value, maxWidth);
        }
        return font.plainSubstrByWidth(value, maxWidth - ellipsisW) + ellipsis;
    }

    private List<Integer> visibleEntryIndices() {
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < allEntries.size(); i++) {
            if (UiSearchField.matches(searchQuery, allEntries.get(i).displayName())) {
                indices.add(i);
            }
        }
        return indices;
    }

    private static int panelWidth(int screenWidth) {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, screenWidth);
    }

    private static int panelHeight(int screenHeight) {
        return UiPanel.fitSize(PANEL_PREFERRED_HEIGHT, screenHeight);
    }

    private static int panelX(int screenWidth) {
        return UiPanel.centeredOrigin(screenWidth, panelWidth(screenWidth));
    }

    private static int panelY(int screenHeight) {
        return UiPanel.centeredOrigin(screenHeight, panelHeight(screenHeight));
    }

    private static int contentX(int screenWidth) {
        return panelX(screenWidth) + UiTheme.PADDING;
    }

    private static int contentWidth(int screenWidth) {
        return panelWidth(screenWidth) - UiTheme.PADDING * 2;
    }

    private static int listTop(int screenHeight) {
        return panelY(screenHeight) + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + SEARCH_HEIGHT + UiTheme.GAP;
    }

    private static int listBottom(int screenHeight) {
        return panelY(screenHeight) + panelHeight(screenHeight) - UiTheme.PADDING;
    }

    private static int listViewportHeight(int screenHeight) {
        return Math.max(0, listBottom(screenHeight) - listTop(screenHeight));
    }

    private static void drawGearIcon(GuiGraphicsExtractor context, int x, int y, int size) {
        try {
            context.blit(
                RenderPipelines.GUI_TEXTURED,
                SETTINGS_ICON,
                x, y,
                0.0f, 0.0f,
                size, size,
                size, size
            );
        } catch (Exception e) {
            context.outline(x, y, size, size, UiTheme.TEXT);
            for (int i = 0; i < size; i++) {
                context.fill(x + i, y + i, x + i + 1, y + i + 1, UiTheme.TEXT);
                context.fill(x + size - 1 - i, y + i, x + size - i, y + i + 1, UiTheme.TEXT);
            }
        }
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
