package net.felix.utilities.Overall.itemviewer.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu;
import net.felix.utilities.Overall.itemviewer.search.SortMode;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

import static net.felix.utilities.Overall.itemviewer.ItemViewerHotkeys.getToggleHotkeyText;
import static net.felix.utilities.Overall.itemviewer.data.ItemCatalog.itemsLoaded;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.KIT_BUTTON_INDEX;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.KIT_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.renderApplyButton;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.renderKitButton;
import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.currentPage;
import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.filteredItems;
import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.getCurrentPageItems;
import static net.felix.utilities.Overall.itemviewer.ui.SearchFieldRenderer.renderSearchField;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.checkSymbolButtonHover;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.checkViewerSettingsButtonHover;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.drawFlatBox;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderFavoritesButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderFilterButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderHelpButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderMinimizeButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderSortDropdownButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderSortDropdownList;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderSymbolButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderSymbolMenu;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderViewerSettingsButton;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.renderViewerSettingsMenu;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.FILTER_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.HELP_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.MINIMIZE_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.PAGINATION_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SORT_DROPDOWN_HEIGHT;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.SYMBOL_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.VIEWER_PADDING;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.calculateViewerPositionForScreen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.computeMinimizedButtonBounds;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.computePaginationLayout;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.computeSortDropdownListBounds;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.currentGridAvailableHeight;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.currentGridAvailableWidth;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getMinimizeButtonY;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getOrCalculateViewerPosition;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getSearchFieldX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getSideButtonX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getSymbolMenuWidth;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getSymbolMenuX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsButtonY;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsCostsButtonX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsMenuWidth;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.getViewerSettingsOwnedButtonX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.gridAvailableHeight;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.gridAvailableWidth;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.gridY;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.paginationY;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.helpScreenOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.hoveredItemForClick;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isMinimized;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isSymbolMenuOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isViewerHoverAllowed;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isViewerSettingsMenuOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.isVisible;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseY;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastRenderedScreenType;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.shouldShowItemViewerButtons;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.showCosts;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.showOwnedResources;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.sortDropdownOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.updateMousePosition;

/**
 * Zeichnet den Item Viewer: Raster, Seitenleiste, Tooltips, Pagination und minimierten Button.
 */
public final class ViewerRenderer {

    private ViewerRenderer() {
    }

    /**
     * Rendert den minimierten Button (wird von Mixins aufgerufen, nach Screen-Rendering)
     */
    public static void renderMinimizedButtonIfNeeded(GuiGraphicsExtractor context) {
        if (isMinimized && isVisible) {
            Minecraft client = Minecraft.getInstance();
            if (client != null && shouldShowItemViewerButtons(client)) {
                renderMinimizedButton(context, client);
            }
        }
    }

    /**
     * Rendert den Item Viewer für einen Screen (nicht-AbstractContainerScreen)
     */
    private static void renderItemViewerForScreen(GuiGraphicsExtractor context, Minecraft client, Screen screen) {
        if (!isVisible()) {
            return;
        }
        
        // Berechne Position
        ViewerPosition pos = calculateViewerPositionForScreen(screen);
        
        // Rendere Item Viewer mit ViewerPosition
        renderItemViewer(context, client, pos);
    }

