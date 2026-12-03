package net.felix.utilities.Overall.itemviewer.ui;

import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Overall.itemviewer.search.SortMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.KIT_BUTTON_SIZE;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.getApplyButtonWidth;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.isKitEditorMode;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.kitEditorBackgroundScreen;
import static net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.resolveKitEditorViewerPosition;
import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.currentPage;
import static net.felix.utilities.Overall.itemviewer.search.ItemFilterPipeline.invalidatePageItemsCache;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerButtonsRenderer.VIEWER_SETTINGS_MENU_BUTTON_COUNT;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.helpScreenOpen;

/**
 * Groessen- und Positionsberechnung des Item Viewers relativ zum Inventar.
 */
public final class ViewerLayout {

    private ViewerLayout() {
    }

    private static int cachedSortDropdownWidth = -1;

    private static ViewerPosition cachedHandledViewerPosition;

    private static AbstractContainerScreen<?> cachedHandledViewerPositionScreen;

    private static int cachedViewerScreenWidth = -1;

    private static int cachedViewerScreenHeight = -1;

    private static int cachedViewerInventoryX = -1;

    private static int cachedViewerInventoryWidth = -1;

    private static int cachedViewerInventoryY = -1;

    private static int cachedViewerInventoryHeight = -1;

    private static int cachedViewerMaxSlots = -1;

    private static java.lang.reflect.Field handledScreenXField;

    private static java.lang.reflect.Field handledScreenYField;

    private static java.lang.reflect.Field handledScreenBackgroundWidthField;

    private static java.lang.reflect.Field handledScreenBackgroundHeightField;

    private static boolean handledScreenFieldsResolved = false;

    private static final int VIEWER_VERTICAL_MARGIN = 10;

    // Pagination
    // Aktuelle verfügbare Grid-Breite (wird dynamisch berechnet)
    public static int currentGridAvailableWidth = 108; // Standard: 6 Spalten * 18px

    // Aktuelle verfügbare Grid-Höhe (wird dynamisch berechnet)
    public static int currentGridAvailableHeight = 144; // Standard: 8 Zeilen * 18px

    /**
     * Berechnet die Viewer-Position für nicht-AbstractContainerScreen Screens
     */
    /**
     * Viewer-Breite/-Höhe aus maximalem Platz; Grid höchstens laut Config ({@link CCLiveUtilitiesConfig#getItemViewerMaxSlots()} Slots).
     */
    private static int[] computeViewerSize(int maxViewerWidth, int maxViewerHeight) {
        if (net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.useCompactKit()) {
            int slot = ItemViewerGrid.getSlotSize();
            int maxColumns = Math.max(1, (maxViewerWidth - VIEWER_PADDING * 2) / slot);
            int maxRows = Math.max(1, (maxViewerHeight - VIEWER_GRID_CHROME_HEIGHT) / slot);
            int[] compact = net.felix.utilities.Overall.itemviewer.kit.KitCompactLayout.gridForCount(
                    net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.compactItemCount, maxColumns, maxRows);
            return new int[] {
                    compact[0] * slot + VIEWER_PADDING * 2,
                    VIEWER_GRID_CHROME_HEIGHT + compact[1] * slot
            };
        }
        int minViewerWidth = ItemViewerGrid.getDefaultGridWidth() + VIEWER_PADDING * 2;
        int gridSpaceW = Math.max(ItemViewerGrid.getDefaultGridWidth(), maxViewerWidth - VIEWER_PADDING * 2);
        int gridSpaceH = Math.max(ItemViewerGrid.getGridHeight(), maxViewerHeight - VIEWER_GRID_CHROME_HEIGHT);
        int[] grid = ItemViewerGrid.computeGridDimensions(gridSpaceW, gridSpaceH);
        int viewerWidth = Math.max(minViewerWidth, grid[0] * ItemViewerGrid.getSlotSize() + VIEWER_PADDING * 2);
        int viewerHeight = VIEWER_GRID_CHROME_HEIGHT + grid[1] * ItemViewerGrid.getSlotSize();
        return new int[] { viewerWidth, viewerHeight };
    }

