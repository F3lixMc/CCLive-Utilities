package net.felix.utilities.Aincraft.shreds;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.DragOverlay.dock.OverlayDockLayout;
import net.felix.utilities.DragOverlay.dock.OverlayDockStore;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockIds;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockRect;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture;
import net.felix.utilities.DragOverlay.keybind.ModHotkeyGate;
import net.felix.utilities.Other.hud.BossBarHudValueDecoder;
import net.felix.utilities.Other.hud.HudOverlayVisibility;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Other.hud.SessionRateUtility;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.keybinding.KeyCategories;
import net.felix.utilities.Overall.crafting.CraftTracker;
import net.felix.utilities.Overall.eventsound.chat.EventSoundMatcher;
import net.felix.utilities.Overall.itemviewer.data.ItemCatalog;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.data.LocationData;
import net.felix.utilities.Town.equipment.EquipmentDisplayUtility;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Parchment shreds ("Pergamentfetzen") farmed on the Aincraft floors. A dismantled blueprint returns a third
 * of its shop price, so the overlay counts that many shreds for every blueprint drop in chat. This is an estimate:
 * favorites are not dismantled and the server rounds slightly differently. The statistics therefore only count the
 * shreds really received according to chat, everywhere and even with the overlay off.
 */
public final class ShredTracker {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/shreds");
	private static final String TITLE = "Fetzen Tracker";
	/** A dismantled blueprint returns its shop price divided by this. */
	private static final int DISMANTLE_DIVISOR = 3;
	private static final Pattern QUANTITY = Pattern.compile("\\+\\s*(\\d{1,4})x\\s+");
	private static final Pattern RECEIVED = Pattern.compile(
			"^(?:\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*)?\\[Legend]\\s*Du erhältst ([\\d.,]{1,20}) Pergamentfetzen");
	private static final Pattern FLOOR = Pattern.compile("floor_(\\d{1,4})");

	private static final int MIN_WIDTH = 120;
	private static final int LINE_HEIGHT = 12;
	private static final int PADDING = 5;
	private static final int LINE_COUNT = 5;
	private static final int DEFAULT_X = 734;
	private static final int DEFAULT_Y = 210;

	private static KeyMapping resetKey;
	/** Dimension id of the current floor, null outside the floors. */
	private static String sessionDimension;
	private static long sessionStartMs;
	private static long sessionShreds;
	private static long sessionBlueprints;
	private static double shredsPerMinute;
	private static long rateUpdatedMs;
	private static long rateShreds;

	private ShredTracker() {
	}

	// ------------------------------------------------------------------ parsing (pure)

	/** Blueprint drop of one chat line. */
	record Drop(String name, int count) {
	}

	/** The drop of an official chat line, or null. */
	static Drop drop(String rawLine) {
		String line = EventSoundMatcher.normalize(rawLine);
		int count = 1;
		Matcher quantity = QUANTITY.matcher(line);
		if (quantity.find()) {
			count = Integer.parseInt(quantity.group(1));
			line = quantity.replaceFirst("+ 1x ");
		}
		String name = EventSoundMatcher.blueprintName(line);
		return name == null || count <= 0 ? null : new Drop(name, count);
	}

	/** Shreds received according to an official chat line, 0 if it is another line. */
	static long received(String rawLine) {
		Matcher matcher = RECEIVED.matcher(EventSoundMatcher.normalize(rawLine));
		if (!matcher.find()) {
			return 0L;
		}
		String digits = matcher.group(1).replaceAll("[.,]", "");
		return digits.matches("\\d{1,15}") ? Long.parseLong(digits) : 0L;
	}

	/** Shreds for dismantling a blueprint with this shop price, 0 if the price is unknown. */
	static long dismantleValue(Object shopAmount) {
		String digits = String.valueOf(shopAmount).replaceAll("[.,]", "");
		return digits.matches("\\d{1,15}") ? Long.parseLong(digits) / DISMANTLE_DIVISOR : 0L;
	}

