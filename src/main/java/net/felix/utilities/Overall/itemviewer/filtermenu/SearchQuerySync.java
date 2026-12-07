package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.felix.utilities.Overall.itemviewer.search.CostFilter;
import net.felix.utilities.Overall.itemviewer.search.FloorFilter;
import net.felix.utilities.Overall.itemviewer.search.ItemSearchParser;
import net.felix.utilities.Overall.itemviewer.search.ModifierFilter;
import net.felix.utilities.Overall.itemviewer.search.SearchQuery;
import net.felix.utilities.Overall.itemviewer.search.SearchSuggestions;
import net.felix.utilities.Overall.itemviewer.search.StatFilter;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterCatalog.COST_LABEL_BY_KEY;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterCatalog.FILTER_GROUP_DEFS;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterCatalog.MODIFIER_CATEGORIES;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.selectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.attributeLabelForStatName;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.optionKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.resetInputFieldsForSync;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterTextFormat.normalizeTagToken;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.COST_MENU_OPERATORS;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.setInputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.SearchQueryBuilder.formatStatValueForSync;

/**
 * Uebernimmt einen Suchtext zurueck in die Auswahl des Filter-Menues.
 */
public final class SearchQuerySync {

    private SearchQuerySync() {
    }

    private record TagCandidate(String groupTitle, FilterOptionDef optionDef, Set<String> normalizedTags) {
    }

    static void syncSelectionsFromSearch(String currentSearch) {
        selectedOptionKeys.clear();
        resetInputFieldsForSync();
        if (currentSearch == null || currentSearch.isBlank()) {
            return;
        }
        SearchQuery query = ItemSearchParser.parse(currentSearch.trim());
        for (ModifierFilter filter : query.modifierFilters) {
            if (filter.modifier == null) {
                continue;
            }
            for (String modifier : MODIFIER_CATEGORIES) {
                if (modifier.equalsIgnoreCase(filter.modifier)) {
                    String key = optionKey("Modifier", modifier);
                    if (filter.count != null) {
                        int count = filter.count;
                        String digit = String.valueOf(Math.abs(count) % 10);
                        setInputFieldText(key, digit);
                    }
                    selectedOptionKeys.add(key);
                    break;
                }
            }
        }
        for (CostFilter filter : query.costFilters) {
            if (filter.category == null) {
                continue;
            }
            String category = filter.category.toLowerCase(Locale.ROOT);
            if (category.startsWith("material") && !category.equals("material")) {
                category = "material";
            }
            String label = COST_LABEL_BY_KEY.get(category);
            if (label == null) {
                continue;
            }
            if (filter.itemName != null && !filter.itemName.isBlank()) {
                setInputFieldText(optionKey("Item", label), filter.itemName.trim());
            } else if (filter.amount != null) {
                setInputFieldText(optionKey("Anzahl", label), String.valueOf(filter.amount));
                String operator = filter.amountOperator != null && COST_MENU_OPERATORS.contains(filter.amountOperator)
                        ? filter.amountOperator
                        : "=";
                setInputFieldText(optionKey("Operator", label), operator);
            }
        }
        for (StatFilter filter : query.statFilters) {
            String label = attributeLabelForStatName(filter.statName);
            if (label == null) {
                continue;
            }
            if (filter.operator != null && filter.value != null) {
                setInputFieldText(optionKey("Att.-Anzahl", label), formatStatValueForSync(filter.value));
                String operator = filter.operator;
                setInputFieldText(optionKey("Att.-Operator", label),
                        COST_MENU_OPERATORS.contains(operator) ? operator : "=");
            } else {
                selectedOptionKeys.add(optionKey("Attribute", label));
            }
        }
        for (FloorFilter filter : query.floorFilters) {
            if (filter.operator == null || filter.value == null) {
                continue;
            }
            String label = "Ebene";
            setInputFieldText(optionKey("Att.-Anzahl", label), String.valueOf(filter.value));
            String operator = filter.operator;
            setInputFieldText(optionKey("Att.-Operator", label),
                    COST_MENU_OPERATORS.contains(operator) ? operator : "=");
        }

        List<TagCandidate> tagCandidates = buildChipTagCandidates();
        syncTagAlternatives(query.tagAlternatives, tagCandidates);
        syncSingleTags(query.tags, tagCandidates);
    }

    private static List<TagCandidate> buildChipTagCandidates() {
        List<TagCandidate> candidates = new ArrayList<>();
        for (FilterGroupDef def : FILTER_GROUP_DEFS) {
            if (def.kind != FilterGroup.SectionKind.CHIPS) {
                continue;
            }
            for (FilterOptionDef optionDef : def.options) {
                Set<String> normalized = new LinkedHashSet<>();
                for (String token : optionDef.tokens) {
                    normalized.add(SearchSuggestions.normalizeSearchTag(normalizeTagToken(token)));
                }
                candidates.add(new TagCandidate(def.title, optionDef, normalized));
            }
        }
        candidates.sort(Comparator.comparingInt((TagCandidate c) -> c.normalizedTags().size()).reversed());
        return candidates;
    }

    private static void syncTagAlternatives(List<List<List<String>>> tagAlternatives, List<TagCandidate> candidates) {
        if (tagAlternatives == null || tagAlternatives.isEmpty()) {
            return;
        }
        for (List<List<String>> orGroup : tagAlternatives) {
            if (orGroup == null) {
                continue;
            }
            for (List<String> conjTags : orGroup) {
                if (conjTags == null || conjTags.isEmpty()) {
                    continue;
                }
                Set<String> altSet = new LinkedHashSet<>();
                for (String tag : conjTags) {
                    if (tag != null && !tag.isEmpty()) {
                        altSet.add(SearchSuggestions.normalizeSearchTag(tag));
                    }
                }
                for (TagCandidate candidate : candidates) {
                    if (candidate.normalizedTags().equals(altSet)) {
                        selectedOptionKeys.add(optionKey(candidate.groupTitle(), candidate.optionDef().label));
                    }
                }
            }
        }
    }

    private static void syncSingleTags(List<String> tags, List<TagCandidate> candidates) {
        if (tags == null || tags.isEmpty()) {
            return;
        }
        Map<String, Integer> remainingCounts = new LinkedHashMap<>();
        for (String tag : tags) {
            if (tag != null && !tag.isEmpty()) {
                String normalized = SearchSuggestions.normalizeSearchTag(tag);
                remainingCounts.merge(normalized, 1, Integer::sum);
            }
        }
        for (TagCandidate candidate : candidates) {
            boolean matchesAll = true;
            for (String requiredTag : candidate.normalizedTags()) {
                if (remainingCounts.getOrDefault(requiredTag, 0) <= 0) {
                    matchesAll = false;
                    break;
                }
            }
            if (matchesAll) {
                selectedOptionKeys.add(optionKey(candidate.groupTitle(), candidate.optionDef().label));
                for (String consumedTag : candidate.normalizedTags()) {
                    remainingCounts.computeIfPresent(consumedTag, (k, v) -> v > 1 ? v - 1 : 0);
                }
            }
        }
    }
}
