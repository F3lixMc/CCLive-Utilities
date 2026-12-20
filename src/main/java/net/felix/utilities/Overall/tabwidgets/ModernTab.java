package net.felix.utilities.Overall.tabwidgets;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Overall.events.GameEvent;
import net.felix.utilities.Overall.customtextures.CustomItemModelUtility;
import net.felix.utilities.Overall.customtextures.PowerCrystalCatalog;
import net.felix.utilities.Overall.events.GameEventTracker;
import net.felix.utilities.Overall.npcalerts.overlay.AlertIcons;
import net.felix.utilities.Overall.tabwidgets.TabWidgets.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws the Cactus Clicker tab as cards instead of the vanilla name grid: server header,
 * one card per widget in the server's column layout, our event cards, server footer.
 * Called from {@code PlayerListHudMixin}; returns false to let vanilla draw (other servers, no widgets).
 */
public final class ModernTab {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/tab");

	private static final int MAX_TAB_ENTRIES = 80;
	private static final int TOP = 10;
	private static final int GAP = 4;
	private static final int PAD = 4;
	private static final int LINE = 10;
	private static final int BAR = 3;
	private static final int MIN_CARD_WIDTH = 96;
	private static final int MAX_CARD_WIDTH = 260;
	/** Space between a card title and its right-aligned badge (level, remaining time). */
	private static final int TITLE_GAP = 8;
	private static final int ICON_SIZE = 16;
	private static final int ICON_GAP = 4;

	private static final int PANEL = 0xB00B0E12;
	private static final int CARD = 0xC01A2029;
	private static final int ACCENT = 0xFF3FB8E8;
	private static final int TITLE = 0xFFE6EDF3;
	private static final int VALUE = 0xFFFFFFFF;
	private static final int MUTED = 0xFF8B98A5;
	private static final int GOOD = 0xFF4ADE80;
	private static final int FULL = 0xFFF87171;
	private static final int LEVEL = 0xFFFBBF24;
	private static final int BAR_BACK = 0x30FFFFFF;

	/** Vanilla tab order (PlayerTabOverlay.PLAYER_COMPARATOR), used where the overlay's own list is not at hand. */
	private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
			.comparingInt((PlayerInfo p) -> -p.getTabListOrder())
			.thenComparingInt(p -> p.getGameMode() == GameType.SPECTATOR ? 1 : 0)
			.thenComparing(p -> {
				PlayerTeam team = p.getTeam();
				return team == null ? "" : team.getName();
			})
			.thenComparing(p -> p.getProfile().name(), String::compareToIgnoreCase);

	private static volatile Component header;
	private static volatile Component footer;
	private static boolean initialized;
	private static boolean labyModHintShown;

	private ModernTab() {
	}

	public static void initialize() {
		if (initialized) {
			return;
		}
		ClientTickEvents.END_CLIENT_TICK.register(ModernTab::hintLabyModPlayerList);
		initialized = true;
	}

	/**
	 * LabyMod cancels the vanilla tab and draws its own list while its option "customPlayerList"
	 * is on, so our tab never runs. Tell the player once per game start how to switch it off.
	 */
	private static void hintLabyModPlayerList(Minecraft client) {
		if (labyModHintShown || client.player == null || !KeyBindingUtility.isPlayerListKeyPressed()
				|| !CCLiveUtilitiesConfig.HANDLER.instance().modernTabEnabled
				|| !ServerConnectionGate.isOnCactusClicker() || !labyModPlayerListActive()) {
			return;
		}
		labyModHintShown = true;
		client.player.sendSystemMessage(Component.literal(
				"§6[CCLive] §7Die moderne Tab-Liste wird von der LabyMod-Spielerliste verdeckt. "
						+ "Schalte in den LabyMod-Einstellungen unter Multiplayer die eigene Spielerliste aus."));
	}

