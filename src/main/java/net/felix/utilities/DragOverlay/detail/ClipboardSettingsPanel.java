package net.felix.utilities.DragOverlay.detail;

import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCatalog;
import net.felix.utilities.Other.keybinding.NumericFieldInput;
import net.felix.utilities.Overall.clipboard.ClipboardTargetTime;
import net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/**
 * Clipboard settings detail panel on the shared UI kit.
 */
public final class ClipboardSettingsPanel extends DetailSettingsPanel {

    private static final int FIELD_WIDTH = 80;
    private static final int FIELD_HEIGHT = 18;
    private static final String MAX_LINES_LABEL = "Maximale Zeilen:";
    private static final String MAX_LINES_HINT = "Leer = alle Zeilen";

    private boolean maxLinesFocused = false;
    private final NumericFieldInput.State maxLinesField = new NumericFieldInput.State();

    public ClipboardSettingsPanel(Runnable closeCallback) {
        super(closeCallback);
        syncMaxLinesDraft();
    }

    @Override
    public String title() {
        return "Clipboard Settings";
    }

    @Override
    public boolean handlesFocusedInput() {
        return maxLinesFocused;
    }

    @Override
    protected void onBeforeClose() {
        if (maxLinesFocused) {
            commitMaxLines();
        }
    }

    @Override
    protected void onAnyWidgetAreaClick(double mouseX, double mouseY) {
        if (maxLinesFocused) {
            commitMaxLines();
        }
    }

    @Override
    protected void populateRows(Font font) {
        CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
        int y = 0;
        y = addKeybindSection(DetailKeybindCatalog.Panel.CLIPBOARD, y);
        y += UiTheme.GAP;

        int inputRowHeight = FIELD_HEIGHT + 4 + font.lineHeight + 4;
        rows.add(new MaxLinesRow(y, inputRowHeight));
        y += inputRowHeight + UiTheme.GAP;

        y = addToggle(y, "Blueprint Shop Kosten",
            () -> config.clipboardShowBlueprintShopCosts,
            value -> {
                config.clipboardShowBlueprintShopCosts = value;
                CCLiveUtilitiesConfig.HANDLER.save();
                ClipboardDraggableOverlay.invalidateRenderSnapshot();
            });
        y = addToggle(y, "Ungefähre Zeit",
            () -> config.clipboardApproxTimeEnabled,
            value -> {
                config.clipboardApproxTimeEnabled = value;
                config.clipboardShowTargetTime = value;
                CCLiveUtilitiesConfig.HANDLER.save();
                ClipboardDraggableOverlay.invalidateRenderSnapshot();
            });
        y = addToggle(y, "Leeres Clipboard ausblenden",
            () -> config.clipboardHideEmpty,
            value -> {
                config.clipboardHideEmpty = value;
                CCLiveUtilitiesConfig.HANDLER.save();
                ClipboardDraggableOverlay.invalidateRenderSnapshot();
            });
        y = addToggle(y, "Vervollständigte Baupläne ausblenden",
            () -> config.clipboardHideCompletedBlueprints,
            value -> {
                config.clipboardHideCompletedBlueprints = value;
                CCLiveUtilitiesConfig.HANDLER.save();
                ClipboardDraggableOverlay.invalidateRenderSnapshot();
            });

        y += UiTheme.PADDING;
        y = addHeader(y, "Material Sortierung");
        y = addToggle(y, "Material Sortierung",
            () -> config.clipboardMaterialSortEnabled,
            value -> {
                config.clipboardMaterialSortEnabled = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            });
        y += UiTheme.GAP;
        y = addDynamicButton(y,
            () -> "Sortierung: " + (config.clipboardMaterialSortAscending ? "Aufsteigend (1-100)" : "Absteigend (100-1)"),
            () -> config.clipboardMaterialSortEnabled,
            () -> {
                config.clipboardMaterialSortAscending = !config.clipboardMaterialSortAscending;
                CCLiveUtilitiesConfig.HANDLER.save();
            }, null);

        y += UiTheme.PADDING;
        y = addHeader(y, "Fertige Kosten");
        y = addToggle(y, "Fertige Kosten Sortierung",
            () -> config.clipboardCostDisplayEnabled,
            value -> {
                config.clipboardCostDisplayEnabled = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            });
        y += UiTheme.GAP;
        y = addDynamicButton(y,
            () -> config.clipboardCostDisplayMode == 1 ? "Ausblenden" : "Ans Ende setzen",
            () -> config.clipboardCostDisplayEnabled,
            () -> {
                config.clipboardCostDisplayMode = (config.clipboardCostDisplayMode == 1) ? 2 : 1;
                CCLiveUtilitiesConfig.HANDLER.save();
            }, null);

        contentHeight = y;
    }

