package net.felix.utilities.Overall.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Craft numbers of one account: all crafts, crafts per item and all "Sternengeschmiedet". */
public final class CraftStats {

	private long crafts;
	private long stars;
	// Both only count crafts whose smith level and item score were known, so the rate is exact.
	private long starCrafts;
	private long starCraftStars;
	private long paperShreds;
	private final Map<String, Long> items = new TreeMap<>();

	public long crafts() {
		return crafts;
	}

	public long stars() {
		return stars;
	}

	/** How often the item was crafted. */
	public long crafts(String itemName) {
		return itemName == null ? 0L : items.getOrDefault(itemName, 0L);
	}

	/** Crafts that could have become "Sternengeschmiedet" (smith level and item score high enough). */
	public long starCrafts() {
		return starCrafts;
	}

	/** Stars that came from {@link #starCrafts()}; older stars are only part of {@link #stars()}. */
	public long starCraftStars() {
		return starCraftStars;
	}

	/** Stars per craft that could have become one (0..1), 0 without such crafts. */
	public double starCraftRate() {
		return starCrafts == 0L ? 0.0 : (double) starCraftStars / starCrafts;
	}

	/** Shreds ("Pergamentfetzen") the blueprints found on the floors are worth when dismantled. */
	public long paperShreds() {
		return paperShreds;
	}

	/** Crafts per item, most crafted first. */
	public Map<String, Long> itemsByCount() {
		Map<String, Long> sorted = new LinkedHashMap<>();
		// The sort is stable, so equal counts keep the name order of the tree map.
		items.entrySet().stream()
				.sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
				.forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
		return sorted;
	}

	/** Stars per craft (0..1), 0 without crafts. */
	public double starRate() {
		return crafts == 0L ? 0.0 : (double) stars / crafts;
	}

	/** {@code itemName} null (unknown batch item) only counts toward the total. */
	void addCrafts(String itemName, int count) {
		if (count <= 0) {
			return;
		}
		crafts += count;
		if (itemName != null && !itemName.isBlank()) {
			items.merge(itemName, (long) count, Long::sum);
		}
	}

	void addStarCrafts(int count) {
		starCrafts += Math.max(0, count);
	}

	/** {@code fromStarCraft}: the star belongs to a craft counted by {@link #addStarCrafts}. */
	void addStar(boolean fromStarCraft) {
		stars++;
		if (fromStarCraft) {
			starCraftStars++;
		}
	}

	void addPaperShreds(long count) {
		paperShreds += Math.max(0L, count);
	}

	JsonObject toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("crafts", crafts);
		json.addProperty("stars", stars);
		json.addProperty("starCrafts", starCrafts);
		json.addProperty("starCraftStars", starCraftStars);
		json.addProperty("paperShreds", paperShreds);
		JsonObject perItem = new JsonObject();
		items.forEach(perItem::addProperty);
		json.add("items", perItem);
		return json;
	}

	static CraftStats fromJson(JsonObject json) {
		CraftStats stats = new CraftStats();
		stats.crafts = count(json, "crafts");
		stats.stars = count(json, "stars");
		stats.starCrafts = count(json, "starCrafts");
		stats.starCraftStars = count(json, "starCraftStars");
		stats.paperShreds = count(json, "paperShreds");
		if (json.has("items")) {
			for (Map.Entry<String, JsonElement> item : json.getAsJsonObject("items").entrySet()) {
				stats.items.put(item.getKey(), Math.max(0L, item.getValue().getAsLong()));
			}
		}
		return stats;
	}

	private static long count(JsonObject json, String key) {
		return json.has(key) ? Math.max(0L, json.get(key).getAsLong()) : 0L;
	}
}
