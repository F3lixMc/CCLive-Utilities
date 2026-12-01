package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.Random;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.HudMesh;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

/**
 * Draws the effect of a module with glowing shapes placed in the world. Everything is a function of the age in
 * milliseconds and a seed, nothing is simulated. A new look is one more subclass plus a {@code Style} constant.
 */
abstract class MultiBreakLook {

	private static final int[][] CUBE_FACES = {
			{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};

	/** Colors and drawing tools of one frame. Without {@code shockwaves} rings and rays are not drawn. */
	record Brush(HudMesh mesh, HudGeometry.Projector projector, int color, int highlight, int shade,
			boolean shockwaves) {

		void line(Vec3 from, Vec3 to, float fromWidth, float toWidth, int rgb, float fromAlpha, float toAlpha) {
			Vector2f start = projector.project(from);
			Vector2f end = projector.project(to);
			if (start != null && end != null) {
				float pixels = projector.pixelsPerBlock(from);
				mesh.glowLine(start, end, Math.max(0.7f, fromWidth * pixels), Math.max(0.7f, toWidth * pixels),
						HudGeometry.alpha(rgb, fromAlpha), HudGeometry.alpha(rgb, toAlpha));
			}
		}

		void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int innerColor, int outerColor) {
			Vector2f p = projector.project(a);
			Vector2f q = projector.project(b);
			Vector2f r = projector.project(c);
			Vector2f s = projector.project(d);
			if (p != null && q != null && r != null && s != null) {
				mesh.quad(p, innerColor, q, innerColor, r, outerColor, s, outerColor);
			}
		}

		void glow(Vec3 center, float radius, int rgb, float alpha) {
			Vector2f point = projector.project(center);
			if (point != null && alpha > 0) {
				mesh.glow(point, radius * projector.pixelsPerBlock(center), HudGeometry.alpha(rgb, alpha));
			}
		}

		/** Rays around a point, in screen space. */
		void star(Vec3 center, float radius, int rays, float turn, float alpha) {
			Vector2f point = projector.project(center);
			if (!shockwaves || point == null || alpha <= 0) {
				return;
			}
			float length = radius * projector.pixelsPerBlock(center);
			int inner = HudGeometry.alpha(highlight, alpha);
			int outer = HudGeometry.alpha(color, 0);
			float width = length * 0.09f;
			mesh.rays(point, rays / 2, length, width, turn, inner, outer);
			mesh.rays(point, rays / 2, length * 0.55f, width, turn + (float) Math.PI * 2 / rays, inner, outer);
		}

		/** Horizontal shock wave with a bright outer rim. */
		void ring(Vec3 center, float radius, float thickness, float alpha) {
			if (!shockwaves) {
				return;
			}
			int segments = 40;
			int rim = HudGeometry.alpha(highlight, alpha);
			int inside = HudGeometry.alpha(color, 0);
			Vec3 lastOuter = around(center, 0, radius, 0);
			Vec3 lastInner = around(center, 0, Math.max(0, radius - thickness), 0);
			for (int i = 1; i <= segments; i++) {
				double angle = Math.PI * 2 * i / segments;
				Vec3 outer = around(center, angle, radius, 0);
				Vec3 inner = around(center, angle, Math.max(0, radius - thickness), 0);
				quad(lastOuter, outer, inner, lastInner, rim, inside);
				line(lastOuter, outer, 0.03f, 0.03f, highlight, alpha, alpha);
				lastOuter = outer;
				lastInner = inner;
			}
		}

		/** All faces of a block, slightly larger than the block. */
		void cube(Vec3 center, double half, int rgb, float alpha) {
			Vec3[] corners = new Vec3[8];
			for (int i = 0; i < corners.length; i++) {
				corners[i] = center.add(
						(i & 1) == 0 ? -half : half, (i & 2) == 0 ? -half : half, (i & 4) == 0 ? -half : half);
			}
			int fill = HudGeometry.alpha(rgb, alpha * 0.45f);
			for (int[] face : CUBE_FACES) {
				quad(corners[face[0]], corners[face[1]], corners[face[2]], corners[face[3]], fill, fill);
				for (int i = 0; i < 4; i++) {
					line(corners[face[i]], corners[face[(i + 1) % 4]], 0.035f, 0.035f, highlight, alpha * 0.6f, alpha * 0.6f);
				}
			}
		}
	}