    public static ViewerPosition calculateViewerPositionForScreen(Screen screen) {
        Minecraft client = Minecraft.getInstance();

        int screenWidth = screen.width;
        int screenHeight = screen.height;

        int maxViewerWidth = screenWidth - VIEWER_PADDING * 2;
        int maxAllowedWidth = (int) (screenWidth * 0.4);
        int cappedMaxWidth = Math.min(maxViewerWidth, maxAllowedWidth);
        int maxViewerHeight = screenHeight - VIEWER_PADDING * 2;
        int[] viewerSize = computeViewerSize(cappedMaxWidth, maxViewerHeight);

        int dropdownWidth = getSortDropdownWidth(client);
        int applyButtonWidth = getApplyButtonWidth(client);
        boolean kitFilterActive = net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.kitFilterActive;

        return computeViewerPosition(
                viewerSize[0], viewerSize[1],
                dropdownWidth, applyButtonWidth,
                kitFilterActive,
                0, screenWidth, 0, screenHeight, screenHeight,
                true);
    }

    /** Reine Layout-Berechnung für Position und Header-Elemente ohne Minecraft-Client-Abhängigkeit. */
    public static ViewerPosition computeViewerPosition(
            int gridViewerWidth, int gridViewerHeight,
            int dropdownWidth, int applyButtonWidth,
            boolean kitFilterActive,
            int baseViewerX, int screenWidth, int referenceY, int referenceHeight, int screenHeight,
            boolean centerHorizontally) {
        int minHeaderWidth = Math.max(
                computeMinRow1Width(kitFilterActive),
                computeMinRow2Width(dropdownWidth, applyButtonWidth));
        int viewerWidth = Math.max(gridViewerWidth, minHeaderWidth);
        int viewerHeight = gridViewerHeight;

        int viewerX = centerHorizontally
                ? Math.max(VIEWER_PADDING, (screenWidth - viewerWidth) / 2)
                : baseViewerX;
        int viewerY = computeCenteredViewerY(screenHeight, referenceY, referenceHeight, viewerHeight);

        int helpButtonX = viewerX + VIEWER_PADDING;
        int helpButtonY = viewerY + VIEWER_PADDING;
        int filterButtonX = helpButtonX + HELP_BUTTON_SIZE + VIEWER_GAP;
        int filterButtonY = helpButtonY;

        int rightInnerEdge = viewerX + viewerWidth - VIEWER_PADDING;
        int symbolButtonX = kitFilterActive
                ? rightInnerEdge - KIT_COMPACT_BUTTON_SIZE - VIEWER_GAP - SYMBOL_BUTTON_SIZE
                : rightInnerEdge - SYMBOL_BUTTON_SIZE;
        int symbolButtonY = helpButtonY;

        int searchX = filterButtonX + FILTER_BUTTON_SIZE + VIEWER_GAP;
        int searchWidth = Math.max(MIN_SEARCH_WIDTH, symbolButtonX - VIEWER_GAP - searchX);

        int dropdownX = viewerX + VIEWER_PADDING;
        int dropdownY = helpButtonY + SEARCH_HEIGHT + VIEWER_GAP;

        int favoritesButtonX = dropdownX + dropdownWidth + VIEWER_GAP;
        int favoritesButtonY = dropdownY;

        int kitButtonX = favoritesButtonX + SORT_DROPDOWN_HEIGHT + VIEWER_GAP;
        int kitButtonY = dropdownY;

        int applyButtonX = kitButtonX + KIT_BUTTON_SIZE + VIEWER_GAP;
        int applyButtonY = dropdownY;

        return new ViewerPosition(
                viewerX, viewerY, viewerWidth, viewerHeight,
                dropdownX, dropdownY, dropdownWidth, searchWidth,
                helpButtonX, helpButtonY, filterButtonX, filterButtonY,
                symbolButtonX, symbolButtonY,
                favoritesButtonX, favoritesButtonY, kitButtonX, kitButtonY,
                applyButtonX, applyButtonY, applyButtonWidth);
    }

    public static int computeMinRow1Width(boolean kitFilterActive) {
        return VIEWER_PADDING
                + HELP_BUTTON_SIZE + VIEWER_GAP
                + FILTER_BUTTON_SIZE + VIEWER_GAP
                + MIN_SEARCH_WIDTH + VIEWER_GAP
                + SYMBOL_BUTTON_SIZE
                + (kitFilterActive ? VIEWER_GAP + KIT_COMPACT_BUTTON_SIZE : 0)
                + VIEWER_PADDING;
    }