	/** Reads LabyMod's option through its public API; false without LabyMod. */
	static boolean labyModPlayerListActive() {
		try {
			Object api = Class.forName("net.labymod.api.Laby").getMethod("labyAPI").invoke(null);
			Object config = Class.forName("net.labymod.api.LabyAPI").getMethod("config").invoke(api);
			Object multiplayer = Class.forName("net.labymod.api.configuration.labymod.main.LabyConfig")
					.getMethod("multiplayer").invoke(config);
			Object property = Class.forName("net.labymod.api.configuration.labymod.main.laby.MultiplayerConfig")
					.getMethod("customPlayerList").invoke(multiplayer);
			Object value = Class.forName("net.labymod.api.configuration.loader.property.ConfigProperty")
					.getMethod("get").invoke(property);
			return Boolean.TRUE.equals(value);
		} catch (ClassNotFoundException e) {
			return false;
		} catch (ReflectiveOperationException | RuntimeException e) {
			LOGGER.warn("Could not read the LabyMod player list option", e);
			labyModHintShown = true;
			return false;
		}
	}

	/** One card: a server widget or one of our own. */
	private record Card(String title, int column, List<Component> styled, List<String> lines, GameEvent.World event) {
	}

	/** Header and footer as the server last sent them (tab list packet). */
	public static void onTabTexts(Component newHeader, Component newFooter) {
		header = newHeader;
		footer = newFooter;
	}

	/** Entries in tab order, cut to the 80 vanilla shows; the real players come after the widgets. */
	static List<PlayerInfo> tabEntries(Minecraft client) {
		if (client == null || client.getConnection() == null) {
			return List.of();
		}
		List<PlayerInfo> infos = new ArrayList<>(client.getConnection().getListedOnlinePlayers());
		infos.sort(TAB_ORDER);
		return infos.size() > MAX_TAB_ENTRIES ? new ArrayList<>(infos.subList(0, MAX_TAB_ENTRIES)) : infos;
	}

	/** Draws the whole tab; false when vanilla should draw instead. */
	public static boolean render(GuiGraphicsExtractor context, int screenWidth, Minecraft client) {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		if (!config.modernTabEnabled || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return false;
		}
		try {
			List<Card> cards = cards(tabEntries(client), config.modernTabShowEvents);
			if (cards.stream().noneMatch(c -> c.event() == null)) {
				return false;
			}
			draw(context, screenWidth, cards, header, footer);
			return true;
		} catch (RuntimeException e) {
			LOGGER.warn("Modern tab failed, falling back to vanilla", e);
			return false;
		}
	}

	private static List<Card> cards(List<PlayerInfo> infos, boolean withEvents) {
		List<String> rows = new ArrayList<>(infos.size());
		List<Component> styled = new ArrayList<>(infos.size());
		for (PlayerInfo info : infos) {
			Component name = info.getTabListDisplayName();
			styled.add(name == null ? Component.empty() : name);
			rows.add(name == null ? "" : name.getString().replaceAll("§.", ""));
		}
		List<Widget> widgets = TabWidgets.parse(rows);
		List<Card> cards = new ArrayList<>();
		for (Widget w : widgets) {
			List<Component> lines = new ArrayList<>();
			for (int row : w.rows()) {
				lines.add(styled.get(row));
			}
			cards.add(new Card(w.title(), w.column(), lines, w.lines(), null));
		}
		if (withEvents && !widgets.isEmpty()) {
			int column = TabWidgets.lastColumn(widgets) + 1;
			for (GameEvent.World world : GameEvent.World.values()) {
				cards.add(new Card(world.displayName + " Event", column, List.of(), List.of(), world));
			}
		}
		return cards;
	}

	// ---- Layout and drawing ----

