package net.felix.utilities.Overall.smithingaura;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Overall.eventsound.chat.EventSoundMatcher;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Smithing state of an item, read from its name and lore.
 */
public enum ItemSmithingState {
	FROST("Frostgeschmiedet"),
	LAVA("Lavageschmiedet"),
	TITAN("Titangeschmiedet"),
	DRAGON("Drachengeschmiedet"),
	DEMON("Dämonengeschmiedet"),
	LIGHTNING("Blitzgeschmiedet"),
	STAR("Sternengeschmiedet");

	private static final Pattern FORMAT_CODE = Pattern.compile("§.");
	private static final Pattern TAG = Pattern.compile("\\[\\s*(\\p{L}+)\\s*]");

	/** Weak keys compare by identity. Lore components are immutable, so parsing once per instance is enough. */
	private static final Cache<ItemLore, Optional<ItemSmithingState>> LORE_CACHE =
			CacheBuilder.newBuilder().weakKeys().build();

	private final String stateName;

	ItemSmithingState(String stateName) {
		this.stateName = stateName;
	}

	public static ItemSmithingState of(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null && !lore.lines().isEmpty()) {
			Optional<ItemSmithingState> cached = LORE_CACHE.getIfPresent(lore);
			if (cached == null) {
				List<String> lines = new ArrayList<>();
				for (Component line : lore.lines()) {
					lines.add(line.getString());
				}
				cached = Optional.ofNullable(fromLines(lines));
				LORE_CACHE.put(lore, cached);
			}
			if (cached.isPresent()) {
				return cached.get();
			}
		}
		Component name = stack.get(DataComponents.CUSTOM_NAME);
		return name == null ? null : fromLines(List.of(name.getString()));
	}

	/** Null without a state tag, and also with several different ones (info items that list the states). */
	static ItemSmithingState fromLines(List<String> lines) {
		ItemSmithingState found = null;
		for (String line : lines) {
			if (line.indexOf('[') < 0) {
				continue;
			}
			Matcher matcher = TAG.matcher(FORMAT_CODE.matcher(line).replaceAll(""));
			while (matcher.find()) {
				ItemSmithingState state = byName(EventSoundMatcher.canonicalSmithingState(matcher.group(1)));
				if (state == null) {
					continue;
				}
				if (found != null && found != state) {
					return null;
				}
				found = state;
			}
		}
		return found;
	}

	private static ItemSmithingState byName(String name) {
		for (ItemSmithingState state : values()) {
			if (state.stateName.equals(name)) {
				return state;
			}
		}
		return null;
	}

	/** Color from the smith frame settings, as RGB. */
	public int color() {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		return 0xFFFFFF & (switch (this) {
			case FROST -> config.frostgeschmiedetColor;
			case LAVA -> config.lavageschmiedetColor;
			case TITAN -> config.titangeschmiedetColor;
			case DRAGON -> config.drachengeschmiedetColor;
			case DEMON -> config.daemonengeschmiedetColor;
			case LIGHTNING -> config.blitzgeschmiedetColor;
			case STAR -> config.sternengeschmiedetColor;
		}).getRGB();
	}
}
