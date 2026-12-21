package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.List;
import net.felix.utilities.Overall.itemviewer.ui.ViewerState;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu.open;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.FIELD_PAD_X;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuInput.findClearButtonAt;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuInput.findOperatorFieldAt;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuLayout.computePanelLayout;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.focusedInputKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.hovered;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.openPickerKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.scrollOffset;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.countActiveFilters;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isAttributeRowActive;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isCostRowActive;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isOptionSelected;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.optionKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawCard;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawChip;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawFooterButton;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawOperatorButton;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawPickerButton;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawRowClearButton;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.drawTextBox;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterWidgets.trimToWidth;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.isMouseOverItemPickerDropdown;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.pickerListDisplayName;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.renderOpenItemPicker;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.finalizeScrollLayout;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.renderScrollbar;

/**
 * Zeichnet das Filter-Menue im flachen dunklen UI-Kit-Look.
 */
public final class FilterMenuRenderer {

    private FilterMenuRenderer() {
    }

    public static void render(GuiGraphicsExtractor context) {
        if (!open) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        PanelLayout layout = computePanelLayout(client);
        Font tr = client.font;
        int mouseX = (int) ViewerState.getLastMouseX();
        int mouseY = (int) ViewerState.getLastMouseY();

        UiPanel.drawBackdrop(context, layout.screenWidth, layout.screenHeight);
        int activeCount = countActiveFilters();
        String title = activeCount > 0 ? "Filter (" + activeCount + " aktiv)" : "Filter";
        UiPanel.drawPanel(context, tr, title, layout.boxX, layout.boxY, layout.boxWidth, layout.boxHeight, mouseX, mouseY);

        hovered = mouseX >= layout.boxX && mouseX < layout.boxX + layout.boxWidth
                && mouseY >= layout.boxY && mouseY < layout.boxY + layout.boxHeight;

        finalizeScrollLayout(layout, tr);

        boolean pickerCoversMouse = isMouseOverItemPickerDropdown(mouseX, mouseY);
        boolean inViewport = !pickerCoversMouse
                && mouseX >= layout.contentX && mouseX < layout.contentScrollRight
                && mouseY >= layout.contentTop && mouseY < layout.contentBottom;

        context.enableScissor(layout.contentX, layout.contentTop, layout.contentScrollRight, layout.contentBottom);
        for (FilterGroup group : groups) {
            int cardTop = group.cardY - scrollOffset;
            int cardBottom = cardTop + group.cardHeight;
            if (cardBottom <= layout.contentTop || cardTop >= layout.contentBottom) {
                continue;
            }
            drawCard(context, tr, group, scrollOffset);

            for (FilterOption option : group.options) {
                int drawY = option.y - scrollOffset;
                if (drawY + option.height <= layout.contentTop || drawY >= layout.contentBottom) {
                    continue;
                }
                renderOption(context, tr, group, option, drawY, mouseX, mouseY, inViewport);
            }
        }
        context.disableScissor();

        if (layout.scrollable) {
            renderScrollbar(context, layout);
        }

        context.fill(layout.boxX + 1, layout.contentBottom, layout.boxX + layout.boxWidth - 1, layout.contentBottom + 1,
                UiTheme.BORDER);
        boolean clearHovered = !pickerCoversMouse
                && mouseX >= layout.clearX && mouseX < layout.clearX + layout.clearW
                && mouseY >= layout.clearY && mouseY < layout.clearY + layout.clearH;
        drawFooterButton(context, tr, layout.clearX, layout.clearY, layout.clearW, layout.clearH,
                "Alle löschen", activeCount > 0, clearHovered);

        renderOpenItemPicker(context, tr, layout);
        if (!pickerCoversMouse) {
            renderHoverTooltips(context, tr, layout, mouseX, mouseY);
        }
    }