    /** Shrinks the sort dropdown so the header fits beside the inventory instead of leaving the screen. */
    static int fitDropdownWidth(int wanted, int applyButtonWidth, int room) {
        int fitting = room - computeMinRow2Width(0, applyButtonWidth);
        return Math.min(wanted, Math.max(MIN_DROPDOWN_WIDTH, fitting));
    }

    public static int computeMinRow2Width(int dropdownWidth, int applyButtonWidth) {
        return VIEWER_PADDING
                + dropdownWidth + VIEWER_GAP
                + SORT_DROPDOWN_HEIGHT + VIEWER_GAP
                + KIT_BUTTON_SIZE + VIEWER_GAP
                + applyButtonWidth
                + VIEWER_PADDING;
    }

    public static int getSearchFieldX(ViewerPosition pos) {
        return pos.filterButtonX + FILTER_BUTTON_SIZE + VIEWER_GAP;
    }

    // UI-Konstanten (abgestimmt auf UiTheme.GAP / UiTheme.BUTTON_HEIGHT, ohne äußere Bounds zu vergrößern)
    public static final int VIEWER_PADDING = 4;

    static final int VIEWER_GAP = 4;

    public static final int SEARCH_HEIGHT = 20;

    static final int HELP_BUTTON_SIZE = 20;

    static final int FILTER_BUTTON_SIZE = 20;

    public static final int SORT_DROPDOWN_HEIGHT = 20;

    static final int SORT_OPTION_HEIGHT = 18;

    static final int SORT_DROPDOWN_PADDING = 5;

    static final int SORT_DROPDOWN_CHEVRON_AREA = 14;

    static final int PAGINATION_HEIGHT = 20;

    /** Höhe der UI oberhalb/unterhalb des Item-Grids (Padding, Suche, Dropdown, Pagination). */
    private static final int VIEWER_GRID_CHROME_HEIGHT =
            VIEWER_PADDING + SEARCH_HEIGHT + VIEWER_GAP + SORT_DROPDOWN_HEIGHT + VIEWER_GAP
                    + VIEWER_GAP + PAGINATION_HEIGHT + VIEWER_PADDING;

    static final int MINIMIZE_BUTTON_SIZE = 20; // Größe des Minimierungs-Buttons

    private static final int SIDE_BUTTON_GAP = 4;

    private static final int MIN_SEARCH_WIDTH = 40;

    private static final int MIN_DROPDOWN_WIDTH = 24;

    // Symbol-Button Variablen (für @, <, >)
    static final int SYMBOL_BUTTON_SIZE = 20; // Gleiche Höhe wie Dropdown für symmetrisches Aussehen

    static final int KIT_COMPACT_BUTTON_SIZE = 20;

    static int kitCompactButtonX(ViewerPosition pos) {
        return pos.viewerX + pos.viewerWidth - VIEWER_PADDING - KIT_COMPACT_BUTTON_SIZE;
    }

    static int kitCompactButtonY(ViewerPosition pos) {
        return pos.viewerY + VIEWER_PADDING;
    }

    static int gridY(ViewerPosition pos) {
        return pos.dropdownY + SORT_DROPDOWN_HEIGHT + VIEWER_GAP;
    }

    static int paginationY(ViewerPosition pos) {
        return pos.viewerY + pos.viewerHeight - PAGINATION_HEIGHT - VIEWER_PADDING;
    }

    static int gridAvailableWidth(ViewerPosition pos) {
        return Math.max(0, pos.viewerWidth - VIEWER_PADDING * 2);
    }

    static int gridAvailableHeight(ViewerPosition pos) {
        return Math.max(0, paginationY(pos) - VIEWER_GAP - gridY(pos));
    }

    static int getSymbolMenuWidth() {
        return 1 + SYMBOL_BUTTON_SIZE * 3 + 2 + 1;
    }

    static int getSymbolMenuX(ViewerPosition pos) {
        return pos.symbolButtonX - getSymbolMenuWidth();
    }

    static int getSymbolMenuButtonX(int menuX, int index) {
        return menuX + 1 + index * (SYMBOL_BUTTON_SIZE + 1);
    }

    static int getViewerSettingsMenuWidth() {
        // Linker Rand (1px) + Buttons + Trennlinie dazwischen + rechter Rand (1px)
        return 1 + MINIMIZE_BUTTON_SIZE * VIEWER_SETTINGS_MENU_BUTTON_COUNT
                + (VIEWER_SETTINGS_MENU_BUTTON_COUNT - 1) + 1;
    }

