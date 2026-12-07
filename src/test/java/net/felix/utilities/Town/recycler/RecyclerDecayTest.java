package net.felix.utilities.Town.recycler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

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
	}

	@Test
	void decayRateTakesTheValueAfterAdding() {
		List<String> lore = List.of("", "Gewählte Menge: 1", "Gesamtverarbeitungszeit: 00:04:16",
				"Verfallsrate: 38.20% -> 38.13%", "Punkte für gewählte Menge: 321");
		assertEquals(38.13, RecyclerDecay.parseDecayRate(lore).getAsDouble(), 1e-9);
		assertFalse(RecyclerDecay.parseDecayRate(List.of("Gewählte Menge: 1")).isPresent());
	}

	@Test
	void overviewLinesNameTheirMaterial() {
		assertEquals("Wardenpanzer", RecyclerDecay.parseOverviewMaterial("Wardenpanzer (24963)"));
		assertNull(RecyclerDecay.parseOverviewMaterial("Warden"));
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
