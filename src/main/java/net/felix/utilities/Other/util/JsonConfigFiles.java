package net.felix.utilities.Other.util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Locates the JSON config files and stores player data so that it survives a power loss.
 *
 * <p>Without a forced write the system may keep the content of a new file in memory for a while. If the power fails
 * in that time, the file has its name and size but only zero bytes, even if it was written to a temporary file first.
 */
public final class JsonConfigFiles {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/files");
	/** A backup is replaced only when it is older than this, so it is never from the same moment as the file. */
	private static final long BACKUP_INTERVAL_MS = TimeUnit.MINUTES.toMillis(10);
	private static final long SAVE_DELAY_MS = 1000L;
	private static final int MAX_LOGGED_REASON = 200;

	/** Turns file content into a value; throws or returns null if the content is not usable. */
	@FunctionalInterface
	public interface Parser<T> {
		T parse(String content) throws Exception;
	}

	private JsonConfigFiles() {
	}

	// ---- crash-safe storage ----

	/**
	 * Replaces the file with the content, which is on the disk before the old file goes away. The previous state is
	 * kept as {@code .bak} every few minutes. Replaces an open {@link #saveLater} of the file. Waits for the disk: do
	 * not call it regularly on the render thread, use {@link #saveLater} there.
	 */
	public static void writeDurably(Path file, String content) throws IOException {
		DelayedSaves.writeNow(file, content);
	}