	private static void draw(GuiGraphicsExtractor context, int screenWidth, List<Card> cards,
			Component header, Component footer) {
		Font font = Minecraft.getInstance().font;
		int columns = 0;
		for (Card c : cards) {
			columns = Math.max(columns, c.column() + 1);
		}
		int[] widths = new int[columns];
		int[] heights = new int[columns];
		for (Card c : cards) {
			widths[c.column()] = Math.max(widths[c.column()], cardWidth(font, c));
			heights[c.column()] += cardHeight(c) + GAP;
		}
		int gridWidth = -GAP;
		int gridHeight = 0;
		for (int col = 0; col < columns; col++) {
			widths[col] = Math.max(MIN_CARD_WIDTH, Math.min(MAX_CARD_WIDTH, widths[col]));
			gridWidth += widths[col] + GAP;
			gridHeight = Math.max(gridHeight, heights[col] - GAP);
		}
		int maxText = Math.max(gridWidth, 200);
		List<FormattedCharSequence> headerLines = split(font, header, maxText);
		List<FormattedCharSequence> footerLines = split(font, footer, maxText);
		int panelWidth = gridWidth + PAD * 2;
		for (FormattedCharSequence l : headerLines) {
			panelWidth = Math.max(panelWidth, font.width(l) + PAD * 2);
		}
		for (FormattedCharSequence l : footerLines) {
			panelWidth = Math.max(panelWidth, font.width(l) + PAD * 2);
		}
		int panelHeight = PAD + headerLines.size() * (font.lineHeight + 1) + (headerLines.isEmpty() ? 0 : GAP)
				+ gridHeight + (footerLines.isEmpty() ? 0 : GAP) + footerLines.size() * (font.lineHeight + 1) + PAD;

		float scale = Math.min(1f, (screenWidth - 8f) / panelWidth);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(screenWidth / 2f, TOP);
		pose.scale(scale, scale);
		pose.translate(-panelWidth / 2f, 0);

		context.fill(0, 0, panelWidth, panelHeight, PANEL);
		int y = PAD;
		for (FormattedCharSequence l : headerLines) {
			context.text(font, l, (panelWidth - font.width(l)) / 2, y, -1, true);
			y += font.lineHeight + 1;
		}
		if (!headerLines.isEmpty()) {
			y += GAP;
		}
		int gridX = (panelWidth - gridWidth) / 2;
		int[] colY = new int[columns];
		for (Card c : cards) {
			int x = gridX;
			for (int col = 0; col < c.column(); col++) {
				x += widths[col] + GAP;
			}
			int cy = y + colY[c.column()];
			drawCard(context, font, c, x, cy, widths[c.column()]);
			colY[c.column()] += cardHeight(c) + GAP;
		}
		y += gridHeight;
		if (!footerLines.isEmpty()) {
			y += GAP;
		}
		for (FormattedCharSequence l : footerLines) {
			context.text(font, l, (panelWidth - font.width(l)) / 2, y, -1, true);
			y += font.lineHeight + 1;
		}
		pose.popMatrix();
	}

	private static List<FormattedCharSequence> split(Font font, Component text, int width) {
		if (text == null || text.getString().isBlank()) {
			return List.of();
		}
		return font.split(text, width);
	}

	/** Width of everything the card draws, with the same texts {@link #drawCard} uses. */
	private static int cardWidth(Font font, Card c) {
		TabWidgetStyle.Crystal crystal = crystal(c);
		if (crystal != null) {
			int text = Math.max(font.width(c.title()),
					font.width(crystalLevelText(crystal) + crystalPercentText(crystal)));
			return iconOffset(c) + text + PAD * 2 + 3;
		}
		int w = font.width(c.title());
		if (c.event() != null) {
			GameEvent.Active active = GameEventTracker.current(c.event());
			if (active != null) {
				w += TITLE_GAP + font.width(GameEventTracker.remaining(active.endsAt() - System.currentTimeMillis()));
			}
			for (String line : eventLines(c)) {
				w = Math.max(w, font.width(line));
			}
		}
		for (int i = 0; i < c.lines().size(); i++) {
			String line = c.lines().get(i);
			TabWidgetStyle.Progress p = TabWidgetStyle.progress(line);
			TabWidgetStyle.Boost b = p == null ? TabWidgetStyle.boost(line) : null;
			if (p != null) {
				if (i == 0 && p.level() >= 0) {
					w = Math.max(w, font.width(c.title()) + TITLE_GAP + font.width(levelText(p)));
				}
				w = Math.max(w, font.width(p.current() + progressRest(p)));
			} else if (b != null) {
				w = Math.max(w, font.width(boostText(b)));
			} else {
				w = Math.max(w, font.width(c.styled().get(i)));
			}
		}
		return iconOffset(c) + w + PAD * 2 + 3;
	}

	private static String levelText(TabWidgetStyle.Progress p) {
		return "Lv " + p.level();
	}

	/** " / max rest" after the current value. */
	private static String progressRest(TabWidgetStyle.Progress p) {
		return " / " + p.max() + (p.rest().isEmpty() ? "" : " " + p.rest());
	}

