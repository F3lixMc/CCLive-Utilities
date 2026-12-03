package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class YieldLedgerTest {

	private static final long SETTLED = 200;

	private final YieldLedger<String> ledger = new YieldLedger<>();

	@Test
	void unknownTotal() {
		ledger.reset(-1);
		assertEquals(-1, ledger.roll(0, 100));
		ledger.gained(20, 50, 0);
		assertEquals(50, ledger.roll(SETTLED, 5000));
	}

	@Test
	void yieldCountsOnArrival() {
		ledger.reset(30);
		ledger.started("a", 0);
		ledger.gained(20, 50, 10);
		assertEquals(30, ledger.roll(20, 5000));
		assertEquals(30, ledger.roll(SETTLED, 5000));
		assertEquals(20, ledger.amount("a"));
		ledger.arrived("a");
		assertTrue(ledger.roll(SETTLED, 16) < 50);
		assertEquals(50, ledger.roll(SETTLED, 5000));
	}

	@Test
	void messageBeforeTheBlock() {
		ledger.reset(30);
		ledger.gained(20, 50, 0);
		ledger.started("a", 5);
		ledger.roll(SETTLED, 16);
		assertEquals(20, ledger.amount("a"));
	}

	@Test
	void oneMessagePerBlockInOrder() {
		ledger.reset(0);
		ledger.started("a", 0);
		ledger.started("b", 0);
		ledger.gained(1, 1, 5);
		ledger.gained(2, 3, 5);
		ledger.roll(SETTLED, 16);
		assertEquals(1, ledger.amount("a"));
		assertEquals(2, ledger.amount("b"));
	}

	@Test
	void oneMessageForSeveralBlocksIsSplit() {
		ledger.reset(0);
		ledger.started("a", 0);
		ledger.started("b", 0);
		ledger.started("c", 0);
		ledger.gained(61, 61, 5);
		ledger.roll(SETTLED, 16);
		assertEquals(21, ledger.amount("a"));
		assertEquals(20, ledger.amount("b"));
		assertEquals(20, ledger.amount("c"));
	}

	@Test
	void frontNumberThatCountsUp() {
		ledger.reset(0);
		ledger.gained(20, 120, 0);
		ledger.roll(SETTLED, 16);
		ledger.started("b", 500);
		ledger.gained(40, 140, 500);
		ledger.roll(500 + SETTLED, 16);
		assertEquals(20, ledger.amount("b"));
	}

	@Test
	void repeatedMessageCountsOnce() {
		ledger.reset(0);
		ledger.gained(20, 120, 0);
		ledger.roll(SETTLED, 16);
		ledger.gained(20, 120, 500);
		ledger.started("b", 500);
		ledger.roll(500 + SETTLED, 16);
		assertEquals(0, ledger.amount("b"));
	}

	@Test
	void frontNumberWinsOverTheTotal() {
		ledger.reset(0);
		ledger.gained(20, 100, 0);
		ledger.roll(SETTLED, 16);
		ledger.started("b", 500);
		ledger.gained(20, 190, 500);
		ledger.roll(500 + SETTLED, 16);
		assertEquals(20, ledger.amount("b"));
	}

	@Test
	void spentResourcesShowAtOnce() {
		ledger.reset(500);
		ledger.gained(0, 100, 0);
		assertEquals(100, ledger.roll(1, 1));
	}

	@Test
	void lateMessageIsNotAssigned() {
		ledger.reset(0);
		ledger.started("a", 0);
		ledger.gained(20, 20, YieldLedger.MATCH_MS + 1);
		assertEquals(20, ledger.roll(YieldLedger.MATCH_MS + SETTLED, 5000));
		assertEquals(0, ledger.amount("a"));
	}
}
