package net.felix.utilities.Aincraft.combat;

import java.util.Random;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.WorldBrush;
import net.felix.utilities.Other.hud.WorldEffect;
import net.minecraft.world.phys.Vec3;

/** Animations of the aspects and of the sacrifice. */
final class CombatEffects {

	private CombatEffects() {
	}

	private static int scaled(int count, float strength) {
		return Math.max(1, Math.round(count * strength));
	}

	/** Falling fireball with a tail. */
	static final class Comet extends WorldEffect {
		/** The server spawns the fireball this high above the ground and needs this long to the impact. */
		private static final double HEIGHT = 10;
		private static final float FLIGHT_MS = 420;
		private static final long PATIENCE_MS = 900;
		private static final int TAIL = 14;
		private final Vec3 from;
		private final Vec3 to;

		/** @param motion must point down */
		Comet(Vec3 from, Vec3 motion, long start) {
			super(start, PATIENCE_MS, 0xFF6A1E, 0xFFE9A8);
			this.from = from;
			to = from.add(motion.scale(HEIGHT / -motion.y));
		}

		Vec3 target() {
			return to;
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float t = age / FLIGHT_MS;
			if (t > 1) {
				// Waits for the explosion of the server.
				brush.glow(to, 1.2f, brush.highlight(), 0.8f * WorldBrush.pulse(age - FLIGHT_MS, PATIENCE_MS - FLIGHT_MS));
				return;
			}
			Vec3 head = from.lerp(to, t);
			brush.ring(to.add(0, 0.05, 0), 2.4f - 1.4f * t, 0.25f, 0.2f + 0.6f * t);
			Vec3 last = head;
			Random random = new Random(seed + (long) (age / 30));
			int tail = scaled(TAIL, strength);
			for (int i = 1; i <= tail; i++) {
				float share = i / (float) tail;
				float rest = 1 - share;
				Vec3 next = from.lerp(to, t - share * 0.5f).add(WorldBrush.direction(random, 0).scale(0.12 * share));
				brush.line(last, next, 0.75f * rest, 0.75f * rest, brush.color(), 0.8f * rest, 0.8f * rest);
				brush.line(last, next, 0.28f * rest, 0.28f * rest, brush.highlight(), rest, rest);
				last = next;
			}
			brush.glow(head, 2.2f, brush.color(), 0.6f);
			brush.glow(head, 1, brush.highlight(), 0.95f);
		}
	}

	/** Explosion with shock waves and glowing debris. */
	static final class Impact extends WorldEffect {
		private static final long MS = 900;
		private final Vec3 center;

		Impact(Vec3 center, long start) {
			super(start, MS, 0xFF5A1E, 0xFFE9A8);
			this.center = center;
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float t = age / MS;
			float fade = (1 - t) * (1 - t);
			float grow = HudGeometry.easeOut(t * 1.4f);
			Vec3 core = center.add(0, 0.5, 0);
			brush.glow(core, 1 + 2.6f * grow, brush.color(), 0.85f * fade);
			brush.glow(core, 1.6f, brush.highlight(), WorldBrush.pulse(age, 180));
			brush.ring(center.add(0, 0.1, 0), 0.4f + 4.2f * grow, 0.9f, fade);
			brush.ring(center.add(0, 0.3, 0), 0.2f + 2.6f * HudGeometry.easeOut(Math.max(0, t - 0.1f)), 0.5f, fade * 0.7f);
			brush.star(core, 1 + 2 * grow, 14, t, fade * 0.8f);
			brush.sparks(center.add(0, 0.3, 0), age, MS, scaled(26, strength), 4.5, 1.1, seed);
		}
	}

	/** Ball of fire that bursts out of a burning mob. */
	static final class FireBlast extends WorldEffect {
		private static final long MS = 750;
		/** The server sends the last sphere about this late. */
		private static final float GROW_MS = 200;
		private static final int TONGUES = 14;
		private final FlameSpheres.Blast blast;
		private final float power;

