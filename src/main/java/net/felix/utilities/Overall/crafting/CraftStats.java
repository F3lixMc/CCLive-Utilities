package net.felix.utilities.Overall.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.TreeMap;

/** Craft numbers of one account: all crafts, crafts per item and all "Sternengeschmiedet". */
public final class CraftStats {

	private long crafts;
	private long stars;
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

	void addStar() {
		stars++;
	}

	JsonObject toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("crafts", crafts);
		json.addProperty("stars", stars);
		JsonObject perItem = new JsonObject();
		items.forEach(perItem::addProperty);
		json.add("items", perItem);
		return json;
	}

	static CraftStats fromJson(JsonObject json) {
		CraftStats stats = new CraftStats();
		stats.crafts = json.has("crafts") ? Math.max(0L, json.get("crafts").getAsLong()) : 0L;
		stats.stars = json.has("stars") ? Math.max(0L, json.get("stars").getAsLong()) : 0L;
		if (json.has("items")) {
			for (Map.Entry<String, JsonElement> item : json.getAsJsonObject("items").entrySet()) {
				stats.items.put(item.getKey(), Math.max(0L, item.getValue().getAsLong()));
			}
		}
		return stats;
	}
}
