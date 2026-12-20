package net.felix.utilities.Town.recycler;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.felix.CCLiveUtilities;
import net.felix.CCLiveUtilitiesConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Remembers how much each material still yields in the recycler this month ("Verfallsrate").
 * Flow: the material clicked in the selection menu ("Materialien" behind a pack glyph, formerly
 * "Material auswählen") and the right value of "Verfallsrate" in "Materialien Anzahl" are kept as pending;
 * only the chat confirmation "You have added N X to the recycler slot K." (German: "Du hast N X zum
 * Recycler-Slot K hinzugefügt.") stores the value.
 * Tooltips in the selection menu and in "Mob-Materialien" show it.
 */
public final class RecyclerDecay {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "recycler-decay.json";

	/** Old title of the selection menu. */
	static final String SELECT_TITLE_OLD = "Material auswählen";
	/** Current title of the selection menu once the pack glyphs are removed. */
	static final String SELECT_TITLE = "Materialien";
	static final String AMOUNT_TITLE = "Materialien Anzahl";
	static final String OVERVIEW_TITLE = "Mob-Materialien";
	/** A pending value older than this no longer belongs to the confirmation. */
	static final long PENDING_MAX_AGE_MS = 5 * 60_000L;

	/** Recycler confirmations per client language; group 2 is the material. */
	private static final List<Pattern> ADDED = List.of(
			Pattern.compile("You have added (\\d+) (.+?) to the recycler slot \\d+\\.?"),
			Pattern.compile("Du hast (\\d+) (.+?) zum Recycler-Slot \\d+ hinzugefügt\\.?"));
	private static final Pattern DECAY_LINE = Pattern.compile("^Verfallsrate:(.*)$");
	private static final Pattern PERCENT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*%");
	private static final Pattern OVERVIEW_LINE = Pattern.compile("^(.+?) \\((\\d[\\d.,]*)\\)$");

	private static final Map<String, Double> remaining = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private static String selectedMaterial;
	private static double pendingPercent = Double.NaN;
	private static long pendingAt;
	private static boolean initialized;

	private RecyclerDecay() {
	}

	public static void initialize() {
		if (initialized) {
			return;
		}
		initialized = true;
		load();
		ClientTickEvents.END_CLIENT_TICK.register(RecyclerDecay::onClientTick);
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				onChat(message.getString());
			}
		});
		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> decorateTooltip(stack, lines));
	}

	// ---- pure parsing ----

	/** Material name of a recycler confirmation, or null. */
	static String parseAddedMaterial(String chat) {
		if (chat == null) {
			return null;
		}
		String clean = chat.replaceAll("§.", "");
		for (Pattern pattern : ADDED) {
			Matcher matcher = pattern.matcher(clean);
			if (matcher.find()) {
				return matcher.group(2).trim();
			}
		}
		return null;
	}

	/**
	 * "Verfallsrate: 38.20% -> 38.13%": {@code current} is the yield now (left), {@code after} the yield after adding the
	 * chosen amount (right, NaN without an arrow).
	 */
	record Decay(double current, double after) {
		/** Only a reading whose right value is lower describes an amount that is about to be added. */
		boolean describesAdding() {
			return !Double.isNaN(after) && after < current;
		}
	}

	static Optional<Decay> parseDecay(List<String> loreLines) {
		for (String line : loreLines) {
			Matcher matcher = DECAY_LINE.matcher(line.replaceAll("§.", "").trim());
			if (!matcher.matches()) {
				continue;
			}
			List<Double> values = new ArrayList<>();
			Matcher percent = PERCENT.matcher(matcher.group(1));
			while (percent.find()) {
				values.add(Double.parseDouble(percent.group(1).replace(',', '.')));
			}
			if (values.isEmpty()) {
				LOGGER.debug("[Recycler] Unreadable decay rate: {}", line);
				continue;
			}
			boolean arrow = matcher.group(1).contains("->") && values.size() > 1;
			return Optional.of(new Decay(values.get(0), arrow ? values.get(values.size() - 1) : Double.NaN));
		}
		return Optional.empty();
	}

	/**
	 * Whether a menu title is the material selection: "Materialien" behind a pack glyph, or the old title.
	 * "Mob-Materialien" and "Materialien Anzahl" are not.
	 */
	static boolean isSelectTitle(String title) {
		if (title == null) {
			return false;
		}
		String clean = title.replaceAll("§.", "");
		if (clean.contains(SELECT_TITLE_OLD)) {
			return true;
		}
		// Pack glyphs are CJK code points; keep only Latin letters, spaces and dashes.
		return clean.replaceAll("[^\\p{IsLatin}\\s-]", "").trim().equals(SELECT_TITLE);
	}

	/** Material name of a "Wardenpanzer (24963)" line in the overview, or null. */
	static String parseOverviewMaterial(String line) {
		Matcher matcher = OVERVIEW_LINE.matcher(line.replaceAll("§.", "").trim());
		return matcher.matches() ? matcher.group(1).trim() : null;
	}

	/** Color steps chosen by the user: from 75 % green, from 50 % yellow, from 25 % orange, below red. */
	static int colorFor(double percent) {
		if (percent >= 75.0) {
			return 0x55FF55;
		}
		if (percent >= 50.0) {
			return 0xFFFF55;
		}
		if (percent >= 25.0) {
			return 0xFFAA00;
		}
		return 0xFF5555;
	}

	static String formatPercent(double percent) {
		return String.format(Locale.ROOT, "%.2f%%", percent);
	}

	// ---- state ----

	/** Remaining yield of a material in percent; 100 if it was not recycled since the last reset. */
	public static double remainingPercent(String material) {
		synchronized (remaining) {
			return remaining.getOrDefault(material, 100.0);
		}
	}

	/** Monthly reset by the game mode; called from the config button. */
	public static void reset() {
		synchronized (remaining) {
			remaining.clear();
		}
		save();
	}

	private static boolean enabled() {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		return config.recyclerDecayEnabled && CCLiveUtilitiesConfig.isModRuntimeEnabled();
	}

	/** Remembers the material clicked in "Material auswählen" (called from the screen click hook). */
	public static void onContainerClick(AbstractContainerScreen<?> screen, Slot hovered) {
		if (screen == null || hovered == null || !hovered.hasItem() || !enabled()) {
			return;
		}
		if (isSelectTitle(screen.getTitle().getString())) {
			selectedMaterial = hovered.getItem().getHoverName().getString().trim();
			pendingPercent = Double.NaN;
		}
	}

	private static void onClientTick(Minecraft client) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || !enabled()) {
			return;
		}
		if (!screen.getTitle().getString().contains(AMOUNT_TITLE)) {
			return;
		}
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container == client.player.getInventory() || !slot.hasItem()) {
				continue;
			}
			Optional<Decay> decay = parseDecay(loreOf(slot.getItem()));
			if (decay.isPresent()) {
				onDecayShown(decay.get());
				return;
			}
		}
	}

	/**
	 * The left value is the real yield now: it only replaces the stored one when lower (e.g. added without the mod).
	 * The right value is kept until the chat confirms; readings without a drop (amount reset after confirming) are
	 * ignored so they cannot replace it with the left value.
	 */
	private static void onDecayShown(Decay decay) {
		if (selectedMaterial != null && decay.current() < remainingPercent(selectedMaterial)) {
			synchronized (remaining) {
				remaining.put(selectedMaterial, decay.current());
			}
			save();
		}
		if (decay.describesAdding()) {
			pendingPercent = decay.after();
			pendingAt = System.currentTimeMillis();
		}
	}

	static void onChat(String text) {
		String material = parseAddedMaterial(text);
		if (material == null || !enabled()) {
			return;
		}
		boolean fresh = !Double.isNaN(pendingPercent)
				&& System.currentTimeMillis() - pendingAt <= PENDING_MAX_AGE_MS;
		boolean sameMaterial = selectedMaterial == null || selectedMaterial.equalsIgnoreCase(material);
		if (!fresh || !sameMaterial) {
			LOGGER.info("[Recycler] Added {} without a matching decay rate (selected {}, fresh {})",
					material, selectedMaterial, fresh);
			return;
		}
		synchronized (remaining) {
			remaining.put(material, pendingPercent);
		}
		pendingPercent = Double.NaN;
		save();
	}

	private static void decorateTooltip(ItemStack stack, List<Component> lines) {
		Minecraft client = Minecraft.getInstance();
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || !enabled() || lines.isEmpty()) {
			return;
		}
		String title = screen.getTitle().getString();
		if (isSelectTitle(title)) {
			// Selection menu: one material per item, the percentage goes behind its name.
			if (stack != null && !stack.isEmpty()) {
				appendPercent(lines, 0, stack.getHoverName().getString().trim());
			}
			return;
		}
		if (!title.contains(OVERVIEW_TITLE)) {
			return;
		}
		for (int i = 0; i < lines.size(); i++) {
			String material = parseOverviewMaterial(lines.get(i).getString());
			if (material != null) {
				appendPercent(lines, i, material);
			}
		}
	}

	private static void appendPercent(List<Component> lines, int index, String material) {
		double percent = remainingPercent(material);
		MutableComponent line = lines.get(index).copy();
		line.append(Component.literal(" " + formatPercent(percent))
				.setStyle(Style.EMPTY.withColor(colorFor(percent)).withItalic(false)));
		lines.set(index, line);
	}

	private static List<String> loreOf(ItemStack stack) {
		List<String> lines = new ArrayList<>();
		var lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				lines.add(line.getString());
			}
		}
		return lines;
	}

	// ---- persistence ----

	private static Path path() {
		return CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve(FILE);
	}

	private static void load() {
		Path file = path();
		if (!Files.exists(file)) {
			return;
		}
		try {
			Map<String, Double> read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
					new TypeToken<Map<String, Double>>() { }.getType());
			if (read != null) {
				synchronized (remaining) {
					remaining.putAll(read);
				}
			}
		} catch (Exception e) {
			LOGGER.warn("[Recycler] Could not read {}: {}", FILE, e.getMessage());
		}
	}

	private static void save() {
		try {
			Path file = path();
			Files.createDirectories(file.getParent());
			String json;
			synchronized (remaining) {
				json = GSON.toJson(new TreeMap<>(remaining));
			}
			Files.writeString(file, json, StandardCharsets.UTF_8);
		} catch (Exception e) {
			LOGGER.warn("[Recycler] Could not save {}: {}", FILE, e.getMessage());
		}
	}
}
