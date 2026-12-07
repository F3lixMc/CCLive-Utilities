package net.felix.utilities.Factory.essencefarm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.ToLongFunction;
import net.felix.CCLiveUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Persists estimated essence gains since the last bag snapshot in
 * {@code config/cclive-utilities/essence_farm_gains.json}.
 * Each entry keeps the snapshot value {@code base} on which the estimate started so a newer bag
 * snapshot automatically invalidates stale gains.
 */
public final class EssenceFarmGains {

	/** Estimated essences gained since the bag snapshot {@code base}. */
	public record Entry(long base, double gained) {
	}

	/** Told when a newer bag snapshot replaces an estimate: real stock change and the estimate it replaces. */
	public interface RebaseListener {
		void onRebase(String bagKey, long realGain, double estimatedGain);
	}

	/**
	 * Ratio of real bag gains to uncalibrated kill estimates. Older samples fade so a changed drop rate
	 * shows up after a few bag checks.
	 */
	public record Calibration(double real, double raw) {
		/** Estimates below this many essences say too little about the rate. */
		static final double MIN_RAW = 500.0;
		/** Weight left for the older samples when a new one arrives. */
		static final double DECAY = 0.7;
		static final double MIN_FACTOR = 0.05;
		static final double MAX_FACTOR = 2.0;

