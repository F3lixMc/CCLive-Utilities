package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.ATTR_AMOUNT_W;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CARD_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CARD_HEADER_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CARD_PADDING;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CHIP_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CHIP_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CHIP_PAD_X;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CONTROL_ROW_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CONTROL_ROW_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.COST_AMOUNT_W;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.FIELD_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.FOOTER_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.MODIFIER_DIGIT_W;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.OPERATOR_BUTTON_W;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_BUTTON_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PREFERRED_PANEL_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PREFERRED_PANEL_WIDTH;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.ROW_CLEAR_SIZE;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.contentHeight;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;

/**
 * Berechnet Panel-, Karten- und Chip-/Zeilen-Layout mit automatischem Umbruch.
 */
public final class FilterMenuLayout {

    private static final int MAX_CHIP_CARD_PREF_W = 268;
    private static final int COST_CARD_PREF_W = 278;
    private static final int ATTR_CARD_PREF_W = 248;

    private FilterMenuLayout() {
    }

    public static PanelLayout computePanelLayout(Minecraft client) {
        Font tr = client.font;
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        return computePanelLayout(screenWidth, screenHeight, tr::width);
    }

    static PanelLayout computePanelLayout(int screenWidth, int screenHeight, ToIntFunction<String> textWidth) {
        int boxWidth = Math.max(120, UiPanel.fitSize(PREFERRED_PANEL_WIDTH, screenWidth));
        int boxHeight = Math.max(120, UiPanel.fitSize(PREFERRED_PANEL_HEIGHT, screenHeight));
        int boxX = UiPanel.centeredOrigin(screenWidth, boxWidth);
        int boxY = UiPanel.centeredOrigin(screenHeight, boxHeight);

        int clearW = Math.min(Math.max(80, textWidth.applyAsInt("Alle löschen") + 16), Math.max(40, boxWidth - UiTheme.PADDING * 2));
        int clearH = UiTheme.BUTTON_HEIGHT;

        PanelLayout layout = new PanelLayout();
        layout.screenWidth = screenWidth;
        layout.screenHeight = screenHeight;
        layout.boxX = boxX;
        layout.boxY = boxY;
        layout.boxWidth = boxWidth;
        layout.boxHeight = boxHeight;
        layout.closeX = UiPanel.closeX(boxX, boxWidth);
        layout.closeY = UiPanel.closeY(boxY);
        layout.contentX = boxX + UiTheme.PADDING;
        layout.contentTop = boxY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        layout.contentBottom = boxY + boxHeight - FOOTER_HEIGHT;
        layout.contentWidth = Math.max(40, boxWidth - UiTheme.PADDING * 2);
        layout.clearW = clearW;
        layout.clearH = clearH;
        layout.clearX = boxX + (boxWidth - clearW) / 2;
        layout.clearY = boxY + boxHeight - UiTheme.PADDING - clearH;
        return layout;
    }

    static void layoutGroups(ToIntFunction<String> textWidth, int lineHeight,
                             int contentX, int contentTop, int contentWidth) {
        if (groups.isEmpty() || contentWidth <= 0) {
            contentHeight = 0;
            return;
        }

        List<FilterGroup> rowCards = new ArrayList<>();
        List<Integer> rowPrefWidths = new ArrayList<>();
        int rowUsedW = 0;
        int cursorY = contentTop;

        for (FilterGroup group : groups) {
            int prefW = Math.min(preferredCardWidth(group, textWidth), contentWidth);
            int neededW = rowCards.isEmpty() ? prefW : rowUsedW + CARD_GAP + prefW;
            if (!rowCards.isEmpty() && neededW > contentWidth) {
                cursorY = finalizeCardRow(rowCards, rowPrefWidths, contentX, cursorY, contentWidth, textWidth, lineHeight);
                cursorY += CARD_GAP;
                rowCards.clear();
                rowPrefWidths.clear();
                rowUsedW = 0;
            }
            rowCards.add(group);
            rowPrefWidths.add(prefW);
            rowUsedW = rowCards.size() == 1 ? prefW : rowUsedW + CARD_GAP + prefW;
        }

        if (!rowCards.isEmpty()) {
            cursorY = finalizeCardRow(rowCards, rowPrefWidths, contentX, cursorY, contentWidth, textWidth, lineHeight);
        }

        contentHeight = Math.max(0, cursorY - contentTop);
    }

