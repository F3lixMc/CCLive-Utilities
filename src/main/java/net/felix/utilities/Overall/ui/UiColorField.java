package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.Color;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Color field showing a swatch and hex code, opening an HSV/alpha picker popup on click.
 */
public class UiColorField extends AbstractWidget {

    public record Hsv(float h, float s, float v) {
    }

    private enum DragTarget {
        NONE,
        SV,
        HUE,
        ALPHA
    }

    private static final int POPUP_WIDTH = 156;
    private static final int POPUP_PADDING = 6;
    private static final int SV_HEIGHT = 80;
    private static final int HUE_WIDTH = 14;
    private static final int ALPHA_HEIGHT = 12;
    private static final int HEX_HEIGHT = 18;
    private static final int SV_STEP = 3;

    private final boolean allowAlpha;
    private final Consumer<Color> onChange;

    private int argb;
    private float hue;
    private float saturation;
    private float value;
    private int alpha;

    private boolean open;
    private DragTarget dragTarget = DragTarget.NONE;
    private UiTextField hexField;
    private boolean updatingHexFromUser;

    private int popupX;
    private int popupY;
    private int popupHeight;

    public UiColorField(int x, int y, int width, int height,
                        Color initialColor, boolean allowAlpha,
                        Consumer<Color> onChange) {
        super(x, y, width, height, Component.empty());
        this.allowAlpha = allowAlpha;
        this.onChange = onChange;
        setColor(initialColor, false);
    }

    public Color getColor() {
        return new Color(argb, allowAlpha);
    }

    public void setColor(Color color) {
        setColor(color, false);
    }

    public void setColor(Color color, boolean notify) {
        int raw = color == null ? 0xFFFFFFFF : color.getRGB();
        int normalized = allowAlpha ? raw : (0xFF000000 | (raw & 0x00FFFFFF));
        if (!notify && normalized == this.argb && hexField != null) {
            // Keep the dragged hue and saturation: RGB rounding would move the picker markers.
            syncHexField();
            return;
        }
        Hsv hsv = rgbToHsv(normalized);
        this.argb = normalized;
        // Preserve hue when picking black/white/gray so the hue slider does not jump to red.
        if (hsv.s() > 0.0f) {
            this.hue = hsv.h();
        }
        this.saturation = hsv.s();
        this.value = hsv.v();
        this.alpha = allowAlpha ? ((normalized >>> 24) & 0xFF) : 255;
        syncHexField();
        if (notify && onChange != null) {
            onChange.accept(getColor());
        }
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
        dragTarget = DragTarget.NONE;
        if (hexField != null) {
            hexField.setFocused(false);
        }
    }

    /** Converts ARGB {@code 0xAARRGGBB} into HSV ({@code h} in {@code [0, 360)}, {@code s,v} in {@code [0, 1]}). */
    public static Hsv rgbToHsv(int argb) {
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float h = 0.0f;
        if (delta > 0.0f) {
            if (max == r) {
                h = 60.0f * (((g - b) / delta) % 6.0f);
            } else if (max == g) {
                h = 60.0f * (((b - r) / delta) + 2.0f);
            } else {
                h = 60.0f * (((r - g) / delta) + 4.0f);
            }
            if (h < 0.0f) {
                h += 360.0f;
            }
        }
        float s = max == 0.0f ? 0.0f : delta / max;
        return new Hsv(h, s, max);
    }

