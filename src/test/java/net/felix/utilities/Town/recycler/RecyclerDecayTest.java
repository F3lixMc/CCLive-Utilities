package net.felix.utilities.Town.recycler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RecyclerDecayTest {

	@Test
	void confirmationGivesTheMaterialForEverySlot() {
		assertEquals("Wardenherz",
				RecyclerDecay.parseAddedMaterial("[Legend] You have added 1 Wardenherz to the recycler slot 1."));
		assertEquals("Herz des Titanen",
				RecyclerDecay.parseAddedMaterial("[Legend] You have added 500 Herz des Titanen to the recycler slot 3."));
		assertNull(RecyclerDecay.parseAddedMaterial("[Legend] The recycler slot is already at full capacity."));
		assertEquals("Wardenrippe",
				RecyclerDecay.parseAddedMaterial("[Legend] Du hast 500 Wardenrippe zum Recycler-Slot 1 hinzugefügt."));
	}

	@Test
	void decayRateTakesTheValueAfterAdding() {
		List<String> lore = List.of("", "Gewählte Menge: 1", "Gesamtverarbeitungszeit: 00:04:16",
				"Verfallsrate: 38.20% -> 38.13%", "Punkte für gewählte Menge: 321");
		RecyclerDecay.Decay decay = RecyclerDecay.parseDecay(lore).orElseThrow();
		assertEquals(38.20, decay.current(), 1e-9);
		assertEquals(38.13, decay.after(), 1e-9);
		assertTrue(decay.describesAdding());
		assertFalse(RecyclerDecay.parseDecay(List.of("Gewählte Menge: 1")).isPresent());
		// After confirming, the amount is reset: no drop, must not replace the pending right value
		assertFalse(RecyclerDecay.parseDecay(List.of("Verfallsrate: 38.13% -> 38.13%")).orElseThrow().describesAdding());
		// A line without arrow only gives the current value
		assertTrue(Double.isNaN(RecyclerDecay.parseDecay(List.of("Verfallsrate: 38.20%")).orElseThrow().after()));
	}

	@Test
	void overviewLinesNameTheirMaterial() {
		assertEquals("Wardenpanzer", RecyclerDecay.parseOverviewMaterial("Wardenpanzer (24963)"));
		assertNull(RecyclerDecay.parseOverviewMaterial("Warden"));
	}

	@Test
	void selectionMenuIsRecognizedBehindPackGlyphs() {
		assertTrue(RecyclerDecay.isSelectTitle("§f\u3505\u34e9\u3509\u3507\u3506\u34fe\u3518§rMaterialien"));
		assertTrue(RecyclerDecay.isSelectTitle("Material auswählen"));
		assertFalse(RecyclerDecay.isSelectTitle("§fMaterialien Anzahl"));
		assertFalse(RecyclerDecay.isSelectTitle("Mob-Materialien"));
		assertFalse(RecyclerDecay.isSelectTitle(null));
	}

	@Test
	void percentColorsFollowTheSteps() {
		assertEquals(0x55FF55, RecyclerDecay.colorFor(100.0));
		assertEquals(0xFFFF55, RecyclerDecay.colorFor(50.0));
		assertEquals(0xFFAA00, RecyclerDecay.colorFor(38.13));
		assertEquals(0xFF5555, RecyclerDecay.colorFor(24.99));
		assertEquals("38.13%", RecyclerDecay.formatPercent(38.13));
	}
}
