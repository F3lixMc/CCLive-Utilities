package net.felix.utilities.Overall.itemviewer.search;

import java.util.List;
import net.felix.utilities.Overall.itemviewer.data.CostItem;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.data.ItemInfo;
import net.felix.utilities.Overall.itemviewer.data.LocationData;
import net.felix.utilities.Overall.itemviewer.data.PriceData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemSearchOrFilterTest {

    @Test
    void parsesOrAndTagExpressionsOnlyInHashPrefixedParts() {
        SearchQuery orQuery = ItemSearchParser.parse("#spitzhacke|#werkzeug&#axt, #legendary|#epic");
        assertTrue(orQuery.tags.isEmpty());
        assertEquals(2, orQuery.tagAlternatives.size());
        assertEquals(List.of(List.of("spitzhacke"), List.of("werkzeug", "axt")), orQuery.tagAlternatives.get(0));
        assertEquals(List.of(List.of("legendary"), List.of("epic")), orQuery.tagAlternatives.get(1));

        // Optional whitespace around | and & in #-parts
        SearchQuery spacedQuery = ItemSearchParser.parse("#spitzhacke | #werkzeug & #axt");
        assertEquals(1, spacedQuery.tagAlternatives.size());
        assertEquals(List.of(List.of("spitzhacke"), List.of("werkzeug", "axt")), spacedQuery.tagAlternatives.get(0));

        // Single alternative with & stays in tags
        SearchQuery andOnly = ItemSearchParser.parse("#werkzeug&#axt");
        assertTrue(andOnly.tagAlternatives.isEmpty());
        assertEquals(List.of("werkzeug", "axt"), andOnly.tags);

        // Non-# parts keep | and & literal
        SearchQuery literalPipe = ItemSearchParser.parse("Eisen | Stahl");
        assertTrue(literalPipe.tagAlternatives.isEmpty());
        assertEquals("Eisen | Stahl", literalPipe.nameSearch);

        SearchQuery literalAmp = ItemSearchParser.parse("Stahl & Glas");
        assertTrue(literalAmp.tagAlternatives.isEmpty());
        assertEquals("Stahl & Glas", literalAmp.nameSearch);

        SearchQuery costWithPipe = ItemSearchParser.parse("material:Eisen|Stahl");
        assertTrue(costWithPipe.tagAlternatives.isEmpty());
        assertEquals(1, costWithPipe.costFilters.size());
        assertEquals("Eisen", costWithPipe.costFilters.get(0).itemName);
        assertEquals("|Stahl", costWithPipe.nameSearch);

        // Single @Stat without comma still parses as stat filter
        SearchQuery statOnly = ItemSearchParser.parse("@Schaden");
        assertEquals(1, statOnly.statFilters.size());
        assertEquals("Schaden", statOnly.statFilters.get(0).statName);
        assertNull(statOnly.statFilters.get(0).operator);
        assertNull(statOnly.statFilters.get(0).value);
    }

    @Test
    void filtersItemsAcrossOrBlocksAndCombinedAndCriteria() {
        ItemData spitzhackeLegendary = item("Spitzhacke", "legendary", List.of("spitzhacke", "werkzeug"), 12, "Schaden 60", List.of("Schaden", "Schaden"), 15);
        ItemData axtWerkzeugEpic = item("Holzaxt", "epic", List.of("werkzeug", "axt"), 10, "Schaden 80", List.of("Schaden"), 20);
        ItemData axtWaffeLegendary = item("Streitaxt", "legendary", List.of("waffe", "axt"), 10, "Schaden 90", List.of("Schaden"), 20);
        ItemData schwertLegendary = item("Langschwert", "legendary", List.of("schwert", "waffe"), 10, "Schaden 100", List.of("Schaden"), 20);
        ItemData spitzhackeRare = item("Eisenspitzhacke", "rare", List.of("spitzhacke", "werkzeug"), 10, "Schaden 40", List.of(), 5);

        SearchQuery toolOrQuery = ItemSearchParser.parse("#spitzhacke|#werkzeug&#axt");
        assertTrue(ItemFilter.matchesSearch(spitzhackeLegendary, toolOrQuery));
        assertTrue(ItemFilter.matchesSearch(axtWerkzeugEpic, toolOrQuery));
        assertTrue(ItemFilter.matchesSearch(spitzhackeRare, toolOrQuery));
        assertFalse(ItemFilter.matchesSearch(axtWaffeLegendary, toolOrQuery));
        assertFalse(ItemFilter.matchesSearch(schwertLegendary, toolOrQuery));

        SearchQuery combinedQuery = ItemSearchParser.parse("#spitzhacke|#werkzeug&#axt, #legendary|#epic");
        assertTrue(ItemFilter.matchesSearch(spitzhackeLegendary, combinedQuery));
        assertTrue(ItemFilter.matchesSearch(axtWerkzeugEpic, combinedQuery));
        assertFalse(ItemFilter.matchesSearch(spitzhackeRare, combinedQuery));
        assertFalse(ItemFilter.matchesSearch(axtWaffeLegendary, combinedQuery));
        assertFalse(ItemFilter.matchesSearch(schwertLegendary, combinedQuery));

        // Combined with modifier, cost, floor, and stat filters
        SearchQuery fullQuery = ItemSearchParser.parse("#spitzhacke|#werkzeug&#axt, #legendary|#epic, +Schaden:2, material:>=10, @Ebene>=10, @Schaden>=50");
        assertTrue(ItemFilter.matchesSearch(spitzhackeLegendary, fullQuery));
        assertFalse(ItemFilter.matchesSearch(axtWerkzeugEpic, fullQuery));

        // Typ Werkzeug (#werkzeug, #werkzeuge and OR with #platte)
        ItemData platteHelm = item("Plattenhelm", "common", List.of("helm", "platte"), 1, "Rüstung 20", List.of(), 1);
        SearchQuery werkzeugQuery = ItemSearchParser.parse("#werkzeug, #werkzeuge");
        assertTrue(ItemFilter.matchesSearch(spitzhackeLegendary, werkzeugQuery));
        assertFalse(ItemFilter.matchesSearch(platteHelm, werkzeugQuery));

        SearchQuery typOrQuery = ItemSearchParser.parse("#platte|#werkzeug&#werkzeuge");
        assertTrue(ItemFilter.matchesSearch(spitzhackeLegendary, typOrQuery));
        assertTrue(ItemFilter.matchesSearch(platteHelm, typOrQuery));
        assertFalse(ItemFilter.matchesSearch(schwertLegendary, typOrQuery));

        // Direct SearchQuery.tags continues to work for external callers
        SearchQuery directTags = new SearchQuery();
        directTags.tags.add("schwert");
        assertTrue(ItemFilter.matchesSearch(schwertLegendary, directTags));
        assertFalse(ItemFilter.matchesSearch(spitzhackeLegendary, directTags));
    }

    private static ItemData item(String name, String rarity, List<String> tags, int floor, String stat,
                                 List<String> modifiers, int materialAmount) {
        ItemData item = new ItemData();
        item.name = name;
        item.tags = tags;
        item.info = new ItemInfo();
        item.info.rarity = rarity;
        item.info.stats = stat;
        item.info.modifier = modifiers;
        LocationData loc = new LocationData();
        loc.floor = "Ebene " + floor;
        item.foundAt = List.of(loc);
        item.price = new PriceData();
        CostItem cost = new CostItem();
        cost.itemName = "Eisenbarren";
        cost.amount = materialAmount;
        item.price.material1 = cost;
        return item;
    }
}
