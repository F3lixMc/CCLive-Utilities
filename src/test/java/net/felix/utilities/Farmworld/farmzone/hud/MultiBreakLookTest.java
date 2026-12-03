package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MultiBreakLookTest {

	@Test
	void strengthScalingKeepsMinimalFloorAndCapsMaximum() {
		assertTrue(MultiBreakLook.brightness(0f) > 0f);
		assertEquals(0.5f, MultiBreakLook.brightness(0.5f), 0.001f);
		assertEquals(1f, MultiBreakLook.brightness(2f), 0.001f);

		assertTrue(MultiBreakLook.size(0f) > 0f);
		assertEquals(0.5f, MultiBreakLook.size(0.5f), 0.001f);
		assertEquals(2f, MultiBreakLook.size(3f), 0.001f);

		assertEquals(0.25f, MultiBreakLook.shape(0f), 0.001f);
		assertEquals(0.5f, MultiBreakLook.shape(0.5f), 0.001f);
		assertEquals(2f, MultiBreakLook.shape(2f), 0.001f);
	}
}