    static int getViewerSettingsCostsButtonX(int menuX) {
        return menuX + 1;
    }

    static int getViewerSettingsOwnedButtonX(int menuX) {
        return menuX + 1 + MINIMIZE_BUTTON_SIZE + 1;
    }

    static int getSideButtonX(ViewerPosition pos) {
        return pos.viewerX - MINIMIZE_BUTTON_SIZE - SIDE_BUTTON_GAP;
    }

    static int getMinimizeButtonY(ViewerPosition pos) {
        return paginationY(pos);
    }

    static int getViewerSettingsButtonY(ViewerPosition pos) {
        return getMinimizeButtonY(pos) - MINIMIZE_BUTTON_SIZE - SIDE_BUTTON_GAP;
    }

    public record PaginationLayout(int prevX, int nextX, int buttonWidth, int pageLabelX) {
    }

    public static PaginationLayout computePaginationLayout(
            int x, int width, int prevTextWidth, int nextTextWidth, int pageTextWidth) {
        int buttonWidth = Math.max(prevTextWidth, nextTextWidth) + 12;
        int maxButtonsWidth = Math.max(32, width - pageTextWidth - VIEWER_GAP * 2);
        if (buttonWidth * 2 > maxButtonsWidth) {
            buttonWidth = Math.max(16, maxButtonsWidth / 2);
        }
        int prevX = x;
        int nextX = x + width - buttonWidth;
        int betweenLeft = prevX + buttonWidth;
        int betweenWidth = Math.max(0, nextX - betweenLeft);
        int pageLabelX = betweenLeft + (betweenWidth - pageTextWidth) / 2;
        return new PaginationLayout(prevX, nextX, buttonWidth, pageLabelX);
    }

    public static int[] computeSortDropdownListBounds(
            int dropdownX, int dropdownY, int dropdownWidth, int optionCount, int screenHeight) {
        int listHeight = Math.max(0, optionCount) * SORT_OPTION_HEIGHT + 2;
        int belowY = dropdownY + SORT_DROPDOWN_HEIGHT + 1;
        int listY;
        if (belowY + listHeight <= screenHeight - 4) {
            listY = belowY;
        } else {
            listY = Math.max(4, dropdownY - listHeight - 1);
        }
        // A shrunken dropdown button still opens a list that is wide enough for its options.
        return new int[] { dropdownX, listY, Math.max(dropdownWidth, cachedSortDropdownWidth), listHeight };
    }

    public static int[] computeMinimizedButtonBounds(int screenWidth, int screenHeight) {
        int x = screenWidth - MINIMIZE_BUTTON_SIZE - 10;
        int y = screenHeight - MINIMIZE_BUTTON_SIZE - 10;
        return new int[] { x, y, MINIMIZE_BUTTON_SIZE, MINIMIZE_BUTTON_SIZE };
    }

    public static ViewerPosition resolveViewerPositionForMouseInput(Minecraft client) {
        if (isKitEditorMode()) {
            return resolveKitEditorViewerPosition();
        }
        if (net.felix.utilities.Overall.itemviewer.ui.ViewerState.externalGridPick != null && client.gui.screen() != null) {
            return calculateViewerPositionBesideCenteredInventory(client.gui.screen());
        }
        if (client.gui.screen() == null) {
            return null;
        }
        AbstractContainerScreen<?> handledScreen = resolveAbstractContainerScreenForInput(client);
        if (handledScreen == null) {
            return null;
        }
        String currentTitle = handledScreen.getTitle().getString();
        if (net.felix.utilities.Other.glyphs.ZeichenUtility.shouldHideItemViewerForInventoryTitle(currentTitle)
                && !helpScreenOpen) {
            return null;
        }
        return getOrCalculateViewerPosition(handledScreen, client.gui.screen());
    }

    /**
     * Berechnet die Viewer-Position und Dimensionen (wird für Rendering und Klick-Handling verwendet)
     */
    public static void invalidateViewerPositionCache() {
        cachedHandledViewerPosition = null;
        cachedHandledViewerPositionScreen = null;
        cachedViewerMaxSlots = -1;
    }

    public static void onMaxSlotsConfigChanged() {
        invalidateViewerPositionCache();
        invalidatePageItemsCache();
        currentPage = 0;
    }

