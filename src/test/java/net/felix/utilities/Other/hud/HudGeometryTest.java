package net.felix.utilities.Other.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

class HudGeometryTest {

	@Test
	void edgePointKeepsTheDirection() {
		assertEquals(new Vector2f(-100, 0), HudGeometry.edgePoint(-3, 0, 100, 50));
		assertEquals(new Vector2f(50, -50), HudGeometry.edgePoint(2, -2, 100, 50));
		assertEquals(new Vector2f(0, 50), HudGeometry.edgePoint(0, 0, 100, 50));
	}
}
