package net.felix.utilities.Overall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ItemMarkersTest {

	@Test
	void picksMarkerByTitle() {
		assertEquals(ItemMarkers.Marker.EQUIPPED, ItemMarkers.markerFor("Waffen Sammlung"));
		assertEquals(ItemMarkers.Marker.EQUIPPED, ItemMarkers.markerFor("Rüstungs Sammlung"));
		assertEquals(ItemMarkers.Marker.EQUIPPED, ItemMarkers.markerFor("Werkzeug Sammlung"));
		assertEquals(ItemMarkers.Marker.EXPERIENCE, ItemMarkers.markerFor("Ausrüstung [Auswählen]"));
		assertEquals(ItemMarkers.Marker.EQUIPPED, ItemMarkers.markerFor("[Nebenhand]"));
		assertEquals(ItemMarkers.Marker.EXPERIENCE, ItemMarkers.markerFor("Aufwerten"));
		assertEquals(ItemMarkers.Marker.CRYSTAL, ItemMarkers.markerFor("Machtkristalle Verbessern"));
		assertNull(ItemMarkers.markerFor("Ausrüstung [Zerlegen]"));
	}

	@Test
	void detectsFullExperience() {
		assertTrue(ItemMarkers.isFullExperience("Erfahrung [████████████████████] 100%"));
		assertTrue(ItemMarkers.isFullExperience("§fErfahrung §7[§a████████████████████§7] §a100%"));
		assertFalse(ItemMarkers.isFullExperience("Erfahrung [███████████████░░░░░] 77%"));
		assertFalse(ItemMarkers.isFullExperience("Erfahrung [███████████████████░] 99.9%"));
		assertFalse(ItemMarkers.isFullExperience("+100% Angel Erfahrung"));
	}
}
