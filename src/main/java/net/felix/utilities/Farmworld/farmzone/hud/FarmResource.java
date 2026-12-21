package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.Locale;
import net.felix.utilities.Farmworld.farmzone.hud.MultiBreakEffect.Style;
import net.felix.utilities.Overall.clipboard.storage.CollectedMaterialsResourcesStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Resource of a farm zone. The zone name comes from the scoreboard, a new zone is one more constant. */
enum FarmResource {
	OAK("Eichenwald", "Eichenholz", "oak_log", Style.WOOD),
	COAL("Kohle Mine", "Kohle", "coal", Style.ORE),
	COPPER("Kupfermine", "Rohes Kupfererz", "raw_copper", Style.ORE),
	JUNGLE("Strand", "Dschungelholz", "jungle_log", Style.WOOD),
	SPRUCE("Fichtenwald", "Fichtenholz", "spruce_log", Style.WOOD),
	BAMBOO("Bambuswald", "Bambus", "bamboo", Style.WOOD),
	IRON("Eisenmine", "Rohes Eisenerz", "raw_iron", Style.ORE),
	MUSHROOM("Pilzwald", "Pilzholz", "mushroom_stem", Style.WOOD),
	DARK_OAK("Dunkeleichenwald", "Dunkles Eichenholz", "dark_oak_log", Style.WOOD),
	GOLD("Goldmine", "Rohes Gold", "raw_gold", Style.ORE),
	MANGROVE("Mangrovensumpf", "Mangrovenholz", "mangrove_log", Style.WOOD),
	DIAMOND("Diamantmine", "Diamant", "diamond", Style.ORE),
	SULFUR("Schwefelfelder", "Sulfur", "sulfur", Style.ORE),
	QUARTZ("Quartzmine", "Quartz", "quartz", Style.ORE),
	OBSIDIAN("Obsidianmine", "Obsidian", "obsidian", Style.ORE),
	CRIMSON("Karmesinwald", "Karmesinholz", "crimson_stem", Style.WOOD),
	WARPED("Wirrwald", "Wirrwarr Holz", "warped_stem", Style.WOOD),
	ANCIENT_DEBRIS("Antike Mine", "Antiker Schutt", "ancient_debris", Style.ORE),
	ECHO("Echomine", "Echokristall", "echo_shard", Style.ORE),
	AMETHYST("Amethystmine", "Amethyst", "amethyst_shard", Style.ORE);

	private final String zone;
	private final String resourceName;
	private final String itemId;
	private final Style style;

	FarmResource(String zone, String resourceName, String itemId, Style style) {
		this.zone = zone;
		this.resourceName = resourceName;
		this.itemId = itemId;
		this.style = style;
	}

	/** @return the resource of the zone, null for unknown zones */
	static FarmResource ofZone(String zoneName) {
		String wanted = normalize(zoneName);
		for (FarmResource resource : values()) {
			if (normalize(resource.zone).equals(wanted)) {
				return resource;
			}
		}
		return null;
	}

	private static String normalize(String zoneName) {
		return zoneName.replaceAll("[\\[\\]\\s]", "").toLowerCase(Locale.ROOT);
	}

	ItemStack icon() {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(itemId)));
	}

	Style style() {
		return style;
	}

	/** Stored total, -1 if this resource was never seen. */
	long knownTotal() {
		long amount = CollectedMaterialsResourcesStorage.getResourceAmount(resourceName);
		return amount > 0 ? amount : -1;
	}
}
