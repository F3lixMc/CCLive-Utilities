package net.felix.utilities.Other.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** World to HUD projection and drawing helpers with sub-pixel coordinates. */
public final class HudGeometry {

	private static final float NEAR_PLANE = 0.1f;
	/** Edge length of the integer rectangle that is scaled to the wanted size. */
	private static final int UNIT = 16;

	private HudGeometry() {
	}

	/** Camera of one frame. */
	public static final class Projector {
		private final Matrix4f matrix;
		private final Quaternionf toView;
		private final Vec3 camera;
		private final float width;
		private final float height;
		/** GUI pixels per block at a distance of one block. */
		private final float blockScale;

		public Projector(Minecraft client) {
			matrix = client.gameRenderer.mainCamera().getViewRotationProjectionMatrix(new Matrix4f());
			toView = new Quaternionf(client.gameRenderer.mainCamera().rotation()).conjugate();
			camera = client.gameRenderer.mainCamera().position();
			width = client.getWindow().getGuiScaledWidth();
			height = client.getWindow().getGuiScaledHeight();
			blockScale = height / 2 * matrix.getRow(1, new Vector4f()).length();
		}

		/** GUI coordinates of a world position, or null if it is behind the camera. */
		public Vector2f project(Vec3 world) {
			Vector4f clip = clip(world);
			return clip.w < NEAR_PLANE ? null
					: new Vector2f((clip.x / clip.w + 1) / 2 * width, (1 - clip.y / clip.w) / 2 * height);
		}

		/** GUI pixels per block at this distance, at most as if it were one block away. */
		public float pixelsPerBlock(Vec3 world) {
			return blockScale / Math.max(1, clip(world).w);
		}

		/**
		 * Like {@link #project}, but a position outside the view ends up just outside the screen edge,
		 * in the direction the player would have to turn to see it.
		 */
		public Vector2f projectToEdge(Vec3 world, float margin) {
			Vector2f point = project(world);
			float halfWidth = width / 2 + margin;
			float halfHeight = height / 2 + margin;
			if (point != null && Math.abs(point.x - width / 2) <= halfWidth
					&& Math.abs(point.y - height / 2) <= halfHeight) {
				return point;
			}
			Vector3f view = toView.transform(world.subtract(camera).toVector3f());
			return edgePoint(view.x, -view.y, halfWidth, halfHeight).add(width / 2, height / 2);
		}

		private Vector4f clip(Vec3 world) {
			return matrix.transform(new Vector4f(world.subtract(camera).toVector3f(), 1));
		}
	}

	/** Point on the border of a centered rectangle in this direction, straight down without a direction. */
	static Vector2f edgePoint(float x, float y, float halfWidth, float halfHeight) {
		if (Math.abs(x) < 1e-4f && Math.abs(y) < 1e-4f) {
			return new Vector2f(0, halfHeight);
		}
		float scale = Math.min(halfWidth / Math.max(Math.abs(x), 1e-6f), halfHeight / Math.max(Math.abs(y), 1e-6f));
		return new Vector2f(x * scale, y * scale);
	}

	/** Filled rectangle around its center. */
	public static void rectangle(GuiGraphicsExtractor context, float x, float y, float width, float height,
			float angle, int color) {
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate(angle);
		pose.scale(width / UNIT, height / UNIT);
		context.fill(-UNIT / 2, -UNIT / 2, UNIT / 2, UNIT / 2, color);
		pose.popMatrix();
	}

	/** Fast start and slow end, t is limited to 0 to 1. */
	public static float easeOut(float t) {
		float rest = 1 - Math.max(0, Math.min(1, t));
		return 1 - rest * rest * rest;
	}

	/** Centered on the point. */
	public static void text(GuiGraphicsExtractor context, String text, float x, float y, float scale, int color) {
		Font font = Minecraft.getInstance().font;
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		pose.translate(-font.width(text) / 2f, -4);
		context.text(font, text, 0, 0, color, true);
		pose.popMatrix();
	}

	/** Point of a curve, the bend is the sideways share of the way. */
	public static Vector2f curve(Vector2f start, Vector2f target, float bend, float t) {
		Vector2f path = new Vector2f(target).sub(start);
		Vector2f control = new Vector2f(start).lerp(target, 0.4f).add(-path.y * bend, path.x * bend);
		return new Vector2f(start).lerp(control, t).lerp(new Vector2f(control).lerp(target, t), t);
	}

	/** Color between two colors, share from 0 to 1. */
	public static int mix(int from, int to, float share) {
		int result = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			result |= Math.round(Mth.lerp(share, from >> shift & 0xFF, to >> shift & 0xFF)) << shift;
		}
		return result;
	}

	/** Replaces the alpha of a color, alpha from 0 to 1. */
	public static int alpha(int rgb, float alpha) {
		int value = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
		return value << 24 | rgb & 0xFFFFFF;
	}
}
