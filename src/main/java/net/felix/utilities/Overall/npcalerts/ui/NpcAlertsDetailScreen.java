package net.felix.utilities.Overall.npcalerts.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.editor.OverlayEditorScreen;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.keybinding.NumericFieldInput;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getMachtkristallSlotSeparate;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getMachtkristalleSlotEnabled;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getRecyclerSlotEnabled;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getRecyclerSlotSeparate;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getSeparateOverlay;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getShowBackground;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getShowIcon;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getShowMachtkristalleLevel;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getShowPercent;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getShowScreenMessage;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getShowScreenMessageWhenOverlayDisabled;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.getWarnPercent;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setMachtkristallSlotSeparate;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setMachtkristalleSlotEnabled;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setRecyclerSlotEnabled;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setRecyclerSlotSeparate;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setSeparateOverlay;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setShowBackground;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setShowIcon;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setShowMachtkristalleLevel;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setShowScreenMessage;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setShowScreenMessageWhenOverlayDisabled;
import static net.felix.utilities.Overall.npcalerts.config.AlertConfigStore.setWarnPercent;
import static net.felix.utilities.Overall.npcalerts.ui.AlertColorOptions.createColorConfigScreen;

/**
 * Detail-Screen für einzelne NPC Alerts-Einstellungen auf dem gemeinsamen UI-Kit.
 */
public class NpcAlertsDetailScreen extends Screen {

    private static final int PANEL_PREFERRED_WIDTH = 320;
    private static final int PANEL_MAX_HEIGHT = 360;
    private static final int ROW_HEIGHT = UiTheme.ROW;
    private static final int BUTTON_HEIGHT = UiTheme.BUTTON_HEIGHT;
    private static final int INPUT_WIDTH = 100;
    private static final int INPUT_HEIGHT = 18;
    private static final int SLOT_COUNT = 3;

    private static final String BACKGROUND_LABEL = "Hintergrund anzeigen";
    private static final String SCREEN_MESSAGE_LABEL = "Bildschirm-Nachricht";
    private static final String SCREEN_MESSAGE_WHEN_DISABLED_LABEL =
        "Bildschirm-Nachricht bei deaktiviertem Alert Overlay";
    private static final String LEVEL_LABEL = "Level anzeigen";

    private static final Set<String> ICON_OPTION_KEYS = Set.of(
        "forschung", "amboss", "schmelzofen", "seelen", "essenzen", "jaeger", "komboKiste", "machtkristalle",
        "recycler", "recyclerSlot1", "recyclerSlot2", "recyclerSlot3");

    private static final Set<String> PERCENT_KEYS = Set.of(
        "forschung", "amboss", "schmelzofen", "jaeger", "seelen", "essenzen",
        "recycler", "recyclerSlot1", "recyclerSlot2", "recyclerSlot3", "machtkristalle");

    private static final Set<String> RECYCLER_KEYS = Set.of("recycler", "recyclerSlot1", "recyclerSlot2", "recyclerSlot3");

    private final Screen parent;
    private final String infoName;
    private final String configKey;

    private final UiScrollArea scrollArea = new UiScrollArea();
    private final List<RowEntry> rows = new ArrayList<>();
    private final List<AbstractWidget> scrollWidgets = new ArrayList<>();

    private String warnPercentInput = ""; // Warn-Prozentwert oder Kombo-Zielwert
    private final NumericFieldInput.State warnField = new NumericFieldInput.State();
    private boolean isEditingWarnPercent = false;
    private int totalContentHeight;

    public NpcAlertsDetailScreen(Screen parent, String infoName, String configKey) {
        super(Component.literal("NPC Alerts Detail Settings"));
        this.parent = parent;
        this.infoName = infoName;
        this.configKey = configKey;
    }

    private boolean isMachtkristalleKey() {
        return "machtkristalle".equals(configKey);
    }

    private boolean isRecyclerFamilyKey() {
        return RECYCLER_KEYS.contains(configKey);
    }

    private boolean hasSlotCheckboxes() {
        return isMachtkristalleKey() || isRecyclerFamilyKey();
    }

    private String getPercentCheckboxLabel() {
        return isMachtkristalleKey() ? "Prozentwert über 100%" : "Prozente anzeigen";
    }

    private void clampMachtkristallWarnPercentIfNeeded() {
        if (!isMachtkristalleKey()
            || CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristallePercentOver100) {
            return;
        }
        double warn = CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleWarnPercent;
        if (warn > 100) {
            CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleWarnPercent = 100;
            warnPercentInput = "100";
        }
    }