    private static void renderOption(GuiGraphicsExtractor context, Font tr, FilterGroup group, FilterOption option,
                                     int drawY, int mouseX, int mouseY, boolean inViewport) {
        switch (group.kind) {
            case CHIPS -> {
                boolean selected = isOptionSelected(group, option);
                boolean chipHovered = inViewport
                        && mouseX >= option.x && mouseX < option.x + option.chipWidth
                        && mouseY >= drawY && mouseY < drawY + option.height;
                drawChip(context, tr, option.x, drawY, option.chipWidth, option.height,
                        option.label, selected, chipHovered);
            }
            case MODIFIERS -> {
                boolean selected = isOptionSelected(group, option);
                boolean chipHovered = inViewport
                        && mouseX >= option.x && mouseX < option.x + option.chipWidth
                        && mouseY >= drawY && mouseY < drawY + option.height;
                drawChip(context, tr, option.x, drawY, option.chipWidth, option.height,
                        option.label, selected, chipHovered);

                String fieldKey = optionKey("Modifier", option.label);
                boolean focused = fieldKey.equals(focusedInputKey);
                String digitText = inputFieldText.getOrDefault(fieldKey, "");
                drawTextBox(context, tr, option.countFieldX, drawY, option.countFieldW, option.height,
                        fieldKey, digitText, "#", RowInputType.MODIFIER_DIGIT, focused, 2);
            }
            case COST_ROWS -> {
                boolean active = isCostRowActive(option.label);
                String labelText = trimToWidth(tr, option.label, option.chipWidth);
                int labelY = drawY + (option.height - tr.lineHeight) / 2;
                context.text(tr, labelText, option.x, labelY, active ? UiTheme.TEXT : UiTheme.TEXT_MUTED, false);

                String itemKey = optionKey("Item", option.label);
                boolean itemFocused = itemKey.equals(focusedInputKey);
                String itemText = inputFieldText.getOrDefault(itemKey, "");
                drawTextBox(context, tr, option.itemFieldX, drawY, option.itemFieldW, option.height,
                        itemKey, itemText, "Item...", RowInputType.COST_ITEM, itemFocused, FIELD_PAD_X);

                boolean pickerOpen = itemKey.equals(openPickerKey);
                boolean pickerHovered = inViewport
                        && mouseX >= option.pickerButtonX && mouseX < option.pickerButtonX + option.pickerButtonW
                        && mouseY >= drawY && mouseY < drawY + option.height;
                drawPickerButton(context, option.pickerButtonX, drawY, option.pickerButtonW, option.height,
                        pickerOpen, pickerHovered);

                String opKey = optionKey("Operator", option.label);
                String opText = inputFieldText.getOrDefault(opKey, "=");
                boolean opHovered = inViewport
                        && mouseX >= option.operatorX && mouseX < option.operatorX + option.operatorW
                        && mouseY >= drawY && mouseY < drawY + option.height;
                drawOperatorButton(context, tr, option.operatorX, drawY, option.operatorW, option.height,
                        opText, active, opHovered);

                String amountKey = optionKey("Anzahl", option.label);
                boolean amountFocused = amountKey.equals(focusedInputKey);
                String amountText = inputFieldText.getOrDefault(amountKey, "");
                drawTextBox(context, tr, option.countFieldX, drawY, option.countFieldW, option.height,
                        amountKey, amountText, "Anz.", RowInputType.COST_AMOUNT, amountFocused, FIELD_PAD_X);

                if (active) {
                    int clearY = drawY + (option.height - option.clearButtonW) / 2;
                    boolean clearHovered = inViewport
                            && mouseX >= option.clearButtonX && mouseX < option.clearButtonX + option.clearButtonW
                            && mouseY >= clearY && mouseY < clearY + option.clearButtonW;
                    drawRowClearButton(context, option.clearButtonX, clearY, option.clearButtonW, option.clearButtonW,
                            clearHovered);
                }
            }
            case ATTRIBUTE_ROWS -> {
                boolean active = isAttributeRowActive(option.label);
                boolean chipHovered = inViewport
                        && mouseX >= option.x && mouseX < option.x + option.chipWidth
                        && mouseY >= drawY && mouseY < drawY + option.height;
                drawChip(context, tr, option.x, drawY, option.chipWidth, option.height,
                        option.label, active, chipHovered);

                String opKey = optionKey("Att.-Operator", option.label);
                String opText = inputFieldText.getOrDefault(opKey, "=");
                boolean opHovered = inViewport
                        && mouseX >= option.operatorX && mouseX < option.operatorX + option.operatorW
                        && mouseY >= drawY && mouseY < drawY + option.height;
                drawOperatorButton(context, tr, option.operatorX, drawY, option.operatorW, option.height,
                        opText, active, opHovered);

                String amountKey = optionKey("Att.-Anzahl", option.label);
                boolean amountFocused = amountKey.equals(focusedInputKey);
                String amountText = inputFieldText.getOrDefault(amountKey, "");
                drawTextBox(context, tr, option.countFieldX, drawY, option.countFieldW, option.height,
                        amountKey, amountText, "Wert", RowInputType.COST_AMOUNT, amountFocused, FIELD_PAD_X);

                if (active) {
                    int clearY = drawY + (option.height - option.clearButtonW) / 2;
                    boolean clearHovered = inViewport
                            && mouseX >= option.clearButtonX && mouseX < option.clearButtonX + option.clearButtonW
                            && mouseY >= clearY && mouseY < clearY + option.clearButtonW;
                    drawRowClearButton(context, option.clearButtonX, clearY, option.clearButtonW, option.clearButtonW,
                            clearHovered);
                }
            }
        }
    }

    private static void renderHoverTooltips(GuiGraphicsExtractor context, Font tr, PanelLayout layout,
                                            int mouseX, int mouseY) {
        if (mouseX < layout.contentX || mouseX >= layout.contentScrollRight
                || mouseY < layout.contentTop || mouseY >= layout.contentBottom) {
            return;
        }

        for (FilterGroup group : groups) {
            if (group.kind != FilterGroup.SectionKind.COST_ROWS) {
                continue;
            }
            for (FilterOption option : group.options) {
                if (option.pickerButtonX < 0) {
                    continue;
                }
                int rowY = option.y - scrollOffset;
                if (mouseX >= option.pickerButtonX && mouseX < option.pickerButtonX + option.pickerButtonW
                        && mouseY >= rowY && mouseY < rowY + option.height) {
                    String listName = pickerListDisplayName(option.label);
                    context.setComponentTooltipForNextFrame(tr,
                            List.of(Component.literal("Klicken um " + listName + "-Liste zu öffnen")),
                            mouseX, mouseY);
                    return;
                }
            }
        }

        if (findOperatorFieldAt(mouseX, mouseY) != null) {
            context.setComponentTooltipForNextFrame(tr,
                    List.of(Component.literal("Klicken zum wechseln (=, >=, <=)")),
                    mouseX, mouseY);
            return;
        }

        if (findClearButtonAt(mouseX, mouseY) != null) {
            context.setComponentTooltipForNextFrame(tr,
                    List.of(Component.literal("Filterzeile zurücksetzen")),
                    mouseX, mouseY);
        }
    }
}