		/** @param power share of the brightness from 0 to 1 */
		FireBlast(FlameSpheres.Blast blast, float power, long start) {
			super(start, MS, 0xFF5A0E, 0xFFD257);
			this.blast = blast;
			this.power = power;
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float t = age / MS;
			float fade = power * (1 - t) * (1 - t);
			Vec3 center = blast.center();
			Vec3 ground = center.subtract(0, 0.3, 0);
			// The spheres arrive one after the other, in between the fire grows smoothly.
			double reach = blast.radius() * (0.45 + 0.55 * HudGeometry.easeOut(age / GROW_MS));
			brush.glow(center, (float) (0.5 + reach * 0.55), brush.color(), 0.75f * fade);
			brush.glow(center, 0.9f, brush.highlight(), power * WorldBrush.pulse(age, 220));
			brush.ring(ground, (float) reach, 0.8f, fade);
			Random random = new Random(seed);
			int tongues = scaled(TONGUES, strength * power);
			for (int i = 0; i < tongues; i++) {
				double angle = Math.PI * 2 * (i + random.nextDouble() * 0.6) / tongues;
				double height = 0.5 + 0.9 * random.nextDouble();
				double flicker = 0.8 + 0.2 * Math.sin(age / 35 + i * 1.7);
				Vec3 foot = WorldBrush.around(ground, angle, reach * 0.85, 0);
				Vec3 tip = WorldBrush.around(ground, angle + 0.15 * Math.sin(age / 60 + i), reach, height * flicker * (1 - t * 0.5));
				brush.line(foot, tip, 0.5f, 0.05f, brush.color(), 0.8f * fade, 0);
				brush.line(foot, foot.lerp(tip, 0.6), 0.2f, 0.03f, brush.highlight(), fade, 0);
			}
			brush.sparks(center, age, MS, scaled(16, strength * power), 3.2, 1.2, seed);
		}
	}

	/** Lightning strike from the sky. */
	static final class Strike extends WorldEffect {
		private static final long MS = 1300;
		private static final float BOLT_MS = 900;
		private static final int SHAPE_MS = 70;
		private final Vec3 ground;
		private final Vec3 sky;

		Strike(Vec3 ground, long start) {
			super(start, MS, 0x5AA8FF, 0xEAF6FF);
			this.ground = ground;
			Random random = new Random(seed);
			sky = ground.add(random.nextDouble() * 4 - 2, 9 + random.nextDouble() * 3, random.nextDouble() * 4 - 2);
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			// Stays bright at first.
			float fade = Math.min(1, 2 * (1 - age / BOLT_MS));
			if (fade > 0) {
				// New shapes make the bolt flicker, two parts give it more corners.
				Random shape = new Random(seed * 31 + (long) (age / SHAPE_MS));
				Vec3 middle = sky.lerp(ground, 0.5).add(WorldBrush.direction(shape, 0).scale(0.6));
				brush.bolt(sky, middle, 1, 0.16f, fade, shape, strength > 0.4f);
				brush.bolt(middle, ground, 1, 0.2f, fade, shape, strength > 0.4f);
			}
			float t = age / MS;
			Vec3 foot = ground.add(0, 0.3, 0);
			brush.ring(ground.add(0, 0.06, 0), 0.3f + 1.8f * HudGeometry.easeOut(t), 0.4f, (1 - t) * (1 - t));
			brush.glow(foot, 1.3f, brush.color(), 0.7f * WorldBrush.pulse(age, 1000));
			brush.glow(foot, 0.6f, brush.highlight(), WorldBrush.pulse(age, 600));
			brush.sparks(ground.add(0, 0.1, 0), age, MS, scaled(8, strength), 2.6, 1, seed);
		}
	}

