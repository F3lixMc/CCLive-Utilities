package net.felix.utilities.Overall.itemviewer.filtermenu;

import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CARD_PADDING;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.FIELD_PAD_X;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputCursorVisible;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.COST_MENU_OPERATORS;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.clampCursor;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.getOrCreateState;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.updateInputCursorBlink;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldView.computeVisibleSlice;

/**
 * Zeichen-Bausteine im flachen UI-Kit-Stil: Karten, Chips, Textfelder, Operatoren, Picker- und Clear-Buttons.
 */
public final class FilterWidgets {

    private static final int CARD_BG = 0xFF181A20;
    private static final int SELECTION_BG = 0x664C8DFF;

    private FilterWidgets() {
    }

    static void drawCard(GuiGraphicsExtractor context, Font tr, FilterGroup group, int scrollOffset) {
        int cardY = group.cardY - scrollOffset;
        int headerY = group.headerY - scrollOffset;
        context.fill(group.cardX, cardY, group.cardX + group.cardWidth, cardY + group.cardHeight, CARD_BG);
        UiPanel.drawBorder(context, group.cardX, cardY, group.cardWidth, group.cardHeight, UiTheme.BORDER);
        String header = trimToWidth(tr, group.title, Math.max(0, group.cardWidth - CARD_PADDING * 2));
        context.text(tr, header, group.cardX + CARD_PADDING, headerY, UiTheme.TEXT_MUTED, false);
    }

    static void drawChip(GuiGraphicsExtractor context, Font tr, int x, int y, int width, int height,
                         String label, boolean selected, boolean hovered) {
        int bg = selected
                ? (hovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT)
                : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        int border = selected ? UiTheme.ACCENT_HOVER : UiTheme.BORDER;
        context.fill(x, y, x + width, y + height, bg);
        UiPanel.drawBorder(context, x, y, width, height, border);

        String shown = trimToWidth(tr, label, Math.max(0, width - 6));
        int textX = x + (width - tr.width(shown)) / 2;
        int textY = y + (height - tr.lineHeight) / 2;
        context.text(tr, shown, textX, textY, UiTheme.TEXT, false);
    }

    static void drawTextBox(GuiGraphicsExtractor context, Font tr, int x, int y, int width, int height,
                            String fieldKey, String fieldText, String placeholder,
                            RowInputType inputType, boolean focused, int padX) {
        InputFieldState state = getOrCreateState(fieldKey);
        state.cursor = clampCursor(state.cursor, fieldText.length());

        context.fill(x, y, x + width, y + height, UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, width, height, focused ? UiTheme.ACCENT : UiTheme.BORDER);

        int innerX = x + padX;
        int innerW = Math.max(2, width - padX * 2);
        int textY = y + (height - tr.lineHeight) / 2;

        if (!focused && fieldText.isEmpty()) {
            if (placeholder != null && !placeholder.isEmpty()) {
                String trimmed = trimToWidth(tr, placeholder, innerW);
                int placeholderX = (inputType == RowInputType.MODIFIER_DIGIT || inputType == RowInputType.COST_AMOUNT)
                        ? x + (width - tr.width(trimmed)) / 2
                        : innerX;
                context.text(tr, trimmed, placeholderX, textY, UiTheme.TEXT_MUTED, false);
            }
            return;
        }

        VisibleFieldSlice slice = computeVisibleSlice(tr, fieldText, innerW, state, focused, inputType);
        int textX = innerX;
        if (slice.centered()) {
            textX = x + (width - tr.width(slice.display())) / 2;
        }

        context.enableScissor(innerX, y + 1, innerX + innerW, y + height - 1);
        if (focused && slice.displaySelStart() >= 0 && slice.displaySelEnd() > slice.displaySelStart()) {
            int selStartX = textX + tr.width(slice.display().substring(0, slice.displaySelStart()));
            int selEndX = textX + tr.width(slice.display().substring(0, slice.displaySelEnd()));
            context.fill(selStartX, textY, selEndX, textY + tr.lineHeight, SELECTION_BG);
        }

        if (!slice.display().isEmpty()) {
            context.text(tr, slice.display(), textX, textY, UiTheme.TEXT, false);
        }

        if (focused) {
            updateInputCursorBlink();
            if (inputCursorVisible) {
                int caretIndex = fieldText.isEmpty() ? 0 : Math.max(0, slice.displayCursor());
                String beforeCaret = slice.display().isEmpty() ? "" : slice.display().substring(0, caretIndex);
                int caretX = textX + tr.width(beforeCaret);
                context.fill(caretX, textY, caretX + 1, textY + tr.lineHeight, UiTheme.TEXT);
            }
        }
        context.disableScissor();
    }