    private static int finalizeCardRow(List<FilterGroup> rowCards, List<Integer> prefWidths,
                                       int contentX, int rowY, int contentWidth,
                                       ToIntFunction<String> textWidth, int lineHeight) {
        int count = rowCards.size();
        int totalGap = CARD_GAP * Math.max(0, count - 1);
        int usableWidth = Math.max(count, contentWidth - totalGap);

        int prefSum = 0;
        for (int w : prefWidths) {
            prefSum += w;
        }

        int[] finalWidths = new int[count];
        int assigned = 0;
        for (int i = 0; i < count; i++) {
            if (i == count - 1) {
                finalWidths[i] = Math.max(1, usableWidth - assigned);
            } else {
                int w = prefSum > 0
                        ? (int) Math.round((double) prefWidths.get(i) * usableWidth / prefSum)
                        : usableWidth / count;
                w = Math.max(1, Math.min(w, usableWidth - assigned - (count - 1 - i)));
                finalWidths[i] = w;
                assigned += w;
            }
        }

        int cardX = contentX;
        int maxCardHeight = 0;
        for (int i = 0; i < count; i++) {
            FilterGroup card = rowCards.get(i);
            int cardW = finalWidths[i];
            int cardH = layoutCardContents(card, cardX, rowY, cardW, textWidth, lineHeight);
            card.cardX = cardX;
            card.cardY = rowY;
            card.cardWidth = cardW;
            card.cardHeight = cardH;
            card.columnX = cardX + CARD_PADDING;
            card.columnWidth = Math.max(1, cardW - CARD_PADDING * 2);
            card.headerY = rowY + CARD_PADDING;
            maxCardHeight = Math.max(maxCardHeight, cardH);
            cardX += cardW + CARD_GAP;
        }

        for (FilterGroup card : rowCards) {
            card.cardHeight = maxCardHeight;
            card.bottomY = rowY + maxCardHeight;
        }

        return rowY + maxCardHeight;
    }

    private static int preferredCardWidth(FilterGroup group, ToIntFunction<String> textWidth) {
        int titleW = textWidth.applyAsInt(group.title) + CARD_PADDING * 2 + 4;
        return switch (group.kind) {
            case CHIPS -> {
                int singleLineW = CARD_PADDING * 2;
                int maxChipW = 0;
                for (int i = 0; i < group.options.size(); i++) {
                    int chipW = chipWidth(group.options.get(i).label, textWidth);
                    maxChipW = Math.max(maxChipW, chipW);
                    singleLineW += chipW + (i > 0 ? CHIP_GAP : 0);
                }
                int minW = Math.max(titleW, maxChipW + CARD_PADDING * 2);
                yield Math.max(minW, Math.min(singleLineW, MAX_CHIP_CARD_PREF_W));
            }
            case MODIFIERS -> {
                int maxItemW = 0;
                for (FilterOption option : group.options) {
                    int itemW = chipWidth(option.label, textWidth) + 2 + MODIFIER_DIGIT_W;
                    maxItemW = Math.max(maxItemW, itemW);
                }
                yield Math.max(Math.max(titleW, maxItemW + CARD_PADDING * 2), MAX_CHIP_CARD_PREF_W);
            }
            case COST_ROWS -> Math.max(titleW, COST_CARD_PREF_W);
            case ATTRIBUTE_ROWS -> Math.max(titleW, ATTR_CARD_PREF_W);
        };
    }

    private static int chipWidth(String label, ToIntFunction<String> textWidth) {
        return textWidth.applyAsInt(label) + CHIP_PAD_X * 2;
    }

    private static int layoutCardContents(FilterGroup group, int cardX, int cardY, int cardW,
                                          ToIntFunction<String> textWidth, int lineHeight) {
        int innerX = cardX + CARD_PADDING;
        int innerW = Math.max(20, cardW - CARD_PADDING * 2);
        int bodyStartY = cardY + CARD_PADDING + lineHeight + CARD_HEADER_GAP;

        return switch (group.kind) {
            case CHIPS -> layoutChipWrapping(group, innerX, bodyStartY, innerW, textWidth) - cardY + CARD_PADDING;
            case MODIFIERS -> layoutModifierWrapping(group, innerX, bodyStartY, innerW, textWidth) - cardY + CARD_PADDING;
            case COST_ROWS -> layoutCostRows(group, innerX, bodyStartY, innerW, textWidth) - cardY + CARD_PADDING;
            case ATTRIBUTE_ROWS -> layoutAttributeRows(group, innerX, bodyStartY, innerW, textWidth) - cardY + CARD_PADDING;
        };
    }

    private static int layoutChipWrapping(FilterGroup group, int innerX, int startY, int innerW,
                                          ToIntFunction<String> textWidth) {
        int x = innerX;
        int y = startY;
        for (FilterOption option : group.options) {
            int chipW = Math.min(chipWidth(option.label, textWidth), innerW);
            if (x > innerX && x - innerX + chipW > innerW) {
                x = innerX;
                y += CHIP_HEIGHT + CHIP_GAP;
            }
            option.x = x;
            option.y = y;
            option.width = chipW;
            option.height = CHIP_HEIGHT;
            option.chipWidth = chipW;
            option.pickerButtonX = -1;
            option.clearButtonX = -1;
            x += chipW + CHIP_GAP;
        }
        return group.options.isEmpty() ? startY : y + CHIP_HEIGHT;
    }

