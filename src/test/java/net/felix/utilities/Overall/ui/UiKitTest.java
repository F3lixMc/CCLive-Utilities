package net.felix.utilities.Overall.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
