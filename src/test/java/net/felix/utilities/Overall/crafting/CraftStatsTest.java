package net.felix.utilities.Overall.crafting;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CraftStatsTest {

	@Test
	void countsAndSurvivesJson() {
		CraftStats stats = new CraftStats();
		assertEquals(0.0, stats.starRate());
		stats.addCrafts("Frostaxt", 1);
		stats.addCrafts("Frostaxt", 10);
		stats.addCrafts(null, 9);
		stats.addCrafts("Frostaxt", 0);
		stats.addCrafts("Axt", 12);
		stats.addStar(false);
		stats.addStarCrafts(10);
		stats.addStar(true);
		stats.addPaperShreds(74);
		stats.addPaperShreds(36);
		CraftStats copy = CraftStats.fromJson(stats.toJson());
		assertEquals(110, copy.paperShreds());
		assertEquals(32, copy.crafts());
		assertEquals(11, copy.crafts("Frostaxt"));
		assertEquals(0, copy.crafts("Unbekannt"));
		assertEquals(2, copy.stars());
		assertEquals(2.0 / 32, copy.starRate(), 1e-9);
		assertEquals(10, copy.starCrafts());
		assertEquals(1, copy.starCraftStars());
		assertEquals(0.1, copy.starCraftRate(), 1e-9);
		assertEquals(List.of("Axt", "Frostaxt"), List.copyOf(copy.itemsByCount().keySet()));
	}

	@Test
	void readsOldFileWithoutStarCrafts() {
		CraftStats stats = CraftStats.fromJson(
				JsonParser.parseString("{\"crafts\":5,\"stars\":2,\"items\":{\"Axt\":5}}").getAsJsonObject());
		assertEquals(5, stats.crafts());
		assertEquals(2, stats.stars());
		assertEquals(0, stats.starCrafts());
		assertEquals(0.0, stats.starCraftRate());
	}
}
