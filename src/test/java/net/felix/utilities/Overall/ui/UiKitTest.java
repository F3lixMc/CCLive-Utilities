package net.felix.utilities.Overall.ui;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiKitTest {

    @Test
    void lerpColorInterpolatesArgbAndClamps() {
        int a = 0x00FF0000;
        int b = 0xFF00FF00;

        assertEquals(a, UiTheme.lerpColor(a, b, 0.0f));
        assertEquals(b, UiTheme.lerpColor(a, b, 1.0f));
        assertEquals(0x80808000, UiTheme.lerpColor(a, b, 0.5f));

        // Values outside [0, 1] must clamp to the endpoints.
        assertEquals(a, UiTheme.lerpColor(a, b, -1.0f));
        assertEquals(b, UiTheme.lerpColor(a, b, 2.0f));
    }

    @Test
    void scrollMathClampsThumbAndMapsMouse() {
        assertEquals(0, UiScrollArea.maxScroll(100, 100));
        assertEquals(0, UiScrollArea.maxScroll(80, 100));
        assertEquals(120, UiScrollArea.maxScroll(220, 100));

        assertEquals(0, UiScrollArea.clampScroll(-10, 220, 100));
        assertEquals(120, UiScrollArea.clampScroll(999, 220, 100));
        assertEquals(40, UiScrollArea.clampScroll(40, 220, 100));

        // Clamp with content smaller than view.
        assertEquals(0, UiScrollArea.maxScroll(50, 100));
        assertEquals(0, UiScrollArea.clampScroll(30, 50, 100));
        assertEquals(100, UiScrollArea.thumbHeight(50, 100));
        assertEquals(0, UiScrollArea.thumbY(30, 50, 100));

        assertEquals(45, UiScrollArea.thumbHeight(220, 100));
        assertEquals(100, UiScrollArea.thumbHeight(80, 100));

        // Thumb position at both ends.
        assertEquals(0, UiScrollArea.thumbY(0, 220, 100));
        assertEquals(55, UiScrollArea.thumbY(120, 220, 100));

        // Clicking the top/bottom of the track clamps to min/max scroll.
        assertEquals(0, UiScrollArea.scrollFromMouse(0, 0, 100, 220));
        assertEquals(120, UiScrollArea.scrollFromMouse(1000, 0, 100, 220));

        // A mouse position at the middle of the track maps to the middle of the scroll range.
        int mid = UiScrollArea.scrollFromMouse(50, 0, 100, 220);
        assertTrue(mid > 40 && mid < 80, "Expected middle scroll, got " + mid);

        // Drag to offset round trip: thumb center at a scroll offset maps back to the same offset.
        int content = 220;
        int view = 100;
        for (int offset : new int[]{0, 30, 60, 120}) {
            int thumb = UiScrollArea.thumbHeight(content, view);
            int thumbTop = UiScrollArea.thumbY(offset, content, view);
            double mouseY = thumbTop + thumb / 2.0;
            int roundTrip = UiScrollArea.scrollFromMouse(mouseY, 0, view, content);
            assertTrue(Math.abs(offset - roundTrip) <= 1, "Round trip failed for offset " + offset + ", got " + roundTrip);
        }
    }

    @Test
    void searchMatcherIsCaseInsensitiveUmlautTolerantAndWordOrderIndependent() {
        assertTrue(UiSearchField.matches("", "Anything"));
        assertTrue(UiSearchField.matches("   ", "Anything"));

        assertTrue(UiSearchField.matches("amboss", "Amboss Kapazität"));
        assertTrue(UiSearchField.matches("KAPAZITÄT amboss", "Amboss Kapazität"));

        // Umlaut tolerance: ae matches ä and ss matches ß.
        assertTrue(UiSearchField.matches("ae", "Jäger"));
        assertTrue(UiSearchField.matches("jaeger", "Jäger"));
        assertTrue(UiSearchField.matches("strasse", "Straße"));
        assertTrue(UiSearchField.matches("straße", "Strasse"));
        assertTrue(UiSearchField.matches("ß", "Strasse"));

        // Every query word must be contained, in any order.
        assertTrue(UiSearchField.matches("overlay hintergrund", "Gesamt Overlay Hintergrund"));
        assertTrue(UiSearchField.matches("hintergrund overlay", "Gesamt Overlay Hintergrund"));
        assertFalse(UiSearchField.matches("overlay hintergrund fehlt", "Gesamt Overlay Hintergrund"));
        assertFalse(UiSearchField.matches("recycler", "Amboss Kapazität"));
    }

    @Test
    void searchIndexRanksPrefixThenContainsThenPathKeywords() {
        UiSearchIndex index = new UiSearchIndex();
        UiSearchIndex.Entry pathMatch = index.add(
                "Transparenz",
                "Aincraft > Coin Tracker",
                "Hintergrund Deckkraft",
                UiSearchIndex.SourceType.CONFIG_OPTION,
                () -> {});
        UiSearchIndex.Entry keywordMatch = index.add(
                "Overlay Farbe",
                "Overall > Anzeige",
                "Farbe für den Coin Zähler",
                UiSearchIndex.SourceType.F6_WIDGET,
                () -> {});
        UiSearchIndex.Entry multiWordTitle = index.add(
                "Tracker für Coin",
                "Aincraft > Allgemein",
                "",
                UiSearchIndex.SourceType.KEYBIND,
                () -> {});
        UiSearchIndex.Entry containsTitle = index.add(
                "Mein Coin Tracker",
                "Aincraft > Sonstiges",
                "",
                UiSearchIndex.SourceType.MENU,
                () -> {});
        UiSearchIndex.Entry prefixTitle = index.add(
                "Coin Tracker aktivieren",
                "Aincraft > Coin Tracker",
                "",
                UiSearchIndex.SourceType.CONFIG_OPTION,
                () -> {});

        List<UiSearchIndex.Entry> results = index.searchEntries("coin tracker");
        assertEquals(List.of(prefixTitle, containsTitle, multiWordTitle, pathMatch), results);

        List<UiSearchIndex.Entry> coinResults = index.searchEntries("coin");
        assertEquals(List.of(prefixTitle, multiWordTitle, containsTitle, pathMatch, keywordMatch), coinResults);

        assertEquals(5, index.searchEntries("").size());
    }

    @Test
    void sliderMathClampsSnapsStepsAndParsesNumbers() {
        assertEquals(0.0, UiSlider.clamp(-5.0, 0.0, 100.0), 1e-9);
        assertEquals(100.0, UiSlider.clamp(150.0, 0.0, 100.0), 1e-9);
        assertEquals(42.0, UiSlider.clamp(42.0, 0.0, 100.0), 1e-9);

        assertEquals(15.0, UiSlider.snapToStep(14.0, 0.0, 100.0, 5.0), 1e-9);
        assertEquals(0.3, UiSlider.snapToStep(0.31, 0.0, 1.0, 0.05), 1e-9);
        assertEquals(1.0, UiSlider.snapToStep(1.5, 0.0, 1.0, 0.05), 1e-9);

        assertEquals(0.0, UiSlider.valueToRatio(10.0, 10.0, 50.0), 1e-9);
        assertEquals(0.5, UiSlider.valueToRatio(30.0, 10.0, 50.0), 1e-9);
        assertEquals(1.0, UiSlider.valueToRatio(50.0, 10.0, 50.0), 1e-9);

        assertEquals(30.0, UiSlider.ratioToValue(0.5, 10.0, 50.0, 5.0), 1e-9);
        assertEquals(10.0, UiSlider.ratioToValue(-0.5, 10.0, 50.0, 5.0), 1e-9);
        assertEquals(50.0, UiSlider.ratioToValue(1.5, 10.0, 50.0, 5.0), 1e-9);

        assertEquals(12.5, UiSlider.parseTypedNumber("12,5"), 1e-9);
        assertEquals(-3.25, UiSlider.parseTypedNumber(" -3.25 "), 1e-9);
        assertNull(UiSlider.parseTypedNumber("abc"));
        assertNull(UiSlider.parseTypedNumber(""));

        assertEquals("87", UiSlider.formatPlainNumber(87.0, 0.0, 1.0));
        assertEquals("0.25", UiSlider.formatPlainNumber(0.25, 0.0, 0.05));
    }

    @Test
    void colorHsvAndHexRoundTrip() {
        int[] samples = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFF4C8DFF, 0xFF000000, 0xFFFFFFFF, 0x80E5534B};
        for (int argb : samples) {
            int alpha = (argb >>> 24) & 0xFF;
            UiColorField.Hsv hsv = UiColorField.rgbToHsv(argb);
            int roundTrip = UiColorField.hsvToRgb(hsv.h(), hsv.s(), hsv.v(), alpha);
            assertEquals(argb, roundTrip, "HSV round trip mismatch for 0x" + Integer.toHexString(argb));
        }

        assertEquals("#4C8DFF", UiColorField.formatHex(0xFF4C8DFF, false));
        assertEquals("#4C8DFF80", UiColorField.formatHex(0x804C8DFF, true));

        assertEquals(0xFF4C8DFF, UiColorField.parseHex("#4C8DFF", false, 0x80));
        assertEquals(0xFF4C8DFF, UiColorField.parseHex("4c8dff", false, 0x80));
        assertEquals(0x804C8DFF, UiColorField.parseHex("#4C8DFF80", true, 0xFF));
        assertEquals(0xAA4C8DFF, UiColorField.parseHex("#4C8DFF", true, 0xAA));
        assertNull(UiColorField.parseHex("#4C8DFF80", false, 0xFF));
        assertNull(UiColorField.parseHex("#ZZZZZZ", true, 0xFF));
    }

    @Test
    void sidebarFlatteningExpandsOnlySelectedCategories() {
        List<UiConfigScreen.SidebarCategory> categories = List.of(
                new UiConfigScreen.SidebarCategory("cat0", "Overall", List.of(
                        new UiConfigScreen.SidebarGroup("grp0", "ItemViewer"),
                        new UiConfigScreen.SidebarGroup("grp1", "Event-Sounds")
                )),
                new UiConfigScreen.SidebarCategory("cat1", "Aincraft", List.of(
                        new UiConfigScreen.SidebarGroup("grp2", "Coin Tracker")
                )),
                new UiConfigScreen.SidebarCategory("cat2", "Debug", List.of())
        );

        List<UiConfigScreen.SidebarItem> collapsed = UiConfigScreen.flattenSidebar(categories, Set.of());
        assertEquals(3, collapsed.size());
        assertTrue(collapsed.get(0).expandable());
        assertFalse(collapsed.get(0).expanded());
        assertFalse(collapsed.get(2).expandable());

        List<UiConfigScreen.SidebarItem> expanded = UiConfigScreen.flattenSidebar(categories, Set.of("cat0"));
        assertEquals(5, expanded.size());
        assertFalse(expanded.get(0).isGroup());
        assertTrue(expanded.get(0).expanded());
        assertTrue(expanded.get(1).isGroup());
        assertEquals("grp0", expanded.get(1).groupId());
        assertTrue(expanded.get(2).isGroup());
        assertEquals("grp1", expanded.get(2).groupId());
        assertEquals("cat1", expanded.get(3).categoryId());
        assertEquals("cat2", expanded.get(4).categoryId());
    }

    @Test
    void toggleTrackHitOnlyReactsInsideTrackPlusTwoPixelMargin() {
        int x = 10;
        int y = 40;
        int width = 260;
        int height = UiTheme.ROW; // 22

        int trackX = UiToggle.trackX(x, width); // 10 + 260 - 28 = 242
        int trackY = UiToggle.trackY(y, height); // 40 + (22 - 14) / 2 = 44
        assertEquals(242, trackX);
        assertEquals(44, trackY);

        // Inside the track itself.
        assertTrue(UiToggle.isTrackHit(trackX, trackY, x, y, width, height));
        assertTrue(UiToggle.isTrackHit(trackX + UiToggle.TRACK_WIDTH - 1, trackY + UiToggle.TRACK_HEIGHT - 1, x, y, width, height));

        // Inside the 2px margin on every side.
        assertTrue(UiToggle.isTrackHit(trackX - 2, trackY - 2, x, y, width, height));
        assertTrue(UiToggle.isTrackHit(trackX + UiToggle.TRACK_WIDTH + 1, trackY + UiToggle.TRACK_HEIGHT + 1, x, y, width, height));

        // Just outside the 2px margin.
        assertFalse(UiToggle.isTrackHit(trackX - 3, trackY, x, y, width, height));
        assertFalse(UiToggle.isTrackHit(trackX + UiToggle.TRACK_WIDTH + 2, trackY, x, y, width, height));
        assertFalse(UiToggle.isTrackHit(trackX, trackY - 3, x, y, width, height));
        assertFalse(UiToggle.isTrackHit(trackX, trackY + UiToggle.TRACK_HEIGHT + 2, x, y, width, height));

        // Clicking the label area to the left of the track must not hit the switch.
        assertFalse(UiToggle.isTrackHit(x + 4, y + height / 2.0, x, y, width, height));
        assertFalse(UiToggle.isTrackHit(x + 120, y + height / 2.0, x, y, width, height));
    }
}