    private static int layoutModifierWrapping(FilterGroup group, int innerX, int startY, int innerW,
                                              ToIntFunction<String> textWidth) {
        int x = innerX;
        int y = startY;
        for (FilterOption option : group.options) {
            int chipW = Math.min(chipWidth(option.label, textWidth), Math.max(12, innerW - 2 - MODIFIER_DIGIT_W));
            int itemW = Math.min(innerW, chipW + 2 + MODIFIER_DIGIT_W);
            if (x > innerX && x - innerX + itemW > innerW) {
                x = innerX;
                y += CHIP_HEIGHT + CHIP_GAP;
            }
            option.x = x;
            option.y = y;
            option.width = itemW;
            option.height = CHIP_HEIGHT;
            option.chipWidth = chipW;
            option.countFieldX = x + chipW + 2;
            option.countFieldW = Math.max(10, itemW - chipW - 2);
            option.pickerButtonX = -1;
            option.clearButtonX = -1;
            x += itemW + CHIP_GAP + 2;
        }
        return group.options.isEmpty() ? startY : y + CHIP_HEIGHT;
    }

    private static int layoutCostRows(FilterGroup group, int innerX, int startY, int innerW,
                                      ToIntFunction<String> textWidth) {
        int maxLabelW = 0;
        for (FilterOption option : group.options) {
            maxLabelW = Math.max(maxLabelW, textWidth.applyAsInt(option.label));
        }
        int labelW = Math.min(maxLabelW + 4, Math.max(36, innerW / 4));
        int pickerW = PICKER_BUTTON_SIZE;
        int opW = OPERATOR_BUTTON_W;
        int clearW = ROW_CLEAR_SIZE;
        int amountW = COST_AMOUNT_W;
        int fixedRightW = PICKER_BUTTON_GAP + pickerW + FIELD_GAP + opW + FIELD_GAP + amountW + FIELD_GAP + clearW;
        int itemW = innerW - labelW - FIELD_GAP - fixedRightW;
        if (itemW < 40) {
            int deficit = 40 - itemW;
            amountW = Math.max(28, amountW - deficit);
            fixedRightW = PICKER_BUTTON_GAP + pickerW + FIELD_GAP + opW + FIELD_GAP + amountW + FIELD_GAP + clearW;
            itemW = Math.max(20, innerW - labelW - FIELD_GAP - fixedRightW);
        }

        int y = startY;
        for (FilterOption option : group.options) {
            int rowRight = innerX + innerW;
            option.x = innerX;
            option.y = y;
            option.width = innerW;
            option.height = CONTROL_ROW_HEIGHT;
            option.chipWidth = labelW;
            option.itemFieldX = innerX + labelW + FIELD_GAP;
            option.itemFieldW = itemW;
            option.pickerButtonX = option.itemFieldX + itemW + PICKER_BUTTON_GAP;
            option.pickerButtonW = pickerW;
            option.operatorX = option.pickerButtonX + pickerW + FIELD_GAP;
            option.operatorW = opW;
            option.countFieldX = option.operatorX + opW + FIELD_GAP;
            option.countFieldW = amountW;
            option.clearButtonX = rowRight - clearW;
            option.clearButtonW = clearW;
            y += CONTROL_ROW_HEIGHT + CONTROL_ROW_GAP;
        }
        return group.options.isEmpty() ? startY : y - CONTROL_ROW_GAP;
    }

    private static int layoutAttributeRows(FilterGroup group, int innerX, int startY, int innerW,
                                           ToIntFunction<String> textWidth) {
        int maxChipW = 0;
        for (FilterOption option : group.options) {
            maxChipW = Math.max(maxChipW, chipWidth(option.label, textWidth));
        }
        int opW = OPERATOR_BUTTON_W;
        int clearW = ROW_CLEAR_SIZE;
        int amountW = ATTR_AMOUNT_W;
        int rightBlockW = opW + FIELD_GAP + amountW + FIELD_GAP + clearW;
        int chipColW = Math.min(maxChipW, Math.max(48, innerW - rightBlockW - FIELD_GAP * 2));
        if (innerW - chipColW - FIELD_GAP * 2 < rightBlockW) {
            amountW = Math.max(30, innerW - chipColW - FIELD_GAP * 2 - opW - FIELD_GAP - clearW - FIELD_GAP);
        }

        int y = startY;
        for (FilterOption option : group.options) {
            int rowRight = innerX + innerW;
            option.x = innerX;
            option.y = y;
            option.width = innerW;
            option.height = CONTROL_ROW_HEIGHT;
            option.chipWidth = Math.min(chipWidth(option.label, textWidth), chipColW);
            option.operatorX = innerX + chipColW + FIELD_GAP * 2;
            option.operatorW = opW;
            option.countFieldX = option.operatorX + opW + FIELD_GAP;
            option.countFieldW = Math.max(24, rowRight - clearW - FIELD_GAP - option.countFieldX);
            option.clearButtonX = rowRight - clearW;
            option.clearButtonW = clearW;
            option.pickerButtonX = -1;
            y += CONTROL_ROW_HEIGHT + CONTROL_ROW_GAP;
        }
        return group.options.isEmpty() ? startY : y - CONTROL_ROW_GAP;
    }
}
