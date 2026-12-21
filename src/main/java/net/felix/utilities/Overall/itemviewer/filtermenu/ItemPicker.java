package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.List;
import net.felix.utilities.Overall.itemviewer.search.CostNamePickerEntry;
import net.felix.utilities.Overall.itemviewer.search.SearchFieldState;
import net.felix.utilities.Overall.itemviewer.search.SearchSuggestions;
import net.felix.utilities.Overall.itemviewer.ui.ViewerState;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_FLOOR_LABEL_COLOR;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_FLOOR_LABEL_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_MAX_VISIBLE;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_OPTION_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_PADDING;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.PICKER_SCROLLBAR_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.focusedInputKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.openPickerKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerDropdownEntries;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerDropdownH;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerDropdownW;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerDropdownX;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerDropdownY;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScroll;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollOffset;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarDragOffset;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarDragging;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarTrackBottom;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarTrackTop;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarTrackX;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.pickerScrollbarVisible;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.scrollOffset;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.commitInputFieldChange;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.setInputFieldText;

/**
 * Dropdown zur Auswahl von Item-Namen (Rendern, Scrollbar, Klick) im Kit-Stil.
 */
public final class ItemPicker {

    private ItemPicker() {
    }

    static String pickerListDisplayName(String label) {
        if ("Ressource".equals(label)) {
            return "Ressourcen";
        }
        return label;
    }

    static void resetPickerScrollbarState() {
        pickerScrollOffset = 0;
        pickerScroll.setScrollOffset(0);
        pickerScroll.mouseReleased(0);
        pickerScrollbarDragging = false;
        pickerScrollbarDragOffset = 0;
        pickerScrollbarVisible = false;
    }

    static void toggleItemPicker(String fieldKey) {
        if (fieldKey.equals(openPickerKey)) {
            openPickerKey = null;
            resetPickerScrollbarState();
            return;
        }
        openPickerKey = fieldKey;
        resetPickerScrollbarState();
        focusedInputKey = fieldKey;
        SearchFieldState.blurSearchFieldFocus();
    }

    private static List<CostNamePickerEntry> getPickerEntries(String fieldKey) {
        int separator = fieldKey.indexOf('\0');
        if (separator < 0) {
            return List.of();
        }
        String label = fieldKey.substring(separator + 1);
        return switch (label) {
            case "Material" -> SearchSuggestions.getKnownMaterialPickerEntries();
            case "Ressource" -> SearchSuggestions.getKnownResourcePickerEntries();
            case "Amboss" -> SearchSuggestions.getKnownAmbossPickerEntries();
            case "Ofen" -> SearchSuggestions.getKnownOfenPickerEntries();
            default -> List.of();
        };
    }

    private static FilterOption findOptionForKey(String fieldKey) {
        if (fieldKey == null) {
            return null;
        }
        int separator = fieldKey.indexOf('\0');
        if (separator < 0) {
            return null;
        }
        String label = fieldKey.substring(separator + 1);
        for (FilterGroup group : groups) {
            if (group.kind != FilterGroup.SectionKind.COST_ROWS) {
                continue;
            }
            for (FilterOption option : group.options) {
                if (label.equals(option.label)) {
                    return option;
                }
            }
        }
        return null;
    }

    static boolean isMouseOverItemPickerDropdown(double mouseX, double mouseY) {
        return openPickerKey != null
                && mouseX >= pickerDropdownX && mouseX < pickerDropdownX + pickerDropdownW
                && mouseY >= pickerDropdownY && mouseY < pickerDropdownY + pickerDropdownH;
    }

