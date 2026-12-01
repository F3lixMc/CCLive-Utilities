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

        assertEquals(45, UiScrollArea.thumbHeight(220, 100));
        assertEquals(100, UiScrollArea.thumbHeight(80, 100));

        assertEquals(0, UiScrollArea.thumbY(0, 220, 100));
        assertEquals(55, UiScrollArea.thumbY(120, 220, 100));

        // Clicking the top/bottom of the track clamps to min/max scroll.
        assertEquals(0, UiScrollArea.scrollFromMouse(0, 0, 100, 220));
        assertEquals(120, UiScrollArea.scrollFromMouse(1000, 0, 100, 220));

        // A mouse position at the middle of the track maps to the middle of the scroll range.
        int mid = UiScrollArea.scrollFromMouse(50, 0, 100, 220);
        assertTrue(mid > 40 && mid < 80, "Expected middle scroll, got " + mid);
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
        assertTrue(UiSearchField.matches("ß", "Strasse"));

        // Every query word must be contained, in any order.
        assertTrue(UiSearchField.matches("overlay hintergrund", "Gesamt Overlay Hintergrund"));
        assertFalse(UiSearchField.matches("overlay hintergrund fehlt", "Gesamt Overlay Hintergrund"));
        assertFalse(UiSearchField.matches("recycler", "Amboss Kapazität"));
    }
}
