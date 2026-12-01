package net.felix.utilities.Factory.essencefarm;

import java.util.List;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The whole farm plan as a scrollable list left of the wave menu (the MKLevel overlay is on its right).
 */
public final class EssenceFarmWaveMenu {

	/** Gap to the menu: the leaves of its background picture stick out of the container. */
	private static final int MENU_GAP = 18;
	private static final int SCREEN_MARGIN = 4;
	private static final int MIN_SPACE = 60;
	private static final int PADDING = 6;
	private static final int HEADER_HEIGHT = 20;
	private static final int ROW_HEIGHT = 13;
	private static final int TITLE_GAP = 16;
	private static final String TITLE = "Essenzen-Farmplan";

	// Same palette as the flat dark menus.
	private static final int PANEL = 0xF0141519;
	private static final int SURFACE = 0xFF1C1E24;
	private static final int SURFACE_CURRENT = 0xFF1F2B42;
	private static final int BORDER = 0xFF2E323C;
	private static final int TEXT = 0xFFE8EAED;
	private static final int TEXT_MUTED = 0xFF9AA0AC;
	private static final int ACCENT = 0xFF4C8DFF;
	private static final int PROGRESS = 0xFF3FB950;

	private static final int SCROLLBAR_WIDTH = 4;
	private static final int SCROLL_LINES = 3;
	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities");

	private static boolean errorLogged;
	private static int firstLine;
	/** Bounds of the last drawn list on the screen; only valid while {@link #drawnScreen} is open. */
	private static Screen drawnScreen;
	private static int boundsX;
	private static int boundsY;
	private static int boundsWidth;
	private static int boundsHeight;

	private EssenceFarmWaveMenu() {
	}

	public static void render(GuiGraphicsExtractor context, AbstractContainerScreen<?> screen,
			int menuX, int menuY, int menuHeight) {
		try {
			if (!isShown(screen) || menuX - MENU_GAP - SCREEN_MARGIN < MIN_SPACE) {
				drawnScreen = null;
				return;
			}
			draw(context, Minecraft.getInstance(), menuX - MENU_GAP, menuY, menuHeight);
			drawnScreen = screen;
		} catch (RuntimeException e) {
			drawnScreen = null;
			if (!errorLogged) {
				errorLogged = true;
				LOGGER.error("[EssenceFarm] Wave menu list failed", e);
			}
		}
	}

	/** Scrolls the list if the mouse (in GUI coordinates) is over it. */
	public static boolean mouseScrolled(double mouseX, double mouseY, double vertical) {
		if (drawnScreen == null || Minecraft.getInstance().gui.screen() != drawnScreen
				|| mouseX < boundsX || mouseX >= boundsX + boundsWidth
				|| mouseY < boundsY || mouseY >= boundsY + boundsHeight) {
			return false;
		}
		firstLine -= (int) Math.signum(vertical) * SCROLL_LINES;
		return true;
	}

	private static boolean isShown(AbstractContainerScreen<?> screen) {
		return CCLiveUtilitiesConfig.isModRuntimeEnabled()
				&& CCLiveUtilitiesConfig.HANDLER.instance().essenceFarmWaveMenuList
				&& ZeichenUtility.containsWavesUiBackground(screen.getTitle().getString());
	}

	private static void draw(GuiGraphicsExtractor context, Minecraft client, int right, int y, int menuHeight) {
		List<EssenceFarmTracker.Line> lines = EssenceFarmTracker.fullLines();
		Font font = client.font;
		String duration = EssenceFarmTracker.fullDuration();
		int width = contentWidth(font, lines, duration);
		float scale = Math.min(1.0f, (float) (right - SCREEN_MARGIN) / width);
		int height = Math.round(menuHeight / scale);
		int listTop = HEADER_HEIGHT + PADDING / 2;
		int rows = Math.max(1, (height - listTop - PADDING / 2) / ROW_HEIGHT);
		firstLine = Math.max(0, Math.min(firstLine, lines.size() - rows));

		boundsWidth = Math.round(width * scale);
		boundsHeight = menuHeight;
		boundsX = right - boundsWidth;
		boundsY = y;

		Matrix3x2fStack matrices = context.pose();
		matrices.pushMatrix();
		matrices.translate(boundsX, boundsY);
		matrices.scale(scale, scale);
		context.fill(0, 0, width, height, PANEL);
		context.fill(0, 0, width, HEADER_HEIGHT, SURFACE);
		context.fill(0, HEADER_HEIGHT - 1, width, HEADER_HEIGHT, BORDER);
		context.outline(0, 0, width, height, BORDER);
		context.text(font, TITLE, PADDING, 6, TEXT, false);
		context.text(font, duration, width - PADDING - font.width(duration), 6, ACCENT, false);

		int rowRight = width - PADDING - SCROLLBAR_WIDTH - 2;
		int rowY = listTop;
		for (EssenceFarmTracker.Line line : lines.subList(firstLine, Math.min(lines.size(), firstLine + rows))) {
			drawRow(context, font, line, rowY, rowRight);
			rowY += ROW_HEIGHT;
		}
		if (lines.size() > rows) {
			drawScrollbar(context, width, listTop, rows * ROW_HEIGHT, rows, lines.size());
		}
		matrices.popMatrix();
	}

	private static int contentWidth(Font font, List<EssenceFarmTracker.Line> lines, String duration) {
		int width = Math.max(EssenceFarmTracker.MIN_WIDTH,
				font.width(TITLE) + TITLE_GAP + font.width(duration) + PADDING * 2);
		for (EssenceFarmTracker.Line line : lines) {
			width = Math.max(width, font.width(line.text()) + PADDING * 3 + SCROLLBAR_WIDTH + 2);
		}
		return width;
	}

	/** Waves are cards, the current one has an accent bar; essences have a thin progress bar below the text. */
	private static void drawRow(GuiGraphicsExtractor context, Font font, EssenceFarmTracker.Line line, int y, int right) {
		int left = PADDING / 2;
		int bottom = y + ROW_HEIGHT - 1;
		int color = line.color();
		switch (line.kind()) {
			case WAVE -> context.fill(left, y, right, bottom, SURFACE);
			case CURRENT_WAVE -> {
				context.fill(left, y, right, bottom, SURFACE_CURRENT);
				context.fill(left, y, left + 2, bottom, ACCENT);
				color = TEXT;
			}
			case ESSENCE -> {
				int barLeft = PADDING + font.width("  ");
				context.fill(barLeft, bottom - 1, right, bottom, BORDER);
				context.fill(barLeft, bottom - 1, barLeft + Math.round((right - barLeft) * line.progress()), bottom, PROGRESS);
				color = line.progress() >= 1f ? PROGRESS : TEXT_MUTED;
			}
			case INFO -> {
			}
		}
		context.text(font, line.text(), PADDING, y + 2, color, false);
	}

	private static void drawScrollbar(GuiGraphicsExtractor context, int width, int top, int track, int rows, int total) {
		int x = width - PADDING / 2 - SCROLLBAR_WIDTH;
		int handle = Math.min(track, Math.max(12, track * rows / total));
		int handleY = top + (track - handle) * firstLine / (total - rows);
		context.fill(x, top, x + SCROLLBAR_WIDTH, top + track, SURFACE);
		context.fill(x, handleY, x + SCROLLBAR_WIDTH, handleY + handle, ACCENT);
	}
}
