package net.felix.utilities.Overall.smithingaura;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SmithingAuraTest {

	@Test
	void readsStateFromLore() {
		assertEquals(ItemSmithingState.FROST, ItemSmithingState.fromLines(List.of("Schwert", "§b[Frostgeschmiedet]")));
		assertEquals(ItemSmithingState.DEMON, ItemSmithingState.fromLines(List.of("Zustand: [Dämonengeschmiedet] ⭐")));
		assertEquals(ItemSmithingState.STAR, ItemSmithingState.fromLines(List.of("[Sterngeschmiedet]")));
		assertEquals(ItemSmithingState.STAR, ItemSmithingState.fromLines(List.of("[Sternengeschmiedet]")));
	}

	@Test
	void ignoresOtherTagsAndLists() {
		assertNull(ItemSmithingState.fromLines(List.of("[Bauplan]", "Frostgeschmiedet")));
		assertNull(ItemSmithingState.fromLines(List.of("[Frostgeschmiedet]", "[Lavageschmiedet]")));
		assertNull(ItemSmithingState.fromLines(List.of()));
	}

	/** Wrong winding would be culled, and effects beyond the reach would leave the bounds of the GUI element. */
	@Test
	void trianglesAreCounterclockwiseAndInReach() {
		for (ItemSmithingState state : ItemSmithingState.values()) {
			int[] count = {0};
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> {
				count[0]++;
				assertTrue((x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1) <= 0.001f);
				for (float value : new float[] {x1, y1, x2, y2, x3, y3}) {
					// 14 is the reach used for the bounds in SmithingAura.
					assertTrue(Math.abs(value) <= 14, state + " reaches " + value);
				}
			};
			for (int i = 0; i < 400; i++) {
				AuraPainter painter = new AuraPainter(sink, state, 0x3366FF, true, i * 0.037f, i % 50, 0, 0);
				painter.slotPlate();
				painter.auraBack(1);
				painter.auraFront(1);
			}
			assertTrue(count[0] > 0);
		}
	}
}
