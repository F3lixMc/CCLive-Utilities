package net.felix.utilities.Other.hud;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Glowing animation in the world, a function of its age in milliseconds. A new one is one more subclass. */
public abstract class WorldEffect {

	private final long start;
	private final long duration;
	private final int color;
	private final int highlight;
	private boolean ended;
	protected final long seed = System.nanoTime();

	protected WorldEffect(long start, long duration, int color, int highlight) {
		this.start = start;
		this.duration = duration;
		this.color = color;
		this.highlight = highlight;
	}

	/** @param strength share of the details from 0 to 1 */
	protected abstract void draw(WorldBrush brush, float age, float strength);

	/** Ends the effect before its time. */
	public final void end() {
		ended = true;
	}

	public final boolean over(long now) {
		return ended || now - start >= duration;
	}

	/** All running effects, the oldest ones give way. */
	public static final class Stage {
		private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/effects");
		private static final int MIN_EFFECTS = 10;
		private final int maxEffects;
		private final List<WorldEffect> effects = new ArrayList<>();
		private boolean failureLogged;

		public Stage(int maxEffects) {
			this.maxEffects = maxEffects;
		}

		/** @param strength share of the effects that may run at once */
		public void add(WorldEffect effect, float strength) {
			while (!effects.isEmpty() && effects.size() >= Math.max(MIN_EFFECTS, maxEffects * strength)) {
				effects.removeFirst();
			}
			effects.add(effect);
		}

		public void clear() {
			effects.clear();
		}

		/** Also has to run without a HUD, so that nothing piles up. */
		public void expire(long now) {
			effects.removeIf(effect -> effect.over(now));
		}

		public HudMesh mesh(HudGeometry.Projector projector, float strength, long now) {
			HudMesh mesh = new HudMesh();
			expire(now);
			for (WorldEffect effect : effects) {
				if (now >= effect.start) {
					draw(effect, new WorldBrush(mesh, projector, effect.color, effect.highlight, effect.color, true),
							now - effect.start, strength);
				}
			}
			return mesh;
		}

		/** A failing effect ends, the others go on. */
		private void draw(WorldEffect effect, WorldBrush brush, float age, float strength) {
			try {
				effect.draw(brush, age, strength);
			} catch (RuntimeException e) {
				effect.end();
				if (!failureLogged) {
					failureLogged = true;
					LOGGER.error("Effect {} failed", effect.getClass().getSimpleName(), e);
				}
			}
		}
	}
}
