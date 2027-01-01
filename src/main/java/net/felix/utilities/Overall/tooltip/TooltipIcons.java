package net.felix.utilities.Overall.tooltip;

import java.util.Locale;
import java.util.Map;

/**
 * Maps names from tooltips to icons. Values are a texture of the server pack
 * ({@code textures/...}), an icon of the mod ({@code own:index}) or a vanilla item id. Independent of Minecraft classes.
 */
public final class TooltipIcons {

	private static final String CUSTOM = "textures/custom/";
	private static final String RESOURCE = CUSTOM + "icons/resources/icon_resource_";
	private static final String MODIFIER = CUSTOM + "icons/modifier/icon_modifier_";
	private static final String MOB = CUSTOM + "ui/cactusclicker/lexicon/icons/";

	/** Icons of the mod that the server pack lacks, followed by the index in the sheet. 0 to 3 are mouse buttons, larger ones are below. */
	static final String OWN = "own:";
	static final int OWN_COUNT = 7;

	/** Mob icon of every floor, floor 1 first. */
	private static final String[] FLOOR_MOBS = (
			"baby_rabbit baby_chicken baby_pig baby_sheep baby_cow baby_horse baby_donkey baby_llama baby_camel baby_ocelot "
			+ "baby_goat baby_fox baby_turtle baby_wolf baby_panda baby_polar_bear baby_axolotl allay baby_bee parrot "
			+ "bat rabbit chicken pig sheep cow horse donkey llama camel "
			+ "ocelot goat fox turtle wolf panda polar_bear axolotl frog bee "
			+ "squid killer_rabbit spider goblin baby_zombie zombie firezombie waterzombie stonezombie zombie_villager "
			+ "husk vindicator skeleton small_slimes witch stray drowned pillager creeper evoker "
			+ "silverfish guardian medium_slimes spider_jockey cave_spider skeleton_horse mooshroom chicken_jockey tiny_magma_cube skeleton_horseman "
			+ "ravager iron_golem sniffer snow_golem piglin strider zombie_pigman zoglin piglin_brute blaze "
			+ "small_magma_cube ghast glow_squid charged_creeper phantom endermite vex big_slime hoglin shulker "
			+ "enderman big_magma_cube wither_skeleton ravager_rider huge_slime giant elder_guardian giant_magma_cube wither warden")
			.split(" ");

	private static final Map<String, String> COSTS = Map.ofEntries(
			Map.entry("coins", CUSTOM + "ui/profile/money/icons/coin.png"),
			Map.entry("kaktus", "cactus"),
			Map.entry("seelen", MODIFIER + "soulsyield.png"),
			Map.entry("pergamentfetzen", "paper"),
			// Anvil resources
			Map.entry("eisenplatten", RESOURCE + "iron_plate.png"),
			Map.entry("kupferplatten", RESOURCE + "copper_plate.png"),
			Map.entry("zahnrad", RESOURCE + "gear.png"),
			Map.entry("verbessertes zahnrad", RESOURCE + "reinforced_gear.png"),
			Map.entry("schraube", RESOURCE + "screw.png"),
			Map.entry("verstärkte schraube", RESOURCE + "reinforced_screw.png"),
			Map.entry("klammer", RESOURCE + "clamp.png"),
			Map.entry("stoff", RESOURCE + "cloth.png"),
			Map.entry("gehärteter ziegelstein", RESOURCE + "reinforced_brick.png"),
			Map.entry("ziegelstein", "brick"),
			Map.entry("kettenglied", "iron_chain"),
			Map.entry("stabile schnur", "lead"),
			Map.entry("leder", "leather"),
			Map.entry("spinnfaden", "string"),
			// Farmworld resources
			Map.entry("eichenholz", "oak_log"),
			Map.entry("fichtenholz", "spruce_log"),
			Map.entry("dschungelholz", "jungle_log"),
			Map.entry("dunkles eichenholz", "dark_oak_log"),
			Map.entry("mangrovenholz", "mangrove_log"),
			Map.entry("karmesinholz", "crimson_stem"),
			Map.entry("wirrwarr holz", "warped_stem"),
			Map.entry("pilzholz", "mushroom_stem"),
			Map.entry("bambus", "bamboo"),
			Map.entry("kohle", "coal"),
			Map.entry("rohes kupfererz", "raw_copper"),
			Map.entry("kupferbarren", "copper_ingot"),
			Map.entry("rohes eisenerz", "raw_iron"),
			Map.entry("eisenbarren", "iron_ingot"),
			Map.entry("rohes gold", "raw_gold"),
			Map.entry("goldbarren", "gold_ingot"),
			Map.entry("sulfur", "sulfur"),
			Map.entry("quartz", "quartz"),
			Map.entry("obsidian", "obsidian"),
			Map.entry("diamant", "diamond"),
			Map.entry("antiker schutt", "ancient_debris"),
			Map.entry("netherite schrott", "netherite_scrap"),
			Map.entry("echokristall", "echo_shard"));

