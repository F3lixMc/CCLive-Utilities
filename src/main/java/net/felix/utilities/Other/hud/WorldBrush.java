package net.felix.utilities.Other.hud;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

/** Colors and drawing tools of one frame. Without {@code shockwaves} rings and rays are not drawn. */
public record WorldBrush(HudMesh mesh, HudGeometry.Projector projector, int color, int highlight, int shade,
		boolean shockwaves) {

	private static final int[][] CUBE_FACES = {
			{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
	private static final int BOLT_SEGMENTS = 8;

	public void line(Vec3 from, Vec3 to, float fromWidth, float toWidth, int rgb, float fromAlpha, float toAlpha) {
		Vector2f start = projector.project(from);
		Vector2f end = projector.project(to);
		if (start != null && end != null) {
			float pixels = projector.pixelsPerBlock(from);
			mesh.glowLine(start, end, Math.max(0.7f, fromWidth * pixels), Math.max(0.7f, toWidth * pixels),
					HudGeometry.alpha(rgb, fromAlpha), HudGeometry.alpha(rgb, toAlpha));
		}
	}

	public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int innerColor, int outerColor) {
		Vector2f p = projector.project(a);
		Vector2f q = projector.project(b);
		Vector2f r = projector.project(c);
		Vector2f s = projector.project(d);
		if (p != null && q != null && r != null && s != null) {
			mesh.quad(p, innerColor, q, innerColor, r, outerColor, s, outerColor);
		}
	}

	public void glow(Vec3 center, float radius, int rgb, float alpha) {
		Vector2f point = projector.project(center);
		if (point != null && alpha > 0) {
			mesh.glow(point, radius * projector.pixelsPerBlock(center), HudGeometry.alpha(rgb, alpha));
		}
	}

	/** Rays around a point, in screen space. */
	public void star(Vec3 center, float radius, int rays, float turn, float alpha) {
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
	public void ring(Vec3 center, float radius, float thickness, float alpha) {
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
	public void cube(Vec3 center, double half, int rgb, float alpha) {
		cube(center, half, half, half, rgb, alpha);
	}

	/** All faces of a box with per-axis half extents. */
	public void cube(Vec3 center, double halfX, double halfY, double halfZ, int rgb, float alpha) {
		Vec3[] corners = new Vec3[8];
		for (int i = 0; i < corners.length; i++) {
			corners[i] = center.add(
					(i & 1) == 0 ? -halfX : halfX, (i & 2) == 0 ? -halfY : halfY, (i & 4) == 0 ? -halfZ : halfZ);
		}
		int fill = HudGeometry.alpha(rgb, alpha * 0.45f);
		for (int[] face : CUBE_FACES) {
			quad(corners[face[0]], corners[face[1]], corners[face[2]], corners[face[3]], fill, fill);
			for (int i = 0; i < 4; i++) {
				line(corners[face[i]], corners[face[(i + 1) % 4]], 0.035f, 0.035f, highlight, alpha * 0.6f, alpha * 0.6f);
			}
		}
	}

	/** Jagged lightning, drawn up to {@code reach} (0 to 1) of the way. */
	public void bolt(Vec3 from, Vec3 to, float reach, float width, float fade,
			Random random, boolean forks) {
		double jitter = Math.min(0.55, from.distanceTo(to) * 0.22);
		Vec3 last = from;
		int drawn = Math.max(1, Math.round(BOLT_SEGMENTS * reach));
		for (int i = 1; i <= drawn; i++) {
			Vec3 next = from.lerp(to, i / (double) BOLT_SEGMENTS);
			if (i < BOLT_SEGMENTS) {
				next = next.add(direction(random, 0).scale(jitter));
			}
			line(last, next, width * 2.4f, width * 2.4f, color, fade * 0.45f, fade * 0.45f);
			line(last, next, width, width, color, fade, fade);
			line(last, next, width * 0.35f, width * 0.35f, 0xFFFFFF, fade, fade);
			if (forks && i % 2 == 0 && random.nextFloat() < 0.7f) {
				Vec3 tip = next.add(direction(random, 0).scale(0.9));
				bolt(next, tip, 1, width * 0.4f, fade * 0.6f, random, false);
			}
			last = next;
		}
	}

	/** Pieces that fly off, fall and go out. */
	public void sparks(Vec3 center, float age, float life, int count, double speed, double upward, long seed) {
		Random random = new Random(seed);
		float rest = Math.max(0, 1 - age / life);
		for (int i = 0; i < count; i++) {
			Vec3 velocity = direction(random, upward).scale(speed * (0.6 + 0.6 * random.nextDouble()));
			float size = (0.04f + 0.06f * random.nextFloat()) * rest;
			line(fall(center, velocity, age), fall(center, velocity, Math.max(0, age - 50)),
					size, size * 0.2f, rest > 0.7f ? highlight : color, rest, 0);
		}
	}

	public static Vec3 around(Vec3 center, double angle, double radius, double height) {
		return center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
	}

	/** Number of pieces of an effect at a strength from 0 to 1. Never below one, so a shape stays visible. */
	public static int scaled(int count, float strength) {
		return Math.max(1, Math.round(count * Math.max(0, strength)));
	}

	/** Flash from 1 to 0. */
	public static float pulse(float age, float duration) {
		float rest = 1 - age / duration;
		return rest > 0 ? rest * rest : 0;
	}

	public static Vec3 direction(Random random, double upward) {
		return new Vec3(random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1 + upward, random.nextDouble() * 2 - 1);
	}

	/** Position of a thrown piece after {@code age} milliseconds. */
	public static Vec3 fall(Vec3 center, Vec3 velocity, float age) {
		double seconds = age / 1000;
		return center.add(velocity.scale(seconds)).add(0, -4.5 * seconds * seconds, 0);
	}
}
