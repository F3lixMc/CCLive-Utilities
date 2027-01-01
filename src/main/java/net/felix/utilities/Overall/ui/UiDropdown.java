package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Flat dropdown control with an overlay option list popup.
 */
public class UiDropdown extends AbstractWidget {

    private static final int ITEM_HEIGHT = 18;
    private static final int MAX_VISIBLE_ITEMS = 7;
    private static final int CHEVRON_AREA = 14;

    private final Supplier<List<String>> itemsSupplier;
    private final IntConsumer onSelect;
    private final UiScrollArea popupScroll = new UiScrollArea();

    private List<String> cachedItems = List.of();
    private int selectedIndex;
    private String displayText;
    private boolean open;
    private boolean textTrimmed;

    private int popupX;
    private int popupY;
    private int popupWidth;
    private int popupHeight;

    public UiDropdown(int x, int y, int width, int height,
                      Supplier<List<String>> itemsSupplier,
                      int selectedIndex,
                      String initialDisplayText,
                      IntConsumer onSelect) {
        super(x, y, width, height, Component.empty());
        this.itemsSupplier = itemsSupplier;
        this.selectedIndex = selectedIndex;
        this.displayText = initialDisplayText == null ? "" : initialDisplayText;
        this.onSelect = onSelect;
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
        popupScroll.mouseReleased(0);
    }

    public void setSelection(int index, String label) {
        this.selectedIndex = index;
        this.displayText = label == null ? "" : label;
    }

    public String getDisplayText() {
        return displayText;
    }

    public boolean isTextTrimmed() {
        return textTrimmed;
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

        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            int maxTextW = Math.max(0, w - CHEVRON_AREA - 6);
            int textColor = this.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
            String raw = displayText == null ? "" : displayText;
            textTrimmed = client.font.width(raw) > maxTextW;
            String shown = trim(client.font, raw, maxTextW);
            int textY = y + (h - client.font.lineHeight) / 2;
            context.text(client.font, shown, x + 5, textY, textColor, false);
        }

