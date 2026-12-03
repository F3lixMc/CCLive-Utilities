package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.CARD_PADDING;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.contentHeight;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.draftInputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.draftSelectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.focusedInputKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.groups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldStates;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.inputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.selectedOptionKeys;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.clearAttributeRow;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.clearCostRow;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.commitInputFieldChange;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.countActiveFilters;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.optionKey;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.restoreInputDrafts;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.restoreSelectionDrafts;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterSelection.toggleOption;
import static net.felix.utilities.Overall.itemviewer.filtermenu.InputFieldEditor.setInputFieldText;
import static net.felix.utilities.Overall.itemviewer.filtermenu.SearchQueryBuilder.buildSearchFromSelectedOptions;
import static net.felix.utilities.Overall.itemviewer.filtermenu.SearchQuerySync.syncSelectionsFromSearch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FilterMenuTest {

    private static final ToIntFunction<String> MONO_WIDTH = text -> text == null ? 0 : text.length() * 6;
    private static final int LINE_HEIGHT = 9;

    @BeforeEach
    void resetState() {
        selectedOptionKeys.clear();
        draftSelectedOptionKeys.clear();
        inputFieldText.clear();
        draftInputFieldText.clear();
        inputFieldStates.clear();
        focusedInputKey = null;
        FilterCatalog.rebuildGroups(List.of());
        FilterSelection.ensureInputFields();
    }

    @Test
    void buildsExpectedSearchForSingleAndMultiOrSelections() {
        assertEquals("", buildSearchFromSelectedOptions());
        assertEquals(0, countActiveFilters());

        // Single selection keeps today's exact text
        selectedOptionKeys.add(optionKey("Werkzeuge", "Spitzhacke"));
        assertEquals("#spitzhacke", buildSearchFromSelectedOptions());
        assertEquals(1, countActiveFilters());

        // Second selection in equipment OR block produces one |-joined part with & for multi-tag options
        selectedOptionKeys.add(optionKey("Werkzeuge", "Axt"));
        assertEquals("#spitzhacke|#werkzeug&#axt", buildSearchFromSelectedOptions());
        assertEquals(2, countActiveFilters());

        // Cross-group equipment OR (Rüstung + Waffen + Werkzeuge) is one OR block, Seltenheit is another
        selectedOptionKeys.add(optionKey("Rüstung", "Helm"));
        selectedOptionKeys.add(optionKey("Seltenheit", "Episch"));
        selectedOptionKeys.add(optionKey("Seltenheit", "Legendär"));
        assertEquals("#helm|#spitzhacke|#werkzeug&#axt, #epic|#legendary", buildSearchFromSelectedOptions());
        assertEquals(5, countActiveFilters());

        // Typ single "Werkzeug" vs multi "Platte + Werkzeug"
        selectedOptionKeys.clear();
        selectedOptionKeys.add(optionKey("Typ", "Werkzeug"));
        assertEquals("#werkzeug, #werkzeuge", buildSearchFromSelectedOptions());

        selectedOptionKeys.add(optionKey("Typ", "Platte"));
        assertEquals("#platte|#werkzeug&#werkzeuge", buildSearchFromSelectedOptions());
    }

    @Test
    void costAttributeAndModifierActivationAndClearRules() {
        // Changing operator without amount has no effect and does not activate the row
        setInputFieldText(optionKey("Operator", "Material"), ">=");
        setInputFieldText(optionKey("Att.-Operator", "Schaden"), "<=");
        assertEquals("", buildSearchFromSelectedOptions());
        assertEquals(0, countActiveFilters());

        // Typing an item or amount activates the cost row without a checkbox
        setInputFieldText(optionKey("Item", "Material"), "Spinnfaden");
        commitInputFieldChange(optionKey("Item", "Material"));
        assertEquals("material:Spinnfaden", buildSearchFromSelectedOptions());
        assertEquals(1, countActiveFilters());

        setInputFieldText(optionKey("Anzahl", "Material"), "50");
        commitInputFieldChange(optionKey("Anzahl", "Material"));
        assertEquals("material:Spinnfaden, material:>=50", buildSearchFromSelectedOptions());
        assertEquals(1, countActiveFilters());

        clearCostRow("Material");
        assertEquals("", buildSearchFromSelectedOptions());
        assertEquals("=", inputFieldText.get(optionKey("Operator", "Material")));
        assertEquals(0, countActiveFilters());

        // Attribute chip without amount emits @Name; amount overrides with @Name op amount
        FilterGroup attrGroup = FilterSelection.findGroupByTitle("Attribute");
        FilterOption schadenOpt = attrGroup.options.stream().filter(o -> o.label.equals("Schaden")).findFirst().orElseThrow();
        toggleOption(attrGroup, schadenOpt);
        assertEquals("@Schaden", buildSearchFromSelectedOptions());
        assertEquals(1, countActiveFilters());

        setInputFieldText(optionKey("Att.-Anzahl", "Schaden"), "120");
        commitInputFieldChange(optionKey("Att.-Anzahl", "Schaden"));
        assertEquals("@Schaden<=120", buildSearchFromSelectedOptions());
        assertEquals(1, countActiveFilters());

        clearAttributeRow("Schaden");
        assertEquals("", buildSearchFromSelectedOptions());
        assertEquals("=", inputFieldText.get(optionKey("Att.-Operator", "Schaden")));
        assertEquals(0, countActiveFilters());

        // Ebene clamps to [1, 100]
        setInputFieldText(optionKey("Att.-Anzahl", "Ebene"), "250");
        assertEquals("@Ebene=100", buildSearchFromSelectedOptions());
        clearAttributeRow("Ebene");

        // Typing a digit activates modifier
        setInputFieldText(optionKey("Modifier", "Schaden"), "2");
        commitInputFieldChange(optionKey("Modifier", "Schaden"));
        assertTrue(selectedOptionKeys.contains(optionKey("Modifier", "Schaden")));
        assertEquals("+Schaden:2", buildSearchFromSelectedOptions());
    }

    @Test
    void roundTripsSearchesAndPreservesLegacySearchesAndDrafts() {
        List<String> queries = List.of(
                "#spitzhacke",
                "#werkzeug, #axt",
                "#waffe, #axt",
                "#werkzeug, #werkzeuge",
                "#spitzhacke|#werkzeug&#axt, #epic|#legendary",
                "#helm|#schwert|#spitzhacke|#haken, #platte|#werkzeug&#werkzeuge, #frostgeschmiedet|#lavageschmiedet",
                "#spitzhacke|#werkzeug&#axt, +Schaden:2, +Attribute, material:Spinnfaden, material:>=10, @Ebene<=25, @Schaden, @ItemScore>=12.5"
        );

        for (String expected : queries) {
            syncSelectionsFromSearch(expected);
            String rebuilt = buildSearchFromSelectedOptions();
            assertEquals(expected, rebuilt, "Failed round-trip for: " + expected);

            Set<String> keysAfterFirstSync = new HashSet<>(selectedOptionKeys);
            syncSelectionsFromSearch(rebuilt);
            assertEquals(keysAfterFirstSync, selectedOptionKeys, "Sync mismatch after rebuild for: " + expected);
        }

        // Legacy single-selection search with multiple clauses
        syncSelectionsFromSearch("#werkzeug, #axt, #legendary, +Schaden:2, material:>=10, @Schaden");
        assertTrue(selectedOptionKeys.contains(optionKey("Werkzeuge", "Axt")));
        assertFalse(selectedOptionKeys.contains(optionKey("Typ", "Werkzeug")));
        assertTrue(selectedOptionKeys.contains(optionKey("Seltenheit", "Legendär")));
        assertTrue(selectedOptionKeys.contains(optionKey("Modifier", "Schaden")));
        assertTrue(selectedOptionKeys.contains(optionKey("Attribute", "Schaden")));
        assertEquals("10", inputFieldText.get(optionKey("Anzahl", "Material")));
        assertEquals(">=", inputFieldText.get(optionKey("Operator", "Material")));

        // Legacy selection drafts restore cleanly without activating operator-only drafts
        resetState();
        draftInputFieldText.put(optionKey("Item", "Amboss"), "Zahnrad");
        draftSelectedOptionKeys.add(optionKey("Item", "Amboss"));
        draftInputFieldText.put(optionKey("Operator", "Ofen"), ">=");
        draftSelectedOptionKeys.add(optionKey("Operator", "Ofen"));
        draftInputFieldText.put(optionKey("Modifier", "Herstellung"), "3");
        draftSelectedOptionKeys.add(optionKey("Modifier", "Herstellung"));
        draftSelectedOptionKeys.add(optionKey("Attribute", "Rüstung"));

        restoreInputDrafts();
        restoreSelectionDrafts();

        assertEquals("Zahnrad", inputFieldText.get(optionKey("Item", "Amboss")));
        assertEquals(">=", inputFieldText.get(optionKey("Operator", "Ofen")));
        assertFalse(FilterSelection.isCostRowActive("Ofen"));
        assertTrue(selectedOptionKeys.contains(optionKey("Modifier", "Herstellung")));
        assertTrue(selectedOptionKeys.contains(optionKey("Attribute", "Rüstung")));
        assertEquals("+Herstellung:3, amboss:Zahnrad, @Rüstung", buildSearchFromSelectedOptions());
    }

    @Test
    void optionsSharingOneTagSurviveReopeningTheMenu() {
        selectedOptionKeys.add(optionKey("Werkzeuge", "Axt"));
        selectedOptionKeys.add(optionKey("Typ", "Werkzeug"));
        Set<String> expected = new HashSet<>(selectedOptionKeys);
        syncSelectionsFromSearch(buildSearchFromSelectedOptions());
        assertEquals(expected, selectedOptionKeys);
    }

    @Test
    void wrappingLayoutFits427x240Scale4AndWideScreensWithoutClipping() {
        PanelLayout narrowPanel = FilterMenuLayout.computePanelLayout(427, 240, MONO_WIDTH);
        assertTrue(narrowPanel.boxWidth <= 411);
        assertTrue(narrowPanel.boxHeight <= 224);
        assertTrue(narrowPanel.boxX >= 8);
        assertTrue(narrowPanel.boxY >= 8);

        int narrowContentW = narrowPanel.contentWidth - 8; // reserve scrollbar + gap
        FilterMenuLayout.layoutGroups(MONO_WIDTH, LINE_HEIGHT, narrowPanel.contentX, narrowPanel.contentTop, narrowContentW);
        int narrowTotalH = contentHeight;
        assertTrue(narrowTotalH > 0);
        assertAllCardsAndOptionsFit(narrowPanel.contentX, narrowContentW);

        PanelLayout widePanel = FilterMenuLayout.computePanelLayout(960, 540, MONO_WIDTH);
        FilterMenuLayout.layoutGroups(MONO_WIDTH, LINE_HEIGHT, widePanel.contentX, widePanel.contentTop, widePanel.contentWidth);
        int wideTotalH = contentHeight;
        assertAllCardsAndOptionsFit(widePanel.contentX, widePanel.contentWidth);
        assertTrue(narrowTotalH >= wideTotalH, "Narrow layout should wrap taller or equal to wide layout");
    }

    @Test
    void bottomStaysReachableAcrossFramesAtEverySize() {
        for (int width = 300; width <= 960; width += 7) {
            PanelLayout panel = FilterMenuLayout.computePanelLayout(width, 240, MONO_WIDTH);
            MainScrollbar.finalizeScrollLayout(panel, MONO_WIDTH, LINE_HEIGHT);
            MainScrollbar.clampScrollOffset(Integer.MAX_VALUE);
            MainScrollbar.finalizeScrollLayout(panel, MONO_WIDTH, LINE_HEIGHT);
            int viewHeight = panel.contentBottom - panel.contentTop;
            assertEquals(Math.max(0, contentHeight - viewHeight), FilterMenuState.scrollOffset, "width " + width);
        }
        MainScrollbar.clampScrollOffset(0);
    }

    private static void assertAllCardsAndOptionsFit(int contentX, int contentWidth) {
        int contentRight = contentX + contentWidth;
        for (int i = 0; i < groups.size(); i++) {
            FilterGroup group = groups.get(i);
            assertTrue(group.cardX >= contentX, group.title + " cardX < contentX");
            assertTrue(group.cardX + group.cardWidth <= contentRight,
                    group.title + " card overflows right: " + (group.cardX + group.cardWidth) + " > " + contentRight);
            assertTrue(group.cardHeight > 0);

            int innerLeft = group.cardX + CARD_PADDING;
            int innerRight = group.cardX + group.cardWidth - CARD_PADDING;
            int innerBottom = group.cardY + group.cardHeight - CARD_PADDING;

            for (FilterOption option : group.options) {
                assertTrue(option.x >= innerLeft, group.title + "/" + option.label + " x < innerLeft");
                assertTrue(option.x + option.width <= innerRight,
                        group.title + "/" + option.label + " width overflows card");
                assertTrue(option.y + option.height <= innerBottom,
                        group.title + "/" + option.label + " y overflows card bottom");

                if (group.kind == FilterGroup.SectionKind.COST_ROWS) {
                    assertTrue(option.itemFieldX > option.x);
                    assertTrue(option.pickerButtonX >= option.itemFieldX + option.itemFieldW);
                    assertTrue(option.operatorX >= option.pickerButtonX + option.pickerButtonW);
                    assertTrue(option.countFieldX >= option.operatorX + option.operatorW);
                    assertTrue(option.clearButtonX >= option.countFieldX + option.countFieldW);
                    assertTrue(option.clearButtonX + option.clearButtonW <= innerRight);
                } else if (group.kind == FilterGroup.SectionKind.ATTRIBUTE_ROWS) {
                    assertTrue(option.operatorX >= option.x + option.chipWidth);
                    assertTrue(option.countFieldX >= option.operatorX + option.operatorW);
                    assertTrue(option.clearButtonX >= option.countFieldX + option.countFieldW);
                    assertTrue(option.clearButtonX + option.clearButtonW <= innerRight);
                } else if (group.kind == FilterGroup.SectionKind.MODIFIERS) {
                    assertTrue(option.countFieldX >= option.x + option.chipWidth);
                    assertTrue(option.countFieldX + option.countFieldW <= innerRight);
                }
            }

            // Ensure no overlap between distinct cards
            for (int j = i + 1; j < groups.size(); j++) {
                FilterGroup other = groups.get(j);
                boolean overlapX = group.cardX < other.cardX + other.cardWidth && group.cardX + group.cardWidth > other.cardX;
                boolean overlapY = group.cardY < other.cardY + other.cardHeight && group.cardY + group.cardHeight > other.cardY;
                assertFalse(overlapX && overlapY, "Cards overlap: " + group.title + " and " + other.title);
            }
        }
    }
}