    static void renderOpenItemPicker(GuiGraphicsExtractor context, Font tr, PanelLayout layout) {
        pickerScrollbarVisible = false;
        if (openPickerKey == null) {
            pickerDropdownEntries = List.of();
            return;
        }
        FilterOption option = findOptionForKey(openPickerKey);
        if (option == null || option.pickerButtonX < 0) {
            return;
        }

        List<CostNamePickerEntry> entries = getPickerEntries(openPickerKey);
        pickerDropdownEntries = entries;
        int rowY = option.y - scrollOffset;
        int anchorX = option.itemFieldX > 0 ? option.itemFieldX : option.pickerButtonX;

        if (entries.isEmpty()) {
            int listW = Math.max(100, tr.width("Keine Einträge") + PICKER_PADDING * 2 + 2);
            int listH = PICKER_OPTION_HEIGHT + 2;
            int listX = clampDropdownX(anchorX, listW, layout);
            int listY = resolveDropdownY(rowY, option.height, listH, layout);
            pickerDropdownX = listX;
            pickerDropdownY = listY;
            pickerDropdownW = listW;
            pickerDropdownH = listH;
            context.fill(listX, listY, listX + listW, listY + listH, UiTheme.PANEL);
            UiPanel.drawBorder(context, listX, listY, listW, listH, UiTheme.ACCENT);
            int textY = listY + 1 + (PICKER_OPTION_HEIGHT - tr.lineHeight) / 2;
            context.text(tr, "Keine Einträge", listX + 1 + PICKER_PADDING, textY, UiTheme.TEXT_MUTED, false);
            return;
        }

        int visibleCount = Math.min(PICKER_MAX_VISIBLE, entries.size());
        int innerH = visibleCount * PICKER_OPTION_HEIGHT;
        int listH = innerH + 2;
        int totalContentH = entries.size() * PICKER_OPTION_HEIGHT;
        pickerScroll.setViewHeight(innerH);
        pickerScroll.setContentHeight(totalContentH);
        boolean scrollable = pickerScroll.isScrollable();
        int trackW = scrollable ? UiScrollArea.scrollbarWidth() + PICKER_SCROLLBAR_GAP : 0;

        int maxRowWidth = 0;
        for (CostNamePickerEntry entry : entries) {
            int rowWidth = tr.width(entry.name());
            String floorLabel = entry.floorLabel();
            if (!floorLabel.isEmpty()) {
                rowWidth += PICKER_FLOOR_LABEL_GAP + tr.width(floorLabel);
            }
            maxRowWidth = Math.max(maxRowWidth, rowWidth);
        }
        int minAnchorW = option.itemFieldW + PICKER_PADDING + option.pickerButtonW;
        int desiredW = Math.max(minAnchorW, maxRowWidth + PICKER_PADDING * 2 + 2 + trackW);
        int maxAllowedW = Math.max(80, layout.boxWidth - 16);
        int listW = Math.min(desiredW, maxAllowedW);
        int listX = clampDropdownX(anchorX, listW, layout);
        int listY = resolveDropdownY(rowY, option.height, listH, layout);

        pickerDropdownX = listX;
        pickerDropdownY = listY;
        pickerDropdownW = listW;
        pickerDropdownH = listH;

        context.fill(listX, listY, listX + listW, listY + listH, UiTheme.PANEL);
        UiPanel.drawBorder(context, listX, listY, listW, listH, UiTheme.ACCENT);

        int innerX = listX + 1;
        int innerY = listY + 1;
        int contentRight = listX + listW - 1 - trackW;
        int listAreaW = Math.max(1, contentRight - innerX);
        int scroll = pickerScroll.getScrollOffset();
        pickerScrollOffset = scroll;

        context.enableScissor(innerX, innerY, contentRight, innerY + innerH);
        double mouseX = ViewerState.getLastMouseX();
        double mouseY = ViewerState.getLastMouseY();
        for (int i = 0; i < entries.size(); i++) {
            int optionY = innerY + i * PICKER_OPTION_HEIGHT - scroll;
            if (optionY + PICKER_OPTION_HEIGHT <= innerY || optionY >= innerY + innerH) {
                continue;
            }
            CostNamePickerEntry entry = entries.get(i);
            boolean hovered = mouseX >= innerX && mouseX < contentRight
                    && mouseY >= Math.max(innerY, optionY)
                    && mouseY < Math.min(innerY + innerH, optionY + PICKER_OPTION_HEIGHT);
            if (hovered) {
                context.fill(innerX, optionY, contentRight, optionY + PICKER_OPTION_HEIGHT, UiTheme.SURFACE_HOVER);
            }
            String floorLabel = entry.floorLabel();
            int floorReserve = floorLabel.isEmpty() ? 0 : PICKER_FLOOR_LABEL_GAP + tr.width(floorLabel);
            int maxNameW = Math.max(10, listAreaW - PICKER_PADDING * 2 - floorReserve);
            String shownName = trimToWidth(tr, entry.name(), maxNameW);
            int textY = optionY + (PICKER_OPTION_HEIGHT - tr.lineHeight) / 2;
            context.text(tr, shownName, innerX + PICKER_PADDING, textY, entry.textColor(), false);
            if (!floorLabel.isEmpty()) {
                int floorWidth = tr.width(floorLabel);
                context.text(tr, floorLabel, contentRight - PICKER_PADDING - floorWidth, textY,
                        PICKER_FLOOR_LABEL_COLOR, false);
            }
        }
        context.disableScissor();

        if (scrollable) {
            int trackX = listX + listW - 1 - UiScrollArea.scrollbarWidth();
            pickerScrollbarVisible = true;
            pickerScrollbarTrackX = trackX;
            pickerScrollbarTrackTop = innerY;
            pickerScrollbarTrackBottom = innerY + innerH;
            pickerScroll.drawScrollbar(context, trackX, innerY, innerH);
        }
    }

