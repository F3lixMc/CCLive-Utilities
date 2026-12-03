package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.felix.utilities.Overall.itemviewer.data.ItemData;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterTextFormat.formatRarityLabel;

/**
 * Katalog der Filtergruppen, Kategorien und Optionen.
 */
public final class FilterCatalog {

    private FilterCatalog() {
    }

    static final String[] MODIFIER_CATEGORIES = {
            "Andere", "Herstellung", "Fähigkeiten", "Schaden", "Verteidigung", "Attribute"
    };

    private static final String[] COST_CATEGORY_LABELS = {
            "Amboss", "Ofen", "Material", "Ressource"
    };

    private static final Map<String, String> COST_CATEGORY_KEYS = Map.of(
            "Amboss", "amboss",
            "Ofen", "ofen",
            "Material", "material",
            "Ressource", "ressource"
    );

    static final Map<String, String> COST_LABEL_BY_KEY = Map.of(
            "amboss", "Amboss",
            "ofen", "Ofen",
            "material", "Material",
            "ressource", "Ressource"
    );

    static final String[] ATTRIBUTE_LABELS = {
            "Ebene", "Schaden", "Rüstung", "Abbaugeschwindigkeit", "ItemScore"
    };

    static final Map<String, String> ATTRIBUTE_SEARCH_NAME = Map.of(
            "Ebene", "Ebene",
            "Schaden", "Schaden",
            "Rüstung", "Rüstung",
            "Abbaugeschwindigkeit", "Abbaugeschwindigkeit",
            "ItemScore", "ItemScore"
    );

    public static final List<String> RARITY_ORDER = List.of(
            "common", "uncommon", "rare", "epic", "legendary"
    );

    static final Set<String> EQUIPMENT_OR_GROUP_TITLES = Set.of(
            "Rüstung", "Angel-Komponenten", "Waffen", "Werkzeuge"
    );

    static final List<String> SECTION_TITLES = List.of(
            "Rüstung",
            "Waffen",
            "Werkzeuge",
            "Angel-Komponenten",
            "Typ",
            "Seltenheit",
            "Schmiedezustand",
            "Modifier",
            "Kosten",
            "Attribute"
    );

    /** Feste Filter-Gruppen (Titel → Definition). */
    static final List<FilterGroupDef> FILTER_GROUP_DEFS = List.of(
            new FilterGroupDef("Rüstung", FilterGroup.SectionKind.CHIPS, List.of(
                    tag("Helm", "helm"),
                    tag("Brust", "brust"),
                    tag("Hose", "hose"),
                    tag("Schuhe", "schuhe"),
                    tag("Ring", "ring"),
                    tag("Handschuhe", "handschuhe"),
                    tag("Schulter", "schulter"),
                    tag("Halskette", "halskette"),
                    tag("Gürtel", "gürtel")
            )),
            new FilterGroupDef("Werkzeuge", FilterGroup.SectionKind.CHIPS, List.of(
                    tag("Spitzhacke", "spitzhacke"),
                    tags("Axt", "#werkzeug", "#axt"),
                    tag("Hacke", "hacke"),
                    tag("Angel", "angel")
            )),
            new FilterGroupDef("Waffen", FilterGroup.SectionKind.CHIPS, List.of(
                    tag("Schwert", "schwert"),
                    tags("Axt", "#waffe", "#axt"),
                    tag("Bogen", "bogen"),
                    tag("Armbrust", "armbrust")
            )),
            new FilterGroupDef("Angel-Komponenten", FilterGroup.SectionKind.CHIPS, List.of(
                    tag("Gewicht", "gewicht"),
                    tag("Haken", "haken"),
                    tag("Rolle", "rolle"),
                    tag("Köder", "köder"),
                    tag("Schnur", "schnur"),
                    tag("Pose", "pose"),
                    tag("Rute", "rute"),
                    tag("Spinner", "spinner")
            )),
            new FilterGroupDef("Typ", FilterGroup.SectionKind.CHIPS, List.of(
                    tag("Platte", "platte"),
                    tag("Leder", "leder"),
                    tag("Accessoire", "accessoire"),
                    tag("Waffe", "waffe"),
                    tags("Werkzeug", "#werkzeug", "#werkzeuge")
            )),
            new FilterGroupDef("Seltenheit", FilterGroup.SectionKind.CHIPS, rarityOptions()),
            new FilterGroupDef("Schmiedezustand", FilterGroup.SectionKind.CHIPS, forgingOptions()),
            new FilterGroupDef("Modifier", FilterGroup.SectionKind.MODIFIERS, modifierOptions()),
            new FilterGroupDef("Kosten", FilterGroup.SectionKind.COST_ROWS, costCategoryOptions()),
            new FilterGroupDef("Attribute", FilterGroup.SectionKind.ATTRIBUTE_ROWS, attributeOptions())
    );

