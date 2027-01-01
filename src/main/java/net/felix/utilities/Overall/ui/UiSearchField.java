package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * EditBox wrapper with flat styling, placeholder and clear button.
 */
public class UiSearchField extends EditBox {

    private static final int CLEAR_SIZE = 10;
    private static final int CLEAR_PADDING = 4;
    private static final int TEXT_PADDING_X = 4;

    private final Font font;
    private String placeholder = "";

    public UiSearchField(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        this.font = font;
        this.setBordered(false);
        this.setTextColor(UiTheme.TEXT);
    }

    public UiSearchField setPlaceholder(String placeholder) {
        this.placeholder = placeholder == null ? "" : placeholder;
        return this;
    }

    public String getPlaceholder() {
        return placeholder;
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        context.fill(x, y, x + w, y + h, UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, w, h, this.isFocused() ? UiTheme.ACCENT : UiTheme.BORDER);

        boolean hasClear = hasClearButton();
        int clearX = clearX();
        int clearY = clearY();
        if (hasClear) {
            boolean clearHovered = isClearHovered(mouseX, mouseY);
            int clearColor = clearHovered ? UiTheme.DANGER : UiTheme.TEXT_MUTED;
            drawClear(context, clearX, clearY, clearColor);
        }

        // Render the inner EditBox with horizontal and vertical text inset.
        int oldX = getX();
        int oldY = getY();
        int oldW = getWidth();
        int textX = x + TEXT_PADDING_X;
        int textY = y + Math.max(0, (h - this.font.lineHeight) / 2);
        int textW = Math.max(1, (hasClear ? clearX - CLEAR_PADDING : x + w - TEXT_PADDING_X) - textX);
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
            int placeholderY = y + (h - this.font.lineHeight) / 2;
            context.text(this.font, placeholder, x + TEXT_PADDING_X, placeholderY, UiTheme.TEXT_MUTED, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!this.active || !this.visible) {
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && hasClearButton() && isClearHovered(event.x(), event.y())) {
            setValue("");
            setFocused(true);
            return true;
        }

        int oldX = getX();
        int oldY = getY();
        int oldW = getWidth();
        boolean inFullBox = event.x() >= oldX && event.x() < oldX + oldW && event.y() >= oldY && event.y() < oldY + getHeight();
        if (!inFullBox) {
            return super.mouseClicked(event, doubled);
        }

        int textX = oldX + TEXT_PADDING_X;
        int textY = oldY + Math.max(0, (getHeight() - this.font.lineHeight) / 2);
        int clearLimit = hasClearButton() ? clearX() - CLEAR_PADDING : oldX + oldW - TEXT_PADDING_X;
        int textW = Math.max(1, clearLimit - textX);
        setX(textX);
        setY(textY);
        setWidth(textW);

        boolean handled;
        if (event.x() < textX) {
            // Keep the left padding clickable: focus and move cursor to start.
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
        int clearLimit = hasClearButton() ? clearX() - CLEAR_PADDING : oldX + oldW - TEXT_PADDING_X;
        int textW = Math.max(1, clearLimit - textX);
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

    private boolean hasClearButton() {
        return this.active && getValue() != null && !getValue().isEmpty();
    }

    private int clearX() {
        return getX() + getWidth() - CLEAR_PADDING - CLEAR_SIZE;
    }

    private int clearY() {
        return getY() + (getHeight() - CLEAR_SIZE) / 2;
    }

    private boolean isClearHovered(double mouseX, double mouseY) {
        int cx = clearX();
        int cy = clearY();
        return mouseX >= cx && mouseX < cx + CLEAR_SIZE && mouseY >= cy && mouseY < cy + CLEAR_SIZE;
    }

    private static void drawClear(GuiGraphicsExtractor context, int x, int y, int color) {
        for (int i = 2; i < CLEAR_SIZE - 2; i++) {
            context.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            context.fill(x + i, y + CLEAR_SIZE - 1 - i, x + i + 1, y + CLEAR_SIZE - i, color);
        }
    }

    /**
     * Case-insensitive, umlaut-tolerant matcher. Every whitespace-separated query word must be
     * contained in the candidate in any order. An empty query matches all candidates.
     */
    public static boolean matches(String query, String candidate) {
        String normalizedCandidate = normalize(candidate);
        String normalizedQuery = normalize(query);
        if (normalizedQuery.isEmpty()) {
            return true;
        }
        String[] words = normalizedQuery.split("\\s+");
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!normalizedCandidate.contains(word)) {
                return false;
            }
        }
        return true;
    }

    static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String lower = value.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length() + 8);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            switch (c) {
                case '\u00e4' -> out.append("ae");
                case '\u00f6' -> out.append("oe");
                case '\u00fc' -> out.append("ue");
                case '\u00df' -> out.append("ss");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
