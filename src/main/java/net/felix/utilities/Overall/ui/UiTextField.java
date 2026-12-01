package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Predicate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * EditBox wrapper matching the flat dark UI kit with optional validation and commit callback.
 */
public class UiTextField extends EditBox {

    private static final int TEXT_PADDING_X = 4;

    private final Font font;
    private String placeholder = "";
    private Predicate<String> validator;
    private Runnable onCommit;
    private boolean valid = true;

    public UiTextField(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        this.font = font;
        this.setBordered(false);
        this.setMaxLength(256);
        this.setTextColor(UiTheme.TEXT);
        this.setTextColorUneditable(UiTheme.TEXT_MUTED);
    }

    public UiTextField setPlaceholder(String placeholder) {
        this.placeholder = placeholder == null ? "" : placeholder;
        return this;
    }

    public UiTextField setValidator(Predicate<String> validator) {
        this.validator = validator;
        revalidate(getValue());
        return this;
    }

    public UiTextField setOnCommit(Runnable onCommit) {
        this.onCommit = onCommit;
        return this;
    }

    public boolean isValid() {
        return valid;
    }

    public void revalidate(String value) {
        this.valid = validator == null || validator.test(value == null ? "" : value);
    }

    @Override
    public void setValue(String value) {
        super.setValue(value);
        revalidate(value);
    }

    @Override
    public void setFocused(boolean focused) {
        boolean wasFocused = this.isFocused();
        super.setFocused(focused);
        if (wasFocused && !focused && onCommit != null) {
            onCommit.run();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.active && this.visible && this.isFocused()
                && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            if (onCommit != null) {
                onCommit.run();
                return true;
            }
        }
        boolean handled = super.keyPressed(event);
        revalidate(getValue());
        return handled;
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        revalidate(getValue());

        int bg = this.active ? UiTheme.SURFACE : UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.PANEL, 0.5f);
        int border = !this.active ? 0xFF252830
                : !valid ? UiTheme.DANGER
                : this.isFocused() ? UiTheme.ACCENT
                : UiTheme.BORDER;

        context.fill(x, y, x + w, y + h, bg);
        UiPanel.drawBorder(context, x, y, w, h, border);

        int oldX = getX();
        int oldY = getY();
        int oldW = getWidth();
        int textX = x + TEXT_PADDING_X;
        int textY = y + Math.max(0, (h - this.font.lineHeight) / 2);
        int textW = Math.max(1, w - TEXT_PADDING_X * 2);
        setX(textX);
        setY(textY);
        setWidth(textW);
        context.enableScissor(textX, y + 1, textX + textW, y + h - 1);
        super.extractWidgetRenderState(context, mouseX, mouseY, delta);
        context.disableScissor();
        setX(oldX);
        setY(oldY);
        setWidth(oldW);

        if (getValue().isEmpty() && !this.isFocused() && placeholder != null && !placeholder.isEmpty()) {
            String trimmed = this.font.plainSubstrByWidth(placeholder, textW);
            int placeholderY = y + (h - this.font.lineHeight) / 2;
            context.text(this.font, trimmed, textX, placeholderY, UiTheme.TEXT_MUTED, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!this.active || !this.visible) {
            return false;
        }
        int oldX = getX();
        int oldY = getY();
        int oldW = getWidth();
        boolean inFullBox = event.x() >= oldX && event.x() < oldX + oldW
                && event.y() >= oldY && event.y() < oldY + getHeight();
        if (!inFullBox) {
            return super.mouseClicked(event, doubled);
        }

        int textX = oldX + TEXT_PADDING_X;
        int textY = oldY + Math.max(0, (getHeight() - this.font.lineHeight) / 2);
        int textW = Math.max(1, oldW - TEXT_PADDING_X * 2);
        setX(textX);
        setY(textY);
        setWidth(textW);

        boolean handled;
        if (event.x() < textX) {
            setFocused(true);
            setCursorPosition(0);
            setHighlightPos(0);
            handled = true;
        } else {
            handled = super.mouseClicked(event, doubled);
        }
        setX(oldX);
        setY(oldY);
        setWidth(oldW);
        return handled;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        int oldX = getX();
        int oldY = getY();
        int oldW = getWidth();
        int textX = oldX + TEXT_PADDING_X;
        int textY = oldY + Math.max(0, (getHeight() - this.font.lineHeight) / 2);
        int textW = Math.max(1, oldW - TEXT_PADDING_X * 2);
        setX(textX);
        setY(textY);
        setWidth(textW);
        boolean handled = super.mouseDragged(event, deltaX, deltaY);
        setX(oldX);
        setY(oldY);
        setWidth(oldW);
        return handled;
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return this.active && this.visible
                && mouseX >= getX() && mouseX < getX() + getWidth()
                && mouseY >= getY() && mouseY < getY() + getHeight();
    }
}
