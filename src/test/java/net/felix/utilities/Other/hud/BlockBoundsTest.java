package net.felix.utilities.Other.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BlockBoundsTest {

	@Test
	void fullAndNearlyFullShapesFallBackToFullCell() {
		BlockBounds expected = BlockBounds.fullCell(4, 65, -3);
		assertEquals(new Vec3(4.5, 65.5, -2.5), expected.center());
		assertEquals(0.5, expected.halfX(), 1e-6);
		assertEquals(0.5, expected.halfY(), 1e-6);
		assertEquals(0.5, expected.halfZ(), 1e-6);

		assertEquals(expected, BlockBounds.fromShapeBounds(4, 65, -3, new AABB(0, 0, 0, 1, 1, 1)));
		assertEquals(expected, BlockBounds.fromShapeBounds(4, 65, -3, new AABB(0.03, 0.02, 0.03, 0.97, 0.98, 0.97)));
	}

	@Test
	void emptyOrInvalidShapesFallBackToFullCell() {
		BlockBounds expected = BlockBounds.fullCell(-2, 10, 7);
		assertEquals(expected, BlockBounds.fromShapeBounds(-2, 10, 7, null));
		assertEquals(expected, BlockBounds.fromShapeBounds(-2, 10, 7, new AABB(0, 0, 0, 0, 0, 0)));
		assertEquals(expected, BlockBounds.fromShapeBounds(-2, 10, 7, new AABB(0.5, 0, 0.5, 0.5, 1, 0.5)));
		assertEquals(expected, BlockBounds.fromShapeBounds(-2, 10, 7, new AABB(Double.NaN, 0, 0, 1, 1, 1)));
	}

	@Test
	void thinOffsetBambooShapePreservesRealCenterAndHalfExtents() {
		double min = 5.0 / 16.0;
		double max = 11.0 / 16.0;
		AABB offsetStalk = new AABB(min - 0.15, 0.0, min + 0.2, max - 0.15, 1.0, max + 0.2);

		BlockBounds bounds = BlockBounds.fromShapeBounds(10, 64, -5, offsetStalk);
		assertEquals(10.35, bounds.center().x, 1e-6);
		assertEquals(64.5, bounds.center().y, 1e-6);
		assertEquals(-4.3, bounds.center().z, 1e-6);
		assertEquals(0.1875, bounds.halfX(), 1e-6);
		assertEquals(0.5, bounds.halfY(), 1e-6);
		assertEquals(0.1875, bounds.halfZ(), 1e-6);
		assertEquals(0.1875, bounds.horizontalHalf(), 1e-6);
		assertEquals(new Vec3(10.35, 64.0, -4.3), bounds.bottomCenter());
	}

	@Test
	void horizontalHalfUsesWiderAxisForAsymmetricShapes() {
		BlockBounds bounds = BlockBounds.fromShapeBounds(0, 0, 0, new AABB(0.4, 0.0, 0.3, 0.6, 1.0, 0.7));
		assertEquals(0.1, bounds.halfX(), 1e-6);
		assertEquals(0.2, bounds.halfZ(), 1e-6);
		assertEquals(0.2, bounds.horizontalHalf(), 1e-6);
	}
}