    private boolean isMachtkristallWarnCappedAt100() {
        return isMachtkristalleKey()
            && !CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristallePercentOver100;
    }

    @Override
    protected void init() {
        super.init();

        if ("komboKiste".equals(configKey)) {
            int z = CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsKomboKisteZielwert;
            if (z < 1) {
                z = 1;
            }
            warnPercentInput = String.valueOf(z);
        } else if ("forschung".equals(configKey)) {
            int warnValue = CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsForschungWarnValue;
            warnPercentInput = warnValue >= 0 ? String.valueOf(warnValue) : "";
        } else {
            clampMachtkristallWarnPercentIfNeeded();
            double currentWarnPercent = getWarnPercent(configKey);
            if (currentWarnPercent >= 0) {
                warnPercentInput = String.valueOf((int) Math.round(currentWarnPercent));
            } else {
                warnPercentInput = "";
            }
        }

        rebuildRows();
    }

    private void rebuildRows() {
        clearWidgets();
        rows.clear();
        scrollWidgets.clear();

        int y = 0;
        y = addToggleRow(y, BACKGROUND_LABEL,
            () -> getShowBackground(configKey),
            val -> {
                setShowBackground(configKey, val);
                saveConfig();
            });
        y = addToggleRow(y, SCREEN_MESSAGE_LABEL,
            () -> getShowScreenMessage(configKey),
            val -> {
                setShowScreenMessage(configKey, val);
                saveConfig();
            });
        y = addToggleRow(y, SCREEN_MESSAGE_WHEN_DISABLED_LABEL,
            () -> getShowScreenMessageWhenOverlayDisabled(configKey),
            val -> {
                setShowScreenMessageWhenOverlayDisabled(configKey, val);
                saveConfig();
            });

        boolean supportsPercent = PERCENT_KEYS.contains(configKey);
        if (supportsPercent) {
            y = addToggleRow(y, getPercentCheckboxLabel(),
                () -> getShowPercent(configKey),
                val -> {
                    setShowPercent(val);
                    saveConfig();
                    syncToggleStates();
                });
            if (isMachtkristalleKey()) {
                y = addToggleRow(y, LEVEL_LABEL,
                    () -> getShowMachtkristalleLevel(configKey),
                    val -> {
                        setShowMachtkristalleLevel(configKey, val);
                        saveConfig();
                    });
            }
            y += UiTheme.GAP;
            if ("forschung".equals(configKey)) {
                y = addWarnInputRow(y, 80, "Warnen ab:", "", "(Leer = deaktiviert, 0-23)");
            } else {
                y = addWarnInputRow(y, 80, "Warnen ab %:", "%", "(Leer lassen oder -1 = deaktiviert)");
            }
        } else if ("komboKiste".equals(configKey)) {
            y += UiTheme.GAP;
            y = addWarnInputRow(y, 125, "Zielwert (rechts):", "", "Warnung bei Erreichen oder darüber (min. 1)");
        } else {
            y += UiTheme.GAP;
            rows.add(new NoteRow(y, ROW_HEIGHT, "Keine zusätzlichen Einstellungen verfügbar"));
            y += ROW_HEIGHT;
        }

        y += UiTheme.GAP;
        if (ICON_OPTION_KEYS.contains(configKey)) {
            y = addToggleRow(y, "Icon anzeigen",
                () -> getShowIcon(configKey),
                val -> {
                    setShowIcon(configKey, val);
                    saveConfig();
                });
            y += UiTheme.GAP;
        }

        y = addButtonRow(y, "Farben", () -> {
            if (minecraft != null) {
                minecraft.gui.setScreen(createColorConfigScreen(this, configKey));
            }
        });
        y += UiTheme.GAP;

        y = addToggleRow(y, "Separates Overlay",
            () -> getSeparateOverlay(configKey),
            val -> {
                setSeparateOverlay(configKey, resolveOverlayEditorParent(), val);
                saveConfig();
                rebuildRows();
            });

        if ("amboss".equals(configKey)) {
            CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
            y += UiTheme.GAP;
            y = addToggleRow(y, "Slot 2 anzeigen",
                () -> config.showNpcAlertsAmbossSlot2,
                val -> {
                    config.showNpcAlertsAmbossSlot2 = val;
                    saveConfig();
                    refreshEditorOverlays();
                });
            if (getSeparateOverlay(configKey)) {
                y = addToggleRow(y, "Slot 2 Einzeln",
                    () -> config.npcAlertsAmbossSlot2Separate,
                    val -> {
                        config.npcAlertsAmbossSlot2Separate = val;
                        saveConfig();
                        refreshEditorOverlays();
                    });
            }
        } else if (hasSlotCheckboxes()) {
            y += UiTheme.GAP;
            for (int slot = 0; slot < SLOT_COUNT; slot++) {
                final int slotIndex = slot;
                y = addToggleRow(y, slotEnabledLabel(slotIndex),
                    () -> isSlotEnabled(slotIndex),
                    val -> {
                        setSlotEnabled(slotIndex, val);
                        saveConfig();
                    });
            }
            if (getSeparateOverlay(configKey)) {
                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    final int slotIndex = slot;
                    y = addToggleRow(y, slotSeparateLabel(slotIndex),
                        () -> isSlotSeparate(slotIndex),
                        val -> {
                            setSlotSeparate(slotIndex, val);
                            saveConfig();
                            refreshEditorOverlays();
                        });
                }
            }
        }

