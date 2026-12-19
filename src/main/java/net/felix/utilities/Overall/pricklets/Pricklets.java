package net.felix.utilities.Overall.pricklets;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Pricklet model: rarities, elements, known Pricklets, area and the recognition of drop messages and items.
 * No Minecraft classes, so everything here is unit tested.
 */
public final class Pricklets {

	/** Drop rarities in tracker order. Eternal Pricklets cannot drop and are not tracked. */
	public enum Rarity {
		COMMON("Gewöhnlich", 0xFFFFFF),
		UNCOMMON("Ungewöhnlich", 0x1EFF00),
		RARE("Selten", 0x0070DD),
		EPIC("Episch", 0xA335EE),
		LEGENDARY("Legendär", 0xFF8000);

		public final String label;
		public final int color;

		Rarity(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	/** Where a drop happened; the session restarts when it changes. */
	public enum Area {
		AINCRAFT("Aincraft"),
		FABRIK("Fabrik"),
		FARMZONE("Farmzone");

		public final String label;

		Area(String label) {
			this.label = label;
		}

		public static Area byLabel(String label) {
			for (Area area : values()) {
				if (area.label.equalsIgnoreCase(label)) {
					return area;
				}
			}
			return null;
		}
	}

	/** Drop kind: the Pricklet itself or a thorn that came with it ("+ Name"). */
	public enum Kind {
		PRICKLET,
		THORN
	}

	/**
	 * Element of a Pricklet with the vanilla item used as its icon. A new element is one constant; keywords match the
	 * German lore text ("Element: Transport") and the English names of the Pricklet list.
	 */
	public enum Element {
		CACTUS("minecraft:cactus", "kakt", "cactus"),
		HUNTING("minecraft:iron_sword", "jag", "hunt"),
		BREWING("minecraft:brewing_stand", "brau", "brew"),
		RECYCLING("minecraft:hopper", "recycl", "wiederverwert"),
		KINDLING("minecraft:flint_and_steel", "feuer", "anzünd", "brenn", "schmelz", "kindl"),
		TRANSPORTING("minecraft:minecart", "transport"),
		FISHING("minecraft:fishing_rod", "fisch", "fish", "angel"),
		MINING("minecraft:iron_pickaxe", "bergbau", "abbau", "mining", "erz"),
		LOGGING("minecraft:iron_axe", "holz", "logging", "forst", "fäll");

		public final String iconItem;
		private final List<String> keywords;

		Element(String iconItem, String... keywords) {
			this.iconItem = iconItem;
			this.keywords = List.of(keywords);
		}

		/** Element named by a lore value or list entry, null if unknown. */
		public static Element of(String name) {
			if (name == null || name.isBlank()) {
				return null;
			}
			String lower = name.toLowerCase(Locale.ROOT);
			for (Element element : values()) {
				if (element.keywords.stream().anyMatch(lower::contains)) {
					return element;
				}
			}
			return null;
		}
	}

	/** Element of a known Pricklet and the place it is found ("to find" of the user's list), null if not findable. */
	public record Known(Element element, String foundIn) {
	}

	/** Places of the statistics sections, in display order. */
	public static final List<String> FIND_PLACES = List.of("Aincraft", "Fabrik", "Farmzone");

	/** Pricklets that can be found, from the user's Pricklet list (in-game names). New ones are added on drop. */
	public static final Map<String, Known> KNOWN = knownPricklets();

	private static final Pattern FORMAT = Pattern.compile("§.");
	private static final Pattern HEADER = Pattern.compile(
			"(?i)(folgendes\\s+pricklet\\s+erhalten|received\\s+the\\s+following\\s+pricklet)");
	/** One-line drop message: "[Legend] Du hast ein Carry Pricklet erhalten." */
	private static final Pattern ONE_LINE = Pattern.compile(
			"(?i)du\\s+hast\\s+eine?n?\\s+(.+?)\\s+pricklet\\s+erhalten");
	private static final Pattern THORN = Pattern.compile("^\\+\\s*(.+?)\\s*$");
	private static final Pattern LEVEL = Pattern.compile("\\s*\\[Lv\\.\\s*\\d+]\\s*$");
	private static final Pattern ELEMENT_LINE = Pattern.compile("^\\s*Element:\\s*(.+?)\\s*$");
	/** Exact colors of chat and item names, then the named Minecraft colors the server might use. */
	private static final Map<Integer, Rarity> RARITY_COLORS = Map.ofEntries(
			Map.entry(0xFFFFFF, Rarity.COMMON), Map.entry(0xAAAAAA, Rarity.COMMON),
			Map.entry(0x1EFF00, Rarity.UNCOMMON), Map.entry(0x55FF55, Rarity.UNCOMMON),
			Map.entry(0x00AA00, Rarity.UNCOMMON),
			Map.entry(0x0070DD, Rarity.RARE), Map.entry(0x5555FF, Rarity.RARE), Map.entry(0x0000AA, Rarity.RARE),
			Map.entry(0x55FFFF, Rarity.RARE), Map.entry(0x00AAAA, Rarity.RARE),
			Map.entry(0xA335EE, Rarity.EPIC), Map.entry(0xAA00AA, Rarity.EPIC), Map.entry(0xFF55FF, Rarity.EPIC),
			Map.entry(0xFF8000, Rarity.LEGENDARY), Map.entry(0xFFAA00, Rarity.LEGENDARY),
			Map.entry(0xFFFF55, Rarity.LEGENDARY));

	private Pricklets() {
	}

	private static Map<String, Known> knownPricklets() {
		Map<String, Known> known = new java.util.LinkedHashMap<>();
		// "Field" of the list is called "Yield" in game and drops at the cactus field in the factory;
		// "Farm" cannot be found
		putAll(known, Element.CACTUS, "Fabrik", "Yield");
		putAll(known, Element.CACTUS, null, "Farm");
		putAll(known, Element.HUNTING, "Aincraft", "Ranger");
		putAll(known, Element.HUNTING, "Fabrik", "Reaper", "Extract");
		putAll(known, Element.BREWING, "Aincraft", "Brew");
		putAll(known, Element.RECYCLING, "Aincraft", "Stamp", "Junk");
		putAll(known, Element.KINDLING, "Aincraft", "Kiln");
		putAll(known, Element.TRANSPORTING, "Aincraft", "Carry");
		putAll(known, Element.FISHING, "Farmzone", "Net");
		putAll(known, Element.MINING, "Farmzone", "Cinder", "Oxide", "Rust", "Gleam", "Spark", "Brim", "Prism",
				"Shale", "Scrap", "Echo");
		putAll(known, Element.LOGGING, "Farmzone", "Acorn", "Vine", "Spring", "Shoots", "Spore", "Umber", "Root",
				"Wart", "Gnar");
		return java.util.Collections.unmodifiableMap(known);
	}

	private static void putAll(Map<String, Known> map, Element element, String foundIn, String... names) {
		for (String name : names) {
			map.put(name, new Known(element, foundIn));
		}
	}

	/** German names of all 26 thorns (server translations minions.thorn.type.*); other names are added on drop. */
	public static final List<String> KNOWN_THORNS = List.of(
			"Dorn des Kaktus", "Dorn der Essenz", "Kammer der Essenzdorn", "Dorn am Angelköder",
			"Dorn der Fischerweisheit", "Dorn des flammenden Herzens", "Dorne des Waldes", "Dorne des Herzensmeeres",
			"Dorn der Jagdkammer", "Dorn des glühenden Hammers", "Dorne der industriellen Erfahrung",
			"Dorn der Schrottkammer", "Dorn der Weisheit des Holzfällens", "Dorne der Logistik", "Dorn des Glücks",
			"Dorn der Mine", "Dorne der Bergbauweisheit", "Dorn des Pricklet", "Dorn der stillen Jagd",
			"Dorn der Recyclingkammer", "Dorn der Forschung", "Dorn der Schmelzkammer", "Dorn der Schmiedekammer",
			"Dorn der glühenden Flamme", "Dorn der Seelen", "Dorne der Seelenkammer");

	/** Statistics section of a Pricklet: its find place, "Sonstige" for unknown or unfindable ones. */
	public static String findPlace(String name) {
		Known known = KNOWN.get(name);
		return known != null && known.foundIn() != null ? known.foundIn() : "Sonstige";
	}

	static String clean(String text) {
		return text == null ? "" : FORMAT.matcher(text).replaceAll("").trim();
	}

	/** Rarity of a text color (RGB); no color means white = common. */
	public static Rarity rarityOf(Integer rgb) {
		if (rgb == null) {
			return Rarity.COMMON;
		}
		Rarity exact = RARITY_COLORS.get(rgb & 0xFFFFFF);
		if (exact != null) {
			return exact;
		}
		Rarity nearest = Rarity.COMMON;
		long best = Long.MAX_VALUE;
		for (Rarity rarity : Rarity.values()) {
			long distance = colorDistance(rgb, rarity.color);
			if (distance < best) {
				best = distance;
				nearest = rarity;
			}
		}
		return nearest;
	}

	private static long colorDistance(int a, int b) {
		long red = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
		long green = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
		long blue = (a & 0xFF) - (b & 0xFF);
		return red * red + green * green + blue * blue;
	}

	/** Pricklet name without the level suffix: "Carry [Lv. 2] " becomes "Carry". */
	public static String baseName(String itemName) {
		return LEVEL.matcher(clean(itemName)).replaceAll("").trim();
	}

	/** An item is a Pricklet if its lore has the element, energy and experience lines. */
	public static boolean isPricklet(List<String> lore) {
		boolean element = false;
		boolean energy = false;
		boolean experience = false;
		for (String raw : lore) {
			String line = clean(raw);
			element |= line.startsWith("Element:");
			energy |= line.startsWith("Energie:");
			experience |= line.startsWith("Erfahrung:");
		}
		return element && energy && experience;
	}

	/** Element named in the lore ("Element: Transport"), null if missing or unknown. */
	public static Element elementOf(List<String> lore) {
		for (String raw : lore) {
			Matcher matcher = ELEMENT_LINE.matcher(clean(raw));
			if (matcher.matches()) {
				return Element.of(matcher.group(1));
			}
		}
		return null;
	}

	// ---- statistics helpers ----

	public static int total(int[] counts) {
		int sum = 0;
		for (int count : counts) {
			sum += count;
		}
		return sum;
	}

	/** Counts per rarity added up over several areas or names. */
	public static int[] sum(java.util.Collection<? extends Object> groups) {
		int[] sum = new int[Rarity.values().length];
		for (Object group : groups) {
			if (group instanceof int[] counts) {
				add(sum, counts);
			} else if (group instanceof Map<?, ?> areas) {
				for (Object counts : areas.values()) {
					if (counts instanceof int[] array) {
						add(sum, array);
					}
				}
			}
		}
		return sum;
	}

	private static void add(int[] sum, int[] counts) {
		for (int i = 0; i < sum.length && i < counts.length; i++) {
			sum[i] += counts[i];
		}
	}

	/** A drop read from chat. */
	public record Drop(Kind kind, String name, Rarity rarity) {
	}

	/**
	 * Reads the drop messages. Current form: "[Legend] Du hast ein Carry Pricklet erhalten." with the name in its
	 * rarity color. Older form: "[Legend] Du hast folgendes Pricklet erhalten:", then the name as an own message.
	 * Both may be followed by "+ Thorn" messages. Messages too far apart do not belong together.
	 */
	public static final class ChatReader {
		static final long MAX_GAP_MS = 3_000L;

		private enum State { IDLE, HEADER, PRICKLET }

		private State state = State.IDLE;
		private long lastAt;

		/** Color of a part of the chat line, as the server styled it; null if unknown. */
		@FunctionalInterface
		public interface Colors {
			Integer of(String part);
		}

		/** For lines whose only colored text is the name: every part gets the same color. */
		public Drop feed(String text, Integer color, long now) {
			return feed(text, part -> color, now);
		}

		/**
		 * @param text   plain text of one chat line
		 * @param colors color of a given part of the line (the Pricklet or thorn name)
		 * @return the drop of this line or null
		 */
		public Drop feed(String text, Colors colors, long now) {
			String line = clean(text);
			Matcher oneLine = ONE_LINE.matcher(line);
			if (oneLine.find()) {
				String name = baseName(oneLine.group(1));
				state = State.PRICKLET;
				lastAt = now;
				return new Drop(Kind.PRICKLET, name, rarityOf(colors.of(name)));
			}
			if (HEADER.matcher(line).find()) {
				state = State.HEADER;
				lastAt = now;
				return null;
			}
			if (state == State.IDLE || now - lastAt > MAX_GAP_MS || line.isEmpty()) {
				state = line.isEmpty() ? state : State.IDLE;
				return null;
			}
			Matcher thorn = THORN.matcher(line);
			if (state == State.PRICKLET && thorn.matches()) {
				lastAt = now;
				return new Drop(Kind.THORN, thorn.group(1), rarityOf(colors.of(thorn.group(1))));
			}
			if (state == State.HEADER && !line.startsWith("[") && !thorn.matches()) {
				state = State.PRICKLET;
				lastAt = now;
				return new Drop(Kind.PRICKLET, baseName(line), rarityOf(colors.of(line)));
			}
			state = State.IDLE;
			return null;
		}
	}
}
