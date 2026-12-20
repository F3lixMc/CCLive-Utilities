package net.felix.utilities.Overall.events;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.Farmworld.collections.tracker.CollectionTracker;
import net.felix.utilities.Farmworld.farmzone.FarmzoneScoreboard;
import net.felix.utilities.Other.hud.HudOverlayVisibility;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Overall.events.GameEvent.Active;
import net.felix.utilities.Overall.events.GameEvent.Upcoming;
import net.felix.utilities.Overall.events.GameEvent.World;
import net.felix.utilities.Overall.events.GameEventParser.MenuEntry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wiring of the server events: reads chat, sidebar and the vote menu into one
 * {@link GameEventSchedule} and draws one widget per world. Other features read the
 * state through {@link #current} and {@link #upcoming}.
 */
public final class GameEventTracker {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/events");
	private static final GameEventSchedule SCHEDULE = new GameEventSchedule();
	private static final int SCAN_INTERVAL_TICKS = 20;
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

	private static boolean initialized;
	private static int scanCooldown;

	private GameEventTracker() {
	}

	public static void initialize() {
		if (initialized) {
			return;
		}
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				onChat(message.getString());
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(GameEventTracker::onTick);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("cclive-utilities", "game_events"),
				GameEventTracker::onHudRender);
		initialized = true;
	}

	public static synchronized Active current(World world) {
		return SCHEDULE.current(world, System.currentTimeMillis());
	}

	public static synchronized List<Upcoming> upcoming(World world) {
		return SCHEDULE.upcoming(world, System.currentTimeMillis(), ZoneId.systemDefault());
	}

	static synchronized void onChat(String raw) {
		if (!CCLiveUtilitiesConfig.isModRuntimeEnabled() || raw == null || raw.indexOf("Event") < 0 && raw.indexOf("(T") < 0) {
			return;
		}
		String text = strip(raw);
		long now = System.currentTimeMillis();
		ZoneId zone = ZoneId.systemDefault();
		try {
			GameEventParser.parseStart(text, now, zone).ifPresentOrElse(SCHEDULE::onStarted,
					() -> GameEventParser.parseVoted(text).ifPresent(v -> SCHEDULE.onVoted(v.type(), v.tier(), now)));
		} catch (RuntimeException e) {
			LOGGER.warn("Could not read event message: {}", text, e);
		}
	}

	private static void onTick(Minecraft client) {
		if (client == null || client.level == null || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return;
		}
		if (scanCooldown-- > 0) {
			return;
		}
		scanCooldown = SCAN_INTERVAL_TICKS;
		try {
			readSidebar(client);
			readMenus(client);
		} catch (RuntimeException e) {
			LOGGER.warn("Could not read event state", e);
		}
	}

	/** The sidebar names the running event even when we missed its start message. */
	private static synchronized void readSidebar(Minecraft client) {
		World here = CollectionTracker.isBiomDetected() ? World.FARMZONE : World.AINCRAFT;
		long now = System.currentTimeMillis();
		for (String line : FarmzoneScoreboard.readCleanSidebarLines(client)) {
			GameEventParser.parseSidebar(strip(line), here, now, ZoneId.systemDefault())
					.ifPresent(event -> SCHEDULE.onSeen(event, now));
		}
	}

	/**
	 * Any open menu: travel items ("[Aincraft]" with "Aktuelles Event (01:54):") give the running
	 * event, lore lines like "1. Münz-Event (T2) - ca. 14:00 Uhr" the voted queue.
	 */
	private static synchronized void readMenus(Minecraft client) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return;
		}
		long now = System.currentTimeMillis();
		List<MenuEntry> entries = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			var lore = stack.isEmpty() ? null : stack.get(DataComponents.LORE);
			if (lore == null) {
				continue;
			}
			List<String> lines = new ArrayList<>();
			for (Component line : lore.lines()) {
				lines.add(strip(line.getString()));
				GameEventParser.parseQueueEntry(lines.get(lines.size() - 1), now, ZoneId.systemDefault()).ifPresent(entries::add);
			}
			GameEventParser.parseMenuItem(strip(stack.getHoverName().getString()), lines, now)
					.ifPresent(SCHEDULE::onObserved);
		}
		SCHEDULE.onMenuQueue(entries, now);
	}

	private static String strip(String text) {
		return text == null ? "" : text.replaceAll("§.", "");
	}

	// ---- Widget drawing ----

	private static final int PADDING = 4;
	private static final int LINE_HEIGHT = 11;
	private static final int BAR_HEIGHT = 2;
	private static final int MIN_WIDTH = 110;
	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_MUTED = 0xFFAAAAAA;
	private static final int COLOR_BACKGROUND = 0xA0101418;
	private static final int COLOR_BAR_BACK = 0x40FFFFFF;
	private static final long HOUR_MS = 60 * 60_000L;

	/** One text row; {@code bar} rows draw the elapsed part of the hour instead of text. */
	private record Row(String left, int leftColor, String right, int rightColor, boolean bar) {
		static Row text(String left, int leftColor, String right, int rightColor) {
			return new Row(left, leftColor, right, rightColor, false);
		}
	}

	private static List<Row> rows(World world) {
		long now = System.currentTimeMillis();
		Active active = current(world);
		List<Row> rows = new ArrayList<>();
		rows.add(Row.text(world.displayName + " Event", world.color,
				active == null ? "" : remaining(active.endsAt() - now), COLOR_MUTED));
		if (active == null) {
			rows.add(Row.text("Kein Event bekannt", COLOR_MUTED, "", 0));
		} else {
			rows.add(Row.text(label(active), COLOR_TEXT, "", 0));
			String effect = active.type().effect(active.value());
			if (!effect.isEmpty()) {
				rows.add(Row.text(effect, COLOR_MUTED, "", 0));
			}
			rows.add(new Row("", 0, "", 0, true));
		}
		if (CCLiveUtilitiesConfig.HANDLER.instance().eventWidgetShowQueue) {
			for (Upcoming u : upcoming(world)) {
				rows.add(Row.text(label(u), COLOR_TEXT, "gevotet", world.color));
			}
		}
		return rows;
	}

	/** "Portal-Event T2". */
	public static String label(Active active) {
		return active.type().displayName() + " T" + active.tier();
	}

	/** "14:00 Münz-Event T2"; "~" marks a start we estimated from chat. */
	public static String label(Upcoming upcoming) {
		String time = Instant.ofEpochMilli(upcoming.startsAt()).atZone(ZoneId.systemDefault()).format(CLOCK);
		return (upcoming.exact() ? "" : "~") + time + " " + upcoming.type().displayName() + " T" + upcoming.tier();
	}

	/** Remaining time such as "23 min" or "1 h 5 min". */
	public static String remaining(long ms) {
		long minutes = Math.max(0, ms) / 60_000L;
		if (minutes < 1) {
			return "<1 min";
		}
		return minutes >= 60 ? minutes / 60 + " h " + minutes % 60 + " min" : minutes + " min";
	}

	private static int unscaledWidth(List<Row> rows, Font font) {
		int width = MIN_WIDTH;
		for (Row row : rows) {
			int w = font.width(row.left()) + (row.right().isEmpty() ? 0 : 8 + font.width(row.right()));
			width = Math.max(width, w + PADDING * 2);
		}
		return width;
	}

	private static int unscaledHeight(List<Row> rows) {
		int height = PADDING * 2;
		for (Row row : rows) {
			height += row.bar() ? BAR_HEIGHT + 3 : LINE_HEIGHT;
		}
		return height;
	}

	private static void draw(GuiGraphicsExtractor context, World world, int x, int y, float scale) {
		Font font = Minecraft.getInstance().font;
		List<Row> rows = rows(world);
		int width = unscaledWidth(rows, font);
		int height = unscaledHeight(rows);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		context.fill(0, 0, width, height, COLOR_BACKGROUND);
		context.fill(0, 0, 2, height, world.color);
		int rowY = PADDING;
		Active active = current(world);
		for (Row row : rows) {
			if (row.bar()) {
				long left = active == null ? 0 : Math.max(0, active.endsAt() - System.currentTimeMillis());
				int full = width - PADDING * 2;
				int done = (int) (full * (1.0 - Math.min(1.0, left / (double) HOUR_MS)));
				context.fill(PADDING, rowY + 1, PADDING + full, rowY + 1 + BAR_HEIGHT, COLOR_BAR_BACK);
				context.fill(PADDING, rowY + 1, PADDING + done, rowY + 1 + BAR_HEIGHT, world.color);
				rowY += BAR_HEIGHT + 3;
				continue;
			}
			context.text(font, Component.literal(row.left()), PADDING + 2, rowY, row.leftColor(), true);
			if (!row.right().isEmpty()) {
				context.text(font, Component.literal(row.right()), width - PADDING - font.width(row.right()), rowY,
						row.rightColor(), true);
			}
			rowY += LINE_HEIGHT;
		}
		pose.popMatrix();
	}

	private static void onHudRender(GuiGraphicsExtractor context, DeltaTracker tickCounter) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null || !CCLiveUtilitiesConfig.isModRuntimeEnabled()
				|| !ServerConnectionGate.isOnCactusClicker()
				|| !HudOverlayVisibility.shouldRenderWorldHudOverlays()
				|| KeyBindingUtility.isPlayerListKeyPressed() || client.gui.hud.isHidden()) {
			return;
		}
		for (World world : World.values()) {
			Widget widget = new Widget(world);
			if (widget.isConfigEnabled()) {
				draw(context, world, widget.getX(), widget.getY(), widget.getScale());
			}
		}
	}

	/** F6 entry of one world's widget. */
	public static final class Widget implements DraggableOverlay {
		private final World world;

		public Widget(World world) {
			this.world = world;
		}

		@Override
		public String getOverlayName() {
			return world.displayName + " Event";
		}

		@Override
		public int getX() {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			return world == World.AINCRAFT ? c.eventAincraftX : c.eventFarmzoneX;
		}

		@Override
		public int getY() {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			return world == World.AINCRAFT ? c.eventAincraftY : c.eventFarmzoneY;
		}

		/** Public so it also implements getScale/setScale where DraggableOverlay declares them. */
		public float getScale() {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			float s = world == World.AINCRAFT ? c.eventAincraftScale : c.eventFarmzoneScale;
			return s <= 0f ? 1f : s;
		}

		@Override
		public int getWidth() {
			return Math.round(unscaledWidth(rows(world), Minecraft.getInstance().font) * getScale());
		}

		@Override
		public int getHeight() {
			return Math.round(unscaledHeight(rows(world)) * getScale());
		}

		@Override
		public void setPosition(int x, int y) {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			if (world == World.AINCRAFT) {
				c.eventAincraftX = x;
				c.eventAincraftY = y;
			} else {
				c.eventFarmzoneX = x;
				c.eventFarmzoneY = y;
			}
		}

		@Override
		public void setSize(int width, int height) {
			int baseW = unscaledWidth(rows(world), Minecraft.getInstance().font);
			int baseH = unscaledHeight(rows(world));
			float s = Math.max(0.3f, Math.min(4f, ((float) width / baseW + (float) height / baseH) / 2f));
			setScale(s);
		}

		public void setScale(float s) {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			if (world == World.AINCRAFT) {
				c.eventAincraftScale = s;
			} else {
				c.eventFarmzoneScale = s;
			}
		}

		@Override
		public void renderInEditMode(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
			draw(context, world, getX(), getY(), getScale());
			context.outline(getX(), getY(), getWidth(), getHeight(), 0xFFFF0000);
		}

		@Override
		public void savePosition() {
			CCLiveUtilitiesConfig.HANDLER.save();
		}

		@Override
		public boolean isEnabled() {
			return CCLiveUtilitiesConfig.isModRuntimeEnabled() && ServerConnectionGate.isOnCactusClicker() && isConfigEnabled();
		}

		@Override
		public boolean isConfigEnabled() {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			return world == World.AINCRAFT ? c.eventAincraftWidget : c.eventFarmzoneWidget;
		}

		@Override
		public void setConfigEnabled(boolean enabled) {
			CCLiveUtilitiesConfig c = CCLiveUtilitiesConfig.HANDLER.instance();
			if (world == World.AINCRAFT) {
				c.eventAincraftWidget = enabled;
			} else {
				c.eventFarmzoneWidget = enabled;
			}
		}

		@Override
		public void resetToDefault() {
			setPosition(8, world == World.AINCRAFT ? 120 : 165);
			setScale(1f);
		}

		@Override
		public void resetSizeToDefault() {
			setScale(1f);
		}
	}
}
