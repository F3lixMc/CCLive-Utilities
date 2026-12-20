package net.felix.utilities.Overall.events;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.utilities.Overall.events.GameEvent.Active;
import net.felix.utilities.Overall.events.GameEvent.Type;
import net.felix.utilities.Overall.events.GameEvent.World;

/**
 * Pure parsing of event chat messages, sidebar lines and vote menu entries.
 * All inputs are plain text without § codes; chat prefixes such as "[12:00]" or "[x3]" may stay.
 */
public final class GameEventParser {

	/** "Aincraft Tier 2 Event! Münzen ... erhöht (bis 01:00)" (DE and EN). */
	private static final Pattern START = Pattern.compile(
			"(Aincraft|Farmzone) Tier (\\d+) Event!\\s*(.*?)\\s*\\((?:bis|until) (\\d{1,2}):(\\d{2})\\)");

	/** "Portal-Event (T2) wurde gewählt und startet mit der nächsten Event-Phase in Aincrad!" (DE and EN). */
	private static final Pattern VOTED = Pattern.compile(
			"([^\\]]+?) \\(T(\\d+)\\) (?:wurde gewählt und startet mit der nächsten Event-Phase in"
					+ "|(?:has been|was) voted in and starts with the next event phase in) (\\w+)!",
			Pattern.CASE_INSENSITIVE);

	/** Sidebar line "+50% Coin (Tier 2)" or "-50 Badluck (Tier 1)". */
	private static final Pattern SIDEBAR = Pattern.compile("([+-]\\d+)%? (.+?) \\(Tier (\\d+)\\)");

	/** Vote menu queue line "1. Münz-Event (T2) - ca. 14:00 Uhr" (DE) or "1. Coin Event (T2) - approx. 2:00 PM" (EN). */
	private static final Pattern QUEUE_ENTRY = Pattern.compile(
			"^\\s*\\d+\\. (.+?) \\((?:T|Tier )?(\\d+)[^)]*\\) - (?:ca\\.|approx\\.) (\\d{1,2}):(\\d{2})(?: ?(AM|PM))?",
			Pattern.CASE_INSENSITIVE);

	/** Travel menu lore "Aktuelles Event (01:54):" with the time left as mm:ss or h:mm:ss. */
	private static final Pattern MENU_CURRENT = Pattern.compile(
			"(?:Aktuelles Event|Current event) \\((?:(\\d+):)?(\\d+):(\\d{2})\\)", Pattern.CASE_INSENSITIVE);

	/** A start message may arrive a little late; its end time is never further back than this. */
	private static final long END_TIME_TOLERANCE_MS = 10 * 60_000L;

	private GameEventParser() {
	}