	/** Shreds per blueprint; two blueprints may share a name, then the one of the current floor is used. */
	static long shredsFor(List<ItemData> items, String name, int floor) {
		long value = 0L;
		for (ItemData item : items) {
			if (!name.equals(item.name) || item.blueprint_shop == null || item.blueprint_shop.price == null
					|| item.blueprint_shop.price.paper_shreds == null) {
				continue;
			}
			long shreds = dismantleValue(item.blueprint_shop.price.paper_shreds.amount);
			if (item.foundAt != null) {
				for (LocationData location : item.foundAt) {
					if (("Ebene " + floor).equals(location.floor)) {
						return shreds;
					}
				}
			}
			if (value == 0L) {
				value = shreds;
			}
		}
		return value;
	}

	/** Floor number of a dimension path, -1 if there is none. */
	static int floorNumber(String dimensionPath) {
		Matcher matcher = FLOOR.matcher(dimensionPath);
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
	}

	static double perMinute(long shreds, long elapsedMs) {
		return elapsedMs <= 0L ? 0.0 : shreds * 60_000.0 / elapsedMs;
	}

	public static long getSessionShreds() {
		return sessionShreds;
	}

	public static long getSessionBlueprints() {
		return sessionBlueprints;
	}

	public static long getSessionStartMs() {
		return sessionStartMs;
	}

	public static double getShredsPerMinute() {
		return shredsPerMinute;
	}

	public static boolean isInFloorSession() {
		return sessionDimension != null;
	}

	// ------------------------------------------------------------------ live tracking (client thread)

