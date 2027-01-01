package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.math.BigDecimal;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * Flat slider with step snapping, keyboard stepping, and double-click typed entry.
 */
public class UiSlider extends AbstractWidget {

    private static final long DOUBLE_CLICK_MS = 320L;
    private static final int THUMB_WIDTH = 3;
    private static final int TRACK_INSET_X = 4;

    private final double min;
    private final double max;
    private final double step;
    private final DoubleFunction<String> formatter;
    private final DoubleConsumer onChange;

    private double value;
    private boolean dragging;
    private boolean editing;
    private UiTextField editBox;
    private long lastClickMs;
    private double lastClickX;

    public UiSlider(int x, int y, int width, int height,
                    double min, double max, double step, double initialValue,
                    DoubleFunction<String> formatter,
                    DoubleConsumer onChange) {
        super(x, y, width, height, Component.empty());
        this.min = min;
        this.max = Math.max(min, max);
        this.step = step;
        this.formatter = formatter;
        this.onChange = onChange;
        this.value = snapToStep(initialValue, this.min, this.max, this.step);
    }

    public double getValue() {
        return value;
    }

    public void setValue(double value) {
        setValue(value, false);
    }

    public void setValue(double value, boolean notify) {
        double snapped = snapToStep(value, min, max, step);
        boolean changed = Double.compare(this.value, snapped) != 0;
        this.value = snapped;
        if (changed && notify && onChange != null) {
            onChange.accept(this.value);
        }
    }

    public boolean isEditing() {
        return editing;
    }

    public boolean cancelEditing() {
        if (!editing) {
            return false;
        }
        editing = false;
        if (editBox != null) {
            editBox.setFocused(false);
        }
        return true;
    }

    /** Clamps {@code value} into {@code [min, max]}. */
    public static double clamp(double value, double min, double max) {
        if (max <= min) {
            return min;
        }
        if (Double.isNaN(value)) {
            return min;
        }
        if (value <= min) {
            return min;
        }
        if (value >= max) {
            return max;
        }
        return value;
    }

    /** Clamps {@code value} into {@code [min, max]} and snaps it to the nearest {@code step} from {@code min}. */
    public static double snapToStep(double value, double min, double max, double step) {
        if (max <= min) {
            return min;
        }
        double clamped = clamp(value, min, max);
        if (step <= 0.0 || !Double.isFinite(step)) {
            return clamped;
        }
        long steps = Math.round((clamped - min) / step);
        double snapped = BigDecimal.valueOf(min)
                .add(BigDecimal.valueOf(step).multiply(BigDecimal.valueOf(steps)))
                .doubleValue();
        return clamp(snapped, min, max);
    }

    /** Maps {@code value} in {@code [min, max]} to {@code [0, 1]}. */
    public static double valueToRatio(double value, double min, double max) {
        if (max <= min) {
            return 0.0;
        }
        return clamp((value - min) / (max - min), 0.0, 1.0);
    }

    /** Maps a normalized {@code ratio} in {@code [0, 1]} to a snapped value in {@code [min, max]}. */
    public static double ratioToValue(double ratio, double min, double max, double step) {
        if (max <= min) {
            return min;
        }
        double clampedRatio = clamp(ratio, 0.0, 1.0);
        return snapToStep(min + clampedRatio * (max - min), min, max, step);
    }

    /** Parses a user-entered number accepting both dot and comma decimal separators. */
    public static Double parseTypedNumber(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().replace(',', '.');
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(trimmed);
            return Double.isFinite(parsed) ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Formats a number cleanly for inline editing without unit suffixes. */
    public static String formatPlainNumber(double value, double min, double step) {
        if (step >= 1.0 && Math.rint(step) == step && Math.rint(min) == min) {
            return Long.toString(Math.round(value));
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (editing && editBox != null) {
            syncEditBoxBounds();
            editBox.extractRenderState(context, mouseX, mouseY, delta);
            return;
        }

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        int bg = this.active ? UiTheme.SURFACE : UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.PANEL, 0.5f);
        context.fill(x, y, x + w, y + h, bg);

        double ratio = valueToRatio(value, min, max);
        int innerLeft = x + 1;
        int innerWidth = Math.max(0, w - 2);
        int fillWidth = (int) Math.round(innerWidth * ratio);
        if (fillWidth > 0) {
            int fillColor = this.active
                    ? UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.ACCENT, this.isHoveredOrFocused() || dragging ? 0.52f : 0.38f)
                    : UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.BORDER, 0.6f);
            context.fill(innerLeft, y + 1, innerLeft + fillWidth, y + h - 1, fillColor);
            int railColor = this.active ? UiTheme.ACCENT : UiTheme.TEXT_MUTED;
            context.fill(innerLeft, y + h - 3, innerLeft + fillWidth, y + h - 1, railColor);
        }

        int trackSpan = Math.max(1, w - TRACK_INSET_X * 2 - THUMB_WIDTH);
        int thumbX = x + TRACK_INSET_X + (int) Math.round(trackSpan * ratio);
        int thumbColor = !this.active ? UiTheme.TEXT_MUTED
                : (dragging || this.isHoveredOrFocused()) ? UiTheme.ACCENT_HOVER : UiTheme.TEXT;
        context.fill(thumbX, y + 3, thumbX + THUMB_WIDTH, y + h - 3, thumbColor);