        totalContentHeight = y;
        for (AbstractWidget widget : scrollWidgets) {
            addWidget(widget);
        }
        syncRowLayout();
    }

    private int addToggleRow(int y, String label, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        UiToggle toggle = new UiToggle(0, 0, 10, ROW_HEIGHT, Component.literal(label), getter.get(), setter);
        rows.add(new WidgetRow(y, ROW_HEIGHT, toggle, getter, true));
        scrollWidgets.add(toggle);
        return y + ROW_HEIGHT;
    }

    private int addButtonRow(int y, String label, Runnable onPress) {
        UiButton button = new UiButton(0, 0, 10, BUTTON_HEIGHT, Component.literal(label), UiButton.Variant.NORMAL, onPress);
        rows.add(new WidgetRow(y, BUTTON_HEIGHT, button, null, false));
        scrollWidgets.add(button);
        return y + BUTTON_HEIGHT;
    }

    private int addWarnInputRow(int y, int fieldOffset, String label, String suffix, String hint) {
        int height = INPUT_HEIGHT + 4 + this.font.lineHeight + 4;
        rows.add(new WarnInputRow(y, height, fieldOffset, label, suffix, hint));
        return y + height;
    }

    private void syncToggleStates() {
        for (RowEntry row : rows) {
            if (row instanceof WidgetRow widgetRow && widgetRow.widget instanceof UiToggle toggle && widgetRow.state != null) {
                toggle.setValue(widgetRow.state.get(), false);
            }
        }
    }

    private void syncRowLayout() {
        int viewH = listViewportHeight();
        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(totalContentHeight);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int x = contentX();
        int top = listTop();
        int w = rowWidth();
        int scroll = scrollArea.getScrollOffset();

        for (RowEntry row : rows) {
            if (row instanceof WidgetRow widgetRow) {
                widgetRow.widget.setX(x);
                widgetRow.widget.setY(top + widgetRow.yOffset - scroll);
                widgetRow.widget.setWidth(w);
                widgetRow.widget.setHeight(widgetRow.height);
            }
        }
        scrollArea.updateWidgetVisibility(x, top, w, viewH, scrollWidgets);
    }

    private int panelWidth() {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
    }

    private int desiredPanelHeight() {
        int chrome = UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING * 2;
        return Math.max(chrome + ROW_HEIGHT, chrome + totalContentHeight);
    }

    private int panelHeight() {
        return Math.min(desiredPanelHeight(), UiPanel.fitSize(PANEL_MAX_HEIGHT, this.height));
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
        return panelWidth() - UiTheme.PADDING * 2;
    }

    private int rowWidth() {
        return Math.max(40, contentWidth() - UiScrollArea.scrollbarWidth() - 2);
    }

    private int listTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int listBottom() {
        return panelY() + panelHeight() - UiTheme.PADDING;
    }

    private int listViewportHeight() {
        return Math.max(0, listBottom() - listTop());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (parent != null) {
            parent.extractRenderState(context, mouseX, mouseY, delta);
        }

        context.fill(0, 0, width, height, 0x20000000);
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, infoName + " - Einstellungen",
            panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        syncRowLayout();
        super.extractRenderState(context, mouseX, mouseY, delta);

        int x = contentX();
        int top = listTop();
        int bottom = listBottom();
        int w = rowWidth();
        int viewH = listViewportHeight();
        int scroll = scrollArea.getScrollOffset();

        context.enableScissor(x, top, x + w, bottom);
        for (RowEntry row : rows) {
            int rowY = top + row.yOffset - scroll;
            if (!scrollArea.isRowVisible(rowY, rowY + row.height, top, bottom)) {
                continue;
            }
            if (row instanceof WidgetRow widgetRow && widgetRow.hoverHighlight
                    && isInside(mouseX, mouseY, x, rowY, w, row.height)
                    && scrollArea.isMouseInViewport(mouseX, mouseY, x, top, w, viewH)) {
                context.fill(x, rowY, x + w, rowY + row.height, UiTheme.SURFACE_HOVER);
            } else if (row instanceof WarnInputRow inputRow) {
                drawNumberInput(context, mouseX, mouseY, x, rowY, w, inputRow);
            } else if (row instanceof NoteRow noteRow) {
                int textY = rowY + (noteRow.height - this.font.lineHeight) / 2;
                context.text(this.font, noteRow.text, x, textY, UiTheme.TEXT_MUTED, false);
            }
        }
        context.disableScissor();

        scrollArea.renderWidgets(context, mouseX, mouseY, delta, x, top, w, viewH, scrollWidgets);

        int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
        scrollArea.drawScrollbar(context, trackX, top, viewH);
    }

    /**
     * Label, Eingabefeld (mit Cursor-Blinken beim Bearbeiten), optionalem Suffix hinter dem Wert
     * (nur wenn ein Wert eingegeben ist) und grauem Hinweis darunter.
     */
    private void drawNumberInput(GuiGraphicsExtractor context, int mouseX, int mouseY,
                                 int x, int y, int rowW, WarnInputRow row) {
        context.text(this.font, row.label, x, y + (INPUT_HEIGHT - this.font.lineHeight) / 2, UiTheme.TEXT, false);
        int fieldX = warnFieldX(x, rowW, row);
        int fieldW = warnFieldWidth(x, rowW, fieldX);
        boolean hovered = isInside(mouseX, mouseY, fieldX, y, fieldW, INPUT_HEIGHT);
        int bg = (isEditingWarnPercent || hovered) ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE;
        int border = isEditingWarnPercent ? UiTheme.ACCENT : UiTheme.BORDER;
        context.fill(fieldX, y, fieldX + fieldW, y + INPUT_HEIGHT, bg);
        UiPanel.drawBorder(context, fieldX, y, fieldW, INPUT_HEIGHT, border);

        String valueText = "komboKiste".equals(configKey) && !isEditingWarnPercent && warnPercentInput.isEmpty()
            ? "1"
            : warnPercentInput;

        int textX = fieldX + 4;
        int textY = y + (INPUT_HEIGHT - this.font.lineHeight) / 2;
        if (isEditingWarnPercent) {
            syncWarnFieldFromInput();
            NumericFieldInput.draw(context, this.font, warnField, textX, textY, UiTheme.TEXT, true);
            if (!row.suffix.isEmpty() && !warnField.text.isEmpty()) {
                context.text(this.font, row.suffix, textX + this.font.width(warnField.text), textY, UiTheme.TEXT, false);
            }
        } else if (!valueText.isEmpty()) {
            context.text(this.font, valueText, textX, textY, UiTheme.TEXT, false);
            if (!row.suffix.isEmpty()) {
                context.text(this.font, row.suffix, textX + this.font.width(valueText), textY, UiTheme.TEXT, false);
            }
        }
        context.text(this.font, row.hint, x, y + INPUT_HEIGHT + 4, UiTheme.TEXT_MUTED, false);
    }

    private int warnFieldX(int rowX, int rowW, WarnInputRow row) {
        int preferred = rowX + Math.max(row.fieldOffset, this.font.width(row.label) + UiTheme.PADDING);
        return Math.min(preferred, rowX + Math.max(0, rowW - 40));
    }

    private int warnFieldWidth(int rowX, int rowW, int fieldX) {
        return Math.max(40, Math.min(INPUT_WIDTH, rowX + rowW - fieldX));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());

        if (button == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
                saveWarnPercent();
                onClose();
                return true;
            }

            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, listTop(), listViewportHeight())) {
                return true;
            }

            if (scrollArea.isMouseInViewport(mouseX, mouseY, contentX(), listTop(), rowWidth(), listViewportHeight())) {
                WarnInputRow inputRow = findWarnInputRow();
                if (inputRow != null) {
                    int rowY = listTop() + inputRow.yOffset - scrollArea.getScrollOffset();
                    int fieldX = warnFieldX(contentX(), rowWidth(), inputRow);
                    int fieldW = warnFieldWidth(contentX(), rowWidth(), fieldX);
                    if (isInside(mouseX, mouseY, fieldX, rowY, fieldW, INPUT_HEIGHT)) {
                        setFocused(null);
                        focusWarnField();
                        return true;
                    }
                }
            }
            if (isEditingWarnPercent) {
                saveWarnPercent();
                isEditingWarnPercent = false;
            }
        }

        // Half-scrolled rows must not react outside the list; the next frame restores the state.
        if (!scrollArea.isMouseInViewport(mouseX, mouseY, contentX(), listTop(), rowWidth(), listViewportHeight())) {
            scrollWidgets.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseDragged(event.x(), event.y(), button, listTop(), listViewportHeight())) {
            syncRowLayout();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseReleased(button)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listViewportHeight())) {
            syncRowLayout();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (isEditingWarnPercent) {
            syncWarnFieldFromInput();
            String before = warnField.text;
            NumericFieldInput.Result result = NumericFieldInput.handle(warnField, event.key(), event.modifiers(), 12);
            warnPercentInput = warnField.text;
            if (result == NumericFieldInput.Result.SUBMIT) {
                saveWarnPercent();
                isEditingWarnPercent = false;
                return true;
            }
            if (result == NumericFieldInput.Result.CANCEL) {
                isEditingWarnPercent = false;
                return true;
            }
            if (result == NumericFieldInput.Result.HANDLED && !before.equals(warnField.text)) {
                saveWarnPercent();
                syncWarnFieldFromInput();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    private WarnInputRow findWarnInputRow() {
        for (RowEntry row : rows) {
            if (row instanceof WarnInputRow inputRow) {
                return inputRow;
            }
        }
        return null;
    }

    private String slotEnabledLabel(int slot) {
        return (isMachtkristalleKey() ? "MK Slot " : "Recycler Slot ") + (slot + 1) + " ein/aus";
    }

    private String slotSeparateLabel(int slot) {
        return (isMachtkristalleKey() ? "MK " : "Recycler ") + (slot + 1) + " Einzeln";
    }

    private boolean isSlotEnabled(int slot) {
        return isMachtkristalleKey()
            ? getMachtkristalleSlotEnabled(configKey, slot)
            : getRecyclerSlotEnabled(configKey, slot);
    }

    private void setSlotEnabled(int slot, boolean value) {
        Screen editorParent = resolveOverlayEditorParent();
        if (isMachtkristalleKey()) {
            setMachtkristalleSlotEnabled(configKey, editorParent, slot, value);
        } else {
            setRecyclerSlotEnabled(configKey, editorParent, slot, value);
        }
    }

    private boolean isSlotSeparate(int slot) {
        return isMachtkristalleKey()
            ? getMachtkristallSlotSeparate(configKey, slot)
            : getRecyclerSlotSeparate(configKey, slot);
    }

    private void setSlotSeparate(int slot, boolean value) {
        if (isMachtkristalleKey()) {
            setMachtkristallSlotSeparate(configKey, slot, value);
        } else {
            setRecyclerSlotSeparate(configKey, slot, value);
        }
    }

    private void setShowPercent(boolean value) {
        switch (configKey) {
            case "forschung" -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsForschungPercent = value;
            case "amboss" -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsAmbossPercent = value;
            case "schmelzofen" -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsSchmelzofenPercent = value;
            case "jaeger" -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsJaegerPercent = value;
            case "seelen" -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsSeelenPercent = value;
            case "essenzen" -> CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsEssenzenPercent = value;
            case "machtkristalle" -> {
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristallePercentOver100 = value;
                if (!value) {
                    clampMachtkristallWarnPercentIfNeeded();
                }
            }
            case "recycler", "recyclerSlot1", "recyclerSlot2", "recyclerSlot3" ->
                CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerPercent = value;
        }
    }

    private void saveConfig() {
        CCLiveUtilitiesConfig.HANDLER.save();
    }

    private void focusWarnField() {
        if (!isEditingWarnPercent) {
            syncWarnFieldFromInput();
            warnField.focusAtEnd();
        }
        isEditingWarnPercent = true;
    }

    private void syncWarnFieldFromInput() {
        if (warnPercentInput == null) {
            warnPercentInput = "";
        }
        if (warnPercentInput.equals(warnField.text)) {
            return;
        }
        int cursor = warnField.cursor;
        int anchor = warnField.anchor;
        warnField.text = warnPercentInput;
        warnField.cursor = Math.min(cursor, warnField.text.length());
        warnField.anchor = anchor < 0 ? -1 : Math.min(anchor, warnField.text.length());
    }

    private void saveWarnPercent() {
        if ("komboKiste".equals(configKey)) {
            try {
                int z = 1000;
                if (!warnPercentInput.trim().isEmpty()) {
                    z = Integer.parseInt(warnPercentInput.trim());
                }
                if (z < 1) {
                    z = 1;
                }
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsKomboKisteZielwert = z;
                CCLiveUtilitiesConfig.HANDLER.save();
            } catch (NumberFormatException e) {
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsKomboKisteZielwert = 1000;
                CCLiveUtilitiesConfig.HANDLER.save();
            }
            return;
        }
        if ("forschung".equals(configKey)) {
            try {
                int value = -1;
                if (!warnPercentInput.trim().isEmpty()) {
                    value = Integer.parseInt(warnPercentInput.trim());
                }
                if (value < 0) {
                    value = -1;
                } else if (value > 23) {
                    value = 23;
                }
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsForschungWarnValue = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            } catch (NumberFormatException e) {
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsForschungWarnValue = -1;
                CCLiveUtilitiesConfig.HANDLER.save();
            }
            return;
        }
        try {
            double value = -1.0;
            if (!warnPercentInput.trim().isEmpty()) {
                value = Integer.parseInt(warnPercentInput.trim());
                if (value < 0) {
                    value = -1.0;
                } else if (isMachtkristallWarnCappedAt100() || !isMachtkristalleKey()) {
                    if (value > 100) {
                        value = 100.0;
                    }
                }
            }
            setWarnPercent(configKey, value);
            if (isMachtkristallWarnCappedAt100() && value == 100.0 && !"100".equals(warnPercentInput)) {
                warnPercentInput = "100";
                warnField.setText("100");
            }
            CCLiveUtilitiesConfig.HANDLER.save();
        } catch (NumberFormatException e) {
            // Ungültige Eingabe - setze auf -1 (deaktiviert)
            setWarnPercent(configKey, -1.0);
            CCLiveUtilitiesConfig.HANDLER.save();
        }
    }

    private Screen resolveOverlayEditorParent() {
        Screen currentParent = parent;
        if (currentParent instanceof OverlayEditorScreen) {
            return currentParent;
        }
        if (currentParent instanceof NpcAlertsSettingsScreen settingsScreen) {
            Screen settingsParent = settingsScreen.parent();
            if (settingsParent instanceof OverlayEditorScreen) {
                return settingsParent;
            }
        }
        return null;
    }

    private void refreshEditorOverlays() {
        Screen editorScreen = resolveOverlayEditorParent();
        if (editorScreen instanceof OverlayEditorScreen editor) {
            editor.refreshOverlays();
        }
    }

    @Override
    public void onClose() {
        saveWarnPercent();
        // Aktualisiere das Overlay-Editor-Screen, wenn es geöffnet ist
        refreshEditorOverlays();

        if (minecraft != null) {
            minecraft.gui.setScreen(parent);
        }
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int rectWidth, int rectHeight) {
        return mouseX >= x && mouseX < x + rectWidth && mouseY >= y && mouseY < y + rectHeight;
    }

    private abstract static class RowEntry {
        final int yOffset;
        final int height;

        RowEntry(int yOffset, int height) {
            this.yOffset = yOffset;
            this.height = height;
        }
    }

    private static final class WidgetRow extends RowEntry {
        final AbstractWidget widget;
        final Supplier<Boolean> state;
        final boolean hoverHighlight;

        WidgetRow(int yOffset, int height, AbstractWidget widget, Supplier<Boolean> state, boolean hoverHighlight) {
            super(yOffset, height);
            this.widget = widget;
            this.state = state;
            this.hoverHighlight = hoverHighlight;
        }
    }

    private static final class WarnInputRow extends RowEntry {
        final int fieldOffset;
        final String label;
        final String suffix;
        final String hint;

        WarnInputRow(int yOffset, int height, int fieldOffset, String label, String suffix, String hint) {
            super(yOffset, height);
            this.fieldOffset = fieldOffset;
            this.label = label;
            this.suffix = suffix;
            this.hint = hint;
        }
    }

    private static final class NoteRow extends RowEntry {
        final String text;

        NoteRow(int yOffset, int height, String text) {
            super(yOffset, height);
            this.text = text;
        }
    }
}
