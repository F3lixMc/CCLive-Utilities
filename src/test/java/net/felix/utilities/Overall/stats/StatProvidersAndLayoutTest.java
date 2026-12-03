package net.felix.utilities.Overall.stats;

import com.google.gson.JsonParser;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Overall.crafting.CraftStats;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatProvidersAndLayoutTest {

	@Test
	void buildsCraftSectionAndSortedItemsFromCraftStats() throws Exception {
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
		assertEquals("20", items.get(0).value());
		assertTrue(items.get(0).subLine().contains("80,0 %"));
		assertEquals("Schattenklinge", items.get(1).label());
		assertEquals("5", items.get(1).value());
	}

	@Test
	void buildsShredAndFloorKillEntriesInNumericOrder() {
		List<StatEntry.Resolved> shreds = StatProviders.buildShredEntries(
				4200L, 1200L, 180L, 3L, 12.5, 1_700_000_000_000L, RateDisplayUnit.PER_MINUTE).stream()
				.map(StatEntry::resolve)
				.toList();
		assertEquals(3, shreds.size());
		assertEquals("4.200", shreds.get(0).value());
		assertEquals("Gesamt (Chat)", shreds.get(0).subLine());
		assertEquals("1.200", shreds.get(1).value());
		assertEquals("Gespeichert", shreds.get(1).subLine());
		assertEquals("180", shreds.get(2).value());
		assertTrue(shreds.get(2).subLine().contains("Sitzung"));
		assertTrue(shreds.get(2).subLine().contains("12,5/min"));
		assertTrue(shreds.get(2).subLine().contains("3 Baupläne"));
		assertTrue(shreds.get(2).subLine().contains("seit "));

		List<StatEntry.Resolved> floors = StatProviders.buildFloorKillEntries(Map.of(
				"floor_100", 500L,
				"floor_2", 120L,
				"floor_10", 300L
		)).stream().map(StatEntry::resolve).toList();
		assertEquals(List.of("Ebene 2", "Ebene 10", "Ebene 100"),
				floors.stream().map(StatEntry.Resolved::label).toList());
	}

	@Test
	void formatsNumbersRatesDurationsAndParsesPersistedJson() {
		assertEquals("12.345", StatProviders.formatCount(12345L));
		assertEquals("1.5M", StatProviders.formatBigNumber(BigDecimal.valueOf(1_500_000L)));
		assertEquals("750", StatProviders.formatBigNumber(BigDecimal.valueOf(750L)));
		assertEquals("12,5/min", StatProviders.formatRate(12.5, RateDisplayUnit.PER_MINUTE));
		assertEquals("750,0/min", StatProviders.formatRate(12.5, RateDisplayUnit.PER_MINUTE)
				.replace("12,5", "750,0"));
		assertEquals("750,0/h", StatProviders.formatRate(12.5, RateDisplayUnit.PER_HOUR));
		assertEquals("1 Std 5 Min", StatProviders.formatDurationSeconds(3900L));
		assertEquals("2 Min 5 Sek", StatProviders.formatPlaytimeTicks(2500L));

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
	}

	@Test
	void computesResponsiveColumnsCardsAndSearchFiltering() {
		assertEquals(1, StatisticsLayout.columnCount(180));
		assertEquals(2, StatisticsLayout.columnCount(315));
		assertEquals(2, StatisticsLayout.columnCount(450));
		assertEquals(3, StatisticsLayout.columnCount(520));

		assertTrue(StatisticsLayout.sidebarWidth(464, 480, 6) >= 110);
		assertTrue(StatisticsLayout.sidebarWidth(304, 320, 6) >= 88);

		List<StatisticsLayout.ResolvedCategory> cats = List.of(
				new StatisticsLayout.ResolvedCategory("smith", "Schmied", StatIcon.SMITH, List.of(
						new StatisticsLayout.ResolvedSection("Übersicht", List.of(
								new StatEntry.Resolved(StatIcon.SMITH, "Crafts", "50", "Gesamt", false),
								new StatEntry.Resolved(StatIcon.STAR, "Sternengeschmiedet", "4", "Gesamt", false),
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

		List<StatisticsLayout.ResolvedSection> filtered = StatisticsLayout.visibleSections(cats, "smith", "stern");
		assertEquals(1, filtered.size());
		assertEquals("Schmied · Übersicht", filtered.get(0).title());
		assertEquals(2, filtered.get(0).entries().size());

		StatisticsLayout.ContentPlan twoColPlan = StatisticsLayout.planContent(selected, 320);
		assertEquals(1, twoColPlan.headers().size());
		assertEquals(3, twoColPlan.cards().size());
		assertEquals(0, twoColPlan.cards().get(0).x());
		assertTrue(twoColPlan.cards().get(1).x() > 0);
		assertEquals(0, twoColPlan.cards().get(2).x());
		assertTrue(twoColPlan.cards().get(2).y() > twoColPlan.cards().get(0).y());

		StatisticsLayout.ContentPlan errorPlan = StatisticsLayout.planContent(
				StatisticsLayout.visibleSections(cats, "err", ""), 320);
		assertEquals(320, errorPlan.cards().get(0).width());
	}
}
