package net.felix.utilities.Other.hud;

import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Coins in the HUD of the server: where they are, and how they react to arriving coins. */
public final class CoinHud {

	public static final int COLOR = 0xFFC62E;
	private static final int HIGHLIGHT = 0xFFF3B0;
	/** Middle of the coins bar. */
	private static final int Y = 17;
	private static final int BAR_HEIGHT = 9;
	/** Space of the bar beside the digits. */
	private static final int MARGIN = 10;
	/** Titles of boss bars start at this height, the next bar is this much lower. */
	private static final int TITLE_Y = 3;
	private static final int BAR_STEP = 19;
	private static final float HIT_MS = 320;
	private static final float SWEEP_MS = 450;
	private static final float HEAT_MS = 700;
	private static final float HEAT_PER_COIN = 0.22f;
	private static final float MAX_POP = 0.35f;

	private String title;
	private String digits = "";
	/** Start of the digits and their middle, seen from the screen center. NaN as long as the HUD was not seen. */
	private float digitsX;
	private float middleX = Float.NaN;
	private int width;
	private int titleY;
	private long hitAt;
	private long sweepAt;
	/** Rises with every coin, up to 1. */
	private float heat;

	public void clear() {
		title = null;
		middleX = Float.NaN;
		hitAt = 0;
		sweepAt = 0;
		heat = 0;
	}

	/**
	 * Finds the coins in the title of a boss bar, the server HUD is drawn with it.
	 *
	 * @param index number of the bar from the top, starts at 1
	 */
	public void alignTo(String text, int index, String background, Supplier<Map<Character, String>> glyphs, Font font) {
		if (background.isEmpty() || !text.contains(background)) {
			return;
		}
		titleY = TITLE_Y + (index - 1) * BAR_STEP;
		if (text.equals(title)) {
			return;
		}
		title = text;
		int[] coins = secondNumber(text, glyphs.get());
		if (coins != null) {
			digits = text.substring(coins[0], coins[1]);
			// Boss bar titles start at center - width / 2, in whole pixels.
			digitsX = font.width(text.substring(0, coins[0])) - font.width(text) / 2;
			width = font.width(text.substring(0, coins[1])) - font.width(text.substring(0, coins[0]));
			middleX = digitsX + width / 2f;
		}
	}

	/** Start and end of the second value, behind the souls. Spacers between the digits belong to the value. Null if there is none. */
	static int[] secondNumber(String text, Map<Character, String> glyphs) {
		int numbers = 0;
		for (int start = 0; start < text.length(); start++) {
			int end = start;
			boolean digit = false;
			for (int i = start; i < text.length() && i <= end + 1 && (i > start || glyphs.containsKey(text.charAt(i))); i++) {
				String decoded = glyphs.get(text.charAt(i));
				if (decoded != null) {
					// Parts of the frame may look like letters.
					digit |= !decoded.isEmpty() && Character.isDigit(decoded.charAt(0));
					end = i + 1;
				}
			}
			if (digit && ++numbers == 2) {
				return new int[] {start, end};
			}
			start = Math.max(start, end);
		}
		return null;
	}

	public boolean known() {
		return !Float.isNaN(middleX);
	}

	public Vector2f target(GuiGraphicsExtractor context) {
		return new Vector2f(context.guiWidth() / 2f + middleX, Y);
	}

	/** A coin arrived. */
	public void hit(long now) {
		heat = Math.min(1, heat(now) + HEAT_PER_COIN);
		hitAt = now;
		if (now - sweepAt >= SWEEP_MS) {
			sweepAt = now;
		}
	}

	private float heat(long now) {
		return Math.max(0, heat - (now - hitAt) / HEAT_MS);
	}

	public void render(GuiGraphicsExtractor context, long now) {
		if (!known() || now - hitAt > HEAT_MS && now - sweepAt > SWEEP_MS) {
			return;
		}
		Vector2f middle = target(context);
		float heat = heat(now);
		float hit = Math.max(0, 1 - (now - hitAt) / HIT_MS);
		HudMesh mesh = new HudMesh();
		float half = width / 2f + MARGIN;
		mesh.glowLine(new Vector2f(middle).sub(half * 0.7f, 0), new Vector2f(middle).add(half * 0.7f, 0), BAR_HEIGHT, BAR_HEIGHT,
				HudGeometry.alpha(COLOR, 0.35f * heat), HudGeometry.alpha(COLOR, 0.35f * heat));
		sweep(mesh, middle, half, (now - sweepAt) / SWEEP_MS, heat);
		mesh.submit(context);
		digits(context, middle, 1 + MAX_POP * (0.4f + 0.6f * heat) * hit * hit, hit);
	}

	/** Slanted streak of light that runs over the bar. */
	private static void sweep(HudMesh mesh, Vector2f middle, float half, float t, float heat) {
		if (t >= 1) {
			return;
		}
		float x = middle.x - half + 2 * half * HudGeometry.easeOut(t);
		int color = HudGeometry.alpha(HIGHLIGHT, (0.35f + 0.4f * heat) * (float) Math.sin(Math.PI * t));
		mesh.glowLine(new Vector2f(x + 3, middle.y - BAR_HEIGHT * 0.6f), new Vector2f(x - 3, middle.y + BAR_HEIGHT * 0.6f), 4, 4, color, color);
	}

	/** Draws the digits of the server once more, larger and golden. At the end they lie exactly on the original. */
	private void digits(GuiGraphicsExtractor context, Vector2f middle, float scale, float alpha) {
		if (alpha < 0.05f) {
			return;
		}
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(middle.x, middle.y);
		pose.scale(scale, scale);
		pose.translate(-middle.x, -middle.y);
		pose.translate(context.guiWidth() / 2 + digitsX, titleY);
		context.text(Minecraft.getInstance().font, digits, 0, 0, HudGeometry.alpha(HIGHLIGHT, Math.min(1, alpha * 1.6f)), false);
		pose.popMatrix();
	}
}
