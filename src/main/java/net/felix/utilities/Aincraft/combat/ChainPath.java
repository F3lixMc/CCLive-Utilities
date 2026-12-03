package net.felix.utilities.Aincraft.combat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Rebuilds the jumps of the cascade from the particles the server draws along the way. */
final class ChainPath {

	/** A straight line keeps its direction (cosine), a jump turns further. */
	private static final double STRAIGHT = 0.95;
	/** The particles are 0.1 blocks apart. */
	private static final double MAX_STEP = 0.13;

	private ChainPath() {
	}

	/** Start and end of every straight line, in the order of the particles. */
	static List<Vec3[]> lines(List<Vec3> points) {
		List<Vec3[]> lines = new ArrayList<>();
		int start = 0;
		for (int i = 1; i <= points.size(); i++) {
			if (i == points.size() || turns(points, start, i)) {
				if (i - 1 > start) {
					lines.add(new Vec3[] {points.get(start), points.get(i - 1)});
				}
				// A corner belongs to both lines, unless the next one starts elsewhere.
				start = i < points.size() && points.get(i).distanceTo(points.get(i - 1)) <= MAX_STEP ? i - 1 : i;
			}
		}
		return lines;
	}

	private static boolean turns(List<Vec3> points, int start, int next) {
		Vec3 step = points.get(next).subtract(points.get(next - 1));
		if (step.length() > MAX_STEP) {
			return true;
		}
		Vec3 way = points.get(next - 1).subtract(points.get(start));
		double lengths = way.length() * step.length();
		// Corners are sent twice, a step without a length has no direction.
		return lengths > 1e-9 && way.dot(step) / lengths < STRAIGHT;
	}
}
