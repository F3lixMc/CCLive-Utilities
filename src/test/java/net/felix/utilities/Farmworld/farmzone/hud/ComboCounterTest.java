package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ComboCounterTest {

	private final ComboCounter combo = new ComboCounter();

	@Test
	void growsUntilThePauseIsTooLong() {
		long now = 100_000;
		combo.add(now);
		combo.add(now + ComboCounter.TIMEOUT_MS - 1);
		assertEquals(2, combo.count(now + ComboCounter.TIMEOUT_MS));
		long later = now + 3 * ComboCounter.TIMEOUT_MS;
		assertEquals(0, combo.count(later));
		combo.add(later);
		assertEquals(1, combo.count(later));
	}

	@Test
	void tierUpAndLimit() {
		for (int i = 0; i < ComboCounter.MAX + 10; i++) {
			combo.add(1000 + i / 100);
		}
		assertEquals(ComboCounter.MAX, combo.count(2100));
		assertEquals(7, ComboCounter.tier(ComboCounter.MAX));
		assertEquals(0, ComboCounter.tier(9));
		assertEquals(1, ComboCounter.tier(10));
		assertTrue(combo.sinceTierUp(2100) > 500);
	}

	@Test
	void fiveDigitsFitIntoTheSpace() {
		// Six glyphs of six pixels.
		assertTrue(36 * ComboDisplay.scale(36) <= ComboDisplay.WIDTH);
		assertEquals(1.25f, ComboDisplay.scale(18));
	}
}
