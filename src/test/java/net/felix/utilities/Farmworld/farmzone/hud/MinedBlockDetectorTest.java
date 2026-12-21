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
	void olderAttackDoesNotRestartTheChain() {
		// Log 2026-12-03: the player swept over at(1), then mined at(0); the module then broke at(1).
		detector.attacked(at(1), "obsidian", 0);
		detector.attacked(at(0), "obsidian", 300);
		detector.changed(at(0), "air", "stone", 320);
		Mined<String> next = detector.changed(at(1), "obsidian", "stone", 420).get(0);
		assertEquals(1, next.chainIndex());
		assertEquals(at(0), next.origin());
	}

	@Test
	void latestAttackStillStartsANewChain() {
		detector.attacked(at(0), "obsidian", 0);
		detector.changed(at(0), "obsidian", "stone", 20);
		detector.attacked(at(1), "obsidian", 200);
		assertEquals(0, detector.changed(at(1), "obsidian", "stone", 220).get(0).chainIndex());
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
	void chainBeforeTheAttackIsCollected() {
		assertTrue(detector.changed(at(4), "stem", "stripped", 10).isEmpty());
		assertTrue(detector.changed(at(2), "stem", "stripped", 10).isEmpty());
		detector.attacked(at(0), "stem", 20);
		List<Mined<String>> mined = detector.changed(at(0), "stem", "stripped", 21);
		assertEquals(List.of(at(0), at(2), at(4)), mined.stream().map(Mined::cell).toList());
	}

	@Test
	void chainAtTheReachOfTheModuleCounts() {
		detector.attacked(at(0), "stem", 0);
		detector.changed(at(0), "stem", "stripped", 0);
		List<Mined<String>> mined = detector.changed(at(4), "stem", "stripped", 5);
		assertEquals(1, mined.size());
		assertEquals(1, mined.get(0).chainIndex());
	}

	@Test
	void pendingChainExpiresBeforeTheMinedBlock() {
		assertTrue(detector.changed(at(1), "stem", "stripped", 0).isEmpty());
		detector.attacked(at(0), "stem", 0);
		assertEquals(1, detector.changed(at(0), "stem", "stripped", MinedBlockDetector.PENDING_MS + 1).size());
	}

	@Test
	void bothAirChangesContinueTheChain() {
		detector.attacked(at(0), "obsidian", 0);
		List<Mined<String>> origin = detector.changed(at(0), "air", "air", 10);
		assertEquals(1, origin.size());
		assertEquals("obsidian", origin.get(0).block());
		List<Mined<String>> mined = detector.changed(at(2), "air", "stripped", 20);
		assertEquals(1, mined.size());
		assertEquals("stripped", mined.get(0).block());
		assertEquals(1, mined.get(0).chainIndex());
		assertEquals(at(0), mined.get(0).origin());
	}

	@Test
	void respawnUnderTheCrosshairDoesNotCount() {
		detector.attacked(at(0), "obsidian", 0);
		detector.changed(at(0), "obsidian", "stone", 10);
		detector.gained(20);
		detector.attacked(at(0), "stone", 1500);
		assertTrue(detector.changed(at(0), "stone", "obsidian", 2000).isEmpty());
	}

	@Test
	void predictedAirBreakDoesNotMarkAirAsRespawn() {
		detector.attacked(at(0), "oak_log", 0);
		assertEquals("oak_log", detector.changed(at(0), "air", "air", 10).get(0).block());
		detector.gained(20);
		detector.attacked(at(2), "oak_log", 100);
		List<Mined<String>> mined = detector.changed(at(2), "oak_log", "air", 110);
		assertEquals(List.of(new Mined<>(at(2), "oak_log", at(2), 0)), mined);
	}

	@Test
	void attackAfterServerBlockChangeCollectsPendingChain() {
		assertTrue(detector.changed(at(2), "stem", "stripped", 10).isEmpty());
		assertTrue(detector.changed(at(0), "stem", "stripped", 10).isEmpty());
		List<Mined<String>> mined = detector.attacked(at(0), "stem", 25);
		assertEquals(List.of(at(0), at(2)), mined.stream().map(Mined::cell).toList());
		assertEquals(0, mined.get(0).chainIndex());
		assertEquals(1, mined.get(1).chainIndex());
	}

	@Test
	void listenerReportsMsSinceAttackAndDistance() {
		long[] recorded = new long[2];
		detector.listener((cell, before, after, decision, mined, msSinceAttack, distanceSquared) -> {
			recorded[0] = msSinceAttack;
			recorded[1] = distanceSquared;
		});
		detector.changed(at(3), "stem", "stripped", 10);
		assertEquals(-1L, recorded[0]);
		assertEquals(-1L, recorded[1]);
		detector.attacked(at(0), "stem", 20);
		detector.changed(at(3), "stem", "stripped", 65);
		assertEquals(45L, recorded[0]);
		assertEquals(9L, recorded[1]);
	}
}
