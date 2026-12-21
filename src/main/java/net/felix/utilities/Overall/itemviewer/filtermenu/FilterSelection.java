package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.Map;
import net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterCatalog.ATTRIBUTE_LABELS;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.draftInputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.draftSelectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.focusedInputKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldStates;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.openPickerKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.selectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.COST_MENU_OPERATORS;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.setInputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.ItemPicker.resetPickerScrollbarState;
import static net.felix.utilities.Overall.itemviewer.filtermenu.SearchQueryBuilder.buildSearchFromSelectedOptions;
import static net.felix.utilities.Overall.itemviewer.filtermenu.SearchQueryBuilder.extractAmountDigits;
import static net.felix.utilities.Overall.itemviewer.filtermenu.SearchQueryBuilder.extractDecimalAmount;

/**
 * Auswahl der Filter-Optionen: umschalten, zuruecksetzen, Entwuerfe sichern und wiederherstellen.
 */
public final class FilterSelection {

    private FilterSelection() {
    }

    static FilterGroup findGroupByTitle(String title) {
        for (FilterGroup group : groups) {
            if (group.title.equals(title)) {
                return group;
            }
        }
        return null;
    }

    static String optionKey(String groupTitle, String optionLabel) {
        return groupTitle + '\0' + optionLabel;
    }

    static void toggleOption(FilterGroup group, FilterOption option) {
        if (group.kind == FilterGroup.SectionKind.ATTRIBUTE_ROWS) {
            toggleAttributeChip(option.label);
            return;
        }
        String key = optionKey(group.title, option.label);
        if (selectedOptionKeys.contains(key)) {
            selectedOptionKeys.remove(key);
        } else {
            selectedOptionKeys.add(key);
        }
        applySelections();
    }

    static void toggleAttributeChip(String label) {
        if (isAttributeRowActive(label)) {
            clearAttributeRow(label);
            return;
        }
        selectedOptionKeys.add(optionKey("Attribute", label));
        applySelections();
    }

    static void clearCostRow(String label) {
        String itemKey = optionKey("Item", label);
        String opKey = optionKey("Operator", label);
        String amountKey = optionKey("Anzahl", label);
        setInputFieldText(itemKey, "");
        setInputFieldText(opKey, "=");
        setInputFieldText(amountKey, "");
        selectedOptionKeys.remove(itemKey);
        selectedOptionKeys.remove(opKey);
        selectedOptionKeys.remove(amountKey);
        draftSelectedOptionKeys.remove(itemKey);
        draftSelectedOptionKeys.remove(opKey);
        draftSelectedOptionKeys.remove(amountKey);
        if (itemKey.equals(focusedInputKey) || amountKey.equals(focusedInputKey)) {
            focusedInputKey = null;
        }
        if (itemKey.equals(openPickerKey)) {
            openPickerKey = null;
            resetPickerScrollbarState();
        }
        applySelections();
    }

    static void clearAttributeRow(String label) {
        String attrKey = optionKey("Attribute", label);
        String opKey = optionKey("Att.-Operator", label);
        String amountKey = optionKey("Att.-Anzahl", label);
        selectedOptionKeys.remove(attrKey);
        selectedOptionKeys.remove(opKey);
        selectedOptionKeys.remove(amountKey);
        draftSelectedOptionKeys.remove(attrKey);
        draftSelectedOptionKeys.remove(opKey);
        draftSelectedOptionKeys.remove(amountKey);
        setInputFieldText(opKey, "=");
        setInputFieldText(amountKey, "");
        if (amountKey.equals(focusedInputKey)) {
            focusedInputKey = null;
        }
        applySelections();
    }

    static boolean isCostRowActive(String label) {
        return isCostRowHasItem(label) || isCostRowHasAmount(label);
    }

    static boolean isCostRowHasItem(String label) {
        return !inputFieldText.getOrDefault(optionKey("Item", label), "").trim().isEmpty();
    }

    static boolean isCostRowHasAmount(String label) {
        String raw = inputFieldText.getOrDefault(optionKey("Anzahl", label), "").trim();
        return !extractAmountDigits(raw).isEmpty();
    }

    static boolean isAttributeRowActive(String label) {
        return isAttributeChipSelected(label) || isAttributeRowHasAmount(label);
    }

    static boolean isAttributeChipSelected(String label) {
        return selectedOptionKeys.contains(optionKey("Attribute", label));
    }

    static boolean isAttributeRowHasAmount(String label) {
        String raw = inputFieldText.getOrDefault(optionKey("Att.-Anzahl", label), "").trim();
        String parsed = "ItemScore".equals(label) ? extractDecimalAmount(raw) : extractAmountDigits(raw);
        return !parsed.isEmpty();
    }