    public static void renderItemViewerInScreen(GuiGraphicsExtractor context, Minecraft client, AbstractContainerScreen<?> screen, int mouseX, int mouseY) {
        // Prüfe ob sichtbar (inkl. Dimension-Prüfung)
        if (!isVisible()) {
            return;
        }
        
        // Wenn minimiert, nicht rendern (Button wird in Mixins gerendert, damit er über dem dunklen Hintergrund liegt)
        if (isMinimized) {
            return;
        }
        
        // Prüfe ob Items geladen sind
        if (!itemsLoaded) {
            return; // Warte bis Items geladen sind
        }
        
        // Prüfe ob das Menü eines der Special Menus No JEI Zeichen enthält
        // Diese Menüs sollten keine JEI UI anzeigen
        if (screen != null) {
            net.minecraft.network.chat.Component titleText = screen.getTitle();
            String titleWithUnicode = titleText.getString(); // Behält Unicode-Zeichen
            if (net.felix.utilities.Other.glyphs.ZeichenUtility.containsSpecialMenusNoJei(titleWithUnicode)) {
                return; // KEINE JEI UI in diesen speziellen Menüs
            }
            if (net.felix.utilities.Other.glyphs.ZeichenUtility.shouldHideItemViewerForInventoryTitle(titleWithUnicode)) {
                return; // Equipment / Legend+ / Luftschiff / Glimfang-Shop: kein Item-Viewer
            }
        }
        
        // DEBUG: Logge UI-Rendering nur wenn sich der Screen-Typ ändert
        String currentScreenType = "";
        if (screen != null) {
            currentScreenType = "AbstractContainerScreen (Kiste) - " + screen.getClass().getSimpleName();
        } else if (client.gui.screen() != null && !(client.gui.screen() instanceof AbstractContainerScreen<?>)) {
            currentScreenType = "Spielerinventar - " + client.gui.screen().getClass().getSimpleName();
        }
        
        if (!currentScreenType.equals(lastRenderedScreenType)) {
            lastRenderedScreenType = currentScreenType;
        }
        
        // Update mouse position
        updateMousePosition(mouseX, mouseY);
        
        // Rendere Item-Viewer
        if (screen != null) {
            // AbstractContainerScreen (wird im AbstractContainerScreenMixin behandelt)
            renderItemViewer(context, client, screen);
        } else if (client.gui.screen() != null && !(client.gui.screen() instanceof AbstractContainerScreen<?>)) {
            // Nicht-AbstractContainerScreen (z.B. Spielerinventar)
            renderItemViewerForScreen(context, client, client.gui.screen());
        }
    }

    public static void renderItemViewer(GuiGraphicsExtractor context, Minecraft client, AbstractContainerScreen<?> handledScreen) {
        Screen screen = (Screen) handledScreen;
        
        renderItemViewer(context, client, getOrCalculateViewerPosition(handledScreen, screen));
    }

