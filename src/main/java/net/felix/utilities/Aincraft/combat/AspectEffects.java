package net.felix.utilities.Aincraft.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.hud.EffectSounds;
import net.felix.utilities.Other.hud.WorldEffect;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/** Replaces the effects of the aspects. A new one is one more subclass of {@link Aspect} plus its line in {@link #create}. */
final class AspectEffects {

	/**
	 * Recognizes one aspect by what the server sends. The packet methods return true if the mod shows something else instead.
	 * Only called if the aspect is switched on.
	 */
	abstract static class Aspect {
		private final BooleanSupplier enabled;
		final Consumer<WorldEffect> stage;
		final EffectSounds sounds;

		Aspect(BooleanSupplier enabled, Consumer<WorldEffect> stage, EffectSounds sounds) {
			this.enabled = enabled;
			this.stage = stage;
			this.sounds = sounds;
		}

		final boolean enabled() {
			return enabled.getAsBoolean();
		}

		boolean onSpawn(ClientboundAddEntityPacket packet, long now) {
			return false;
		}

		boolean onExplosion(ClientboundExplodePacket packet, long now) {
			return false;
		}

		boolean onParticles(ClientboundLevelParticlesPacket packet, long now) {
			return false;
		}

		/** Everything the server sent for a tick has arrived. */
		void tick(long now) {
		}

		void clear() {
		}

		static boolean isType(ClientboundAddEntityPacket packet, String type) {
			return EntityType.getKey(packet.getType()).getPath().equals(type);
		}

		static Vec3 position(ClientboundAddEntityPacket packet) {
			return new Vec3(packet.getX(), packet.getY(), packet.getZ());
		}

		static Vec3 position(ClientboundLevelParticlesPacket packet) {
			return new Vec3(packet.x(), packet.y(), packet.z());
		}
	}

	private AspectEffects() {
	}

	static List<Aspect> create(Consumer<WorldEffect> stage, EffectSounds sounds) {
		return List.of(
				new Lightning(() -> config().combatLightningEnabled, stage, sounds),
				new Meteor(() -> config().combatMeteorEnabled, stage, sounds),
				new Pyrolysis(() -> config().combatPyrolysisEnabled, stage, sounds),
				new Cascade(() -> config().combatCascadeEnabled, stage, sounds));
	}

	private static CCLiveUtilitiesConfig config() {
		return CCLiveUtilitiesConfig.HANDLER.instance();
	}

	/** Several lightning bolts in one tick. */
	private static final class Lightning extends Aspect {
		private boolean struck;

		Lightning(BooleanSupplier enabled, Consumer<WorldEffect> stage, EffectSounds sounds) {
			super(enabled, stage, sounds);
		}

		@Override
		boolean onSpawn(ClientboundAddEntityPacket packet, long now) {
			if (!isType(packet, "lightning_bolt")) {
				return false;
			}
			stage.accept(new CombatEffects.Strike(position(packet), now));
			struck = true;
			return true;
		}

		@Override
		void tick(long now) {
			if (struck) {
				sounds.play(SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f, 0.5f);
				sounds.play(SoundEvents.TRIDENT_THUNDER.value(), 1.6f, 0.35f);
			}
			struck = false;
		}

		@Override
		void clear() {
			struck = false;
		}
	}

	/** A falling fireball and an explosion without a radius at the end of its way. */
	private static final class Meteor extends Aspect {
		private static final double MIN_FALL = 0.5;
		private static final double TOLERANCE = 5;
		private final List<CombatEffects.Comet> comets = new ArrayList<>();

		Meteor(BooleanSupplier enabled, Consumer<WorldEffect> stage, EffectSounds sounds) {
			super(enabled, stage, sounds);
		}

		@Override
		boolean onSpawn(ClientboundAddEntityPacket packet, long now) {
			if (!isType(packet, "fireball") || packet.getMovement().y >= -MIN_FALL) {
				return false;
			}
			CombatEffects.Comet comet = new CombatEffects.Comet(position(packet), packet.getMovement(), now);
			comets.add(comet);
			stage.accept(comet);
			sounds.play(SoundEvents.BLAZE_SHOOT, 0.6f, 0.5f);
			return true;
		}

