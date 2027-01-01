package net.felix.utilities.Overall.itemviewer.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.currentSearch;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldInput.SEARCH_TEXT_INPUT_OWNER;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.cursorPosition;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.hasSelection;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.searchCursorBlinkTime;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.searchCursorVisible;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.searchFieldFocused;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.selectionEnd;
import static net.felix.utilities.Overall.itemviewer.search.SearchFieldState.selectionStart;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SEARCH_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isViewerHoverAllowed;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseY;

/**
 * Zeichnet das Suchfeld mit Cursor und Textauswahl.
 */
public final class SearchFieldRenderer {

    static final int TEXT_PADDING_X = 4;
    static final int CLEAR_SIZE = 10;
    static final int CLEAR_PADDING = 4;

    public record SearchFieldLayout(
            int textX, int textY, int textMaxWidth,
            boolean hasClear, int clearX, int clearY, int clearSize) {
    }

    private SearchFieldRenderer() {
    }

    public static SearchFieldLayout computeLayout(int x, int y, int width, int lineHeight, boolean hasText) {
        int clearX = x + width - CLEAR_PADDING - CLEAR_SIZE;
        int clearY = y + (SEARCH_HEIGHT - CLEAR_SIZE) / 2;
        int textX = x + TEXT_PADDING_X;
        int textY = y + Math.max(0, (SEARCH_HEIGHT - lineHeight) / 2);
        int textLimit = hasText ? clearX - CLEAR_PADDING : x + width - TEXT_PADDING_X;
        int textMaxWidth = Math.max(1, textLimit - textX);
        return new SearchFieldLayout(textX, textY, textMaxWidth, hasText, clearX, clearY, CLEAR_SIZE);
    }

    public static int computeTextScrollOffset(int cursorPixelX, int maxTextWidth) {
        if (maxTextWidth <= 1 || cursorPixelX <= maxTextWidth - 1) {
            return 0;
        }
        return cursorPixelX - (maxTextWidth - 1);
    }

    /**
     * Rendert Text mit Auswahl-Highlighting
     */
    public static void renderTextWithSelection(GuiGraphicsExtractor context, Minecraft client, String text, int x, int y, int textColor, int maxWidth) {
        int start = Math.max(0, Math.min(Math.min(selectionStart, selectionEnd), text.length()));
        int end = Math.max(0, Math.min(Math.max(selectionStart, selectionEnd), text.length()));

        // Zeichne Text vor der Auswahl
        if (start > 0) {
            String beforeSelection = text.substring(0, start);
            context.text(client.font, Component.literal(beforeSelection), x, y, textColor, false);
        }

        // Berechne Position für die Auswahl
        int selectionX = x + client.font.width(text.substring(0, start));
        String selectedText = text.substring(start, end);
        int selectionWidth = client.font.width(selectedText);

        // Zeichne Auswahl-Hintergrund
        context.fill(selectionX, y - 1, selectionX + selectionWidth, y + client.font.lineHeight, UiTheme.ACCENT);

        // Zeichne ausgewählten Text (weiß auf Akzent)
        context.text(client.font, Component.literal(selectedText), selectionX, y, 0xFFFFFFFF, false);

        // Zeichne Text nach der Auswahl
        if (end < text.length()) {
            String afterSelection = text.substring(end);
            int afterX = selectionX + selectionWidth;
            context.text(client.font, Component.literal(afterSelection), afterX, y, textColor, false);
        }
    }

    /**
     * Rendert das Suchfeld
     */
    static void renderSearchField(GuiGraphicsExtractor context, int x, int y, int width) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }

        if (searchFieldFocused) {
            client.textInputManager().startTextInput(SEARCH_TEXT_INPUT_OWNER);
            client.textInputManager().setTextInputArea(x, y, x + width, y + SEARCH_HEIGHT);
            long currentTime = System.currentTimeMillis();
            if (currentTime - searchCursorBlinkTime > 500) {
                searchCursorVisible = !searchCursorVisible;
                searchCursorBlinkTime = currentTime;
            }
        } else {
            searchCursorVisible = false;
        }

        context.fill(x, y, x + width, y + SEARCH_HEIGHT, UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, width, SEARCH_HEIGHT, searchFieldFocused ? UiTheme.ACCENT : UiTheme.BORDER);

        boolean allowHover = isViewerHoverAllowed();
        boolean hasText = !currentSearch.isEmpty();
        SearchFieldLayout layout = computeLayout(x, y, width, client.font.lineHeight, hasText);

        boolean clearHovered = false;
        if (layout.hasClear()) {
            clearHovered = allowHover
                    && lastMouseX >= layout.clearX() && lastMouseX < layout.clearX() + layout.clearSize()
                    && lastMouseY >= layout.clearY() && lastMouseY < layout.clearY() + layout.clearSize();
            int clearColor = clearHovered ? UiTheme.DANGER : UiTheme.TEXT_MUTED;
            drawClearIcon(context, layout.clearX(), layout.clearY(), layout.clearSize(), clearColor);
        }

        int clampedCursor = Math.max(0, Math.min(cursorPosition, currentSearch.length()));
        int cursorPixelX = hasText ? client.font.width(currentSearch.substring(0, clampedCursor)) : 0;
        int scrollOffset = (hasText && searchFieldFocused)
                ? computeTextScrollOffset(cursorPixelX, layout.textMaxWidth())
                : 0;

        boolean isTextTruncated = false;
        context.enableScissor(layout.textX(), y + 1, layout.textX() + layout.textMaxWidth(), y + SEARCH_HEIGHT - 1);
        if (!hasText) {
            context.text(client.font, Component.literal("Suche..."), layout.textX(), layout.textY(), UiTheme.TEXT_MUTED, false);
        } else if (hasSelection() && searchFieldFocused) {
            renderTextWithSelection(context, client, currentSearch, layout.textX() - scrollOffset, layout.textY(), UiTheme.TEXT, layout.textMaxWidth());
        } else if (searchFieldFocused) {
            context.text(client.font, Component.literal(currentSearch), layout.textX() - scrollOffset, layout.textY(), UiTheme.TEXT, false);
        } else {
            String displayText = currentSearch;
            if (client.font.width(displayText) > layout.textMaxWidth()) {
                isTextTruncated = true;
                String ellipsis = "...";
                int ellipsisWidth = client.font.width(ellipsis);
                int available = Math.max(0, layout.textMaxWidth() - ellipsisWidth);
                displayText = client.font.plainSubstrByWidth(currentSearch, available) + ellipsis;
            }
            context.text(client.font, Component.literal(displayText), layout.textX(), layout.textY(), UiTheme.TEXT, false);
        }

        if (searchFieldFocused && !hasSelection() && searchCursorVisible) {
            int cursorX = layout.textX() + cursorPixelX - scrollOffset;
            context.fill(cursorX, y + 4, cursorX + 1, y + SEARCH_HEIGHT - 4, UiTheme.TEXT);
        }
        context.disableScissor();

        if (allowHover && isTextTruncated && hasText && !clearHovered) {
            boolean isHovered = lastMouseX >= x && lastMouseX < x + width
                    && lastMouseY >= y && lastMouseY < y + SEARCH_HEIGHT;
            if (isHovered) {
                List<Component> tooltip = new ArrayList<>();
                tooltip.add(Component.literal(currentSearch));
                context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
            }
        }
    }

    private static void drawClearIcon(GuiGraphicsExtractor context, int x, int y, int size, int color) {
        for (int i = 2; i < size - 2; i++) {
            context.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            context.fill(x + i, y + size - 1 - i, x + i + 1, y + size - i, color);
        }
    }
}
