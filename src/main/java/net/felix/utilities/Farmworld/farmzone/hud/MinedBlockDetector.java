package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds out which block changes of the server were caused by the player. Mined blocks turn into other blocks
 * (obsidian to stone), and the mining modules break further blocks near the mined one within milliseconds.
 *
 * @param <B> block type, compared with equals
 */
final class MinedBlockDetector<B> {

	static final long ATTACK_VALID_MS = 2500L;
	/** How long blocks near a mined block count as broken by the module. */
	static final long CHAIN_WINDOW_MS = 600L;
	/** Chain blocks can arrive before the mined block itself. */
	static final long PENDING_MS = 400L;
	private static final int REACH = 3;

	record Cell(int x, int y, int z) {
		boolean near(Cell other) {
			return Math.abs(x - other.x) <= REACH && Math.abs(y - other.y) <= REACH && Math.abs(z - other.z) <= REACH;
		}
	}

	/** {@code chainIndex} is 0 for the block the player mined, then 1, 2, ... for the blocks of the module. */
	record Mined<B>(Cell cell, B block, Cell origin, int chainIndex) {
	}

	private record Attack<B>(B block, long time) {
	}

	private record Change<B>(Cell cell, B before, B after, long time) {
	}

	private final Map<Cell, Attack<B>> attacks = new HashMap<>();
	private final List<Change<B>> pending = new ArrayList<>();
	private final List<Change<B>> burst = new ArrayList<>();
	/** Blocks that gave a resource. A change back to one of them is a respawn. */
	private final Set<B> resources = new HashSet<>();
	private final B air;
	private int chainIndex;

	MinedBlockDetector(B air) {
		this.air = air;
	}

	void reset() {
		attacks.clear();
		pending.clear();
		burst.clear();
		resources.clear();
		chainIndex = 0;
	}

	boolean isActive(long now) {
		attacks.values().removeIf(attack -> now - attack.time > ATTACK_VALID_MS);
		burst.removeIf(change -> now - change.time > CHAIN_WINDOW_MS);
		pending.removeIf(change -> now - change.time > PENDING_MS);
		return !attacks.isEmpty() || !burst.isEmpty();
	}

	/** The player is mining this block. */
	void attacked(Cell cell, B block, long now) {
		if (!block.equals(air)) {
			attacks.put(cell, new Attack<>(block, now));
		}
	}

	/** A resource was credited: the blocks mined just before are resource blocks. */
	void gained(long now) {
		isActive(now);
		for (Change<B> change : burst) {
			resources.add(change.before);
		}
	}

	/**
	 * @param before block in the world, air if the client already predicted the break
	 * @return blocks mined by this change, in the order they should be animated
	 */
	List<Mined<B>> changed(Cell cell, B before, B after, long now) {
		List<Mined<B>> mined = new ArrayList<>();
		if (!isActive(now)) {
			return mined;
		}
		Attack<B> attack = attacks.get(cell);
		B old = attack != null ? attack.block : before;
		if (old.equals(air) || old.equals(after) || isRespawn(old, after)) {
			return mined;
		}

		Change<B> change = new Change<>(cell, old, after, now);
		if (attack != null) {
			attacks.remove(cell);
			chainIndex = 0;
			burst.add(change);
			mined.add(new Mined<>(cell, old, cell, 0));
		} else {
			pending.add(change);
		}
		takeChain(mined);
		return mined;
	}

	private boolean isRespawn(B before, B after) {
		return resources.contains(after) && !resources.contains(before);
	}

	/** Moves pending changes next to the burst into it until nothing more connects. */
	private void takeChain(List<Mined<B>> mined) {
		boolean found = true;
		while (found) {
			found = false;
			for (Iterator<Change<B>> iterator = pending.iterator(); iterator.hasNext();) {
				Change<B> change = iterator.next();
				Change<B> origin = origin(change);
				if (origin != null) {
					iterator.remove();
					burst.add(change);
					mined.add(new Mined<>(change.cell, change.before, origin.cell, ++chainIndex));
					found = true;
				}
			}
		}
	}

	private Change<B> origin(Change<B> change) {
		for (int i = burst.size() - 1; i >= 0; i--) {
			Change<B> other = burst.get(i);
			boolean sameKind = other.before.equals(change.before)
					|| !change.after.equals(air) && other.after.equals(change.after);
			if (sameKind && other.cell.near(change.cell)) {
				return other;
			}
		}
		return null;
	}
}