		/** Factor applied to the stats drop chance, 1 while nothing was measured. */
		public double factor() {
			if (!(raw > 0.0) || !(real >= 0.0)) {
				return 1.0;
			}
			return Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, real / raw));
		}

		/** Adds one bag check; implausible samples (spent essences, tiny estimates) are ignored. */
		public Calibration add(long realGain, double rawEstimate) {
			if (realGain < 0L || !Double.isFinite(rawEstimate) || rawEstimate < MIN_RAW) {
				return this;
			}
			return new Calibration(real * DECAY + realGain, raw * DECAY + rawEstimate);
		}
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "essence_farm_gains.json";
	static final long DEFAULT_DEBOUNCE_MS = 500L;

	private final Path file;
	private final ToLongFunction<String> snapshotReader;
	private final long debounceMs;
	private final Object fileLock = new Object();
	private final Map<String, Entry> entries = new TreeMap<>();
	private boolean loaded;
	private boolean dirty;
	private boolean saveScheduled;
	private ScheduledExecutorService scheduler;
	private ScheduledFuture<?> pendingSave;
	private volatile RebaseListener rebaseListener;

	public EssenceFarmGains(Path file, ToLongFunction<String> snapshotReader, long debounceMs) {
		this.file = file;
		this.snapshotReader = snapshotReader;
		this.debounceMs = Math.max(0L, debounceMs);
	}

	public void setRebaseListener(RebaseListener listener) {
		this.rebaseListener = listener;
	}

	static Path defaultPath() {
		return CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve(FILE);
	}

	/**
	 * Keeps only persisted entries whose {@code base} still matches the current bag snapshot.
	 * A changed snapshot means the bag was re-read and already includes the estimated gains.
	 */
	static Map<String, Entry> reconcile(Map<String, Entry> loaded, ToLongFunction<String> snapshotReader) {
		return reconcile(loaded, snapshotReader, null);
	}

	static Map<String, Entry> reconcile(Map<String, Entry> loaded, ToLongFunction<String> snapshotReader,
			RebaseListener listener) {
		Map<String, Entry> kept = new TreeMap<>();
		if (loaded == null || loaded.isEmpty()) {
			return kept;
		}
		for (Map.Entry<String, Entry> item : loaded.entrySet()) {
			String key = item.getKey();
			Entry entry = item.getValue();
			if (!isValidEntry(key, entry)) {
				continue;
			}
			long stored = Math.max(0L, snapshotReader.applyAsLong(key));
			if (stored == entry.base()) {
				kept.put(key, entry);
			} else {
				notifyRebase(listener, key, entry, stored);
			}
		}
		return kept;
	}

	static long effectiveStock(Entry entry, long storedSnapshot) {
		long base = Math.max(0L, storedSnapshot);
		if (entry != null && entry.base() == base) {
			return base + Math.round(entry.gained());
		}
		return base;
	}

	static Entry mergeGain(Entry existing, long storedSnapshot, double delta) {
		long base = Math.max(0L, storedSnapshot);
		if (!Double.isFinite(delta) || delta <= 0.0) {
			return existing;
		}
		if (existing != null && existing.base() == base) {
			return new Entry(base, existing.gained() + delta);
		}
		return new Entry(base, delta);
	}

	private static void notifyRebase(RebaseListener listener, String key, Entry replaced, long stored) {
		if (listener == null || replaced == null) {
			return;
		}
		try {
			listener.onRebase(key, stored - replaced.base(), replaced.gained());
		} catch (RuntimeException e) {
			LOGGER.warn("[EssenceFarm] Yield calibration failed: {}", e.getMessage());
		}
	}

	private static boolean isValidEntry(String key, Entry entry) {
		return key != null && !key.isBlank()
				&& entry != null
				&& entry.base() >= 0L
				&& Double.isFinite(entry.gained())
				&& entry.gained() > 0.0;
	}

	/** Returns the bag snapshot plus estimated gains since that snapshot, dropping stale estimates. */
	public long stockOf(String bagKey, long storedSnapshot) {
		long stored = Math.max(0L, storedSnapshot);
		if (bagKey == null || bagKey.isBlank()) {
			return stored;
		}
		synchronized (this) {
			ensureLoadedLocked();
			Entry existing = entries.get(bagKey);
			if (existing != null && existing.base() != stored) {
				entries.remove(bagKey);
				scheduleSaveLocked();
				notifyRebase(rebaseListener, bagKey, existing, stored);
				return stored;
			}
			return effectiveStock(existing, stored);
		}
	}

	/** Adds estimated essences from a kill on top of the current bag snapshot. */
	public void recordGain(String bagKey, double delta, long storedSnapshot) {
		if (bagKey == null || bagKey.isBlank() || !Double.isFinite(delta) || delta <= 0.0) {
			return;
		}
		long stored = Math.max(0L, storedSnapshot);
		synchronized (this) {
			ensureLoadedLocked();
			Entry existing = entries.get(bagKey);
			if (existing != null && existing.base() != stored) {
				notifyRebase(rebaseListener, bagKey, existing, stored);
			}
			entries.put(bagKey, mergeGain(existing, stored, delta));
			scheduleSaveLocked();
		}
	}

	/** Clears persisted gains for a bag key after an authoritative stock update. */
	public void clear(String bagKey) {
		if (bagKey == null || bagKey.isBlank()) {
			return;
		}
		synchronized (this) {
			ensureLoadedLocked();
			if (entries.remove(bagKey) != null) {
				scheduleSaveLocked();
			}
		}
	}

	/** Writes any pending changes immediately and atomically. */
	public void flush() {
		synchronized (fileLock) {
			JsonObject snapshot;
			synchronized (this) {
				if (pendingSave != null) {
					pendingSave.cancel(false);
					pendingSave = null;
				}
				saveScheduled = false;
				if (!dirty) {
					return;
				}
				dirty = false;
				snapshot = toJsonLocked();
			}
			writeFile(snapshot);
		}
	}

	void close() {
		flush();
		ScheduledExecutorService toShutdown;
		synchronized (this) {
			toShutdown = scheduler;
			scheduler = null;
		}
		if (toShutdown != null) {
			toShutdown.shutdown();
		}
	}

	private void ensureLoadedLocked() {
		if (loaded) {
			return;
		}
		loaded = true;
		Map<String, Entry> raw = readFromDisk();
		if (raw.isEmpty()) {
			return;
		}
		Map<String, Entry> valid = reconcile(raw, snapshotReader, rebaseListener);
		entries.putAll(valid);
		if (valid.size() != raw.size()) {
			scheduleSaveLocked();
		}
	}

	private void scheduleSaveLocked() {
		dirty = true;
		if (saveScheduled) {
			return;
		}
		saveScheduled = true;
		if (scheduler == null || scheduler.isShutdown()) {
			scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
				Thread thread = new Thread(r, "EssenceFarmGains-Save");
				thread.setDaemon(true);
				return thread;
			});
		}
		pendingSave = scheduler.schedule(this::runScheduledFlush, debounceMs, TimeUnit.MILLISECONDS);
	}

	private void runScheduledFlush() {
		synchronized (this) {
			saveScheduled = false;
			pendingSave = null;
		}
		flush();
	}

	private Map<String, Entry> readFromDisk() {
		Map<String, Entry> result = new LinkedHashMap<>();
		if (file == null || !Files.exists(file)) {
			return result;
		}
		try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonElement parsed = JsonParser.parseReader(reader);
			if (!parsed.isJsonObject()) {
				LOGGER.warn("[EssenceFarm] Ignoring gains file with non-object root");
				return result;
			}
			JsonObject root = parsed.getAsJsonObject();
			for (Map.Entry<String, JsonElement> item : root.entrySet()) {
				Entry entry = parseEntry(item.getValue());
				if (isValidEntry(item.getKey(), entry)) {
					result.put(item.getKey(), entry);
				}
			}
		} catch (Exception e) {
			LOGGER.warn("[EssenceFarm] Could not read gains: {}", e.getMessage());
		}
		return result;
	}

	private static Entry parseEntry(JsonElement element) {
		if (element == null || !element.isJsonObject()) {
			return null;
		}
		JsonObject obj = element.getAsJsonObject();
		JsonElement baseEl = obj.get("base");
		JsonElement gainedEl = obj.get("gained");
		if (baseEl == null || gainedEl == null
				|| !baseEl.isJsonPrimitive() || !baseEl.getAsJsonPrimitive().isNumber()
				|| !gainedEl.isJsonPrimitive() || !gainedEl.getAsJsonPrimitive().isNumber()) {
			return null;
		}
		return new Entry(baseEl.getAsLong(), gainedEl.getAsDouble());
	}

	private JsonObject toJsonLocked() {
		JsonObject root = new JsonObject();
		for (Map.Entry<String, Entry> item : entries.entrySet()) {
			JsonObject obj = new JsonObject();
			obj.addProperty("base", item.getValue().base());
			obj.addProperty("gained", item.getValue().gained());
			root.add(item.getKey(), obj);
		}
		return root;
	}

	private void writeFile(JsonObject root) {
		if (file == null) {
			return;
		}
		Path temp = null;
		try {
			Path target = file.toAbsolutePath();
			Path parent = target.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			temp = Files.createTempFile(parent, target.getFileName() + "-", ".tmp");
			Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
			try {
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
			temp = null;
		} catch (Exception e) {
			LOGGER.warn("[EssenceFarm] Could not save gains: {}", e.getMessage());
		} finally {
			if (temp != null) {
				try {
					Files.deleteIfExists(temp);
				} catch (Exception cleanupError) {
					LOGGER.warn("[EssenceFarm] Could not delete temporary gains file: {}", cleanupError.getMessage());
				}
			}
		}
	}
}
