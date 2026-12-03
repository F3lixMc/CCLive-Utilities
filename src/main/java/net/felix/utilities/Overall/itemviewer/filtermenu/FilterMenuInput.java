package net.felix.utilities.Overall.itemviewer.filtermenu;

import com.mojang.blaze3d.platform.InputConstants;
import net.felix.utilities.Overall.itemviewer.search.SearchFieldState;
import net.felix.utilities.Overall.ui.UiPanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu.close;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu.open;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuLayout.computePanelLayout;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.focusedInputKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.hovered;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.openPickerKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarDragging;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.scrollOffset;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.scrollbarDragging;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.selectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.applySelections;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.clearAllInputFields;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.clearAttributeRow;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.clearCostRow;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.commitInputFieldChange;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isAttributeRowActive;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isAttributeRowHasAmount;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isCostRowActive;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.isCostRowHasAmount;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.optionKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.toggleOption;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.COST_MENU_OPERATORS;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.clampCursor;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.clearInputField;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.deleteAfterCursor;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.deleteBeforeCursor;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.deleteSelection;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.findInputFieldAt;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.focusInputFieldAtMouse;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.getInputTypeForKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.getOrCreateState;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.insertAtCursor;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.isCtrlDown;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.isItemScoreAmountField;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.isModifierOnlyKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.isShiftDown;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.moveCursorHorizontal;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.moveCursorTo;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.resolveDigitKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.resolveItemTextKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.setInputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.updateInputCursorBlink;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.handleItemPickerDropdownClick;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.handlePickerScroll;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.handlePickerScrollbarClick;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.handlePickerScrollbarDrag;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.handlePickerScrollbarRelease;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.isMouseOverItemPickerDropdown;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.resetPickerScrollbarState;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.toggleItemPicker;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.finalizeScrollLayout;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.handleAreaScroll;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.handleScrollbarClick;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.handleScrollbarDrag;
import static net.felix.utilities.Overall.itemviewer.filtermenu.MainScrollbar.handleScrollbarRelease;

/**
 * Maus- und Tastatur-Eingaben des Filter-Menues (Klick, Scroll, Drag, Taste).
 */
public final class FilterMenuInput {

    private FilterMenuInput() {
    }

    public static boolean handleClick(double mouseX, double mouseY, int button) {
        if (!open) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return false;
        }
        PanelLayout layout = computePanelLayout(client);
        Font tr = client.font;
        finalizeScrollLayout(layout, tr);

        if (openPickerKey != null && isMouseOverItemPickerDropdown(mouseX, mouseY)) {
            if (button == 0) {
                if (handlePickerScrollbarClick(mouseX, mouseY)) {
                    return true;
                }
                if (handleItemPickerDropdownClick(mouseX, mouseY)) {
                    return true;
                }
            }
            return true;
        }

        boolean insidePanel = mouseX >= layout.boxX && mouseX < layout.boxX + layout.boxWidth
                && mouseY >= layout.boxY && mouseY < layout.boxY + layout.boxHeight;
        if (!insidePanel) {
            if (button == 0) {
                close();
                return true;
            }
            return false;
        }

        boolean inViewport = mouseX >= layout.contentX && mouseX < layout.contentScrollRight
                && mouseY >= layout.contentTop && mouseY < layout.contentBottom;

        if (button == 1) {
            if (inViewport) {
                String inputKey = findInputFieldAt(mouseX, mouseY);
                if (inputKey != null) {
                    clearInputField(inputKey);
                    focusedInputKey = inputKey;
                    commitInputFieldChange(inputKey);
                }
            }
            return true;
        }

        if (button != 0) {
            return true;
        }

        if (UiPanel.isCloseHovered(layout.boxX, layout.boxY, layout.boxWidth, mouseX, mouseY)) {
            close();
            return true;
        }

        if (mouseX >= layout.clearX && mouseX < layout.clearX + layout.clearW
                && mouseY >= layout.clearY && mouseY < layout.clearY + layout.clearH) {
            selectedOptionKeys.clear();
            clearAllInputFields();
            focusedInputKey = null;
            openPickerKey = null;
            resetPickerScrollbarState();
            applySelections();
            return true;
        }

        if (layout.scrollable && handleScrollbarClick(mouseX, mouseY, layout)) {
            openPickerKey = null;
            resetPickerScrollbarState();
            return true;
        }

