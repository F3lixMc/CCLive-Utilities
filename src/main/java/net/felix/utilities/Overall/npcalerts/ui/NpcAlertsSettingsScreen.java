package net.felix.utilities.Overall.npcalerts.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.CCLiveUtilities;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.editor.OverlayEditorScreen;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Screen für NPC Alerts-Einstellungen
 * Ähnlich wie das Overlay-Settings-Menü
 */
public class NpcAlertsSettingsScreen extends Screen {

    private static final int TOP_SETTINGS_CHECKBOX_ROWS = 2; // „Overlays Ein/Aus“ + „Gesamt Overlay Hintergrund“
    private static final String OVERLAYS_MASTER_TOGGLE_LABEL = "Overlays Ein/Aus";
    private static final String MAIN_BACKGROUND_LABEL = "Gesamt Overlay Hintergrund";

    private static final int PANEL_PREFERRED_WIDTH = 320;
    private static final int PANEL_PREFERRED_HEIGHT = 360;
    private static final int ROW_HEIGHT = UiTheme.ROW;
    private static final int SEARCH_HEIGHT = 20;
    private static final int GEAR_SIZE = 12;
    private static final int CLOSE_BUTTON_SIZE = 12;
    private static final int GLOBAL_ROW = 0;
    private static final int MAIN_BACKGROUND_ROW = 1;
    private static final int FIRST_ENTRY_ROW = 2;
    // Buttons des OverlayEditorScreen: 4 Buttons à 80 px mit 10 px Abstand
    private static final int PARENT_BUTTON_WIDTH = 80;
    private static final int PARENT_BUTTON_HEIGHT = 20;
    private static final int PARENT_BUTTON_SPACING = 10;
    private static final int PARENT_BUTTONS_TOTAL_WIDTH = 4 * PARENT_BUTTON_WIDTH + 3 * PARENT_BUTTON_SPACING;

    // Settings Icon Identifier
    private static final Identifier SETTINGS_ICON = Identifier.fromNamespaceAndPath(CCLiveUtilities.MOD_ID, "textures/alert_icons/alert_icons_settings.png");

    private final Screen parent;
    private final UiScrollArea scrollArea = new UiScrollArea();
    private UiSearchField searchField;
    private List<NpcAlertsEntry> entries;
    private final List<RowDef> allRows = new ArrayList<>();
    private final List<UiToggle> rowToggles = new ArrayList<>();
    private String searchQuery = "";

    public record DetailRow(String displayName, String configKey) {
    }

    public NpcAlertsSettingsScreen(Screen parent) {
        super(Component.literal("NPC Alerts Settings"));
        this.parent = parent;
    }

    public Screen parent() {
        return parent;
    }

    /** Returns every row that has a dedicated detail settings page. */
    public static List<DetailRow> detailRows() {
        List<NpcAlertsEntry> built = buildEntries();
        List<DetailRow> rows = new ArrayList<>(built.size());
        for (NpcAlertsEntry entry : built) {
            rows.add(new DetailRow(entry.displayName(), entry.configKey()));
        }
        return rows;
    }

    private static List<NpcAlertsEntry> buildEntries() {
        List<NpcAlertsEntry> list = new ArrayList<>();
        list.add(new NpcAlertsEntry("Forschung", "forschung", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsForschung,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsForschung = val));
        list.add(new NpcAlertsEntry("Amboss Kapazität", "amboss", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsAmboss,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsAmboss = val));
        list.add(new NpcAlertsEntry("Schmelzofen Kapazität", "schmelzofen", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsSchmelzofen,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsSchmelzofen = val));
        list.add(new NpcAlertsEntry("Jäger Kapazität", "jaeger", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsJaeger,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsJaeger = val));
        list.add(new NpcAlertsEntry("Seelen Kapazität", "seelen", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsSeelen,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsSeelen = val));
        list.add(new NpcAlertsEntry("Essenzen Kapazität", "essenzen", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsEssenzen,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsEssenzen = val));
        list.add(new NpcAlertsEntry("Kombo Kiste", "komboKiste", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsKomboKiste,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsKomboKiste = val));
        list.add(new NpcAlertsEntry("Machtkristalle", "machtkristalle", () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalle,
            val -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalle = val));
        list.add(new NpcAlertsEntry("Recycler", "recycler",
            () -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot1 ||
                  CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot2 ||
                  CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot3,
            val -> {
                CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot1 = val;
                CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot2 = val;
                CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot3 = val;
            }));
        return list;
    }

