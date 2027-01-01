package net.felix.utilities.Overall.stats;

import com.google.gson.JsonParser;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import net.felix.utilities.Overall.crafting.CraftStats;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatProvidersAndLayoutTest {

	@Test
	void buildsCraftSectionAndSortedItemsWithItemIconsFromCraftStats() throws Exception {
		Method fromJson = CraftStats.class.getDeclaredMethod("fromJson", com.google.gson.JsonObject.class);
		fromJson.setAccessible(true);
		CraftStats stats = (CraftStats) fromJson.invoke(null, JsonParser.parseString("""
				{
				  "crafts": 25,
				  "stars": 3,
				  "starCrafts": 20,
				  "starCraftStars": 2,
				  "paperShreds": 1500,
				  "items": {
				    "Schattenklinge": 5,
				    "Frostaxt": 20
				  }
				}
				""").getAsJsonObject());

		List<StatEntry.Resolved> overview = StatProviders.buildCraftSection(stats, 112).stream()
				.map(StatEntry::resolve)
				.toList();
		assertEquals(5, overview.size());
		assertEquals("Crafts", overview.get(0).label());
		assertEquals("25", overview.get(0).value());
		assertEquals("Sternmögliche Crafts", overview.get(1).label());
		assertEquals("20", overview.get(1).value());
		assertEquals("Sternengeschmiedet", overview.get(2).label());
		assertEquals("3", overview.get(2).value());
		assertEquals("Sternquote", overview.get(3).label());
		assertEquals("10,00 %", overview.get(3).value());
		assertEquals("2 / 20", overview.get(3).subLine());
		assertEquals("Schmiede-Level", overview.get(4).label());
		assertEquals("112", overview.get(4).value());

		List<StatEntry.Resolved> items = StatProviders.buildCraftItemsSection(stats, 10).stream()
				.map(StatEntry::resolve)
				.toList();
		assertEquals(2, items.size());
		assertEquals("Frostaxt", items.get(0).label());
		assertEquals("Frostaxt", items.get(0).itemIconName());
		assertEquals("20", items.get(0).value());
		assertTrue(items.get(0).subLine().contains("80,0 %"));
		assertEquals("Schattenklinge", items.get(1).label());
		assertEquals("Schattenklinge", items.get(1).itemIconName());
		assertEquals("5", items.get(1).value());
	}

	@Test
	void buildsFloorKillEntriesInNumericOrderAndFindsMaxFloor() {
		Map<String, Long> floorKills = Map.of(
				"floor_100", 500L,
				"floor_2", 120L,
				"floor_10", 300L
		);
		List<StatEntry.Resolved> floors = StatProviders.buildFloorKillEntries(floorKills).stream()
				.map(StatEntry::resolve)
				.toList();
		assertEquals(List.of("Ebene 2", "Ebene 10", "Ebene 100"),
				floors.stream().map(StatEntry.Resolved::label).toList());
		assertTrue(floors.stream().allMatch(e -> e.scope() == StatScope.SEASON));
		assertEquals(100, StatProviders.maxFloorFromMap(floorKills));
	}

	@Test
	void formatsNumbersDurationsAndParsesPersistedJson() {
		assertEquals("12.345", StatProviders.formatCount(12345L));
		assertEquals("1.5M", StatProviders.formatBigNumber(BigDecimal.valueOf(1_500_000L)));
		assertEquals("750", StatProviders.formatBigNumber(BigDecimal.valueOf(750L)));
		assertEquals("-", StatProviders.formatRecordValue(0L));
		assertEquals("1.5M", StatProviders.formatRecordValue(1_500_000L));
		assertEquals("1 Std 5 Min", StatProviders.formatDurationSeconds(3900L));
		assertEquals("2 Min 5 Sek", StatProviders.formatPlaytimeTicks(2500L));
		assertTrue(StatProviders.sinceDateTag(1_700_000_000_000L).startsWith("seit "));

		String playtimeJson = """
				{
				  "counters": {
				    "uuid-1:3:false": { "ticks": 2400 },
				    "uuid-1:4:true": { "ticks": 1200 },
				    "other:4:false": { "ticks": 9999 }
				  }
				}
				""";
		assertEquals(3600L, StatProviders.parsePlaytimeTicksFromJson(playtimeJson, "uuid-1"));
		assertEquals(0L, StatProviders.parsePlaytimeTicksFromJson("not json", "uuid-1"));

		String cardsJson = """
				{
				  "cards": { "Goblin": 3, "Ork": 1 },
				  "statues": { "Drache": 2 }
				}
				""";
		int[] counts = StatProviders.parseCardsStatuesCountsFromJson(cardsJson);
		assertEquals(2, counts[0]);
		assertEquals(1, counts[1]);

		String farmworldJson = """
				{
				  "[Eichenwald]": 1200,
				  "[Diamantmine]": 450,
				  "[Kohle Mine]": 0
				}
				""";
		Map<String, Long> zones = StatProviders.parseFarmworldCollectionsFromJson(farmworldJson);
		assertEquals(2, zones.size());
		assertEquals(1200L, zones.get("Eichenwald"));
		assertEquals(450L, zones.get("Diamantmine"));

		String obsJson = """
				{
				  "version": 2,
				  "waves": [
				    { "wave": 12, "recent": [{}], "recentCycles": [5000, 5100] },
				    { "wave": 34, "recent": [{}, {}, {}], "recentCycles": [6000] }
				  ]
				}
				""";
		StatProviders.EssenceObservationSummary summary = StatProviders.parseEssenceObservationsFromJson(obsJson);
		assertEquals(2, summary.observedWaves());
		assertEquals(34, summary.highestWave());
		assertEquals(5, summary.recordedRuns());
	}

	@Test
	void computesResponsiveColumnsCardsHeaderSubLinesAndSearchFiltering() {
		assertEquals(1, StatisticsLayout.columnCount(180));
		assertEquals(2, StatisticsLayout.columnCount(315));
		assertEquals(2, StatisticsLayout.columnCount(450));
		assertEquals(3, StatisticsLayout.columnCount(520));

		assertTrue(StatisticsLayout.sidebarWidth(464, 480, 6) >= 110);
		assertTrue(StatisticsLayout.sidebarWidth(304, 320, 6) >= 88);

		List<StatisticsLayout.ResolvedCategory> cats = List.of(
				new StatisticsLayout.ResolvedCategory("smith", "Schmied", StatIcon.SMITH, List.of(
						new StatisticsLayout.ResolvedSection("Übersicht", "seit 03.12.2026", List.of(
								new StatEntry.Resolved(StatIcon.SMITH, "Crafts", "50", "Alle Crafts", false),
								new StatEntry.Resolved(StatIcon.STAR, "Sternengeschmiedet", "4", "Sterne", false),
								new StatEntry.Resolved(StatIcon.STAR, "Sternquote", "8,00 %", "4 / 50", false)
						))
				)),
				new StatisticsLayout.ResolvedCategory("err", "Fehlerkat", StatIcon.WARNING, List.of(
						new StatisticsLayout.ResolvedSection("Fehler", List.of(
								new StatEntry.Resolved(StatIcon.WARNING, "Fehler", "Fehler", "Boom", true)
						))
				))
		);

		List<StatisticsLayout.ResolvedSection> selected = StatisticsLayout.visibleSections(cats, "smith", "");
		assertEquals(1, selected.size());
		assertEquals(3, selected.get(0).entries().size());
		assertEquals("seit 03.12.2026", selected.get(0).subTitle());

		List<StatisticsLayout.ResolvedSection> filtered = StatisticsLayout.visibleSections(cats, "smith", "stern");
		assertEquals(1, filtered.size());
		assertEquals("Schmied · Übersicht", filtered.get(0).title());
		assertEquals(2, filtered.get(0).entries().size());

		StatisticsLayout.ContentPlan twoColPlan = StatisticsLayout.planContent(selected, 320);
		assertEquals(1, twoColPlan.headers().size());
		assertEquals(StatisticsLayout.SECTION_HEADER_SUB_HEIGHT, twoColPlan.headers().get(0).height());
		assertEquals("seit 03.12.2026", twoColPlan.headers().get(0).subTitle());
		assertEquals(3, twoColPlan.cards().size());
		assertEquals(0, twoColPlan.cards().get(0).x());
		assertTrue(twoColPlan.cards().get(1).x() > 0);
		assertEquals(0, twoColPlan.cards().get(2).x());
		assertTrue(twoColPlan.cards().get(2).y() > twoColPlan.cards().get(0).y());

		StatisticsLayout.ContentPlan errorPlan = StatisticsLayout.planContent(
				StatisticsLayout.visibleSections(cats, "err", ""), 320);
		assertEquals(StatisticsLayout.SECTION_HEADER_HEIGHT, errorPlan.headers().get(0).height());
		assertEquals(320, errorPlan.cards().get(0).width());
	}

	@Test
	void columnCountDropsColumnsUntilTheWidestCardTextFits() {
		// 4 compact columns at 480 px: cards are 115 px wide.
		assertEquals(4, StatisticsLayout.columnCount(480, true, 0));
		assertEquals(4, StatisticsLayout.columnCount(480, true, 115));
		assertEquals(3, StatisticsLayout.columnCount(480, true, 116));
		assertEquals(1, StatisticsLayout.columnCount(480, true, 10_000));
		assertEquals(StatisticsLayout.requiredCardWidth(100),
				100 + StatisticsLayout.CARD_ICON_SIZE + StatisticsLayout.CARD_TEXT_GAP + 2 * StatisticsLayout.CARD_PADDING_X);

		List<StatEntry.Resolved> entries = List.of(
				new StatEntry.Resolved(StatIcon.WARNING, null, StatScope.ALL_TIME, "kurz", "1", "", false),
				new StatEntry.Resolved(StatIcon.WARNING, null, StatScope.ALL_TIME, "sehr lang", "2", "", false),
				new StatEntry.Resolved(StatIcon.WARNING, null, StatScope.ALL_TIME, "kurz", "3", "", false));
		List<StatisticsLayout.ResolvedSection> sections =
				List.of(new StatisticsLayout.ResolvedSection("S", "", entries, true));
		StatisticsLayout.ContentPlan wide = StatisticsLayout.planContent(sections, 480, entry -> entry.label().length() * 30);
		// "sehr lang" needs 9 * 30 + 44 = 314 px, so only one column remains.
		assertEquals(0, wide.cards().get(1).x());
		assertEquals(480, wide.cards().get(1).width());
		StatisticsLayout.ContentPlan unmeasured = StatisticsLayout.planContent(sections, 480);
		assertTrue(unmeasured.cards().get(1).x() > 0);
	}

	@Test
	void defaultProvidersContainOnlyAllTimeAndSeasonEntriesAndNoSessionOrRateText() {
		List<StatisticsLayout.ResolvedCategory> categories =
				StatisticsLayout.resolveAll(StatCategoryRegistry.defaults().buildAll());

		boolean foundMaxCoinsInOverview = false;
		boolean foundMaxCoinsInAincraft = false;
		boolean foundMaterialsSinceDate = false;

		for (StatisticsLayout.ResolvedCategory category : categories) {
			for (StatisticsLayout.ResolvedSection section : category.sections()) {
				assertFalse(section.title().contains("Sitzung"), "Session section found: " + section.title());
				assertFalse(section.title().contains("Live"), "Live section found: " + section.title());
				if ("materials".equals(category.id()) && section.subTitle().startsWith("seit ")) {
					foundMaterialsSinceDate = true;
				}
				for (StatEntry.Resolved entry : section.entries()) {
					assertNotEquals(StatScope.SESSION, entry.scope(),
							"Session scope entry found in " + category.id() + ": " + entry.label());
					String combined = (entry.label() + " " + entry.value() + " " + entry.subLine()).toLowerCase();
					assertFalse(combined.contains("sitzung"),
							"Session text found in " + category.id() + ": " + entry);
					assertFalse(combined.contains("/min") || combined.contains("/h") || combined.contains("/s"),
							"Rate text found in " + category.id() + ": " + entry);
					assertFalse(combined.contains("im lager"),
							"Bag stock text found in " + category.id() + ": " + entry);
					assertFalse(entry.label().equals("Aktuelle Coins"),
							"Current coins should not appear in " + category.id());

					if ("overview".equals(category.id()) && "Höchster Coins-Stand".equals(entry.label())) {
						foundMaxCoinsInOverview = true;
					}
					if ("aincraft".equals(category.id()) && "Höchster Coins-Stand".equals(entry.label())) {
						foundMaxCoinsInAincraft = true;
					}
				}
			}
		}

		assertTrue(foundMaxCoinsInOverview, "Expected Höchster Coins-Stand in overview");
		assertTrue(foundMaxCoinsInAincraft, "Expected Höchster Coins-Stand in aincraft");
		assertTrue(foundMaterialsSinceDate, "Expected 'seit <Datum>' sub-line in materials category");
	}
}
