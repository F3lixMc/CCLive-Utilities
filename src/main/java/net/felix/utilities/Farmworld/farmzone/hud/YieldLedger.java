package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Assigns the yield messages to the flying blocks and rolls the counter: a yield only counts once its block arrived.
 * The front number of the action bar ({@code +20 Eichenholz [50]}) is the source of the yield. The server may repeat
 * a message, count the number up, or send one message for all blocks of a module.
 *
 * @param <F> flying block
 */
final class YieldLedger<F> {

	/** A message and its block arrive at about the same time, in any order. */
	static final long MATCH_MS = 600L;
	/** Messages are assigned once nothing new came for this time. */
	static final long SETTLE_MS = 110L;
	private static final long MAX_SETTLE_MS = 300L;
	private static final double ROLL_PER_MS = 0.010;

	private record Waiting<F>(F flight, long time) {
	}

	private record Gain(long amount, long time) {
	}

	private final List<Waiting<F>> waiting = new ArrayList<>();
	private final List<Gain> gains = new ArrayList<>();
	private final Map<F, Long> carried = new IdentityHashMap<>();
	private long total = -1;
	private long lastFront;
	private long lastEvent;
	private double shown;
	/** The total comes from the current zone, not from the storage. */
	private boolean confirmed;

	/** @param knownTotal -1 if unknown */
	void reset(long knownTotal) {
		waiting.clear();
		gains.clear();
		carried.clear();
		total = knownTotal;
		shown = knownTotal;
		lastFront = 0;
		confirmed = false;
	}

	void started(F flight, long now) {
		waiting.add(new Waiting<>(flight, now));
		lastEvent = now;
	}

	/** @param front front number of the message, 0 if it has none */
	void gained(long front, long newTotal, long now) {
		long amount = credited(front, newTotal);
		if (total < 0 || newTotal < total) {
			shown = Math.max(0, newTotal - amount);
		}
		total = newTotal;
		lastFront = front;
		confirmed = true;
		if (amount > 0) {
			gains.add(new Gain(amount, now));
			lastEvent = now;
		}
	}

	private long credited(long front, long newTotal) {
		if (!confirmed) {
			return front;
		}
		if (newTotal == total && front == lastFront) {
			return 0;
		}
		long delta = newTotal - total;
		if (front <= 0) {
			return Math.max(0, delta);
		}
		boolean countsUp = front != delta && front - lastFront == delta;
		return countsUp ? Math.max(0, delta) : front;
	}

	void arrived(F flight) {
		carried.remove(flight);
		waiting.removeIf(entry -> entry.flight == flight);
	}

	/** Yield of a flying block, 0 while unknown. */
	long amount(F flight) {
		return carried.getOrDefault(flight, 0L);
	}

	/** Advances the rolling counter. @return value to show, -1 while the total is unknown */
	long roll(long now, long elapsedMs) {
		settle(now);
		if (total < 0) {
			return -1;
		}
		long target = total;
		for (long amount : carried.values()) {
			target -= amount;
		}
		for (Gain gain : gains) {
			target -= gain.amount;
		}
		if (shown < target) {
			shown += (target - shown) * (1 - Math.exp(-ROLL_PER_MS * elapsedMs));
			if (target - shown < 0.5) {
				shown = target;
			}
		}
		shown = Math.min(shown, total);
		return (long) shown;
	}

	/** Assigns the collected messages to the collected blocks. */
	private void settle(long now) {
		waiting.removeIf(entry -> now - entry.time > MATCH_MS);
		if (gains.isEmpty() || now - lastEvent < SETTLE_MS && now - gains.getFirst().time < MAX_SETTLE_MS) {
			return;
		}
		if (gains.size() >= waiting.size()) {
			for (int i = 0; i < waiting.size(); i++) {
				carried.put(waiting.get(i).flight, gains.get(i).amount);
			}
		} else {
			distribute(gains.stream().mapToLong(Gain::amount).sum());
		}
		waiting.clear();
		gains.clear();
	}

	/** Fewer messages than blocks: the messages credited several blocks at once. */
	private void distribute(long sum) {
		int blocks = waiting.size();
		for (int i = 0; i < blocks; i++) {
			long share = sum / blocks + (i < sum % blocks ? 1 : 0);
			if (share > 0) {
				carried.put(waiting.get(i).flight, share);
			}
		}
	}
}
