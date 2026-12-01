package net.felix.utilities.Overall.crafting;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilities;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.Community.leaderboards.collectors.SmithSkillCollector;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Overall.eventsound.chat.EventSoundMatcher;
import net.felix.utilities.Overall.itemviewer.search.ForgingConditionCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Detects crafts and "Sternengeschmiedet" at the smith, counts them per account and tells the listeners.
 * <ul>
 * <li>Single craft: {@code [Legend] <Name> erfolgreich hergestellt!} names the item in chat.</li>
 * <li>Blueprint batch (usually 10x): {@code [Legend] Du hast den Bauplan erfolgreich 10x gebaut!} has no name,
 * so the item last shift-clicked (shift + left click crafts 10) in a blueprint inventory is used.</li>
 * </ul>
 * The smithing state message follows the craft message. Parsing is pure and unit tested; everything else runs
 * on the client thread. Numbers are saved in {@code config/cclive-utilities/craft-stats.json}.
 */
public final class CraftTracker {

	/** How long a clicked blueprint stays the candidate for a following state message. */
	static final long CLICK_MEMORY_MS = 120_000L;
	/** How long a chat craft message stays linked to a following state message. */
	static final long CRAFT_MESSAGE_MEMORY_MS = 5_000L;

	/** Smith level from which "Sternengeschmiedet" is possible. */
	static final int STAR_SMITH_LEVEL = 100;

	private static final Pattern CRAFTED_PATTERN = Pattern.compile(
			"^\\[Legend\\]\\s*(.+?)\\s+erfolgreich hergestellt!");
	private static final Pattern BATCH_PATTERN = Pattern.compile(
			"^\\[Legend\\]\\s*Du hast den Bauplan erfolgreich (\\d+)x gebaut!");
	private static final Pattern CRAFT_ACTION_PATTERN = Pattern.compile(
			"\\[Linksklick\\]\\s*:?\\s*Herstellen", Pattern.CASE_INSENSITIVE);
	private static final String[] BLUEPRINT_INVENTORY_TITLES = {
			"Baupläne [Waffen]", "Baupläne [Rüstung]", "Baupläne [Werkzeuge]",
			"Favorisierte [Rüstungsbaupläne]", "Favorisierte [Waffenbaupläne]", "Favorisierte [Werkzeugbaupläne]",
			"CACTUS_CLICKER.blueprints.favorites.title.tools" };

	/** Result of the last craft chat message: the named item, or null for a nameless blueprint batch. */
	private static String lastCraftName;
	private static boolean lastCraftBatch;
	private static long lastCraftAtMs = -1L;

	/** Told about every detected craft and star, on the client thread. */
	public interface Listener {
		/** {@code itemName} is null if the item of a batch is unknown. */
		default void onCraft(String itemName, int count) {
		}

		default void onStarforged() {
		}
	}

	/** Crafted item for display; either part may be null. */
	public record CraftedItem(ItemStack stack, Component name) {
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/crafts");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STARFORGED = "Sternengeschmiedet";
	private static final List<Listener> LISTENERS = new ArrayList<>();
	private static final Map<String, CraftStats> STATS = new LinkedHashMap<>();
	private static boolean loaded;
	/** True if the last counted craft could have become "Sternengeschmiedet". */
	private static boolean lastCraftStarPossible;

	// Last blueprints clicked with "[Linksklick]: Herstellen": left click crafts one, shift + left click 10.
	private static ItemStack lastSingleItem;
	private static long lastSingleAtMs = -1L;
	private static ItemStack lastBatchItem;
	private static long lastBatchAtMs = -1L;

	private CraftTracker() {
	}

	// ------------------------------------------------------------------ parsing (pure)

	static String clean(String raw) {
		if (raw == null) {
			return "";
		}
		return raw.replaceAll("§[0-9a-fk-or]", "")
				.replaceAll("[\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uE000-\\uF8FF]", "")
				.trim();
	}