	/** Checked in order, the first key contained in the stat name (without spaces) wins. */
	private static final String[][] STATS = {
			{"ambossgeschwindigkeit", "anvilspeed"}, {"ambosskapazität", "anvilcapacity"}, {"ambosserfahrung", "anvilexperience"},
			{"bergbauerfahrung", "miningexperience"}, {"bergbau", "miningyieldchance"},
			{"holzfällererfahrung", "lumberjackexperience"}, {"holz", "lumberjackyieldchance"},
			{"fabrikerfahrung", "factoryexperience"}, {"charaktererfahrung", "characterexperience"},
			{"laufgeschwindigkeit", "runningspeed"}, {"respawnrate", "respawnrate"},
			{"ofeneffizienz", "furnaceefficiency"}, {"schmelzeffizienz", "furnaceefficiency"},
			{"schmelzgeschwindigkeit", "smeltingspeed"}, {"ofengeschwindigkeit", "smeltingspeed"},
			{"schmelz", "furnacecapacity"}, {"ofen", "furnacecapacity"},
			{"angriffsgeschwindigkeit", OWN + 4}, {"abbaugeschwindigkeit", OWN + 5}, {"reichweite", OWN + 6},
			{"schildkapazität", "shieldcapacity"}, {"schildgeschwindigkeit", "speed"}, {"schild", "shield"},
			{"kritischtrefferchancelevel", "criticalhitchancelevel"}, {"kritischtrefferchance", "criticalhitchance"},
			{"kritischtrefferschadenlevel", "criticalhitdamagelevel"}, {"kritischschadenlevel", "criticalhitdamagelevel"},
			{"kritisch", "criticalhitdamage"},
			{"armbrustschaden", "crossbowdamage"}, {"bogenschaden", "bowdamage"}, {"pfeilschaden", "bowdamage"},
			{"schwertschaden", "sworddamage"}, {"axtschaden", "axedamage"}, {"klingenschaden", "damage"},
			{"bossschaden", "bossdamage"}, {"basisschaden", "basedamage"}, {"grundschaden", "basedamage"}, {"schaden", "damage"},
			{"vitalitätslevel", "vitalitylevel"}, {"vitalität", "vitality"}, {"glücks", "lucklevel"},
			{"stärke", "strengthlevel"}, {"geschicklichkeit", "dexteritylevel"}, {"ausweich", "evade"},
			{"verteidigung", "defense"}, {"rüstung", "defense"},
			{"essenz", "essencedropchance"}, {"dropchance", "dropchance"},
			{"kaktusglück", "cactucluck"}, {"kaktus", "cactusyield"}, {"seelen", "soulsyield"},
			{"jackpot", "jackpot"}, {"münzchance", "coinchance"}, {"münz", "coinamulet"}
	};

	private TooltipIcons() {
	}

	/** Icon of a currency, anvil or farmworld resource, or null. */
	public static String cost(String name) {
		return name == null ? null : COSTS.get(name.trim().toLowerCase(Locale.ROOT));
	}

	/** Mob icon of an Aincraft floor, or null. */
	public static String floor(int floor) {
		return floor < 1 || floor > FLOOR_MOBS.length ? null : MOB + FLOOR_MOBS[floor - 1] + ".png";
	}

	/** Icon of a stat such as "Amboss Geschwindigkeit", or null. */
	public static String stat(String name) {
		if (name == null) {
			return null;
		}
		String key = name.toLowerCase(Locale.ROOT).replaceAll("[\\s-]", "");
		for (String[] stat : STATS) {
			if (key.contains(stat[0])) {
				return stat[1].startsWith(OWN) ? stat[1] : MODIFIER + stat[1] + ".png";
			}
		}
		return null;
	}

	/** Icon of a modifier category such as "Attribute". */
	public static String modifier(String name) {
		String key = name == null ? "" : name.toLowerCase(Locale.ROOT);
		String icon = key.contains("attribut") ? "attribute"
				: key.contains("fähigkeit") ? "skill"
				: key.contains("herstellung") ? "crafting"
				: key.contains("verteidigung") ? "defense"
				: key.contains("schaden") ? "damage" : "other";
		return CUSTOM + "icons/chat/attributes/icon_attribute_" + icon + ".png";
	}
}