	public static void initialize() {
		resetKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.cclive-utilities.shred-tracker-reset",
				InputConstants.Type.KEYBOARD,
				InputConstants.UNKNOWN.getValue(),
				KeyCategories.of("cclive-utilities", "overall")));
		ClientTickEvents.END_CLIENT_TICK.register(ShredTracker::onClientTick);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("cclive-utilities", "shred_tracker"),
				ShredTracker::onHudRender);
	}

	public static void handleIncomingMessage(Component message, boolean overlay) {
		Minecraft client = Minecraft.getInstance();
		// handleSystemChat runs twice per packet; only the client thread pass counts (see CraftTracker).
		if (overlay || message == null || !client.isSameThread() || client.level == null
				|| !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return;
		}
		// One packet may hold several lines (e.g. the rewards of a combo chest).
		String[] lines = message.getString().split("\n");
		for (String line : lines) {
			long received = received(line);
			if (received > 0L) {
				CraftTracker.addPaperShreds(received);
			}
		}
		if (BossBarHudValueDecoder.isFloorDimension() && !isShopOpen(client)) {
			countDrops(client, lines);
		}
	}

	private static void countDrops(Minecraft client, String[] lines) {
		updateSession(client);
		int floor = floorNumber(client.level.dimension().identifier().getPath());
		for (String line : lines) {
			Drop drop = drop(line);
			if (drop == null) {
				continue;
			}
			long shreds = shredsFor(ItemCatalog.allItems, drop.name(), floor) * drop.count();
			if (shreds == 0L) {
				LOGGER.warn("No shred price for blueprint '{}'", drop.name());
				continue;
			}
			sessionShreds += shreds;
			sessionBlueprints += drop.count();
		}
	}

	/** A bought blueprint is announced like a drop but was not farmed. */
	private static boolean isShopOpen(Minecraft client) {
		Screen screen = client.gui.screen();
		if (screen == null) {
			return false;
		}
		String title = EventSoundMatcher.normalize(screen.getTitle().getString());
		return title.contains("Blueprint Store") || (title.contains("Bauplan") && title.contains("Shop"));
	}

	private static void onClientTick(Minecraft client) {
		updateSession(client);
		if (DetailKeybindCapture.blocksModHotkeys()) {
			ModHotkeyGate.discard(resetKey);
		} else if (resetKey.consumeClick()) {
			resetSession();
		}
	}

	private static void updateSession(Minecraft client) {
		String dimension = client.player != null && client.level != null
				&& BossBarHudValueDecoder.isFloorDimension()
				? client.level.dimension().identifier().toString() : null;
		if (!Objects.equals(dimension, sessionDimension)) {
			sessionDimension = dimension;
			resetSession();
		}
	}

	private static void resetSession() {
		sessionStartMs = System.currentTimeMillis();
		sessionShreds = 0L;
		sessionBlueprints = 0L;
		shredsPerMinute = 0.0;
		rateUpdatedMs = 0L;
		rateShreds = 0L;
	}

	/** Same pace as the coin and kill tracker: once per second or when the amount changes. */
	private static void updateRate(long elapsedMs) {
		if (SessionRateUtility.shouldRecalculate(rateUpdatedMs, sessionShreds != rateShreds)) {
			rateUpdatedMs = System.currentTimeMillis();
			rateShreds = sessionShreds;
			shredsPerMinute = perMinute(sessionShreds, elapsedMs);
		}
	}

	// ------------------------------------------------------------------ overlay

	private static CCLiveUtilitiesConfig config() {
		return CCLiveUtilitiesConfig.HANDLER.instance();
	}

	private static List<String> lines() {
		long elapsed = sessionDimension == null ? 0L : System.currentTimeMillis() - sessionStartMs;
		RateDisplayUnit unit = RateDisplayUnit.orDefault(config().shredTrackerRateUnit);
		updateRate(elapsed);
		long rate = Math.round(unit.fromPerMinute(shredsPerMinute));
		return List.of(
				String.format(Locale.GERMANY, "Fetzen: %,d", sessionShreds),
				String.format(Locale.GERMANY, "Baupläne: %,d", sessionBlueprints),
				unit.formatLabeledRate("Fetzen", String.format(Locale.GERMANY, "%,d", rate)),
				String.format(Locale.ROOT, "Zeit: %02d:%02d", elapsed / 60_000L, elapsed / 1_000L % 60L));
	}

	private static int width(Minecraft client, List<String> lines) {
		int text = client.font.width(TITLE);
		for (String line : lines) {
			text = Math.max(text, client.font.width(line));
		}
		return Math.max(MIN_WIDTH, text + PADDING * 2);
	}

	private static int height() {
		return PADDING * 2 + LINE_HEIGHT * LINE_COUNT;
	}

	private static float scale() {
		float scale = config().shredTrackerScale;
		return scale <= 0f ? 1.0f : scale;
	}

	/** The config stores the distance to the right screen edge; the overlay grows toward the screen center. */
	private static int left(Minecraft client, int width) {
		int screenWidth = client.getWindow().getGuiScaledWidth();
		int base = screenWidth - MIN_WIDTH - config().shredTrackerX;
		return base < screenWidth / 2 ? base : screenWidth - width - config().shredTrackerX;
	}

	public static void contributeLayout(Minecraft client) {
		if (client != null) {
			onHudRender(null, client.getDeltaTracker());
		}
	}

	public static void onHudRender(GuiGraphicsExtractor graphics, DeltaTracker tickCounter) {
		Minecraft client = Minecraft.getInstance();
		if (!CCLiveUtilitiesConfig.isModRuntimeEnabled() || !config().shredTrackerEnabled
				|| sessionDimension == null || client.player == null || client.gui.hud.isHidden()
				|| !HudOverlayVisibility.shouldRenderWorldHudOverlays()
				|| KeyBindingUtility.isPlayerListKeyPressed()
				|| EquipmentDisplayUtility.isEquipmentOverlayActive()) {
			return;
		}
		List<String> lines = lines();
		int width = width(client, lines);
		OverlayDockRect rect = OverlayDockLayout.placeLive(OverlayDockIds.SHREDS, left(client, width),
				config().shredTrackerY, Math.round(width * scale()), Math.round(height() * scale()));
		if (!OverlayDockLayout.isMeasuring()) {
			draw(graphics, client, lines, width, rect.x(), rect.y());
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Minecraft client, List<String> lines, int width,
			int x, int y) {
		float scale = OverlayDockLayout.effectiveScale(OverlayDockIds.SHREDS, scale());
		Matrix3x2fStack matrices = graphics.pose();
		matrices.pushMatrix();
		matrices.translate(x, y);
		matrices.scale(scale, scale);
		if (config().shredTrackerShowBackground) {
			graphics.fill(0, 0, width, height(), 0x80000000);
		}
		int textY = PADDING;
		graphics.text(client.font, Component.literal(TITLE), PADDING, textY,
				config().shredTrackerHeaderColor.getRGB(), true);
		for (String line : lines) {
			textY += LINE_HEIGHT;
			graphics.text(client.font, Component.literal(line), PADDING, textY,
					config().shredTrackerTextColor.getRGB(), true);
		}
		matrices.popMatrix();
	}

	/** Entry in the F6 overlay editor. */
	public static final class Overlay implements DraggableOverlay {

		@Override
		public String getOverlayName() {
			return TITLE;
		}

		@Override
		public String dockId() {
			return OverlayDockIds.SHREDS;
		}

		@Override
		public int getX() {
			return OverlayDockLayout.x(this);
		}

		@Override
		public int getY() {
			return OverlayDockLayout.y(this);
		}

		@Override
		public int undockedX() {
			Minecraft client = Minecraft.getInstance();
			return left(client, width(client, lines()));
		}

		@Override
		public int undockedY() {
			return config().shredTrackerY;
		}

		@Override
		public int getWidth() {
			return Math.round(width(Minecraft.getInstance(), lines()) * scale());
		}

		@Override
		public int getHeight() {
			return Math.round(height() * scale());
		}

		@Override
		public void setPosition(int x, int y) {
			Minecraft client = Minecraft.getInstance();
			int screenWidth = client.getWindow().getGuiScaledWidth();
			int width = x < screenWidth / 2 ? MIN_WIDTH : width(client, lines());
			config().shredTrackerX = screenWidth - width - x;
			config().shredTrackerY = y;
		}

		@Override
		public void setSize(int width, int height) {
			float scaleX = (float) width / width(Minecraft.getInstance(), lines());
			float scaleY = (float) height / height();
			config().shredTrackerScale = Math.max(0.1f, Math.min(5.0f, (scaleX + scaleY) / 2.0f));
		}

		@Override
		public void renderInEditMode(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			Minecraft client = Minecraft.getInstance();
			graphics.outline(getX(), getY(), OverlayDockLayout.shownWidth(this), OverlayDockLayout.shownHeight(this),
					0xFFFF0000);
			List<String> lines = lines();
			draw(graphics, client, lines, width(client, lines), getX(), getY());
		}

		@Override
		public void savePosition() {
			CCLiveUtilitiesConfig.HANDLER.save();
		}

		@Override
		public boolean isEnabled() {
			return CCLiveUtilitiesConfig.isModRuntimeEnabled() && isConfigEnabled()
					&& BossBarHudValueDecoder.isFloorDimension();
		}

		@Override
		public boolean isConfigEnabled() {
			return config().shredTrackerEnabled;
		}

		@Override
		public Component getTooltip() {
			return Component.literal("Fetzen Tracker - Pergamentfetzen der gefundenen Baupläne (1/3 des Shop-Preises)");
		}

		@Override
		public void resetToDefault() {
			OverlayDockStore.removeLinksInvolving(dockId());
			config().shredTrackerX = DEFAULT_X;
			config().shredTrackerY = DEFAULT_Y;
			config().shredTrackerScale = 1.0f;
		}

		@Override
		public void resetSizeToDefault() {
			config().shredTrackerScale = 1.0f;
		}
	}
}
