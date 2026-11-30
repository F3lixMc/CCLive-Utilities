package net.felix.utilities.Overall.crafting;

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
		stats.addStar();
		CraftStats copy = CraftStats.fromJson(stats.toJson());
		assertEquals(20, copy.crafts());
		assertEquals(11, copy.crafts("Frostaxt"));
		assertEquals(0, copy.crafts("Unbekannt"));
		assertEquals(1, copy.stars());
		assertEquals(0.05, copy.starRate(), 1e-9);
	}
}
