package net.felix.utilities.Factory.essencefarm;

import java.util.List;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The whole farm plan as a scrollable list left of the wave menu (the MKLevel overlay is on its right).
 */
public final class EssenceFarmWaveMenu {

	private static final int MARGIN = 10;
	private static final int MIN_SPACE = 60;
	private static final int PADDING = EssenceFarmTracker.PADDING;
	private static final int LINE_HEIGHT = EssenceFarmTracker.LINE_HEIGHT;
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
			if (!isShown(screen) || menuX - 2 * MARGIN < MIN_SPACE) {
				drawnScreen = null;
				return;
			}
			draw(context, Minecraft.getInstance(), menuX - 2 * MARGIN, menuY, menuHeight);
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

	private static void draw(GuiGraphicsExtractor context, Minecraft client, int space, int y, int menuHeight) {
		List<EssenceFarmTracker.Line> lines = EssenceFarmTracker.fullLines();
		int width = EssenceFarmTracker.MIN_WIDTH;
		for (EssenceFarmTracker.Line line : lines) {
			width = Math.max(width, client.font.width(line.text()) + PADDING * 3 + SCROLLBAR_WIDTH);
		}
		float scale = Math.min(1.0f, (float) space / width);
		int height = Math.round(menuHeight / scale);
		int rows = Math.max(1, (height - 2 * PADDING) / LINE_HEIGHT);
		firstLine = Math.max(0, Math.min(firstLine, lines.size() - rows));

		boundsX = MARGIN;
		boundsY = y;
		boundsWidth = Math.round(width * scale);
		boundsHeight = menuHeight;

		Matrix3x2fStack matrices = context.pose();
		matrices.pushMatrix();
		matrices.translate(boundsX, boundsY);
		matrices.scale(scale, scale);
		context.fill(0, 0, width, height, 0x80000000);
		context.outline(0, 0, width, height, 0xFFFFFFFF);
		int textY = PADDING;
		for (EssenceFarmTracker.Line line : lines.subList(firstLine, Math.min(lines.size(), firstLine + rows))) {
			context.text(client.font, Component.literal(line.text()), PADDING, textY, line.color(), true);
			textY += LINE_HEIGHT;
		}
		if (lines.size() > rows) {
			drawScrollbar(context, width, height, rows, lines.size());
		}
		matrices.popMatrix();
	}

	private static void drawScrollbar(GuiGraphicsExtractor context, int width, int height, int rows, int total) {
		int x = width - PADDING - SCROLLBAR_WIDTH;
		int track = height - 2 * PADDING;
		int handle = Math.min(track, Math.max(10, track * rows / total));
		int handleY = PADDING + (track - handle) * firstLine / (total - rows);
		context.fill(x, PADDING, x + SCROLLBAR_WIDTH, PADDING + track, 0xFF404040);
		context.fill(x, handleY, x + SCROLLBAR_WIDTH, handleY + handle, 0xFFC0C0C0);
	}
}
