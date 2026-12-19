package net.felix.utilities.Overall.pricklets;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.felix.CCLiveUtilities;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.DragOverlay.dock.OverlayDockLayout;
import net.felix.utilities.DragOverlay.dock.OverlayDockStore;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockIds;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockRect;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture;
import net.felix.utilities.DragOverlay.keybind.ModHotkeyGate;
import net.felix.utilities.Factory.factorylevel.FactoryLevelTracker;
import net.felix.utilities.Farmworld.farmzone.FarmzoneScoreboard;
import net.felix.utilities.Other.hud.BossBarHudValueDecoder;
import net.felix.utilities.Other.hud.HudOverlayVisibility;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.keybinding.KeyCategories;
import net.felix.utilities.Overall.pricklets.Pricklets.Area;
import net.felix.utilities.Overall.pricklets.Pricklets.Drop;
import net.felix.utilities.Overall.pricklets.Pricklets.Kind;
import net.felix.utilities.Overall.pricklets.Pricklets.Rarity;
import net.felix.utilities.Town.equipment.EquipmentDisplayUtility;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pricklet tracker: counts Pricklets and thorns per rarity in the current session (Aincraft, Fabrik or Farmzone,
 * restarting when the area changes) and keeps all-time counts per name, area and rarity for the statistics.
 */
public final class PrickletTracker {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/pricklets");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "pricklet-stats.json";
	private static final String TITLE = "Pricklet Tracker";

	private static final int MIN_WIDTH = 120;
	private static final int LINE_HEIGHT = 12;
	private static final int PADDING = 5;
	private static final int LINE_COUNT = 5;
	private static final int DEFAULT_X = 734;
	private static final int DEFAULT_Y = 290;

	/** All-time counts: kind -> name -> area label -> counts per rarity. */
	public record Stats(Map<String, Map<String, int[]>> pricklets, Map<String, Map<String, int[]>> thorns) {
		Map<String, Map<String, int[]>> of(Kind kind) {
			return kind == Kind.PRICKLET ? pricklets : thorns;
		}
	}

	private static final Pricklets.ChatReader READER = new Pricklets.ChatReader();
	private static final Map<Kind, int[]> session = new EnumMap<>(Kind.class);
	private static Stats stats = new Stats(new TreeMap<>(), new TreeMap<>());
	private static KeyMapping resetKey;
	private static Area sessionArea;
	/** Time of the first find of the session; the rate starts there, 0 = nothing found yet. */
	private static long firstDropMs;

	private PrickletTracker() {
	}

