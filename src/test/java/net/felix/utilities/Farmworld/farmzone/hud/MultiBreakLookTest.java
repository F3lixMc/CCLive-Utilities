package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.felix.utilities.Other.hud.BlockBounds;
import net.felix.utilities.Other.hud.HudGeometry;
import net.minecraft.world.phys.Vec3;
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

	@Test
	void fullCellBoundsKeepOriginalScaleAndRadii() {
		BlockBounds full = BlockBounds.fullCell(1, 64, 2);
		assertEquals(1f, MultiBreakLook.Blade.boundsScale(full), 1e-6f);

		float age = 120f;
		float power = 1.15f;
		float strength = 1f;
		float shape = MultiBreakLook.shape(strength);
		assertEquals((1.05 + 0.25 * age / 420f) * power * shape,
				MultiBreakLook.Blade.cutRadius(full, age, power, strength), 1e-6);
		assertEquals(0.42 * Math.sin(Math.PI * 0.5) * power * shape,
				MultiBreakLook.Blade.cutDepth(full, 0.5f / 1.05f, power, strength), 1e-6);
		assertEquals((0.5f + 2.4f * HudGeometry.easeOut(0.4f)) * shape,
				MultiBreakLook.Blade.openingRingRadius(full, 0.4f, strength), 1e-6f);
		assertEquals(0.505 + 0.08, MultiBreakLook.flashHalf(full.halfX(), 0.08), 1e-6);
	}

	@Test
	void thinStalkBoundsScaleDownWithVisibilityFloor() {
		BlockBounds bamboo = new BlockBounds(new Vec3(1.35, 64.5, 2.7), 0.1875, 0.5, 0.1875);
		assertEquals(0.375f, MultiBreakLook.Blade.boundsScale(bamboo), 1e-6f);

		BlockBounds full = BlockBounds.fullCell(1, 64, 2);
		assertEquals(MultiBreakLook.Blade.cutRadius(full, 100f, 1f, 1f) * 0.375,
				MultiBreakLook.Blade.cutRadius(bamboo, 100f, 1f, 1f), 1e-6);
		assertEquals(MultiBreakLook.Blade.cutDepth(full, 0.5f, 1f, 1f) * 0.375,
				MultiBreakLook.Blade.cutDepth(bamboo, 0.5f, 1f, 1f), 1e-6);
		assertEquals(MultiBreakLook.Blade.openingRingRadius(full, 0.5f, 1f) * 0.375f,
				MultiBreakLook.Blade.openingRingRadius(bamboo, 0.5f, 1f), 1e-5f);
		assertTrue(MultiBreakLook.flashHalf(bamboo.halfX(), 0.08) < MultiBreakLook.flashHalf(full.halfX(), 0.08));
		assertTrue(MultiBreakLook.flashHalf(bamboo.halfX(), 0.08) > bamboo.halfX());

		BlockBounds ultraThin = new BlockBounds(new Vec3(0.5, 0.5, 0.5), 0.02, 0.5, 0.02);
		assertEquals(MultiBreakLook.Blade.MIN_BOUNDS_SCALE, MultiBreakLook.Blade.boundsScale(ultraThin), 1e-6f);
		assertTrue(MultiBreakLook.Blade.cutRadius(ultraThin, 0f, 1f, 1f) > 0.3);
	}
}
