package net.felix.utilities.Other.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;

/** Glowing (additive) quads for the HUD, drawn in one batch. Colors are ARGB, the alpha is the brightness. */
public final class HudMesh {

	private static final RenderPipeline ADDITIVE = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("cclive-utilities", "pipeline/hud_mesh"))
			.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
			.withCull(false)
			.build();
	/** Points further outside break the rasterization of thin quads. */
	private static final float MAX_COORDINATE = 8000f;
	private static final int DISC_SEGMENTS = 14;

	private float[] positions = new float[1024];
	private int[] colors = new int[512];
	private int vertices;

	public void quad(Vector2f a, int colorA, Vector2f b, int colorB, Vector2f c, int colorC, Vector2f d, int colorD) {
		if (usable(a) && usable(b) && usable(c) && usable(d)) {
			vertex(a, colorA);
			vertex(b, colorB);
			vertex(c, colorC);
			vertex(d, colorD);
		}
	}

	/** Line that is bright in the middle and fades out to both sides. */
	public void glowLine(Vector2f from, Vector2f to, float fromWidth, float toWidth, int fromColor, int toColor) {
		Vector2f normal = new Vector2f(from.y - to.y, to.x - from.x);
		float length = normal.length();
		if (length < 0.01f) {
			return;
		}
		normal.div(length);
		for (int side = -1; side <= 1; side += 2) {
			quad(from, fromColor, to, toColor,
					new Vector2f(normal).mul(side * toWidth).add(to), toColor & 0xFFFFFF,
					new Vector2f(normal).mul(side * fromWidth).add(from), fromColor & 0xFFFFFF);
		}
	}

	/** Disc that fades out to its edge. */
	public void glow(Vector2f center, float radius, int color) {
		Vector2f last = new Vector2f(center).add(radius, 0);
		for (int i = 1; i <= DISC_SEGMENTS; i++) {
			double angle = Math.PI * 2 * i / DISC_SEGMENTS;
			Vector2f next = new Vector2f(center).add((float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius);
			// The pipeline draws quads, a triangle repeats its last corner.
			quad(center, color, last, color & 0xFFFFFF, next, color & 0xFFFFFF, next, color & 0xFFFFFF);
			last = next;
		}
	}

	/** Tapered rays around a point. */
	public void rays(Vector2f center, int count, float length, float width, float turn, int innerColor, int outerColor) {
		for (int i = 0; i < count; i++) {
			double angle = turn + Math.PI * 2 * i / count;
			Vector2f tip = new Vector2f(center).add((float) Math.cos(angle) * length, (float) Math.sin(angle) * length);
			glowLine(center, tip, width, 0.2f, innerColor, outerColor);
		}
	}

	public void submit(GuiGraphicsExtractor context) {
		if (vertices > 0) {
			ScreenRectangle screen = new ScreenRectangle(0, 0, context.guiWidth(), context.guiHeight());
			context.guiRenderState.addGuiElement(new Element(Arrays.copyOf(positions, vertices * 2),
					Arrays.copyOf(colors, vertices), new Matrix3x2f(context.pose()), screen));
		}
	}

	private static boolean usable(Vector2f point) {
		return Math.abs(point.x) < MAX_COORDINATE && Math.abs(point.y) < MAX_COORDINATE;
	}

	private void vertex(Vector2f point, int color) {
		if (vertices == colors.length) {
			positions = Arrays.copyOf(positions, positions.length * 2);
			colors = Arrays.copyOf(colors, colors.length * 2);
		}
		positions[vertices * 2] = point.x;
		positions[vertices * 2 + 1] = point.y;
		colors[vertices++] = color;
	}

	private record Element(float[] positions, int[] colors, Matrix3x2fc pose, ScreenRectangle bounds)
			implements GuiElementRenderState {

		@Override
		public void buildVertices(VertexConsumer consumer) {
			for (int i = 0; i < colors.length; i++) {
				consumer.addVertexWith2DPose(pose, positions[i * 2], positions[i * 2 + 1]).setColor(colors[i]);
			}
		}

		@Override
		public RenderPipeline pipeline() {
			return ADDITIVE;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}
}
