package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Flat button with hover fade, focus outline and keyboard activation.
 */
public class UiButton extends AbstractWidget {

    public enum Variant {
        PRIMARY,
        NORMAL,
        DANGER
    }

    private static final int HOVER_FADE_MS = 120;

    private final Runnable onPress;
    private Variant variant;
    private float hoverProgress;
    private boolean lastHovered;
    private long lastChangeMs;

    public UiButton(int x, int y, int width, int height, Component message, Variant variant, Runnable onPress) {
        super(x, y, width, height, message);
        this.variant = variant == null ? Variant.NORMAL : variant;
        this.onPress = onPress;
        this.lastChangeMs = Util.getMillis();
    }

    public UiButton setVariant(Variant variant) {
        this.variant = variant == null ? Variant.NORMAL : variant;
        return this;
    }

    public Variant getVariant() {
        return variant;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        updateHoverProgress();

        int base = baseColor();
        int hoveredColor = hoverColor();
        int bg = UiTheme.lerpColor(base, hoveredColor, hoverProgress);
        if (!this.active) {
            bg = UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.PANEL, 0.5f);
        }

        context.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), bg);
        UiPanel.drawBorder(context, getX(), getY(), getWidth(), getHeight(), this.active ? UiTheme.BORDER : 0xFF252830);

        if (this.isFocused() && this.active) {
            UiPanel.drawBorder(context, getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, UiTheme.ACCENT);
        }

        int textColor = this.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            int maxWidth = Math.max(0, getWidth() - 6);
            int messageWidth = client.font.width(getMessage());
            int textY = getY() + (getHeight() - client.font.lineHeight) / 2;
            if (messageWidth <= maxWidth) {
                int textX = getX() + (getWidth() - messageWidth) / 2;
                context.text(client.font, getMessage(), textX, textY, textColor, false);
            } else if (maxWidth > 0) {
                String raw = getMessage().getString();
                String ellipsis = "...";
                int ellipsisWidth = client.font.width(ellipsis);
                String trimmed = maxWidth <= ellipsisWidth
                        ? client.font.plainSubstrByWidth(raw, maxWidth)
                        : client.font.plainSubstrByWidth(raw, maxWidth - ellipsisWidth) + ellipsis;
                int textX = getX() + (getWidth() - client.font.width(trimmed)) / 2;
                context.text(client.font, trimmed, textX, textY, textColor, false);
            }
        }
    }

    private void updateHoverProgress() {
        boolean hovered = this.isHoveredOrFocused() && this.active;
        long now = Util.getMillis();
        if (hovered != lastHovered) {
            float current = currentHoverProgress(now);
            hoverProgress = current;
            lastHovered = hovered;
            lastChangeMs = now;
        }
        hoverProgress = currentHoverProgress(now);
    }

    private float currentHoverProgress(long now) {
        long elapsed = Math.max(0L, now - lastChangeMs);
        float t = UiTheme.easeOutCubic(elapsed, HOVER_FADE_MS);
        return lastHovered ? t : 1.0f - t;
    }

    private int baseColor() {
        return switch (variant) {
            case PRIMARY -> UiTheme.ACCENT;
            case DANGER -> UiTheme.DANGER;
            case NORMAL -> UiTheme.SURFACE;
        };
    }

    private int hoverColor() {
        return switch (variant) {
            case PRIMARY -> UiTheme.ACCENT_HOVER;
            case DANGER -> 0xFFEF6A63;
            case NORMAL -> UiTheme.SURFACE_HOVER;
        };
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isMouseOver(event.x(), event.y())) {
            playClickSound();
            if (onPress != null) {
                onPress.run();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!this.active || !this.visible || !this.isFocused()) {
            return false;
        }
        if (event.key() == InputConstants.KEY_RETURN
            || event.key() == InputConstants.KEY_NUMPADENTER
            || event.key() == InputConstants.KEY_SPACE) {
            playClickSound();
            if (onPress != null) {
                onPress.run();
            }
            return true;
        }
        return false;
    }

    private void playClickSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            playDownSound(client.getSoundManager());
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