    static int countActiveFilters() {
        int count = 0;
        for (FilterGroup group : groups) {
            for (FilterOption option : group.options) {
                if (isOptionSelected(group, option)) {
                    count++;
                }
            }
        }
        return count;
    }

    static boolean isMultiSelectGroup(String groupTitle) {
        return true;
    }

    static String displayGroupTitle(String groupTitle) {
        return groupTitle;
    }

    static boolean isAttributeLabel(String label) {
        for (String attributeLabel : ATTRIBUTE_LABELS) {
            if (attributeLabel.equals(label)) {
                return true;
            }
        }
        return false;
    }

    static String attributeLabelForStatName(String statName) {
        if (statName == null) {
            return null;
        }
        for (String label : ATTRIBUTE_LABELS) {
            if (label.equalsIgnoreCase(statName)) {
                return label;
            }
        }
        return null;
    }

    static boolean isOptionSelected(FilterGroup group, FilterOption option) {
        return switch (group.kind) {
            case COST_ROWS -> isCostRowActive(option.label);
            case ATTRIBUTE_ROWS -> isAttributeRowActive(option.label);
            case CHIPS, MODIFIERS -> selectedOptionKeys.contains(optionKey(group.title, option.label));
        };
    }

    static void applySelections() {
        String search = buildSearchFromSelectedOptions();
        ItemFilterPipeline.setSearchFromFilterMenu(search);
    }

    static void persistAllInputDrafts() {
        draftInputFieldText.putAll(inputFieldText);
        draftSelectedOptionKeys.clear();
        for (String key : selectedOptionKeys) {
            if (isPersistedSelectionKey(key)) {
                draftSelectedOptionKeys.add(key);
            }
        }
    }

    static void commitInputFieldChange(String inputKey) {
        String value = inputFieldText.getOrDefault(inputKey, "");
        draftInputFieldText.put(inputKey, value);
        if (inputKey.startsWith("Modifier\0")) {
            if (!value.trim().isEmpty()) {
                selectedOptionKeys.add(inputKey);
            }
            if (selectedOptionKeys.contains(inputKey)) {
                applySelections();
            }
            return;
        }
        if (inputKey.startsWith("Item\0") || inputKey.startsWith("Anzahl\0") || inputKey.startsWith("Att.-Anzahl\0")) {
            applySelections();
            return;
        }
        if (selectedOptionKeys.contains(inputKey)) {
            applySelections();
        }
    }

    static void restoreInputDrafts() {
        for (Map.Entry<String, String> entry : draftInputFieldText.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (value == null || value.isEmpty()) {
                continue;
            }
            if (key.startsWith("Operator\0") || key.startsWith("Att.-Operator\0")) {
                String label = key.substring(key.indexOf('\0') + 1);
                boolean hasAmount = key.startsWith("Operator\0")
                        ? isCostRowHasAmount(label)
                        : isAttributeRowHasAmount(label);
                if (!hasAmount && "=".equals(inputFieldText.getOrDefault(key, "="))
                        && COST_MENU_OPERATORS.contains(value)) {
                    inputFieldText.put(key, value);
                }
                continue;
            }
            if (inputFieldText.getOrDefault(key, "").isEmpty()) {
                if (key.startsWith("Modifier\0") || draftSelectedOptionKeys.contains(key)) {
                    inputFieldText.put(key, value);
                }
            }
        }
    }

    static void restoreSelectionDrafts() {
        for (String key : draftSelectedOptionKeys) {
            if (key.startsWith("Modifier\0") || key.startsWith("Attribute\0")) {
                selectedOptionKeys.add(key);
            }
        }
    }

    private static boolean isPersistedSelectionKey(String key) {
        return key.startsWith("Modifier\0") || key.startsWith("Attribute\0");
    }

    static void ensureInputFields() {
        for (FilterGroup group : groups) {
            for (FilterOption option : group.options) {
                switch (group.kind) {
                    case MODIFIERS -> inputFieldText.putIfAbsent(optionKey("Modifier", option.label), "");
                    case COST_ROWS -> {
                        inputFieldText.putIfAbsent(optionKey("Item", option.label), "");
                        inputFieldText.putIfAbsent(optionKey("Operator", option.label), "=");
                        inputFieldText.putIfAbsent(optionKey("Anzahl", option.label), "");
                    }
                    case ATTRIBUTE_ROWS -> {
                        inputFieldText.putIfAbsent(optionKey("Att.-Operator", option.label), "=");
                        inputFieldText.putIfAbsent(optionKey("Att.-Anzahl", option.label), "");
                    }
                    case CHIPS -> {
                    }
                }
            }
        }
    }

    static void resetInputFieldsForSync() {
        inputFieldText.clear();
        inputFieldStates.clear();
        ensureInputFields();
    }

    static void clearAllInputFields() {
        resetInputFieldsForSync();
        draftInputFieldText.clear();
        draftSelectedOptionKeys.clear();
    }
}
