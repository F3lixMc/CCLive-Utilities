package net.felix.utilities.Overall.stats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import net.felix.CCLiveUtilities;
import net.felix.Community.leaderboards.reset.PlayerFullReset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Persists all-time records and per-season farmed material totals in
 * {@code config/cclive-utilities/stat-records.json} with lazy load and debounced saves.
 */
public final class StatRecords {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/stats");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "stat-records.json";
	private static final long DEFAULT_SAVE_DEBOUNCE_MS = 1000L;

	private static final ScheduledExecutorService SAVE_EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "CCLive-StatRecords-Save");
		t.setDaemon(true);
		return t;
	});

	private static volatile StatRecords defaultInstance;

	/** Immutable point-in-time snapshot of all persisted records and season material totals. */
	public record Snapshot(
			long maxCoins,
			long maxCoinsAtMs,
			long maxSouls,
			long maxSoulsAtMs,
			long maxCactus,
			long maxCactusAtMs,
			int highestFloor,
			long seasonStartedAtMs,
			Map<String, Long> seasonMaterials,
			Map<String, Long> seasonResources
	) {
	}

	private record ActionBarTrackState(long lastTotal, long lastFront) {
	}

	private final Path file;
	private final LongSupplier clock;
	private final long debounceMs;
	private final Object ioLock = new Object();

	private boolean loaded;
	private boolean dirty;
	private ScheduledFuture<?> pendingSave;

	// All-time records (never cleared on season reset)
	private long maxCoins;
	private long maxCoinsAtMs;
	private long maxSouls;
	private long maxSoulsAtMs;
	private long maxCactus;
	private long maxCactusAtMs;
	private int highestFloor;

	// Season totals (cleared on full reset or user reset)
	private long seasonStartedAtMs;
	private final Map<String, Long> seasonMaterials = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private final Map<String, Long> seasonResources = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// Transient action-bar deduplication state (never persisted)
	private final Map<String, ActionBarTrackState> aincraftActionBarState = new LinkedHashMap<>();
	private final Map<String, ActionBarTrackState> farmzoneActionBarState = new LinkedHashMap<>();

	public StatRecords(Path file) {
		this(file, System::currentTimeMillis, DEFAULT_SAVE_DEBOUNCE_MS);
	}

	public StatRecords(Path file, LongSupplier clock, long debounceMs) {
		this.file = Objects.requireNonNull(file, "file");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.debounceMs = Math.max(0L, debounceMs);
	}

	public static StatRecords get() {
		StatRecords current = defaultInstance;
		if (current != null) {
			return current;
		}
		synchronized (StatRecords.class) {
			if (defaultInstance == null) {
				Path path = CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve(FILE_NAME);
				StatRecords created = new StatRecords(path);
				long resetSeq = PlayerFullReset.localResetSequence();
				PlayerFullReset.addResetListener(created::resetSeason);
				if (resetSeq > 0L) {
					created.resetSeason();
				}
				Runtime.getRuntime().addShutdownHook(new Thread(created::flushSync, "CCLive-StatRecords-Shutdown"));
				defaultInstance = created;
			}
			return defaultInstance;
		}
	}

	// ------------------------------------------------------------------ static convenience hooks

	public static boolean observeCoins(long coins) {
		return get().recordCoins(coins);
	}

	public static boolean observeSouls(long souls) {
		return get().recordSouls(souls);
	}

	public static boolean observeCactus(long cactus) {
		return get().recordCactus(cactus);
	}

	public static boolean observeFloor(int floor) {
		return get().recordFloor(floor);
	}

	public static long observeAincraftMaterialActionBar(String name, long frontAmount, long bagTotal) {
		return get().recordAincraftMaterialActionBar(name, frontAmount, bagTotal);
	}

	public static long observeFarmzoneResourceActionBar(String name, long frontAmount, long bagTotal) {
		return get().recordFarmzoneResourceActionBar(name, frontAmount, bagTotal);
	}

	public static void addSeasonMaterials(Map<String, Long> deltas) {
		get().recordSeasonMaterials(deltas);
	}

	public static void addSeasonResources(Map<String, Long> deltas) {
		get().recordSeasonResources(deltas);
	}

	public static Snapshot currentSnapshot() {
		return get().snapshot();
	}

	// ------------------------------------------------------------------ instance updates

	public synchronized boolean recordCoins(long coins) {
		ensureLoaded();
		if (coins <= maxCoins || coins <= 0L) {
			return false;
		}
		maxCoins = coins;
		maxCoinsAtMs = clock.getAsLong();
		scheduleSave();
		return true;
	}

	public synchronized boolean recordSouls(long souls) {
		ensureLoaded();
		if (souls <= maxSouls || souls <= 0L) {
			return false;
		}
		maxSouls = souls;
		maxSoulsAtMs = clock.getAsLong();
		scheduleSave();
		return true;
	}

	public synchronized boolean recordCactus(long cactus) {
		ensureLoaded();
		if (cactus <= maxCactus || cactus <= 0L) {
			return false;
		}
		maxCactus = cactus;
		maxCactusAtMs = clock.getAsLong();
		scheduleSave();
		return true;
	}

	public synchronized boolean recordFloor(int floor) {
		ensureLoaded();
		if (floor <= highestFloor || floor <= 0) {
			return false;
		}
		highestFloor = floor;
		scheduleSave();
		return true;
	}

	/**
	 * Credits an Aincraft floor material drop observed in {@code ActionBarData}, deduplicating
	 * repeated action bar frames and counting-up prefixes.
	 */
	public synchronized long recordAincraftMaterialActionBar(String name, long frontAmount, long bagTotal) {
		ensureLoaded();
		return applyActionBarGain(aincraftActionBarState, seasonMaterials, name, frontAmount, bagTotal);
	}

	/**
	 * Credits a Farmzone resource drop observed in {@code ClipboardFarmzoneActionBar}, deduplicating
	 * repeated action bar frames and counting-up prefixes.
	 */
	public synchronized long recordFarmzoneResourceActionBar(String name, long frontAmount, long bagTotal) {
		ensureLoaded();
		return applyActionBarGain(farmzoneActionBarState, seasonResources, name, frontAmount, bagTotal);
	}

	public synchronized void recordSeasonMaterials(Map<String, Long> deltas) {
		ensureLoaded();
		if (mergePositiveEntries(seasonMaterials, deltas)) {
			scheduleSave();
		}
	}

	public synchronized void recordSeasonResources(Map<String, Long> deltas) {
		ensureLoaded();
		if (mergePositiveEntries(seasonResources, deltas)) {
			scheduleSave();
		}
	}

	/** Clears season material and resource totals and resets the season start timestamp to now. */
	public synchronized void resetSeason() {
		ensureLoaded();
		seasonMaterials.clear();
		seasonResources.clear();
		aincraftActionBarState.clear();
		farmzoneActionBarState.clear();
		seasonStartedAtMs = clock.getAsLong();
		if (pendingSave != null) {
			pendingSave.cancel(false);
			pendingSave = null;
		}
		dirty = false;
		writeSnapshot(snapshotLocked());
	}

	public synchronized Snapshot snapshot() {
		ensureLoaded();
		return snapshotLocked();
	}

	/** Flushes any pending debounced save immediately to disk. */
	public void flushSync() {
		Snapshot snap;
		synchronized (this) {
			if (!loaded || !dirty) {
				return;
			}
			if (pendingSave != null) {
				pendingSave.cancel(false);
				pendingSave = null;
			}
			dirty = false;
			snap = snapshotLocked();
		}
		writeSnapshot(snap);
	}

	// ------------------------------------------------------------------ pure action-bar deduplication

	private long applyActionBarGain(
			Map<String, ActionBarTrackState> stateMap,
			Map<String, Long> targetTotals,
			String rawName,
			long frontAmount,
			long bagTotal) {
		String name = sanitizeName(rawName);
		if (name.isEmpty() || bagTotal < 0L) {
			return 0L;
		}
		String key = name.toLowerCase(Locale.ROOT);
		ActionBarTrackState prev = stateMap.get(key);
		long credited = computeActionBarCredit(prev, frontAmount, bagTotal);
		stateMap.put(key, new ActionBarTrackState(bagTotal, Math.max(0L, frontAmount)));
		if (credited > 0L) {
			mergeSingle(targetTotals, name, credited);
			scheduleSave();
		}
		return credited;
	}

	static long computeActionBarCredit(ActionBarTrackState prev, long frontAmount, long bagTotal) {
		long safeFront = Math.max(0L, frontAmount);
		if (prev == null) {
			// Only credit the explicit drop prefix on first sight so pre-existing bag stock is excluded.
			return safeFront;
		}
		if (bagTotal == prev.lastTotal && safeFront == prev.lastFront) {
			return 0L;
		}
		if (bagTotal < prev.lastTotal) {
			return safeFront;
		}
		long delta = bagTotal - prev.lastTotal;
		if (delta == 0L) {
			return 0L;
		}
		if (safeFront <= 0L) {
			return delta;
		}
		boolean countsUp = safeFront != delta && safeFront - prev.lastFront == delta;
		return countsUp ? delta : Math.min(delta, safeFront);
	}

	private static boolean mergePositiveEntries(Map<String, Long> target, Map<String, Long> deltas) {
		if (deltas == null || deltas.isEmpty()) {
			return false;
		}
		boolean changed = false;
		for (Map.Entry<String, Long> entry : deltas.entrySet()) {
			String name = sanitizeName(entry.getKey());
			Long delta = entry.getValue();
			if (!name.isEmpty() && delta != null && delta > 0L) {
				mergeSingle(target, name, delta);
				changed = true;
			}
		}
		return changed;
	}

	private static void mergeSingle(Map<String, Long> target, String name, long delta) {
		if (delta <= 0L || name.isEmpty()) {
			return;
		}
		target.merge(name, delta, (existing, added) -> safeAdd(existing, added));
	}

	private static long safeAdd(long a, long b) {
		try {
			return Math.addExact(a, b);
		} catch (ArithmeticException e) {
			return Long.MAX_VALUE;
		}
	}

	private static String sanitizeName(String name) {
		return name == null ? "" : name.trim();
	}

	// ------------------------------------------------------------------ JSON persistence

	private Snapshot snapshotLocked() {
		return new Snapshot(
				maxCoins,
				maxCoinsAtMs,
				maxSouls,
				maxSoulsAtMs,
				maxCactus,
				maxCactusAtMs,
				highestFloor,
				seasonStartedAtMs,
				Map.copyOf(new LinkedHashMap<>(seasonMaterials)),
				Map.copyOf(new LinkedHashMap<>(seasonResources)));
	}

	private void ensureLoaded() {
		if (loaded) {
			return;
		}
		loaded = true;
		seasonStartedAtMs = clock.getAsLong();
		if (!Files.isRegularFile(file)) {
			return;
		}
		try {
			String raw = Files.readString(file, StandardCharsets.UTF_8);
			if (raw == null || raw.isBlank()) {
				return;
			}
			JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
			applyJson(root);
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read {}, backing up as .broken", file, e);
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException copyErr) {
				LOGGER.warn("Could not back up corrupt {}", file, copyErr);
			}
		}
	}

	private void applyJson(JsonObject root) {
		maxCoins = readNonNegativeLong(root, "maxCoins", 0L);
		maxCoinsAtMs = readNonNegativeLong(root, "maxCoinsAtMs", 0L);
		maxSouls = readNonNegativeLong(root, "maxSouls", 0L);
		maxSoulsAtMs = readNonNegativeLong(root, "maxSoulsAtMs", 0L);
		maxCactus = readNonNegativeLong(root, "maxCactus", 0L);
		maxCactusAtMs = readNonNegativeLong(root, "maxCactusAtMs", 0L);
		highestFloor = (int) Math.min(Integer.MAX_VALUE, readNonNegativeLong(root, "highestFloor", 0L));
		long loadedSeasonStart = readNonNegativeLong(root, "seasonStartedAtMs", 0L);
		if (loadedSeasonStart > 0L) {
			seasonStartedAtMs = loadedSeasonStart;
		}
		readCountMap(root, "seasonMaterials", seasonMaterials);
		readCountMap(root, "seasonResources", seasonResources);
	}

	private static long readNonNegativeLong(JsonObject root, String key, long fallback) {
		if (!root.has(key) || !root.get(key).isJsonPrimitive()) {
			return fallback;
		}
		try {
			return Math.max(0L, root.get(key).getAsLong());
		} catch (RuntimeException e) {
			return fallback;
		}
	}

	private static void readCountMap(JsonObject root, String key, Map<String, Long> target) {
		if (!root.has(key) || !root.get(key).isJsonObject()) {
			return;
		}
		for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject(key).entrySet()) {
			String name = sanitizeName(entry.getKey());
			if (name.isEmpty() || !entry.getValue().isJsonPrimitive()) {
				continue;
			}
			try {
				long val = entry.getValue().getAsLong();
				if (val > 0L) {
					mergeSingle(target, name, val);
				}
			} catch (RuntimeException ignored) {
				// Skip malformed entry
			}
		}
	}

	private void scheduleSave() {
		dirty = true;
		if (debounceMs <= 0L) {
			dirty = false;
			writeSnapshot(snapshotLocked());
			return;
		}
		if (pendingSave != null && !pendingSave.isDone()) {
			return;
		}
		pendingSave = SAVE_EXECUTOR.schedule(() -> {
			Snapshot snap;
			synchronized (this) {
				pendingSave = null;
				if (!dirty) {
					return;
				}
				dirty = false;
				snap = snapshotLocked();
			}
			writeSnapshot(snap);
		}, debounceMs, TimeUnit.MILLISECONDS);
	}

	private void writeSnapshot(Snapshot snap) {
		JsonObject root = toJson(snap);
		synchronized (ioLock) {
			try {
				Path parent = file.getParent();
				if (parent != null) {
					Files.createDirectories(parent);
				}
				Path temp = file.resolveSibling(file.getFileName() + ".tmp");
				Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				LOGGER.warn("Could not write {}", file, e);
			}
		}
	}

	static JsonObject toJson(Snapshot snap) {
		JsonObject root = new JsonObject();
		root.addProperty("maxCoins", snap.maxCoins());
		root.addProperty("maxCoinsAtMs", snap.maxCoinsAtMs());
		root.addProperty("maxSouls", snap.maxSouls());
		root.addProperty("maxSoulsAtMs", snap.maxSoulsAtMs());
		root.addProperty("maxCactus", snap.maxCactus());
		root.addProperty("maxCactusAtMs", snap.maxCactusAtMs());
		root.addProperty("highestFloor", snap.highestFloor());
		root.addProperty("seasonStartedAtMs", snap.seasonStartedAtMs());

		JsonObject materialsObj = new JsonObject();
		snap.seasonMaterials().forEach(materialsObj::addProperty);
		root.add("seasonMaterials", materialsObj);

		JsonObject resourcesObj = new JsonObject();
		snap.seasonResources().forEach(resourcesObj::addProperty);
		root.add("seasonResources", resourcesObj);
		return root;
	}
}