	/** Event that just started, from its chat broadcast. */
	public static Optional<Active> parseStart(String text, long now, ZoneId zone) {
		if (text == null) {
			return Optional.empty();
		}
		Matcher m = START.matcher(text);
		if (!m.find()) {
			return Optional.empty();
		}
		World world = World.byName(m.group(1));
		int tier = Integer.parseInt(m.group(2));
		String effect = m.group(3);
		long endsAt = nextOccurrence(Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)),
				now - END_TIME_TOLERANCE_MS, zone);
		for (Type type : Type.values()) {
			if (type.world != world) {
				continue;
			}
			int value = type.broadcastValue(effect);
			if (value >= 0) {
				return Optional.of(new Active(type, tier, value, endsAt));
			}
		}
		return Optional.empty();
	}

	/** Voted event that waits for the next phase. */
	public static Optional<Voted> parseVoted(String text) {
		if (text == null) {
			return Optional.empty();
		}
		Matcher m = VOTED.matcher(text);
		if (!m.find()) {
			return Optional.empty();
		}
		World world = World.byName(m.group(3));
		Type type = Type.byName(m.group(1), world);
		if (type == null) {
			return Optional.empty();
		}
		return Optional.of(new Voted(type, Integer.parseInt(m.group(2))));
	}

	/**
	 * Running event from a sidebar line; it ends at the next full hour.
	 * A label both worlds use ("XP") goes to {@code ambiguousWorld}.
	 */
	public static Optional<Active> parseSidebar(String line, World ambiguousWorld, long now, ZoneId zone) {
		if (line == null) {
			return Optional.empty();
		}
		Matcher m = SIDEBAR.matcher(line);
		if (!m.find()) {
			return Optional.empty();
		}
		String label = m.group(2).trim();
		Type match = null;
		for (Type type : Type.values()) {
			if (type.scoreboardLabel == null || !type.scoreboardLabel.equalsIgnoreCase(label)) {
				continue;
			}
			if (match != null) {
				// Label used in both worlds: decide by where the player is.
				match = type.world == ambiguousWorld ? type : match.world == ambiguousWorld ? match : null;
				break;
			}
			match = type;
		}
		if (match == null) {
			return Optional.empty();
		}
		int value = Math.abs(Integer.parseInt(m.group(1)));
		return Optional.of(new Active(match, Integer.parseInt(m.group(3)), value, nextFullHour(now, zone)));
	}

	/**
	 * Running event from a travel menu item: name "[Aincraft]" or "[Farmzone]", lore with
	 * "Aktuelles Event (01:54):" and the sidebar-style line "-50 Badluck (Tier 1)" after it.
	 */
	public static Optional<Active> parseMenuItem(String name, List<String> lore, long now) {
		if (name == null || lore == null) {
			return Optional.empty();
		}
		World world = World.byName(name.replace("[", "").replace("]", ""));
		if (world == null) {
			return Optional.empty();
		}
		for (int i = 0; i + 1 < lore.size(); i++) {
			Matcher m = MENU_CURRENT.matcher(lore.get(i));
			if (!m.find()) {
				continue;
			}
			long hours = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
			long left = ((hours * 60 + Long.parseLong(m.group(2))) * 60 + Long.parseLong(m.group(3))) * 1000L;
			Optional<Active> event = parseSidebar(lore.get(i + 1), world, now, ZoneId.systemDefault());
			return event.filter(e -> e.world() == world)
					.map(e -> new Active(e.type(), e.tier(), e.value(), now + left));
		}
		return Optional.empty();
	}

	/** Entry of the vote menu queue with its announced start. */
	public static Optional<MenuEntry> parseQueueEntry(String line, long now, ZoneId zone) {
		if (line == null) {
			return Optional.empty();
		}
		Matcher m = QUEUE_ENTRY.matcher(line);
		if (!m.find()) {
			return Optional.empty();
		}
		Type type = Type.byName(m.group(1), null);
		if (type == null) {
			return Optional.empty();
		}
		int hour = Integer.parseInt(m.group(3));
		String amPm = m.group(5);
		if (amPm != null) {
			hour = hour % 12 + (amPm.equalsIgnoreCase("PM") ? 12 : 0);
		}
		long startsAt = nextOccurrence(hour, Integer.parseInt(m.group(4)), now - END_TIME_TOLERANCE_MS, zone);
		return Optional.of(new MenuEntry(type, Integer.parseInt(m.group(2)), startsAt));
	}

	/** First moment at or after {@code from} that shows {@code hour:minute} on the wall clock. */
	static long nextOccurrence(int hour, int minute, long from, ZoneId zone) {
		ZonedDateTime start = Instant.ofEpochMilli(from).atZone(zone);
		ZonedDateTime candidate = start.with(LocalTime.of(hour % 24, minute));
		if (candidate.isBefore(start)) {
			candidate = candidate.plusDays(1);
		}
		return candidate.toInstant().toEpochMilli();
	}

	/** Next full hour strictly after {@code now}. */
	public static long nextFullHour(long now, ZoneId zone) {
		ZonedDateTime t = Instant.ofEpochMilli(now).atZone(zone);
		return t.withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli();
	}

	public record Voted(Type type, int tier) {
	}

	public record MenuEntry(Type type, int tier, long startsAt) {
	}
}