	public static void initialize() {
		resetSession();
		load();
		resetKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.cclive-utilities.pricklet-tracker-reset",
				InputConstants.Type.KEYBOARD,
				InputConstants.UNKNOWN.getValue(),
				KeyCategories.of("cclive-utilities", "overall")));
		ClientTickEvents.END_CLIENT_TICK.register(PrickletTracker::onClientTick);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("cclive-utilities", "pricklet_tracker"),
				PrickletTracker::onHudRender);
	}

	// ---- area and session ----

	/** Area the player is in, null outside of Aincraft floors, the factory and the farm zones. */
	public static Area currentArea(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			return null;
		}
		if (BossBarHudValueDecoder.isFloorDimension()) {
			return Area.AINCRAFT;
		}
		if (FactoryLevelTracker.isInFactory()) {
			return Area.FABRIK;
		}
		return FarmzoneScoreboard.isInFarmzone(client) ? Area.FARMZONE : null;
	}

	private static void onClientTick(Minecraft client) {
		Area area = currentArea(client);
		if (area != sessionArea) {
			sessionArea = area;
			resetSession();
		}
		if (DetailKeybindCapture.blocksModHotkeys()) {
			ModHotkeyGate.discard(resetKey);
		} else if (resetKey.consumeClick()) {
			resetSession();
		}
	}

	private static void resetSession() {
		firstDropMs = 0L;
		session.put(Kind.PRICKLET, new int[Rarity.values().length]);
		session.put(Kind.THORN, new int[Rarity.values().length]);
	}

	// ---- chat ----

	/** Called for every chat packet; only the client thread pass counts (handleSystemChat runs twice). */
	public static void handleIncomingMessage(Component message, boolean overlay) {
		Minecraft client = Minecraft.getInstance();
		if (overlay || message == null || !client.isSameThread() || client.level == null
				|| !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return;
		}
		List<Map.Entry<String, Integer>> parts = coloredParts(message);
		long now = System.currentTimeMillis();
		for (String line : message.getString().split("\n")) {
			Drop drop = READER.feed(line, part -> colorOf(parts, part), now);
			if (drop != null) {
				record(drop, currentArea(client));
			}
		}
	}

	/** Text segments with letters and their color (white if the segment has none). */
	private static List<Map.Entry<String, Integer>> coloredParts(Component message) {
		List<Map.Entry<String, Integer>> parts = new ArrayList<>();
		message.visit((style, text) -> {
			String trimmed = text.replaceAll("§.", "").trim();
			if (trimmed.chars().anyMatch(Character::isLetter)) {
				TextColor textColor = style.getColor();
				parts.add(Map.entry(trimmed, textColor != null ? textColor.getValue() : 0xFFFFFF));
			}
			return Optional.empty();
		}, Style.EMPTY);
		return parts;
	}

	/**
	 * Color of the name: first a segment that is (part of) the name, else the first segment that holds it.
	 * Null if no segment fits, which counts as common.
	 */
	static Integer colorOf(List<Map.Entry<String, Integer>> parts, String name) {
		for (Map.Entry<String, Integer> part : parts) {
			if (name.contains(part.getKey())) {
				return part.getValue();
			}
		}
		for (Map.Entry<String, Integer> part : parts) {
			if (part.getKey().contains(name)) {
				return part.getValue();
			}
		}
		return null;
	}

	static void record(Drop drop, Area area) {
		if (firstDropMs == 0L) {
			firstDropMs = System.currentTimeMillis();
		}
		session.get(drop.kind())[drop.rarity().ordinal()]++;
		String areaLabel = area != null ? area.label : "Unbekannt";
		synchronized (PrickletTracker.class) {
			stats.of(drop.kind()).computeIfAbsent(drop.name(), name -> new TreeMap<>())
					.computeIfAbsent(areaLabel, label -> new int[Rarity.values().length])[drop.rarity().ordinal()]++;
		}
		LOGGER.info("[Pricklets] {} {} ({}) in {}", drop.kind(), drop.name(), drop.rarity(), areaLabel);
		save();
	}

	// ---- statistics access ----

	/** Snapshot of the all-time counts for one kind: name -> area label -> counts per rarity. */
	public static synchronized Map<String, Map<String, int[]>> allTime(Kind kind) {
		Map<String, Map<String, int[]>> copy = new TreeMap<>();
		stats.of(kind).forEach((name, areas) -> {
			Map<String, int[]> areaCopy = new TreeMap<>();
			areas.forEach((area, counts) -> areaCopy.put(area, counts.clone()));
			copy.put(name, areaCopy);
		});
		return copy;
	}

	// ---- persistence ----

	private static Path path() {
		return CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve(FILE);
	}

	private static synchronized void load() {
		Path file = path();
		if (!Files.exists(file)) {
			return;
		}
		try {
			Stats read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
					new TypeToken<Stats>() { }.getType());
			if (read != null) {
				stats = new Stats(read.pricklets() != null ? new TreeMap<>(read.pricklets()) : new TreeMap<>(),
						read.thorns() != null ? new TreeMap<>(read.thorns()) : new TreeMap<>());
			}
		} catch (Exception e) {
			LOGGER.warn("[Pricklets] Could not read {}: {}", FILE, e.getMessage());
		}
	}

	private static synchronized void save() {
		try {
			Path file = path();
			Files.createDirectories(file.getParent());
			Files.writeString(file, GSON.toJson(stats), StandardCharsets.UTF_8);
		} catch (Exception e) {
			LOGGER.warn("[Pricklets] Could not save {}: {}", FILE, e.getMessage());
		}
	}

	// ---- overlay ----

	private static CCLiveUtilitiesConfig config() {
		return CCLiveUtilitiesConfig.HANDLER.instance();
	}

	/** "Pricklets: 100 5 0 0 0", every number in its rarity color. */
	private static Component rarityLine(String label, int[] counts) {
		MutableComponent line = Component.literal(label + ": ")
				.withStyle(style -> style.withColor(config().prickletTrackerTextColor.getRGB() & 0xFFFFFF));
		for (Rarity rarity : Rarity.values()) {
			line.append(Component.literal((rarity.ordinal() == 0 ? "" : " ") + counts[rarity.ordinal()])
					.withStyle(style -> style.withColor(rarity.color)));
		}
		return line;
	}

	/** Shortest time the rate is based on, so the first find does not show thousands per hour. */
	static final long MIN_RATE_MS = 60_000L;

	/**
	 * Total with its rate in the chosen unit, e.g. "Gesamt: 105 (12/h)". The time runs from the first find of the
	 * session (at least {@link #MIN_RATE_MS}).
	 */
	static String totalLine(String label, int total, long elapsedMs, RateDisplayUnit unit) {
		double perMinute = total <= 0 ? 0.0 : total * 60_000.0 / Math.max(MIN_RATE_MS, elapsedMs);
		double rate = RateDisplayUnit.orDefault(unit).fromPerMinute(perMinute);
		String shown = rate >= 10.0 ? String.format(Locale.GERMANY, "%,d", Math.round(rate))
				: String.format(Locale.GERMANY, "%.1f", rate);
		return String.format(Locale.GERMANY, "%s gesamt: %,d (%s%s)", label, total, shown,
				RateDisplayUnit.orDefault(unit).suffix());
	}

	private static List<Component> lines() {
		long elapsed = firstDropMs == 0L ? 0L : System.currentTimeMillis() - firstDropMs;
		RateDisplayUnit unit = RateDisplayUnit.orDefault(config().prickletTrackerRateUnit);
		int textColor = config().prickletTrackerTextColor.getRGB() & 0xFFFFFF;
		List<Component> lines = new ArrayList<>();
		int[] pricklets = session.get(Kind.PRICKLET);
		int[] thorns = session.get(Kind.THORN);
		lines.add(rarityLine("Pricklets", pricklets));
		lines.add(Component.literal(totalLine("Pricklets", Pricklets.total(pricklets), elapsed, unit))
				.withStyle(style -> style.withColor(textColor)));
		lines.add(rarityLine("Dornen", thorns));
		lines.add(Component.literal(totalLine("Dornen", Pricklets.total(thorns), elapsed, unit))
				.withStyle(style -> style.withColor(textColor)));
		return lines;
	}

	private static int width(Minecraft client, List<Component> lines) {
		int text = client.font.width(TITLE);
		for (Component line : lines) {
			text = Math.max(text, client.font.width(line));
		}
		return Math.max(MIN_WIDTH, text + PADDING * 2);
	}

	private static int height() {
		return PADDING * 2 + LINE_HEIGHT * LINE_COUNT;
	}

	private static float scale() {
		float scale = config().prickletTrackerScale;
		return scale <= 0f ? 1.0f : scale;
	}

	/** The config stores the distance to the right screen edge; the overlay grows toward the screen center. */
	private static int left(Minecraft client, int width) {
		int screenWidth = client.getWindow().getGuiScaledWidth();
		int base = screenWidth - MIN_WIDTH - config().prickletTrackerX;
		return base < screenWidth / 2 ? base : screenWidth - width - config().prickletTrackerX;
	}

	public static void contributeLayout(Minecraft client) {
		if (client != null) {
			onHudRender(null, client.getDeltaTracker());
		}
	}

	public static void onHudRender(GuiGraphicsExtractor graphics, DeltaTracker tickCounter) {
		Minecraft client = Minecraft.getInstance();
		if (!CCLiveUtilitiesConfig.isModRuntimeEnabled() || !config().prickletTrackerEnabled
				|| sessionArea == null || client.player == null || client.gui.hud.isHidden()
				|| !HudOverlayVisibility.shouldRenderWorldHudOverlays()
				|| KeyBindingUtility.isPlayerListKeyPressed()
				|| EquipmentDisplayUtility.isEquipmentOverlayActive()) {
			return;
		}
		List<Component> lines = lines();
		int width = width(client, lines);
		OverlayDockRect rect = OverlayDockLayout.placeLive(OverlayDockIds.PRICKLETS, left(client, width),
				config().prickletTrackerY, Math.round(width * scale()), Math.round(height() * scale()));
		if (!OverlayDockLayout.isMeasuring()) {
			draw(graphics, client, lines, width, rect.x(), rect.y());
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Minecraft client, List<Component> lines, int width,
			int x, int y) {
		float scale = OverlayDockLayout.effectiveScale(OverlayDockIds.PRICKLETS, scale());
		Matrix3x2fStack matrices = graphics.pose();
		matrices.pushMatrix();
		matrices.translate(x, y);
		matrices.scale(scale, scale);
		if (config().prickletTrackerShowBackground) {
			graphics.fill(0, 0, width, height(), 0x80000000);
		}
		int textY = PADDING;
		graphics.text(client.font, Component.literal(TITLE), PADDING, textY,
				config().prickletTrackerHeaderColor.getRGB(), true);
		for (Component line : lines) {
			textY += LINE_HEIGHT;
			graphics.text(client.font, line, PADDING, textY, config().prickletTrackerTextColor.getRGB(), true);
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
			return OverlayDockIds.PRICKLETS;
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
			return config().prickletTrackerY;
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
			config().prickletTrackerX = screenWidth - width - x;
			config().prickletTrackerY = y;
		}

		@Override
		public float getScale() {
			return scale();
		}

		@Override
		public void setScale(float scale) {
			if (Float.isFinite(scale)) {
				config().prickletTrackerScale = Math.max(0.1f, Math.min(5.0f, scale));
			}
		}

		@Override
		public void setSize(int width, int height) {
			float scaleX = (float) width / width(Minecraft.getInstance(), lines());
			float scaleY = (float) height / height();
			config().prickletTrackerScale = Math.max(0.1f, Math.min(5.0f, (scaleX + scaleY) / 2.0f));
		}

		@Override
		public void renderInEditMode(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			Minecraft client = Minecraft.getInstance();
			graphics.outline(getX(), getY(), OverlayDockLayout.shownWidth(this), OverlayDockLayout.shownHeight(this),
					0xFFFF0000);
			List<Component> lines = lines();
			draw(graphics, client, lines, width(client, lines), getX(), getY());
		}

		@Override
		public void savePosition() {
			CCLiveUtilitiesConfig.HANDLER.save();
		}

		@Override
		public boolean isEnabled() {
			return CCLiveUtilitiesConfig.isModRuntimeEnabled() && isConfigEnabled()
					&& currentArea(Minecraft.getInstance()) != null;
		}

		@Override
		public boolean isConfigEnabled() {
			return config().prickletTrackerEnabled;
		}

		@Override
		public Component getTooltip() {
			return Component.literal("Pricklet Tracker - Pricklets und Dornen dieser Session nach Seltenheit");
		}

		@Override
		public void resetToDefault() {
			OverlayDockStore.removeLinksInvolving(dockId());
			config().prickletTrackerX = DEFAULT_X;
			config().prickletTrackerY = DEFAULT_Y;
			config().prickletTrackerScale = 1.0f;
		}

		@Override
		public void resetSizeToDefault() {
			config().prickletTrackerScale = 1.0f;
		}
	}
}