    /** Converts HSV + alpha {@code [0, 255]} into ARGB {@code 0xAARRGGBB}. */
    public static int hsvToRgb(float h, float s, float v, int alpha) {
        float ch = ((h % 360.0f) + 360.0f) % 360.0f;
        float cs = clamp01(s);
        float cv = clamp01(v);
        int ca = Math.max(0, Math.min(255, alpha));

        float c = cv * cs;
        float x = c * (1.0f - Math.abs((ch / 60.0f) % 2.0f - 1.0f));
        float m = cv - c;
        float rf;
        float gf;
        float bf;
        if (ch < 60.0f) {
            rf = c; gf = x; bf = 0.0f;
        } else if (ch < 120.0f) {
            rf = x; gf = c; bf = 0.0f;
        } else if (ch < 180.0f) {
            rf = 0.0f; gf = c; bf = x;
        } else if (ch < 240.0f) {
            rf = 0.0f; gf = x; bf = c;
        } else if (ch < 300.0f) {
            rf = x; gf = 0.0f; bf = c;
        } else {
            rf = c; gf = 0.0f; bf = x;
        }
        int r = Math.round((rf + m) * 255.0f);
        int g = Math.round((gf + m) * 255.0f);
        int b = Math.round((bf + m) * 255.0f);
        return (ca << 24) | (r << 16) | (g << 8) | b;
    }