    @Override
    protected void renderCustomRow(GuiGraphicsExtractor context, Font font, CustomRow row,
                                   int x, int rowY, int width, int mouseX, int mouseY) {
        if (!(row instanceof MaxLinesRow)) {
            return;
        }
        if (!maxLinesFocused && maxLinesField.text.isEmpty()) {
            int stored = CCLiveUtilitiesConfig.HANDLER.instance().clipboardMaxCostLines;
            if (stored > 0) {
                maxLinesField.setText(Integer.toString(stored));
            }
        }
        int textY = rowY + (FIELD_HEIGHT - font.lineHeight) / 2;
        context.text(font, MAX_LINES_LABEL, x, textY, UiTheme.TEXT, false);
        int fieldX = fieldX(x, width, font);
        int fieldW = fieldWidth(x, width, fieldX);
        boolean hovered = isInside(mouseX, mouseY, fieldX, rowY, fieldW, FIELD_HEIGHT);
        int bg = (maxLinesFocused || hovered) ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE;
        int border = maxLinesFocused ? UiTheme.ACCENT : UiTheme.BORDER;
        context.fill(fieldX, rowY, fieldX + fieldW, rowY + FIELD_HEIGHT, bg);
        UiPanel.drawBorder(context, fieldX, rowY, fieldW, FIELD_HEIGHT, border);
        NumericFieldInput.draw(context, font, maxLinesField, fieldX + 4, textY, UiTheme.TEXT, maxLinesFocused);
        context.text(font, MAX_LINES_HINT, x, rowY + FIELD_HEIGHT + 4, UiTheme.TEXT_MUTED, false);
    }

    @Override
    protected boolean handleCustomClick(double mouseX, double mouseY, int viewX, int viewY, int viewW, Font font) {
        MaxLinesRow inputRow = findMaxLinesRow();
        if (inputRow == null) {
            return false;
        }
        int rowY = viewY + inputRow.yOffset - scrollArea.getScrollOffset();
        int fieldX = fieldX(viewX, viewW, font);
        int fieldW = fieldWidth(viewX, viewW, fieldX);
        if (isInside(mouseX, mouseY, fieldX, rowY, fieldW, FIELD_HEIGHT)) {
            if (!maxLinesFocused) {
                syncMaxLinesDraft();
                maxLinesField.focusAtEnd();
            }
            maxLinesFocused = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (maxLinesFocused) {
            NumericFieldInput.Result result = NumericFieldInput.handle(
                maxLinesField, event.key(), event.modifiers(), 4);
            if (result == NumericFieldInput.Result.SUBMIT || result == NumericFieldInput.Result.CANCEL) {
                commitMaxLines();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    private MaxLinesRow findMaxLinesRow() {
        for (Row row : rows) {
            if (row instanceof MaxLinesRow maxLinesRow) {
                return maxLinesRow;
            }
        }
        return null;
    }

    private static int fieldX(int rowX, int rowW, Font font) {
        int preferred = rowX + font.width(MAX_LINES_LABEL) + UiTheme.PADDING;
        return Math.min(preferred, rowX + Math.max(0, rowW - 40));
    }

    private static int fieldWidth(int rowX, int rowW, int fieldX) {
        return Math.max(40, Math.min(FIELD_WIDTH, rowX + rowW - fieldX));
    }

    private void syncMaxLinesDraft() {
        int stored = CCLiveUtilitiesConfig.HANDLER.instance().clipboardMaxCostLines;
        maxLinesField.setText(stored > 0 ? Integer.toString(stored) : "");
    }

    private void commitMaxLines() {
        int[] parsed = new int[1];
        if (ClipboardTargetTime.tryParseMaxLines(maxLinesField.text, parsed)) {
            CCLiveUtilitiesConfig.HANDLER.instance().clipboardMaxCostLines = parsed[0];
            CCLiveUtilitiesConfig.HANDLER.save();
            ClipboardDraggableOverlay.invalidateRenderSnapshot();
            maxLinesField.setText(parsed[0] > 0 ? Integer.toString(parsed[0]) : "");
        } else {
            syncMaxLinesDraft();
        }
        maxLinesFocused = false;
    }

    private static final class MaxLinesRow extends CustomRow {
        MaxLinesRow(int yOffset, int height) {
            super(yOffset, height);
        }
    }
}