	/** Text from "[Legend]" on, so client-side prefixes such as chat timestamps are ignored; null if absent. */
	private static String fromLegend(String raw) {
		String text = clean(raw);
		if (text.contains(">>")) {
			return null;
		}
		int index = text.indexOf("[Legend]");
		return index < 0 ? null : text.substring(index);
	}

	/** Item name of a single craft message, or null. */
	static String craftedName(String raw) {
		String text = fromLegend(raw);
		if (text == null) {
			return null;
		}
		Matcher matcher = CRAFTED_PATTERN.matcher(text);
		return matcher.find() ? matcher.group(1).trim() : null;
	}

	/** Number of items a craft message stands for: 1 for a single craft, N for a batch, 0 for other lines. */
	static int craftCount(String raw) {
		if (craftedName(raw) != null) {
			return 1;
		}
		String text = fromLegend(raw);
		if (text == null) {
			return 0;
		}
		Matcher matcher = BATCH_PATTERN.matcher(text);
		if (!matcher.find()) {
			return 0;
		}
		try {
			return Math.max(0, Integer.parseInt(matcher.group(1)));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	static boolean isBlueprintBatch(String raw) {
		String text = fromLegend(raw);
		return text != null && BATCH_PATTERN.matcher(text).find();
	}

	static boolean isBlueprintInventory(String screenTitle) {
		String title = clean(screenTitle);
		for (String candidate : BLUEPRINT_INVENTORY_TITLES) {
			if (title.contains(candidate)) {
				return true;
			}
		}
		return false;
	}

	static boolean isCraftAction(List<String> loreLines) {
		if (loreLines == null) {
			return false;
		}
		for (String line : loreLines) {
			if (CRAFT_ACTION_PATTERN.matcher(clean(line)).find()) {
				return true;
			}
		}
		return false;
	}

	/** "Schattenstahl Leggings - [Bauplan] [e3]" becomes "Schattenstahl Leggings". */
	public static String itemName(String hoverName) {
		String name = clean(hoverName);
		int suffix = name.indexOf(" - [");
		return suffix > 0 ? name.substring(0, suffix).trim() : name;
	}

	/** {@code smithLevel} null (unknown) counts as too low, so the star rate only holds certain crafts. */
	static boolean isStarPossible(Integer smithLevel, boolean itemAllowsStar) {
		return smithLevel != null && smithLevel >= STAR_SMITH_LEVEL && itemAllowsStar;
	}

	/** True if a clicked item's name and a chat item name refer to the same item. */
	static boolean sameItem(String clickedName, String chatName) {
		String a = itemName(clickedName).toLowerCase(Locale.ROOT);
		String b = clean(chatName).toLowerCase(Locale.ROOT);
		if (a.isEmpty() || b.isEmpty()) {
			return false;
		}
		return a.contains(b) || b.contains(a);
	}

	// ------------------------------------------------------------------ remembered state (client thread)

	/** Records a craft chat message; returns true if the message was one. */
	static boolean recordChat(String raw, long nowMs) {
		String name = craftedName(raw);
		if (name != null) {
			lastCraftName = name;
			lastCraftBatch = false;
			lastCraftAtMs = nowMs;
			return true;
		}
		if (isBlueprintBatch(raw)) {
			lastCraftName = null;
			lastCraftBatch = true;
			lastCraftAtMs = nowMs;
			return true;
		}
		return false;
	}

	/** Name from the craft message right before the state message, or null (batch, or no recent message). */
	static String recentCraftName(long nowMs) {
		if (lastCraftAtMs < 0L || nowMs - lastCraftAtMs > CRAFT_MESSAGE_MEMORY_MS) {
			return null;
		}
		return lastCraftName;
	}

	/** True if the craft message right before the state message was a blueprint batch. */
	static boolean recentCraftWasBatch(long nowMs) {
		return lastCraftBatch && lastCraftAtMs >= 0L && nowMs - lastCraftAtMs <= CRAFT_MESSAGE_MEMORY_MS;
	}

	static void reset() {
		lastCraftBatch = false;
		lastCraftName = null;
		lastCraftAtMs = -1L;
	}

	// ------------------------------------------------------------------ live tracking (client thread)

	public static void addListener(Listener listener) {
		LISTENERS.add(listener);
	}

	/** Numbers of the current account (empty if not in a world). Changes go through the tracker only. */
	public static CraftStats stats() {
		String account = account();
		if (account == null) {
			return new CraftStats();
		}
		load();
		return STATS.computeIfAbsent(account, key -> new CraftStats());
	}

	/** Counts received shreds for the current account. */
	public static void addPaperShreds(long count) {
		record(stats -> stats.addPaperShreds(count));
	}

	/** Changes and saves the numbers of the current account; does nothing outside the live server. */
	private static void record(Consumer<CraftStats> change) {
		if (!countsOn(ServerConnectionGate.getMatchState())) {
			return;
		}
		change.accept(stats());
		save();
	}

	/**
	 * Only the live server counts. Dev and stage servers, bypass players elsewhere and the development
	 * environment may use the features, but must not change the numbers.
	 */
	static boolean countsOn(ServerConnectionGate.MatchState state) {
		return state == ServerConnectionGate.MatchState.ALLOWED;
	}

	public static void handleIncomingMessage(Component message, boolean overlay) {
		// handleSystemChat runs twice per packet: first on the network thread, which re-schedules it on the
		// client thread. Only the client thread pass is used, otherwise every craft would be counted twice.
		if (!overlay && message != null && Minecraft.getInstance().isSameThread()
				&& CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			process(message.getString(), true);
		}
	}

	/** Remembers the crafts in the text for {@link #lastCraftedItem}; neither counts nor tells listeners (tests). */
	public static void simulate(String text) {
		process(text, false);
	}

	private static void process(String text, boolean count) {
		long now = System.currentTimeMillis();
		boolean starforged = false;
		// One packet may hold several lines (e.g. craft message plus state).
		for (String line : text.split("\n")) {
			int crafts = craftCount(line);
			if (crafts > 0) {
				recordChat(line, now);
				if (count) {
					String name = craftedName(line);
					String item = name != null ? itemName(name) : recentBatchItemName(now);
					lastCraftStarPossible = isStarPossible(
							SmithSkillCollector.currentLevel(Minecraft.getInstance()),
							ForgingConditionCalculator.canBeStarforged(item));
					record(stats -> {
						stats.addCrafts(item, crafts);
						if (lastCraftStarPossible) {
							stats.addStarCrafts(crafts);
						}
					});
					notifyListeners(listener -> listener.onCraft(item, crafts));
				}
			} else if (isStarforgedMessage(line)) {
				starforged = true;
			}
		}
		if (starforged && count) {
			boolean recent = lastCraftAtMs >= 0L && now - lastCraftAtMs <= CRAFT_MESSAGE_MEMORY_MS;
			record(stats -> stats.addStar(recent && lastCraftStarPossible));
			notifyListeners(Listener::onStarforged);
		}
	}

	private static void notifyListeners(Consumer<Listener> call) {
		for (Listener listener : LISTENERS) {
			try {
				call.accept(listener);
			} catch (RuntimeException | LinkageError e) {
				LOGGER.error("Craft listener {} failed", listener.getClass().getName(), e);
			}
		}
	}

	/** True for the official smith message granting "Sternengeschmiedet"; player chat is rejected. */
	public static boolean isStarforgedMessage(String rawText) {
		return STARFORGED.equals(EventSoundMatcher.smithingState(EventSoundMatcher.normalize(rawText)));
	}

	/**
	 * Remembers the item the player clicks to craft in a blueprint inventory; needed for batch crafts,
	 * whose chat message has no item name. Called from {@code StarforgedSlotClickMixin} on the client thread.
	 */
	public static void onSlotClicked(Component screenTitle, ItemStack stack, boolean batch) {
		if (stack == null || stack.isEmpty() || screenTitle == null) {
			return;
		}
		if (!isBlueprintInventory(screenTitle.getString())) {
			return;
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		List<String> lines = new ArrayList<>();
		if (lore != null) {
			for (Component line : lore.lines()) {
				lines.add(line.getString());
			}
		}
		if (!isCraftAction(lines)) {
			return;
		}
		if (batch) {
			lastBatchItem = stack.copy();
			lastBatchAtMs = System.currentTimeMillis();
		} else {
			lastSingleItem = stack.copy();
			lastSingleAtMs = System.currentTimeMillis();
		}
	}

	/**
	 * Item and name to show. A single craft (left click) names the item in chat; the clicked blueprint is
	 * used as icon if it matches. A batch craft (shift + left click) has no name, so the shift-clicked
	 * blueprint provides both.
	 */
	public static CraftedItem lastCraftedItem() {
		long nowMs = System.currentTimeMillis();
		ItemStack single = recent(lastSingleItem, lastSingleAtMs, nowMs);
		ItemStack batch = recent(lastBatchItem, lastBatchAtMs, nowMs);
		String chatName = recentCraftName(nowMs);
		if (chatName != null) {
			ItemStack icon = matching(single, chatName);
			if (icon == null) {
				icon = matching(batch, chatName);
			}
			return new CraftedItem(icon == null ? null : icon.copy(), Component.literal(chatName));
		}
		ItemStack clicked;
		if (recentCraftWasBatch(nowMs)) {
			clicked = batch != null ? batch : single;
		} else {
			// No craft message seen: take the most recent click of either kind.
			clicked = batch != null && (single == null || lastBatchAtMs >= lastSingleAtMs) ? batch : single;
		}
		if (clicked != null) {
			Component hover = clicked.getHoverName();
			Component name = Component.literal(itemName(hover.getString()))
					.withStyle(hover.getStyle());
			return new CraftedItem(clicked.copy(), name);
		}
		return new CraftedItem(null, null);
	}

	/** Name of the last shift-clicked blueprint (batch craft), or null if none was clicked recently. */
	private static String recentBatchItemName(long nowMs) {
		ItemStack batch = recent(lastBatchItem, lastBatchAtMs, nowMs);
		return batch == null ? null : itemName(batch.getHoverName().getString());
	}

	private static ItemStack recent(ItemStack stack, long atMs, long nowMs) {
		return stack != null && nowMs - atMs <= CLICK_MEMORY_MS ? stack : null;
	}

	private static ItemStack matching(ItemStack stack, String chatName) {
		return stack != null && sameItem(stack.getHoverName().getString(), chatName) ? stack : null;
	}

	// ------------------------------------------------------------------ persistence

	private static String account() {
		Minecraft client = Minecraft.getInstance();
		return client.player == null ? null : client.player.getUUID().toString();
	}

	private static Path file() {
		return CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve("craft-stats.json");
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		Path file = file();
		if (!Files.isRegularFile(file)) {
			return;
		}
		try {
			JsonObject root = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
			for (Map.Entry<String, JsonElement> account : root.getAsJsonObject("accounts").entrySet()) {
				STATS.put(account.getKey(), CraftStats.fromJson(account.getValue().getAsJsonObject()));
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read {}, keeping it as .broken", file, e);
			try {
				Files.copy(file, file.resolveSibling("craft-stats.json.broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException copyError) {
				LOGGER.warn("Could not back up {}", file, copyError);
			}
		}
	}

	private static void save() {
		Path file = file();
		JsonObject accounts = new JsonObject();
		STATS.forEach((account, stats) -> accounts.add(account, stats.toJson()));
		JsonObject root = new JsonObject();
		root.add("accounts", accounts);
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling("craft-stats.json.tmp");
			Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOGGER.warn("Could not write {}", file, e);
		}
	}
}