	/** One block of the chain. {@code power} grows with the length of the chain. */
	abstract void strike(Brush brush, Vec3 from, Vec3 to, float age, float power, long seed);

	/** Opening at the block the player mined. */
	abstract void opening(Brush brush, Vec3 center, float age);

	/** Final blow of a longer chain at its last block. */
	void finale(Brush brush, Vec3 center, float age, float power) {
		float t = age / MultiBreakEffect.FINALE_MS;
		float fade = (1 - t) * (1 - t);
		float grow = HudGeometry.easeOut(t);
		brush.glow(center, (0.6f + 1.6f * grow) * power, brush.color, 0.8f * fade);
		brush.glow(center, 0.9f * power, brush.highlight, pulse(age, 140));
		brush.star(center, (1 + 2.2f * grow) * power, 16, t * 0.8f, fade);
		brush.ring(center, (0.3f + 3.6f * grow) * power, 0.7f, fade);
		brush.ring(center.add(0, 0.4, 0), (0.2f + 2.4f * HudGeometry.easeOut(Math.max(0, t - 0.12f))) * power, 0.4f, fade * 0.7f);
	}

	static Vec3 around(Vec3 center, double angle, double radius, double height) {
		return center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
	}

	/** Flash from 1 to 0. */
	static float pulse(float age, float duration) {
		float rest = 1 - age / duration;
		return rest > 0 ? rest * rest : 0;
	}

	private static Vec3 direction(Random random, double upward) {
		return new Vec3(random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1 + upward, random.nextDouble() * 2 - 1);
	}

	/** Erzbrecher: branching lightning jumps between the ores, which burst into glowing shards. */
	static final class Lightning extends MultiBreakLook {
		private static final float BOLT_MS = 300;
		private static final int SEGMENTS = 8;
		private static final int SHARDS = 12;

		@Override
		void strike(Brush brush, Vec3 from, Vec3 to, float age, float power, long seed) {
			if (age < BOLT_MS) {
				// A new shape every 45 ms makes the bolt flicker.
				Random shape = new Random(seed * 31 + (long) (age / 45));
				float fade = pulse(age, BOLT_MS);
				bolt(brush, from, to, Math.min(1, age / 70), 0.16f * power, fade, shape, true);
			}
			float flash = pulse(age, 260);
			brush.cube(to, 0.505 + 0.12 * HudGeometry.easeOut(age / 260), flash > 0.6f ? brush.highlight() : brush.color(), flash);
			brush.glow(to, 1.5f * power, brush.color(), 0.75f * pulse(age, 380));
			brush.glow(to, 0.6f * power, brush.highlight(), flash);
			brush.star(to, 1.5f * power * HudGeometry.easeOut(age / 200), 8, seed % 7, pulse(age, 320));
			shards(brush, to, age, power, new Random(seed));
		}

		private static void bolt(Brush brush, Vec3 from, Vec3 to, float reach, float width, float fade,
				Random random, boolean forks) {
			double jitter = Math.min(0.55, from.distanceTo(to) * 0.22);
			Vec3 last = from;
			int drawn = Math.max(1, Math.round(SEGMENTS * reach));
			for (int i = 1; i <= drawn; i++) {
				Vec3 next = from.lerp(to, i / (double) SEGMENTS);
				if (i < SEGMENTS) {
					next = next.add(direction(random, 0).scale(jitter));
				}
				brush.line(last, next, width * 2.4f, width * 2.4f, brush.color(), fade * 0.45f, fade * 0.45f);
				brush.line(last, next, width, width, brush.color(), fade, fade);
				brush.line(last, next, width * 0.35f, width * 0.35f, 0xFFFFFF, fade, fade);
				if (forks && i % 2 == 0 && random.nextFloat() < 0.7f) {
					Vec3 tip = next.add(direction(random, 0).scale(0.9));
					bolt(brush, next, tip, 1, width * 0.4f, fade * 0.6f, random, false);
				}
				last = next;
			}
		}

