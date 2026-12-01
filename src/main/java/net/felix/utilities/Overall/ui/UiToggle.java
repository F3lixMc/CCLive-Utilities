package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Consumer;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Flat toggle switch with a time-based sliding knob animation.
 */
public class UiToggle extends AbstractWidget {

    private static final int ANIMATION_MS = 120;
    private static final int TRACK_WIDTH = 28;
    private static final int TRACK_HEIGHT = 14;

    private boolean value;
    private float knobProgress;
    private boolean lastValue;
    private long lastChangeMs;
    private final Consumer<Boolean> onChange;

    public UiToggle(int x, int y, int width, int height, Component message, boolean initialValue, Consumer<Boolean> onChange) {
        super(x, y, width, height, message);
        this.value = initialValue;
        this.lastValue = initialValue;
        this.knobProgress = initialValue ? 1.0f : 0.0f;
        // Start settled so newly created toggles do not animate on construction.
        this.lastChangeMs = 0L;
        this.onChange = onChange;
    }

    public boolean getValue() {
        return value;
    }

    public void setValue(boolean value) {
        setValue(value, false);
    }

    public void setValue(boolean value, boolean notify) {
        if (this.value == value) {
            return;
        }
        this.value = value;
        this.lastValue = value;
        this.lastChangeMs = Util.getMillis();
        if (notify && onChange != null) {
            onChange.accept(this.value);
        }
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        updateProgress();

        Minecraft client = Minecraft.getInstance();
        int trackX = getX() + getWidth() - TRACK_WIDTH;
        int trackY = getY() + (getHeight() - TRACK_HEIGHT) / 2;

        int trackColor = UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.ACCENT, knobProgress);
        if (!this.active) {
            trackColor = UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.BORDER, 0.7f);
        }
        context.fill(trackX, trackY, trackX + TRACK_WIDTH, trackY + TRACK_HEIGHT, trackColor);
        UiPanel.drawBorder(context, trackX, trackY, TRACK_WIDTH, TRACK_HEIGHT, this.active ? UiTheme.BORDER : 0xFF252830);

        int knobSize = TRACK_HEIGHT - 4;
        int knobTravel = TRACK_WIDTH - 4 - knobSize;
        int knobX = trackX + 2 + Math.round(knobTravel * knobProgress);
        int knobY = trackY + 2;
        int knobColor = this.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        context.fill(knobX, knobY, knobX + knobSize, knobY + knobSize, knobColor);

        if (this.isFocused() && this.active) {
            UiPanel.drawBorder(context, getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, UiTheme.ACCENT);
        }

        if (client != null) {
            int textColor = this.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
            int labelWidth = Math.max(0, getWidth() - TRACK_WIDTH - UiTheme.GAP);
            String label = client.font.plainSubstrByWidth(getMessage().getString(), labelWidth);
            int textY = getY() + (getHeight() - client.font.lineHeight) / 2;
            context.text(client.font, label, getX(), textY, textColor, false);
        }
    }

    private void updateProgress() {
        if (lastValue != value) {
            lastValue = value;
            lastChangeMs = Util.getMillis();
        }
        long elapsed = Math.max(0L, Util.getMillis() - lastChangeMs);
        float t = UiTheme.easeOutCubic(elapsed, ANIMATION_MS);
        float target = value ? 1.0f : 0.0f;
        float from = value ? 0.0f : 1.0f;
        knobProgress = from + (target - from) * t;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isMouseOver(event.x(), event.y())) {
            toggle();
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
            toggle();
            return true;
        }
        return false;
    }

    private void toggle() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            playDownSound(client.getSoundManager());
        }
        value = !value;
        lastValue = value;
        lastChangeMs = Util.getMillis();
        if (onChange != null) {
            onChange.accept(value);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