        if (inViewport) {
            String inputKey = findInputFieldAt(mouseX, mouseY);
            if (inputKey != null) {
                openPickerKey = null;
                resetPickerScrollbarState();
                focusedInputKey = inputKey;
                focusInputFieldAtMouse(tr, inputKey, mouseX);
                SearchFieldState.blurSearchFieldFocus();
                updateInputCursorBlink();
                return true;
            }

            String operatorKey = findOperatorFieldAt(mouseX, mouseY);
            if (operatorKey != null) {
                openPickerKey = null;
                resetPickerScrollbarState();
                focusedInputKey = null;
                cycleCostOperator(operatorKey);
                return true;
            }

            String pickerKey = findPickerButtonAt(mouseX, mouseY);
            if (pickerKey != null) {
                focusedInputKey = null;
                toggleItemPicker(pickerKey);
                return true;
            }

            String clearKey = findClearButtonAt(mouseX, mouseY);
            if (clearKey != null) {
                openPickerKey = null;
                resetPickerScrollbarState();
                handleRowClearClick(clearKey);
                return true;
            }

            for (FilterGroup group : groups) {
                if (group.kind == FilterGroup.SectionKind.COST_ROWS) {
                    continue;
                }
                for (FilterOption option : group.options) {
                    int hitY = option.y - scrollOffset;
                    if (mouseX >= option.x && mouseX < option.x + option.chipWidth
                            && mouseY >= hitY && mouseY < hitY + option.height) {
                        openPickerKey = null;
                        resetPickerScrollbarState();
                        focusedInputKey = null;
                        toggleOption(group, option);
                        return true;
                    }
                }
            }
        }

