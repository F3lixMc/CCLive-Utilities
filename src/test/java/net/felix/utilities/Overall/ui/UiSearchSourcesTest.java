package net.felix.utilities.Overall.ui;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiSearchSourcesTest {

    @Test
    void searchPlacesConfigOptionsBeforeNonOptionsOfSameRank() {
        UiSearchIndex index = new UiSearchIndex();
        UiSearchIndex.Entry f6Prefix = index.add(
                "Coin Tracker", "F6", "", UiSearchIndex.SourceType.F6_WIDGET, () -> {});
        UiSearchIndex.Entry menuPrefix = index.add(
                "Coin Übersicht", "Menü", "", UiSearchIndex.SourceType.MENU, () -> {});
        UiSearchIndex.Entry optionPrefix = index.add(
                "Coin Anzeige", "Aincraft > Coin Tracker", "", UiSearchIndex.SourceType.CONFIG_OPTION, () -> {});
        UiSearchIndex.Entry f6Contains = index.add(
                "Mein Coin Panel", "F6", "", UiSearchIndex.SourceType.F6_WIDGET, () -> {});
        UiSearchIndex.Entry optionContains = index.add(
                "Aktiviere Coin HUD", "Aincraft > Coin Tracker", "", UiSearchIndex.SourceType.CONFIG_OPTION, () -> {});
        UiSearchIndex.Entry keybindKeywords = index.add(
                "Zähler zurücksetzen", "Tastenbelegung", "Coin Taste C", UiSearchIndex.SourceType.KEYBIND, () -> {});
        UiSearchIndex.Entry optionKeywords = index.add(
                "Standardwert", "Aincraft > Allgemein", "Coin Reset", UiSearchIndex.SourceType.CONFIG_OPTION, () -> {});

        List<UiSearchIndex.Entry> results = index.searchEntries("coin");
        assertEquals(List.of(
                optionPrefix,
                f6Prefix,
                menuPrefix,
                optionContains,
                f6Contains,
                optionKeywords,
                keybindKeywords
        ), results);
    }

    @Test
    void buildsF6WidgetAndDetailEntriesFromPlainRecords() {
        UiSearchIndex index = new UiSearchIndex();
        AtomicBoolean opened = new AtomicBoolean(false);
        UiSearchSources.addF6WidgetEntries(index, List.of(
                new UiSearchSources.F6WidgetSpec(
                        "Coin Tracker",
                        "coin_tracker",
                        List.of("Hintergrund", " ", "Farben"),
                        () -> opened.set(true)
                ),
                new UiSearchSources.F6WidgetSpec("Kit Filter", null, List.of(), () -> {})
        ));

        List<UiSearchIndex.Entry> entries = index.entries();
        assertEquals(4, entries.size());

        UiSearchIndex.Entry widget = entries.get(0);
        assertEquals("Coin Tracker", widget.title());
        assertEquals("F6", widget.path());
        assertEquals(UiSearchIndex.SourceType.F6_WIDGET, widget.sourceType());

        UiSearchIndex.Entry detail1 = entries.get(1);
        assertEquals("Hintergrund", detail1.title());
        assertEquals("F6 > Coin Tracker", detail1.path());
        assertEquals(UiSearchIndex.SourceType.F6_WIDGET, detail1.sourceType());

        UiSearchIndex.Entry detail2 = entries.get(2);
        assertEquals("Farben", detail2.title());
        assertEquals("F6 > Coin Tracker", detail2.path());

        UiSearchIndex.Entry kitFilter = entries.get(3);
        assertEquals("Kit Filter", kitFilter.title());
        assertEquals("F6", kitFilter.path());

        detail1.open().run();
        assertTrue(opened.get());
    }

    @Test
    void buildsNpcAlertsKeybindsAndGatedMenusFromPlainRecords() {
        UiSearchIndex index = new UiSearchIndex();
        Set<UiSearchIndex.Entry> dropsParent = Collections.newSetFromMap(new IdentityHashMap<>());

        UiSearchSources.addNpcAlertEntries(index, List.of(
                new UiSearchSources.NpcAlertSpec("Forschung", "forschung", () -> {})
        ));
        UiSearchSources.addKeybindEntries(index, List.of(
                new UiSearchSources.KeybindSpec("Overlay Editor öffnen", "F6", () -> {})
        ));
        UiSearchSources.addMenuEntries(index, List.of(
                new UiSearchSources.MenuSpec("Event-Sounds", "sound", true, true, () -> {}),
                new UiSearchSources.MenuSpec("Ignorierliste", "ignore", true, false, () -> {}),
                new UiSearchSources.MenuSpec("Kits", "kits", false, true, () -> {})
        ), dropsParent);

        assertEquals(4, index.entries().size());
        assertEquals("NPC Alerts", index.entries().get(0).path());
        assertEquals(UiSearchIndex.SourceType.MENU, index.entries().get(0).sourceType());

        UiSearchIndex.Entry keybind = index.entries().get(1);
        assertEquals("Overlay Editor öffnen", keybind.title());
        assertEquals("Tastenbelegung", keybind.path());
        assertEquals("F6", keybind.keywords());
        assertEquals(UiSearchIndex.SourceType.KEYBIND, keybind.sourceType());

        UiSearchIndex.Entry eventSounds = index.entries().get(2);
        UiSearchIndex.Entry ignoreList = index.entries().get(3);
        assertEquals("Event-Sounds", eventSounds.title());
        assertEquals("Ignorierliste", ignoreList.title());
        assertFalse(dropsParent.contains(eventSounds));
        assertTrue(dropsParent.contains(ignoreList));
    }

    @Test
    void secondaryResultsExcludeTopLevelF6WidgetsButKeepDetailsAndOtherSources() {
        UiSearchIndex index = new UiSearchIndex();
        UiSearchSources.addF6WidgetEntries(index, List.of(
                new UiSearchSources.F6WidgetSpec("Coin Tracker", "coin_tracker", List.of("Hintergrund"), () -> {})
        ));
        UiSearchSources.addNpcAlertEntries(index, List.of(
                new UiSearchSources.NpcAlertSpec("Amboss Kapazität", "amboss", () -> {})
        ));
        UiSearchSources.addKeybindEntries(index, List.of(
                new UiSearchSources.KeybindSpec("Coin Tracker zurücksetzen", "C", () -> {})
        ));
        UiSearchSources.addMenuEntries(index, List.of(
                new UiSearchSources.MenuSpec("MK-Übersicht", "coin", true, false, () -> {})
        ), null);
        UiSearchSources.addConfigOptionEntries(index, List.of(
                new UiSearchSources.ConfigOptionSpec("Coin Tracker aktivieren", "Aincraft > Coin Tracker", "", () -> {})
        ));

        assertTrue(UiSearchSources.secondaryResults(index, "").isEmpty());
        assertTrue(UiSearchSources.secondaryResults(index, "   ").isEmpty());

        List<UiSearchIndex.SearchResult> coinResults = UiSearchSources.secondaryResults(index, "coin");
        assertEquals(4, coinResults.size());
        assertEquals(UiSearchIndex.SourceType.CONFIG_OPTION, coinResults.get(0).entry().sourceType());
        assertEquals("Coin Tracker zurücksetzen", coinResults.get(1).entry().title());
        assertEquals("Hintergrund", coinResults.get(2).entry().title());
        assertEquals("F6 > Coin Tracker", coinResults.get(2).entry().path());
        assertEquals("MK-Übersicht", coinResults.get(3).entry().title());
    }

    @Test
    void formatsTypeLabelsAndKeybindRightLabels() {
        assertEquals("F6", UiSearchSources.typeLabel(UiSearchIndex.SourceType.F6_WIDGET));
        assertEquals("Taste", UiSearchSources.typeLabel(UiSearchIndex.SourceType.KEYBIND));
        assertEquals("Menü", UiSearchSources.typeLabel(UiSearchIndex.SourceType.MENU));
        assertEquals("Option", UiSearchSources.typeLabel(UiSearchIndex.SourceType.CONFIG_OPTION));
        assertEquals("", UiSearchSources.typeLabel(null));

        assertEquals("F6", UiSearchSources.rightLabel(
                new UiSearchIndex.Entry("Coin Tracker", "F6", "", UiSearchIndex.SourceType.F6_WIDGET, () -> {})));
        assertEquals("Menü", UiSearchSources.rightLabel(
                new UiSearchIndex.Entry("Event-Sounds", "Menü", "sound", UiSearchIndex.SourceType.MENU, () -> {})));
        assertEquals("Taste · F6", UiSearchSources.rightLabel(
                new UiSearchIndex.Entry("Overlay Editor öffnen", "Tastenbelegung", "F6", UiSearchIndex.SourceType.KEYBIND, () -> {})));
        assertEquals("Taste", UiSearchSources.rightLabel(
                new UiSearchIndex.Entry("Unbound Key", "Tastenbelegung", "", UiSearchIndex.SourceType.KEYBIND, () -> {})));
        assertEquals("Option", UiSearchSources.rightLabel(
                new UiSearchIndex.Entry("Anzeige", "Overall", "", UiSearchIndex.SourceType.CONFIG_OPTION, () -> {})));
        assertEquals("", UiSearchSources.rightLabel(null));
    }
}
