package net.felix.utilities.Aincraft.combat;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Lets copies of dead mobs float up. The mobs themselves die on the client at once, so they cannot be animated. A copy exists
 * only on the client, and the crosshair goes through it.
 */
public final class SacrificeVictims {

	private static final double RISE = 4.2;
	private static final int TICKS = 19;
	private static final int MAX_COPIES = 60;
	private static final float SPIN = 26;
	/** The server only uses positive ids. */
	private static final int FIRST_ID = -1_500_000_000;

	private static final class Victim {
		private final Vec3 ground;
		private final float yaw;
		private int age;

		private Victim(Vec3 ground, float yaw) {
			this.ground = ground;
			this.yaw = yaw;
		}
	}

	private static final Map<Integer, Victim> COPIES = new HashMap<>();
	private static int nextId = FIRST_ID;

	private SacrificeVictims() {
	}

	/** Height above the ground, the progress goes from 0 to 1. */
	static double height(float progress) {
		return RISE * Math.pow(Math.min(1, progress), 1.6);
	}

	public static boolean isCopy(Entity entity) {
		return !COPIES.isEmpty() && COPIES.containsKey(entity.getId());
	}

	/** Has to be called before the death reaches the mob, the copy takes over its state. */
	static void add(ClientLevel level, LivingEntity mob) {
		if (COPIES.size() >= MAX_COPIES
				|| !(mob.getType().create(level, EntitySpawnReason.LOAD) instanceof LivingEntity copy)) {
			return;
		}
		var state = mob.getEntityData().getNonDefaultValues();
		if (state != null) {
			copy.getEntityData().assignValues(state);
		}
		copy.getAttributes().assignAllValues(mob.getAttributes());
		copy.setCustomName(null);
		copy.setCustomNameVisible(false);
		copy.setNoGravity(true);
		copy.noPhysics = true;
		copy.setSilent(true);
		copy.setId(nextId++);
		copy.snapTo(mob.position(), mob.getYRot(), mob.getXRot());
		copy.yBodyRot = mob.yBodyRot;
		copy.yBodyRotO = mob.yBodyRot;
		copy.yHeadRot = mob.yHeadRot;
		copy.yHeadRotO = mob.yHeadRot;
		COPIES.put(copy.getId(), new Victim(mob.position(), mob.yBodyRot));
		level.addEntity(copy);
		// The copy takes the place of the mob.
		mob.setInvisible(true);
	}

	/** The copies vanish together with their level. */
	static void clear() {
		COPIES.clear();
	}

	/** Discards any active client-only copies from the current level when combat effects are turned off. */
	static void clear(ClientLevel level) {
		if (level != null && !COPIES.isEmpty()) {
			for (Integer id : COPIES.keySet()) {
				level.removeEntity(id, Entity.RemovalReason.DISCARDED);
			}
		}
		COPIES.clear();
	}

	/** Runs after the entities of the tick, their old position is still the one of the last tick. */
	static void tick(ClientLevel level, Consumer<Vec3> onGone) {
		for (Iterator<Map.Entry<Integer, Victim>> it = COPIES.entrySet().iterator(); it.hasNext();) {
			Map.Entry<Integer, Victim> entry = it.next();
			Victim victim = entry.getValue();
			if (!(level.getEntity(entry.getKey()) instanceof LivingEntity copy)) {
				it.remove();
				continue;
			}
			if (++victim.age > TICKS) {
				it.remove();
				onGone.accept(copy.position());
				level.removeEntity(entry.getKey(), Entity.RemovalReason.DISCARDED);
				continue;
			}
			float progress = victim.age / (float) TICKS;
			copy.setPos(victim.ground.x, victim.ground.y + height(progress), victim.ground.z);
			copy.setDeltaMovement(Vec3.ZERO);
			float yaw = victim.yaw + SPIN * victim.age * progress;
			copy.setYRot(yaw);
			copy.yBodyRot = yaw;
			copy.yHeadRot = yaw;
		}
	}
}
