package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
	static final long CHAIN_WINDOW_MS = 800L;
	/** Chain blocks can arrive before the mined block itself. */
	static final long PENDING_MS = 600L;
	private static final int REACH = 4;

	/** Receives every decision for the optional debug log. */
	interface Listener<B> {
		void decided(Cell cell, B before, B after, String decision, List<Mined<B>> mined, long msSinceAttack,
				int distanceSquared);
	}

	record Cell(int x, int y, int z) {
		boolean near(Cell other) {
			return Math.abs(x - other.x) <= REACH && Math.abs(y - other.y) <= REACH && Math.abs(z - other.z) <= REACH;
		}

		int distanceSquared(Cell other) {
			int dx = x - other.x;
			int dy = y - other.y;
			int dz = z - other.z;
			return dx * dx + dy * dy + dz * dz;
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
	private Listener<B> listener;
	private Cell lastAttackCell;
	private long lastAttackTime = -1L;
	private int chainIndex;

	MinedBlockDetector(B air) {
		this.air = air;
	}

	void listener(Listener<B> listener) {
		this.listener = listener;
	}

	void reset() {
		attacks.clear();
		pending.clear();
		burst.clear();
		resources.clear();
		lastAttackCell = null;
		lastAttackTime = -1L;
		chainIndex = 0;
	}

	boolean isActive(long now) {
		cleanUp(now);
		return !attacks.isEmpty() || !burst.isEmpty();
	}

	long msSinceLastAttack(long now) {
		return lastAttackTime < 0 ? -1L : Math.max(0L, now - lastAttackTime);
	}

	private void cleanUp(long now) {
		attacks.values().removeIf(attack -> now - attack.time > ATTACK_VALID_MS);
		burst.removeIf(change -> now - change.time > CHAIN_WINDOW_MS);
		pending.removeIf(change -> now - change.time > PENDING_MS);
	}

	/** The player is mining this block. @return mined blocks if the server change arrived before the attack */
	List<Mined<B>> attacked(Cell cell, B block, long now) {
		if (block.equals(air)) {
			return List.of();
		}
		lastAttackCell = cell;
		lastAttackTime = now;
		cleanUp(now);
		for (int i = 0; i < pending.size(); i++) {
			Change<B> change = pending.get(i);
			if (change.cell.equals(cell) && change.before.equals(block)) {
				pending.remove(i);
				chainIndex = 0;
				burst.add(change);
				List<Mined<B>> mined = new ArrayList<>();
				mined.add(new Mined<>(cell, block, cell, 0));
				takeChain(mined);
				decided(cell, change.before, change.after, "mined (after change)", mined, now);
				return mined;
			}
		}
		attacks.put(cell, new Attack<>(block, now));
		return List.of();
	}

	/** A resource was credited: the blocks mined just before are resource blocks. */
	void gained(long now) {
		cleanUp(now);
		for (Change<B> change : burst) {
			if (!change.before.equals(air)) {
				resources.add(change.before);
			}
		}
	}

	/**
	 * @param before block in the world, air if the client already predicted the break
	 * @return blocks mined by this change, in the order they should be animated
	 */
	List<Mined<B>> changed(Cell cell, B before, B after, long now) {
		List<Mined<B>> mined = new ArrayList<>();
		cleanUp(now);
		Attack<B> attack = attacks.get(cell);
		B old = attack != null ? attack.block : before;
		if (attack == null && before.equals(air)) {
			if (after.equals(air) || isRespawn(before, after)) {
				decided(cell, before, after, after.equals(air) ? "ignored: air" : "ignored: respawn", mined, now);
				return mined;
			}
			// The block was already predicted as air, but it can still continue a known chain.
			queue(new Change<>(cell, before, after, now), mined);
			decided(cell, before, after, mined.isEmpty() ? "pending" : "chain", mined, now);
			return mined;
		}
		if (old.equals(after)) {
			decided(cell, before, after, "ignored: unchanged", mined, now);
			return mined;
		}
		if (old.equals(air)) {
			decided(cell, before, after, "ignored: air", mined, now);
			return mined;
		}
		if (isRespawn(old, after)) {
			attacks.remove(cell);
			decided(cell, before, after, "ignored: respawn", mined, now);
			return mined;
		}

		// Store old (attack.block if client predicted air) so air never enters resources as a mined block.
		Change<B> change = new Change<>(cell, old, after, now);
		if (attack != null && continuesBurstAfterNewerAttack(cell)) {
			// The player swept over this block earlier but already mines another one: the module broke it.
			attacks.remove(cell);
			attack = null;
		}
		if (attack != null) {
			attacks.remove(cell);
			chainIndex = 0;
			burst.add(change);
			mined.add(new Mined<>(cell, old, cell, 0));
			takeChain(mined);
			decided(cell, before, after, "mined", mined, now);
		} else {
			// The module can send its blocks before the block the player mined is known.
			queue(change, mined);
			decided(cell, before, after, mined.isEmpty() ? "pending" : "chain", mined, now);
		}
		return mined;
	}

	/** An older attack must not restart a running chain once the player attacks another block. */
	private boolean continuesBurstAfterNewerAttack(Cell cell) {
		if (lastAttackCell == null || lastAttackCell.equals(cell)) {
			return false;
		}
		for (Change<B> other : burst) {
			if (other.cell.near(cell)) {
				return true;
			}
		}
		return false;
	}

	private void queue(Change<B> change, List<Mined<B>> mined) {
		pending.add(change);
		takeChain(mined);
	}

	private boolean isRespawn(B before, B after) {
		return resources.contains(after) && !resources.contains(before);
	}

	/** Moves pending changes next to the burst into it until nothing more connects. */
	private void takeChain(List<Mined<B>> mined) {
		if (burst.isEmpty()) {
			return;
		}
		while (true) {
			Change<B> next = null;
			Change<B> nextOrigin = null;
			int nextDistance = Integer.MAX_VALUE;
			for (Change<B> change : pending) {
				Change<B> origin = origin(change);
				if (origin == null) {
					continue;
				}
				int distance = origin.cell.distanceSquared(change.cell);
				// The nearest block continues the chain in the order it visually belongs to.
				if (distance < nextDistance) {
					next = change;
					nextOrigin = origin;
					nextDistance = distance;
				}
			}
			if (next == null) {
				return;
			}
			pending.remove(next);
			burst.add(next);
			mined.add(new Mined<>(next.cell, block(next), nextOrigin.cell, ++chainIndex));
		}
	}

	private B block(Change<B> change) {
		return change.before.equals(air) ? change.after : change.before;
	}

	private Change<B> origin(Change<B> change) {
		Change<B> nearest = null;
		int nearestDistance = Integer.MAX_VALUE;
		for (Change<B> other : burst) {
			if (!other.cell.near(change.cell)) {
				continue;
			}
			int distance = other.cell.distanceSquared(change.cell);
			if (sameKind(other, change) && distance < nearestDistance) {
				nearest = other;
				nearestDistance = distance;
			}
		}
		return nearest;
	}

	private boolean sameKind(Change<B> other, Change<B> change) {
		if (other.before.equals(change.before) || change.before.equals(air)) {
			// Predicted-air changes already passed the respawn check and only join near the burst.
			return true;
		}
		if (!other.after.equals(air) && other.after.equals(change.after)) {
			return true;
		}
		return other.after.equals(air) && change.after.equals(air);
	}

	private void decided(Cell cell, B before, B after, String decision, List<Mined<B>> mined, long now) {
		if (listener != null) {
			long msSinceAttack = msSinceLastAttack(now);
			int distanceSquared = lastAttackCell == null ? -1 : cell.distanceSquared(lastAttackCell);
			listener.decided(cell, before, after, decision, mined, msSinceAttack, distanceSquared);
		}
	}
}
