package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.Random;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.WorldBrush;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the effect of a module with glowing shapes placed in the world. Everything is a function of the age in
 * milliseconds and a seed, nothing is simulated. A new look is one more subclass plus a {@code Style} constant.
 */
abstract class MultiBreakLook {

	/** Strength 0 still draws a small, faint core instead of nothing. */
	private static final float MIN_DETAIL = 0.12f;

	/** One block of the chain. {@code power} grows with the length of the chain. */
	abstract void strike(WorldBrush brush, Vec3 from, Vec3 to, float age, float power, float strength, long seed);

	/** Opening at the block the player mined. */
	abstract void opening(WorldBrush brush, Vec3 center, float age, float strength);

	/** Final blow of a longer chain at its last block. */
	void finale(WorldBrush brush, Vec3 center, float age, float power, float strength) {
		float t = age / MultiBreakEffect.FINALE_MS;
		float fade = (1 - t) * (1 - t);
		float grow = HudGeometry.easeOut(t);
		float bright = brightness(strength);
		float scale = size(strength);
		brush.glow(center, (0.6f + 1.6f * grow) * power * scale, brush.color(), 0.8f * fade * bright);
		brush.glow(center, 0.9f * power * scale, brush.highlight(), WorldBrush.pulse(age, 140) * bright);
		brush.star(center, (1 + 2.2f * grow) * power * scale, 16, t * 0.8f, fade * bright);
		brush.ring(center, (0.3f + 3.6f * grow) * power * scale, 0.7f * scale, fade * bright);
		brush.ring(center.add(0, 0.4, 0), (0.2f + 2.4f * HudGeometry.easeOut(Math.max(0, t - 0.12f))) * power * scale,
				0.4f * scale, fade * 0.7f * bright);
	}

	/** Alpha for the light parts of a look. */
	static float brightness(float strength) {
		return Math.max(MIN_DETAIL, Math.min(1f, strength));
	}

	/** Radius and particle size for a look. */
	static float size(float strength) {
		return Math.max(MIN_DETAIL, Math.min(2f, strength));
	}

	/** Shape keeps a minimal visible outline even at strength 0. */
	static float shape(float strength) {
		return Math.max(0.25f, size(strength));
	}

	/** Erzbrecher: branching lightning jumps between the ores, which burst into glowing shards. */
	static final class Lightning extends MultiBreakLook {
		private static final float BOLT_MS = 300;
		private static final int SHARDS = 12;

		@Override
		void strike(WorldBrush brush, Vec3 from, Vec3 to, float age, float power, float strength, long seed) {
			float bright = brightness(strength);
			float scale = size(strength);
			if (age < BOLT_MS) {
				// A new shape every 45 ms makes the bolt flicker. Every bolt starts at the origin block of the chain.
				Random shape = new Random(seed * 31 + (long) (age / 45));
				float fade = WorldBrush.pulse(age, BOLT_MS) * bright;
				brush.bolt(from, to, Math.min(1, age / 70), 0.16f * power * scale, fade, shape, strength > 0.4f);
			}
			float flash = WorldBrush.pulse(age, 260);
			brush.cube(to, 0.505 + 0.12 * HudGeometry.easeOut(age / 260), flash > 0.6f ? brush.highlight() : brush.color(),
					flash * bright);
			brush.glow(to, 1.5f * power * scale, brush.color(), 0.75f * WorldBrush.pulse(age, 380) * bright);
			brush.glow(to, 0.6f * power * scale, brush.highlight(), flash * bright);
			brush.star(to, 1.5f * power * scale * HudGeometry.easeOut(age / 200), 8, seed % 7,
					WorldBrush.pulse(age, 320) * bright);
			shards(brush, to, age, power, strength, new Random(seed));
		}

		/** Hot pieces that fly off, fall and cool down. */
		private static void shards(WorldBrush brush, Vec3 center, float age, float power, float strength, Random random) {
			float t = age / MultiBreakEffect.STRIKE_MS;
			float bright = brightness(strength);
			float scale = size(strength);
			int count = WorldBrush.scaled(SHARDS, strength);
			for (int i = 0; i < count; i++) {
				Vec3 velocity = WorldBrush.direction(random, 0.9).scale(2.4 + random.nextDouble() * 1.8);
				float size = (0.05f + 0.07f * random.nextFloat()) * power * scale * (1 - t);
				Vec3 now = WorldBrush.fall(center, velocity, age);
				Vec3 before = WorldBrush.fall(center, velocity, Math.max(0, age - 45));
				int rgb = t < 0.2f ? 0xFFFFFF : t < 0.5f ? brush.highlight() : brush.color();
				brush.line(now, before, size, size * 0.2f, rgb, (1 - t) * bright, 0);
				brush.glow(now, size * 2.2f, brush.color(), 0.5f * (1 - t) * bright);
			}
		}