    static void drawOperatorButton(GuiGraphicsExtractor context, Font tr, int x, int y, int width, int height,
                                   String operatorText, boolean active, boolean hovered) {
        String display = COST_MENU_OPERATORS.contains(operatorText) ? operatorText : "=";
        int bg = hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE;
        int border = (active && !"=".equals(display)) ? UiTheme.ACCENT : UiTheme.BORDER;
        context.fill(x, y, x + width, y + height, bg);
        UiPanel.drawBorder(context, x, y, width, height, border);
        int textX = x + (width - tr.width(display)) / 2;
        int textY = y + (height - tr.lineHeight) / 2;
        context.text(tr, display, textX, textY, UiTheme.TEXT, false);
    }

    static void drawPickerButton(GuiGraphicsExtractor context, int x, int y, int width, int height,
                                 boolean pickerOpen, boolean hovered) {
        int bg = pickerOpen
                ? UiTheme.ACCENT
                : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        int border = pickerOpen ? UiTheme.ACCENT_HOVER : UiTheme.BORDER;
        context.fill(x, y, x + width, y + height, bg);
        UiPanel.drawBorder(context, x, y, width, height, border);
        int chevronX = x + (width - 7) / 2;
        int chevronY = y + (height - 5) / 2;
        int color = (pickerOpen || hovered) ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        drawChevron(context, chevronX, chevronY, pickerOpen, color);
    }

    static void drawRowClearButton(GuiGraphicsExtractor context, int x, int y, int width, int height, boolean hovered) {
        int bg = hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE;
        int border = hovered ? UiTheme.DANGER : UiTheme.BORDER;
        int crossColor = hovered ? UiTheme.DANGER : UiTheme.TEXT_MUTED;
        context.fill(x, y, x + width, y + height, bg);
        UiPanel.drawBorder(context, x, y, width, height, border);
        int margin = 4;
        int span = Math.max(2, Math.min(width, height) - margin * 2);
        int startX = x + (width - span) / 2;
        int startY = y + (height - span) / 2;
        for (int i = 0; i < span; i++) {
            context.fill(startX + i, startY + i, startX + i + 1, startY + i + 1, crossColor);
            context.fill(startX + i, startY + span - 1 - i, startX + i + 1, startY + span - i, crossColor);
        }
    }

    static void drawFooterButton(GuiGraphicsExtractor context, Font tr, int x, int y, int width, int height,
                                 String label, boolean active, boolean hovered) {
        int bg = !active
                ? UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.PANEL, 0.5f)
                : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        int border = active ? UiTheme.BORDER : 0xFF252830;
        int textColor = active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        context.fill(x, y, x + width, y + height, bg);
        UiPanel.drawBorder(context, x, y, width, height, border);
        String shown = trimToWidth(tr, label, Math.max(0, width - FIELD_PAD_X * 2));
        int textX = x + (width - tr.width(shown)) / 2;
        int textY = y + (height - tr.lineHeight) / 2;
        context.text(tr, shown, textX, textY, textColor, false);
    }

    private static void drawChevron(GuiGraphicsExtractor context, int x, int y, boolean up, int color) {
        if (up) {
            context.fill(x + 3, y + 1, x + 4, y + 2, color);
            context.fill(x + 2, y + 2, x + 5, y + 3, color);
            context.fill(x + 1, y + 3, x + 6, y + 4, color);
        } else {
            context.fill(x + 1, y + 1, x + 6, y + 2, color);
            context.fill(x + 2, y + 2, x + 5, y + 3, color);
            context.fill(x + 3, y + 3, x + 4, y + 4, color);
        }
    }

    static String trimToWidth(Font tr, String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (tr.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisW = tr.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return tr.plainSubstrByWidth(value, maxWidth);
        }
        return tr.plainSubstrByWidth(value, maxWidth - ellipsisW) + ellipsis;
    }
}