    /**
     * Rendert den Item Viewer mit einer gegebenen ViewerPosition
     */
    public static void renderItemViewer(GuiGraphicsExtractor context, Minecraft client, ViewerPosition pos) {
        int screenHeight = client.getWindow() != null ? client.getWindow().getGuiScaledHeight() : Integer.MAX_VALUE;
        boolean allowHover = isViewerHoverAllowed();

        // Flaches dunkles Panel wie in den anderen Screens
        context.fill(pos.viewerX, pos.viewerY, pos.viewerX + pos.viewerWidth, pos.viewerY + pos.viewerHeight, UiTheme.PANEL);
        UiPanel.drawBorder(context, pos.viewerX, pos.viewerY, pos.viewerWidth, pos.viewerHeight, UiTheme.BORDER);

        // Zeile 1: Hilfe, Filter, Suchfeld, Sonderzeichen, [Kompakt]
        renderHelpButton(context, pos.helpButtonX, pos.helpButtonY);
        renderFilterButton(context, pos.filterButtonX, pos.filterButtonY);

        int searchX = getSearchFieldX(pos);
        renderSearchField(context, searchX, pos.helpButtonY, pos.searchWidth);

        checkSymbolButtonHover(pos.symbolButtonX, pos.symbolButtonY);
        renderSymbolButton(context, pos.symbolButtonX, pos.symbolButtonY);
        renderKitCompactButton(context, client, pos, allowHover);

        // Zeile 2: Sortierungs-Dropdown, Favoriten, Kit, Anwenden
        renderSortDropdownButton(context, pos.dropdownX, pos.dropdownY, pos.dropdownWidth);
        renderFavoritesButton(context, pos.favoritesButtonX, pos.favoritesButtonY);
        renderKitButton(context, pos.kitButtonX, pos.kitButtonY);
        renderApplyButton(context, pos.applyButtonX, pos.applyButtonY, pos.applyButtonWidth);

        // Item-Grid
        int gridX = pos.viewerX + VIEWER_PADDING;
        int gridStartY = gridY(pos);
        int paginationTopY = paginationY(pos);
        int availableWidth = gridAvailableWidth(pos);
        int availableHeight = gridAvailableHeight(pos);
        currentGridAvailableWidth = availableWidth;
        currentGridAvailableHeight = availableHeight;

        boolean coveredByPopup = isPointCoveredByOpenViewerPopup(pos, screenHeight, lastMouseX, lastMouseY);
        boolean gridAllowHover = allowHover && !coveredByPopup;

        if (!itemsLoaded) {
            context.text(client.font, "Items werden geladen...", gridX, gridStartY, UiTheme.TEXT_MUTED, false);
            hoveredItemForClick = null;
        } else {
            List<ItemData> currentPageItems = getCurrentPageItems();
            if (currentPageItems != null && !currentPageItems.isEmpty()) {
                ItemViewerGrid grid = new ItemViewerGrid(
                        currentPageItems, gridX, gridStartY, lastMouseX, lastMouseY,
                        availableWidth, availableHeight, gridAllowHover);
                grid.render(context);
                hoveredItemForClick = grid.getHoveredItem();
                grid.renderTooltip(context);
            } else {
                hoveredItemForClick = null;
            }
        }

        // Pagination am unteren Rand
        renderPagination(context, gridX, paginationTopY, availableWidth, allowHover && !coveredByPopup);

        // Offene Popups NACH Grid und Pagination rendern, damit sie über allem liegen
        if (sortDropdownOpen) {
            renderSortDropdownList(context, pos.dropdownX, pos.dropdownY, pos.dropdownWidth, screenHeight);
        }
        if (isSymbolMenuOpen) {
            renderSymbolMenu(context, pos.symbolButtonX, pos.symbolButtonY);
        }

        // Seiten-Buttons außerhalb links (Anzeige-Einstellungen und Einklappen)
        if (shouldShowItemViewerButtons(client)) {
            int sideButtonX = getSideButtonX(pos);
            int settingsButtonY = getViewerSettingsButtonY(pos);
            checkViewerSettingsButtonHover(sideButtonX, settingsButtonY);
            renderViewerSettingsButton(context, sideButtonX, settingsButtonY);
            if (isViewerSettingsMenuOpen) {
                renderViewerSettingsMenu(context, sideButtonX, settingsButtonY);
            }
            renderMinimizeButton(context, sideButtonX, getMinimizeButtonY(pos));
        }

        // Button-Tooltips (am Ende, unterdrückt solange ein Overlay darüber liegt)
        if (allowHover && !coveredByPopup) {
            renderButtonTooltips(context, pos);
        }
    }

    private static boolean isPointCoveredByOpenViewerPopup(ViewerPosition pos, int screenHeight, int mouseX, int mouseY) {
        if (sortDropdownOpen) {
            int[] bounds = computeSortDropdownListBounds(
                    pos.dropdownX, pos.dropdownY, pos.dropdownWidth, SortMode.values().length, screenHeight);
            if (mouseX >= bounds[0] && mouseX < bounds[0] + bounds[2]
                    && mouseY >= bounds[1] && mouseY < bounds[1] + bounds[3]) {
                return true;
            }
        }
        if (isSymbolMenuOpen) {
            int menuX = getSymbolMenuX(pos);
            int menuW = getSymbolMenuWidth();
            if (mouseX >= menuX && mouseX < menuX + menuW
                    && mouseY >= pos.symbolButtonY && mouseY < pos.symbolButtonY + SYMBOL_BUTTON_SIZE) {
                return true;
            }
        }
        return false;
    }

    private static void renderKitCompactButton(GuiGraphicsExtractor context, Minecraft client, ViewerPosition pos, boolean allowHover) {
        if (!net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.kitFilterActive) {
            return;
        }
        int size = ViewerLayout.KIT_COMPACT_BUTTON_SIZE;
        int buttonX = ViewerLayout.kitCompactButtonX(pos);
        int buttonY = ViewerLayout.kitCompactButtonY(pos);
        boolean hovered = allowHover
                && lastMouseX >= buttonX && lastMouseX < buttonX + size
                && lastMouseY >= buttonY && lastMouseY < buttonY + size;
        boolean active = net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.kitCompact;
        int bgColor = active
                ? (hovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT)
                : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        int borderColor = active ? UiTheme.ACCENT : UiTheme.BORDER;
        drawFlatBox(context, buttonX, buttonY, size, size, bgColor, borderColor);
        String label = active ? "+" : "-";
        int textX = buttonX + (size - client.font.width(label)) / 2;
        int textY = buttonY + (size - client.font.lineHeight) / 2;
        context.text(client.font, label, textX, textY, UiTheme.TEXT, false);
    }