		@Override
		void opening(WorldBrush brush, Vec3 center, float age, float strength) {
			float t = age / MultiBreakEffect.OPENING_MS;
			float fade = (1 - t) * (1 - t);
			float bright = brightness(strength);
			float scale = size(strength);
			// The ring and the glow stay on the first mined block. All bolts of the chain start here.
			brush.ring(center.add(0, -0.45, 0), (0.4f + 3.2f * HudGeometry.easeOut(t)) * shape(strength), 0.8f * scale,
					fade * 0.8f * bright);
			brush.glow(center, 1.8f * scale, brush.color(), 0.7f * fade * bright);
		}
	}

	/** Holzhacker: an energy blade cuts through the logs, a whirlwind carries the leaves away. */
	static final class Blade extends MultiBreakLook {
		private static final float CUT_MS = 170;
		private static final float CUT_FADE_MS = 420;
		private static final int CUT_SEGMENTS = 18;
		private static final int LEAVES = 9;
		private static final int SPLINTERS = 8;

		@Override
		void strike(WorldBrush brush, Vec3 from, Vec3 to, float age, float power, float strength, long seed) {
			Random random = new Random(seed);
			float bright = brightness(strength);
			float scale = size(strength);
			trail(brush, from, to, age, power, strength);
			double tilt = (random.nextDouble() - 0.5) * 2;
			double start = random.nextDouble() * Math.PI * 2;
			cut(brush, to, age, power, strength, start, tilt);
			if (age > 60) {
				// Second cut crosses the first one.
				cut(brush, to, age - 60, power * 0.85f, strength, start + Math.PI, -tilt);
			}
			float flash = WorldBrush.pulse(age, 240);
			brush.cube(to, 0.505 + 0.08 * HudGeometry.easeOut(age / 240), flash > 0.6f ? brush.highlight() : brush.color(),
					flash * 0.8f * bright);
			brush.glow(to, 1.3f * power * scale, brush.color(), 0.6f * WorldBrush.pulse(age, 380) * bright);
			splinters(brush, to, age, strength, random);
			leaves(brush, to, age, power, strength, random);
		}

		/** Crescent that sweeps around the block: sharp outer edge, soft inner edge, thick in the middle. */
		private static void cut(WorldBrush brush, Vec3 center, float age, float power, float strength, double start,
				double tilt) {
			float bright = brightness(strength);
			float scale = shape(strength);
			float fade = WorldBrush.pulse(age, CUT_FADE_MS) * bright;
			if (fade <= 0) {
				return;
			}
			int segments = WorldBrush.scaled(CUT_SEGMENTS, strength);
			float reach = HudGeometry.easeOut(age / CUT_MS);
			double sweep = Math.PI * 1.35;
			double radius = (1.05 + 0.25 * age / CUT_FADE_MS) * power * scale;
			Vec3 lastOuter = null;
			Vec3 lastInner = null;
			float lastEdge = 0;
			for (int i = 0; i <= segments; i++) {
				float t = i / (float) segments;
				double angle = start + sweep * reach * t;
				// The tip of the blade is the brightest part.
				float edge = fade * t;
				double depth = 0.42 * Math.sin(Math.PI * Math.min(1, t * 1.05)) * power * scale;
				Vec3 outer = WorldBrush.around(center, angle, radius, Math.sin(angle - start) * tilt * radius);
				Vec3 inner = WorldBrush.around(center, angle, radius - depth, Math.sin(angle - start) * tilt * (radius - depth));
				if (lastOuter != null) {
					brush.quad(lastOuter, outer, inner, lastInner,
							HudGeometry.alpha(brush.color(), edge * 0.8f), HudGeometry.alpha(brush.shade(), 0));
					brush.line(lastOuter, outer, 0.05f, 0.05f, brush.highlight(), lastEdge, edge);
				}
				lastOuter = outer;
				lastInner = inner;
				lastEdge = edge;
			}
			if (age < CUT_MS) {
				brush.glow(lastOuter, 0.4f * power * scale, brush.highlight(), fade);
			}
		}