	/** One jump of the cascade. It gets weaker with every jump, like the damage. */
	static final class Arc extends WorldEffect {
		static final long STEP_MS = 45;
		private static final long MS = 520;
		private final Vec3 from;
		private final Vec3 to;
		private final float power;

		Arc(Vec3 from, Vec3 to, int index, long start) {
			super(start + index * STEP_MS, MS, 0xB45CFF, 0xF4E4FF);
			this.from = from;
			this.to = to;
			power = (float) Math.max(0.35, Math.pow(0.93, index));
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float fade = WorldBrush.pulse(age, MS);
			brush.bolt(from, to, Math.min(1, age / 60), 0.13f * power, fade, new Random(seed + (long) (age / 45)),
					strength > 0.4f);
			if (age > 50) {
				brush.glow(to, 1.1f * power, brush.color(), 0.7f * fade);
				brush.glow(to, 0.45f * power, brush.highlight(), fade);
				brush.sparks(to, age - 50, MS, scaled(6, strength), 2, 0.3, seed);
			}
		}
	}

	/** Effects of a sacrifice share their colors. */
	private abstract static class Soul extends WorldEffect {
		Soul(long start, long duration) {
			super(start, duration, 0x2FD6C8, 0xD8FFF6);
		}
	}

	/** Wave that runs from the player over the floor. */
	static final class SoulWave extends Soul {
		private static final long MS = 1000;
		private final Vec3 center;

		SoulWave(Vec3 center, long start) {
			super(start, MS);
			this.center = center.add(0, 0.1, 0);
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float t = age / MS;
			float fade = (1 - t) * (1 - t);
			brush.ring(center, 1 + 20 * HudGeometry.easeOut(t), 1.6f, fade * 0.8f);
			brush.ring(center, 0.5f + 13 * HudGeometry.easeOut(t), 0.8f, fade * 0.5f);
		}
	}

	/** Column of light and wisps that follow a victim upwards. */
	static final class SoulTrail extends Soul {
		private static final long MS = 950;
		private final Vec3 ground;

		SoulTrail(Vec3 ground, long start) {
			super(start, MS);
			this.ground = ground;
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float t = age / MS;
			float fade = Math.min(1, t * 6) * (1 - t * 0.7f);
			Vec3 body = ground.add(0, SacrificeVictims.height(t) + 0.4, 0);
			brush.line(ground, body, 0.5f, 0.1f, brush.color(), 0.05f, 0.45f * fade);
			brush.glow(body, 1.1f, brush.color(), 0.4f * fade);
			int wisps = scaled(4, strength);
			int segments = strength > 0.4f ? 7 : 4;
			for (int wisp = 0; wisp < wisps; wisp++) {
				Vec3 last = null;
				for (int i = 0; i <= segments; i++) {
					float s = i / (float) segments;
					double angle = wisp * Math.PI * 2 / wisps + age / 140 - s * 2.2;
					Vec3 next = WorldBrush.around(body, angle, 0.55 - 0.15 * s, 0.4 - s * 0.9);
					if (last != null) {
						float alpha = fade * (1 - s);
						brush.line(last, next, 0.05f * (1 - s), 0.03f * (1 - s), brush.highlight(), alpha, alpha);
					}
					last = next;
				}
			}
		}
	}

	/** Flash and sparks where the soul of a victim leaves. */
	static final class SoulBurst extends Soul {
		private static final long MS = 600;
		private final Vec3 center;

		SoulBurst(Vec3 center, long start) {
			super(start, MS);
			this.center = center;
		}

		@Override
		protected void draw(WorldBrush brush, float age, float strength) {
			float fade = WorldBrush.pulse(age, MS);
			brush.glow(center, 0.5f + 0.9f * HudGeometry.easeOut(age / MS), brush.color(), 0.7f * fade);
			brush.star(center, 1.3f * HudGeometry.easeOut(age / 200), 8, seed % 7, fade);
			brush.sparks(center, age, MS, scaled(9, strength), 2.2, 0.4, seed);
		}
	}
}
