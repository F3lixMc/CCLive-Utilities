package net.felix.utilities.Aincraft.combat;

import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.HudMesh;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Vector2f;

/** Sacrifice counter and multi kill around the crosshair. */
final class CombatDisplay {

	private static final int SEGMENTS = 48;
	private static final float RADIUS = 13;
	private static final int SACRIFICE_COLOR = 0x2FD6C8;
	private static final int READY_COLOR = 0xFFD23F;
	private static final float NEARLY_READY = 0.8f;
	private static final int MULTI_KILL_MIN = 3;
	private static final long MULTI_KILL_MS = 1100;
	/** Smallest multi kill of each color. */
	private static final int[] MULTI_KILL_TIERS = {3, 8, 15, 25, 40};
	private static final int[] MULTI_KILL_COLORS = {0xFFF0A0, 0xFFB52E, 0xFF5A36, 0xFF4FA3, 0xB45CFF};

	private static final long HIT_MS = 260;

	/** Kinds of hits, a later one is more important. */
	enum HitKind {
		NORMAL(0xFFFFFF, 3), CRIT(0xFFB52E, 4.5f), KILL(0xFF4A3D, 6);

		private final int color;
		private final float size;

		HitKind(int color, float size) {
			this.color = color;
			this.size = size;
		}
	}

	private CombatDisplay() {
	}

	static void counter(GuiGraphicsExtractor context, int kills, long now) {
		float progress = kills / (float) KillLedger.KILLS_PER_SACRIFICE;
		boolean nearlyReady = progress >= NEARLY_READY;
		int color = nearlyReady ? READY_COLOR : SACRIFICE_COLOR;
		float pulse = nearlyReady ? 0.65f + 0.35f * (float) Math.sin(now % 100_000 / 70.0) : 0.8f;
		Vector2f center = center(context);
		HudMesh mesh = new HudMesh();
		for (int i = 0; i < SEGMENTS; i++) {
			boolean filled = i < progress * SEGMENTS;
			int argb = HudGeometry.alpha(filled ? color : 0xFFFFFF, filled ? pulse : 0.12f);
			mesh.glowLine(onRing(center, i), onRing(center, i + 1), 1.4f, 1.4f, argb, argb);
		}
		mesh.submit(context);
		HudGeometry.text(context, kills + "/" + KillLedger.KILLS_PER_SACRIFICE, center.x, center.y + RADIUS + 6, 0.75f,
				HudGeometry.alpha(color, 0.9f));
	}

	static void multiKill(GuiGraphicsExtractor context, int count, long age) {
		if (count < MULTI_KILL_MIN || age >= MULTI_KILL_MS) {
			return;
		}
		float t = age / (float) MULTI_KILL_MS;
		float fade = Math.max(0.05f, Math.min(1, (1 - t) * 3));
		int tier = tier(count);
		int color = MULTI_KILL_COLORS[tier];
		float pop = 1 + 0.7f * (float) Math.exp(-age / 60.0);
		Vector2f place = center(context).sub(0, RADIUS + 14 + 5 * HudGeometry.easeOut(t));
		HudMesh mesh = new HudMesh();
		mesh.glow(place, 18 + 4 * tier, HudGeometry.alpha(color, 0.3f * fade));
		mesh.rays(place, 8 + 2 * tier, 16 + 5 * tier, 2, age / 600f,
				HudGeometry.alpha(color, 0.45f * fade), HudGeometry.alpha(color, 0));
		mesh.submit(context);
		HudGeometry.text(context, count + "x", place.x, place.y, (1.5f + 0.2f * tier) * pop, HudGeometry.alpha(color, fade));
	}

	/** Four short lines that jump apart around the crosshair. */
	static void hitMarker(GuiGraphicsExtractor context, HitKind kind, long age) {
		if (age >= HIT_MS) {
			return;
		}
		float t = age / (float) HIT_MS;
		float fade = (1 - t) * (1 - t);
		float distance = 4 + kind.size * HudGeometry.easeOut(t * 1.5f);
		Vector2f center = center(context);
		HudMesh mesh = new HudMesh();
		for (int i = 0; i < 4; i++) {
			double angle = Math.PI / 4 + Math.PI / 2 * i;
			Vector2f direction = new Vector2f((float) Math.cos(angle), (float) Math.sin(angle));
			mesh.glowLine(new Vector2f(direction).mul(distance).add(center), new Vector2f(direction).mul(distance + kind.size).add(center),
					1.3f, 1.3f, HudGeometry.alpha(kind.color, fade), HudGeometry.alpha(kind.color, fade));
		}
		mesh.submit(context);
	}

	static int tier(int count) {
		int tier = 0;
		while (tier + 1 < MULTI_KILL_TIERS.length && count >= MULTI_KILL_TIERS[tier + 1]) {
			tier++;
		}
		return tier;
	}

	private static Vector2f center(GuiGraphicsExtractor context) {
		return new Vector2f(context.guiWidth() / 2f, context.guiHeight() / 2f);
	}

	private static Vector2f onRing(Vector2f center, int segment) {
		double angle = Math.PI * 2 * segment / SEGMENTS - Math.PI / 2;
		return new Vector2f(center).add((float) Math.cos(angle) * RADIUS, (float) Math.sin(angle) * RADIUS);
	}
}
