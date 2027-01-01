package net.felix.utilities.Farmworld.farmzone.hud;

import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.util.NumberFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Resource counter below the souls, drawn like the bars of the server HUD. Also its entry in the F6 editor. */
public final class ResourceBar implements DraggableOverlay {

	/** Saved position "below the souls", independent of the window size. */
	private static final int AUTO_POSITION = -1;
	private static final int WIDTH = 78;
	private static final int HEIGHT = 16;
	/** Usual distance of the souls bar from the screen center, used until the server HUD was seen. */
	private static final int SOULS_LEFT_OF_CENTER = 174;
	private static final int SOULS_MAX_SHIFT = 16;
	/** Column of the souls bar in the background glyph of the server HUD. */
	private static final int SOULS_COLUMN = 8;
	private static final int SOULS_BOTTOM = 25;
	private static final int GAP = 4;
	/** Left edge of the frame, the icon overlaps it. */
	private static final int FRAME_X = 6;
	private static final int ICON_CENTER = 7;
	/** The skull of the souls bar is 14 pixels wide. */
	private static final float ICON_SCALE = 14 / 16f;
	/** The server HUD centers the souls here. */
	private static final int TEXT_CENTER = 45;
	private static final int TEXT_SPACE = 58;
	private static final int COMBO_X = WIDTH + 3;

	private static final int OUTLINE = 0xFF092634;
	private static final int INNER_SHADOW = 0xFF253942;
	private static final int FILL_TOP = 0xFF304D51;
	private static final int FILL_BOTTOM = 0xFF4A6968;

	private static final long HIT_MS = 260L;

	private final ServerDigits digits = new ServerDigits();
	private long lastHit;
	private String alignedTitle;
	private static int soulsLeftOfCenter = SOULS_LEFT_OF_CENTER;

	/** Follows the server HUD, whose position depends on the width of the boss bar title. */
	void alignTo(String title, Font font) {
		String background = ZeichenUtility.getAincraftHudBackground();
		int index = background.isEmpty() ? -1 : title.indexOf(background);
		if (index < 0 || title.equals(alignedTitle)) {
			return;
		}
		alignedTitle = title;
		// Boss bar titles start at center - width / 2.
		int left = font.width(title) / 2 - font.width(title.substring(0, index)) - SOULS_COLUMN;
		if (Math.abs(left - SOULS_LEFT_OF_CENTER) <= SOULS_MAX_SHIFT) {
			soulsLeftOfCenter = left;
		}
	}

	/** A block arrived. */
	void hit(long now) {
		lastHit = now;
	}

	void reset() {
		lastHit = 0;
		alignedTitle = null;
		digits.reset();
	}

	/** Point the blocks fly to. */
	Vector2f target() {
		return new Vector2f(getX() + ICON_CENTER * scale(), getY() + ICON_CENTER * scale());
	}

	/** @param combo null to hide the combo */
	void render(GuiGraphicsExtractor context, long value, ItemStack icon,
			MultiBreakEffect.Style style, ComboCounter combo, long now) {
		float hit = Math.max(0, 1 - (now - lastHit) / (float) HIT_MS);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(getX(), getY());
		pose.scale(scale(), scale());
		drawFrame(context, style, hit);
		drawIcon(context, icon, 1 + 0.3f * hit);
		drawValue(context, value);
		drawSparks(context, style, hit);
		if (combo != null) {
			pose.translate(COMBO_X, 0);
			ComboDisplay.render(context, digits, combo, 6, now);
		}
		pose.popMatrix();
	}

	/** Same rows and colors as the souls bar, only the frame takes the color of the resource. */
	private static void drawFrame(GuiGraphicsExtractor context, MultiBreakEffect.Style style, float hit) {
		int left = FRAME_X;
		int right = WIDTH;
		context.fill(left, 0, right, HEIGHT, OUTLINE);
		context.fill(left + 1, 1, right - 1, 13, opaque(style.color));
		context.fill(left + 1, 2, right - 2, 12, INNER_SHADOW);
		context.fill(left + 1, 3, right - 3, 8, FILL_TOP);
		context.fill(left + 1, 8, right - 2, 12, FILL_TOP);
		context.fill(left + 1, 8, right - 3, 11, FILL_BOTTOM);
		context.fill(left + 1, 13, right - 1, 15, opaque(style.shade));
		context.fill(left + 4, 14, right - 5, 15, opaque(blend(style.shade, style.color)));
		if (hit > 0) {
			context.fill(left + 1, 1, right - 1, 13, HudGeometry.alpha(style.highlight, hit * 0.45f));
		}
	}

