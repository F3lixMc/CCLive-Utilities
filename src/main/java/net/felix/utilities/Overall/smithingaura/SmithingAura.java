package net.felix.utilities.Overall.smithingaura;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Decorates slots and items according to their smithing state: in every container, in the hotbar, on the
 * cursor and as an aura around items held in the hand by any player.
 */
public final class SmithingAura {
	/** Implemented by ItemStackRenderState, so the submit call still knows the state of the stack. */
	public interface StateHolder {
		void cclive$setSmithingState(ItemSmithingState state);
	}

	private record Entry(ItemSmithingState state, int x, int y, int seed) {
	}

	private enum Layer {
		PLATE, BACK, CONTOUR, FRONT
	}

	/** Like RenderPipelines.GUI, but the colors add up to a glow. */
	private static final RenderPipeline ADDITIVE_GUI = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("cclive-utilities", "pipeline/smithing_aura"))
			.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
			.build();

	/** Largest distance of an effect from the center of its slot. */
	static final int REACH = 14;
	private static final int MAX_SURFACE_POINTS = 20;

	private static List<Entry> hotbarEntries = new ArrayList<>();

	private SmithingAura() {
	}

	public static boolean isEnabled() {
		return CCLiveUtilitiesConfig.HANDLER.instance().smithingAuraEnabled && ServerConnectionGate.areFeaturesAllowed();
	}

	// ---- GUI ----

	/** Drawn before all items of the container, so no aura covers a neighboring item. */
	public static void drawSlotsBack(GuiGraphicsExtractor graphics, Iterable<Slot> slots) {
		List<Entry> entries = collect(slots);
		add(graphics, entries, Layer.PLATE);
		add(graphics, entries, Layer.BACK);
		add(graphics, entries, Layer.CONTOUR);
	}

	public static void drawSlotsFront(GuiGraphicsExtractor graphics, Iterable<Slot> slots) {
		add(graphics, collect(slots), Layer.FRONT);
	}

	private static List<Entry> collect(Iterable<Slot> slots) {
		List<Entry> entries = new ArrayList<>();
		if (!isEnabled()) {
			return entries;
		}
		for (Slot slot : slots) {
			ItemSmithingState state = slot.isActive() ? ItemSmithingState.of(slot.getItem()) : null;
			if (state != null) {
				entries.add(new Entry(state, slot.x + 8, slot.y + 8, slot.index));
			}
		}
		return entries;
	}

	/** Called for every hotbar slot (1 to 9, offhand 10). The first call draws the background of all nine slots. */
	public static void drawHotbarSlotBack(GuiGraphicsExtractor graphics, int x, int y, Player player, ItemStack stack, int number) {
		if (number == 1) {
			hotbarEntries = new ArrayList<>();
		}
		if (!isEnabled()) {
			return;
		}
		List<Entry> entries = new ArrayList<>();
		if (number == 1) {
			for (int i = 0; i < 9; i++) {
				addHotbarEntry(entries, player.getInventory().getItem(i), x + i * 20, y, i);
			}
		} else if (number > 9) {
			addHotbarEntry(entries, stack, x, y, number);
		}
		hotbarEntries.addAll(entries);
		add(graphics, entries, Layer.PLATE);
		add(graphics, entries, Layer.BACK);
		add(graphics, entries, Layer.CONTOUR);
	}

	private static void addHotbarEntry(List<Entry> entries, ItemStack stack, int x, int y, int seed) {
		ItemSmithingState state = ItemSmithingState.of(stack);
		if (state != null) {
			entries.add(new Entry(state, x + 8, y + 8, seed + 100));
		}
	}

	public static void drawHotbarFront(GuiGraphicsExtractor graphics) {
		add(graphics, hotbarEntries, Layer.FRONT);
		hotbarEntries = new ArrayList<>();
	}

	public static void drawCarried(GuiGraphicsExtractor graphics, ItemStack stack, int mouseX, int mouseY, boolean front) {
		ItemSmithingState state = isEnabled() ? ItemSmithingState.of(stack) : null;
		if (state == null) {
			return;
		}
		if (!front) {
			// Own stratum, so the aura lies above the items of the slots below the cursor.
			graphics.nextStratum();
		}
		List<Entry> entries = List.of(new Entry(state, mouseX, mouseY, 200));
		add(graphics, entries, front ? Layer.FRONT : Layer.CONTOUR);
	}

	/** One element per layer. Single quads would pile up one GUI layer per overlap. */
	private static void add(GuiGraphicsExtractor graphics, List<Entry> entries, Layer layer) {
		if (entries.isEmpty()) {
			return;
		}
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		float auraIntensity = Math.clamp(config.smithingAuraIntensity / 100f, 0, 1);
		float slotIntensity = Math.clamp(config.smithingSlotIntensity / 100f, 0, 1);
		// Nothing to draw at zero intensity; an element with no vertices would be an invalid mesh.
		boolean usesAura = layer == Layer.BACK || layer == Layer.CONTOUR;
		boolean usesSlot = layer == Layer.PLATE || layer == Layer.BACK || layer == Layer.FRONT;
		if ((!usesAura || auraIntensity <= 0) && (!usesSlot || slotIntensity <= 0)) {
			return;
		}
		int x1 = Integer.MAX_VALUE;
		int y1 = Integer.MAX_VALUE;
		int x2 = Integer.MIN_VALUE;
		int y2 = Integer.MIN_VALUE;
		for (Entry entry : entries) {
			x1 = Math.min(x1, entry.x - REACH);
			y1 = Math.min(y1, entry.y - REACH);
			x2 = Math.max(x2, entry.x + REACH);
			y2 = Math.max(y2, entry.y + REACH);
		}
		Matrix3x2f pose = new Matrix3x2f(graphics.pose());
		ScreenRectangle bounds = new ScreenRectangle(x1, y1, x2 - x1, y2 - y1).transformMaxBounds(pose);
		graphics.guiRenderState.addGuiElement(new Element(List.copyOf(entries), layer, pose, bounds, seconds(),
				auraIntensity, slotIntensity, new HashMap<>()));
	}

	/**
	 * {@code atlasItems}: last known places in the item atlas. LabyMod draws some frames again from the elements of an
	 * earlier one, without handing in the items again. Intensities are captured with the frame, so a replay keeps them.
	 */
	private record Element(List<Entry> entries, Layer layer, Matrix3x2f pose, ScreenRectangle bounds, float time,
			float auraIntensity, float slotIntensity, Map<Entry, ItemContour.AtlasItem> atlasItems)
			implements GuiElementRenderState {

		@Override
		public void buildVertices(VertexConsumer consumer) {
			if (layer == Layer.CONTOUR) {
				buildContour(consumer);
				return;
			}
			int[] triangles = {0};
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> {
				triangles[0]++;
				// The GUI pipelines draw quads, so a triangle repeats its last corner.
				consumer.addVertexWith2DPose(pose, x1, y1).setColor(c1);
				consumer.addVertexWith2DPose(pose, x2, y2).setColor(c2);
				consumer.addVertexWith2DPose(pose, x3, y3).setColor(c3);
				consumer.addVertexWith2DPose(pose, x3, y3).setColor(c3);
			};
			boolean rainbow = CCLiveUtilitiesConfig.HANDLER.instance().sternengeschmiedetRainbow;
			for (Entry entry : entries) {
				AuraPainter painter = new AuraPainter(sink, entry.state, entry.state.color(), rainbow, time,
						entry.seed, entry.x, entry.y, auraIntensity, slotIntensity);
				switch (layer) {
					case PLATE -> painter.slotPlate();
					case BACK -> painter.auraBack(0.8f);
					case FRONT -> painter.auraFront(0.9f);
					default -> {
					}
				}
			}
			if (triangles[0] == 0) {
				// At 0 % a layer can be empty. An empty mesh is not allowed, so add an invisible quad.
				for (int i = 0; i < 4; i++) {
					consumer.addVertexWith2DPose(pose, 0, 0).setColor(0);
				}
			}
		}

		private void buildContour(VertexConsumer consumer) {
			if (anyAtlasSlot() == null) {
				// Items not in the atlas (oversized models). An empty mesh is not allowed, so add an invisible quad.
				for (int i = 0; i < 4; i++) {
					consumer.addVertexWith2DPose(pose, 0, 0).setColor(0);
				}
				return;
			}
			boolean rainbow = CCLiveUtilitiesConfig.HANDLER.instance().sternengeschmiedetRainbow;
			for (Entry entry : entries) {
				ItemContour.AtlasItem item = atlasItem(entry);
				if (item != null) {
					AuraPainter painter = new AuraPainter(null, entry.state, entry.state.color(), rainbow, time, entry.seed,
							0, 0, auraIntensity, slotIntensity);
					ItemContour.drawGui(consumer, item, entry.x - 8, entry.y - 8, entry.state == ItemSmithingState.STAR,
							painter.contourPulse() * auraIntensity, painter::contourColor);
				}
			}
		}

		private ItemContour.AtlasItem atlasItem(Entry entry) {
			ItemContour.AtlasItem item = ItemContour.atlasItem(pose, entry.x - 8, entry.y - 8);
			if (item == null) {
				return atlasItems.get(entry);
			}
			atlasItems.put(entry, item);
			return item;
		}

		private GuiItemAtlas.SlotView anyAtlasSlot() {
			for (Entry entry : entries) {
				ItemContour.AtlasItem item = atlasItem(entry);
				if (item != null) {
					return item.slot();
				}
			}
			return null;
		}

		// Pipeline and texture are asked for after the item atlas of the frame is prepared.
		@Override
		public RenderPipeline pipeline() {
			return switch (layer) {
				case PLATE -> RenderPipelines.GUI;
				case CONTOUR -> anyAtlasSlot() == null ? ADDITIVE_GUI : ItemContour.GUI_PIPELINE;
				default -> ADDITIVE_GUI;
			};
		}

		@Override
		public TextureSetup textureSetup() {
			GuiItemAtlas.SlotView slot = layer == Layer.CONTOUR ? anyAtlasSlot() : null;
			return slot == null ? TextureSetup.noTexture() : ItemContour.atlasTexture(slot);
		}

		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}

	public static void beginGuiFrame() {
		ItemContour.beginFrame();
	}

	public static void recordAtlasSlot(GuiItemRenderState item, GuiItemAtlas.SlotView slot) {
		ItemContour.recordAtlasSlot(item, slot);
	}

	// ---- Item in the hand ----

	/** Items in the hand and items worn on the head. */
	public static boolean hasWorldAura(ItemDisplayContext context) {
		return context.firstPerson() || context == ItemDisplayContext.HEAD || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
				|| context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
	}

	public static void onItemResolved(ItemStackRenderState renderState, ItemStack stack, ItemDisplayContext context,
			ItemOwner owner) {
		if (!hasWorldAura(context)) {
			return;
		}
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		boolean wanted = context == ItemDisplayContext.HEAD ? config.smithingAuraArmorEnabled : config.smithingAuraHandEnabled;
		if (!wanted || !isEnabled()) {
			return;
		}
		Player self = Minecraft.getInstance().player;
		boolean own = self != null && owner != null && owner.asLivingEntity() == self;
		if (!own && !config.smithingAuraOthersEnabled) {
			return;
		}
		ItemSmithingState state = ItemSmithingState.of(stack);
		if (state != null) {
			((StateHolder) renderState).cclive$setSmithingState(state);
		}
	}

	public static void submitHeld(ItemStackRenderState renderState, ItemSmithingState state, ItemDisplayContext context,
			PoseStack poseStack, SubmitNodeCollector collector) {
		Matrix4f pose = new Matrix4f(poseStack.last().pose());
		List<Vector3f> extents = new ArrayList<>();
		renderState.visitExtents(point -> extents.add(pose.transformPosition(new Vector3f(point))));
		if (extents.isEmpty()) {
			return;
		}
		Vector3f min = new Vector3f(extents.getFirst());
		Vector3f max = new Vector3f(min);
		for (Vector3f point : extents) {
			min.min(point);
			max.max(point);
		}
		Vector3f center = new Vector3f(min).add(max).mul(0.5f);
		float radius = 0;
		for (Vector3f point : extents) {
			radius = Math.max(radius, point.distance(center));
		}
		if (!(radius > 0)) {
			return;
		}
		List<Vector3f> surface = new ArrayList<>();
		int step = Math.max(1, (extents.size() + MAX_SURFACE_POINTS - 1) / MAX_SURFACE_POINTS);
		for (int i = 0; i < extents.size(); i += step) {
			surface.add(extents.get(i));
		}

		View view = View.current();
		if (view.isTooFar(center)) {
			return;
		}
		boolean star = state == ItemSmithingState.STAR;
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		boolean rainbow = config.sternengeschmiedetRainbow;
		float auraIntensity = Math.clamp(config.smithingAuraIntensity / 100f, 0, 1);
		float slotIntensity = Math.clamp(config.smithingSlotIntensity / 100f, 0, 1);
		if (auraIntensity <= 0) {
			return;
		}
		AuraPainter contour = new AuraPainter(null, state, state.color(), rainbow, seconds(), 300, 0, 0,
				auraIntensity, slotIntensity);
		boolean outlined = ItemContour.submitHeld(renderState, poseStack, collector, star, radius, view,
				contour.contourPulse() * (context.firstPerson() ? 0.6f : 1) * auraIntensity, contour::contourColor);
		WorldParticles particles = new WorldParticles(state, state.color(), rainbow, seconds(), context.firstPerson(),
				outlined, radius / 10, surface, view, 300, HELD_BOLTS, auraIntensity, slotIntensity);
		collector.submitCustomGeometry(poseStack, ItemContour.particles(), (ignored, consumer) -> particles.draw(consumer));
	}

	/** Called for every texture layer of a worn armor piece. */
	public static <S> void submitArmor(Identifier texture, Model<? super S> model, S modelState, ItemStack stack,
			PoseStack poseStack, SubmitNodeCollector collector) {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		if (!config.smithingAuraArmorEnabled || !isEnabled()) {
			return;
		}
		float auraIntensity = Math.clamp(config.smithingAuraIntensity / 100f, 0, 1);
		float slotIntensity = Math.clamp(config.smithingSlotIntensity / 100f, 0, 1);
		if (auraIntensity <= 0) {
			return;
		}
		Player self = Minecraft.getInstance().player;
		boolean own = self != null && modelState instanceof AvatarRenderState avatar && avatar.id == self.getId();
		if (!own && !CCLiveUtilitiesConfig.HANDLER.instance().smithingAuraOthersEnabled) {
			return;
		}
		ItemSmithingState state = ItemSmithingState.of(stack);
		if (state == null) {
			return;
		}
		View view = View.current();
		if (view.isTooFar(poseStack.last().pose().getTranslation(new Vector3f()))) {
			return;
		}
		// The model is posed again before it is drawn, so posing it here changes nothing.
		model.setupAnim(modelState);
		List<ItemContour.Corners> quads = new ArrayList<>();
		List<Vector3f> points = new ArrayList<>();
		model.root().visit(poseStack, (pose, path, index, cube) -> {
			for (ModelPart.Polygon polygon : cube.polygons) {
				ModelPart.Vertex[] vertices = polygon.vertices();
				if (vertices.length != 4) {
					continue;
				}
				Vector3f[] positions = new Vector3f[4];
				float[] us = new float[4];
				float[] vs = new float[4];
				for (int v = 0; v < 4; v++) {
					ModelPart.Vertex vertex = vertices[v];
					positions[v] = pose.pose().transformPosition(new Vector3f(vertex.worldX(), vertex.worldY(), vertex.worldZ()));
					us[v] = vertex.u();
					vs[v] = vertex.v();
					points.add(positions[v]);
				}
				quads.add(new ItemContour.Corners(positions, us, vs));
			}
		});
		if (quads.isEmpty()) {
			return;
		}
		// Size of one block, so the outline fits small entities and the GUI preview as well.
		float block = poseStack.last().pose().transformDirection(new Vector3f(0, 1, 0)).length();
		boolean rainbow = config.sternengeschmiedetRainbow;
		int seed = 400 + quads.size() * 7 + texture.hashCode() % 97;
		AuraPainter contour = new AuraPainter(null, state, state.color(), rainbow, seconds(), 300, 0, 0,
				auraIntensity, slotIntensity);
		ItemContour.submitQuads(texture, quads, poseStack, collector, state == ItemSmithingState.STAR, block * 0.35f,
				block * 0.35f, view, contour.contourPulse() * auraIntensity, contour::contourColor);
		List<Vector3f> surface = new ArrayList<>();
		int step = Math.max(1, (points.size() + MAX_ARMOR_POINTS - 1) / MAX_ARMOR_POINTS);
		for (int i = 0; i < points.size(); i += step) {
			surface.add(points.get(i));
		}
		WorldParticles particles = new WorldParticles(state, state.color(), rainbow, seconds(), false, true, block * 0.04f,
				surface, view, seed, ARMOR_BOLTS, auraIntensity, slotIntensity);
		collector.submitCustomGeometry(poseStack, ItemContour.particles(), (ignored, consumer) -> particles.draw(consumer));
	}

	/** Directions of the camera in the coordinates of the submitted geometry. */
	record View(Vector3f right, Vector3f up, Vector3f toCamera, boolean preview) {
		/** While submitting, the model view matrix holds the view rotation (level, hand) or nothing (GUI preview). */
		static View current() {
			Matrix4f view = new Matrix4f(RenderSystem.getModelViewStack());
			boolean preview = RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC;
			Vector3f up = new Vector3f(view.m01(), view.m11(), view.m21()).normalize();
			return new View(new Vector3f(view.m00(), view.m10(), view.m20()).normalize(), preview ? up.negate() : up,
					new Vector3f(view.m02(), view.m12(), view.m22()).normalize(), preview);
		}

		boolean isTooFar(Vector3f position) {
			return !preview && position.length() > MAX_DISTANCE;
		}
	}

	/** Blocks from the camera beyond which the aura is not drawn. */
	private static final int MAX_DISTANCE = 48;
	private static final int MAX_ARMOR_POINTS = 10;
	private static final int ARMOR_BOLTS = 3;

	/** Number of bolts that can be lit at the same time around an item in the hand. */
	private static final int HELD_BOLTS = 7;

	private record WorldParticles(ItemSmithingState state, int color, boolean rainbow, float time, boolean firstPerson,
			boolean outlined, float scale, List<Vector3f> surface, View view, int seed, int bolts, float auraIntensity,
			float slotIntensity) {

		void draw(VertexConsumer consumer) {
			for (int i = 0; i < surface.size(); i++) {
				AuraPainter painter = painter(consumer, surface.get(i), firstPerson ? scale * 0.6f : scale);
				if (!outlined) {
					painter.surfaceGlow(3.5f, i, 0.3f);
				}
				painter.contourParticle(i, 0.9f);
			}
			if (state == ItemSmithingState.LIGHTNING && surface.size() > 1) {
				drawBolts(consumer);
			}
		}

		private void drawBolts(VertexConsumer consumer) {
			Vector3f center = new Vector3f();
			for (Vector3f point : surface) {
				center.add(point);
			}
			center.div(surface.size());
			float size = firstPerson ? scale * 0.6f : scale;
			for (int i = 0; i < bolts; i++) {
				// Every bolt strikes at its own rhythm and fades out before it jumps to the next place.
				float cycle = time * (2.2f + 0.35f * i) + i * 0.37f + seed * 0.13f;
				int strike = (int) Math.floor(cycle);
				float age = cycle - strike;
				if (age > 0.55f) {
					continue;
				}
				int variant = strike * 31 + i * 1009 + seed;
				Vector3f from = surface.get((int) (AuraPainter.random(variant, 1) * surface.size()));
				Vector3f offset;
				if (i < bolts / 2) {
					// Along the item, from one point of the outline to another.
					offset = new Vector3f(surface.get((int) (AuraPainter.random(variant, 2) * surface.size()))).sub(from);
				} else {
					// Out of the item into the air.
					offset = new Vector3f(from).sub(center);
					float length = Math.max(0.001f, offset.length());
					offset.mul(scale * (5 + 5 * AuraPainter.random(variant, 3)) / length);
				}
				Vector3f origin = new Vector3f(view.toCamera).mul(view.preview ? 0 : scale).add(from);
				painter(consumer, origin, size).lightningBolt(offset.dot(view.right) / size, -offset.dot(view.up) / size, variant,
						Math.min(1, (0.55f - age) / 0.3f) * auraIntensity);
			}
		}

		private AuraPainter painter(VertexConsumer consumer, Vector3f origin, float scale) {
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> {
				vertex(consumer, origin, scale, x1, y1, c1);
				vertex(consumer, origin, scale, x2, y2, c2);
				vertex(consumer, origin, scale, x3, y3, c3);
				if (view.preview) {
					// The GUI preview may be mirrored, so culling needs both windings.
					vertex(consumer, origin, scale, x3, y3, c3);
					vertex(consumer, origin, scale, x2, y2, c2);
					vertex(consumer, origin, scale, x1, y1, c1);
				}
			};
			return new AuraPainter(sink, state, color, rainbow, time, seed, 0, 0, auraIntensity, slotIntensity);
		}

		private void vertex(VertexConsumer consumer, Vector3f origin, float scale, float x, float y, int color) {
			float dx = x * scale;
			float dy = -y * scale;
			consumer.addVertex(origin.x + view.right.x * dx + view.up.x * dy, origin.y + view.right.y * dx + view.up.y * dy,
					origin.z + view.right.z * dx + view.up.z * dy).setColor(color);
		}
	}

	private static float seconds() {
		return (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f;
	}
}