    @Override
    protected void init() {
        super.init();

        // Erstelle Einträge
        entries = buildEntries();

        allRows.clear();
        allRows.add(new RowDef(GLOBAL_ROW, OVERLAYS_MASTER_TOGGLE_LABEL, null));
        allRows.add(new RowDef(MAIN_BACKGROUND_ROW, MAIN_BACKGROUND_LABEL, null));
        for (int i = 0; i < entries.size(); i++) {
            NpcAlertsEntry entry = entries.get(i);
            allRows.add(new RowDef(FIRST_ENTRY_ROW + i, entry.displayName(), entry));
        }

        if (searchField == null) {
            searchField = new UiSearchField(this.font, 0, 0, 10, SEARCH_HEIGHT, Component.literal("Suche"));
            searchField.setPlaceholder("Suchen...");
            searchField.setResponder(value -> {
                searchQuery = value == null ? "" : value;
                scrollArea.setScrollOffset(0);
                syncToggleLayout();
            });
        }

        ensureToggleWidgets();
        layoutWidgets();
    }

    private void ensureToggleWidgets() {
        if (rowToggles.size() == allRows.size()) {
            for (int i = 0; i < allRows.size(); i++) {
                RowDef row = allRows.get(i);
                UiToggle toggle = rowToggles.get(i);
                toggle.setMessage(Component.literal(row.label()));
                toggle.setValue(rowEnabled(row), false);
            }
            return;
        }
        rowToggles.clear();
        for (RowDef row : allRows) {
            UiToggle toggle = new UiToggle(0, 0, 10, ROW_HEIGHT, Component.literal(row.label()), rowEnabled(row), value -> onToggleChanged(row, value));
            rowToggles.add(toggle);
        }
    }

    private void layoutWidgets() {
        clearWidgets();
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int contentX = px + UiTheme.PADDING;
        int contentW = pw - UiTheme.PADDING * 2;
        int searchY = py + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        searchField.setX(contentX);
        searchField.setY(searchY);
        searchField.setWidth(contentW);
        searchField.setHeight(SEARCH_HEIGHT);
        addRenderableWidget(searchField);

        syncToggleLayout();
        for (UiToggle toggle : rowToggles) {
            addWidget(toggle);
        }
    }

    private void syncToggleLayout() {
        List<RowDef> visible = visibleRows();
        scrollArea.setViewHeight(listViewportHeight());
        scrollArea.setContentHeight(visible.size() * ROW_HEIGHT);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int top = listTop();
        int bottom = listBottom();
        int contentX = contentX();
        int contentW = contentWidth();
        int trackW = UiScrollArea.scrollbarWidth();
        for (int i = 0; i < allRows.size(); i++) {
            RowDef row = allRows.get(i);
            UiToggle toggle = rowToggles.get(i);
            int visibleIndex = indexOfVisibleRow(visible, row);
            int gearSpace = row.entry() != null ? GEAR_SIZE + UiTheme.GAP * 2 : 0;
            toggle.setWidth(contentW - trackW - gearSpace);
            toggle.setHeight(ROW_HEIGHT);
            toggle.setX(contentX);
            if (visibleIndex < 0) {
                // Keep filtered-out widgets out of the viewport so they are neither drawn nor clickable.
                toggle.setY(top - ROW_HEIGHT * 2);
                toggle.visible = false;
                toggle.active = false;
                toggle.setValue(rowEnabled(row), false);
                continue;
            }
            int rowY = top + visibleIndex * ROW_HEIGHT - scrollArea.getScrollOffset();
            toggle.setY(rowY);
            toggle.setValue(rowEnabled(row), false);
        }
        scrollArea.updateWidgetVisibility(contentX, top, contentW - trackW, listViewportHeight(), rowToggles);
    }