		@Override
		boolean onExplosion(ClientboundExplodePacket packet, long now) {
			// The explosions of the class skills have a radius.
			if (packet.radius() > 0 || packet.playerKnockback().isPresent()) {
				return false;
			}
			for (CombatEffects.Comet comet : comets) {
				if (comet.target().distanceTo(packet.center()) <= TOLERANCE) {
					comets.remove(comet);
					comet.end();
					stage.accept(new CombatEffects.Impact(packet.center(), now));
					sounds.play(SoundEvents.GENERIC_EXPLODE.value(), 0.8f, 0.6f);
					sounds.play(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.6f, 0.5f);
					return true;
				}
			}
			return false;
		}

		@Override
		void tick(long now) {
			comets.removeIf(comet -> comet.over(now));
		}

		@Override
		void clear() {
			comets.clear();
		}
	}

	/** Spheres of flames, see {@link FlameSpheres}. */
	private static final class Pyrolysis extends Aspect {
		private static final float SPEED = 1;
		private static final float MIN_POWER = 0.3f;
		private static final long SOUND_GAP_MS = 120;
		private final FlameSpheres spheres = new FlameSpheres();
		private long soundAt;

		Pyrolysis(BooleanSupplier enabled, Consumer<WorldEffect> stage, EffectSounds sounds) {
			super(enabled, stage, sounds);
		}

		@Override
		boolean onParticles(ClientboundLevelParticlesPacket packet, long now) {
			if (packet.particle().getType() != ParticleTypes.FLAME || packet.count() != 0 || packet.xMaxSpeed() != SPEED) {
				return false;
			}
			spheres.add(position(packet), now);
			return true;
		}

		@Override
		void tick(long now) {
			for (FlameSpheres.Blast blast : spheres.finish(now)) {
				// Many explosions at the same place would only be a white spot.
				stage.accept(new CombatEffects.FireBlast(blast, Math.max(MIN_POWER, 1f / spheres.active()), now));
				if (now - soundAt > SOUND_GAP_MS) {
					soundAt = now;
					sounds.play(SoundEvents.FIRECHARGE_USE, 0.7f, 0.45f);
				}
			}
		}

		@Override
		void clear() {
			spheres.clear();
		}
	}

	/** Lines of smoke from mob to mob, see {@link ChainPath}. */
	private static final class Cascade extends Aspect {
		private static final float SPEED = 3;
		/** Fewer particles are another effect. */
		private static final int MIN_POINTS = 4;
		private static final int MAX_ARCS = 40;
		private static final int MAX_CHIMES = 8;
		private final List<Vec3> points = new ArrayList<>();

		Cascade(BooleanSupplier enabled, Consumer<WorldEffect> stage, EffectSounds sounds) {
			super(enabled, stage, sounds);
		}

		@Override
		boolean onParticles(ClientboundLevelParticlesPacket packet, long now) {
			if (packet.particle().getType() != ParticleTypes.SMOKE || packet.count() != 0 || packet.xMaxSpeed() != SPEED) {
				return false;
			}
			points.add(position(packet));
			return true;
		}

		/** All particles of a cascade arrive together. */
		@Override
		void tick(long now) {
			if (points.size() >= MIN_POINTS) {
				List<Vec3[]> lines = ChainPath.lines(points);
				for (int i = 0; i < Math.min(lines.size(), MAX_ARCS); i++) {
					stage.accept(new CombatEffects.Arc(lines.get(i)[0], lines.get(i)[1], i, now));
				}
				sounds.play(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.8f, 0.3f);
				for (int i = 0; i < Math.min(lines.size(), MAX_CHIMES); i++) {
					sounds.playDelayed(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8f + 0.12f * i, 0.5f, i * CombatEffects.Arc.STEP_MS);
				}
			}
			points.clear();
		}

		@Override
		void clear() {
			points.clear();
		}
	}
}
