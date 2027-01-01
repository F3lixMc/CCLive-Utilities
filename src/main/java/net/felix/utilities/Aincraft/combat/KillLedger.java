package net.felix.utilities.Aincraft.combat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kills until the next sacrifice and the size of a multi kill. The kill counter of the floor contains the factor of the multi
 * hit crystal, but also the kills of a bonus event, of rare mobs and of the victims, which do not count for the sacrifice.
 * Times are in milliseconds.
 */
final class KillLedger {

	static final int KILLS_PER_SACRIFICE = 30;
	static final long MULTI_KILL_GAP_MS = 350L;
	/** Deaths and the kill counter of one server tick can arrive some client ticks apart. */
	static final long SETTLE_MS = 100L;
	/** A mob that dies without any gain was killed by another player. */
	private static final long OWN_KILL_MS = 300L;
	/** A larger jump is another floor, not a kill. */
	private static final long MAX_GAIN = 3000;
	private static final int MAX_MISSED_ROUNDS = 4;
	private static final Pattern COUNTER = Pattern.compile("\\S?\\s*([\\d.,]+) / [\\d.,]+");
	private static final Pattern BONUS = Pattern.compile("(?i)\\+\\s*(\\d)\\b(?!\\s*%).*kill|kill.*\\+\\s*(\\d)\\b(?!\\s*%)");

	private long total = -1;
	private int bonus;
	private int kills;
	private int missedRounds;
	/** Kills one mob counted for at last. */
	private double factor = 1;

	/** Everything since {@link #pendingSince}, 0 if nothing is pending. */
	private long pendingSince;
	private long gain;
	private int normalKills;
	private int rareKills;
	private int victims;
	private boolean sacrifice;

	private long lastGainAt;
	private int multiKill;
	private long multiKillAt;

	/** Total of a kill counter text ({@code 12986 / 150}), -1 if it is another text. */
	static long parseCounter(String text) {
		Matcher matcher = COUNTER.matcher(text.strip());
		String digits = matcher.matches() ? matcher.group(1).replaceAll("[.,]", "") : "";
		return digits.isEmpty() || digits.length() > 18 ? -1 : Long.parseLong(digits);
	}

	/** Additional kills per kill in a scoreboard line of the bonus kill event, 0 if it is another line. */
	static int parseBonus(String line) {
		Matcher matcher = BONUS.matcher(line);
		if (!matcher.find()) {
			return 0;
		}
		return Integer.parseInt(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
	}

	void reset() {
		total = -1;
		kills = 0;
		missedRounds = 0;
		factor = 1;
		lastGainAt = 0;
		multiKill = 0;
		clearPending();
	}

	void bonus(int perKill) {
		bonus = perKill;
	}

	void counter(long value, long now) {
		long difference = value - total;
		boolean first = total < 0;
		total = value;
		if (first || difference == 0) {
			return;
		}
		if (difference < 0 || difference > MAX_GAIN) {
			kills = 0;
			clearPending();
			return;
		}
		pending(now);
		gain += difference;
		lastGainAt = now;
	}

	void killed(int mobs, boolean rare, long now) {
		pending(now);
		if (rare) {
			rareKills += mobs;
		} else {
			normalKills += mobs;
		}
		addToMultiKill(mobs, now);
	}

	/** @param dead mobs that died by it, 0 if it only hurt them */
	void sacrificed(int dead, long now) {
		pending(now);
		victims += dead;
		sacrifice = true;
		if (dead > 0) {
			addToMultiKill(dead, now);
		}
	}

	/** Counts what belongs together. */
	void update(long now) {
		if (pendingSince == 0 || now - pendingSince < SETTLE_MS) {
			return;
		}
		if (gain > 0) {
			kills += credits();
			// With a smaller gain it was the sacrifice of another player.
			if (sacrifice && gain >= victims) {
				kills = Math.max(0, kills - KILLS_PER_SACRIFICE) % KILLS_PER_SACRIFICE;
				missedRounds = 0;
			}
			missedRounds += kills / KILLS_PER_SACRIFICE;
			kills %= KILLS_PER_SACRIFICE;
		} else if (now - pendingSince < OWN_KILL_MS) {
			return;
		}
		clearPending();
	}

	private int credits() {
		if (rareKills > 0 || victims > 0) {
			// Their share of the gain is unknown.
			return (int) Math.round(normalKills * factor);
		}
		// Without a visible death the mob was too far away.
		long mobs = normalKills > 0 ? normalKills : Math.max(1, Math.round(gain / (factor + bonus)));
		long credits = Math.max(mobs, gain - bonus * mobs);
		factor = credits / (double) mobs;
		return (int) credits;
	}

	private void pending(long now) {
		if (pendingSince == 0) {
			pendingSince = now;
		}
	}

	private void clearPending() {
		pendingSince = 0;
		gain = 0;
		normalKills = 0;
		rareKills = 0;
		victims = 0;
		sacrifice = false;
	}

	/** Several missed sacrifices mean that the crystal is not in use, the next one shows it again. */
	boolean counting() {
		return missedRounds < MAX_MISSED_ROUNDS;
	}

	int kills() {
		return kills;
	}

	private void addToMultiKill(int mobs, long now) {
		multiKill = now - multiKillAt > MULTI_KILL_GAP_MS ? mobs : multiKill + mobs;
		multiKillAt = now;
	}

	/** Whether the kill counter rose around this time. Without a counter every kill may be an own one. */
	boolean gainedAround(long time) {
		return total < 0 || Math.abs(time - lastGainAt) <= OWN_KILL_MS;
	}

	int multiKill() {
		return gainedAround(multiKillAt) ? multiKill : 0;
	}

	long sinceMultiKill(long now) {
		return now - multiKillAt;
	}
}