	private static String boostText(TabWidgetStyle.Boost b) {
		return "↑ " + b.percent() + "%" + (b.rest().isEmpty() ? "" : " " + b.rest());
	}

	/** Square icon texture of {@code size} pixels; drawn at {@link #ICON_SIZE}. */
	private record Icon(Identifier texture, int size) {
		/**
		 * Texture of the Cactus Clicker server pack (minecraft:textures/custom/...). Players always
		 * have it loaded there, and the modern tab only draws on Cactus Clicker.
		 */
		static Icon pack(String path) {
			return new Icon(Identifier.withDefaultNamespace("textures/custom/" + path + ".png"), 16);
		}

		static Icon alert(Identifier texture) {
			return new Icon(texture, 64);
		}
	}

	/**
	 * Icon per widget title (German and English server titles). A new icon is one entry here;
	 * capacities reuse the NPC alert icons, the rest comes from the Cactus Clicker server pack.
	 */
	private static final Map<String, Icon> ICONS = new HashMap<>();

	private static void icon(Icon icon, String... titles) {
		for (String title : titles) {
			ICONS.put(title, icon);
		}
	}

	static {
		icon(Icon.alert(AlertIcons.FORSCHUNG_ICON), "Forschung", "Research");
		icon(Icon.alert(AlertIcons.AMBOSS_ICON), "Amboss Kapazität", "Anvil capacity");
		icon(Icon.alert(AlertIcons.SCHMELZOFEN_ICON), "Schmelzofen Kapazität", "Furnace Capacity");
		icon(Icon.alert(AlertIcons.JAEGER_ICON), "Jäger Kapazität", "Hunter capacity");
		icon(Icon.alert(AlertIcons.SEELEN_ICON), "Seelen Kapazität", "Soul Capacity");
		icon(Icon.alert(AlertIcons.ESSENZEN_ICON), "Essenzen Kapazität", "Essence Capacity");
		icon(Icon.alert(AlertIcons.RECYCLER_ICON), "Recycler Slot 1", "Recycler Slot 2", "Recycler Slot 3");
		icon(Icon.pack("icons/teleport/icon_blacksmith"), "Schmiede Skill", "Blacksmith Skill");
		icon(Icon.pack("icons/gadgets/icon_gadget_booster_pick"), "Bergbau", "Mining");
		icon(Icon.pack("icons/gadgets/icon_gadget_booster_axe"), "Holzfäller", "Lumberjack");
		icon(Icon.pack("icons/cosmetics/equipment/icon_fishing_rod_active"), "Angeln", "Fishing");
		icon(Icon.pack("icons/teleport/icon_soulroom"), "Kosten Talentpunkt", "Talent point cost");
		icon(Icon.pack("boosters/icon_boost_resource_yield"), "Blockertrag Booster", "Blockyield Booster");
		icon(Icon.pack("boosters/icon_boost_block_chance"), "Blockchance Booster", "Block Chance Booster");
		icon(Icon.pack("boosters/icon_boost_skill_exp"), "Fähigkeiten-XP Booster", "Skill-XP Booster");
		icon(Icon.pack("boosters/icon_boost_experience"), "Ausrüstungs-XP Booster", "Equipment-XP Booster");
		icon(Icon.pack("boosters/icon_boost_materials"), "Materialien Boost", "Material Booster");
		icon(Icon.pack("boosters/icon_boost_cactus_yield"), "Kaktus Booster", "Cactus Booster");
		icon(Icon.pack("boosters/icon_boost_time"), "Zeit Booster", "Time Booster");
		icon(Icon.pack("boosters/icon_boost_soul_yield"), "Seelen Booster", "Soul Booster");
		icon(Icon.pack("boosters/icon_boost_coins"), "Münz Booster", "Coin Booster");
	}

	/** Icon of a card, or null. Power crystals use their own texture per crystal. */
	private static Icon icon(Card c) {
		if (c.event() != null) {
			return null;
		}
		String crystalKey = PowerCrystalCatalog.matchName(c.title());
		if (crystalKey != null) {
			return new Icon(CustomItemModelUtility.powerCrystalTexture(crystalKey), 16);
		}
		return ICONS.get(c.title());
	}

