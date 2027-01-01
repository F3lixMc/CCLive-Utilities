package net.felix.utilities.Overall.smithingaura;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * Glow along the outline of an item: single-colored copies of the item, shifted in all directions and drawn
 * behind it. Works with every texture and model of the server pack, because the copies use the item itself.
 */
final class ItemContour {
	private static final float TAU = (float) (Math.PI * 2);
	private static final Identifier SHADER = id("core/smithing_contour");

	/** Fills the item with the vertex color, weighted by the alpha of the texture. */
	static final RenderPipeline GUI_PIPELINE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
			.withLocation(id("pipeline/smithing_contour_gui"))
			.withFragmentShader(SHADER)
			.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
			.build();

	private static final DepthStencilState DEPTH_TEST_ONLY =
			new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false);

	private static final RenderPipeline WORLD_PIPELINE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
			.withLocation(id("pipeline/smithing_contour"))
			.withFragmentShader(SHADER)
			.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
			.withDepthStencilState(DEPTH_TEST_ONLY)
			.build();

	/** Dragon rays without writing depth. Invisible parts would otherwise cut holes into whatever is drawn later. */
	private static final RenderType PARTICLES = RenderType.create("cclive_smithing_particles",
			RenderSetup.builder(RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET)
					.withLocation(id("pipeline/smithing_particles"))
					.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
					.withDepthStencilState(DEPTH_TEST_ONLY)
					.build())
					.setOitPipelines(RenderPipelines.OIT_DRAGON_RAYS)
					.createRenderSetup());

	/** Needed for improved transparency, where a blended render type without these pipelines crashes. */
	private static final OitPipelineSet OIT = OitPipelineSet.builder("cclive_smithing_contour",
			RenderPipeline.builder()
					.withBindGroupLayout(BindGroupLayouts.PROJECTION)
					.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
					.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
					.withVertexShader("core/position_tex_color")
					.withFragmentShader(SHADER)
					.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
					.withPrimitiveTopology(PrimitiveTopology.QUADS)
					.withDepthStencilState(DEPTH_TEST_ONLY)
					.withShaderDefine("OIT_ADDITIVE"))
			.build();

	private static final Map<Identifier, RenderType> WORLD_TYPES = new HashMap<>();

	private record Position(int x, int y) {
	}

	/** An item of the current frame with its actual pose and its place in the item atlas. */
	record AtlasItem(Matrix3x2f pose, GuiItemAtlas.SlotView slot) {
	}

	private static final Map<Position, List<AtlasItem>> ATLAS_ITEMS = new HashMap<>();

	/** Radius in slot pixels and alpha of one copy. */
	private record Ring(float radius, float alpha, int copies) {
	}

	private static final Ring[] NORMAL_RINGS = {new Ring(0.7f, 0.3f, 8), new Ring(1.4f, 0.12f, 12), new Ring(2.3f, 0.06f, 12)};
	private static final Ring[] STAR_RINGS = {new Ring(0.8f, 0.45f, 8), new Ring(1.6f, 0.2f, 12), new Ring(2.6f, 0.11f, 12),
			new Ring(3.6f, 0.06f, 12)};

	interface DirectionColor {
		/** RGB for a direction between 0 and 1 around the item. */
		int at(float direction);
	}

	private ItemContour() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("cclive-utilities", path);
	}

	static RenderType particles() {
		return PARTICLES;
	}

	// ---- GUI ----

	static void beginFrame() {
		ATLAS_ITEMS.clear();
	}

	static void recordAtlasSlot(GuiItemRenderState item, GuiItemAtlas.SlotView slot) {
		ATLAS_ITEMS.computeIfAbsent(new Position(item.x(), item.y()), key -> new ArrayList<>(1))
				.add(new AtlasItem(item.pose(), slot));
	}

	/**
	 * Item drawn at this place. The hotbar squeezes an item around the point (8, 12) for a moment whenever the
	 * server updates it, so only that point has to match instead of the whole pose.
	 */
	static AtlasItem atlasItem(Matrix3x2f pose, int x, int y) {
		Vector2f expected = pose.transformPosition(new Vector2f(x + 8, y + 12));
		for (AtlasItem item : ATLAS_ITEMS.getOrDefault(new Position(x, y), List.of())) {
			if (item.pose.transformPosition(new Vector2f(x + 8, y + 12)).distance(expected) < 0.1f) {
				return item;
			}
		}
		return null;
	}

	static TextureSetup atlasTexture(GuiItemAtlas.SlotView slot) {
		return TextureSetup.singleTexture(slot.textureView(), com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
				.getRepeat(com.mojang.renderpearl.api.textures.FilterMode.NEAREST));
	}

	static void drawGui(VertexConsumer consumer, AtlasItem item, int x, int y, boolean star, float pulse, DirectionColor color) {
		Matrix3x2f pose = item.pose;
		GuiItemAtlas.SlotView slot = item.slot;
		for (Ring ring : star ? STAR_RINGS : NORMAL_RINGS) {
			for (int i = 0; i < ring.copies; i++) {
				float direction = i / (float) ring.copies;
				// Fixed offsets: a moving copy snaps from pixel to pixel and makes the outline flicker.
				float left = x + (float) Math.cos(direction * TAU) * ring.radius;
				float top = y + (float) Math.sin(direction * TAU) * ring.radius;
				int argb = argb(color.at(direction), ring.alpha * pulse);
				consumer.addVertexWith2DPose(pose, left, top).setUv(slot.u0(), slot.v0()).setColor(argb);
				consumer.addVertexWith2DPose(pose, left, top + 16).setUv(slot.u0(), slot.v1()).setColor(argb);
				consumer.addVertexWith2DPose(pose, left + 16, top + 16).setUv(slot.u1(), slot.v1()).setColor(argb);
				consumer.addVertexWith2DPose(pose, left + 16, top).setUv(slot.u1(), slot.v0()).setColor(argb);
			}
		}
	}

	// ---- Items and armor in the world ----

	/** Corners of a quad in camera-relative coordinates. */
	record Corners(Vector3f[] positions, float[] us, float[] vs) {
	}

	/** False if the model has no quads (shield, trident), so no outline can be drawn. */
	static boolean submitHeld(ItemStackRenderState renderState, PoseStack poseStack, SubmitNodeCollector collector, boolean star,
			float radius, SmithingAura.View view, float pulse, DirectionColor color) {
		Map<Identifier, List<Corners>> byAtlas = new LinkedHashMap<>();
		int count = 0;
		for (int i = 0; i < renderState.activeLayerCount; i++) {
			ItemStackRenderState.LayerRenderState layer = renderState.layers[i];
			if (layer.specialRenderer != null) {
				continue;
			}
			poseStack.pushPose();
			layer.applyTransform(poseStack.last());
			for (BakedQuad quad : layer.quads.all()) {
				Vector3f[] positions = new Vector3f[4];
				float[] us = new float[4];
				float[] vs = new float[4];
				for (int v = 0; v < 4; v++) {
					positions[v] = poseStack.last().pose().transformPosition(new Vector3f(quad.position(v)));
					us[v] = UVPair.unpackU(quad.packedUV(v));
					vs[v] = UVPair.unpackV(quad.packedUV(v));
				}
				byAtlas.computeIfAbsent(quad.materialInfo().sprite().atlasLocation(), key -> new ArrayList<>())
						.add(new Corners(positions, us, vs));
				count++;
			}
			poseStack.popPose();
		}
		byAtlas.forEach((atlas, quads) ->
				submitQuads(atlas, quads, poseStack, collector, star, radius, radius * 0.2f, view, pulse, color));
		return count > 0;
	}

	/** {@code depth}: how far behind the model the outline lies, at least half of the thickness of the model. */
	static void submitQuads(Identifier texture, List<Corners> quads, PoseStack poseStack, SubmitNodeCollector collector,
			boolean star, float radius, float depth, SmithingAura.View view, float pulse, DirectionColor color) {
		Vector3f right = view.right();
		Vector3f up = view.up();
		Vector3f toCamera = view.toCamera();
		// Detailed models get a thinner outline instead of tens of thousands of vertices.
		int rings = quads.size() > 1500 ? 1 : quads.size() > 500 ? 2 : star ? STAR_RINGS.length : NORMAL_RINGS.length;
		collector.submitCustomGeometry(poseStack, worldType(texture), (ignored, consumer) -> {
			for (int r = 0; r < rings; r++) {
				Ring ring = (star ? STAR_RINGS : NORMAL_RINGS)[r];
				for (int i = 0; i < 8; i++) {
					float direction = i / 8f;
					float distance = ring.radius * pulse * radius / 10;
					float dx = (float) Math.cos(direction * TAU) * distance;
					float dy = -(float) Math.sin(direction * TAU) * distance;
					// Far enough back that a shifted copy of a tilted item does not come out in front of it.
					float back = depth + distance * 3;
					int argb = argb(color.at(direction), ring.alpha * 8 / ring.copies);
					for (Corners quad : quads) {
						for (int v = 0; v < 4; v++) {
							Vector3f p = quad.positions[v];
							float x = p.x + right.x * dx + up.x * dy;
							float y = p.y + right.y * dx + up.y * dy;
							float z = p.z + right.z * dx + up.z * dy;
							if (view.preview()) {
								x -= toCamera.x * back;
								y -= toCamera.y * back;
								z -= toCamera.z * back;
							} else {
								// Along the line of sight, so the place on the screen stays the same.
								float scale = 1 + back / Math.max(0.05f, (float) Math.sqrt(x * x + y * y + z * z));
								x *= scale;
								y *= scale;
								z *= scale;
							}
							consumer.addVertex(x, y, z).setUv(quad.us[v], quad.vs[v]).setColor(argb);
						}
					}
				}
			}
		});
	}

	private static RenderType worldType(Identifier atlas) {
		return WORLD_TYPES.computeIfAbsent(atlas, key -> RenderType.create("cclive_smithing_contour",
				RenderSetup.builder(WORLD_PIPELINE).withTexture("Sampler0", key).setOitPipelines(OIT).createRenderSetup()));
	}

	private static int argb(int rgb, float alpha) {
		return Math.round(Math.clamp(alpha, 0f, 1f) * 255) << 24 | rgb & 0xFFFFFF;
	}
}
