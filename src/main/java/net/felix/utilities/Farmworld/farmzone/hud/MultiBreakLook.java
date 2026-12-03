package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.Random;
import net.felix.utilities.Other.hud.BlockBounds;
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
	abstract void strike(WorldBrush brush, BlockBounds from, BlockBounds to, float age, float power, float strength,
			long seed);

	/** Opening at the block the player mined. */
	abstract void opening(WorldBrush brush, BlockBounds center, float age, float strength);

	/** Final blow of a longer chain at its last block. */
	void finale(WorldBrush brush, BlockBounds bounds, float age, float power, float strength) {
		Vec3 center = bounds.center();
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

	/** Flash box half-extent along one axis, identical to {@code 0.505 + expand} for full blocks. */
	static double flashHalf(double half, double expand) {
		return half + 0.005 + expand * (half / 0.5);
	}

	private static void flashCube(WorldBrush brush, BlockBounds bounds, double expand, int rgb, float alpha) {
		brush.cube(bounds.center(), flashHalf(bounds.halfX(), expand), flashHalf(bounds.halfY(), expand),
				flashHalf(bounds.halfZ(), expand), rgb, alpha);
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
		void strike(WorldBrush brush, BlockBounds from, BlockBounds to, float age, float power, float strength,
				long seed) {
			Vec3 target = to.center();
			float bright = brightness(strength);
			float scale = size(strength);
			if (age < BOLT_MS) {
				// A new shape every 45 ms makes the bolt flicker. Every bolt starts at the origin block of the chain.
				Random shape = new Random(seed * 31 + (long) (age / 45));
				float fade = WorldBrush.pulse(age, BOLT_MS) * bright;
				brush.bolt(from.center(), target, Math.min(1, age / 70), 0.16f * power * scale, fade, shape,
						strength > 0.4f);
			}
			float flash = WorldBrush.pulse(age, 260);
			flashCube(brush, to, 0.12 * HudGeometry.easeOut(age / 260),
					flash > 0.6f ? brush.highlight() : brush.color(), flash * bright);
			brush.glow(target, 1.5f * power * scale, brush.color(), 0.75f * WorldBrush.pulse(age, 380) * bright);
			brush.glow(target, 0.6f * power * scale, brush.highlight(), flash * bright);
			brush.star(target, 1.5f * power * scale * HudGeometry.easeOut(age / 200), 8, seed % 7,
					WorldBrush.pulse(age, 320) * bright);
			shards(brush, target, age, power, strength, new Random(seed));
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
		void opening(WorldBrush brush, BlockBounds bounds, float age, float strength) {
			Vec3 center = bounds.center();
			float t = age / MultiBreakEffect.OPENING_MS;
			float fade = (1 - t) * (1 - t);
			float bright = brightness(strength);
			float scale = size(strength);
			// The ring and the glow stay on the first mined block. All bolts of the chain start here.
			brush.ring(bounds.bottomCenter().add(0, 0.05, 0), (0.4f + 3.2f * HudGeometry.easeOut(t)) * shape(strength),
					0.8f * scale, fade * 0.8f * bright);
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
		/** Minimum horizontal scale so thin stalks still keep a visible crescent and whirlwind. */
		static final float MIN_BOUNDS_SCALE = 0.3f;

		/** Horizontal size factor relative to a full block (1.0 for full blocks). */
		static float boundsScale(BlockBounds bounds) {
			return Math.max(MIN_BOUNDS_SCALE, (float) (bounds.horizontalHalf() / 0.5));
		}

		private static float detailScale(float boundsScale) {
			return (float) Math.sqrt(boundsScale);
		}

		static double cutRadius(BlockBounds bounds, float age, float power, float strength) {
			return (1.05 + 0.25 * age / CUT_FADE_MS) * power * shape(strength) * boundsScale(bounds);
		}

		static double cutDepth(BlockBounds bounds, float t, float power, float strength) {
			return 0.42 * Math.sin(Math.PI * Math.min(1, t * 1.05)) * power * shape(strength) * boundsScale(bounds);
		}

		static float openingRingRadius(BlockBounds bounds, float t, float strength) {
			return (0.5f + 2.4f * HudGeometry.easeOut(t)) * shape(strength) * boundsScale(bounds);
		}

		@Override
		void strike(WorldBrush brush, BlockBounds from, BlockBounds to, float age, float power, float strength,
				long seed) {
			Random random = new Random(seed);
			float bright = brightness(strength);
			float scale = size(strength);
			float boundsScale = boundsScale(to);
			trail(brush, from, to, age, power, strength);
			double tilt = (random.nextDouble() - 0.5) * 2;
			double start = random.nextDouble() * Math.PI * 2;
			cut(brush, to, age, power, strength, start, tilt);
			if (age > 60) {
				// Second cut crosses the first one.
				cut(brush, to, age - 60, power * 0.85f, strength, start + Math.PI, -tilt);
			}
			float flash = WorldBrush.pulse(age, 240);
			flashCube(brush, to, 0.08 * HudGeometry.easeOut(age / 240),
					flash > 0.6f ? brush.highlight() : brush.color(), flash * 0.8f * bright);
			brush.glow(to.center(), 1.3f * power * scale * detailScale(boundsScale), brush.color(),
					0.6f * WorldBrush.pulse(age, 380) * bright);
			splinters(brush, to, age, strength, random);
			leaves(brush, to, age, power, strength, random);
		}

		/** Crescent that sweeps around the block: sharp outer edge, soft inner edge, thick in the middle. */
		private static void cut(WorldBrush brush, BlockBounds bounds, float age, float power, float strength,
				double start, double tilt) {
			float bright = brightness(strength);
			float scale = shape(strength);
			float boundsScale = boundsScale(bounds);
			float fade = WorldBrush.pulse(age, CUT_FADE_MS) * bright;
			if (fade <= 0) {
				return;
			}
			int segments = WorldBrush.scaled(CUT_SEGMENTS, strength);
			float reach = HudGeometry.easeOut(age / CUT_MS);
			double sweep = Math.PI * 1.35;
			double radius = cutRadius(bounds, age, power, strength);
			float lineWidth = 0.05f * detailScale(boundsScale);
			Vec3 center = bounds.center();
			Vec3 lastOuter = null;
			Vec3 lastInner = null;
			float lastEdge = 0;
			for (int i = 0; i <= segments; i++) {
				float t = i / (float) segments;
				double angle = start + sweep * reach * t;
				// The tip of the blade is the brightest part.
				float edge = fade * t;
				double depth = cutDepth(bounds, t, power, strength);
				Vec3 outer = WorldBrush.around(center, angle, radius, Math.sin(angle - start) * tilt * radius);
				Vec3 inner = WorldBrush.around(center, angle, radius - depth, Math.sin(angle - start) * tilt * (radius - depth));
				if (lastOuter != null) {
					brush.quad(lastOuter, outer, inner, lastInner,
							HudGeometry.alpha(brush.color(), edge * 0.8f), HudGeometry.alpha(brush.shade(), 0));
					brush.line(lastOuter, outer, lineWidth, lineWidth, brush.highlight(), lastEdge, edge);
				}
				lastOuter = outer;
				lastInner = inner;
				lastEdge = edge;
			}
			if (age < CUT_MS) {
				brush.glow(lastOuter, 0.4f * power * scale * boundsScale, brush.highlight(), fade);
			}
		}

		/** Two ribbons that wind around the way to the next block. */
		private static void trail(WorldBrush brush, BlockBounds from, BlockBounds to, float age, float power,
				float strength) {
			float bright = brightness(strength);
			float scale = shape(strength);
			float boundsScale = (boundsScale(from) + boundsScale(to)) * 0.5f;
			float lineScale = detailScale(boundsScale);
			float fade = WorldBrush.pulse(age, 380) * bright;
			float reach = Math.min(1, age / 90);
			if (fade <= 0) {
				return;
			}
			Vec3 start = from.center();
			Vec3 end = to.center();
			int segments = WorldBrush.scaled(14, strength);
			for (int ribbon = 0; ribbon < 2; ribbon++) {
				Vec3 last = start;
				for (int i = 1; i <= segments * reach; i++) {
					float t = i / (float) segments;
					double angle = t * Math.PI * 3 + ribbon * Math.PI + age / 90;
					double radius = 0.34 * Math.sin(Math.PI * t) * power * scale * boundsScale;
					Vec3 next = start.lerp(end, t).add(
							Math.cos(angle) * radius, Math.sin(angle * 0.7) * radius, Math.sin(angle) * radius);
					brush.line(last, next, 0.12f * lineScale, 0.12f * lineScale, brush.color(), fade * 0.7f,
							fade * 0.7f);
					brush.line(last, next, 0.04f * lineScale, 0.04f * lineScale, brush.highlight(), fade, fade);
					last = next;
				}
			}
		}

		private static void splinters(WorldBrush brush, BlockBounds bounds, float age, float strength, Random random) {
			float bright = brightness(strength);
			float scale = size(strength);
			float spreadScale = detailScale(boundsScale(bounds));
			float fade = WorldBrush.pulse(age, 420) * bright;
			int count = WorldBrush.scaled(SPLINTERS, strength);
			Vec3 center = bounds.center();
			for (int i = 0; i < count; i++) {
				Vec3 velocity = WorldBrush.direction(random, 0.3).scale(3.2 * spreadScale);
				Vec3 tip = center.add(velocity.scale(HudGeometry.easeOut(age / 420) * 0.5));
				brush.line(tip, tip.subtract(velocity.scale(0.07)), 0.05f * scale * spreadScale,
						0.01f * scale * spreadScale, 0xFFD9A0, fade, 0);
			}
		}

		/** Leaves spiral up around the block and flutter. */
		private static void leaves(WorldBrush brush, BlockBounds bounds, float age, float power, float strength,
				Random random) {
			float bright = brightness(strength);
			float scale = shape(strength);
			float boundsScale = boundsScale(bounds);
			float leafScale = detailScale(boundsScale);
			float t = age / MultiBreakEffect.STRIKE_MS;
			float alpha = Math.min(1, (1 - t) * 2) * 0.85f * bright;
			int count = WorldBrush.scaled(LEAVES, strength);
			Vec3 center = bounds.center();
			for (int i = 0; i < count; i++) {
				double angle = random.nextDouble() * Math.PI * 2 + HudGeometry.easeOut(t) * (2.5 + random.nextDouble() * 2);
				double radius = (0.4 + random.nextDouble() * 0.5 + HudGeometry.easeOut(t) * 0.9) * power * scale
						* boundsScale;
				double height = -0.4 + HudGeometry.easeOut(t) * (0.8 + random.nextDouble() * 1.4);
				double turn = age / 130 + i;
				Vec3 leaf = WorldBrush.around(center, angle, radius, height + Math.sin(turn) * 0.08);
				double size = (0.07 + random.nextDouble() * 0.06) * scale * leafScale;
				Vec3 length = new Vec3(Math.cos(turn), 0.5 * Math.sin(turn * 1.3), Math.sin(turn)).scale(size * 1.7);
				Vec3 side = new Vec3(-Math.sin(turn), Math.cos(turn * 0.9), Math.cos(turn)).scale(size * 0.6);
				int body = HudGeometry.alpha(i % 3 == 0 ? brush.highlight() : brush.color(), alpha);
				int tip = HudGeometry.alpha(brush.shade(), alpha);
				brush.quad(leaf.add(length), leaf.add(side), leaf.subtract(length), leaf.subtract(side), body, tip);
			}
		}

		/** Whirlwind around the mined block. */
		@Override
		void opening(WorldBrush brush, BlockBounds bounds, float age, float strength) {
			float t = age / MultiBreakEffect.OPENING_MS;
			float fade = (1 - t) * (1 - t);
			float bright = brightness(strength);
			float scale = shape(strength);
			float boundsScale = boundsScale(bounds);
			float detail = detailScale(boundsScale);
			Vec3 ground = bounds.bottomCenter();
			brush.ring(ground, openingRingRadius(bounds, t, strength), 0.6f * scale * boundsScale,
					fade * 0.7f * bright);
			int segments = WorldBrush.scaled(26, strength);
			int bands = WorldBrush.scaled(3, strength);
			for (int band = 0; band < bands; band++) {
				Vec3 last = null;
				for (int i = 0; i <= segments; i++) {
					float s = i / (float) segments;
					double angle = s * Math.PI * 2.6 + band * Math.PI * 2 / 3 + age / 110;
					Vec3 next = WorldBrush.around(ground, angle, (0.6 + 0.9 * s + 0.4 * t) * scale * boundsScale,
							s * 3.4 * HudGeometry.easeOut(t * 1.4f) * scale * detail);
					if (last != null) {
						float alpha = fade * (float) Math.sin(Math.PI * s) * bright;
						brush.line(last, next, 0.14f * detail, 0.14f * detail, brush.color(), alpha * 0.6f,
								alpha * 0.6f);
						brush.line(last, next, 0.04f * detail, 0.04f * detail, brush.highlight(), alpha, alpha);
					}
					last = next;
				}
			}
		}
	}
}