	private static int opaque(int rgb) {
		return 0xFF000000 | rgb;
	}

	private static int blend(int first, int second) {
		return ((first & 0xFEFEFE) >> 1) + ((second & 0xFEFEFE) >> 1);
	}

	private static void drawIcon(GuiGraphicsExtractor context, ItemStack icon, float scale) {
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(ICON_CENTER, HEIGHT / 2f);
		pose.scale(ICON_SCALE * scale, ICON_SCALE * scale);
		context.fakeItem(icon, -8, -8);
		pose.popMatrix();
	}

	private void drawValue(GuiGraphicsExtractor context, long value) {
		String text = value < 0 ? "-" : NumberFormatting.formatNumberWithSeparator(value);
		int width = digits.width(text);
		float fit = Math.min(1, TEXT_SPACE / (float) Math.max(1, width));
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		// The glyphs have an empty column on the left.
		pose.translate(TEXT_CENTER - Math.round((width * fit + 1) / 2), HEIGHT / 2f - 4 * fit);
		pose.scale(fit, fit);
		digits.draw(context, text, 0xFFFFFFFF);
		pose.popMatrix();
	}

	private static void drawSparks(GuiGraphicsExtractor context, MultiBreakEffect.Style style, float hit) {
		if (hit <= 0) {
			return;
		}
		float distance = 6 + 14 * (1 - hit);
		for (int i = 0; i < 8; i++) {
			float angle = (float) (Math.PI * 2 * i / 8);
			HudGeometry.rectangle(context,
					ICON_CENTER + (float) Math.cos(angle) * distance, ICON_CENTER + (float) Math.sin(angle) * distance,
					2.5f * hit, 2.5f * hit, angle, HudGeometry.alpha(style.highlight, hit));
		}
	}

	private static CCLiveUtilitiesConfig config() {
		return CCLiveUtilitiesConfig.HANDLER.instance();
	}

	private static float scale() {
		float scale = config().farmzoneResourceBarScale;
		return scale > 0 ? scale : 1;
	}

	@Override
	public String getOverlayName() {
		return "Farmzone Ressource";
	}

	@Override
	public int getX() {
		int x = config().farmzoneResourceBarX;
		return x != AUTO_POSITION ? x
				: Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2 - soulsLeftOfCenter;
	}

	@Override
	public int getY() {
		int y = config().farmzoneResourceBarY;
		return y != AUTO_POSITION ? y : SOULS_BOTTOM + GAP;
	}

	@Override
	public int getWidth() {
		return Math.round(WIDTH * scale());
	}

	@Override
	public int getHeight() {
		return Math.round(HEIGHT * scale());
	}

	@Override
	public void setPosition(int x, int y) {
		config().farmzoneResourceBarX = Math.max(0, x);
		config().farmzoneResourceBarY = Math.max(0, y);
	}

	@Override
	public void setSize(int width, int height) {
		float scale = ((float) width / WIDTH + (float) height / HEIGHT) / 2;
		config().farmzoneResourceBarScale = Math.max(0.1f, Math.min(5, scale));
	}

	@Override
	public void renderInEditMode(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		render(context, 12345, new ItemStack(Items.OBSIDIAN),
				MultiBreakEffect.Style.ORE, null, System.currentTimeMillis());
		context.outline(getX(), getY(), getWidth(), getHeight(), 0xFFFF0000);
	}

	@Override
	public void savePosition() {
		// The editor saves the config.
	}

	@Override
	public boolean isEnabled() {
		return CCLiveUtilitiesConfig.isModRuntimeEnabled() && isConfigEnabled();
	}

	@Override
	public boolean isConfigEnabled() {
		return config().farmzoneResourceBarEnabled;
	}

	@Override
	public Component getTooltip() {
		return Component.literal("Farmzone Ressource - Bestand der Ressource im aktuellen Biom");
	}

	@Override
	public void resetToDefault() {
		config().farmzoneResourceBarX = AUTO_POSITION;
		config().farmzoneResourceBarY = AUTO_POSITION;
		resetSizeToDefault();
	}

	@Override
	public void resetSizeToDefault() {
		config().farmzoneResourceBarScale = 1;
	}
}