	private static void writeWithBackup(Path file, String content) throws IOException {
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path backup = sibling(file, ".bak");
		if (Files.isRegularFile(file) && (!Files.isRegularFile(backup)
				|| System.currentTimeMillis() - Files.getLastModifiedTime(backup).toMillis() >= BACKUP_INTERVAL_MS)) {
			replace(backup, Files.readAllBytes(file));
		}
		replace(file, content.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Reads a file written by {@link #writeDurably}. A damaged file is kept as {@code .broken} and replaced by its
	 * backup. Null if the file does not exist or neither the file nor the backup is usable.
	 */
	public static <T> T readWithBackup(Path file, Parser<T> parser) {
		DelayedSaves.write(DelayedSaves.key(file));
		if (!Files.isRegularFile(file)) {
			return null;
		}
		try {
			return parse(file, parser);
		} catch (Exception e) {
			LOGGER.warn("{} is damaged, trying the backup: {}", file, reason(e));
		}
		keepBroken(file);
		Path backup = sibling(file, ".bak");
		if (!Files.isRegularFile(backup)) {
			return null;
		}
		T value;
		try {
			value = parse(backup, parser);
		} catch (Exception e) {
			LOGGER.warn("{} is damaged too: {}", backup, reason(e));
			return null;
		}
		try {
			replace(file, Files.readAllBytes(backup));
			LOGGER.info("Restored {} from its backup", file);
		} catch (IOException e) {
			LOGGER.warn("Could not restore {} from its backup: {}", file, reason(e));
		}
		return value;
	}

	/** {@link #readWithBackup} for a file that holds one JSON object. */
	public static JsonObject readObject(Path file) {
		return readWithBackup(file, content -> JsonParser.parseString(content).getAsJsonObject());
	}

	/**
	 * Saves the file shortly after on a background thread. Further calls until then are covered by the same write;
	 * an open save is finished when the game closes.
	 */
	public static void saveLater(Path file, String content) {
		saveLater(file, () -> content);
	}

	/** Like {@link #saveLater(Path, String)}; the content is built on the background thread. */
	public static void saveLater(Path file, Supplier<String> content) {
		DelayedSaves.add(DelayedSaves.key(file), content);
	}

	private static <T> T parse(Path file, Parser<T> parser) throws Exception {
		T value = parser.parse(Files.readString(file, StandardCharsets.UTF_8));
		if (value == null) {
			throw new IOException("no content");
		}
		return value;
	}

	private static void replace(Path file, byte[] content) throws IOException {
		Path temporary = Files.createTempFile(file.toAbsolutePath().getParent(), file.getFileName().toString(), ".tmp");
		try {
			try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
				ByteBuffer buffer = ByteBuffer.wrap(content);
				while (buffer.hasRemaining()) {
					channel.write(buffer);
				}
				channel.force(true);
			}
			try {
				Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	/** Copies a damaged file aside; an older copy stays, it may hold more than the new one. */
	private static void keepBroken(Path file) {
		Path broken = sibling(file, ".broken");
		if (Files.exists(broken)) {
			broken = sibling(file, ".broken-" + System.currentTimeMillis());
		}
		try {
			Files.copy(file, broken);
		} catch (IOException e) {
			LOGGER.warn("Could not keep the damaged {}: {}", file, reason(e));
		}
	}

	private static Path sibling(Path file, String suffix) {
		return file.resolveSibling(file.getFileName() + suffix);
	}

	/** Short error text; JSON errors can quote the whole damaged file. */
	private static String reason(Exception e) {
		String text = e.toString();
		return text.length() <= MAX_LOGGED_REASON ? text : text.substring(0, MAX_LOGGED_REASON) + "...";
	}

	/** Open saves of {@link #saveLater} and the order of all writes. */
	private static final class DelayedSaves {
		private static final Map<Path, Supplier<String>> PENDING = new LinkedHashMap<>();
		/** Held while writing, so an older state never replaces a newer one. */
		private static final Object WRITE_LOCK = new Object();
		private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(task -> {
			Thread thread = new Thread(task, "CCLive-DelayedSaves");
			thread.setDaemon(true);
			return thread;
		});

		static {
			Runtime.getRuntime().addShutdownHook(new Thread(DelayedSaves::writeAll, "CCLive-DelayedSaves-Shutdown"));
		}

		static Path key(Path file) {
			return file.toAbsolutePath().normalize();
		}

		static void writeNow(Path file, String content) throws IOException {
			synchronized (WRITE_LOCK) {
				synchronized (PENDING) {
					PENDING.remove(key(file));
				}
				writeWithBackup(file, content);
			}
		}

		static void add(Path file, Supplier<String> content) {
			synchronized (PENDING) {
				if (PENDING.put(file, content) == null) {
					EXECUTOR.schedule(() -> write(file), SAVE_DELAY_MS, TimeUnit.MILLISECONDS);
				}
			}
		}

		private static void writeAll() {
			List<Path> files;
			synchronized (PENDING) {
				files = List.copyOf(PENDING.keySet());
			}
			files.forEach(DelayedSaves::write);
		}

		static void write(Path file) {
			synchronized (WRITE_LOCK) {
				Supplier<String> content;
				synchronized (PENDING) {
					content = PENDING.remove(file);
				}
				if (content == null) {
					return;
				}
				try {
					writeWithBackup(file, content.get());
				} catch (IOException | RuntimeException e) {
					LOGGER.warn("Could not save {}: {}", file, reason(e));
				}
			}
		}
	}

	// ---- locations ----

	/**
	 * Versucht eine Datei von einem lokalen Pfad zu laden, falls vorhanden, sonst von Mod-Ressourcen
	 */
	public static java.nio.file.Path getConfigFilePath(String fileName) {
		try {
			java.nio.file.Path configDir = net.felix.CCLiveUtilities.getConfigDir();
			java.nio.file.Path modConfigDir = configDir.resolve("cclive-utilities");
			java.nio.file.Path localFile = modConfigDir.resolve(fileName);
			
			// Prüfe ob lokale Datei existiert
			if (java.nio.file.Files.exists(localFile)) {
				return localFile;
			}
		} catch (Exception e) {
			// Ignoriere Fehler
		}
		
		// Fallback zu Mod-Ressourcen
		try {
			String resourcePath;
			if (fileName.equals("MKLevel.json")) {
				resourcePath = "assets/MKLevel.json";
			} else {
				resourcePath = "assets/cclive-utilities/" + fileName;
			}
			
			return FabricLoader.getInstance().getModContainer("cclive-utilities")
				.orElseThrow(() -> new RuntimeException("Mod container not found"))
				.findPath(resourcePath)
				.orElseThrow(() -> new RuntimeException("Config file not found: " + fileName));
		} catch (Exception e) {
			return null;
		}
	}
}