    private static int clampDropdownX(int desiredX, int listW, PanelLayout layout) {
        int minX = layout.boxX + 4;
        int maxX = Math.max(minX, layout.boxX + layout.boxWidth - 4 - listW);
        return Math.max(minX, Math.min(desiredX, maxX));
    }

    private static int resolveDropdownY(int rowY, int rowH, int listH, PanelLayout layout) {
        int belowY = rowY + rowH + 1;
        int panelBottomLimit = layout.boxY + layout.boxHeight - 4;
        if (belowY + listH <= panelBottomLimit) {
            return belowY;
        }
        int aboveY = rowY - listH - 1;
        int minY = layout.boxY + UiPanel.TITLE_BAR_HEIGHT + 2;
        return Math.max(minY, aboveY);
    }

    private static String trimToWidth(Font tr, String value, int maxWidth) {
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

    static boolean handlePickerScroll(double vertical) {
        if (openPickerKey == null || !pickerScroll.isScrollable()) {
            return false;
        }
        int delta = vertical > 0 ? -PICKER_OPTION_HEIGHT : PICKER_OPTION_HEIGHT;
        pickerScroll.setScrollOffset(pickerScroll.getScrollOffset() + delta);
        pickerScrollOffset = pickerScroll.getScrollOffset();
        return true;
    }

    static boolean handlePickerScrollbarClick(double mouseX, double mouseY) {
        if (!pickerScrollbarVisible || openPickerKey == null) {
            return false;
        }
        int trackH = pickerScrollbarTrackBottom - pickerScrollbarTrackTop;
        if (pickerScroll.mouseClicked(mouseX, mouseY, 0, pickerScrollbarTrackX, pickerScrollbarTrackTop, trackH)) {
            pickerScrollbarDragging = true;
            pickerScrollOffset = pickerScroll.getScrollOffset();
            return true;
        }
        return false;
    }

    static boolean handlePickerScrollbarDrag(double mouseX, double mouseY, int button) {
        if (!pickerScrollbarDragging || button != 0) {
            return false;
        }
        int trackH = pickerScrollbarTrackBottom - pickerScrollbarTrackTop;
        boolean handled = pickerScroll.mouseDragged(mouseX, mouseY, button, pickerScrollbarTrackTop, trackH);
        pickerScrollOffset = pickerScroll.getScrollOffset();
        return handled;
    }

    static boolean handlePickerScrollbarRelease(int button) {
        if (!pickerScrollbarDragging || button != 0) {
            return false;
        }
        pickerScrollbarDragging = false;
        return pickerScroll.mouseReleased(button);
    }

    static boolean handleItemPickerDropdownClick(double mouseX, double mouseY) {
        if (!isMouseOverItemPickerDropdown(mouseX, mouseY)) {
            return false;
        }
        if (pickerScrollbarVisible
                && mouseX >= pickerScrollbarTrackX
                && mouseX < pickerScrollbarTrackX + UiScrollArea.scrollbarWidth()) {
            return true;
        }
        if (pickerDropdownEntries.isEmpty()) {
            return true;
        }
        int innerY = pickerDropdownY + 1;
        int relativeY = (int) mouseY - innerY + pickerScroll.getScrollOffset();
        int clickedIndex = relativeY / PICKER_OPTION_HEIGHT;
        if (clickedIndex < 0 || clickedIndex >= pickerDropdownEntries.size()) {
            return true;
        }
        String selected = pickerDropdownEntries.get(clickedIndex).name();
        String fieldKey = openPickerKey;
        setInputFieldText(fieldKey, selected);
        commitInputFieldChange(fieldKey);
        focusedInputKey = fieldKey;
        openPickerKey = null;
        resetPickerScrollbarState();
        return true;
    }
}