		/** Two ribbons that wind around the way to the next block. */
		private static void trail(WorldBrush brush, Vec3 from, Vec3 to, float age, float power, float strength) {
			float bright = brightness(strength);
			float scale = shape(strength);
			float fade = WorldBrush.pulse(age, 380) * bright;
			float reach = Math.min(1, age / 90);
			if (fade <= 0) {
				return;
			}
			int segments = WorldBrush.scaled(14, strength);
			for (int ribbon = 0; ribbon < 2; ribbon++) {
				Vec3 last = from;
				for (int i = 1; i <= segments * reach; i++) {
					float t = i / (float) segments;
					double angle = t * Math.PI * 3 + ribbon * Math.PI + age / 90;
					double radius = 0.34 * Math.sin(Math.PI * t) * power * scale;
					Vec3 next = from.lerp(to, t).add(
							Math.cos(angle) * radius, Math.sin(angle * 0.7) * radius, Math.sin(angle) * radius);
					brush.line(last, next, 0.12f, 0.12f, brush.color(), fade * 0.7f, fade * 0.7f);
					brush.line(last, next, 0.04f, 0.04f, brush.highlight(), fade, fade);
					last = next;
				}
			}
		}

		private static void splinters(WorldBrush brush, Vec3 center, float age, float strength, Random random) {
			float bright = brightness(strength);
			float scale = size(strength);
			float fade = WorldBrush.pulse(age, 420) * bright;
			int count = WorldBrush.scaled(SPLINTERS, strength);
			for (int i = 0; i < count; i++) {
				Vec3 velocity = WorldBrush.direction(random, 0.3).scale(3.2);
				Vec3 tip = center.add(velocity.scale(HudGeometry.easeOut(age / 420) * 0.5));
				brush.line(tip, tip.subtract(velocity.scale(0.07)), 0.05f * scale, 0.01f * scale, 0xFFD9A0, fade, 0);
			}
		}

		/** Leaves spiral up around the block and flutter. */
		private static void leaves(WorldBrush brush, Vec3 center, float age, float power, float strength, Random random) {
			float bright = brightness(strength);
			float scale = shape(strength);
			float t = age / MultiBreakEffect.STRIKE_MS;
			float alpha = Math.min(1, (1 - t) * 2) * 0.85f * bright;
			int count = WorldBrush.scaled(LEAVES, strength);
			for (int i = 0; i < count; i++) {
				double angle = random.nextDouble() * Math.PI * 2 + HudGeometry.easeOut(t) * (2.5 + random.nextDouble() * 2);
				double radius = (0.4 + random.nextDouble() * 0.5 + HudGeometry.easeOut(t) * 0.9) * power * scale;
				double height = -0.4 + HudGeometry.easeOut(t) * (0.8 + random.nextDouble() * 1.4);
				double turn = age / 130 + i;
				Vec3 leaf = WorldBrush.around(center, angle, radius, height + Math.sin(turn) * 0.08);
				double size = (0.07 + random.nextDouble() * 0.06) * scale;
				Vec3 length = new Vec3(Math.cos(turn), 0.5 * Math.sin(turn * 1.3), Math.sin(turn)).scale(size * 1.7);
				Vec3 side = new Vec3(-Math.sin(turn), Math.cos(turn * 0.9), Math.cos(turn)).scale(size * 0.6);
				int body = HudGeometry.alpha(i % 3 == 0 ? brush.highlight() : brush.color(), alpha);
				int tip = HudGeometry.alpha(brush.shade(), alpha);
				brush.quad(leaf.add(length), leaf.add(side), leaf.subtract(length), leaf.subtract(side), body, tip);
			}
		}

		/** Whirlwind around the mined block. */
		@Override
		void opening(WorldBrush brush, Vec3 center, float age, float strength) {
			float t = age / MultiBreakEffect.OPENING_MS;
			float fade = (1 - t) * (1 - t);
			float bright = brightness(strength);
			float scale = shape(strength);
			Vec3 ground = center.add(0, -0.5, 0);
			brush.ring(ground, (0.5f + 2.4f * HudGeometry.easeOut(t)) * scale, 0.6f * scale, fade * 0.7f * bright);
			int segments = WorldBrush.scaled(26, strength);
			int bands = WorldBrush.scaled(3, strength);
			for (int band = 0; band < bands; band++) {
				Vec3 last = null;
				for (int i = 0; i <= segments; i++) {
					float s = i / (float) segments;
					double angle = s * Math.PI * 2.6 + band * Math.PI * 2 / 3 + age / 110;
					Vec3 next = WorldBrush.around(ground, angle, (0.6 + 0.9 * s + 0.4 * t) * scale,
							s * 3.4 * HudGeometry.easeOut(t * 1.4f) * scale);
					if (last != null) {
						float alpha = fade * (float) Math.sin(Math.PI * s) * bright;
						brush.line(last, next, 0.14f, 0.14f, brush.color(), alpha * 0.6f, alpha * 0.6f);
						brush.line(last, next, 0.04f, 0.04f, brush.highlight(), alpha, alpha);
					}
					last = next;
				}
			}
		}
	}
}