    /** Formats ARGB as {@code #RRGGBB} or {@code #RRGGBBAA} (matching YACL ColorController). */
    public static String formatHex(int argb, boolean allowAlpha) {
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        if (!allowAlpha) {
            return String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b);
        }
        int a = (argb >>> 24) & 0xFF;
        return String.format(Locale.ROOT, "#%02X%02X%02X%02X", r, g, b, a);
    }

    /** Parses {@code #RRGGBB} (or {@code #RRGGBBAA} when {@code allowAlpha} is true); returns null if invalid. */
    public static Integer parseHex(String raw, boolean allowAlpha, int fallbackAlpha) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.length() != 6 && !(allowAlpha && trimmed.length() == 8)) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.digit(trimmed.charAt(i), 16) < 0) {
                return null;
            }
        }
        int r = Integer.parseInt(trimmed.substring(0, 2), 16);
        int g = Integer.parseInt(trimmed.substring(2, 4), 16);
        int b = Integer.parseInt(trimmed.substring(4, 6), 16);
        int a = allowAlpha
                ? (trimmed.length() == 8 ? Integer.parseInt(trimmed.substring(6, 8), 16) : (fallbackAlpha & 0xFF))
                : 255;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        int bg = !this.active ? UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.PANEL, 0.5f)
                : (this.isHoveredOrFocused() || open) ? UiTheme.SURFACE_HOVER
                : UiTheme.SURFACE;
        int border = !this.active ? 0xFF252830
                : (open || this.isFocused()) ? UiTheme.ACCENT
                : UiTheme.BORDER;

        context.fill(x, y, x + w, y + h, bg);
        UiPanel.drawBorder(context, x, y, w, h, border);

        int swatchSize = Math.max(8, Math.min(14, h - 4));
        int swatchX = x + 3;
        int swatchY = y + (h - swatchSize) / 2;
        drawSwatch(context, swatchX, swatchY, swatchSize, swatchSize, argb, allowAlpha);

        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            int textX = swatchX + swatchSize + 5;
            int maxTextW = Math.max(0, x + w - 4 - textX);
            String hex = trim(client.font, formatHex(argb, allowAlpha), maxTextW);
            int textY = y + (h - client.font.lineHeight) / 2;
            int textColor = this.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
            context.text(client.font, hex, textX, textY, textColor, false);
        }
    }

    /** Renders the color picker popup on top of screen content when open. */
    public void renderPopup(GuiGraphicsExtractor context, int mouseX, int mouseY, int screenWidth, int screenHeight, float delta) {
        if (!open || !this.active) {
            return;
        }
        updatePopupBounds(screenWidth, screenHeight);

        context.fill(popupX, popupY, popupX + POPUP_WIDTH, popupY + popupHeight, UiTheme.PANEL);
        UiPanel.drawBorder(context, popupX, popupY, POPUP_WIDTH, popupHeight, UiTheme.ACCENT);

        int svX = svX();
        int svY = svY();
        int svW = svWidth();
        drawSvSquare(context, svX, svY, svW, SV_HEIGHT);

        int hueX = hueX();
        drawHueBar(context, hueX, svY, HUE_WIDTH, SV_HEIGHT);

        if (allowAlpha) {
            drawAlphaBar(context, svX, alphaY(), svW + POPUP_PADDING + HUE_WIDTH, ALPHA_HEIGHT);
        }

        int previewY = hexY();
        drawSwatch(context, svX, previewY, HEX_HEIGHT, HEX_HEIGHT, argb, allowAlpha);

        ensureHexField();
        if (hexField != null) {
            hexField.setX(svX + HEX_HEIGHT + POPUP_PADDING);
            hexField.setY(previewY);
            hexField.setWidth(POPUP_WIDTH - POPUP_PADDING * 3 - HEX_HEIGHT);
            hexField.setHeight(HEX_HEIGHT);
            hexField.extractRenderState(context, mouseX, mouseY, delta);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isMouseOver(event.x(), event.y())) {
            playClickSound();
            if (open) {
                close();
            } else {
                openPopup();
            }
            setFocused(true);
            return true;
        }
        return false;
    }

    /** Handles clicks while the picker popup is open; returns true if the click was consumed. */
    public boolean popupMouseClicked(MouseButtonEvent event, int screenWidth, int screenHeight) {
        if (!open) {
            return false;
        }
        updatePopupBounds(screenWidth, screenHeight);
        double mouseX = event.x();
        double mouseY = event.y();

        if (isMouseOver(mouseX, mouseY)) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                playClickSound();
                close();
            }
            return true;
        }
        if (mouseX >= popupX && mouseX < popupX + POPUP_WIDTH && mouseY >= popupY && mouseY < popupY + popupHeight) {
            ensureHexField();
            if (hexField != null && hexField.isMouseOver(mouseX, mouseY)) {
                return hexField.mouseClicked(event, false);
            }
            if (hexField != null) {
                hexField.setFocused(false);
            }
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                int svX = svX();
                int svY = svY();
                int svW = svWidth();
                int hueX = hueX();
                if (inside(mouseX, mouseY, svX, svY, svW, SV_HEIGHT)) {
                    dragTarget = DragTarget.SV;
                    updateSvFromMouse(mouseX, mouseY);
                    return true;
                }
                if (inside(mouseX, mouseY, hueX, svY, HUE_WIDTH, SV_HEIGHT)) {
                    dragTarget = DragTarget.HUE;
                    updateHueFromMouse(mouseY);
                    return true;
                }
                if (allowAlpha && inside(mouseX, mouseY, svX, alphaY(), svW + POPUP_PADDING + HUE_WIDTH, ALPHA_HEIGHT)) {
                    dragTarget = DragTarget.ALPHA;
                    updateAlphaFromMouse(mouseX);
                    return true;
                }
            }
            return true;
        }

        close();
        return true;
    }

    public boolean popupMouseDragged(MouseButtonEvent event) {
        if (!open) {
            return false;
        }
        if (dragTarget == DragTarget.NONE) {
            return hexField != null && hexField.isFocused() && hexField.mouseDragged(event, 0, 0);
        }
        switch (dragTarget) {
            case SV -> updateSvFromMouse(event.x(), event.y());
            case HUE -> updateHueFromMouse(event.y());
            case ALPHA -> updateAlphaFromMouse(event.x());
            case NONE -> {}
        }
        return true;
    }

    public boolean popupMouseReleased(MouseButtonEvent event) {
        if (!open) {
            return false;
        }
        if (dragTarget != DragTarget.NONE) {
            dragTarget = DragTarget.NONE;
            return true;
        }
        return hexField != null && hexField.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (open) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                close();
                return true;
            }
            if (hexField != null && hexField.isFocused()) {
                return hexField.keyPressed(event);
            }
            return true;
        }
        if (this.isFocused() && (event.key() == InputConstants.KEY_RETURN
                || event.key() == InputConstants.KEY_NUMPADENTER
                || event.key() == InputConstants.KEY_SPACE)) {
            playClickSound();
            openPopup();
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (open && hexField != null && hexField.isFocused() && this.active && this.visible) {
            return hexField.charTyped(event);
        }
        return false;
    }

    private void openPopup() {
        open = true;
        dragTarget = DragTarget.NONE;
        ensureHexField();
        syncHexField();
    }

    private void updateSvFromMouse(double mouseX, double mouseY) {
        float s = clamp01((float) ((mouseX - svX()) / svWidth()));
        float v = clamp01(1.0f - (float) ((mouseY - svY()) / SV_HEIGHT));
        this.saturation = s;
        this.value = v;
        applyHsvChange();
    }

    private void updateHueFromMouse(double mouseY) {
        float t = clamp01((float) ((mouseY - svY()) / SV_HEIGHT));
        this.hue = t * 359.9f;
        applyHsvChange();
    }

    private void updateAlphaFromMouse(double mouseX) {
        int barWidth = svWidth() + POPUP_PADDING + HUE_WIDTH;
        float t = clamp01((float) ((mouseX - svX()) / barWidth));
        this.alpha = Math.round(t * 255.0f);
        applyHsvChange();
    }

    private void applyHsvChange() {
        this.argb = hsvToRgb(hue, saturation, value, allowAlpha ? alpha : 255);
        syncHexField();
        if (onChange != null) {
            onChange.accept(getColor());
        }
    }

    private void ensureHexField() {
        if (hexField != null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        hexField = new UiTextField(client.font, 0, 0, 80, HEX_HEIGHT, Component.empty());
        hexField.setMaxLength(allowAlpha ? 9 : 7);
        hexField.setValidator(text -> parseHex(text, allowAlpha, alpha) != null);
        hexField.setResponder(text -> {
            if (updatingHexFromUser) {
                return;
            }
            Integer parsed = parseHex(text, allowAlpha, alpha);
            if (parsed != null) {
                Hsv hsv = rgbToHsv(parsed);
                this.argb = parsed;
                if (hsv.s() > 0.0f) {
                    this.hue = hsv.h();
                }
                this.saturation = hsv.s();
                this.value = hsv.v();
                this.alpha = allowAlpha ? ((parsed >>> 24) & 0xFF) : 255;
                if (onChange != null) {
                    onChange.accept(getColor());
                }
            }
        });
        syncHexField();
    }

    private void syncHexField() {
        if (hexField == null || hexField.isFocused()) {
            return;
        }
        updatingHexFromUser = true;
        hexField.setValue(formatHex(argb, allowAlpha));
        updatingHexFromUser = false;
    }

    private void updatePopupBounds(int screenWidth, int screenHeight) {
        popupHeight = POPUP_PADDING * 2 + SV_HEIGHT + POPUP_PADDING + HEX_HEIGHT
                + (allowAlpha ? ALPHA_HEIGHT + POPUP_PADDING : 0);
        popupX = Math.max(8, Math.min(getX() + getWidth() - POPUP_WIDTH, screenWidth - 8 - POPUP_WIDTH));
        int belowY = getY() + getHeight() + 2;
        if (belowY + popupHeight <= screenHeight - 8) {
            popupY = belowY;
        } else {
            popupY = Math.max(8, getY() - popupHeight - 2);
        }
    }

    private int svX() {
        return popupX + POPUP_PADDING;
    }

    private int svY() {
        return popupY + POPUP_PADDING;
    }

    private int svWidth() {
        return POPUP_WIDTH - POPUP_PADDING * 3 - HUE_WIDTH;
    }

    private int hueX() {
        return svX() + svWidth() + POPUP_PADDING;
    }

    private int alphaY() {
        return svY() + SV_HEIGHT + POPUP_PADDING;
    }

    private int hexY() {
        return allowAlpha ? alphaY() + ALPHA_HEIGHT + POPUP_PADDING : svY() + SV_HEIGHT + POPUP_PADDING;
    }

    private void drawSvSquare(GuiGraphicsExtractor context, int x, int y, int width, int height) {
        for (int py = 0; py < height; py += SV_STEP) {
            int cellH = Math.min(SV_STEP, height - py);
            float v = 1.0f - (py + cellH * 0.5f) / height;
            for (int px = 0; px < width; px += SV_STEP) {
                int cellW = Math.min(SV_STEP, width - px);
                float s = (px + cellW * 0.5f) / width;
                context.fill(x + px, y + py, x + px + cellW, y + py + cellH, hsvToRgb(hue, s, v, 255));
            }
        }
        UiPanel.drawBorder(context, x, y, width, height, UiTheme.BORDER);

        int cx = x + Math.round(saturation * (width - 1));
        int cy = y + Math.round((1.0f - value) * (height - 1));
        context.fill(cx - 3, cy - 3, cx + 4, cy + 4, 0xFF000000);
        context.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFFFFFFF);
        context.fill(cx - 1, cy - 1, cx + 2, cy + 2, hsvToRgb(hue, saturation, value, 255));
    }

    private void drawHueBar(GuiGraphicsExtractor context, int x, int y, int width, int height) {
        for (int py = 0; py < height; py += 2) {
            int segH = Math.min(2, height - py);
            float h = ((py + segH * 0.5f) / height) * 360.0f;
            context.fill(x, y + py, x + width, y + py + segH, hsvToRgb(h, 1.0f, 1.0f, 255));
        }
        UiPanel.drawBorder(context, x, y, width, height, UiTheme.BORDER);
        int markerY = y + Math.round((hue / 360.0f) * (height - 2));
        context.fill(x - 1, markerY - 1, x + width + 1, markerY + 2, 0xFFFFFFFF);
    }

    private void drawAlphaBar(GuiGraphicsExtractor context, int x, int y, int width, int height) {
        drawCheckerboard(context, x, y, width, height, 4);
        int rgb = argb & 0x00FFFFFF;
        for (int px = 0; px < width; px += 2) {
            int segW = Math.min(2, width - px);
            int a = Math.round(((px + segW * 0.5f) / width) * 255.0f);
            context.fill(x + px, y, x + px + segW, y + height, (a << 24) | rgb);
        }
        UiPanel.drawBorder(context, x, y, width, height, UiTheme.BORDER);
        int markerX = x + Math.round((alpha / 255.0f) * (width - 2));
        context.fill(markerX - 1, y - 1, markerX + 2, y + height + 1, 0xFFFFFFFF);
    }

    private static void drawSwatch(GuiGraphicsExtractor context, int x, int y, int width, int height, int argb, boolean allowAlpha) {
        if (allowAlpha) {
            drawCheckerboard(context, x + 1, y + 1, Math.max(0, width - 2), Math.max(0, height - 2), 4);
        }
        context.fill(x + 1, y + 1, x + width - 1, y + height - 1, allowAlpha ? argb : (0xFF000000 | (argb & 0x00FFFFFF)));
        UiPanel.drawBorder(context, x, y, width, height, UiTheme.BORDER);
    }

    private static void drawCheckerboard(GuiGraphicsExtractor context, int x, int y, int width, int height, int cellSize) {
        for (int py = 0; py < height; py += cellSize) {
            int ch = Math.min(cellSize, height - py);
            for (int px = 0; px < width; px += cellSize) {
                int cw = Math.min(cellSize, width - px);
                boolean dark = (((px / cellSize) + (py / cellSize)) & 1) == 0;
                context.fill(x + px, y + py, x + px + cw, y + py + ch, dark ? 0xFF40444E : 0xFF707684);
            }
        }
    }

    private void playClickSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            playDownSound(client.getSoundManager());
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static float clamp01(float value) {
        if (value <= 0.0f) {
            return 0.0f;
        }
        if (value >= 1.0f) {
            return 1.0f;
        }
        return value;
    }

    private static String trim(Font font, String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisW = font.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return font.plainSubstrByWidth(value, maxWidth);
        }
        return font.plainSubstrByWidth(value, maxWidth - ellipsisW) + ellipsis;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