        focusedInputKey = null;
        if (openPickerKey != null) {
            openPickerKey = null;
            resetPickerScrollbarState();
        }
        return true;
    }

    public static boolean handleScroll(double mouseX, double mouseY, double vertical) {
        if (!open) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return false;
        }
        PanelLayout layout = computePanelLayout(client);
        finalizeScrollLayout(layout, client.font);

        boolean overPanel = mouseX >= layout.boxX && mouseX < layout.boxX + layout.boxWidth
                && mouseY >= layout.boxY && mouseY < layout.boxY + layout.boxHeight;
        boolean overDropdown = isMouseOverItemPickerDropdown(mouseX, mouseY);

        if (openPickerKey != null && (overPanel || overDropdown)) {
            if (handlePickerScroll(vertical)) {
                return true;
            }
            if (overDropdown) {
                return true;
            }
        }

        if (!hovered && !overPanel) {
            return false;
        }
        if (overPanel) {
            focusedInputKey = null;
            if (openPickerKey != null) {
                openPickerKey = null;
                resetPickerScrollbarState();
            }
            handleAreaScroll(mouseX, mouseY, vertical, layout);
            return true;
        }
        return false;
    }

    public static boolean handleMouseDrag(double mouseX, double mouseY, int button) {
        if (!open || button != 0) {
            return false;
        }
        if (pickerScrollbarDragging) {
            return handlePickerScrollbarDrag(mouseX, mouseY, button);
        }
        if (!scrollbarDragging) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return false;
        }
        PanelLayout layout = computePanelLayout(client);
        finalizeScrollLayout(layout, client.font);
        if (!layout.scrollable) {
            return false;
        }
        return handleScrollbarDrag(mouseX, mouseY, button, layout);
    }

    public static boolean handleMouseRelease(double mouseX, double mouseY, int button) {
        if (pickerScrollbarDragging && button == 0) {
            return handlePickerScrollbarRelease(button);
        }
        if (!scrollbarDragging || button != 0) {
            return false;
        }
        return handleScrollbarRelease(button);
    }

    public static boolean isScrollbarDragging() {
        return scrollbarDragging || pickerScrollbarDragging;
    }

    public static boolean handleKeyPress(int keyCode, int scanCode, int modifiers) {
        if (!open || focusedInputKey == null) {
            return false;
        }

        updateInputCursorBlink();

        if (isModifierOnlyKey(keyCode)) {
            return true;
        }

        if (keyCode == InputConstants.KEY_ESCAPE) {
            focusedInputKey = null;
            return true;
        }

        InputFieldState state = getOrCreateState(focusedInputKey);
        String text = inputFieldText.getOrDefault(focusedInputKey, "");
        state.cursor = clampCursor(state.cursor, text.length());

        if (isCtrlDown(modifiers)) {
            if (keyCode == InputConstants.KEY_A) {
                if (!text.isEmpty()) {
                    state.selectionStart = 0;
                    state.selectionEnd = text.length();
                    state.cursor = text.length();
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_C) {
                if (state.hasSelection()) {
                    int min = state.selectionMin();
                    int max = state.selectionMax();
                    Minecraft client = Minecraft.getInstance();
                    if (client != null) {
                        client.keyboardHandler.setClipboard(text.substring(min, max));
                    }
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_V) {
                Minecraft client = Minecraft.getInstance();
                if (client != null) {
                    String clipboard = client.keyboardHandler.getClipboard();
                    if (clipboard != null && !clipboard.isEmpty()) {
                        insertAtCursor(clipboard);
                    }
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_X) {
                if (state.hasSelection()) {
                    int min = state.selectionMin();
                    int max = state.selectionMax();
                    Minecraft client = Minecraft.getInstance();
                    if (client != null) {
                        client.keyboardHandler.setClipboard(text.substring(min, max));
                    }
                    text = deleteSelection(text, state);
                    inputFieldText.put(focusedInputKey, text);
                    commitInputFieldChange(focusedInputKey);
                }
                return true;
            }
        }

        if (keyCode == InputConstants.KEY_BACKSPACE) {
            text = deleteBeforeCursor(text, state);
            inputFieldText.put(focusedInputKey, text);
            commitInputFieldChange(focusedInputKey);
            return true;
        }
        if (keyCode == InputConstants.KEY_DELETE) {
            text = deleteAfterCursor(text, state);
            inputFieldText.put(focusedInputKey, text);
            commitInputFieldChange(focusedInputKey);
            return true;
        }
        if (keyCode == InputConstants.KEY_LEFT) {
            moveCursorHorizontal(text, state, -1, isShiftDown(modifiers));
            return true;
        }
        if (keyCode == InputConstants.KEY_RIGHT) {
            moveCursorHorizontal(text, state, 1, isShiftDown(modifiers));
            return true;
        }
        if (keyCode == InputConstants.KEY_HOME) {
            moveCursorTo(text, state, 0, isShiftDown(modifiers));
            return true;
        }
        if (keyCode == InputConstants.KEY_END) {
            moveCursorTo(text, state, text.length(), isShiftDown(modifiers));
            return true;
        }
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            focusedInputKey = null;
            return true;
        }

        RowInputType inputType = getInputTypeForKey(focusedInputKey);
        if (inputType == RowInputType.MODIFIER_DIGIT) {
            Character digit = resolveDigitKey(keyCode);
            if (digit != null) {
                insertAtCursor(String.valueOf(digit));
                return true;
            }
        } else if (inputType == RowInputType.COST_AMOUNT) {
            Character digit = resolveDigitKey(keyCode);
            if (digit != null) {
                insertAtCursor(String.valueOf(digit));
                return true;
            }
            if (isItemScoreAmountField(focusedInputKey)
                    && (keyCode == InputConstants.KEY_PERIOD || keyCode == InputConstants.KEY_COMMA
                    || keyCode == InputConstants.KEY_NUMPADCOMMA)) {
                insertAtCursor(".");
                return true;
            }
        } else if (inputType == RowInputType.COST_ITEM) {
            String typed = resolveItemTextKey(keyCode, modifiers);
            if (typed != null) {
                insertAtCursor(typed);
                return true;
            }
        }

        return true;
    }

    private static void cycleCostOperator(String operatorKey) {
        String current = inputFieldText.getOrDefault(operatorKey, "=");
        int index = COST_MENU_OPERATORS.indexOf(current);
        String next = COST_MENU_OPERATORS.get((index + 1) % COST_MENU_OPERATORS.size());
        setInputFieldText(operatorKey, next);
        int separator = operatorKey.indexOf('\0');
        if (separator >= 0) {
            String groupTitle = operatorKey.substring(0, separator);
            String label = operatorKey.substring(separator + 1);
            boolean hasAmount = "Att.-Operator".equals(groupTitle)
                    ? isAttributeRowHasAmount(label)
                    : isCostRowHasAmount(label);
            if (hasAmount) {
                applySelections();
            }
        }
    }

    static String findOperatorFieldAt(double mouseX, double mouseY) {
        for (FilterGroup group : groups) {
            if (group.kind != FilterGroup.SectionKind.COST_ROWS
                    && group.kind != FilterGroup.SectionKind.ATTRIBUTE_ROWS) {
                continue;
            }
            for (FilterOption option : group.options) {
                int rowY = option.y - scrollOffset;
                if (mouseX >= option.operatorX && mouseX < option.operatorX + option.operatorW
                        && mouseY >= rowY && mouseY < rowY + option.height) {
                    String prefix = group.kind == FilterGroup.SectionKind.ATTRIBUTE_ROWS ? "Att.-Operator" : "Operator";
                    return optionKey(prefix, option.label);
                }
            }
        }
        return null;
    }

    private static String findPickerButtonAt(double mouseX, double mouseY) {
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
                    return optionKey("Item", option.label);
                }
            }
        }
        return null;
    }

    static String findClearButtonAt(double mouseX, double mouseY) {
        for (FilterGroup group : groups) {
            if (group.kind != FilterGroup.SectionKind.COST_ROWS
                    && group.kind != FilterGroup.SectionKind.ATTRIBUTE_ROWS) {
                continue;
            }
            for (FilterOption option : group.options) {
                boolean active = group.kind == FilterGroup.SectionKind.COST_ROWS
                        ? isCostRowActive(option.label)
                        : isAttributeRowActive(option.label);
                if (!active || option.clearButtonX < 0) {
                    continue;
                }
                int rowY = option.y - scrollOffset;
                int clearY = rowY + (option.height - option.clearButtonW) / 2;
                if (mouseX >= option.clearButtonX && mouseX < option.clearButtonX + option.clearButtonW
                        && mouseY >= clearY && mouseY < clearY + option.clearButtonW) {
                    String prefix = group.kind == FilterGroup.SectionKind.ATTRIBUTE_ROWS ? "Attribute" : "Item";
                    return optionKey(prefix, option.label);
                }
            }
        }
        return null;
    }

    private static void handleRowClearClick(String clearKey) {
        int separator = clearKey.indexOf('\0');
        if (separator < 0) {
            return;
        }
        String prefix = clearKey.substring(0, separator);
        String label = clearKey.substring(separator + 1);
        if ("Attribute".equals(prefix)) {
            clearAttributeRow(label);
        } else {
            clearCostRow(label);
        }
    }
}
