package net.felix.utilities.Overall.stats;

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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilities;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.Community.leaderboards.LeaderboardManager;
import net.felix.Community.leaderboards.collectors.CoinCollector;
import net.felix.Community.leaderboards.collectors.DataCollector;
import net.felix.Community.leaderboards.collectors.FarmworldCollectionsCollector;
import net.felix.Community.leaderboards.collectors.FloorKillsCollector;
import net.felix.Community.leaderboards.collectors.FloorProgressCollector;
import net.felix.Community.leaderboards.collectors.RareMobCollector;
import net.felix.Community.leaderboards.collectors.SmithSkillCollector;
import net.felix.utilities.Aincraft.blueprints.viewer.BPViewerUtility;
import net.felix.utilities.Aincraft.cointracker.CoinTrackerUtility;
import net.felix.utilities.Aincraft.kills.KillsUtility;
import net.felix.utilities.Aincraft.materials.tracker.ActionBarData;
import net.felix.utilities.Aincraft.materials.tracker.MaterialRateUtility;
import net.felix.utilities.Aincraft.shreds.ShredTracker;
import net.felix.utilities.Factory.essencefarm.EssenceFarmData;
import net.felix.utilities.Factory.essencefarm.EssenceFarmPlanner;
import net.felix.utilities.Factory.essencefarm.EssenceFarmTracker;
import net.felix.utilities.Factory.essencefarm.EssenceTierTable;
import net.felix.utilities.Factory.factorylevel.FactoryLevelTracker;
import net.felix.utilities.Factory.wave.WaveUtility;
import net.felix.utilities.Farmworld.collections.tracker.CollectionTracker;
import net.felix.utilities.Farmworld.miningxp.tracker.MiningLumberjackTracker;
import net.felix.utilities.Farmworld.miningxp.tracker.SkillXpData;
import net.felix.utilities.Other.hud.HudNumberSuffixUtility;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Other.util.NumberFormatting;
import net.felix.utilities.Overall.clipboard.collector.ClipboardPaperShredsCollector;
import net.felix.utilities.Overall.clipboard.storage.CollectedMaterialsResourcesStorage;
import net.felix.utilities.Overall.crafting.CraftStats;
import net.felix.utilities.Overall.crafting.CraftTracker;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registers all built-in {@link StatCategory} providers and provides pure formatting and section builders.
 */
