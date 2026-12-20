package net.felix.utilities.Overall.events;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.felix.utilities.Overall.events.GameEvent.Active;
import net.felix.utilities.Overall.events.GameEvent.Queued;
import net.felix.utilities.Overall.events.GameEvent.Type;
import net.felix.utilities.Overall.events.GameEvent.Upcoming;
import net.felix.utilities.Overall.events.GameEvent.World;
import net.felix.utilities.Overall.events.GameEventParser.MenuEntry;

/**
 * Pure state of the running and voted events per world. Events run from full hour to full hour;
 * every voted event takes the next free phase in vote order.
 */
public final class GameEventSchedule {

	/** Votes we never saw start are dropped after this long. */
	static final long QUEUE_EXPIRY_MS = 12 * 60 * 60_000L;
	private static final long HOUR_MS = 60 * 60_000L;

	private final Map<World, Active> current = new EnumMap<>(World.class);
	private final Map<World, List<Queued>> queues = new EnumMap<>(World.class);

	public GameEventSchedule() {
		for (World world : World.values()) {
			queues.put(world, new ArrayList<>());
		}
	}

	/** A start broadcast is authoritative: it replaces the current event and consumes its vote. */
	public void onStarted(Active event) {
		current.put(event.world(), event);
		List<Queued> queue = queues.get(event.world());
		for (int i = 0; i < queue.size(); i++) {
			Queued q = queue.get(i);
			if (q.type() == event.type() && q.tier() == event.tier()) {
				// Entries ahead of the match did not start, so their votes were lost to us.
				queue.subList(0, i + 1).clear();
				return;
			}
		}
	}

	/** Exact observation (travel menu): replaces the current event but leaves the queue alone. */
	public void onObserved(Active event) {
		current.put(event.world(), event);
	}

	/** Sidebar fallback: only fills a gap, never overrides a known event. */
	public void onSeen(Active event, long now) {
		Active known = current(event.world(), now);
		if (known == null) {
			current.put(event.world(), event);
		}
	}

	public void onVoted(Type type, int tier, long now) {
		queues.get(type.world).add(new Queued(type, tier, now, 0L));
	}

	/** The vote menu shows the exact queue of one world; it replaces what we counted from chat. */
	public void onMenuQueue(List<MenuEntry> entries, long now) {
		if (entries.isEmpty()) {
			return;
		}
		World world = entries.get(0).type().world;
		List<Queued> queue = queues.get(world);
		queue.clear();
		for (MenuEntry e : entries) {
			if (e.type().world == world) {
				queue.add(new Queued(e.type(), e.tier(), now, e.startsAt()));
			}
		}
	}

	/** Running event, or null when none is known or it has ended. */
	public Active current(World world, long now) {
		Active a = current.get(world);
		if (a != null && now >= a.endsAt()) {
			current.remove(world);
			return null;
		}
		return a;
	}

	/** Voted events with their expected start, in start order. */
	public List<Upcoming> upcoming(World world, long now, ZoneId zone) {
		List<Queued> queue = queues.get(world);
		queue.removeIf(q -> q.startsAt() > 0 ? q.startsAt() + HOUR_MS <= now : now - q.addedAt() > QUEUE_EXPIRY_MS);
		List<Upcoming> out = new ArrayList<>();
		long slot = GameEventParser.nextFullHour(now, zone);
		for (Queued q : queue) {
			if (q.startsAt() > 0) {
				out.add(new Upcoming(q.type(), q.tier(), q.startsAt(), true));
				slot = Math.max(slot, q.startsAt() + HOUR_MS);
			} else {
				out.add(new Upcoming(q.type(), q.tier(), slot, false));
				slot += HOUR_MS;
			}
		}
		return out;
	}

	public void clear() {
		current.clear();
		queues.values().forEach(List::clear);
	}
}
