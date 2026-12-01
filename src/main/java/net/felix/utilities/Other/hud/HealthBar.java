package net.felix.utilities.Other.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Health bar that flashes at a hit. The lost part follows with a delay. */
public final class HealthBar {

	public static final int WIDTH = 48;
	private static final int HEIGHT = 6;
	private static final int BORDER = 0xE0101216;
	private static final long TRAIL_DELAY_MS = 220;
	private static final float TRAIL_PER_TICK = 0.06f;
	private static final float FLASH_MS = 160;

	private float share = 1;
	private float trail = 1;
	private long hitAt;

	/** Has to be called in every tick. @param newShare rest of the health from 0 to 1 */
	public void update(float newShare, long now) {
		if (newShare < share) {
			hitAt = now;
		}
		share = newShare;
		trail = now - hitAt < TRAIL_DELAY_MS ? Math.max(trail, share) : Math.max(share, trail - TRAIL_PER_TICK);
	}

	/** Centered on the point. @param accent color of the border, 0 for the usual one */
	public void draw(GuiGraphicsExtractor context, Vector2f point, float size, int accent, long now) {
		float flash = Math.max(0, 1 - (now - hitAt) / FLASH_MS);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(point.x, point.y);
		pose.scale(size, size);
		pose.scale(1 + 0.08f * flash, 1 + 0.15f * flash);
		pose.translate(-WIDTH / 2f, -HEIGHT / 2f);
		// Cut corners look rounded.
		int border = accent != 0 ? HudGeometry.alpha(accent, 1) : BORDER;
		context.fill(-1, 0, WIDTH + 1, HEIGHT, border);
		context.fill(0, -1, WIDTH, HEIGHT + 1, border);
		context.fill(0, 0, WIDTH, HEIGHT, 0xF0262A32);
		int filled = share <= 0 ? 0 : Math.max(1, Math.round(WIDTH * share));
		context.fill(filled, 0, Math.max(filled, Math.round(WIDTH * trail)), HEIGHT, 0xFFFFE9C4);
		int color = color(share);
		context.fillGradient(0, 0, filled, HEIGHT, HudGeometry.alpha(HudGeometry.mix(color, 0xFFFFFF, 0.25f), 1),
				HudGeometry.alpha(HudGeometry.mix(color, 0x000000, 0.3f), 1));
		context.fill(0, 0, filled, 1, 0x50FFFFFF);
		if (flash > 0) {
			context.fill(0, 0, WIDTH, HEIGHT, HudGeometry.alpha(0xFFFFFF, 0.75f * flash));
		}
		pose.popMatrix();
	}

	/** From red over yellow to green. */
	static int color(float share) {
		return share < 0.5f ? HudGeometry.mix(0xE8352C, 0xF2B824, share * 2) : HudGeometry.mix(0xF2B824, 0x4CC83F, share * 2 - 1);
	}
}
