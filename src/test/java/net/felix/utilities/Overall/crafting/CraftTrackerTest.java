package net.felix.utilities.Overall.crafting;

import net.felix.utilities.Other.server.ServerConnectionGate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftTrackerTest {

	@AfterEach
	void reset() {
		CraftTracker.reset();
	}

	@Test
	void starNeedsSmithLevelAndItemScore() {
		assertTrue(CraftTracker.isStarPossible(100, true));
		assertFalse(CraftTracker.isStarPossible(99, true));
		assertFalse(CraftTracker.isStarPossible(100, false));
		assertFalse(CraftTracker.isStarPossible(null, true));
	}

	@Test
	void parsesSingleCraftName() {
		assertEquals("Schattenstahl Leggings",
				CraftTracker.craftedName("[Legend] Schattenstahl Leggings erfolgreich hergestellt!"));
		// Chat timestamp prefix and stack counter from client mods are ignored.
		assertEquals("Schattenstahl Leggings", CraftTracker.craftedName(
				"§7[§622:16§7] §r[Legend] Schattenstahl Leggings erfolgreich hergestellt! §r[x9]"));
		assertNull(CraftTracker.craftedName("[Legend] Welt erfolgreich geladen!"));
		assertNull(CraftTracker.craftedName("Spieler >> [Legend] Axt erfolgreich hergestellt!"));
	}

	@Test
	void detectsBlueprintBatch() {
		assertTrue(CraftTracker.isBlueprintBatch("[Legend] Du hast den Bauplan erfolgreich 10x gebaut!"));
		assertTrue(CraftTracker.isBlueprintBatch(
				"§7[§622:13§7] §r[Legend] Du hast den Bauplan erfolgreich 10x gebaut! §r[x4]"));
		assertFalse(CraftTracker.isBlueprintBatch("[Legend] Schmiedezustand erhalten: [Frostgeschmiedet]"));
	}

	@Test
	void recognisesBlueprintInventoryAndCraftAction() {
		assertTrue(CraftTracker.isBlueprintInventory("Baupläne [Rüstung]"));
		assertFalse(CraftTracker.isBlueprintInventory("Bauplan [Shop]"));
		assertTrue(CraftTracker.isCraftAction(List.of("Stufe 3", "[Linksklick]: Herstellen")));
		assertFalse(CraftTracker.isCraftAction(List.of("[Linksklick] Kaufen")));
	}

	@Test
	void cleansItemNamesAndMatchesChatName() {
		assertEquals("Schattenstahl Leggings",
				CraftTracker.itemName("Schattenstahl Leggings - [Bauplan] [e3]"));
		assertTrue(CraftTracker.sameItem("Schattenstahl Leggings - [Bauplan]", "Schattenstahl Leggings"));
		assertFalse(CraftTracker.sameItem("Frostaxt - [Bauplan]", "Schattenstahl Leggings"));
	}

	@Test
	void remembersCraftNameOnlyBriefly() {
		CraftTracker.recordChat("[Legend] Frostaxt erfolgreich hergestellt!", 1000L);
		assertEquals("Frostaxt", CraftTracker.recentCraftName(2000L));
		assertNull(CraftTracker.recentCraftName(1000L + CraftTracker.CRAFT_MESSAGE_MEMORY_MS + 1));
		// A batch replaces the name, so the clicked blueprint is used instead.
		CraftTracker.recordChat("[Legend] Du hast den Bauplan erfolgreich 10x gebaut!", 3000L);
		assertNull(CraftTracker.recentCraftName(3100L));
		assertTrue(CraftTracker.recentCraftWasBatch(3100L));
		CraftTracker.recordChat("[Legend] Frostaxt erfolgreich hergestellt!", 4000L);
		assertFalse(CraftTracker.recentCraftWasBatch(4100L));
	}

	@Test
	void countsCraftsPerMessage() {
		assertEquals(1, CraftTracker.craftCount("[Legend] Schattenstahl Leggings erfolgreich hergestellt!"));
		assertEquals(10, CraftTracker.craftCount("[Legend] Du hast den Bauplan erfolgreich 10x gebaut!"));
		assertEquals(3, CraftTracker.craftCount("§7[22:16] [Legend] Du hast den Bauplan erfolgreich 3x gebaut!"));
		assertEquals(0, CraftTracker.craftCount("[Legend] Schmiedezustand erhalten: [Sternengeschmiedet]"));
		assertEquals(0, CraftTracker.craftCount("Spieler >> [Legend] Du hast den Bauplan erfolgreich 10x gebaut!"));
	}

	@Test
	void onlyTheLiveServerCounts() {
		for (ServerConnectionGate.MatchState state : ServerConnectionGate.MatchState.values()) {
			assertEquals(state == ServerConnectionGate.MatchState.ALLOWED, CraftTracker.countsOn(state),
					state.name());
		}
	}
}
