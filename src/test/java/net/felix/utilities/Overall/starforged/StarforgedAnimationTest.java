package net.felix.utilities.Overall.starforged;

import net.felix.utilities.Overall.animation.AnimationMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarforgedAnimationTest {

	@Test
	void detectsStarforgedSmithingMessage() {
		assertTrue(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage(
				"[Legend] Schmiedezustand erhalten: [Sternengeschmiedet]"));
		assertTrue(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage(
				"§r[Legend] Schmiedezustand erhalten: [Sterngeschmiedet] Schwert"));
		assertTrue(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage(
				"[Legend] Schmiedezustand erhalten: [Starforged]"));
	}

	@Test
	void ignoresOtherStatesAndPlayerChat() {
		assertFalse(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage(
				"[Legend] Schmiedezustand erhalten: [Frostgeschmiedet]"));
		assertFalse(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage(
				"Spieler >> [Legend] Schmiedezustand erhalten: [Sternengeschmiedet]"));
		assertFalse(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage("Sternengeschmiedet"));
		assertFalse(net.felix.utilities.Overall.crafting.CraftTracker.isStarforgedMessage(null));
	}

	@Test
	void hsvToRgbHitsPrimaryColorsAndWraps() {
		assertEquals(0xFF0000, AnimationMath.hsvToRgb(0f, 1f, 1f));
		assertEquals(0x00FF00, AnimationMath.hsvToRgb(1f / 3f, 1f, 1f));
		assertEquals(0x0000FF, AnimationMath.hsvToRgb(2f / 3f, 1f, 1f));
		assertEquals(0xFF0000, AnimationMath.hsvToRgb(1f, 1f, 1f));
		assertEquals(0xFF0000, AnimationMath.hsvToRgb(-1f, 1f, 1f));
		assertEquals(0xFFFFFF, AnimationMath.hsvToRgb(0.4f, 0f, 1f));
	}

	@Test
	void pulseStartsFullAndDecays() {
		assertEquals(0f, AnimationMath.pulse(99f, 100f, 200f));
		assertEquals(1f, AnimationMath.pulse(100f, 100f, 200f));
		assertEquals(0f, AnimationMath.pulse(300f, 100f, 200f));
		assertTrue(AnimationMath.pulse(150f, 100f, 200f) < 1f);
	}

	@Test
	void strikesAreAscendingAndBeforeImpact() {
		float previous = 0f;
		for (float strike : StarforgedOverlay.STRIKES) {
			assertTrue(strike > previous);
			assertTrue(strike < StarforgedOverlay.IMPACT);
			previous = strike;
		}
		assertTrue(StarforgedOverlay.TOTAL_MS > StarforgedOverlay.IMPACT);
	}
}
