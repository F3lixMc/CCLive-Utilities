package net.felix.utilities.Other.hud;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

/** Animated damage numbers at the mobs, instead of the numbers of the server. */
public final class DamageNumbers {

	private static final long LIFE_MS = 900;
	/** Hits on the same mob within this time become one number. */
	private static final long MERGE_MS = 450;
	private static final double RISE = 0.9;
	private static final int MAX_NUMBERS = 40;
	/** The server places its number on a whole block, up to this far from the mob. */
	private static final double MAX_OFFSET = 3;
	private static final int NORMAL_COLOR = 0xFFFFFF;
	private static final int CRIT_COLOR = 0xFFB52E;
	private static final int CRIT_HIGHLIGHT = 0xFFF0B8;
	private static final float BLOCK_PIXELS = 46;

	/** Number of the server that is not assigned to a mob yet. */
	private record Waiting(long value, boolean crit, Vec3 place) {
	}

	private static final class Number {
		private final Vec3 place;
		private final long createdAt;
		private long value;
		private boolean crit;
		private long hitAt;

		private Number(Vec3 place, long now) {
			this.place = place;
			createdAt = now;
		}
	}

	private final List<Waiting> waiting = new ArrayList<>();
	private final List<Number> numbers = new ArrayList<>();
	private final Map<Integer, Number> byMob = new HashMap<>();

	/** Value of a damage number, -1 if the name is something else. */
	public static long parse(String name) {
		return name.matches("\\d{1,18}") ? Long.parseLong(name) : -1;
	}

	/** Critical hits are gold, normal ones white. */
	public static boolean isCrit(Component name) {
		if (name.getStyle().getColor() != null) {
			return name.getStyle().getColor().getValue() != NORMAL_COLOR;
		}
		return name.getSiblings().stream().anyMatch(DamageNumbers::isCrit);
	}

	public void clear() {
		waiting.clear();
		numbers.clear();
		byMob.clear();
	}

	public void add(long value, boolean crit, Vec3 place) {
		waiting.add(new Waiting(value, crit, place));
	}

	/** The server sends the number of a hit directly before the mob that was hit. */
	public void hit(LivingEntity mob, boolean merge, long now) {
		if (!waiting.isEmpty() && waiting.getLast().place.distanceTo(mob.position()) <= MAX_OFFSET) {
			assign(waiting.removeLast(), mob, merge, now);
		}
	}

	/** Places the numbers of hits the server did not announce. */
	public void tick(Iterable<LivingEntity> mobs, boolean merge, long now) {
		for (Waiting number : waiting) {
			LivingEntity nearest = null;
			double distance = MAX_OFFSET;
			for (LivingEntity mob : mobs) {
				double candidate = mob.position().distanceTo(number.place);
				if (candidate < distance) {
					nearest = mob;
					distance = candidate;
				}
			}
			assign(number, nearest, merge, now);
		}
		waiting.clear();
		numbers.removeIf(number -> now - number.hitAt >= LIFE_MS);
		byMob.values().removeIf(number -> now - number.hitAt >= MERGE_MS);
	}

	private void assign(Waiting waiting, LivingEntity mob, boolean merge, long now) {
		Number number = mob == null || !merge ? null : byMob.get(mob.getId());
		if (number == null) {
			// Numbers of mobs that stand together must not cover each other.
			double angle = (numbers.size() * 2.4 + waiting.value) % (Math.PI * 2);
			Vec3 place = mob == null ? waiting.place.add(0, 1, 0)
					: mob.position().add(Math.cos(angle) * 0.35, mob.getBbHeight() * 0.8, Math.sin(angle) * 0.35);
			number = new Number(place, now);
			numbers.add(number);
			if (mob != null) {
				byMob.put(mob.getId(), number);
			}
		}
		number.value += waiting.value;
		number.crit |= waiting.crit;
		number.hitAt = now;
	}

	public void render(GuiGraphicsExtractor context, HudGeometry.Projector projector, boolean shorten, float strength, long now) {
		int limit = Math.max(10, Math.round(MAX_NUMBERS * strength));
		for (Iterator<Number> it = numbers.iterator(); numbers.size() > limit && it.hasNext();) {
			it.next();
			it.remove();
		}
		HudMesh mesh = new HudMesh();
		for (Number number : numbers) {
			Vector2f point = point(projector, number, now);
			if (number.crit && point != null && now - number.hitAt < LIFE_MS) {
				glow(mesh, point, size(projector, number), (now - number.hitAt) / (float) LIFE_MS, strength);
			}
		}
		mesh.submit(context);
		for (Number number : numbers) {
			Vector2f point = point(projector, number, now);
			if (point != null && now - number.hitAt < LIFE_MS) {
				draw(context, number, point, size(projector, number), shorten, now);
			}
		}
	}

	private static Vector2f point(HudGeometry.Projector projector, Number number, long now) {
		float t = Math.min(1, (now - number.createdAt) / (float) LIFE_MS);
		return projector.project(number.place.add(0, RISE * HudGeometry.easeOut(t), 0));
	}

	private static float size(HudGeometry.Projector projector, Number number) {
		return Mth.clamp(projector.pixelsPerBlock(number.place) / BLOCK_PIXELS, 0.5f, 1.6f) * (number.crit ? 1.35f : 1);
	}

	private static void glow(HudMesh mesh, Vector2f point, float size, float t, float strength) {
		float fade = (1 - t) * (1 - t);
		mesh.glow(point, 16 * size, HudGeometry.alpha(CRIT_COLOR, 0.45f * fade));
		mesh.rays(point, Math.max(3, Math.round(9 * strength)), (10 + 16 * HudGeometry.easeOut(t)) * size, 1.6f * size, t,
				HudGeometry.alpha(CRIT_HIGHLIGHT, 0.7f * fade), HudGeometry.alpha(CRIT_COLOR, 0));
	}

	private static void draw(GuiGraphicsExtractor context, Number number, Vector2f point, float size, boolean shorten, long now) {
		long age = now - number.hitAt;
		float t = age / (float) LIFE_MS;
		float fade = Math.max(0.05f, Math.min(1, (1 - t) * 3));
		float pop = 1 + (number.crit ? 0.9f : 0.45f) * (float) Math.exp(-age / 55.0);
		float shake = number.crit ? (float) (Math.sin(age / 12.0) * 2.5 * Math.exp(-age / 90.0)) : 0;
		int color = number.crit && age < 90 ? CRIT_HIGHLIGHT : number.crit ? CRIT_COLOR : NORMAL_COLOR;
		HudGeometry.text(context, format(number.value, shorten), point.x + shake * size, point.y, size * pop,
				HudGeometry.alpha(color, fade));
	}

	static String format(long value, boolean shorten) {
		return shorten && value >= 10_000 ? HudNumberSuffixUtility.formatAbbreviated(BigDecimal.valueOf(value)) : Long.toString(value);
	}
}
