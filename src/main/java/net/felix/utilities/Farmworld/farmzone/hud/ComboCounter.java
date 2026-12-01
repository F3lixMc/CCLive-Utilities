package net.felix.utilities.Farmworld.farmzone.hud;

/** Counts mined blocks as long as the pauses between them stay short. Every step of the ladder is a new tier. */
final class ComboCounter {

	static final long TIMEOUT_MS = 4000L;
	static final int MAX = 99_999;
	private static final int[] TIERS = {10, 50, 100, 500, 1000, 5000, 10_000};

	private int count;
	private long lastBlock;
	private long lastTierUp;

	void reset() {
		count = 0;
		lastBlock = 0;
		lastTierUp = 0;
	}

	void add(long now) {
		int before = count(now);
		count = Math.min(MAX, before + 1);
		lastBlock = now;
		if (tier(count) > tier(before)) {
			lastTierUp = now;
		}
	}

	/** Current combo, 0 after the timeout. */
	int count(long now) {
		return now - lastBlock < TIMEOUT_MS ? count : 0;
	}

	/** Remaining time until the combo ends, from 1 to 0. */
	float remaining(long now) {
		return Math.max(0, 1 - (now - lastBlock) / (float) TIMEOUT_MS);
	}

	long sinceBlock(long now) {
		return now - lastBlock;
	}

	long sinceTierUp(long now) {
		return now - lastTierUp;
	}

	/** Number of reached steps, 0 to 7. */
	static int tier(int count) {
		int tier = 0;
		while (tier < TIERS.length && count >= TIERS[tier]) {
			tier++;
		}
		return tier;
	}
}
