package net.felix.utilities.Overall.itemviewer.ui;

import net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu;
import net.felix.utilities.Overall.itemviewer.search.SortMode;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.currentSortMode;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.FILTER_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.HELP_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.MINIMIZE_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SORT_DROPDOWN_CHEVRON_AREA;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SORT_DROPDOWN_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SORT_DROPDOWN_PADDING;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SORT_OPTION_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SYMBOL_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.computeSortDropdownListBounds;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getSymbolMenuButtonX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getSymbolMenuWidth;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsCostsButtonX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsMenuWidth;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsOwnedButtonX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.favoritesMode;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.helpScreenOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isSymbolButtonHovered;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isSymbolMenuOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isViewerHoverAllowed;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isViewerSettingsButtonHovered;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isViewerSettingsMenuOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseY;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.showCosts;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.showOwnedResources;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.sortDropdownOpen;

/**
 * Zeichnet die Buttons des Item Viewers: Hilfe, Filter, Einstellungen, Favoriten, Symbole und Sortierung.
 */
public final class ViewerButtonsRenderer {

    private ViewerButtonsRenderer() {
    }

    private static final Identifier HELP_ICON_TEXTURE =
        Identifier.fromNamespaceAndPath("cclive-utilities", "textures/icons/hint.png");

    private static final Identifier FILTER_ICON_TEXTURE = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/icons/lupe_icon.png");

    private static final Identifier STAR_ICON_TEXTURE = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/icons/star_icon.png");

    public static final Identifier APPLE_ICON_TEXTURE = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/icons/apple_icon_2.png");

    private static final Identifier VIEWER_SETTINGS_ICON = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/alert_icons/alert_icons_settings.png");

    static final int VIEWER_SETTINGS_MENU_BUTTON_COUNT = 2;

    static void drawFlatBox(GuiGraphicsExtractor context, int x, int y, int width, int height, int bg, int border) {
        context.fill(x, y, x + width, y + height, bg);
        UiPanel.drawBorder(context, x, y, width, height, border);
    }

