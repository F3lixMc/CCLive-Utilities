package net.felix.utilities.Aincraft.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the explosions of the pyrolysis aspect in their flame particles. One explosion is several spheres around the same
 * point, one per server tick, each larger than the one before. A burning stack can explode several times at once, then the
 * particles of the spheres arrive mixed up. But at both poles of a sphere several particles lie on the same point.
 */
final class FlameSpheres {

	/** One explosion. */
	static final class Blast {
		private final Vec3 center;
		private double radius;
		private long grownAt;

		private Blast(Vec3 center, double radius, long now) {
			this.center = center;
			this.radius = radius;
			grownAt = now;
		}

		Vec3 center() {
			return center;
		}

		/** Grows with every sphere. */
		double radius() {
			return radius;
		}
	}

	private static final class Pole {
		private final Vec3 point;
		private int particles;
		private long seenAt;

		private Pole(Vec3 point) {
			this.point = point;
		}
	}

	/** 11 particles lie on a pole, the rest of them can arrive one tick later. */
	private static final int POLE_PARTICLES = 8;
	private static final double SAME_AXIS = 0.02;
	private static final double SAME_CENTER = 0.3;
	private static final double GRID = 1000;
	private static final long POLE_MS = 100;
	private static final long GROW_MS = 400;

	private final Map<List<Long>, Pole> poles = new LinkedHashMap<>();
	private final List<Blast> blasts = new ArrayList<>();

	void add(Vec3 point, long now) {
		Pole pole = poles.computeIfAbsent(
				List.of(Math.round(point.x * GRID), Math.round(point.y * GRID), Math.round(point.z * GRID)), key -> new Pole(point));
		pole.particles++;
		pole.seenAt = now;
	}

	/** Evaluates the particles of a tick. Spheres around one point lie inside each other, so the outer poles belong together. */
	List<Blast> finish(long now) {
		List<Blast> started = new ArrayList<>();
		List<Pole> full = new ArrayList<>(poles.values().stream().filter(pole -> pole.particles >= POLE_PARTICLES)
				.sorted(Comparator.comparingDouble(pole -> -pole.point.y)).toList());
		while (full.size() > 1) {
			Vec3 top = full.removeFirst().point;
			Pole bottom = full.reversed().stream()
					.filter(pole -> Math.hypot(top.x - pole.point.x, top.z - pole.point.z) < SAME_AXIS).findFirst().orElse(null);
			if (bottom != null) {
				full.remove(bottom);
				poles.values().removeIf(pole -> pole == bottom || pole.point == top);
				Blast blast = sphere(top.lerp(bottom.point, 0.5), (top.y - bottom.point.y) / 2, now);
				if (blast != null) {
					started.add(blast);
				}
			}
		}
		poles.values().removeIf(pole -> now - pole.seenAt > POLE_MS);
		return started;
	}

	private Blast sphere(Vec3 center, double radius, long now) {
		blasts.removeIf(blast -> now - blast.grownAt > GROW_MS);
		Blast grown = null;
		for (Blast blast : blasts) {
			if (blast.radius < radius - SAME_AXIS && blast.center.distanceTo(center) < SAME_CENTER
					&& (grown == null || blast.radius > grown.radius)) {
				grown = blast;
			}
		}
		if (grown != null) {
			grown.radius = radius;
			grown.grownAt = now;
			return null;
		}
		Blast blast = new Blast(center, radius, now);
		blasts.add(blast);
		return blast;
	}

	/** Explosions that still grow. */
	int active() {
		return blasts.size();
	}

	void clear() {
		blasts.clear();
		poles.clear();
	}
}
