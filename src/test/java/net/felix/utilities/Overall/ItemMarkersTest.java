package net.felix.utilities.Overall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import net.felix.utilities.Overall.ItemMarkers.Marker;
import org.junit.jupiter.api.Test;

class ItemMarkersTest {

	@Test
	void picksMarkerByTitle() {
		assertEquals(List.of(Marker.EQUIPPED), markersFor("Waffen Sammlung"));
		assertEquals(List.of(Marker.EQUIPPED), markersFor("Rüstungs Sammlung"));
		assertEquals(List.of(Marker.EQUIPPED), markersFor("Werkzeug Sammlung"));
		assertEquals(List.of(Marker.EQUIPPED), markersFor("[Nebenhand]"));
		assertEquals(List.of(Marker.FULL_EXPERIENCE), markersFor("Ausrüstung [Auswählen]"));
		assertEquals(List.of(Marker.FULL_EXPERIENCE), markersFor("Aufwerten"));
		assertEquals(List.of(Marker.UPGRADABLE_CRYSTAL), markersFor("Machtkristalle Verbessern"));
		assertEquals(List.of(), markersFor("Ausrüstung [Zerlegen]"));
	}

	private static List<Marker> markersFor(String title) {
		return Arrays.stream(Marker.values()).filter(marker -> marker.appliesTo(title)).toList();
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
