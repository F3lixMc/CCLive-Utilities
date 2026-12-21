package net.felix.utilities.Other.hud;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Visual world-space center and half-extents of a block or effect target. */
public record BlockBounds(Vec3 center, double halfX, double halfY, double halfZ) {

	/** Half-extent at or above which every axis counts as a full cell. */
	static final double NEARLY_FULL_HALF = 0.45;

	public static BlockBounds fullCell(int x, int y, int z) {
		return new BlockBounds(new Vec3(x + 0.5, y + 0.5, z + 0.5), 0.5, 0.5, 0.5);
	}

	/**
	 * Converts block-local shape bounds into world-space bounds, falling back to the full cell when the shape is
	 * invalid, empty, or nearly full on all three axes.
	 */
	public static BlockBounds fromShapeBounds(int x, int y, int z, AABB bounds) {
		if (bounds == null) {
			return fullCell(x, y, z);
		}
		double halfX = bounds.getXsize() * 0.5;
		double halfY = bounds.getYsize() * 0.5;
		double halfZ = bounds.getZsize() * 0.5;
		if (!isFinitePositive(halfX) || !isFinitePositive(halfY) || !isFinitePositive(halfZ)
				|| !Double.isFinite(bounds.minX) || !Double.isFinite(bounds.minY) || !Double.isFinite(bounds.minZ)) {
			return fullCell(x, y, z);
		}
		if (halfX >= NEARLY_FULL_HALF && halfY >= NEARLY_FULL_HALF && halfZ >= NEARLY_FULL_HALF) {
			return fullCell(x, y, z);
		}
		Vec3 center = new Vec3(
				x + (bounds.minX + bounds.maxX) * 0.5,
				y + (bounds.minY + bounds.maxY) * 0.5,
				z + (bounds.minZ + bounds.maxZ) * 0.5);
		return new BlockBounds(center, halfX, halfY, halfZ);
	}

	/** Larger horizontal half-extent so asymmetric shapes stay enclosed. */
	public double horizontalHalf() {
		return Math.max(halfX, halfZ);
	}

	/** Bottom center of the bounding box. */
	public Vec3 bottomCenter() {
		return center.add(0, -halfY, 0);
	}

	private static boolean isFinitePositive(double value) {
		return Double.isFinite(value) && value > 0;
	}
}