		/** Hot pieces that fly off, fall and cool down. */
		private static void shards(Brush brush, Vec3 center, float age, float power, Random random) {
			float t = age / MultiBreakEffect.STRIKE_MS;
			for (int i = 0; i < SHARDS; i++) {
				Vec3 velocity = direction(random, 0.9).scale(2.4 + random.nextDouble() * 1.8);
				float size = (0.05f + 0.07f * random.nextFloat()) * power * (1 - t);
				Vec3 now = fall(center, velocity, age);
				Vec3 before = fall(center, velocity, Math.max(0, age - 45));
				int rgb = t < 0.2f ? 0xFFFFFF : t < 0.5f ? brush.highlight() : brush.color();
				brush.line(now, before, size, size * 0.2f, rgb, 1 - t, 0);
				brush.glow(now, size * 2.2f, brush.color(), 0.5f * (1 - t));
			}
		}

		private static Vec3 fall(Vec3 center, Vec3 velocity, float age) {
			double seconds = age / 1000;
			return center.add(velocity.scale(seconds)).add(0, -4.5 * seconds * seconds, 0);
		}

		@Override
		void opening(Brush brush, Vec3 center, float age) {
			float t = age / MultiBreakEffect.OPENING_MS;
			float fade = (1 - t) * (1 - t);
			brush.ring(center.add(0, -0.45, 0), 0.4f + 3.2f * HudGeometry.easeOut(t), 0.8f, fade * 0.8f);
			brush.glow(center, 1.8f, brush.color(), 0.7f * fade);
			// Lightning from above into the mined block.
			float flash = pulse(age, 260);
			if (flash > 0) {
				Random shape = new Random((long) (age / 45));
				bolt(brush, center.add(0.6, 5, -0.4), center, 1, 0.22f, flash, shape, true);
			}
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
		void strike(Brush brush, Vec3 from, Vec3 to, float age, float power, long seed) {
			Random random = new Random(seed);
			trail(brush, from, to, age, power);
			double tilt = (random.nextDouble() - 0.5) * 2;
			double start = random.nextDouble() * Math.PI * 2;
			cut(brush, to, age, power, start, tilt);
			if (age > 60) {
				// Second cut crosses the first one.
				cut(brush, to, age - 60, power * 0.85f, start + Math.PI, -tilt);
			}
			float flash = pulse(age, 240);
			brush.cube(to, 0.505 + 0.08 * HudGeometry.easeOut(age / 240), flash > 0.6f ? brush.highlight() : brush.color(), flash * 0.8f);
			brush.glow(to, 1.3f * power, brush.color(), 0.6f * pulse(age, 380));
			splinters(brush, to, age, random);
			leaves(brush, to, age, power, random);
		}

		/** Crescent that sweeps around the block: sharp outer edge, soft inner edge, thick in the middle. */
		private static void cut(Brush brush, Vec3 center, float age, float power, double start, double tilt) {
			float fade = pulse(age, CUT_FADE_MS);
			if (fade <= 0) {
				return;
			}
			float reach = HudGeometry.easeOut(age / CUT_MS);
			double sweep = Math.PI * 1.35;
			double radius = (1.05 + 0.25 * age / CUT_FADE_MS) * power;
			Vec3 lastOuter = null;
			Vec3 lastInner = null;
			float lastEdge = 0;
			for (int i = 0; i <= CUT_SEGMENTS; i++) {
				float t = i / (float) CUT_SEGMENTS;
				double angle = start + sweep * reach * t;
				// The tip of the blade is the brightest part.
				float edge = fade * t;
				double depth = 0.42 * Math.sin(Math.PI * Math.min(1, t * 1.05)) * power;
				Vec3 outer = around(center, angle, radius, Math.sin(angle - start) * tilt * radius);
				Vec3 inner = around(center, angle, radius - depth, Math.sin(angle - start) * tilt * (radius - depth));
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
				brush.glow(lastOuter, 0.4f * power, brush.highlight(), fade);
			}
		}

		/** Two ribbons that wind around the way to the next block. */
		private static void trail(Brush brush, Vec3 from, Vec3 to, float age, float power) {
			float fade = pulse(age, 380);
			float reach = Math.min(1, age / 90);
			if (fade <= 0) {
				return;
			}
			int segments = 14;
			for (int ribbon = 0; ribbon < 2; ribbon++) {
				Vec3 last = from;
				for (int i = 1; i <= segments * reach; i++) {
					float t = i / (float) segments;
					double angle = t * Math.PI * 3 + ribbon * Math.PI + age / 90;
					double radius = 0.34 * Math.sin(Math.PI * t) * power;
					Vec3 next = from.lerp(to, t).add(
							Math.cos(angle) * radius, Math.sin(angle * 0.7) * radius, Math.sin(angle) * radius);
					brush.line(last, next, 0.12f, 0.12f, brush.color(), fade * 0.7f, fade * 0.7f);
					brush.line(last, next, 0.04f, 0.04f, brush.highlight(), fade, fade);
					last = next;
				}
			}
		}

		private static void splinters(Brush brush, Vec3 center, float age, Random random) {
			float fade = pulse(age, 420);
			for (int i = 0; i < SPLINTERS; i++) {
				Vec3 velocity = direction(random, 0.3).scale(3.2);
				Vec3 tip = center.add(velocity.scale(HudGeometry.easeOut(age / 420) * 0.5));
				brush.line(tip, tip.subtract(velocity.scale(0.07)), 0.05f, 0.01f, 0xFFD9A0, fade, 0);
			}
		}

		/** Leaves spiral up around the block and flutter. */
		private static void leaves(Brush brush, Vec3 center, float age, float power, Random random) {
			float t = age / MultiBreakEffect.STRIKE_MS;
			float alpha = Math.min(1, (1 - t) * 2) * 0.85f;
			for (int i = 0; i < LEAVES; i++) {
				double angle = random.nextDouble() * Math.PI * 2 + HudGeometry.easeOut(t) * (2.5 + random.nextDouble() * 2);
				double radius = (0.4 + random.nextDouble() * 0.5 + HudGeometry.easeOut(t) * 0.9) * power;
				double height = -0.4 + HudGeometry.easeOut(t) * (0.8 + random.nextDouble() * 1.4);
				double turn = age / 130 + i;
				Vec3 leaf = around(center, angle, radius, height + Math.sin(turn) * 0.08);
				double size = 0.07 + random.nextDouble() * 0.06;
				Vec3 length = new Vec3(Math.cos(turn), 0.5 * Math.sin(turn * 1.3), Math.sin(turn)).scale(size * 1.7);
				Vec3 side = new Vec3(-Math.sin(turn), Math.cos(turn * 0.9), Math.cos(turn)).scale(size * 0.6);
				int body = HudGeometry.alpha(i % 3 == 0 ? brush.highlight() : brush.color(), alpha);
				int tip = HudGeometry.alpha(brush.shade(), alpha);
				brush.quad(leaf.add(length), leaf.add(side), leaf.subtract(length), leaf.subtract(side), body, tip);
			}
		}

		/** Whirlwind around the mined block. */
		@Override
		void opening(Brush brush, Vec3 center, float age) {
			float t = age / MultiBreakEffect.OPENING_MS;
			float fade = (1 - t) * (1 - t);
			Vec3 ground = center.add(0, -0.5, 0);
			brush.ring(ground, 0.5f + 2.4f * HudGeometry.easeOut(t), 0.6f, fade * 0.7f);
			int segments = 26;
			for (int band = 0; band < 3; band++) {
				Vec3 last = null;
				for (int i = 0; i <= segments; i++) {
					float s = i / (float) segments;
					double angle = s * Math.PI * 2.6 + band * Math.PI * 2 / 3 + age / 110;
					Vec3 next = around(ground, angle, 0.6 + 0.9 * s + 0.4 * t, s * 3.4 * HudGeometry.easeOut(t * 1.4f));
					if (last != null) {
						float alpha = fade * (float) Math.sin(Math.PI * s);
						brush.line(last, next, 0.14f, 0.14f, brush.color(), alpha * 0.6f, alpha * 0.6f);
						brush.line(last, next, 0.04f, 0.04f, brush.highlight(), alpha, alpha);
					}
					last = next;
				}
			}
		}
	}
}
