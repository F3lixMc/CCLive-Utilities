package net.felix.utilities.Overall.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Flat panel chrome: dimmed backdrop, bordered panel, title bar and close button.
 */
public final class UiPanel {

    public static final int TITLE_BAR_HEIGHT = 24;
    public static final int CLOSE_SIZE = 12;

    private UiPanel() {
    }

    /** Returns a panel size that fits within the screen with a 16px margin. */
    public static int fitSize(int preferred, int screenSize) {
        return Math.min(preferred, Math.max(0, screenSize - 16));
    }

    /** Returns the centered panel origin for the given panel and screen size. */
    public static int centeredOrigin(int screenSize, int panelSize) {
        return (screenSize - panelSize) / 2;
    }

    public static void drawBackdrop(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
        context.fill(0, 0, screenWidth, screenHeight, UiTheme.BACKDROP);
    }

    public static void drawPanel(GuiGraphicsExtractor context, Font font, String title,
                                 int x, int y, int width, int height,
                                 int mouseX, int mouseY) {
        context.fill(x, y, x + width, y + height, UiTheme.PANEL);
        drawBorder(context, x, y, width, height, UiTheme.BORDER);

        int titleBarBottom = y + TITLE_BAR_HEIGHT;
        context.fill(x + 1, y + 1, x + width - 1, titleBarBottom, UiTheme.SURFACE);
        context.fill(x + 1, titleBarBottom - 1, x + width - 1, titleBarBottom, UiTheme.BORDER);

        if (title != null && !title.isBlank()) {
            int maxTitleWidth = Math.max(0, width - UiTheme.PADDING * 2 - CLOSE_SIZE - UiTheme.GAP);
            String trimmed = trim(font, title, maxTitleWidth);
            context.text(font, trimmed, x + UiTheme.PADDING, y + 8, UiTheme.TEXT, false);
        }

        drawCloseButton(context, closeX(x, width), closeY(y), mouseX, mouseY);
    }

    public static void drawBorder(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + 1, color);
        context.fill(x, y + height - 1, x + width, y + height, color);
        context.fill(x, y + 1, x + 1, y + height - 1, color);
        context.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public static int closeX(int panelX, int panelWidth) {
        return panelX + panelWidth - UiTheme.PADDING - CLOSE_SIZE;
    }

    public static int closeY(int panelY) {
        return panelY + (TITLE_BAR_HEIGHT - CLOSE_SIZE) / 2;
    }

    public static boolean isCloseHovered(int panelX, int panelY, int panelWidth, double mouseX, double mouseY) {
        int cx = closeX(panelX, panelWidth);
        int cy = closeY(panelY);
        return mouseX >= cx && mouseX < cx + CLOSE_SIZE && mouseY >= cy && mouseY < cy + CLOSE_SIZE;
    }

    private static void drawCloseButton(GuiGraphicsExtractor context, int x, int y, int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseX < x + CLOSE_SIZE && mouseY >= y && mouseY < y + CLOSE_SIZE;
        int color = hovered ? UiTheme.DANGER : UiTheme.TEXT_MUTED;
        // Draw an X as two diagonal lines.
        for (int i = 2; i < CLOSE_SIZE - 2; i++) {
            int px = x + i;
            int py = y + i;
            int pyInv = y + CLOSE_SIZE - 1 - i;
            context.fill(px, py, px + 1, py + 1, color);
            context.fill(px, pyInv, px + 1, pyInv + 1, color);
            // Thicken the cross slightly for readability.
            context.fill(px + 1, py, px + 2, py + 1, color);
            context.fill(px + 1, pyInv, px + 2, pyInv + 1, color);
        }
    }

    private static String trim(Font font, String value, int width) {
        if (value == null || width <= 0) {
            return "";
        }
        if (font.width(value) <= width) {
            return value;
        }
        String ellipsis = "...";
        return font.plainSubstrByWidth(value, Math.max(0, width - font.width(ellipsis))) + ellipsis;
    }
}
