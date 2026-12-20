package net.felix.utilities.Overall.events;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Data model of the hourly server events in Aincraft and the Farmzone.
 * A new event kind is one {@link Type} constant; parser, schedule and widgets pick it up.
 */
public final class GameEvent {

	private GameEvent() {
	}

	/** World an event runs in. {@code aliases} are the spellings the server uses in chat. */
	public enum World {
		AINCRAFT("Aincraft", 0xFFFFAA00, "Aincraft", "Aincrad"),
		FARMZONE("Farmzone", 0xFF55FF55, "Farmzone");

		public final String displayName;
		public final int color;
		private final List<String> aliases;

		World(String displayName, int color, String... aliases) {
			this.displayName = displayName;
			this.color = color;
			this.aliases = List.of(aliases);
		}

		public static World byName(String name) {
			if (name == null) {
				return null;
			}
			String clean = name.trim();
			for (World world : values()) {
				for (String alias : world.aliases) {
					if (alias.equalsIgnoreCase(clean)) {
						return world;
					}
				}
			}
			return null;
		}
	}

	/**
	 * One event kind. {@code names} are the vote names (DE first, then EN), {@code scoreboardLabel}
	 * is the word after the value in the sidebar ("+50% Coin (Tier 2)"), {@code broadcast} finds the
	 * effect in the start message and captures its value, {@code effect} formats the value for display.
	 */
	public enum Type {
		COIN(World.AINCRAFT, "+%s%% Münzen", "Coin",
				"Münzen von Monstern um (\\d+)%|Coin drops from monsters increased by (\\d+)%",
				"Münz-Event", "Coin Event"),
		COMBO(World.AINCRAFT, "+%s Kombo-Truhen-Punkte", "Kombochest",
				"Monster geben (\\d+) Kombo-Truhen|Monsters give (\\d+) combo chest",
				"Kombo-Event", "Combo Event"),
		LUCK(World.AINCRAFT, "-%s Pechschutz-Kills", "Badluck",
				"Pechschutz um (\\d+) Kills|Bad luck protection reduced by (\\d+)",
				"Glücks-Event", "Luck Event"),
		MATERIAL(World.AINCRAFT, "+%s Materialien", "Materialien",
				"Monster geben (\\d+) zusätzliche|Monsters drop (\\d+) extra material",
				"Material-Event", "Material Event"),
		PORTAL(World.AINCRAFT, "+%s Bonus-Kills aufs Portal", "Bonuskill",
				"Monster geben (\\d+) Bonus-Kill|Monsters give (\\d+) bonus kill",
				"Portal-Event", "Portal Event"),
		XP(World.AINCRAFT, "+%s%% Monster-XP", "XP",
				"XP-Rate von Monstern um (\\d+)%|XP rate from monsters increased by (\\d+)%",
				"XP-Event", "XP Event"),
		FARM_COMBO(World.FARMZONE, "+%s Kombopunkte", null,
				"Blöcke geben \\+(\\d+) Kombopunkte|blocks give \\+(\\d+) combo points",
				"Kombo", "Combo", "Kombo-Event", "CACTUS_CLICKER.event_voting.event.farmzone.COMBO"),
		FERTILE_SOIL(World.FARMZONE, "+%s%% Ertrag", "Fruchtiger Boden",
				"Ertragsmultiplikator ist um (\\d+)%|yield multiplier is increased by (\\d+)%",
				"Fruchtiger Boden", "Fertile Soil"),
		GOLD_DIGGER(World.FARMZONE, "%s Münzen pro Block", "Goldgräber",
				"Blöcke geben (\\d+) Münzen|blocks give (\\d+) coins",
				"Goldgräber", "Gold Digger"),
		MULTI_COLLECTION(World.FARMZONE, "+%s Collection", "Mehrfachcollection",
				"Blöcke geben \\+(\\d+) Collection|blocks give \\+(\\d+) collection",
				"Mehrfachcollection", "Multi Collection"),
		FARM_XP(World.FARMZONE, "+%s%% Holzfäller/Bergbau-XP", "XP",
				"Bergbau-XP um (\\d+)%|logging XP increased by (\\d+)%",
				"XP");

		public final World world;
		private final String effectFormat;
		public final String scoreboardLabel;
		private final Pattern broadcast;
		private final List<String> names;

		Type(World world, String effectFormat, String scoreboardLabel, String broadcastRegex, String... names) {
			this.world = world;
			this.effectFormat = effectFormat;
			this.scoreboardLabel = scoreboardLabel;
			this.broadcast = Pattern.compile(broadcastRegex, Pattern.CASE_INSENSITIVE);
			this.names = List.of(names);
		}

		/** German display name as used in the vote menu. */
		public String displayName() {
			return names.get(0);
		}

		public String effect(int value) {
			return value < 0 ? "" : String.format(effectFormat, value);
		}

		/** Value captured from a start message, or -1 when the effect text is not this type. */
		int broadcastValue(String effectText) {
			Matcher m = broadcast.matcher(effectText);
			if (!m.find()) {
				return -1;
			}
			for (int g = 1; g <= m.groupCount(); g++) {
				if (m.group(g) != null) {
					return Integer.parseInt(m.group(g));
				}
			}
			return -1;
		}

		boolean hasName(String name) {
			for (String n : names) {
				if (n.equalsIgnoreCase(name)) {
					return true;
				}
			}
			return false;
		}

		/** Type by vote name; {@code world} may be null when the name alone decides it. */
		public static Type byName(String name, World world) {
			if (name == null) {
				return null;
			}
			String clean = name.trim();
			for (Type type : values()) {
				if ((world == null || type.world == world) && type.hasName(clean)) {
					return type;
				}
			}
			return null;
		}
	}

	/** Running event; {@code endsAt} in epoch millis, {@code value} -1 when unknown. */
	public record Active(Type type, int tier, int value, long endsAt) {
		public World world() {
			return type.world;
		}
	}

	/** Voted event waiting for its phase; {@code startsAt} is 0 until the vote menu told us the time. */
	public record Queued(Type type, int tier, long addedAt, long startsAt) {
	}

	/** Queued event with its expected start, for display. */
	public record Upcoming(Type type, int tier, long startsAt, boolean exact) {
	}
}
