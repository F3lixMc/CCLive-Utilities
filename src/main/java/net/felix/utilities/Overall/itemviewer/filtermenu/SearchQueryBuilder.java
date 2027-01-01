package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterCatalog.ATTRIBUTE_SEARCH_NAME;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterCatalog.EQUIPMENT_OR_GROUP_TITLES;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.selectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.optionKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.COST_MENU_OPERATORS;

/**
 * Baut aus den gewaehlten Optionen den Suchtext.
 */
public final class SearchQueryBuilder {

    private SearchQueryBuilder() {
    }

    static String buildSearchFromSelectedOptions() {
        LinkedHashSet<String> tokens = new LinkedHashSet<>();

        List<FilterOption> equipmentSelections = new ArrayList<>();
        for (FilterGroup group : groups) {
            if (!EQUIPMENT_OR_GROUP_TITLES.contains(group.title)) {
                continue;
            }
            for (FilterOption option : group.options) {
                if (selectedOptionKeys.contains(optionKey(group.title, option.label))) {
                    equipmentSelections.add(option);
                }
            }
        }
        emitOrBlock(equipmentSelections, tokens);

        for (FilterGroup group : groups) {
            if (EQUIPMENT_OR_GROUP_TITLES.contains(group.title)) {
                continue;
            }
            switch (group.kind) {
                case CHIPS -> {
                    List<FilterOption> selected = new ArrayList<>();
                    for (FilterOption option : group.options) {
                        if (selectedOptionKeys.contains(optionKey(group.title, option.label))) {
                            selected.add(option);
                        }
                    }
                    emitOrBlock(selected, tokens);
                }
                case MODIFIERS -> {
                    for (FilterOption option : group.options) {
                        if (selectedOptionKeys.contains(optionKey(group.title, option.label))) {
                            tokens.add(formatModifierSearchToken(group, option));
                        }
                    }
                }
                case COST_ROWS -> {
                    for (FilterOption option : group.options) {
                        String itemToken = formatItemCostSearchToken(option);
                        if (itemToken != null) {
                            tokens.add(itemToken);
                        }
                        String amountToken = formatAnzahlCostSearchToken(option);
                        if (amountToken != null) {
                            tokens.add(amountToken);
                        }
                    }
                }
                case ATTRIBUTE_ROWS -> {
                    for (FilterOption option : group.options) {
                        String attrAmountToken = formatAttributeAnzahlSearchToken(option);
                        if (attrAmountToken != null) {
                            tokens.add(attrAmountToken);
                        } else if (selectedOptionKeys.contains(optionKey("Attribute", option.label))) {
                            String attrOnlyToken = formatAttributeOnlySearchToken(option);
                            if (attrOnlyToken != null) {
                                tokens.add(attrOnlyToken);
                            }
                        }
                    }
                }
            }
        }
        return String.join(", ", tokens);
    }

    private static void emitOrBlock(List<FilterOption> selected, LinkedHashSet<String> tokens) {
        if (selected.isEmpty()) {
            return;
        }
        if (selected.size() == 1) {
            tokens.addAll(selected.get(0).tokens);
            return;
        }
        List<String> alternatives = new ArrayList<>(selected.size());
        for (FilterOption option : selected) {
            alternatives.add(String.join("&", option.tokens));
        }
        tokens.add(String.join("|", alternatives));
    }

    private static String formatModifierSearchToken(FilterGroup group, FilterOption option) {
        String base = option.tokens.get(0);
        String count = inputFieldText.getOrDefault(optionKey(group.title, option.label), "").trim();
        if (!count.isEmpty()) {
            return base + ":" + count;
        }
        return base;
    }

    private static String formatItemCostSearchToken(FilterOption option) {
        String category = option.tokens.get(0);
        String value = inputFieldText.getOrDefault(optionKey("Item", option.label), "").trim();
        if (value.isEmpty()) {
            return null;
        }
        return category + ":" + value;
    }

    private static String formatAnzahlCostSearchToken(FilterOption option) {
        String category = option.tokens.get(0);
        String digits = extractAmountDigits(
                inputFieldText.getOrDefault(optionKey("Anzahl", option.label), "").trim());
        if (digits.isEmpty()) {
            return null;
        }
        String operator = getCostOperatorForLabel(option.label);
        if ("=".equals(operator)) {
            return category + ":" + digits;
        }
        return category + ":" + operator + digits;
    }

    private static String getCostOperatorForLabel(String label) {
        String operator = inputFieldText.getOrDefault(optionKey("Operator", label), "=").trim();
        return COST_MENU_OPERATORS.contains(operator) ? operator : "=";
    }

    private static String getAttributeOperatorForLabel(String label) {
        String operator = inputFieldText.getOrDefault(optionKey("Att.-Operator", label), "=").trim();
        return COST_MENU_OPERATORS.contains(operator) ? operator : "=";
    }

    private static String formatAttributeOnlySearchToken(FilterOption option) {
        String searchName = ATTRIBUTE_SEARCH_NAME.get(option.label);
        return searchName != null ? "@" + searchName : null;
    }

    private static String formatAttributeAnzahlSearchToken(FilterOption option) {
        String label = option.label;
        String searchName = ATTRIBUTE_SEARCH_NAME.get(label);
        if (searchName == null) {
            return null;
        }
        String raw = inputFieldText.getOrDefault(optionKey("Att.-Anzahl", label), "").trim();
        String amountValue = "ItemScore".equals(label)
                ? extractDecimalAmount(raw)
                : extractAmountDigits(raw);
        if (amountValue.isEmpty()) {
            return null;
        }
        if ("Ebene".equals(label)) {
            amountValue = clampEbeneDigits(amountValue);
            if (amountValue.isEmpty()) {
                return null;
            }
        }
        String operator = getAttributeOperatorForLabel(label);
        if ("=".equals(operator)) {
            return "@" + searchName + "=" + amountValue;
        }
        return "@" + searchName + operator + amountValue;
    }

    static String formatStatValueForSync(double value) {
        if (value == Math.rint(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    private static String clampEbeneDigits(String digits) {
        if (digits.isEmpty()) {
            return digits;
        }
        try {
            int value = Integer.parseInt(digits);
            value = Math.max(1, Math.min(100, value));
            return String.valueOf(value);
        } catch (NumberFormatException e) {
            return digits;
        }
    }

    static String extractAmountDigits(String value) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        return digits.toString();
    }

    static String extractDecimalAmount(String value) {
        StringBuilder amount = new StringBuilder();
        boolean hasSeparator = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                amount.append(c);
            } else if ((c == '.' || c == ',') && !hasSeparator) {
                amount.append('.');
                hasSeparator = true;
            }
        }
        return amount.toString();
    }
}