    static void rebuildGroups(List<ItemData> items) {
        groups.clear();
        Map<String, FilterGroupDef> defsByTitle = new LinkedHashMap<>();
        for (FilterGroupDef def : FILTER_GROUP_DEFS) {
            defsByTitle.put(def.title, def);
        }
        for (String title : SECTION_TITLES) {
            FilterGroupDef def = defsByTitle.get(title);
            if (def == null) {
                continue;
            }
            List<FilterOption> options = new ArrayList<>();
            RowInputType inputType = rowInputTypeForKind(def.kind);
            for (FilterOptionDef optionDef : def.options) {
                options.add(new FilterOption(optionDef.label, optionDef.tokens, inputType));
            }
            groups.add(new FilterGroup(def.title, def.kind, options));
        }
    }

    private static RowInputType rowInputTypeForKind(FilterGroup.SectionKind kind) {
        return switch (kind) {
            case MODIFIERS -> RowInputType.MODIFIER_DIGIT;
            case COST_ROWS -> RowInputType.COST_ITEM;
            case ATTRIBUTE_ROWS -> RowInputType.COST_AMOUNT;
            case CHIPS -> RowInputType.NONE;
        };
    }

    public static FilterOptionDef tag(String label, String tagName) {
        return new FilterOptionDef(label, "#" + tagName.toLowerCase(Locale.ROOT));
    }

    private static FilterOptionDef tags(String label, String... tokens) {
        return new FilterOptionDef(label, tokens);
    }

    private static List<FilterOptionDef> costCategoryOptions() {
        List<FilterOptionDef> options = new ArrayList<>();
        for (String label : COST_CATEGORY_LABELS) {
            String category = COST_CATEGORY_KEYS.get(label);
            options.add(new FilterOptionDef(label, category));
        }
        return options;
    }

    private static List<FilterOptionDef> attributeOptions() {
        List<FilterOptionDef> options = new ArrayList<>();
        for (String label : ATTRIBUTE_LABELS) {
            options.add(new FilterOptionDef(label, "@" + label));
        }
        return options;
    }

    private static List<FilterOptionDef> modifierOptions() {
        List<FilterOptionDef> options = new ArrayList<>();
        for (String modifier : MODIFIER_CATEGORIES) {
            options.add(new FilterOptionDef(modifier, "+" + modifier));
        }
        return options;
    }

    private static List<FilterOptionDef> rarityOptions() {
        List<FilterOptionDef> options = new ArrayList<>();
        for (String rarity : RARITY_ORDER) {
            options.add(new FilterOptionDef(formatRarityLabel(rarity), "#" + rarity));
        }
        return options;
    }

    private static List<FilterOptionDef> forgingOptions() {
        return List.of(
                tag("Frostgeschmiedet", "frostgeschmiedet"),
                tag("Lavageschmiedet", "lavageschmiedet"),
                tag("Titangeschmiedet", "titangeschmiedet"),
                tag("Drachengeschmiedet", "drachengeschmiedet"),
                tag("Dämonengeschmiedet", "dämonengeschmiedet"),
                tag("Blitzgeschmiedet", "blitzgeschmiedet"),
                tag("Sternengeschmiedet", "sternengeschmiedet")
        );
    }
}