    static int iconToggleBg(boolean active, boolean hovered) {
        if (active) {
            return UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.ACCENT, hovered ? 0.40f : 0.28f);
        }
        return hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE;
    }

    static int iconToggleBorder(boolean active) {
        return active ? UiTheme.ACCENT : UiTheme.BORDER;
    }

    private static boolean isHovered(int x, int y, int width, int height) {
        return isViewerHoverAllowed()
                && lastMouseX >= x && lastMouseX < x + width
                && lastMouseY >= y && lastMouseY < y + height;
    }

    private static void drawButtonIcon(GuiGraphicsExtractor context, Minecraft client, Identifier texture,
                                       int x, int y, int size, int yOffset, String fallback) {
        try {
            int iconSize = 16;
            int iconX = x + (size - iconSize) / 2;
            int iconY = y + (size - iconSize) / 2 + yOffset;
            context.blit(
                    RenderPipelines.GUI_TEXTURED,
                    texture,
                    iconX, iconY,
                    0.0f, 0.0f,
                    iconSize, iconSize,
                    iconSize, iconSize
            );
        } catch (Exception ignored) {
            int textWidth = client.font.width(fallback);
            int textX = x + (size - textWidth) / 2;
            int textY = y + (size - client.font.lineHeight) / 2;
            context.text(client.font, Component.literal(fallback), textX, textY, UiTheme.TEXT, false);
        }
    }

    /**
     * Rendert den Hilfe-Button
     */
    static void renderHelpButton(GuiGraphicsExtractor context, int x, int y) {
        Minecraft client = Minecraft.getInstance();
        boolean hovered = isHovered(x, y, HELP_BUTTON_SIZE, HELP_BUTTON_SIZE);
        boolean active = helpScreenOpen;
        drawFlatBox(context, x, y, HELP_BUTTON_SIZE, HELP_BUTTON_SIZE,
                iconToggleBg(active, hovered), iconToggleBorder(active));
        drawButtonIcon(context, client, HELP_ICON_TEXTURE, x, y, HELP_BUTTON_SIZE, 1, "?");
    }

    static void renderFilterButton(GuiGraphicsExtractor context, int x, int y) {
        Minecraft client = Minecraft.getInstance();
        boolean hovered = isHovered(x, y, FILTER_BUTTON_SIZE, FILTER_BUTTON_SIZE);
        boolean active = FilterMenu.isOpen();
        drawFlatBox(context, x, y, FILTER_BUTTON_SIZE, FILTER_BUTTON_SIZE,
                iconToggleBg(active, hovered), iconToggleBorder(active));
        drawButtonIcon(context, client, FILTER_ICON_TEXTURE, x, y, FILTER_BUTTON_SIZE, 0, "F");
    }

    static void renderViewerSettingsButton(GuiGraphicsExtractor context, int x, int y) {
        isViewerSettingsButtonHovered = isHovered(x, y, MINIMIZE_BUTTON_SIZE, MINIMIZE_BUTTON_SIZE);
        boolean active = isViewerSettingsMenuOpen;
        drawFlatBox(context, x, y, MINIMIZE_BUTTON_SIZE, MINIMIZE_BUTTON_SIZE,
                iconToggleBg(active, isViewerSettingsButtonHovered), iconToggleBorder(active));
        drawButtonIcon(context, Minecraft.getInstance(), VIEWER_SETTINGS_ICON, x, y, MINIMIZE_BUTTON_SIZE, 0, "⚙");
    }

    static void checkViewerSettingsButtonHover(int buttonX, int buttonY) {
        if (!isViewerHoverAllowed()) {
            isViewerSettingsButtonHovered = false;
            isViewerSettingsMenuOpen = false;
            return;
        }
        boolean wasHovered = isViewerSettingsButtonHovered;
        isViewerSettingsButtonHovered = isHovered(buttonX, buttonY, MINIMIZE_BUTTON_SIZE, MINIMIZE_BUTTON_SIZE);

        int menuWidth = getViewerSettingsMenuWidth();
        int menuX = buttonX - menuWidth;
        int menuHeight = MINIMIZE_BUTTON_SIZE;

        boolean mouseOverMenu = false;
        if (isViewerSettingsMenuOpen) {
            mouseOverMenu = lastMouseX >= menuX && lastMouseX < buttonX + MINIMIZE_BUTTON_SIZE
                    && lastMouseY >= buttonY && lastMouseY < buttonY + menuHeight;
        }

        boolean mouseOverButtonOrMenu = isViewerSettingsButtonHovered || mouseOverMenu;

        if (isViewerSettingsButtonHovered && !wasHovered && !isViewerSettingsMenuOpen) {
            isViewerSettingsMenuOpen = true;
        } else if (!mouseOverButtonOrMenu && isViewerSettingsMenuOpen) {
            isViewerSettingsMenuOpen = false;
        }
    }

    static void renderViewerSettingsMenu(GuiGraphicsExtractor context, int buttonX, int buttonY) {
        Minecraft client = Minecraft.getInstance();

        int menuButtonWidth = MINIMIZE_BUTTON_SIZE;
        int menuHeight = MINIMIZE_BUTTON_SIZE;
        int menuWidth = getViewerSettingsMenuWidth();
        int menuX = buttonX - menuWidth;

        boolean mouseOverMenu = isViewerHoverAllowed()
                && lastMouseX >= menuX && lastMouseX < buttonX + MINIMIZE_BUTTON_SIZE
                && lastMouseY >= buttonY && lastMouseY < buttonY + menuHeight;
        boolean mouseOverButtonOrMenu = isViewerSettingsButtonHovered || mouseOverMenu;
        if (!mouseOverButtonOrMenu && isViewerSettingsMenuOpen) {
            isViewerSettingsMenuOpen = false;
            return;
        }

        drawFlatBox(context, menuX, buttonY, menuWidth, menuHeight, UiTheme.PANEL, UiTheme.ACCENT);

        int costsButtonX = getViewerSettingsCostsButtonX(menuX);
        renderViewerSettingsMenuToggleButton(context, client, costsButtonX, buttonY, menuButtonWidth, menuHeight, "$", showCosts);
        int dividerX = costsButtonX + menuButtonWidth;
        context.fill(dividerX, buttonY + 1, dividerX + 1, buttonY + menuHeight - 1, UiTheme.BORDER);
        int ownedButtonX = getViewerSettingsOwnedButtonX(menuX);
        renderViewerSettingsMenuToggleButton(context, client, ownedButtonX, buttonY, menuButtonWidth, menuHeight, "x/x", showOwnedResources);
    }

    private static void renderViewerSettingsMenuToggleButton(
            GuiGraphicsExtractor context, Minecraft client, int x, int y, int width, int height, String label, boolean active) {
        boolean hovered = isHovered(x, y, width, height);
        int bgColor = active
                ? (hovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT)
                : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        context.fill(x, y + 1, x + width, y + height - 1, bgColor);
        int textColor = (active || hovered) ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        if ("$".equals(label)) {
            float scale = 1.5f;
            Matrix3x2fStack matrices = context.pose();
            matrices.pushMatrix();
            matrices.translate(x + width / 2.0f, y + height / 2.0f);
            matrices.scale(scale, scale);
            int textWidth = client.font.width(label);
            context.text(
                    client.font,
                    Component.literal(label),
                    -textWidth / 2,
                    -client.font.lineHeight / 2,
                    textColor,
                    false
            );
            matrices.popMatrix();
        } else {
            int textWidth = client.font.width(label);
            int textX = x + (width - textWidth) / 2;
            int textY = y + (height - client.font.lineHeight) / 2;
            context.text(client.font, Component.literal(label), textX, textY, textColor, false);
        }
    }

    static void renderMinimizeButton(GuiGraphicsExtractor context, int x, int y) {
        renderSideButton(context, x, y, "▶");
    }

    private static void renderSideButton(GuiGraphicsExtractor context, int x, int y, String label) {
        Minecraft client = Minecraft.getInstance();
        boolean hovered = isHovered(x, y, MINIMIZE_BUTTON_SIZE, MINIMIZE_BUTTON_SIZE);
        drawFlatBox(context, x, y, MINIMIZE_BUTTON_SIZE, MINIMIZE_BUTTON_SIZE,
                hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE, UiTheme.BORDER);

        int textWidth = client.font.width(label);
        int textX = x + (MINIMIZE_BUTTON_SIZE - textWidth) / 2;
        int textY = y + (MINIMIZE_BUTTON_SIZE - client.font.lineHeight) / 2 + 1;
        context.text(client.font, Component.literal(label), textX, textY, UiTheme.TEXT, false);
    }

    /**
     * Rendert den Favoriten-Button
     */
    static void renderFavoritesButton(GuiGraphicsExtractor context, int x, int y) {
        Minecraft client = Minecraft.getInstance();
        boolean hovered = isHovered(x, y, SORT_DROPDOWN_HEIGHT, SORT_DROPDOWN_HEIGHT);
        drawFlatBox(context, x, y, SORT_DROPDOWN_HEIGHT, SORT_DROPDOWN_HEIGHT,
                iconToggleBg(favoritesMode, hovered), iconToggleBorder(favoritesMode));
        drawButtonIcon(context, client, STAR_ICON_TEXTURE, x, y, SORT_DROPDOWN_HEIGHT, 0, "★");
    }

    /**
     * Rendert nur den Sortierungs-Dropdown-Button (ohne Liste)
     */
    static void renderSortDropdownButton(GuiGraphicsExtractor context, int x, int y, int dropdownWidth) {
        Minecraft client = Minecraft.getInstance();
        boolean hovered = isHovered(x, y, dropdownWidth, SORT_DROPDOWN_HEIGHT);
        int bgColor = (sortDropdownOpen || hovered) ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE;
        int borderColor = sortDropdownOpen ? UiTheme.ACCENT : UiTheme.BORDER;
        drawFlatBox(context, x, y, dropdownWidth, SORT_DROPDOWN_HEIGHT, bgColor, borderColor);

        String buttonText = currentSortMode.getDisplayName();
        int maxTextW = Math.max(0, dropdownWidth - SORT_DROPDOWN_CHEVRON_AREA - SORT_DROPDOWN_PADDING - 1);
        String shown = trimText(client.font, buttonText, maxTextW);
        int textX = x + SORT_DROPDOWN_PADDING;
        int textY = y + (SORT_DROPDOWN_HEIGHT - client.font.lineHeight) / 2;
        context.text(client.font, Component.literal(shown), textX, textY, UiTheme.TEXT, false);

        int chevronX = x + dropdownWidth - SORT_DROPDOWN_CHEVRON_AREA + 3;
        int chevronY = y + SORT_DROPDOWN_HEIGHT / 2 - 2;
        drawChevron(context, chevronX, chevronY, sortDropdownOpen, UiTheme.TEXT_MUTED);
    }

    /**
     * Rendert die Dropdown-Liste (wird NACH dem Item-Grid gerendert, damit sie darüber liegt)
     */
    static void renderSortDropdownList(GuiGraphicsExtractor context, int x, int y, int dropdownWidth, int screenHeight) {
        Minecraft client = Minecraft.getInstance();
        SortMode[] modes = SortMode.values();
        int[] bounds = computeSortDropdownListBounds(x, y, dropdownWidth, modes.length, screenHeight);
        int listX = bounds[0];
        int listY = bounds[1];
        int listW = bounds[2];
        int listH = bounds[3];

        drawFlatBox(context, listX, listY, listW, listH, UiTheme.PANEL, UiTheme.ACCENT);

        int innerX = listX + 1;
        int innerY = listY + 1;
        int innerW = Math.max(1, listW - 2);
        for (int i = 0; i < modes.length; i++) {
            SortMode mode = modes[i];
            int optionY = innerY + i * SORT_OPTION_HEIGHT;
            boolean isOptionHovered = isHovered(innerX, optionY, innerW, SORT_OPTION_HEIGHT);
            boolean isSelected = currentSortMode == mode;

            if (isOptionHovered) {
                context.fill(innerX, optionY, innerX + innerW, optionY + SORT_OPTION_HEIGHT, UiTheme.SURFACE_HOVER);
            } else if (isSelected) {
                context.fill(innerX, optionY, innerX + innerW, optionY + SORT_OPTION_HEIGHT, UiTheme.SURFACE);
            }
            if (isSelected) {
                context.fill(innerX, optionY + 2, innerX + 2, optionY + SORT_OPTION_HEIGHT - 2, UiTheme.ACCENT);
            }

            String optionText = trimText(client.font, mode.getDisplayName(), Math.max(0, innerW - 10));
            int optionTextX = innerX + 6;
            int optionTextY = optionY + (SORT_OPTION_HEIGHT - client.font.lineHeight) / 2;
            int optionTextColor = (isSelected || isOptionHovered) ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
            context.text(client.font, Component.literal(optionText), optionTextX, optionTextY, optionTextColor, false);
        }
    }

    /**
     * Prüft ob die Maus über dem Symbol-Button ist und öffnet/schließt das Menü entsprechend
     */
    public static void checkSymbolButtonHover(int buttonX, int buttonY) {
        if (!isViewerHoverAllowed()) {
            isSymbolButtonHovered = false;
            isSymbolMenuOpen = false;
            return;
        }
        boolean wasHovered = isSymbolButtonHovered;
        isSymbolButtonHovered = isHovered(buttonX, buttonY, SYMBOL_BUTTON_SIZE, SYMBOL_BUTTON_SIZE);

        int menuWidth = getSymbolMenuWidth();
        int menuX = buttonX - menuWidth;
        int menuY = buttonY;

        boolean mouseOverMenu = false;
        if (isSymbolMenuOpen) {
            mouseOverMenu = lastMouseX >= menuX && lastMouseX < buttonX + SYMBOL_BUTTON_SIZE
                    && lastMouseY >= menuY && lastMouseY < menuY + SYMBOL_BUTTON_SIZE;
        }

        boolean mouseOverButtonOrMenu = isSymbolButtonHovered || mouseOverMenu;

        if (isSymbolButtonHovered && !wasHovered && !isSymbolMenuOpen) {
            isSymbolMenuOpen = true;
        } else if (!mouseOverButtonOrMenu && isSymbolMenuOpen) {
            isSymbolMenuOpen = false;
        }
    }

    /**
     * Rendert den Symbol-Button (Apple-Icon)
     */
    static void renderSymbolButton(GuiGraphicsExtractor context, int x, int y) {
        Minecraft client = Minecraft.getInstance();
        isSymbolButtonHovered = isHovered(x, y, SYMBOL_BUTTON_SIZE, SYMBOL_BUTTON_SIZE);
        boolean active = isSymbolMenuOpen;
        drawFlatBox(context, x, y, SYMBOL_BUTTON_SIZE, SYMBOL_BUTTON_SIZE,
                iconToggleBg(active, isSymbolButtonHovered), iconToggleBorder(active));
        drawButtonIcon(context, client, APPLE_ICON_TEXTURE, x, y, SYMBOL_BUTTON_SIZE, 0, "!");
    }

    /**
     * Rendert das Symbol-Menü (erscheint beim Hovern über den Symbol-Button, nach links)
     */
    static void renderSymbolMenu(GuiGraphicsExtractor context, int buttonX, int buttonY) {
        Minecraft client = Minecraft.getInstance();

        int menuButtonWidth = SYMBOL_BUTTON_SIZE;
        int menuHeight = SYMBOL_BUTTON_SIZE;
        int menuWidth = getSymbolMenuWidth();
        int menuX = buttonX - menuWidth;
        int menuY = buttonY;

        boolean mouseOverMenu = isViewerHoverAllowed()
                && lastMouseX >= menuX && lastMouseX < buttonX + SYMBOL_BUTTON_SIZE
                && lastMouseY >= menuY && lastMouseY < menuY + menuHeight;
        boolean mouseOverButtonOrMenu = isSymbolButtonHovered || mouseOverMenu;

        if (!mouseOverButtonOrMenu && isSymbolMenuOpen) {
            isSymbolMenuOpen = false;
            return;
        }

        drawFlatBox(context, menuX, menuY, menuWidth, menuHeight, UiTheme.PANEL, UiTheme.ACCENT);

        String[] symbols = { "@", "<", ">" };
        int textY = menuY + (menuHeight - client.font.lineHeight) / 2;
        for (int i = 0; i < symbols.length; i++) {
            int bx = getSymbolMenuButtonX(menuX, i);
            boolean hovered = isHovered(bx, menuY, menuButtonWidth, menuHeight);
            context.fill(bx, menuY + 1, bx + menuButtonWidth, menuY + menuHeight - 1,
                    hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
            int labelW = client.font.width(symbols[i]);
            int labelX = bx + (menuButtonWidth - labelW) / 2;
            context.text(client.font, Component.literal(symbols[i]), labelX, textY,
                    hovered ? UiTheme.TEXT : UiTheme.TEXT_MUTED, false);
            if (i < symbols.length - 1) {
                int dividerX = bx + menuButtonWidth;
                context.fill(dividerX, menuY + 1, dividerX + 1, menuY + menuHeight - 1, UiTheme.BORDER);
            }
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

    private static String trimText(net.minecraft.client.gui.Font font, String value, int maxWidth) {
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
}