    /**
     * Rendert Tooltips für die Buttons (Hilfe, Symbol, Favoriten)
     */
    public static void renderButtonTooltips(GuiGraphicsExtractor context, ViewerPosition pos) {
        if (!isViewerHoverAllowed()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        
        // Prüfe Hover über Hilfe-Button
        boolean helpHovered = lastMouseX >= pos.helpButtonX && lastMouseX < pos.helpButtonX + HELP_BUTTON_SIZE &&
                             lastMouseY >= pos.helpButtonY && lastMouseY < pos.helpButtonY + HELP_BUTTON_SIZE;
        
        boolean filterHovered = lastMouseX >= pos.filterButtonX && lastMouseX < pos.filterButtonX + FILTER_BUTTON_SIZE &&
                                lastMouseY >= pos.filterButtonY && lastMouseY < pos.filterButtonY + FILTER_BUTTON_SIZE;
        
        // Prüfe Hover über Symbol-Button (nur wenn Menü nicht geöffnet ist, um Konflikte zu vermeiden)
        boolean symbolHovered = !isSymbolMenuOpen && 
                               lastMouseX >= pos.symbolButtonX && lastMouseX < pos.symbolButtonX + SYMBOL_BUTTON_SIZE &&
                               lastMouseY >= pos.symbolButtonY && lastMouseY < pos.symbolButtonY + SYMBOL_BUTTON_SIZE;
        
        // Prüfe Hover über Favoriten-Button
        boolean favoritesHovered = lastMouseX >= pos.favoritesButtonX && lastMouseX < pos.favoritesButtonX + SORT_DROPDOWN_HEIGHT &&
                                   lastMouseY >= pos.favoritesButtonY && lastMouseY < pos.favoritesButtonY + SORT_DROPDOWN_HEIGHT;
        
        // Prüfe Hover über Kit-Button
        boolean kitHovered = lastMouseX >= pos.kitButtonX && lastMouseX < pos.kitButtonX + KIT_BUTTON_SIZE &&
                             lastMouseY >= pos.kitButtonY && lastMouseY < pos.kitButtonY + KIT_BUTTON_SIZE;
        
        boolean applyHovered = lastMouseX >= pos.applyButtonX && lastMouseX < pos.applyButtonX + pos.applyButtonWidth &&
                               lastMouseY >= pos.applyButtonY && lastMouseY < pos.applyButtonY + SORT_DROPDOWN_HEIGHT;
        
        // Rendere Tooltip für Hilfe-Button
        if (helpHovered && !helpScreenOpen) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("Hilfs Übersicht"));
            // Minecraft's drawTooltip passt automatisch die Position an, damit der Tooltip nicht aus dem Bildschirm rausgeht
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
        
        if (filterHovered && !FilterMenu.isOpen()) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("Filter"));
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
        
