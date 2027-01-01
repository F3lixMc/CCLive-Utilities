package net.felix.utilities.Other.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonConfigFilesTest {

	private static final JsonConfigFiles.Parser<JsonObject> JSON =
			content -> JsonParser.parseString(content).getAsJsonObject();

	@TempDir
	Path directory;
	private Path file;
	private Path backup;
	private Path broken;

	@BeforeEach
	void paths() {
		file = directory.resolve("stats.json");
		backup = directory.resolve("stats.json.bak");
		broken = directory.resolve("stats.json.broken");
	}

	@Test
	void writesAndReadsWithoutLeftovers() throws Exception {
		JsonConfigFiles.writeDurably(file, "{\"a\":1}");
		assertEquals(1, JsonConfigFiles.readWithBackup(file, JSON).get("a").getAsInt());
		try (var files = Files.list(directory)) {
			assertEquals(1, files.count());
		}
	}

	@Test
	void backupIsReplacedOnlyWhenOldEnough() throws Exception {
		JsonConfigFiles.writeDurably(file, "{\"a\":1}");
		JsonConfigFiles.writeDurably(file, "{\"a\":2}");
		JsonConfigFiles.writeDurably(file, "{\"a\":3}");
		assertEquals("{\"a\":1}", Files.readString(backup));

		Files.setLastModifiedTime(backup, FileTime.fromMillis(System.currentTimeMillis() - 11 * 60_000L));
		JsonConfigFiles.writeDurably(file, "{\"a\":4}");
		assertEquals("{\"a\":3}", Files.readString(backup));
	}

	@Test
	void damagedFileIsReplacedByItsBackup() throws Exception {
		for (byte[] damaged : new byte[][] {new byte[469], new byte[0], "{\"a\":".getBytes()}) {
			Files.writeString(backup, "{\"a\":7}");
			Files.write(file, damaged);
			assertEquals(7, JsonConfigFiles.readWithBackup(file, JSON).get("a").getAsInt());
			assertEquals("{\"a\":7}", Files.readString(file));
		}
		assertArrayEquals(new byte[469], Files.readAllBytes(broken), "the first damaged copy must stay");
	}

	@Test
	void parserWithoutResultCountsAsDamaged() throws Exception {
		Files.writeString(file, "");
		assertNull(JsonConfigFiles.readWithBackup(file, content -> null));
		assertTrue(Files.exists(broken));
	}

	@Test
	void deletedFileStaysDeleted() throws Exception {
		Files.writeString(backup, "{\"a\":7}");
		assertNull(JsonConfigFiles.readWithBackup(file, JSON));
		assertFalse(Files.exists(file));
	}

	@Test
	void delayedSavesAreCombinedAndWriteTheLatestState() throws Exception {
		AtomicInteger value = new AtomicInteger();
		AtomicInteger writes = new AtomicInteger();
		for (int i = 0; i < 50; i++) {
			value.incrementAndGet();
			JsonConfigFiles.saveLater(file, () -> {
				writes.incrementAndGet();
				return "{\"a\":" + value.get() + "}";
			});
		}
		long deadline = System.currentTimeMillis() + 10_000L;
		while (!Files.exists(file) && System.currentTimeMillis() < deadline) {
			Thread.sleep(20L);
		}
		assertEquals("{\"a\":50}", Files.readString(file));
		assertEquals(1, writes.get());
	}

	@Test
	void readSeesAnOpenDelayedSave() {
		JsonConfigFiles.saveLater(file, "{\"a\":5}");
		assertEquals(5, JsonConfigFiles.readObject(file).get("a").getAsInt());
	}

	@Test
	void directWriteReplacesAnOpenDelayedSave() throws Exception {
		JsonConfigFiles.saveLater(file, "{\"a\":1}");
		JsonConfigFiles.writeDurably(file, "{}");
		Thread.sleep(1_500L);
		assertEquals("{}", Files.readString(file), "a reset must not be undone by an older save");
	}
}
