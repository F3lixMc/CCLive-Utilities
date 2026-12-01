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

	private record Held(Runnable replay, long time) {
	}

	private final List<Held> held = new ArrayList<>();
	private long lastChain = -AFTER_MS;

	void reset() {
		held.clear();
		lastChain = -AFTER_MS;
	}

	/** A module broke a block. */
	void chain(long now) {
		lastChain = now;
		held.removeIf(sound -> now - sound.time < HOLD_MS);
	}

	/** Takes over a sound that may belong to a module. */
	void hold(Runnable replay, long now) {
		if (now - lastChain >= AFTER_MS) {
			held.add(new Held(replay, now));
		}
	}

	/** Plays the sounds that did not belong to a module. */
	void update(long now) {
		List<Held> expired = held.stream().filter(sound -> now - sound.time >= HOLD_MS).toList();
		held.removeAll(expired);
		expired.forEach(sound -> sound.replay.run());
	}
}
