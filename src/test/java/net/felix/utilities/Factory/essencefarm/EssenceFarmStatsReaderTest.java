package net.felix.utilities.Factory.essencefarm;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.felix.utilities.Other.glyphs.ZeichenUtility.ProfileStatsGlyph;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EssenceFarmStatsReaderTest {

	/** Glyph layout like a pack provides it: 22 rows of 41 glyphs, deliberately not at the original code points. */
	private static final int BASE = 0x5000;
	private static final Map<Integer, ProfileStatsGlyph> GLYPHS = new HashMap<>();

	static {
		for (int row = 0; row < 22; row++) {
			for (int i = 0; i < 41; i++) {
				GLYPHS.put(BASE + row * 41 + i, new ProfileStatsGlyph(row, i));
			}
		}
	}

	/** Glyph column in numbers.png for a character. */
	private static int column(char c) {
		if (c >= '0' && c <= '9') {
			return c - '0';
		}
		return switch (c) {
			case '|' -> 13;
			case '%' -> 11;
			case '+' -> 12;
			case '.' -> 14;
			case 'K' -> 15;
			default -> throw new IllegalArgumentException(String.valueOf(c));
		};
	}

	/** Adds a value in a row starting at x; spaces only move x. Glyph advance is 6 px, space 4 px. */
	private static void put(List<EssenceFarmStatsReader.Glyph> out, int row, float x, String text) {
		for (char c : text.toCharArray()) {
			if (c == ' ') {
				x += 4;
				continue;
			}
			int cp = BASE + row * 41 + column(c);
			out.add(new EssenceFarmStatsReader.Glyph(cp, x));
			x += 6;
		}
	}

	@Test
	void readsLeftmostValueOfEssenceRow() {
		List<EssenceFarmStatsReader.Glyph> glyphs = new ArrayList<>();
		put(glyphs, 18, 60, "278%");
		put(glyphs, 18, 190, "76%");
		// Middle column comes first in the title, the reader must still pick the left one.
		put(glyphs, 19, 190, "431%");
		put(glyphs, 19, 60, "409%");
		glyphs.add(new EssenceFarmStatsReader.Glyph('A', 0));
		assertEquals(Optional.of(409.0), EssenceFarmStatsReader.essenceDropChance(glyphs, GLYPHS));
	}

	@Test
	void valueWithSeparatorKeepsFirstPart() {
		List<EssenceFarmStatsReader.Glyph> glyphs = new ArrayList<>();
		put(glyphs, 19, 60, "241 | 4%");
		assertEquals(List.of("241|4%"), EssenceFarmStatsReader.rowValues(glyphs, GLYPHS, 19));
		assertEquals(Optional.of(241.0), EssenceFarmStatsReader.essenceDropChance(glyphs, GLYPHS));
	}

	@Test
	void parsesSuffixesAndDecimals() {
		assertEquals(Optional.of(5114.0), EssenceFarmStatsReader.parseValue("5.114K%"));
		assertEquals(Optional.of(0.39), EssenceFarmStatsReader.parseValue("0.39"));
		assertEquals(Optional.of(3.0), EssenceFarmStatsReader.parseValue("+3"));
		assertTrue(EssenceFarmStatsReader.parseValue("%").isEmpty());
	}

	@Test
	void missingRowGivesNothing() {
		List<EssenceFarmStatsReader.Glyph> glyphs = new ArrayList<>();
		put(glyphs, 3, 60, "96");
		assertTrue(EssenceFarmStatsReader.essenceDropChance(glyphs, GLYPHS).isEmpty());
	}

	@Test
	void recognizesWaveCompletionMessage() {
		assertTrue(EssenceFarmTracker.isWaveCompletedMessage("+824,558t XP +287,161bh Seelen"));
		assertFalse(EssenceFarmTracker.isWaveCompletedMessage("+12 Kaktus [4.000]"));
	}

	@Test
	void crystalTargetNeverBelowCurrentLevel() {
		EssenceFarmCrystals.Crystal crystal = new EssenceFarmCrystals.Crystal();
		crystal.level = 57;
		crystal.target = 67;
		assertEquals(67, crystal.effectiveTarget());
		crystal.target = 50;
		assertEquals(0, crystal.effectiveTarget());
	}

	@Test
	void gainsReconcileAndMergePureLogic() {
		Map<String, EssenceFarmGains.Entry> loaded = Map.of(
				"Pferde [Essenz] Tier 1", new EssenceFarmGains.Entry(100L, 12.4),
				"Lohen [Essenz] Tier 1", new EssenceFarmGains.Entry(200L, 8.0));
		Map<String, Long> snapshots = Map.of(
				"Pferde [Essenz] Tier 1", 100L,
				"Lohen [Essenz] Tier 1", 215L);

		Map<String, EssenceFarmGains.Entry> kept = EssenceFarmGains.reconcile(
				loaded, key -> snapshots.getOrDefault(key, 0L));
		assertEquals(1, kept.size());
		assertEquals(new EssenceFarmGains.Entry(100L, 12.4), kept.get("Pferde [Essenz] Tier 1"));
		assertEquals(112L, EssenceFarmGains.effectiveStock(kept.get("Pferde [Essenz] Tier 1"), 100L));

		var mergedSame = EssenceFarmGains.mergeGain(kept.get("Pferde [Essenz] Tier 1"), 100L, 3.3);
		assertEquals(100L, mergedSame.base());
		assertEquals(15.7, mergedSame.gained(), 1e-6);

		var mergedChanged = EssenceFarmGains.mergeGain(kept.get("Pferde [Essenz] Tier 1"), 120L, 3.3);
		assertEquals(120L, mergedChanged.base());
		assertEquals(3.3, mergedChanged.gained(), 1e-6);
	}

	@Test
	void reconcileReportsReplacedEstimates() {
		Map<String, EssenceFarmGains.Entry> loaded = Map.of(
				"Lohen [Essenz] Tier 1", new EssenceFarmGains.Entry(200L, 8000.0));
		List<String> seen = new ArrayList<>();
		EssenceFarmGains.reconcile(loaded, key -> 2200L,
				(key, real, estimated) -> seen.add(key + ":" + real + ":" + Math.round(estimated)));
		assertEquals(List.of("Lohen [Essenz] Tier 1:2000:8000"), seen);
	}

	@Test
	void yieldCalibrationLearnsFromBagChecks() {
		EssenceFarmGains.Calibration none = new EssenceFarmGains.Calibration(0.0, 0.0);
		assertEquals(1.0, none.factor(), 1e-9);
		// Real gain a quarter of the estimate, as reported in game (8 h farmed, 2 h progress)
		EssenceFarmGains.Calibration once = none.add(2_000L, 8_000.0);
		assertEquals(0.25, once.factor(), 1e-9);
		// Tiny estimates and spent essences say nothing
		assertEquals(once, once.add(50L, 100.0));
		assertEquals(once, once.add(-10L, 9_000.0));
		// Newer samples weigh more than older ones
		EssenceFarmGains.Calibration twice = once.add(8_000L, 8_000.0);
		assertTrue(twice.factor() > 0.5 && twice.factor() < 1.0);
		// Outliers are clamped
		assertEquals(2.0, none.add(1_000_000L, 1_000.0).factor(), 1e-9);
	}

	@Test
	void gainsSurviveSaveLoadRoundTrip(@TempDir Path tempDir) throws Exception {
		Path file = tempDir.resolve("essence_farm_gains.json");
		Map<String, Long> snapshots = new HashMap<>();
		snapshots.put("Pferde [Essenz] Tier 1", 500L);

		EssenceFarmGains firstSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		firstSession.recordGain("Pferde [Essenz] Tier 1", 4.09, 500L);
		firstSession.recordGain("Pferde [Essenz] Tier 1", 4.09, 500L);
		assertEquals(508L, firstSession.stockOf("Pferde [Essenz] Tier 1", 500L));
		firstSession.close();
		assertTrue(Files.isRegularFile(file));

		EssenceFarmGains secondSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		assertEquals(508L, secondSession.stockOf("Pferde [Essenz] Tier 1", 500L));
		secondSession.recordGain("Pferde [Essenz] Tier 1", 2.0, 500L);
		assertEquals(510L, secondSession.stockOf("Pferde [Essenz] Tier 1", 500L));
		secondSession.close();
	}

	@Test
	void gainsEntryDroppedWhenSnapshotChanged(@TempDir Path tempDir) throws Exception {
		Path file = tempDir.resolve("essence_farm_gains.json");
		Map<String, Long> snapshots = new HashMap<>();
		snapshots.put("Pferde [Essenz] Tier 1", 100L);

		EssenceFarmGains firstSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		firstSession.recordGain("Pferde [Essenz] Tier 1", 25.0, 100L);
		firstSession.close();

		// Bag snapshot changed between sessions: gains must be dropped on load and removed from disk.
		snapshots.put("Pferde [Essenz] Tier 1", 130L);
		EssenceFarmGains secondSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		assertEquals(130L, secondSession.stockOf("Pferde [Essenz] Tier 1", 130L));
		secondSession.close();

		String json = Files.readString(file);
		assertFalse(json.contains("Pferde [Essenz] Tier 1"));

		// Also drops in-session when stockOf sees a changed snapshot.
		EssenceFarmGains thirdSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		thirdSession.recordGain("Lohen [Essenz] Tier 1", 10.0, 200L);
		assertEquals(210L, thirdSession.stockOf("Lohen [Essenz] Tier 1", 200L));
		assertEquals(215L, thirdSession.stockOf("Lohen [Essenz] Tier 1", 215L));
		assertEquals(200L, thirdSession.stockOf("Lohen [Essenz] Tier 1", 200L));
		thirdSession.close();
	}

	@Test
	void setStockClearRemovesPersistedGains(@TempDir Path tempDir) {
		Path file = tempDir.resolve("essence_farm_gains.json");
		Map<String, Long> snapshots = new HashMap<>();
		snapshots.put("Pferde [Essenz] Tier 1", 100L);

		EssenceFarmGains firstSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		firstSession.recordGain("Pferde [Essenz] Tier 1", 20.0, 100L);
		assertEquals(120L, firstSession.stockOf("Pferde [Essenz] Tier 1", 100L));
		firstSession.clear("Pferde [Essenz] Tier 1");
		assertEquals(100L, firstSession.stockOf("Pferde [Essenz] Tier 1", 100L));
		firstSession.close();

		EssenceFarmGains secondSession = new EssenceFarmGains(file, key -> snapshots.getOrDefault(key, 0L), 500L);
		assertEquals(100L, secondSession.stockOf("Pferde [Essenz] Tier 1", 100L));
		secondSession.close();
	}

	@Test
	void debouncedSavePersistsWithoutExplicitFlush(@TempDir Path tempDir) throws Exception {
		Path file = tempDir.resolve("essence_farm_gains.json");
		EssenceFarmGains gains = new EssenceFarmGains(file, key -> 100L, 25L);
		gains.recordGain("Pferde [Essenz] Tier 1", 7.0, 100L);

		long deadline = System.currentTimeMillis() + 2000L;
		while (!Files.isRegularFile(file) && System.currentTimeMillis() < deadline) {
			Thread.sleep(20L);
		}
		assertTrue(Files.isRegularFile(file));

		EssenceFarmGains reloaded = new EssenceFarmGains(file, key -> 100L, 25L);
		assertEquals(107L, reloaded.stockOf("Pferde [Essenz] Tier 1", 100L));
		reloaded.close();
		gains.close();
	}
}