	/** Horizontal room the icon column takes from the text. */
	private static int iconOffset(Card c) {
		return icon(c) == null ? 0 : ICON_SIZE + ICON_GAP;
	}

	private static void drawIcon(GuiGraphicsExtractor context, Icon icon, int x, int y) {
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(ICON_SIZE / (float) icon.size(), ICON_SIZE / (float) icon.size());
		context.blit(RenderPipelines.GUI_TEXTURED, icon.texture(), 0, 0, 0.0f, 0.0f,
				icon.size(), icon.size(), icon.size(), icon.size());
		pose.popMatrix();
	}

	/** Crystal data when the card is a power crystal widget, else null. */
	private static TabWidgetStyle.Crystal crystal(Card c) {
		return c.event() != null || c.lines().isEmpty() ? null : TabWidgetStyle.crystal(c.title(), c.lines().get(0));
	}

	private static String crystalLevelText(TabWidgetStyle.Crystal crystal) {
		return crystal.level() > 0 ? "Level " + crystal.level() : "Level ?";
	}

	private static String crystalPercentText(TabWidgetStyle.Crystal crystal) {
		return "  " + net.felix.utilities.Factory.mklevel.data.PowerCrystalLevelUtility.formatPercent(crystal.percent());
	}

	private static int cardHeight(Card c) {
		if (crystal(c) != null) {
			return PAD + LINE + LINE + BAR + 2 + PAD - 1;
		}
		int lines = c.event() != null ? eventLines(c).size() : c.lines().size();
		boolean bar = c.event() != null ? GameEventTracker.current(c.event()) != null
				: c.lines().stream().anyMatch(l -> ratio(l) >= 0);
		return PAD + LINE + lines * LINE + (bar ? BAR + 2 : 0) + PAD - 1;
	}

	private static double ratio(String line) {
		TabWidgetStyle.Progress p = TabWidgetStyle.progress(line);
		return p == null ? -1 : p.ratio();
	}

	private static void drawCard(GuiGraphicsExtractor context, Font font, Card c, int x, int y, int width) {
		int height = cardHeight(c);
		int accent = c.event() != null ? c.event().color : ACCENT;
		context.fill(x, y, x + width, y + height, CARD);
		context.fill(x, y, x + 2, y + height, accent);
		int barX = x + PAD + 1;
		int ty = y + PAD;
		Icon icon = icon(c);
		if (icon != null) {
			drawIcon(context, icon, barX, ty + 2);
		}
		int tx = barX + iconOffset(c);
		TabWidgetStyle.Crystal crystal = crystal(c);
		if (crystal != null) {
			drawCrystal(context, font, c, crystal, barX, tx, ty, width);
			return;
		}
		context.text(font, Component.literal(c.title()), tx, ty, c.event() != null ? accent : TITLE, true);
		if (c.event() != null) {
			drawEvent(context, font, c, x, ty, width);
			return;
		}
		ty += LINE;
		double barRatio = -1;
		for (int i = 0; i < c.lines().size(); i++) {
			String line = c.lines().get(i);
			TabWidgetStyle.Progress p = TabWidgetStyle.progress(line);
			TabWidgetStyle.Boost b = p == null ? TabWidgetStyle.boost(line) : null;
			if (p != null) {
				if (p.level() >= 0) {
					String lv = levelText(p);
					context.text(font, Component.literal(lv), x + width - PAD - font.width(lv), y + PAD, LEVEL, true);
				}
				int color = p.ratio() >= 1 ? FULL : VALUE;
				String cur = p.current();
				context.text(font, Component.literal(cur), tx, ty, color, true);
				String rest = progressRest(p);
				context.text(font, Component.literal(rest), tx + font.width(cur), ty, MUTED, true);
				if (barRatio < 0) {
					barRatio = p.ratio();
				}
			} else if (b != null) {
				String value = boostText(b);
				context.text(font, Component.literal(value), tx, ty, b.active() ? GOOD : MUTED, true);
			} else {
				context.text(font, c.styled().get(i), tx, ty, -1, true);
			}
			ty += LINE;
		}
		if (barRatio >= 0) {
			drawBar(context, barX, ty + 1, width - PAD * 2 - 1, barRatio, barRatio >= 1 ? FULL : ACCENT);
		}
	}

