package net.felix.utilities.Farmworld.farmzone.hud;

import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.HudMesh;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Combo next to the resource bar: number, remaining time, and a look that grows with the tier. */
final class ComboDisplay {

	/** Free space between the resource bar and the leaves of the server HUD. */
	static final int WIDTH = 28;
	private static final int MIN_SHOWN = 2;
	private static final int TIMER_Y = 14;
	private static final float MAX_SCALE = 1.25f;
	private static final long TIER_UP_MS = 700L;
	/** Color per tier, the last tier is a rainbow. */
	private static final int[] TIER_COLORS = {
			0xFFFFFF, 0xFFF0A0, 0xFFD23F, 0xFF9A2E, 0xFF5A36, 0xFF4FA3, 0xB45CFF};
	private static final int GLOW_TIER = 3;
	private static final float RAY_WIDTH = 2.5f;

	private ComboDisplay() {
	}

	/** Draws at the origin of the pose, vertically centered on {@code centerY}. */
	static void render(GuiGraphicsExtractor context, ServerDigits digits, ComboCounter combo, int centerY, long now) {
		int count = combo.count(now);
		if (count < MIN_SHOWN) {
			return;
		}
		int tier = ComboCounter.tier(count);
		int color = color(tier, now);
		String text = "X" + count;
		float scale = scale(digits.width(text));
		float textWidth = digits.width(text) * scale;
		float fade = Math.min(1, combo.remaining(now) * 5);
		drawBackdrop(context, tier, color, new Vector2f(textWidth / 2, centerY), combo.sinceTierUp(now), fade, now);

		float pop = 1 + (0.18f + 0.04f * tier) * (float) Math.exp(-combo.sinceBlock(now) / 70.0);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(textWidth / 2, centerY);
		pose.scale(scale * pop, scale * pop);
		pose.translate(-digits.width(text) / 2f, -4);
		digits.draw(context, text, HudGeometry.alpha(color, Math.max(0.1f, fade)));
		pose.popMatrix();

		int filled = Math.max(1, Math.round(WIDTH * combo.remaining(now)));
		context.fill(0, TIMER_Y, WIDTH, TIMER_Y + 2, 0x90092634);
		context.fill(0, TIMER_Y, filled, TIMER_Y + 2, HudGeometry.alpha(color, 1));
	}

	/** Largest quarter step that fits, quarters stay sharp at GUI scale 4. */
	static float scale(int width) {
		return Math.max(0.5f, Math.min(MAX_SCALE, (float) Math.floor(WIDTH * 4f / width) / 4));
	}

	private static int color(int tier, long now) {
		return tier < TIER_COLORS.length ? TIER_COLORS[tier]
				: Mth.hsvToRgb(now % 1500 / 1500f, 0.65f, 1);
	}

	/** Soft glow with turning rays from the middle tiers on, and a flash when a tier is reached. */
	private static void drawBackdrop(GuiGraphicsExtractor context, int tier, int color, Vector2f center,
			long sinceTierUp, float fade, long now) {
		HudMesh mesh = new HudMesh();
		if (tier >= GLOW_TIER) {
			float strength = (tier - GLOW_TIER + 1) * 0.08f * fade;
			mesh.glow(center, 16 + tier, HudGeometry.alpha(color, strength));
			mesh.rays(center, 4 + tier, 12 + tier * 2f, RAY_WIDTH, now % 100_000 / 900f,
					HudGeometry.alpha(color, strength), HudGeometry.alpha(color, 0));
		}
		if (sinceTierUp < TIER_UP_MS) {
			float t = sinceTierUp / (float) TIER_UP_MS;
			float flash = (1 - t) * (1 - t);
			mesh.glow(center, 10 + 22 * HudGeometry.easeOut(t), HudGeometry.alpha(color, 0.8f * flash));
			mesh.rays(center, 12, 10 + 30 * HudGeometry.easeOut(t), RAY_WIDTH, t,
					HudGeometry.alpha(color, flash), HudGeometry.alpha(color, 0));
		}
		mesh.submit(context);
	}
}