    private int indexOfVisibleRow(List<RowDef> visible, RowDef row) {
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).index() == row.index()) {
                return i;
            }
        }
        return -1;
    }

    private void onToggleChanged(RowDef row, boolean value) {
        var config = CCLiveUtilitiesConfig.HANDLER.instance();
        if (row.index() == GLOBAL_ROW) {
            boolean enable = value;
            if (enable) config.npcAlertsUtilityEnabled = true;
            config.npcAlertsOverlaysVisible = enable;
            saveAndRefreshParent();
            syncToggleLayout();
            return;
        }
        if (row.index() == MAIN_BACKGROUND_ROW) {
            config.npcAlertsMainOverlayShowBackground = value;
            saveAndRefreshParent();
            syncToggleLayout();
            return;
        }
        if (row.entry() != null) {
            row.entry().setEnabled().accept(value);
            saveAndRefreshParent();
            syncToggleLayout();
        }
    }

    private int panelWidth() {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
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

    private int listTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + SEARCH_HEIGHT + UiTheme.GAP;
    }

    private int listBottom() {
        return panelY() + panelHeight() - UiTheme.PADDING;
    }

    private int listViewportHeight() {
        return Math.max(0, listBottom() - listTop());
    }

    private int contentX() {
        return panelX() + UiTheme.PADDING;
    }

    private int contentWidth() {
        return panelWidth() - UiTheme.PADDING * 2;
    }

    private List<RowDef> visibleRows() {
        List<RowDef> rows = new ArrayList<>();
        addIfMatches(rows, new RowDef(GLOBAL_ROW, OVERLAYS_MASTER_TOGGLE_LABEL, null));
        addIfMatches(rows, new RowDef(MAIN_BACKGROUND_ROW, MAIN_BACKGROUND_LABEL, null));
        for (int i = 0; i < entries.size(); i++) {
            NpcAlertsEntry entry = entries.get(i);
            addIfMatches(rows, new RowDef(FIRST_ENTRY_ROW + i, entry.displayName(), entry));
        }
        return rows;
    }

    private void addIfMatches(List<RowDef> rows, RowDef row) {
        if (UiSearchField.matches(searchQuery, row.label())) {
            rows.add(row);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        // Render the previous screen in the background if it exists
        if (parent != null) {
            parent.extractRenderState(context, mouseX, mouseY, delta);
        }

        // Render very transparent background overlay
        context.fill(0, 0, width, height, 0x20000000);

        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, "NPC Alerts Einstellungen", panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        syncToggleLayout();
        super.extractRenderState(context, mouseX, mouseY, delta);
        drawRowHoverBackgrounds(context, mouseX, mouseY);
        scrollArea.renderWidgets(context, mouseX, mouseY, delta, contentX(), listTop(), contentWidth() - UiScrollArea.scrollbarWidth(), listViewportHeight(), rowToggles);

        renderRows(context, mouseX, mouseY);
    }

    private void drawRowHoverBackgrounds(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        List<RowDef> rows = visibleRows();
        int x = contentX();
        int w = contentWidth();
        int top = listTop();
        int bottom = listBottom();
        int scroll = scrollArea.getScrollOffset();
        int rowWidth = w - UiScrollArea.scrollbarWidth();
        context.enableScissor(x, top, x + rowWidth, bottom);
        for (int i = 0; i < rows.size(); i++) {
            int rowY = top + i * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= top || rowY >= bottom) {
                continue;
            }
            if (isInside(mouseX, mouseY, x, rowY, rowWidth, ROW_HEIGHT)) {
                context.fill(x, rowY, x + rowWidth, rowY + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }
        }
        context.disableScissor();
    }

    private void renderRows(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        List<RowDef> rows = visibleRows();
        int x = contentX();
        int w = contentWidth();
        int top = listTop();
        int bottom = listBottom();
        int viewportH = listViewportHeight();
        int scroll = scrollArea.getScrollOffset();

        context.enableScissor(x, top, x + w, bottom);
        for (int i = 0; i < rows.size(); i++) {
            int rowY = top + i * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= top || rowY >= bottom) {
                continue;
            }
            drawRow(context, mouseX, mouseY, rows.get(i), x, rowY, w);
        }
        context.disableScissor();

        int trackX = x + w - UiScrollArea.scrollbarWidth();
        scrollArea.drawScrollbar(context, trackX, top, viewportH);
    }

    private void drawRow(GuiGraphicsExtractor context, int mouseX, int mouseY, RowDef row, int x, int rowY, int w) {
        if (row.entry() != null) {
            int gearX = x + w - UiScrollArea.scrollbarWidth() - GEAR_SIZE - 2;
            int gearY = rowY + (ROW_HEIGHT - GEAR_SIZE) / 2;
            drawGearIcon(context, gearX, gearY, GEAR_SIZE);
            if (isInside(mouseX, mouseY, gearX - 1, gearY - 1, GEAR_SIZE + 2, GEAR_SIZE + 2)) {
                context.fill(gearX - 1, gearY - 1, gearX + GEAR_SIZE + 1, gearY + GEAR_SIZE + 1, 0x40FFFFFF);
            }
        }
    }

    private boolean rowEnabled(RowDef row) {
        var config = CCLiveUtilitiesConfig.HANDLER.instance();
        if (row.index() == GLOBAL_ROW) {
            return config.npcAlertsUtilityEnabled && config.npcAlertsOverlaysVisible;
        }
        if (row.index() == MAIN_BACKGROUND_ROW) {
            return config.npcAlertsMainOverlayShowBackground;
        }
        return row.entry() != null && row.entry().isEnabled().get();
    }

    // ------------------------------------------------------------------ Klicks

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = net.felix.utilities.Other.keybinding.KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
                onClose();
                return true;
            }

            // Klick auf einen Button im Parent-Screen (OverlayEditorScreen)?
            boolean insidePanel = isInside(mouseX, mouseY, panelX(), panelY(), panelWidth(), panelHeight());
            if (!insidePanel && isOverParentButtons(mouseX, mouseY)) {
                // Wenn es nicht der "NPC Alerts" Button ist, diesen Screen schließen, bevor der Klick weitergeleitet wird
                if (!isOverParentNpcAlertsButton(mouseX)) {
                    onClose();
                }
                if (parent instanceof OverlayEditorScreen) {
                    return parent.mouseClicked(event, doubled);
                }
            }

            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, listTop(), listViewportHeight())) {
                return true;
            }
        }
        // Half-scrolled rows must not react outside the list; the next frame restores the state.
        if (!scrollArea.isMouseInViewport(event.x(), event.y(), contentX(), listTop(), contentWidth(), listViewportHeight())) {
            rowToggles.forEach(widget -> widget.active = false);
        }
        if (super.mouseClicked(event, doubled)) {
            return true;
        }
        if (button == 0 && handleRowClick(mouseX, mouseY)) {
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        int button = net.felix.utilities.Other.keybinding.KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseDragged(event.x(), event.y(), button, listTop(), listViewportHeight())) {
            syncToggleLayout();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = net.felix.utilities.Other.keybinding.KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseReleased(button)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listViewportHeight())) {
            syncToggleLayout();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private int parentButtonsStartX() {
        return width / 2 - PARENT_BUTTONS_TOTAL_WIDTH / 2;
    }

    /** Alle 4 Buttons des OverlayEditorScreen (bei height - 30, Höhe 20, Breite 80, Abstand 10). */
    private boolean isOverParentButtons(double mouseX, double mouseY) {
        return isInside(mouseX, mouseY, parentButtonsStartX(), height - 30, PARENT_BUTTONS_TOTAL_WIDTH, PARENT_BUTTON_HEIGHT);
    }

    /** Der zweite Button des Parents ist "NPC Alerts". */
    private boolean isOverParentNpcAlertsButton(double mouseX) {
        int npcAlertsButtonX = parentButtonsStartX() + PARENT_BUTTON_WIDTH + PARENT_BUTTON_SPACING;
        return mouseX >= npcAlertsButtonX && mouseX <= npcAlertsButtonX + PARENT_BUTTON_WIDTH;
    }

    /**
     * Returns the index of the visible row at the given mouse coordinates, or -1 if outside the list.
     */
    public static int rowIndexAt(double mouseX, double mouseY, int listX, int listTop, int listWidth, int listBottom,
                                 int rowHeight, int scrollOffset, int rowCount) {
        if (rowHeight <= 0 || rowCount <= 0 || listWidth <= 0 || listBottom <= listTop) {
            return -1;
        }
        if (mouseX < listX || mouseX >= listX + listWidth || mouseY < listTop || mouseY >= listBottom) {
            return -1;
        }
        int index = (int) Math.floor((mouseY - listTop + scrollOffset) / rowHeight);
        return index >= 0 && index < rowCount ? index : -1;
    }

    private boolean handleRowClick(double mouseX, double mouseY) {
        List<RowDef> rows = visibleRows();
        int index = rowIndexAt(mouseX, mouseY, contentX(), listTop(),
            contentWidth() - UiScrollArea.scrollbarWidth(), listBottom(),
            ROW_HEIGHT, scrollArea.getScrollOffset(), rows.size());
        if (index < 0) {
            return false;
        }
        RowDef row = rows.get(index);
        if (row.entry() == null) {
            // Rows without a settings page do nothing on a row click.
            return false;
        }
        // Detail-Screen für diese Information öffnen
        if (minecraft != null) {
            minecraft.gui.setScreen(new NpcAlertsDetailScreen(this, row.entry().displayName(), row.entry().configKey()));
        }
        return true;
    }

    private void saveAndRefreshParent() {
        CCLiveUtilitiesConfig.HANDLER.save();
        refreshParentOverlays();
    }

    /** Aktualisiert den Overlay-Editor-Screen, wenn er geöffnet ist. */
    private void refreshParentOverlays() {
        if (parent instanceof OverlayEditorScreen) {
            ((OverlayEditorScreen) parent).refreshOverlays();
        }
    }

    @Override
    public void onClose() {
        refreshParentOverlays();

        if (minecraft != null) {
            minecraft.gui.setScreen(parent);
        }
    }

    // ------------------------------------------------------------------ Zeichenhelfer

    /**
     * Zeichnet das Settings-Icon (Zahnräder)
     */
    private void drawGearIcon(GuiGraphicsExtractor context, int x, int y, int size) {
        try {
            // Zeichne das Settings-Icon aus der Textur
            context.blit(
                RenderPipelines.GUI_TEXTURED,
                SETTINGS_ICON,
                x, y,
                0.0f, 0.0f,
                size, size,
                size, size
            );
        } catch (Exception e) {
            // Fallback: Zeichne ein einfaches Zahnrad-Icon als gefüllte Formen
            // Äußerer Rahmen
            context.outline(x, y, size, size, 0xFFFFFFFF);

            // Diagonale Linien (als gefüllte Rechtecke)
            int lineWidth = 1;
            // Hauptdiagonale
            for (int i = 0; i < size; i++) {
                int px = x + i;
                int py = y + i;
                if (px < x + size && py < y + size) {
                    context.fill(px, py, px + lineWidth, py + lineWidth, 0xFFFFFFFF);
                }
            }
            // Nebendiagonale
            for (int i = 0; i < size; i++) {
                int px = x + size - 1 - i;
                int py = y + i;
                if (px >= x && py < y + size) {
                    context.fill(px, py, px + lineWidth, py + lineWidth, 0xFFFFFFFF);
                }
            }

            // Horizontal und vertikal
            int centerX = x + size / 2;
            int centerY = y + size / 2;
            context.fill(centerX - 1, y, centerX + 1, y + size, 0xFFFFFFFF);
            context.fill(x, centerY - 1, x + size, centerY + 1, 0xFFFFFFFF);
        }
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int rectWidth, int rectHeight) {
        return mouseX >= x && mouseX < x + rectWidth && mouseY >= y && mouseY < y + rectHeight;
    }

    private record RowDef(int index, String label, NpcAlertsEntry entry) {
    }
}