    public static ViewerPosition getOrCalculateViewerPosition(AbstractContainerScreen<?> handledScreen, Screen screen) {
        int inventoryX = readAbstractContainerScreenInventoryX(handledScreen, screen);
        int inventoryWidth = readAbstractContainerScreenInventoryWidth(handledScreen);
        int inventoryY = readAbstractContainerScreenInventoryY(handledScreen, screen);
        int inventoryHeight = readAbstractContainerScreenInventoryHeight(handledScreen);
        int maxSlots = CCLiveUtilitiesConfig.getItemViewerMaxSlots();
        if (cachedHandledViewerPosition != null
                && cachedHandledViewerPositionScreen == handledScreen
                && cachedViewerScreenWidth == screen.width
                && cachedViewerScreenHeight == screen.height
                && cachedViewerInventoryX == inventoryX
                && cachedViewerInventoryWidth == inventoryWidth
                && cachedViewerInventoryY == inventoryY
                && cachedViewerInventoryHeight == inventoryHeight
                && cachedViewerMaxSlots == maxSlots) {
            return cachedHandledViewerPosition;
        }
        cachedHandledViewerPosition = calculateViewerPosition(handledScreen, screen, inventoryX, inventoryWidth);
        cachedHandledViewerPositionScreen = handledScreen;
        cachedViewerScreenWidth = screen.width;
        cachedViewerScreenHeight = screen.height;
        cachedViewerInventoryX = inventoryX;
        cachedViewerInventoryWidth = inventoryWidth;
        cachedViewerInventoryY = inventoryY;
        cachedViewerInventoryHeight = inventoryHeight;
        cachedViewerMaxSlots = maxSlots;
        return cachedHandledViewerPosition;
    }

    private static void resolveAbstractContainerScreenFields() {
        if (handledScreenFieldsResolved) {
            return;
        }
        try {
            handledScreenXField = AbstractContainerScreen.class.getDeclaredField("leftPos");
            handledScreenXField.setAccessible(true);
        } catch (Exception ignored) {
        }
        try {
            handledScreenYField = AbstractContainerScreen.class.getDeclaredField("topPos");
            handledScreenYField.setAccessible(true);
        } catch (Exception ignored) {
        }
        try {
            handledScreenBackgroundWidthField = AbstractContainerScreen.class.getDeclaredField("imageWidth");
            handledScreenBackgroundWidthField.setAccessible(true);
        } catch (Exception ignored) {
        }
        try {
            handledScreenBackgroundHeightField = AbstractContainerScreen.class.getDeclaredField("imageHeight");
            handledScreenBackgroundHeightField.setAccessible(true);
        } catch (Exception ignored) {
        }
        handledScreenFieldsResolved = true;
    }

    private static int readAbstractContainerScreenInventoryX(AbstractContainerScreen<?> handledScreen, Screen screen) {
        resolveAbstractContainerScreenFields();
        if (handledScreenXField != null) {
            try {
                return handledScreenXField.getInt(handledScreen);
            } catch (Exception ignored) {
            }
        }
        int width = readAbstractContainerScreenInventoryWidth(handledScreen);
        return (screen.width - width) / 2;
    }

    private static int readAbstractContainerScreenInventoryWidth(AbstractContainerScreen<?> handledScreen) {
        resolveAbstractContainerScreenFields();
        if (handledScreenBackgroundWidthField != null) {
            try {
                return handledScreenBackgroundWidthField.getInt(handledScreen);
            } catch (Exception ignored) {
            }
        }
        return 176;
    }

    private static int readAbstractContainerScreenInventoryY(AbstractContainerScreen<?> handledScreen, Screen screen) {
        resolveAbstractContainerScreenFields();
        if (handledScreenYField != null) {
            try {
                return handledScreenYField.getInt(handledScreen);
            } catch (Exception ignored) {
            }
        }
        int height = readAbstractContainerScreenInventoryHeight(handledScreen);
        return (screen.height - height) / 2;
    }

    private static int readAbstractContainerScreenInventoryHeight(AbstractContainerScreen<?> handledScreen) {
        resolveAbstractContainerScreenFields();
        if (handledScreenBackgroundHeightField != null) {
            try {
                return handledScreenBackgroundHeightField.getInt(handledScreen);
            } catch (Exception ignored) {
            }
        }
        return 166;
    }