        int chevronX = x + w - CHEVRON_AREA + 3;
        int chevronY = y + h / 2 - 2;
        drawChevron(context, chevronX, chevronY, open, this.active ? UiTheme.TEXT_MUTED : 0xFF555A66);
    }

    /** Renders the dropdown popup menu above screen content when open. */
    public void renderPopup(GuiGraphicsExtractor context, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        if (!open || !this.active) {
            return;
        }
        updatePopupBounds(screenWidth, screenHeight);
        if (popupHeight <= 0 || cachedItems.isEmpty()) {
            return;
        }

        context.fill(popupX, popupY, popupX + popupWidth, popupY + popupHeight, UiTheme.PANEL);
        UiPanel.drawBorder(context, popupX, popupY, popupWidth, popupHeight, UiTheme.ACCENT);

        int innerX = popupX + 1;
        int innerY = popupY + 1;
        int innerW = Math.max(1, popupWidth - 2);
        int innerH = Math.max(1, popupHeight - 2);
        int trackW = popupScroll.isScrollable() ? UiScrollArea.scrollbarWidth() : 0;
        int listW = Math.max(1, innerW - trackW);

        Minecraft client = Minecraft.getInstance();
        int scroll = popupScroll.getScrollOffset();
        context.enableScissor(innerX, innerY, innerX + listW, innerY + innerH);
        for (int i = 0; i < cachedItems.size(); i++) {
            int itemY = innerY + i * ITEM_HEIGHT - scroll;
            if (itemY + ITEM_HEIGHT <= innerY || itemY >= innerY + innerH) {
                continue;
            }
            boolean hovered = mouseX >= innerX && mouseX < innerX + listW
                    && mouseY >= Math.max(innerY, itemY) && mouseY < Math.min(innerY + innerH, itemY + ITEM_HEIGHT);
            boolean selected = i == selectedIndex;
            if (hovered) {
                context.fill(innerX, itemY, innerX + listW, itemY + ITEM_HEIGHT, UiTheme.SURFACE_HOVER);
            } else if (selected) {
                context.fill(innerX, itemY, innerX + listW, itemY + ITEM_HEIGHT, UiTheme.SURFACE);
            }
            if (selected) {
                context.fill(innerX, itemY + 2, innerX + 2, itemY + ITEM_HEIGHT - 2, UiTheme.ACCENT);
            }
            if (client != null) {
                String label = trim(client.font, cachedItems.get(i), Math.max(0, listW - 10));
                int textY = itemY + (ITEM_HEIGHT - client.font.lineHeight) / 2;
                int color = selected ? UiTheme.TEXT : hovered ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
                context.text(client.font, label, innerX + 6, textY, color, false);
            }
        }
        context.disableScissor();

        if (popupScroll.isScrollable()) {
            popupScroll.drawScrollbar(context, innerX + listW, innerY, innerH);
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

    /** Handles clicks while the popup is open; returns true if the click was consumed. */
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
        if (mouseX >= popupX && mouseX < popupX + popupWidth && mouseY >= popupY && mouseY < popupY + popupHeight) {
            int legacyButton = KeyBindingUtility.legacyMouseButton(event.button());
            int innerX = popupX + 1;
            int innerY = popupY + 1;
            int innerW = Math.max(1, popupWidth - 2);
            int innerH = Math.max(1, popupHeight - 2);
            if (popupScroll.isScrollable()) {
                int trackX = innerX + innerW - UiScrollArea.scrollbarWidth();
                if (popupScroll.mouseClicked(mouseX, mouseY, legacyButton, trackX, innerY, innerH)) {
                    return true;
                }
            }
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                int idx = (int) ((mouseY - innerY + popupScroll.getScrollOffset()) / ITEM_HEIGHT);
                if (idx >= 0 && idx < cachedItems.size()) {
                    selectIndex(idx);
                }
                close();
            }
            return true;
        }
        // Outside click closes the dropdown and consumes the click so rows underneath do not react.
        close();
        return true;
    }

    public boolean popupMouseDragged(MouseButtonEvent event) {
        if (!open) {
            return false;
        }
        int innerH = Math.max(1, popupHeight - 2);
        return popupScroll.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), popupY + 1, innerH);
    }

    public boolean popupMouseReleased(MouseButtonEvent event) {
        if (!open) {
            return false;
        }
        return popupScroll.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()));
    }

    public boolean popupMouseScrolled(double mouseX, double mouseY, double vertical) {
        if (!open) {
            return false;
        }
        if (mouseX >= popupX && mouseX < popupX + popupWidth && mouseY >= popupY && mouseY < popupY + popupHeight) {
            int innerX = popupX + 1;
            int innerY = popupY + 1;
            int innerW = Math.max(1, popupWidth - 2);
            int innerH = Math.max(1, popupHeight - 2);
            popupScroll.mouseScrolled(mouseX, mouseY, vertical, innerX, innerY, innerW, innerH);
            return true;
        }
        return true;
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
            if (!cachedItems.isEmpty()) {
                if (event.isDown()) {
                    int next = (selectedIndex + 1) % cachedItems.size();
                    selectIndex(next);
                    return true;
                }
                if (event.isUp()) {
                    int prev = (selectedIndex - 1 + cachedItems.size()) % cachedItems.size();
                    selectIndex(prev);
                    return true;
                }
                if (event.key() == InputConstants.KEY_RETURN
                        || event.key() == InputConstants.KEY_NUMPADENTER
                        || event.key() == InputConstants.KEY_SPACE) {
                    close();
                    return true;
                }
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

    private void openPopup() {
        List<String> loaded = itemsSupplier != null ? itemsSupplier.get() : List.of();
        cachedItems = loaded == null ? List.of() : List.copyOf(loaded);
        if (cachedItems.isEmpty()) {
            open = false;
            return;
        }
        open = true;
        popupScroll.setScrollOffset(0);
    }

    private void selectIndex(int index) {
        if (index < 0 || index >= cachedItems.size()) {
            return;
        }
        this.selectedIndex = index;
        this.displayText = cachedItems.get(index);
        playClickSound();
        if (onSelect != null) {
            onSelect.accept(index);
        }
    }

    private void updatePopupBounds(int screenWidth, int screenHeight) {
        int visibleCount = Math.min(MAX_VISIBLE_ITEMS, Math.max(1, cachedItems.size()));
        int desiredHeight = visibleCount * ITEM_HEIGHT + 2;
        popupWidth = Math.max(getWidth(), Math.min(screenWidth - 16, Math.max(getWidth(), 110)));
        if (getX() + popupWidth > screenWidth - 8) {
            popupX = Math.max(8, screenWidth - 8 - popupWidth);
        } else {
            popupX = Math.max(8, getX());
        }

        int spaceBelow = screenHeight - 8 - (getY() + getHeight());
        int spaceAbove = getY() - 8;
        if (spaceBelow >= desiredHeight || spaceBelow >= spaceAbove) {
            popupHeight = Math.min(desiredHeight, Math.max(ITEM_HEIGHT + 2, spaceBelow));
            popupY = getY() + getHeight() + 1;
        } else {
            popupHeight = Math.min(desiredHeight, Math.max(ITEM_HEIGHT + 2, spaceAbove));
            popupY = Math.max(8, getY() - popupHeight - 1);
        }

        popupScroll.setViewHeight(Math.max(0, popupHeight - 2));
        popupScroll.setContentHeight(cachedItems.size() * ITEM_HEIGHT);
    }

    private void playClickSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            playDownSound(client.getSoundManager());
        }
    }

    private static void drawChevron(GuiGraphicsExtractor context, int x, int y, boolean up, int color) {
        if (up) {
            context.fill(x + 3, y + 1, x + 4, y + 2, color);
            context.fill(x + 2, y + 2, x + 5, y + 3, color);
            context.fill(x + 1, y + 3, x + 6, y + 4, color);
        } else {
            context.fill(x + 1, y + 1, x + 6, y + 2, color);
            context.fill(x + 2, y + 2, x + 5, y + 3, color);
            context.fill(x + 3, y + 3, x + 4, y + 4, color);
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