        // Rendere Tooltip für Symbol-Button
        if (symbolHovered) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("Sonderzeichen"));
            // Berechne Tooltip-Position: Wenn nicht genug Platz rechts ist, verschiebe nach links
            int tooltipX = lastMouseX;
            int tooltipWidth = client.font.width("Sonderzeichen") + 10; // Geschätzte Breite
            int screenWidth = client.getWindow().getGuiScaledWidth();
            
            // Wenn Tooltip rechts rausgehen würde, verschiebe nach links
            if (tooltipX + tooltipWidth > screenWidth - 10) {
                tooltipX = screenWidth - tooltipWidth - 10;
            }
            
            context.setComponentTooltipForNextFrame(client.font, tooltip, tooltipX, lastMouseY);
        }
        
        // Rendere Tooltip für Favoriten-Button
        if (favoritesHovered) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("Favoriten"));
            // Minecraft's drawTooltip passt automatisch die Position an
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
        
        // Rendere Tooltip für Kit-Button
        if (kitHovered) {
            List<Component> tooltip = new ArrayList<>();
            // Hole aktuelle Kit-Auswahl
            net.felix.utilities.Town.kits.filter.KitFilterUtility.KitSelection kitSelection = 
                net.felix.utilities.Town.kits.filter.KitFilterUtility.getKitSelection(KIT_BUTTON_INDEX);
            
            if (kitSelection != null) {
                tooltip.add(Component.literal("Linksklick: Nach Kit Suchen"));
                tooltip.add(Component.literal("Rechtsklick: Kit auswählen"));
                tooltip.add(Component.empty());
                tooltip.add(Component.literal(kitSelection.getDisplayName())); // z.B. "Münz-Kit Stufe 3"
            } else {
                tooltip.add(Component.literal("Linksklick: Nach Kit Suchen"));
                tooltip.add(Component.literal("Rechtsklick: Kit auswählen"));
            }
            // Minecraft's drawTooltip passt automatisch die Position an
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
        
        if (applyHovered) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("Filterung in geöffnetem Inventar anwenden"));
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
        
        // Prüfe Hover über Viewer-Einstellungen-Button (über dem Einklappen-Button)
        int sideButtonX = getSideButtonX(pos);
        int settingsButtonY = getViewerSettingsButtonY(pos);
        boolean settingsHovered = !isViewerSettingsMenuOpen
                && lastMouseX >= sideButtonX && lastMouseX < sideButtonX + MINIMIZE_BUTTON_SIZE
                && lastMouseY >= settingsButtonY && lastMouseY < settingsButtonY + MINIMIZE_BUTTON_SIZE;
        if (settingsHovered) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("Anzeige-Einstellungen"));
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        } else if (isViewerSettingsMenuOpen) {
            int menuWidth = getViewerSettingsMenuWidth();
            int menuX = sideButtonX - menuWidth;
            int menuButtonWidth = MINIMIZE_BUTTON_SIZE;
            int costsButtonX = getViewerSettingsCostsButtonX(menuX);
            int ownedButtonX = getViewerSettingsOwnedButtonX(menuX);
            if (lastMouseX >= costsButtonX && lastMouseX < costsButtonX + menuButtonWidth
                    && lastMouseY >= settingsButtonY && lastMouseY < settingsButtonY + MINIMIZE_BUTTON_SIZE) {
                List<Component> tooltip = new ArrayList<>();
                tooltip.add(Component.literal(showCosts ? "Kosten ausblenden" : "Kosten anzeigen"));
                context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
            } else if (lastMouseX >= ownedButtonX && lastMouseX < ownedButtonX + menuButtonWidth
                    && lastMouseY >= settingsButtonY && lastMouseY < settingsButtonY + MINIMIZE_BUTTON_SIZE) {
                List<Component> tooltip = new ArrayList<>();
                tooltip.add(Component.literal("Gesammelte Materialien/Ressourcen in Kosten und"));
                tooltip.add(Component.literal(showOwnedResources
                        ? "Herstellungs-Anzahl ausblenden"
                        : "Herstellungs-Anzahl einblenden"));
                context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
            }
        }

        // Prüfe Hover über Minimierungs-Button (außerhalb des Overlays, am linken Rand)
        int minimizeButtonY = getMinimizeButtonY(pos);
        boolean minimizeHovered = lastMouseX >= sideButtonX && lastMouseX < sideButtonX + MINIMIZE_BUTTON_SIZE
                && lastMouseY >= minimizeButtonY && lastMouseY < minimizeButtonY + MINIMIZE_BUTTON_SIZE;
        
        // Rendere Tooltip für Minimierungs-Button
        if (minimizeHovered) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("ItemViewer einklappen"));
            String hotkeyText = getToggleHotkeyText();
            tooltip.add(Component.literal("(Hotkey: " + hotkeyText + ")"));
            // Minecraft's drawTooltip passt automatisch die Position an
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
    }

    /**
     * Rendert den minimierten Button (rechts unten am Screen)
     */
    public static void renderMinimizedButton(GuiGraphicsExtractor context, Minecraft client) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int[] bounds = computeMinimizedButtonBounds(screenWidth, screenHeight);
        int buttonX = bounds[0];
        int buttonY = bounds[1];
        int size = bounds[2];

        boolean allowHover = isViewerHoverAllowed();
        boolean isHovered = allowHover
                && lastMouseX >= buttonX && lastMouseX < buttonX + size
                && lastMouseY >= buttonY && lastMouseY < buttonY + size;

        drawFlatBox(context, buttonX, buttonY, size, size,
                isHovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE, UiTheme.BORDER);

        String maximizeSymbol = "◀";
        int textWidth = client.font.width(maximizeSymbol);
        int textX = buttonX + (size - textWidth) / 2;
        int textY = buttonY + (size - client.font.lineHeight) / 2 + 1;
        context.text(client.font, Component.literal(maximizeSymbol), textX, textY, UiTheme.TEXT, false);

        if (isHovered) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("ItemViewer ausklappen"));
            String hotkeyText = getToggleHotkeyText();
            tooltip.add(Component.literal("(Hotkey: " + hotkeyText + ")"));
            context.setComponentTooltipForNextFrame(client.font, tooltip, lastMouseX, lastMouseY);
        }
    }

    /**
     * Rendert Pagination-Buttons
     */
    private static void renderPagination(GuiGraphicsExtractor context, int x, int y, int width, boolean allowHover) {
        Minecraft client = Minecraft.getInstance();

        int itemsPerPage = ItemViewerGrid.computeItemsPerPage(currentGridAvailableWidth, currentGridAvailableHeight);
        int totalPages = (int) Math.ceil((double) filteredItems.size() / (double) itemsPerPage);
        if (totalPages == 0) totalPages = 1;

        String prevText = "< Zurück";
        String nextText = "Weiter >";
        String pageText = (currentPage + 1) + " / " + totalPages;
        int prevTextWidth = client.font.width(prevText);
        int nextTextWidth = client.font.width(nextText);
        int pageTextWidth = client.font.width(pageText);

        ViewerLayout.PaginationLayout layout = computePaginationLayout(
                x, width, prevTextWidth, nextTextWidth, pageTextWidth);
        int buttonHeight = PAGINATION_HEIGHT;
        int textY = y + (buttonHeight - client.font.lineHeight) / 2;

        boolean canGoPrevious = currentPage > 0;
        boolean prevHovered = allowHover && canGoPrevious
                && lastMouseX >= layout.prevX() && lastMouseX < layout.prevX() + layout.buttonWidth()
                && lastMouseY >= y && lastMouseY < y + buttonHeight;
        drawPaginationButton(context, client, layout.prevX(), y, layout.buttonWidth(), buttonHeight,
                prevText, canGoPrevious, prevHovered);

        context.text(client.font, Component.literal(pageText), layout.pageLabelX(), textY, UiTheme.TEXT_MUTED, false);

        boolean canGoNext = currentPage < totalPages - 1;
        boolean nextHovered = allowHover && canGoNext
                && lastMouseX >= layout.nextX() && lastMouseX < layout.nextX() + layout.buttonWidth()
                && lastMouseY >= y && lastMouseY < y + buttonHeight;
        drawPaginationButton(context, client, layout.nextX(), y, layout.buttonWidth(), buttonHeight,
                nextText, canGoNext, nextHovered);
    }

    private static void drawPaginationButton(GuiGraphicsExtractor context, Minecraft client,
                                             int x, int y, int width, int height,
                                             String label, boolean enabled, boolean hovered) {
        int bgColor = !enabled
                ? UiTheme.lerpColor(UiTheme.SURFACE, UiTheme.PANEL, 0.5f)
                : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        int borderColor = enabled ? UiTheme.BORDER : 0xFF252830;
        drawFlatBox(context, x, y, width, height, bgColor, borderColor);

        int maxTextWidth = Math.max(0, width - 6);
        String shown = label;
        if (client.font.width(shown) > maxTextWidth && maxTextWidth > 0) {
            shown = client.font.plainSubstrByWidth(shown, maxTextWidth);
        }
        int textX = x + (width - client.font.width(shown)) / 2;
        int textY = y + (height - client.font.lineHeight) / 2;
        int textColor = enabled ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        context.text(client.font, Component.literal(shown), textX, textY, textColor, false);
    }
}