public final class StatProviders {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/stats");
	private static final Pattern FLOOR_NUMBER_PATTERN = Pattern.compile("(\\d+)");
	private static final DateTimeFormatter SINCE_FORMAT =
			DateTimeFormatter.ofPattern("dd.MM. HH:mm", Locale.GERMANY).withZone(ZoneId.systemDefault());
	private static final int MAX_LIST_ENTRIES = 30;
	private static final int MAX_ESSENCE_TIER = 6;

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
	}

	// ------------------------------------------------------------------ categories

	static StatCategory overviewCategory() {
		CraftStats craftStats = safeCraftStats();
		FloorKillsCollector floorKills = collector("floor_kills", FloorKillsCollector.class);
		RareMobCollector rareMobs = collector("rare_mobs", RareMobCollector.class);
		FarmworldCollectionsCollector farmCollections =
				collector("farmworld_collections", FarmworldCollectionsCollector.class);
		CoinCollector coinCollector = collector("coins", CoinCollector.class);

		List<StatEntry> summary = new ArrayList<>();
		summary.add(StatEntry.of(StatIcon.SMITH, "Crafts",
				() -> formatCount(craftStats.crafts()),
				() -> "Gesamt · " + formatCount(craftStats.stars()) + " Sternengeschmiedet"));
		summary.add(StatEntry.of(StatIcon.SHRED, "Pergamentfetzen",
				() -> formatCount(craftStats.paperShreds()),
				() -> {
					long stored = safeStoredShreds();
					return stored > 0 ? "Gesamt · Lager: " + formatCount(stored) : "Gesamt (Chat)";
				}));
		summary.add(StatEntry.of(StatIcon.SWORD, "Aincraft-Kills",
				() -> formatCount(floorKills != null ? floorKills.getTotalKills() : 0L),
				() -> {
					int session = KillsUtility.getNewKills();
					long rare = rareMobs != null ? rareMobs.getRareMobKills() : 0L;
					return "Gesamt (Saison) · Sitzung +" + formatCount(session)
							+ (rare > 0 ? " · Rare " + formatCount(rare) : "");
				}));
		summary.add(StatEntry.of(StatIcon.COINS, "Aktuelle Coins",
				() -> resolveCoinsValue(coinCollector),
				() -> {
					BigDecimal gained = CoinTrackerUtility.getGainedCoinsExact();
					if (gained != null && gained.signum() > 0) {
						return "Sitzung +" + formatBigNumber(gained);
					}
					return CoinTrackerUtility.isTracking() ? "Sitzung aktiv" : "Gesamt (/cc coins / HUD)";
				}));
		summary.add(StatEntry.of(StatIcon.BLUEPRINT, "Baupläne gefunden",
				() -> formatCount(safeFoundBlueprints()),
				() -> "Gesamt"));
		summary.add(StatEntry.of(StatIcon.COLLECTION, "Farmworld Collections",
				() -> formatCount(farmCollections != null ? farmCollections.getTotalCollections() : 0L),
				() -> "Gesamt (alle Zonen)"));
		summary.add(StatEntry.of(StatIcon.CARDS, "Karten & Statuen",
				() -> {
					int[] counts = readCardsAndStatuesCounts();
					return formatCount(counts[0]) + " / " + formatCount(counts[1]);
				},
				() -> "Gesamt (Karten / Statuen)"));
		summary.add(StatEntry.of(StatIcon.TIME, "Spielzeit",
				() -> formatPlaytimeTicks(readCurrentPlayerPlaytimeTicks()),
				() -> "Gesamt (gespeichert)"));

		return new StatCategory("overview", "Übersicht", StatIcon.OVERVIEW, List.of(
				new StatCategory.Section("Mod-Überblick", summary)
		));
	}

	static StatCategory smithCategory() {
		CraftStats craftStats = safeCraftStats();
		List<StatCategory.Section> sections = new ArrayList<>();
		sections.add(new StatCategory.Section("Schmied (Gesamt)", buildCraftSection(craftStats, safeSmithLevel())));
		sections.add(new StatCategory.Section("Hergestellte Items", buildCraftItemsSection(craftStats, MAX_LIST_ENTRIES)));
		return new StatCategory("smith", "Schmied", StatIcon.SMITH, sections);
	}

	static StatCategory aincraftCategory() {
		CraftStats craftStats = safeCraftStats();
		FloorKillsCollector floorKills = collector("floor_kills", FloorKillsCollector.class);
		RareMobCollector rareMobs = collector("rare_mobs", RareMobCollector.class);
		FloorProgressCollector floorProgress = collector("floors", FloorProgressCollector.class);
		CoinCollector coinCollector = collector("coins", CoinCollector.class);

		List<StatEntry> killEntries = new ArrayList<>();
		killEntries.add(StatEntry.of(StatIcon.SWORD, "Sitzungs-Kills",
				() -> formatCount(KillsUtility.getNewKills()),
				() -> {
					RateDisplayUnit unit = safeRateUnit(() -> CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityRateUnit);
					String rate = formatRate(KillsUtility.getCurrentKPM(), unit);
					return joinSubLine("Sitzung", rate, sinceTag(KillsUtility.getSessionStartTime()));
				}));
		killEntries.add(StatEntry.of(StatIcon.SKULL, "Ebene-Kills (Bossbar)",
				() -> formatCount(KillsUtility.getTotalKills()),
				() -> {
					int needed = KillsUtility.getKillsUntilNextLevel();
					String floor = floorKills != null && floorKills.getCurrentFloorName() != null
							? formatFloorLabel(floorKills.getCurrentFloorName()) : "";
					if (needed >= 0) {
						return joinSubLine(floor, "Nächste Ebene: " + formatCount(needed));
					}
					return floor.isEmpty() ? "Aktuelle Ebene" : floor;
				}));
		killEntries.add(StatEntry.of(StatIcon.SWORD, "Gesamt-Kills (Saison)",
				() -> formatCount(floorKills != null ? floorKills.getTotalKills() : 0L),
				() -> "Gesamt über alle Ebenen"));
		killEntries.add(StatEntry.of(StatIcon.SKULL, "Rare-Mob-Kills",
				() -> formatCount(rareMobs != null ? rareMobs.getRareMobKills() : 0L),
				() -> "Sitzung"));
		killEntries.add(StatEntry.of(StatIcon.BLUEPRINT, "Baupläne gefunden",
				() -> formatCount(safeFoundBlueprints()),
				() -> {
					String curFloor = floorProgress != null ? floorProgress.getCurrentFloor() : null;
					if (curFloor != null && !curFloor.isBlank()) {
						Long timeMs = floorProgress.getCurrentFloorTime();
						String time = timeMs != null && timeMs > 0 ? formatDurationSeconds(timeMs / 1000L) : "";
						return joinSubLine("Gesamt", formatFloorLabel(curFloor), time);
					}
					return "Gesamt";
				}));

		List<StatEntry> coinEntries = new ArrayList<>();
		coinEntries.add(StatEntry.of(StatIcon.COINS, "Aktuelle Coins",
				() -> resolveCoinsValue(coinCollector),
				() -> CoinTrackerUtility.isTracking() ? "Sitzung (HUD)" : "Gesamt (/cc coins)"));
		coinEntries.add(StatEntry.of(StatIcon.COINS, "Coins gewonnen",
				() -> {
					BigDecimal gained = CoinTrackerUtility.getGainedCoinsExact();
					return gained != null && gained.signum() > 0 ? "+" + formatBigNumber(gained) : "0";
				},
				() -> {
					RateDisplayUnit unit = safeRateUnit(() -> CCLiveUtilitiesConfig.HANDLER.instance().coinTrackerRateUnit);
					String rate = formatBigNumberRate(CoinTrackerUtility.getCoinsPerMinute(), unit);
					return joinSubLine("Sitzung", rate, sinceTag(CoinTrackerUtility.getSessionStartTime()));
				}));
		coinEntries.add(StatEntry.of(StatIcon.SOULS, "Seelen",
				() -> resolveHudOrStoredOther(
						CoinTrackerUtility.getCurrentSoulsDisplay(),
						CoinTrackerUtility.getCurrentSouls(),
						CollectedMaterialsResourcesStorage.OTHER_SEELEN),
				() -> CoinTrackerUtility.getCurrentSouls() >= 0 ? "Sitzung (HUD)" : "Gespeichert"));
		coinEntries.add(StatEntry.of(StatIcon.CACTUS, "Kaktus",
				() -> resolveHudOrStoredOther(
						CoinTrackerUtility.getCurrentCactusDisplay(),
						CoinTrackerUtility.getCurrentCactus(),
						CollectedMaterialsResourcesStorage.OTHER_KAKTUS),
				() -> CoinTrackerUtility.getCurrentCactus() >= 0 ? "Sitzung (HUD)" : "Gespeichert"));

		List<StatEntry> shredEntries = buildShredEntries(
				craftStats.paperShreds(),
				safeStoredShreds(),
				ShredTracker.getSessionShreds(),
				ShredTracker.getSessionBlueprints(),
				ShredTracker.getShredsPerMinute(),
				ShredTracker.getSessionStartMs(),
				safeRateUnit(() -> CCLiveUtilitiesConfig.HANDLER.instance().shredTrackerRateUnit));

		List<StatCategory.Section> sections = new ArrayList<>();
		sections.add(new StatCategory.Section("Kills & Baupläne", killEntries));
		sections.add(new StatCategory.Section("Coins, Seelen & Kaktus", coinEntries));
		sections.add(new StatCategory.Section("Pergamentfetzen", shredEntries));

		Map<String, Long> perFloor = floorKills != null ? floorKills.getAllFloorKills() : Map.of();
		if (!perFloor.isEmpty()) {
			sections.add(new StatCategory.Section("Kills pro Ebene (Saison)", buildFloorKillEntries(perFloor)));
		}
		return new StatCategory("aincraft", "Aincraft", StatIcon.SWORD, sections);
	}

	static StatCategory materialsCategory() {
		List<StatCategory.Section> sections = new ArrayList<>();

		List<StatEntry> sessionEntries = buildSessionMaterialEntries(
				ActionBarData.getSortedMaterialNames(),
				ActionBarData.getMaterials(),
				MaterialRateUtility.getSessionSnapshots(),
				safeRateUnit(() -> CCLiveUtilitiesConfig.HANDLER.instance().materialTrackerRateUnit));
		sections.add(new StatCategory.Section("Aktive Ebene (Sitzung)", sessionEntries));

		Map<String, Long> storedMaterials = safeMap(() -> CollectedMaterialsResourcesStorage.getAllMaterials());
		sections.add(new StatCategory.Section("Gesammelte Materialien (Gesamt)",
				buildSortedStorageEntries(storedMaterials, StatIcon.MATERIAL,
						"Noch keine Materialien im Lager erfasst", "Gesamt (Lager)", MAX_LIST_ENTRIES)));

		Map<String, Long> storedResources = safeMap(() -> CollectedMaterialsResourcesStorage.getAllResources());
		sections.add(new StatCategory.Section("Farmworld-Ressourcen (Gesamt)",
				buildSortedStorageEntries(storedResources, StatIcon.RESOURCE,
						"Noch keine Ressourcen im Lager erfasst", "Gesamt (Lager)", MAX_LIST_ENTRIES)));

		return new StatCategory("materials", "Materialien", StatIcon.CHEST, sections);
	}

	static StatCategory factoryCategory() {
		List<StatEntry> liveEntries = new ArrayList<>();
		liveEntries.add(StatEntry.of(StatIcon.FACTORY, "Fabrik-Status",
				() -> FactoryLevelTracker.isInFactory() ? "In der Fabrik" : "Nicht aktiv",
				() -> {
					Minecraft client = Minecraft.getInstance();
					if (FactoryLevelTracker.isInFactory() && client != null && client.player != null) {
						return "Fabrik-Level " + formatCount(client.player.experienceLevel);
					}
					return "Sitzung";
				}));
		liveEntries.add(StatEntry.of(StatIcon.WAVE, "Aktuelle Welle",
				() -> {
					int wave = WaveUtility.getCurrentWave();
					return wave > 0 ? formatCount(wave) : "-";
				},
				() -> "Sitzung"));
		liveEntries.add(StatEntry.of(StatIcon.ESSENCE, "Essenz-Dropchance",
				() -> {
					double pct = safeDropChancePercent();
					return Double.isNaN(pct) ? "-" : String.format(Locale.GERMANY, "%.0f %%", pct);
				},
				() -> String.format(Locale.GERMANY, "Multiplikator: x%.2f", safeDropMultiplier())));

		List<EssenceFarmPlanner.WaveData> waves = safeCandidateWaves();
		liveEntries.add(StatEntry.of(StatIcon.WAVE, "Bekannte Wellen",
				() -> formatCount(waves.size()),
				() -> "Essenz-Farmplaner"));

		List<StatEntry> essenceEntries = buildEssenceStorageEntries(waves, EssenceFarmData.tiers());

		return new StatCategory("factory", "Fabrik & Essenzen", StatIcon.FACTORY, List.of(
				new StatCategory.Section("Fabrik (Live)", liveEntries),
				new StatCategory.Section("Essenz-Lager (Gesamt)", essenceEntries)
		));
	}

	static StatCategory farmworldCategory() {
		FarmworldCollectionsCollector farmCollections =
				collector("farmworld_collections", FarmworldCollectionsCollector.class);

		List<StatEntry> collectionEntries = new ArrayList<>();
		collectionEntries.add(StatEntry.of(StatIcon.COLLECTION, "Collections Gesamt",
				() -> formatCount(farmCollections != null ? farmCollections.getTotalCollections() : 0L),
				() -> "Gesamt (alle Zonen)"));
		collectionEntries.add(StatEntry.of(StatIcon.COLLECTION, "Sitzungs-Blöcke",
				() -> formatCount(CollectionTracker.sessionBlocks),
				() -> {
					RateDisplayUnit unit = safeRateUnit(() -> CCLiveUtilitiesConfig.HANDLER.instance().resourceTrackerRateUnit);
					String rate = formatRate(CollectionTracker.blocksPerMinute, unit);
					return joinSubLine("Sitzung", rate, sinceTag(CollectionTracker.sessionStartTime));
				}));
		collectionEntries.add(StatEntry.of(StatIcon.COLLECTION, "Bis nächste Collection",
				() -> CollectionTracker.blocksNeededForNextCollection > 0
						? formatCount(CollectionTracker.blocksNeededForNextCollection) : "-",
				() -> CollectionTracker.biomDetected ? "Biom erkannt" : "Kein Biom aktiv"));

		RateDisplayUnit skillUnit = safeRateUnit(() -> CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackRateUnit);
		List<StatEntry> skillEntries = List.of(
				buildSkillEntry("Bergbau", StatIcon.PICKAXE, MiningLumberjackTracker.miningXp, skillUnit),
				buildSkillEntry("Holzfäller", StatIcon.AXE, MiningLumberjackTracker.lumberjackXp, skillUnit)
		);

		return new StatCategory("farmworld", "Farmworld", StatIcon.PICKAXE, List.of(
				new StatCategory.Section("Collections", collectionEntries),
				new StatCategory.Section("Berufe (Sitzung)", skillEntries)
		));
	}

	// ------------------------------------------------------------------ pure builders

	public static List<StatEntry> buildCraftSection(CraftStats stats, Integer smithLevel) {
		CraftStats safe = stats == null ? new CraftStats() : stats;
		List<StatEntry> entries = new ArrayList<>();
		entries.add(StatEntry.of(StatIcon.SMITH, "Crafts",
				() -> formatCount(safe.crafts()),
				() -> "Gesamt"));
		entries.add(StatEntry.of(StatIcon.SMITH, "Sternmögliche Crafts",
				() -> formatCount(safe.starCrafts()),
				() -> "Gesamt (ab Schmiede-Level 100)"));
		entries.add(StatEntry.of(StatIcon.STAR, "Sternengeschmiedet",
				() -> formatCount(safe.stars()),
				() -> "Gesamt"));
		entries.add(StatEntry.of(StatIcon.STAR, "Sternquote",
				() -> safe.starCrafts() == 0L ? "-"
						: String.format(Locale.GERMANY, "%.2f %%", safe.starCraftRate() * 100.0),
				() -> safe.starCrafts() == 0L ? "Noch keine sternmöglichen Crafts"
						: formatCount(safe.starCraftStars()) + " / " + formatCount(safe.starCrafts())));
		if (smithLevel != null) {
			entries.add(StatEntry.of(StatIcon.SMITH, "Schmiede-Level",
					() -> formatCount(smithLevel),
					() -> "Aktuell (Tab-Liste)"));
		}
		return entries;
	}

	public static List<StatEntry> buildCraftItemsSection(CraftStats stats, int maxItems) {
		CraftStats safe = stats == null ? new CraftStats() : stats;
		Map<String, Long> items = safe.itemsByCount();
		if (items.isEmpty()) {
			return List.of(StatEntry.of(StatIcon.CRAFT_ITEM, "Noch keine Items hergestellt",
					() -> "-", () -> "Gesamt"));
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
			entries.add(StatEntry.of(StatIcon.CRAFT_ITEM, item,
					() -> formatCount(amount),
					() -> String.format(Locale.GERMANY, "Gesamt · %.1f %% aller Crafts", share)));
		}
		return entries;
	}

	public static List<StatEntry> buildShredEntries(
			long totalChatShreds,
			long storedShreds,
			long sessionShreds,
			long sessionBlueprints,
			double sessionPerMinute,
			long sessionStartMs,
			RateDisplayUnit rateUnit) {
		RateDisplayUnit unit = RateDisplayUnit.orDefault(rateUnit);
		List<StatEntry> entries = new ArrayList<>();
		entries.add(StatEntry.of(StatIcon.SHRED, "Pergamentfetzen gefarmt",
				() -> formatCount(totalChatShreds),
				() -> "Gesamt (Chat)"));
		entries.add(StatEntry.of(StatIcon.SHRED, "Fetzen im Lager",
				() -> formatCount(storedShreds),
				() -> "Gespeichert"));
		entries.add(StatEntry.of(StatIcon.SHRED, "Fetzen (Sitzung)",
				() -> formatCount(sessionShreds),
				() -> {
					String rate = formatRate(sessionPerMinute, unit);
					String bps = formatCount(sessionBlueprints) + " Baupläne";
					return joinSubLine("Sitzung (Schätzung)", rate, bps, sinceTag(sessionStartMs));
				}));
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
			entries.add(StatEntry.of(StatIcon.SWORD, formatFloorLabel(entry.getKey()),
					() -> formatCount(kills),
					() -> "Gesamt (Saison)"));
		}
		return entries;
	}

	static List<StatEntry> buildSessionMaterialEntries(
			List<String> sortedNames,
			Map<String, Integer> currentAmounts,
			List<MaterialRateUtility.MaterialSessionSnapshot> snapshots,
			RateDisplayUnit rateUnit) {
		if (sortedNames == null || sortedNames.isEmpty()) {
			return List.of(StatEntry.of(StatIcon.MATERIAL, "Keine aktiven Sitzungs-Materialien",
					() -> "-", () -> "Auf einer Aincraft-Ebene aktiv"));
		}
		RateDisplayUnit unit = RateDisplayUnit.orDefault(rateUnit);
		Map<String, MaterialRateUtility.MaterialSessionSnapshot> byName = new LinkedHashMap<>();
		if (snapshots != null) {
			for (MaterialRateUtility.MaterialSessionSnapshot snap : snapshots) {
				byName.put(snap.name().toLowerCase(Locale.ROOT), snap);
			}
		}
		List<StatEntry> entries = new ArrayList<>(sortedNames.size());
		for (String name : sortedNames) {
			int amount = currentAmounts.getOrDefault(name, 0);
			MaterialRateUtility.MaterialSessionSnapshot snap = byName.get(name.toLowerCase(Locale.ROOT));
			String sub = snap == null
					? "Sitzung"
					: joinSubLine("Sitzung", "+" + formatCount(snap.gained()), formatRate(snap.perMinute(), unit));
			entries.add(StatEntry.of(StatIcon.MATERIAL, name, () -> formatCount(amount), () -> sub));
		}
		return entries;
	}

	static List<StatEntry> buildSortedStorageEntries(
			Map<String, Long> values,
			StatIcon icon,
			String emptyLabel,
			String subTag,
			int maxEntries) {
		if (values == null || values.isEmpty()) {
			return List.of(StatEntry.of(icon, emptyLabel, () -> "-", () -> subTag));
		}
		List<Map.Entry<String, Long>> sorted = values.entrySet().stream()
				.filter(e -> e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null && e.getValue() > 0L)
				.sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
						.thenComparing(Map.Entry::getKey))
				.limit(maxEntries)
				.toList();
		if (sorted.isEmpty()) {
			return List.of(StatEntry.of(icon, emptyLabel, () -> "-", () -> subTag));
		}
		List<StatEntry> entries = new ArrayList<>(sorted.size());
		for (Map.Entry<String, Long> entry : sorted) {
			long amount = entry.getValue();
			String sub = amount >= 1000L
					? subTag + " · " + formatAbbreviated(BigDecimal.valueOf(amount))
					: subTag;
			entries.add(StatEntry.of(icon, entry.getKey(), () -> formatCount(amount), () -> sub));
		}
		return entries;
	}

	private static List<StatEntry> buildEssenceStorageEntries(
			List<EssenceFarmPlanner.WaveData> waves, EssenceTierTable tiers) {
		if (tiers == null || waves == null || waves.isEmpty()) {
			return List.of(StatEntry.of(StatIcon.ESSENCE, "Noch keine Essenz-Daten",
					() -> "-", () -> "Essenzbeutel öffnen"));
		}
		Set<String> mobTypes = new LinkedHashSet<>();
		for (EssenceFarmPlanner.WaveData wave : waves) {
			if (wave.counts() == null) {
				continue;
			}
			for (String mobName : wave.counts().keySet()) {
				String type = tiers.typeForName(mobName);
				if (type != null) {
					mobTypes.add(type);
				}
			}
		}
		Map<String, Long> stored = new LinkedHashMap<>();
		long totalEssences = 0L;
		for (String type : mobTypes) {
			for (int tier = 1; tier <= MAX_ESSENCE_TIER; tier++) {
				String bagKey = tiers.bagKey(type, tier);
				if (bagKey == null) {
					continue;
				}
				long amount = safeEssenceAmount(bagKey);
				if (amount > 0L) {
					stored.put(tiers.displayName(type, tier), amount);
					totalEssences += amount;
				}
			}
		}
		if (stored.isEmpty()) {
			return List.of(StatEntry.of(StatIcon.ESSENCE, "Keine Essenzen gespeichert",
					() -> "0", () -> "Essenzbeutel im Spiel öffnen"));
		}
		List<StatEntry> entries = new ArrayList<>();
		long finalTotal = totalEssences;
		entries.add(StatEntry.of(StatIcon.ESSENCE, "Essenzen gesamt",
				() -> formatCount(finalTotal),
				() -> "Gesamt (Essenzbeutel)"));
		entries.addAll(buildSortedStorageEntries(stored, StatIcon.ESSENCE,
				"Keine Essenzen gespeichert", "Gesamt", MAX_LIST_ENTRIES));
		return entries;
	}

	private static StatEntry buildSkillEntry(String title, StatIcon icon, SkillXpData data, RateDisplayUnit unit) {
		if (data == null) {
			return StatEntry.of(icon, title, () -> "-", () -> "Sitzung");
		}
		return StatEntry.of(icon, title,
				() -> data.level > 0 ? "Level " + formatCount(data.level) : "-",
				() -> {
					String xpPart = data.requiredXp > 0
							? formatCount(data.currentXp) + " / " + formatCount(data.requiredXp) + " XP"
							: (data.currentXp > 0 ? formatCount(data.currentXp) + " XP" : "Keine Tab-Daten");
					String rate = data.xpPerMinute > 0.0
							? formatRate(data.xpPerMinute, unit) + " XP"
							: "";
					return joinSubLine("Sitzung", xpPart, rate);
				});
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

	public static String formatRate(double perMinute, RateDisplayUnit unit) {
		RateDisplayUnit u = RateDisplayUnit.orDefault(unit);
		double val = u.fromPerMinute(Math.max(0.0, perMinute));
		if (val <= 0.0) {
			return "0" + u.suffix();
		}
		if (val >= 1000.0) {
			return HudNumberSuffixUtility.formatAbbreviated(BigDecimal.valueOf(Math.round(val))) + u.suffix();
		}
		return NumberFormatting.formatDoubleWithSeparator(val) + u.suffix();
	}

	public static String formatBigNumberRate(double perMinute, RateDisplayUnit unit) {
		RateDisplayUnit u = RateDisplayUnit.orDefault(unit);
		double val = u.fromPerMinute(Math.max(0.0, perMinute));
		if (val <= 0.0) {
			return "0" + u.suffix();
		}
		return formatBigNumber(BigDecimal.valueOf(Math.round(val))) + u.suffix();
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

	public static String sinceTag(long startEpochMs) {
		if (startEpochMs <= 0L) {
			return "";
		}
		return "seit " + SINCE_FORMAT.format(Instant.ofEpochMilli(startEpochMs));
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

	// ------------------------------------------------------------------ safe live accessors

	private static String resolveCoinsValue(CoinCollector coinCollector) {
		BigDecimal live = CoinTrackerUtility.getCurrentCoinsExact();
		if (live != null && live.signum() >= 0 && CoinTrackerUtility.isTracking()) {
			return formatBigNumber(live);
		}
		if (coinCollector != null && coinCollector.getCoins() > 0L) {
			return formatBigNumber(BigDecimal.valueOf(coinCollector.getCoins()));
		}
		return "-";
	}

	private static String resolveHudOrStoredOther(String hudDisplay, long hudValue, String storageKey) {
		if (hudValue >= 0L) {
			if (hudDisplay != null && !hudDisplay.isBlank()) {
				return hudDisplay;
			}
			return formatBigNumber(BigDecimal.valueOf(hudValue));
		}
		try {
			String storedDisplay = CollectedMaterialsResourcesStorage.getOtherDisplay(storageKey);
			if (storedDisplay != null && !storedDisplay.isBlank()) {
				return storedDisplay;
			}
			BigDecimal stored = CollectedMaterialsResourcesStorage.getOtherAmountBigDecimal(storageKey);
			if (stored != null && stored.signum() > 0) {
				return formatBigNumber(stored);
			}
		} catch (Exception e) {
			LOGGER.debug("Failed to read stored '{}'", storageKey, e);
		}
		return "-";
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

	private static long safeStoredShreds() {
		try {
			return ClipboardPaperShredsCollector.getCurrentPaperShreds();
		} catch (Exception e) {
			LOGGER.debug("Failed to read stored paper shreds", e);
			return 0L;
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

	private static long safeEssenceAmount(String bagKey) {
		try {
			return CollectedMaterialsResourcesStorage.getEssenceAmount(bagKey);
		} catch (Exception e) {
			LOGGER.debug("Failed to read essence '{}'", bagKey, e);
			return 0L;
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

	private static Map<String, Long> safeMap(java.util.function.Supplier<Map<String, Long>> supplier) {
		try {
			Map<String, Long> map = supplier.get();
			return map == null ? Map.of() : map;
		} catch (Exception e) {
			LOGGER.debug("Failed to read storage map", e);
			return Map.of();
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

	private static RateDisplayUnit safeRateUnit(java.util.function.Supplier<RateDisplayUnit> supplier) {
		try {
			return RateDisplayUnit.orDefault(supplier.get());
		} catch (Throwable t) {
			LOGGER.debug("Using default rate unit", t);
			return RateDisplayUnit.PER_MINUTE;
		}
	}

	private static double safeDropChancePercent() {
		try {
			return EssenceFarmTracker.dropChancePercent();
		} catch (Throwable t) {
			LOGGER.debug("Drop chance unavailable", t);
			return Double.NaN;
		}
	}

	private static double safeDropMultiplier() {
		try {
			return EssenceFarmTracker.dropMultiplier();
		} catch (Throwable t) {
			LOGGER.debug("Drop multiplier unavailable", t);
			return 1.0;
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
