package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.felix.utilities.Farmworld.farmzone.hud.MinedBlockDetector.Cell;
import net.felix.utilities.Farmworld.farmzone.hud.MinedBlockDetector.Mined;
import org.junit.jupiter.api.Test;

class MinedBlockDetectorTest {

	private final MinedBlockDetector<String> detector = new MinedBlockDetector<>("air");

	private static Cell at(int x) {
		return new Cell(x, 0, 0);
	}

	@Test
	void minedBlockTurnsIntoAnotherBlock() {
		detector.attacked(at(0), "obsidian", 0);
		List<Mined<String>> mined = detector.changed(at(0), "obsidian", "stone", 100);
		assertEquals(List.of(new Mined<>(at(0), "obsidian", at(0), 0)), mined);
	}

	@Test
	void predictedAirStillCountsAsTheAttackedBlock() {
		detector.attacked(at(0), "obsidian", 0);
		detector.attacked(at(0), "air", 50);
		assertEquals("obsidian", detector.changed(at(0), "air", "stone", 100).get(0).block());
	}

	@Test
	void rejectedBreakIsNoMinedBlock() {
		detector.attacked(at(0), "obsidian", 0);
		assertTrue(detector.changed(at(0), "air", "obsidian", 100).isEmpty());
	}

	@Test
	void otherPlayersDoNotCount() {
		assertTrue(detector.changed(at(1), "obsidian", "stone", 0).isEmpty());
		detector.attacked(at(0), "obsidian", 0);
		assertTrue(detector.changed(at(1), "obsidian", "stone", 10).isEmpty());
		assertEquals(1, detector.changed(at(0), "obsidian", "stone", 900).size());
		assertTrue(detector.changed(at(50), "obsidian", "stone", 910).isEmpty());
	}

	@Test
	void chainFollowsTheMinedBlock() {
		detector.attacked(at(0), "stem", 0);
		detector.changed(at(0), "stem", "stripped", 0);
		assertEquals(1, detector.changed(at(2), "stem", "stripped", 5).get(0).chainIndex());
		Mined<String> second = detector.changed(at(5), "stem", "stripped", 10).get(0);
		assertEquals(2, second.chainIndex());
		assertEquals(at(2), second.origin());
		assertTrue(detector.changed(at(6), "stem", "stripped", 11 + MinedBlockDetector.CHAIN_WINDOW_MS).isEmpty());
	}

	@Test
	void chainBeforeTheMinedBlockIsHeldBack() {
		detector.attacked(at(0), "stem", 0);
		assertTrue(detector.changed(at(4), "stem", "stripped", 10).isEmpty());
		assertTrue(detector.changed(at(2), "stem", "stripped", 10).isEmpty());
		List<Mined<String>> mined = detector.changed(at(0), "stem", "stripped", 11);
		assertEquals(List.of(at(0), at(2), at(4)), mined.stream().map(Mined::cell).toList());
	}

	@Test
	void respawnUnderTheCrosshairDoesNotCount() {
		detector.attacked(at(0), "obsidian", 0);
		detector.changed(at(0), "obsidian", "stone", 10);
		detector.gained(20);
		detector.attacked(at(0), "stone", 1500);
		assertTrue(detector.changed(at(0), "stone", "obsidian", 2000).isEmpty());
	}
}
