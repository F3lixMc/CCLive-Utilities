package net.felix.utilities.Overall.stats;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilities;
import net.felix.Community.leaderboards.LeaderboardManager;
import net.felix.Community.leaderboards.collectors.DataCollector;
import net.felix.Community.leaderboards.collectors.FarmworldCollectionsCollector;
import net.felix.Community.leaderboards.collectors.FloorKillsCollector;
import net.felix.Community.leaderboards.collectors.SmithSkillCollector;
import net.felix.utilities.Aincraft.blueprints.viewer.BPViewerUtility;
import net.felix.utilities.Factory.essencefarm.EssenceFarmData;
import net.felix.utilities.Factory.essencefarm.EssenceFarmPlanner;
import net.felix.utilities.Other.hud.HudNumberSuffixUtility;
import net.felix.utilities.Other.util.NumberFormatting;
import net.felix.utilities.Overall.crafting.CraftStats;
import net.felix.utilities.Overall.crafting.CraftTracker;
import net.felix.utilities.Overall.pricklets.PrickletTracker;
import net.felix.utilities.Overall.pricklets.Pricklets;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registers all built-in {@link StatCategory} providers and provides pure formatting and section builders.
 * Every entry in this screen represents an all-time or per-season total (no session/rate values).
 */
public final class StatProviders {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/stats");
	private static final Pattern FLOOR_NUMBER_PATTERN = Pattern.compile("(\\d+)");
	private static final DateTimeFormatter DATE_FORMAT =
			DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMANY).withZone(ZoneId.systemDefault());
	private static final int MAX_LIST_ENTRIES = 30;
	private static final int MAX_MATERIAL_ENTRIES = 60;

	public record EssenceObservationSummary(int observedWaves, int highestWave, int recordedRuns) {
	}

	private StatProviders() {
	}

	/** Registers all default CC statistics categories in display order. */
	public static void registerAll(StatCategoryRegistry registry) {
		registry.register("overview", "Übersicht", StatIcon.OVERVIEW, StatProviders::overviewCategory);
		registry.register("smith", "Schmied", StatIcon.SMITH, StatProviders::smithCategory);
		registry.register("aincraft", "Aincraft", StatIcon.SWORD, StatProviders::aincraftCategory);
		registry.register("materials", "Materialien", StatIcon.CHEST, StatProviders::materialsCategory);
		registry.register("factory", "Fabrik", StatIcon.FACTORY, StatProviders::factoryCategory);
		registry.register("farmworld", "Farmworld", StatIcon.PICKAXE, StatProviders::farmworldCategory);
		registry.register("pricklets", "Pricklets", StatIcon.PRICKLET, StatProviders::prickletCategory);
	}

	/**
	 * Pricklets and thorns found, all time. Pricklets are grouped by the place they can be found in; every card shows
	 * the counts per rarity like the tracker, separated by spaces and in rarity colors.
	 */
	static StatCategory prickletCategory() {
		Map<String, Map<String, int[]>> pricklets = PrickletTracker.allTime(Pricklets.Kind.PRICKLET);
		Map<String, Map<String, int[]>> thorns = PrickletTracker.allTime(Pricklets.Kind.THORN);

		Map<String, List<StatEntry>> byPlace = new LinkedHashMap<>();
		Pricklets.FIND_PLACES.forEach(place -> byPlace.put(place, new ArrayList<>()));
		Map<String, int[]> perName = new LinkedHashMap<>();
		Pricklets.KNOWN.forEach((name, known) -> {
			if (known.foundIn() != null) {
				perName.put(name, new int[Pricklets.Rarity.values().length]);
			}
		});
		pricklets.forEach((name, areas) -> perName.put(name, Pricklets.sum(areas.values())));
		perName.forEach((name, counts) -> byPlace.computeIfAbsent(Pricklets.findPlace(name), place -> new ArrayList<>())
				.add(rarityCard(StatIcon.PRICKLET, name, counts)));

		int[] prickletSum = Pricklets.sum(pricklets.values());
		int[] thornSum = Pricklets.sum(thorns.values());
		List<StatCategory.Section> sections = new ArrayList<>();
		sections.add(new StatCategory.Section("Gesamt", "", List.of(
				rarityCard(StatIcon.PRICKLET, "Pricklets gefunden", prickletSum),
				rarityCard(StatIcon.THORN, "Dornen gefunden", thornSum)), true));
		byPlace.forEach((place, entries) -> {
			if (!entries.isEmpty()) {
				sections.add(new StatCategory.Section(place, "", entries, true));
			}
		});
		Map<String, int[]> perThorn = new LinkedHashMap<>();
		Pricklets.KNOWN_THORNS.forEach(name -> perThorn.put(name, new int[Pricklets.Rarity.values().length]));
		thorns.forEach((name, areas) -> perThorn.put(name, Pricklets.sum(areas.values())));
		List<StatEntry> thornEntries = new ArrayList<>();
		perThorn.forEach((name, counts) -> thornEntries.add(rarityCard(StatIcon.THORN, name, counts)));
		sections.add(new StatCategory.Section("Dornen", "", thornEntries, true));
		return new StatCategory("pricklets", "Pricklets", StatIcon.PRICKLET, sections);
	}

	/** Total as value, "1 1 0 0 0" in rarity colors as sub-line. */
	private static StatEntry rarityCard(StatIcon icon, String label, int[] counts) {
		return StatEntry.colored(icon, StatScope.ALL_TIME, label,
				() -> formatCount(Pricklets.total(counts)), () -> {
					List<StatEntry.Segment> segments = new ArrayList<>();
					for (Pricklets.Rarity rarity : Pricklets.Rarity.values()) {
						segments.add(new StatEntry.Segment((rarity.ordinal() == 0 ? "" : " ") + counts[rarity.ordinal()],
								rarity.color));
					}
					return segments;
				});
	}

	// ------------------------------------------------------------------ categories

	static StatCategory overviewCategory() {
		CraftStats craftStats = safeCraftStats();
		StatRecords.Snapshot records = safeRecordsSnapshot();
		FloorKillsCollector floorKills = collector("floor_kills", FloorKillsCollector.class);
		FarmworldCollectionsCollector farmCollections =
				collector("farmworld_collections", FarmworldCollectionsCollector.class);

		List<StatEntry> summary = new ArrayList<>();
		summary.add(StatEntry.of(StatIcon.SMITH, StatScope.ALL_TIME, "Crafts",
				() -> formatCount(craftStats.crafts()),
				() -> formatCount(craftStats.stars()) + " Sternengeschmiedet"));
		summary.add(StatEntry.of(StatIcon.SHRED, StatScope.ALL_TIME, "Pergamentfetzen",
				() -> formatCount(craftStats.paperShreds()),
				() -> "Aus Chat-Funden"));
		summary.add(StatEntry.of(StatIcon.SWORD, StatScope.SEASON, "Aincraft-Kills",
				() -> formatCount(floorKills != null ? floorKills.getTotalKills() : 0L),
				() -> "Saison · Alle Ebenen"));
		summary.add(StatEntry.of(StatIcon.COINS, StatScope.ALL_TIME, "Höchster Coins-Stand",
				() -> formatRecordValue(records.maxCoins()),
				() -> recordSubLine("Allzeit-Rekord", records.maxCoinsAtMs())));
		summary.add(StatEntry.of(StatIcon.BLUEPRINT, StatScope.SEASON, "Baupläne gefunden",
				() -> formatCount(safeFoundBlueprints()),
				() -> "Saison"));
		summary.add(StatEntry.of(StatIcon.COLLECTION, StatScope.SEASON, "Farmworld Collections",
				() -> formatCount(farmCollections != null ? farmCollections.getTotalCollections() : 0L),
				() -> "Saison · Alle Zonen"));
		summary.add(StatEntry.of(StatIcon.CARDS, StatScope.SEASON, "Karten & Statuen",
				() -> {
					int[] counts = readCardsAndStatuesCounts();
					return formatCount(counts[0]) + " / " + formatCount(counts[1]);
				},
				() -> "Saison (Karten / Statuen)"));
		summary.add(StatEntry.of(StatIcon.TIME, StatScope.ALL_TIME, "Spielzeit",
				() -> formatPlaytimeTicks(readCurrentPlayerPlaytimeTicks()),
				() -> "Aufgezeichnete Spielzeit"));

		return new StatCategory("overview", "Übersicht", StatIcon.OVERVIEW, List.of(
				new StatCategory.Section("Mod-Überblick", summary)
		));
	}

	static StatCategory smithCategory() {
		CraftStats craftStats = safeCraftStats();
		List<StatCategory.Section> sections = new ArrayList<>();
		sections.add(new StatCategory.Section("Schmied", buildCraftSection(craftStats, safeSmithLevel())));
		sections.add(new StatCategory.Section("Hergestellte Items", buildCraftItemsSection(craftStats, MAX_LIST_ENTRIES)));
		return new StatCategory("smith", "Schmied", StatIcon.SMITH, sections);
	}

	static StatCategory aincraftCategory() {
		CraftStats craftStats = safeCraftStats();
		StatRecords.Snapshot records = safeRecordsSnapshot();
		FloorKillsCollector floorKills = collector("floor_kills", FloorKillsCollector.class);
		Map<String, Long> perFloor = floorKills != null ? floorKills.getAllFloorKills() : Map.of();
		int highestFloor = Math.max(records.highestFloor(), maxFloorFromMap(perFloor));

		List<StatEntry> progressEntries = new ArrayList<>();
		progressEntries.add(StatEntry.of(StatIcon.SWORD, StatScope.SEASON, "Aincraft-Kills",
				() -> formatCount(floorKills != null ? floorKills.getTotalKills() : 0L),
				() -> "Saison · Alle Ebenen"));
		progressEntries.add(StatEntry.of(StatIcon.BLUEPRINT, StatScope.SEASON, "Baupläne gefunden",
				() -> formatCount(safeFoundBlueprints()),
				() -> "Saison"));
		progressEntries.add(StatEntry.of(StatIcon.WAVE, StatScope.ALL_TIME, "Höchste Ebene",
				() -> highestFloor > 0 ? "Ebene " + formatCount(highestFloor) : "-",
				() -> "Allzeit-Rekord"));
		progressEntries.add(StatEntry.of(StatIcon.SHRED, StatScope.ALL_TIME, "Pergamentfetzen gefarmt",
				() -> formatCount(craftStats.paperShreds()),
				() -> "Aus Chat-Funden"));

		List<StatEntry> recordEntries = new ArrayList<>();
		recordEntries.add(StatEntry.of(StatIcon.COINS, StatScope.ALL_TIME, "Höchster Coins-Stand",
				() -> formatRecordValue(records.maxCoins()),
				() -> recordSubLine("Allzeit-Rekord", records.maxCoinsAtMs())));
		recordEntries.add(StatEntry.of(StatIcon.SOULS, StatScope.ALL_TIME, "Höchster Seelen-Stand",
				() -> formatRecordValue(records.maxSouls()),
				() -> recordSubLine("Allzeit-Rekord", records.maxSoulsAtMs())));
		recordEntries.add(StatEntry.of(StatIcon.CACTUS, StatScope.ALL_TIME, "Höchster Kaktus-Stand",
				() -> formatRecordValue(records.maxCactus()),
				() -> recordSubLine("Allzeit-Rekord", records.maxCactusAtMs())));

		List<StatCategory.Section> sections = new ArrayList<>();
		sections.add(new StatCategory.Section("Fortschritt & Baupläne", progressEntries));
		sections.add(new StatCategory.Section("Währungs-Rekorde", recordEntries));

		if (!perFloor.isEmpty()) {
			sections.add(new StatCategory.Section("Kills pro Ebene (Saison)", buildFloorKillEntries(perFloor)));
		}
		return new StatCategory("aincraft", "Aincraft", StatIcon.SWORD, sections);
	}

	static StatCategory materialsCategory() {
		StatRecords.Snapshot records = safeRecordsSnapshot();
		String sinceSub = sinceDateTag(records.seasonStartedAtMs());
		List<StatCategory.Section> sections = new ArrayList<>();

		sections.add(new StatCategory.Section(
				"Gefarmte Materialien",
				sinceSub,
				buildSortedCountEntries(
						records.seasonMaterials(),
						StatIcon.MATERIAL,
						StatScope.SEASON,
						"Noch keine Materialien gefarmt",
						"Zählt ab jetzt beim Farmen",
						"Saison",
						MAX_MATERIAL_ENTRIES)));

		sections.add(new StatCategory.Section(
				"Gefarmte Ressourcen",
				buildSortedCountEntries(
						records.seasonResources(),
						StatIcon.RESOURCE,
						StatScope.SEASON,
						"Noch keine Ressourcen gefarmt",
						"Farmzone, Amboss & Ofen",
						"Saison",
						MAX_MATERIAL_ENTRIES)));

		return new StatCategory("materials", "Materialien", StatIcon.CHEST, sections);
	}

	static StatCategory factoryCategory() {
		List<EssenceFarmPlanner.WaveData> waves = safeCandidateWaves();
		EssenceObservationSummary observations = readEssenceObservationSummary();

		List<StatEntry> entries = new ArrayList<>();
		entries.add(StatEntry.of(StatIcon.WAVE, StatScope.ALL_TIME, "Bekannte Wellen",
				() -> formatCount(waves.size()),
				() -> "Essenz-Farmplaner"));
		entries.add(StatEntry.of(StatIcon.FACTORY, StatScope.ALL_TIME, "Beobachtete Wellen",
				() -> formatCount(observations.observedWaves()),
				() -> "Aus gespeicherten Läufen"));
		entries.add(StatEntry.of(StatIcon.WAVE, StatScope.ALL_TIME, "Höchste beobachtete Welle",
				() -> observations.highestWave() > 0 ? "Welle " + formatCount(observations.highestWave()) : "-",
				() -> "Aus gespeicherten Läufen"));
		entries.add(StatEntry.of(StatIcon.ESSENCE, StatScope.ALL_TIME, "Erfasste Wellen-Läufe",
				() -> formatCount(observations.recordedRuns()),
				() -> "Essenz-Farmplaner"));

		return new StatCategory("factory", "Fabrik & Essenzen", StatIcon.FACTORY, List.of(
				new StatCategory.Section("Fabrik & Wellen", entries)
		));
	}

	static StatCategory farmworldCategory() {
		FarmworldCollectionsCollector farmCollections =
				collector("farmworld_collections", FarmworldCollectionsCollector.class);

		List<StatEntry> collectionEntries = List.of(
				StatEntry.of(StatIcon.COLLECTION, StatScope.SEASON, "Collections",
						() -> formatCount(farmCollections != null ? farmCollections.getTotalCollections() : 0L),
						() -> "Saison · Alle Zonen")
		);

		Map<String, Long> zones = readFarmworldZoneCollections();
		List<StatEntry> zoneEntries = buildSortedCountEntries(
				zones,
				StatIcon.PICKAXE,
				StatScope.SEASON,
				"Noch keine Zonen-Collections",
				"In Farmworld-Zonen sammeln",
				"Saison",
				MAX_LIST_ENTRIES);

		return new StatCategory("farmworld", "Farmworld", StatIcon.PICKAXE, List.of(
				new StatCategory.Section("Collections", collectionEntries),
				new StatCategory.Section("Collections pro Zone", zoneEntries)
		));
	}

	// ------------------------------------------------------------------ pure builders

	public static List<StatEntry> buildCraftSection(CraftStats stats, Integer smithLevel) {
		CraftStats safe = stats == null ? new CraftStats() : stats;
		List<StatEntry> entries = new ArrayList<>();
		entries.add(StatEntry.of(StatIcon.SMITH, StatScope.ALL_TIME, "Crafts",
				() -> formatCount(safe.crafts()),
				() -> "Alle hergestellten Items"));
		entries.add(StatEntry.of(StatIcon.SMITH, StatScope.ALL_TIME, "Sternmögliche Crafts",
				() -> formatCount(safe.starCrafts()),
				() -> "Ab Schmiede-Level 100"));
		entries.add(StatEntry.of(StatIcon.STAR, StatScope.ALL_TIME, "Sternengeschmiedet",
				() -> formatCount(safe.stars()),
				() -> "Ausgelöste Sterne"));
		entries.add(StatEntry.of(StatIcon.STAR, StatScope.ALL_TIME, "Sternquote",
				() -> safe.starCrafts() == 0L ? "-"
						: String.format(Locale.GERMANY, "%.2f %%", safe.starCraftRate() * 100.0),
				() -> safe.starCrafts() == 0L ? "Noch keine sternmöglichen Crafts"
						: formatCount(safe.starCraftStars()) + " / " + formatCount(safe.starCrafts())));
		if (smithLevel != null) {
			entries.add(StatEntry.of(StatIcon.SMITH, StatScope.SEASON, "Schmiede-Level",
					() -> formatCount(smithLevel),
					() -> "Schmiedeskill"));
		}
		return entries;
	}

	public static List<StatEntry> buildCraftItemsSection(CraftStats stats, int maxItems) {
		CraftStats safe = stats == null ? new CraftStats() : stats;
		Map<String, Long> items = safe.itemsByCount();
		if (items.isEmpty()) {
			return List.of(StatEntry.of(StatIcon.CRAFT_ITEM, StatScope.ALL_TIME, "Noch keine Items hergestellt",
					() -> "-", () -> "Beim Schmied herstellen"));
		}
		long total = Math.max(1L, safe.crafts());
		List<StatEntry> entries = new ArrayList<>(Math.min(items.size(), maxItems));
		int count = 0;
		for (Map.Entry<String, Long> entry : items.entrySet()) {
			if (count++ >= maxItems) {
				break;
			}
			String item = entry.getKey();
			long amount = entry.getValue();
			double share = (amount * 100.0) / total;
			entries.add(StatEntry.ofItem(item, StatIcon.CRAFT_ITEM, StatScope.ALL_TIME, item,
					() -> formatCount(amount),
					() -> String.format(Locale.GERMANY, "%.1f %% aller Crafts", share)));
		}
		return entries;
	}

	public static List<StatEntry> buildFloorKillEntries(Map<String, Long> floorKills) {
		if (floorKills == null || floorKills.isEmpty()) {
			return List.of();
		}
		List<Map.Entry<String, Long>> sorted = new ArrayList<>(floorKills.entrySet());
		sorted.sort(Comparator
				.<Map.Entry<String, Long>>comparingInt(e -> floorNumberOrder(e.getKey()))
				.thenComparing(Map.Entry::getKey));

		List<StatEntry> entries = new ArrayList<>(sorted.size());
		for (Map.Entry<String, Long> entry : sorted) {
			long kills = entry.getValue() == null ? 0L : entry.getValue();
			entries.add(StatEntry.of(StatIcon.SWORD, StatScope.SEASON, formatFloorLabel(entry.getKey()),
					() -> formatCount(kills),
					() -> "Saison"));
		}
		return entries;
	}

	public static List<StatEntry> buildSortedCountEntries(
			Map<String, Long> values,
			StatIcon icon,
			StatScope scope,
			String emptyLabel,
			String emptySubLine,
			String subTag,
			int maxEntries) {
		if (values == null || values.isEmpty()) {
			return List.of(StatEntry.of(icon, scope, emptyLabel, () -> "-", () -> emptySubLine));
		}
		List<Map.Entry<String, Long>> sorted = values.entrySet().stream()
				.filter(e -> e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null && e.getValue() > 0L)
				.sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
						.thenComparing(Map.Entry::getKey))
				.limit(maxEntries)
				.toList();
		if (sorted.isEmpty()) {
			return List.of(StatEntry.of(icon, scope, emptyLabel, () -> "-", () -> emptySubLine));
		}
		List<StatEntry> entries = new ArrayList<>(sorted.size());
		for (Map.Entry<String, Long> entry : sorted) {
			long amount = entry.getValue();
			String sub = amount >= 1000L
					? joinSubLine(subTag, formatAbbreviated(BigDecimal.valueOf(amount)))
					: subTag;
			entries.add(StatEntry.of(icon, scope, entry.getKey(), () -> formatCount(amount), () -> sub));
		}
		return entries;
	}

	// ------------------------------------------------------------------ pure formatting & parsing

	public static String formatCount(long value) {
		return NumberFormatting.formatNumberWithSeparator(value);
	}

	public static String formatAbbreviated(BigDecimal value) {
		return HudNumberSuffixUtility.formatAbbreviated(value);
	}

	public static String formatBigNumber(BigDecimal value) {
		if (value == null || value.signum() < 0) {
			return "-";
		}
		if (value.compareTo(BigDecimal.valueOf(1000L)) < 0) {
			return HudNumberSuffixUtility.formatWithSeparators(value.setScale(0, RoundingMode.HALF_UP));
		}
		return HudNumberSuffixUtility.formatAbbreviated(value);
	}

	public static String formatRecordValue(long value) {
		if (value <= 0L) {
			return "-";
		}
		return formatBigNumber(BigDecimal.valueOf(value));
	}

	public static String formatDate(long epochMs) {
		if (epochMs <= 0L) {
			return "-";
		}
		return DATE_FORMAT.format(Instant.ofEpochMilli(epochMs));
	}

	public static String sinceDateTag(long startEpochMs) {
		if (startEpochMs <= 0L) {
			return "";
		}
		return "seit " + DATE_FORMAT.format(Instant.ofEpochMilli(startEpochMs));
	}

	public static String formatDurationSeconds(long totalSeconds) {
		if (totalSeconds <= 0L) {
			return "0 Sek";
		}
		long hours = totalSeconds / 3600L;
		long minutes = (totalSeconds % 3600L) / 60L;
		long seconds = totalSeconds % 60L;
		if (hours > 0L) {
			return formatCount(hours) + " Std " + minutes + " Min";
		}
		if (minutes > 0L) {
			return minutes + " Min " + seconds + " Sek";
		}
		return seconds + " Sek";
	}

	public static String formatPlaytimeTicks(long ticks) {
		if (ticks <= 0L) {
			return "0 Min";
		}
		return formatDurationSeconds(ticks / 20L);
	}

	public static String formatFloorLabel(String rawFloor) {
		if (rawFloor == null || rawFloor.isBlank()) {
			return "Ebene";
		}
		int num = floorNumberOrder(rawFloor);
		if (num != Integer.MAX_VALUE) {
			return "Ebene " + num;
		}
		return rawFloor;
	}

	public static int floorNumberOrder(String rawFloor) {
		if (rawFloor == null) {
			return Integer.MAX_VALUE;
		}
		Matcher matcher = FLOOR_NUMBER_PATTERN.matcher(rawFloor);
		if (matcher.find()) {
			try {
				return Integer.parseInt(matcher.group(1));
			} catch (NumberFormatException e) {
				LOGGER.debug("Invalid floor number in '{}'", rawFloor, e);
			}
		}
		return Integer.MAX_VALUE;
	}

	public static int maxFloorFromMap(Map<String, Long> perFloor) {
		if (perFloor == null || perFloor.isEmpty()) {
			return 0;
		}
		int best = 0;
		for (Map.Entry<String, Long> entry : perFloor.entrySet()) {
			int floor = floorNumberOrder(entry.getKey());
			if (floor != Integer.MAX_VALUE && floor > best) {
				best = floor;
			}
		}
		return best;
	}

	/** Sums persisted playtime ticks for {@code playerUuid} from {@code playtime.json} contents. */
	public static long parsePlaytimeTicksFromJson(String json, String playerUuid) {
		if (json == null || json.isBlank() || playerUuid == null || playerUuid.isBlank()) {
			return 0L;
		}
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			if (!root.has("counters") || !root.get("counters").isJsonObject()) {
				return 0L;
			}
			String prefix = playerUuid + ":";
			long totalTicks = 0L;
			for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("counters").entrySet()) {
				if (entry.getKey().startsWith(prefix) && entry.getValue().isJsonObject()) {
					JsonObject counter = entry.getValue().getAsJsonObject();
					if (counter.has("ticks") && counter.get("ticks").isJsonPrimitive()) {
						totalTicks += Math.max(0L, counter.get("ticks").getAsLong());
					}
				}
			}
			return totalTicks;
		} catch (Exception e) {
			LOGGER.warn("Could not parse playtime.json", e);
			return 0L;
		}
	}

	/** Parses card and statue entry counts from {@code cards_statues_levels.json}. */
	public static int[] parseCardsStatuesCountsFromJson(String json) {
		if (json == null || json.isBlank()) {
			return new int[]{0, 0};
		}
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			int cards = root.has("cards") && root.get("cards").isJsonObject()
					? root.getAsJsonObject("cards").size() : 0;
			int statues = root.has("statues") && root.get("statues").isJsonObject()
					? root.getAsJsonObject("statues").size() : 0;
			return new int[]{cards, statues};
		} catch (Exception e) {
			LOGGER.warn("Could not parse cards_statues_levels.json", e);
			return new int[]{0, 0};
		}
	}

	/** Parses per-zone collection counts from {@code farmworld-collections.json}, stripping brackets. */
	public static Map<String, Long> parseFarmworldCollectionsFromJson(String json) {
		if (json == null || json.isBlank()) {
			return Map.of();
		}
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			Map<String, Long> result = new LinkedHashMap<>();
			for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
				if (!entry.getValue().isJsonPrimitive()) {
					continue;
				}
				long value = entry.getValue().getAsLong();
				if (value <= 0L) {
					continue;
				}
				String zone = stripBrackets(entry.getKey());
				if (!zone.isEmpty()) {
					result.merge(zone, value, Long::sum);
				}
			}
			return result;
		} catch (Exception e) {
			LOGGER.warn("Could not parse farmworld-collections.json", e);
			return Map.of();
		}
	}

	/** Summarizes observed factory wave data from {@code essence_farm_observations.json}. */
	public static EssenceObservationSummary parseEssenceObservationsFromJson(String json) {
		if (json == null || json.isBlank()) {
			return new EssenceObservationSummary(0, 0, 0);
		}
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			if (!root.has("waves") || !root.get("waves").isJsonArray()) {
				return new EssenceObservationSummary(0, 0, 0);
			}
			JsonArray waves = root.getAsJsonArray("waves");
			int observedCount = 0;
			int highestWave = 0;
			int totalRuns = 0;
			for (JsonElement element : waves) {
				if (!element.isJsonObject()) {
					continue;
				}
				JsonObject obj = element.getAsJsonObject();
				observedCount++;
				if (obj.has("wave") && obj.get("wave").isJsonPrimitive()) {
					highestWave = Math.max(highestWave, obj.get("wave").getAsInt());
				}
				int cycles = obj.has("recentCycles") && obj.get("recentCycles").isJsonArray()
						? obj.getAsJsonArray("recentCycles").size() : 0;
				int recent = obj.has("recent") && obj.get("recent").isJsonArray()
						? obj.getAsJsonArray("recent").size() : 0;
				totalRuns += Math.max(cycles, recent);
			}
			return new EssenceObservationSummary(observedCount, highestWave, totalRuns);
		} catch (Exception e) {
			LOGGER.warn("Could not parse essence_farm_observations.json", e);
			return new EssenceObservationSummary(0, 0, 0);
		}
	}

	// ------------------------------------------------------------------ safe live accessors

	private static StatRecords.Snapshot safeRecordsSnapshot() {
		try {
			return StatRecords.currentSnapshot();
		} catch (Exception e) {
			LOGGER.warn("Failed to read StatRecords", e);
			return new StatRecords.Snapshot(0L, 0L, 0L, 0L, 0L, 0L, 0, 0L, Map.of(), Map.of());
		}
	}

	private static CraftStats safeCraftStats() {
		try {
			return CraftTracker.stats();
		} catch (Exception e) {
			LOGGER.warn("Failed to read CraftTracker stats", e);
			return new CraftStats();
		}
	}

	private static Integer safeSmithLevel() {
		try {
			Minecraft client = Minecraft.getInstance();
			return client != null ? SmithSkillCollector.currentLevel(client) : null;
		} catch (Exception e) {
			LOGGER.debug("Failed to read smith level", e);
			return null;
		}
	}

	private static int safeFoundBlueprints() {
		try {
			return BPViewerUtility.getInstance().getFoundBlueprintsCount();
		} catch (Exception e) {
			LOGGER.debug("BPViewerUtility unavailable while reading found blueprints", e);
			return 0;
		}
	}

	private static List<EssenceFarmPlanner.WaveData> safeCandidateWaves() {
		try {
			EssenceFarmData.load();
			return EssenceFarmData.candidateWaves();
		} catch (Exception e) {
			LOGGER.warn("Failed to load essence farm wave data", e);
			return List.of();
		}
	}

	private static <T extends DataCollector> T collector(String key, Class<T> type) {
		try {
			DataCollector raw = LeaderboardManager.getInstance().getCollector(key);
			return type.isInstance(raw) ? type.cast(raw) : null;
		} catch (Exception e) {
			LOGGER.debug("Collector '{}' unavailable", key, e);
			return null;
		}
	}

	private static long readCurrentPlayerPlaytimeTicks() {
		try {
			Minecraft client = Minecraft.getInstance();
			if (client == null || client.player == null) {
				return 0L;
			}
			Path file = CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve("playtime.json");
			if (!Files.exists(file)) {
				return 0L;
			}
			String json = Files.readString(file, StandardCharsets.UTF_8);
			return parsePlaytimeTicksFromJson(json, client.player.getUUID().toString());
		} catch (Exception e) {
			LOGGER.debug("Failed to read playtime.json", e);
			return 0L;
		}
	}

	private static int[] readCardsAndStatuesCounts() {
		try {
			Path file = CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve("cards_statues_levels.json");
			if (!Files.exists(file)) {
				return new int[]{0, 0};
			}
			String json = Files.readString(file, StandardCharsets.UTF_8);
			return parseCardsStatuesCountsFromJson(json);
		} catch (Exception e) {
			LOGGER.debug("Failed to read cards_statues_levels.json", e);
			return new int[]{0, 0};
		}
	}

	private static Map<String, Long> readFarmworldZoneCollections() {
		try {
			Path file = CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve("farmworld-collections.json");
			if (!Files.exists(file)) {
				return Map.of();
			}
			String json = Files.readString(file, StandardCharsets.UTF_8);
			return parseFarmworldCollectionsFromJson(json);
		} catch (Exception e) {
			LOGGER.debug("Failed to read farmworld-collections.json", e);
			return Map.of();
		}
	}

	private static EssenceObservationSummary readEssenceObservationSummary() {
		try {
			Path file = CCLiveUtilities.getConfigDir().resolve("cclive-utilities")
					.resolve("essence_farm_observations.json");
			if (!Files.exists(file)) {
				return new EssenceObservationSummary(0, 0, 0);
			}
			String json = Files.readString(file, StandardCharsets.UTF_8);
			return parseEssenceObservationsFromJson(json);
		} catch (Exception e) {
			LOGGER.debug("Failed to read essence_farm_observations.json", e);
			return new EssenceObservationSummary(0, 0, 0);
		}
	}

	private static String recordSubLine(String baseLabel, long recordedAtMs) {
		if (recordedAtMs <= 0L) {
			return baseLabel;
		}
		return joinSubLine(baseLabel, formatDate(recordedAtMs));
	}

	private static String stripBrackets(String text) {
		if (text == null) {
			return "";
		}
		String trimmed = text.trim();
		if (trimmed.length() >= 2 && trimmed.startsWith("[") && trimmed.endsWith("]")) {
			return trimmed.substring(1, trimmed.length() - 1).trim();
		}
		return trimmed;
	}

	private static String joinSubLine(String... parts) {
		StringBuilder sb = new StringBuilder();
		for (String part : parts) {
			if (part == null || part.isBlank()) {
				continue;
			}
			if (sb.length() > 0) {
				sb.append(" · ");
			}
			sb.append(part);
		}
		return sb.toString();
	}
}