        int border = !this.active ? 0xFF252830
                : this.isFocused() ? UiTheme.ACCENT
                : (this.isHovered() || dragging) ? UiTheme.ACCENT_HOVER
                : UiTheme.BORDER;
        UiPanel.drawBorder(context, x, y, w, h, border);

        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            String label = formatter != null ? formatter.apply(value) : formatPlainNumber(value, min, step);
            int maxLabelWidth = Math.max(0, w - 8);
            String shown = trim(client.font, label, maxLabelWidth);
            int textX = x + (w - client.font.width(shown)) / 2;
            int textY = y + (h - client.font.lineHeight) / 2;
            int textColor = this.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
            context.text(client.font, shown, textX, textY, textColor, true);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (editing && editBox != null) {
            syncEditBoxBounds();
            if (editBox.isMouseOver(event.x(), event.y())) {
                return editBox.mouseClicked(event, doubled);
            }
            commitEdit();
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isMouseOver(event.x(), event.y())) {
            long now = Util.getMillis();
            boolean isDouble = doubled || (now - lastClickMs <= DOUBLE_CLICK_MS && Math.abs(event.x() - lastClickX) <= 4.0);
            lastClickMs = now;
            lastClickX = event.x();
            if (isDouble) {
                startEditing();
                return true;
            }
            dragging = true;
            setFocused(true);
            applyMouseX(event.x());
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (editing && editBox != null) {
            syncEditBoxBounds();
            return editBox.mouseDragged(event, deltaX, deltaY);
        }
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.active) {
            applyMouseX(event.x());
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (editing && editBox != null) {
            return editBox.mouseReleased(event);
        }
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            dragging = false;
            playClickSound();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!this.active || !this.visible || editing || !isMouseOver(mouseX, mouseY) || vertical == 0.0) {
            return false;
        }
        // Only hijack wheel when Shift/Ctrl is held so normal scrolling still scrolls the list.
        boolean modifier = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (!modifier) {
            return false;
        }
        double delta = (vertical > 0 ? 1.0 : -1.0) * effectiveStep();
        setValue(value + delta, true);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (editing && editBox != null) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                cancelEditing();
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                commitEdit();
                return true;
            }
            return editBox.keyPressed(event);
        }
        if (!this.isFocused()) {
            return false;
        }
        double deltaStep = effectiveStep();
        if ((event.modifiers() & InputConstants.MOD_SHIFT) != 0) {
            deltaStep *= 10.0;
        }
        if (event.isLeft()) {
            setValue(value - deltaStep, true);
            return true;
        }
        if (event.isRight()) {
            setValue(value + deltaStep, true);
            return true;
        }
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            startEditing();
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editing && editBox != null && this.active && this.visible) {
            return editBox.charTyped(event);
        }
        return false;
    }

    @Override
    public void setFocused(boolean focused) {
        boolean wasFocused = this.isFocused();
        super.setFocused(focused);
        if (wasFocused && !focused && editing) {
            commitEdit();
        }
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (dragging) {
            return true;
        }
        return mouseX >= getX() && mouseX < getX() + getWidth()
                && mouseY >= getY() && mouseY < getY() + getHeight();
    }

    private void startEditing() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        dragging = false;
        editing = true;
        if (editBox == null) {
            editBox = new UiTextField(client.font, getX(), getY(), getWidth(), getHeight(), Component.empty());
            editBox.setValidator(text -> {
                Double parsed = parseTypedNumber(text);
                return parsed != null && parsed >= min && parsed <= max;
            });
            editBox.setOnCommit(this::commitEdit);
        }
        syncEditBoxBounds();
        editBox.setValue(formatPlainNumber(value, min, step));
        editBox.setFocused(true);
        editBox.moveCursorToEnd(false);
        editBox.setHighlightPos(0);
        setFocused(true);
    }

    private void commitEdit() {
        if (!editing) {
            return;
        }
        editing = false;
        if (editBox != null) {
            Double parsed = parseTypedNumber(editBox.getValue());
            if (parsed != null) {
                setValue(parsed, true);
            }
            editBox.setFocused(false);
        }
    }

    private void syncEditBoxBounds() {
        if (editBox == null) {
            return;
        }
        editBox.setX(getX());
        editBox.setY(getY());
        editBox.setWidth(getWidth());
        editBox.setHeight(getHeight());
        editBox.active = this.active;
        editBox.visible = this.visible;
    }

    private void applyMouseX(double mouseX) {
        int trackLeft = getX() + TRACK_INSET_X;
        int trackSpan = Math.max(1, getWidth() - TRACK_INSET_X * 2);
        double ratio = (mouseX - trackLeft) / (double) trackSpan;
        setValue(ratioToValue(ratio, min, max, step), true);
    }

    private double effectiveStep() {
        if (step > 0.0 && Double.isFinite(step)) {
            return step;
        }
        return max > min ? (max - min) / 100.0 : 1.0;
    }

    private void playClickSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            playDownSound(client.getSoundManager());
        }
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