	/** Power crystal: icon, name, level and progress to the next level; the raw XP stay hidden. */
	private static void drawCrystal(GuiGraphicsExtractor context, Font font, Card c, TabWidgetStyle.Crystal crystal,
			int barX, int textX, int ty, int width) {
		context.text(font, Component.literal(c.title()), textX, ty, TITLE, true);
		String level = crystalLevelText(crystal);
		boolean ready = crystal.percent() >= 100;
		context.text(font, Component.literal(level), textX, ty + LINE, LEVEL, true);
		context.text(font, Component.literal(crystalPercentText(crystal)), textX + font.width(level), ty + LINE,
				ready ? GOOD : MUTED, true);
		drawBar(context, barX, ty + LINE * 2 + 1, width - PAD * 2 - 1, crystal.percent() / 100.0, ready ? GOOD : LEVEL);
	}

	private static void drawEvent(GuiGraphicsExtractor context, Font font, Card c, int x, int titleY, int width) {
		GameEvent.Active active = GameEventTracker.current(c.event());
		if (active != null) {
			String left = GameEventTracker.remaining(active.endsAt() - System.currentTimeMillis());
			context.text(font, Component.literal(left), x + width - PAD - font.width(left), titleY, MUTED, true);
		}
		int ty = titleY + LINE;
		int tx = x + PAD + 1;
		List<String> lines = eventLines(c);
		for (int i = 0; i < lines.size(); i++) {
			boolean first = i == 0 && active != null;
			context.text(font, Component.literal(lines.get(i)), tx, ty, first ? VALUE : MUTED, true);
			ty += LINE;
		}
		if (active != null) {
			double done = 1.0 - Math.max(0, active.endsAt() - System.currentTimeMillis()) / 3_600_000.0;
			drawBar(context, tx, ty + 1, width - PAD * 2 - 1, done, c.event().color);
		}
	}

	private static List<String> eventLines(Card c) {
		if (c.event() == null) {
			return List.of();
		}
		List<String> lines = new ArrayList<>();
		GameEvent.Active active = GameEventTracker.current(c.event());
		if (active == null) {
			lines.add("Kein Event bekannt");
		} else {
			lines.add(GameEventTracker.label(active));
			String effect = active.type().effect(active.value());
			if (!effect.isEmpty()) {
				lines.add(effect);
			}
		}
		for (GameEvent.Upcoming u : GameEventTracker.upcoming(c.event())) {
			lines.add(GameEventTracker.label(u));
		}
		return lines;
	}

	private static void drawBar(GuiGraphicsExtractor context, int x, int y, int width, double ratio, int color) {
		int done = (int) Math.round(width * Math.max(0, Math.min(1, ratio)));
		context.fill(x, y, x + width, y + BAR, BAR_BACK);
		context.fill(x, y, x + done, y + BAR, color);
	}

	// ---- Debug dump ----

	/** Writes every tab entry in tab order to the log; returns a short summary for chat. */
	public static String dump(Minecraft client) {
		if (client == null || client.getConnection() == null) {
			return "Nicht verbunden.";
		}
		List<PlayerInfo> infos = tabEntries(client);
		List<String> rows = new ArrayList<>();
		LOGGER.info("[TabDump] {} entries", infos.size());
		for (int i = 0; i < infos.size(); i++) {
			PlayerInfo info = infos.get(i);
			Component name = info.getTabListDisplayName();
			String text = name == null ? "" : name.getString();
			rows.add(text.replaceAll("§.", ""));
			PlayerTeam team = info.getTeam();
			LOGGER.info("[TabDump] #{} col={} order={} team={} profile={} text={}", i, TabWidgets.column(i, infos.size()),
					info.getTabListOrder(), team == null ? "-" : team.getName(), info.getProfile().name(), text);
		}
		List<Widget> widgets = TabWidgets.parse(rows);
		for (Widget w : widgets) {
			LOGGER.info("[TabDump] widget col={} title={} lines={}", w.column(), w.title(), w.lines());
		}
		return infos.size() + " Einträge, " + widgets.size() + " Widgets erkannt. Details im Log (latest.log, [TabDump]).";
	}
}
