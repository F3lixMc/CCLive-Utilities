package net.felix.utilities.Overall.stats;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatRecordsTest {

	@TempDir
	Path tempDir;

	@Test
	void tracksMaxAllTimeRecordsAndIgnoresLowerOrNonPositiveValues() {
		AtomicLong clock = new AtomicLong(1_700_000_000_000L);
		Path file = tempDir.resolve("stat-records.json");
		StatRecords records = new StatRecords(file, clock::get, 0L);

		assertFalse(records.recordCoins(0L));
		assertFalse(records.recordCoins(-10L));
		assertTrue(records.recordCoins(1_250_000L));
		assertFalse(records.recordCoins(999_999L));
		assertFalse(records.recordCoins(1_250_000L));

		clock.set(1_700_000_050_000L);
		assertTrue(records.recordCoins(5_000_000L));
		assertTrue(records.recordSouls(42_000L));
		assertTrue(records.recordCactus(88_000L));
		assertTrue(records.recordFloor(74));
		assertFalse(records.recordFloor(50));

		StatRecords.Snapshot snap = records.snapshot();
		assertEquals(5_000_000L, snap.maxCoins());
		assertEquals(1_700_000_050_000L, snap.maxCoinsAtMs());
		assertEquals(42_000L, snap.maxSouls());
		assertEquals(88_000L, snap.maxCactus());
		assertEquals(74, snap.highestFloor());
	}

	@Test
	void persistsAndReloadsAllTimeRecordsAndSeasonTotalsRoundTrip() {
		AtomicLong clock = new AtomicLong(1_700_000_000_000L);
		Path file = tempDir.resolve("stat-records.json");

		StatRecords writer = new StatRecords(file, clock::get, 0L);
		writer.recordCoins(12_345_678L);
		writer.recordSouls(3_456L);
		writer.recordCactus(7_890L);
		writer.recordFloor(88);
		writer.recordSeasonMaterials(Map.of("Goblin-Leder", 12L, "Prismarin-Splitter", 45L));
		writer.recordSeasonResources(Map.of("Eichenholz", 120L));
		writer.flushSync();

		assertTrue(Files.isRegularFile(file));

		StatRecords reader = new StatRecords(file, () -> 1_800_000_000_000L, 0L);
		StatRecords.Snapshot loaded = reader.snapshot();
		assertEquals(12_345_678L, loaded.maxCoins());
		assertEquals(1_700_000_000_000L, loaded.maxCoinsAtMs());
		assertEquals(3_456L, loaded.maxSouls());
		assertEquals(7_890L, loaded.maxCactus());
		assertEquals(88, loaded.highestFloor());
		assertEquals(1_700_000_000_000L, loaded.seasonStartedAtMs());
		assertEquals(12L, loaded.seasonMaterials().get("Goblin-Leder"));
		assertEquals(45L, loaded.seasonMaterials().get("Prismarin-Splitter"));
		assertEquals(120L, loaded.seasonResources().get("Eichenholz"));
	}

	@Test
	void debouncedSaveEventuallyWritesToDisk() throws Exception {
		Path file = tempDir.resolve("debounced.json");
		StatRecords records = new StatRecords(file, () -> 1_700_000_000_000L, 25L);
		records.recordCoins(42_000L);
		records.recordCoins(99_000L);

		long deadline = System.currentTimeMillis() + 3000L;
		while (!Files.isRegularFile(file) && System.currentTimeMillis() < deadline) {
			Thread.sleep(20L);
		}
		assertTrue(Files.isRegularFile(file), "Debounced save should write file");

		StatRecords reloaded = new StatRecords(file, () -> 1_700_000_000_000L, 0L);
		assertEquals(99_000L, reloaded.snapshot().maxCoins());
	}

	@Test
	void deduplicatesRepeatedAndCountingUpActionBarFrames() {
		Path file = tempDir.resolve("actionbar.json");
		StatRecords records = new StatRecords(file, () -> 1_700_000_000_000L, 0L);

		// Pre-existing bag stock is 12; drop is +2 -> total [14]. Credits only 2.
		assertEquals(2L, records.recordAincraftMaterialActionBar("Eisen", 2L, 14L));
		// Repeated action bar frame -> credits 0.
		assertEquals(0L, records.recordAincraftMaterialActionBar("Eisen", 2L, 14L));
		// Normal next drop +3 -> total [17]. Credits 3.
		assertEquals(3L, records.recordAincraftMaterialActionBar("Eisen", 3L, 17L));
		// Counting-up prefix +5 -> total [19] (delta = 2, 5 - 3 = 2). Credits 2, not 5.
		assertEquals(2L, records.recordAincraftMaterialActionBar("Eisen", 5L, 19L));
		// Bag reset/emptied, new drop +4 -> total [4]. Credits 4.
		assertEquals(4L, records.recordAincraftMaterialActionBar("Eisen", 4L, 4L));

		// Farmzone without prefix -> delta from first total after baseline.
		assertEquals(20L, records.recordFarmzoneResourceActionBar("Eichenholz", 20L, 50L));
		assertEquals(0L, records.recordFarmzoneResourceActionBar("Eichenholz", 20L, 50L));
		assertEquals(8L, records.recordFarmzoneResourceActionBar("Eichenholz", 0L, 58L));

		StatRecords.Snapshot snap = records.snapshot();
		assertEquals(11L, snap.seasonMaterials().get("Eisen"));
		assertEquals(28L, snap.seasonResources().get("Eichenholz"));
	}

	@Test
	void resetsSeasonTotalsAndTimestampWhileKeepingAllTimeRecords() {
		AtomicLong clock = new AtomicLong(1_700_000_000_000L);
		Path file = tempDir.resolve("reset.json");
		StatRecords records = new StatRecords(file, clock::get, 0L);

		records.recordCoins(750_000L);
		records.recordFloor(60);
		records.recordSeasonMaterials(Map.of("Schleimball", 30L));
		records.recordSeasonResources(Map.of("Kohle", 90L));

		clock.set(1_700_500_000_000L);
		records.resetSeason();

		StatRecords.Snapshot afterReset = records.snapshot();
		assertTrue(afterReset.seasonMaterials().isEmpty());
		assertTrue(afterReset.seasonResources().isEmpty());
		assertEquals(1_700_500_000_000L, afterReset.seasonStartedAtMs());
		assertEquals(750_000L, afterReset.maxCoins());
		assertEquals(60, afterReset.highestFloor());

		// After reset, counting starts fresh from 0 and survives reload.
		records.recordSeasonMaterials(Map.of("Schleimball", 5L));
		StatRecords reloaded = new StatRecords(file, clock::get, 0L);
		assertEquals(5L, reloaded.snapshot().seasonMaterials().get("Schleimball"));
		assertEquals(1_700_500_000_000L, reloaded.snapshot().seasonStartedAtMs());
	}

	@Test
	void zeroedFileAfterPowerLossIsRestoredFromBackup() throws Exception {
		Path file = tempDir.resolve("stat-records.json");
		StatRecords writer = new StatRecords(file, () -> 1_700_000_000_000L, 0L);
		writer.recordCoins(500L);
		writer.recordFloor(42);
		Files.write(file, new byte[469]);

		StatRecords.Snapshot snap = new StatRecords(file, () -> 1_700_000_000_000L, 0L).snapshot();
		assertEquals(500L, snap.maxCoins());
	}

	@Test
	void backsUpCorruptFileInsteadOfCrashing() throws Exception {
		Path file = tempDir.resolve("stat-records.json");
		Files.writeString(file, "{not valid json", StandardCharsets.UTF_8);

		StatRecords records = new StatRecords(file, () -> 1_700_000_000_000L, 0L);
		StatRecords.Snapshot snap = records.snapshot();
		assertEquals(0L, snap.maxCoins());
		assertTrue(Files.isRegularFile(tempDir.resolve("stat-records.json.broken")));
	}
}
