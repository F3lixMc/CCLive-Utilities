package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * Drops the server sound of a module. The sound can arrive before the blocks of the module, so it waits a moment
 * and is played late if no module broke anything.
 */
final class ModuleSoundFilter {

	/** The sound waits this long for the blocks of the module. */
	static final long HOLD_MS = 150L;
	/** Sounds after a block of the module still belong to it. */
	static final long AFTER_MS = 300L;

	/** Receives every decision for the optional debug log. */
	interface Observer {
		void sound(String state, String reason, long now);
	}

	private record Held(Runnable replay, long time) {
	}

	private final List<Held> held = new ArrayList<>();
	private long lastChain = -AFTER_MS;
	private Observer observer;

	void observer(Observer observer) {
		this.observer = observer;
	}

	void reset() {
		held.clear();
		lastChain = -AFTER_MS;
	}

	/** A mined block or a block of the module chain was recognized. */
	void chain(long now) {
		lastChain = now;
		List<Held> taken = held.stream().filter(sound -> now - sound.time < HOLD_MS).toList();
		held.removeAll(taken);
		for (Held sound : taken) {
			announce("dropped (claimed)",
					"chain recognized after " + (now - sound.time) + "ms <= " + HOLD_MS + "ms", now);
		}
	}

	/** Takes over a sound that may belong to a module. @return true if it waits for the module */
	boolean hold(Runnable replay, long now) {
		long sinceChain = now - lastChain;
		if (sinceChain >= AFTER_MS) {
			held.add(new Held(replay, now));
			String reason = lastChain < 0
					? "no chain yet; waiting " + HOLD_MS + "ms"
					: sinceChain + "ms since last chain >= " + AFTER_MS + "ms; waiting " + HOLD_MS + "ms";
			announce("held", reason, now);
			return true;
		}
		announce("dropped", sinceChain + "ms since last chain < " + AFTER_MS + "ms", now);
		return false;
	}

	/** Plays the sounds that did not belong to a module. */
	void update(long now) {
		List<Held> expired = held.stream().filter(sound -> now - sound.time >= HOLD_MS).toList();
		held.removeAll(expired);
		for (Held sound : expired) {
			sound.replay.run();
			announce("passed", "held " + (now - sound.time) + "ms without recognized chain (would drop if chain recognized)",
					now);
		}
	}

	private void announce(String state, String reason, long now) {
		if (observer != null) {
			observer.sound(state, reason, now);
		}
	}
}