    /** Vertikal zentriert (gleicher Abstand oben/unten), am Inventar ausgerichtet wenn möglich. */
    private static int computeCenteredViewerY(int screenHeight, int referenceY, int referenceHeight, int viewerHeight) {
        int viewerY = referenceY + (referenceHeight - viewerHeight) / 2;
        int maxY = screenHeight - viewerHeight - VIEWER_VERTICAL_MARGIN;
        return Math.max(VIEWER_VERTICAL_MARGIN, Math.min(viewerY, maxY));
    }

    private static int getSortDropdownWidth(Minecraft client) {
        if (cachedSortDropdownWidth > 0) {
            return cachedSortDropdownWidth;
        }
        int maxDropdownWidth = 0;
        for (SortMode mode : SortMode.values()) {
            int textWidth = client.font.width(mode.getDisplayName());
            maxDropdownWidth = Math.max(maxDropdownWidth, textWidth);
        }
        cachedSortDropdownWidth = maxDropdownWidth + SORT_DROPDOWN_PADDING + SORT_DROPDOWN_CHEVRON_AREA + 4;
        return cachedSortDropdownWidth;
    }

    private static ViewerPosition calculateViewerPosition(AbstractContainerScreen<?> handledScreen, Screen screen, int inventoryX, int inventoryWidth) {
        int inventoryY = readAbstractContainerScreenInventoryY(handledScreen, screen);
        int inventoryHeight = readAbstractContainerScreenInventoryHeight(handledScreen);
        return buildViewerPositionForInventoryArea(screen, inventoryX, inventoryWidth, inventoryY, inventoryHeight);
    }

    /** Gleiche Viewer-Position wie neben einem zentrierten Schmied-Inventar (176×166). */
    public static ViewerPosition calculateViewerPositionBesideCenteredInventory(Screen screen) {
        int inventoryWidth = 176;
        int inventoryHeight = 166;
        int inventoryX = (screen.width - inventoryWidth) / 2;
        int inventoryY = (screen.height - inventoryHeight) / 2;
        return buildViewerPositionForInventoryArea(screen, inventoryX, inventoryWidth, inventoryY, inventoryHeight);
    }

    private static ViewerPosition buildViewerPositionForInventoryArea(Screen screen, int inventoryX, int inventoryWidth,
            int inventoryY, int inventoryHeight) {
        Minecraft client = Minecraft.getInstance();

        int availableWidthRight = screen.width - (inventoryX + inventoryWidth) - 10;
        int availableWidthLeft = inventoryX - 20;

        boolean placeRight = availableWidthRight >= ItemViewerGrid.getDefaultGridWidth() + 10;
        int viewerX;
        int maxViewerWidth;

        if (placeRight) {
            viewerX = inventoryX + inventoryWidth + 10;
            maxViewerWidth = screen.width - viewerX - 10;
        } else {
            viewerX = 10;
            maxViewerWidth = availableWidthLeft;
        }

        int maxAllowedWidth = Math.min(maxViewerWidth, (int) (screen.width * 0.4));
        int maxViewerHeight = screen.height - 20;
        int[] viewerSize = computeViewerSize(maxAllowedWidth, maxViewerHeight);

        int dropdownWidth = getSortDropdownWidth(client);
        int applyButtonWidth = getApplyButtonWidth(client);
        boolean kitFilterActive = net.felix.utilities.Overall.itemviewer.kit.KitEditorMode.kitFilterActive;
        int headerRoom = placeRight ? screen.width - viewerX - 2 : maxViewerWidth;
        dropdownWidth = fitDropdownWidth(dropdownWidth, applyButtonWidth, headerRoom);

        return computeViewerPosition(
                viewerSize[0], viewerSize[1],
                dropdownWidth, applyButtonWidth,
                kitFilterActive,
                viewerX, screen.width, inventoryY, inventoryHeight, screen.height,
                false);
    }

    static AbstractContainerScreen<?> resolveAbstractContainerScreenForInput(Minecraft client) {
        if (client.gui.screen() == null) {
            return null;
        }
        if (isKitEditorMode() && kitEditorBackgroundScreen != null) {
            return kitEditorBackgroundScreen;
        }
        if (client.gui.screen() instanceof AbstractContainerScreen<?> handledScreen) {
            return handledScreen;
        }
        return null;
    }
}
