package net.felix.utilities.Overall.itemviewer.ui;

import java.util.List;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewerLayoutTest {

    @Test
    void headerAndGridShareRightInnerEdgeWhenGridIsWiderThanHeader() {
        int gridCols = 14;
        int gridRows = 8;
        int gridW = gridCols * 18 + ViewerLayout.VIEWER_PADDING * 2;
        int gridH = 80 + gridRows * 18;
        ViewerPosition pos = ViewerLayout.computeViewerPosition(
                gridW, gridH, 100, 56, false,
                300, 960, 100, 166, 540, false);

        assertEquals(gridW, pos.viewerWidth);
        assertEquals(gridH, pos.viewerHeight);
        assertEquals(pos.viewerX + pos.viewerWidth - ViewerLayout.VIEWER_PADDING,
                pos.symbolButtonX + ViewerLayout.SYMBOL_BUTTON_SIZE);
        assertTrue(pos.searchWidth >= 40);
        int searchX = ViewerLayout.getSearchFieldX(pos);
        assertEquals(pos.symbolButtonX - ViewerLayout.VIEWER_GAP, searchX + pos.searchWidth);
        assertTrue(pos.applyButtonX + pos.applyButtonWidth <= pos.viewerX + pos.viewerWidth - ViewerLayout.VIEWER_PADDING);
        assertEquals(gridRows * 18, ViewerLayout.gridAvailableHeight(pos));
    }

    @Test
    void compactHeaderExpandsPanelToCoverAllControlsAndAlignsTopRightButtons() {
        int compactGridW = 2 * 18 + ViewerLayout.VIEWER_PADDING * 2;
        int compactGridH = 80 + 18;
        ViewerPosition pos = ViewerLayout.computeViewerPosition(
                compactGridW, compactGridH, 100, 56, true,
                0, 640, 0, 360, 360, true);

        int expectedMinW = ViewerLayout.computeMinRow2Width(100, 56);
        assertEquals(expectedMinW, pos.viewerWidth);
        assertEquals((640 - pos.viewerWidth) / 2, pos.viewerX);

        int compactX = ViewerLayout.kitCompactButtonX(pos);
        int compactY = ViewerLayout.kitCompactButtonY(pos);
        assertEquals(pos.helpButtonY, compactY);
        assertEquals(ViewerLayout.HELP_BUTTON_SIZE, ViewerLayout.KIT_COMPACT_BUTTON_SIZE);
        assertEquals(pos.viewerX + pos.viewerWidth - ViewerLayout.VIEWER_PADDING,
                compactX + ViewerLayout.KIT_COMPACT_BUTTON_SIZE);
        assertEquals(compactX - ViewerLayout.VIEWER_GAP - ViewerLayout.SYMBOL_BUTTON_SIZE, pos.symbolButtonX);
        assertTrue(pos.searchWidth >= 40);
        assertEquals(pos.symbolButtonX - ViewerLayout.VIEWER_GAP,
                ViewerLayout.getSearchFieldX(pos) + pos.searchWidth);
        assertEquals(pos.viewerX + pos.viewerWidth - ViewerLayout.VIEWER_PADDING,
                pos.applyButtonX + pos.applyButtonWidth);
    }

    @Test
    void headerStaysOnScreenBesideTheInventoryAtScaleFour() {
        // 480 px wide screen: centered inventory ends at 328, the viewer starts at 338
        int dropdown = ViewerLayout.fitDropdownWidth(100, 56, 480 - 338 - 2);
        ViewerPosition pos = ViewerLayout.computeViewerPosition(
                134, 224, dropdown, 56, false, 338, 480, 50, 166, 270, false);
        assertEquals(338, pos.viewerX);
        assertTrue(pos.viewerX + pos.viewerWidth <= 480);
        assertEquals(100, ViewerLayout.fitDropdownWidth(100, 56, 400));
    }

    @Test
    void paginationCentersLabelBetweenPrevAndNextButtons() {
        ViewerLayout.PaginationLayout layout = ViewerLayout.computePaginationLayout(20, 220, 42, 42, 24);
        assertEquals(20, layout.prevX());
        assertEquals(20 + 220 - layout.buttonWidth(), layout.nextX());
        int leftGap = layout.pageLabelX() - (layout.prevX() + layout.buttonWidth());
        int rightGap = layout.nextX() - (layout.pageLabelX() + 24);
        assertTrue(Math.abs(leftGap - rightGap) <= 1);
    }

    @Test
    void sortDropdownFlipsAboveWhenNearScreenBottom() {
        int[] below = ViewerLayout.computeSortDropdownListBounds(100, 80, 100, 6, 400);
        assertEquals(80 + ViewerLayout.SORT_DROPDOWN_HEIGHT + 1, below[1]);

        int[] above = ViewerLayout.computeSortDropdownListBounds(100, 320, 100, 6, 400);
        assertTrue(above[1] < 320);
        assertEquals(320 - above[3] - 1, above[1]);
    }

    @Test
    void searchFieldReservesClearButtonOnlyWhenTextIsPresent() {
        SearchFieldRenderer.SearchFieldLayout empty = SearchFieldRenderer.computeLayout(10, 20, 120, 9, false);
        SearchFieldRenderer.SearchFieldLayout filled = SearchFieldRenderer.computeLayout(10, 20, 120, 9, true);

        assertFalse(empty.hasClear());
        assertTrue(filled.hasClear());
        assertTrue(filled.textMaxWidth() < empty.textMaxWidth());
        assertTrue(filled.textX() + filled.textMaxWidth() < filled.clearX());
        assertEquals(0, SearchFieldRenderer.computeTextScrollOffset(20, filled.textMaxWidth()));
        assertTrue(SearchFieldRenderer.computeTextScrollOffset(200, filled.textMaxWidth()) > 0);
    }

    @Test
    void helpOverlayShrinksToFitWhenTallAndEnablesScrollAreaWhenShort() {
        HelpOverlay.HelpPanelFrame fits = HelpOverlay.computePanelFrame(800, 600, 220, 240);
        assertFalse(fits.scrollable());
        assertEquals(UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING * 2 + 220, fits.boxHeight());
        assertEquals(fits.boxWidth() - UiTheme.PADDING * 2, fits.contentWidth());

        HelpOverlay.HelpPanelFrame scrolls = HelpOverlay.computePanelFrame(800, 240, 320, 350);
        assertTrue(scrolls.scrollable());
        assertEquals(240 - 16, scrolls.boxHeight());
        assertEquals(scrolls.boxWidth() - UiTheme.PADDING * 2 - UiScrollArea.scrollbarWidth() - UiTheme.GAP,
                scrolls.contentWidth());
    }

    @Test
    void categoryButtonsWrapUniformlyAndTagPopupStaysInBounds() {
        List<Integer> widths = List.of(50, 100, 70, 50, 80, 75, 55, 65, 70, 50);
        List<CategoryButtons.ButtonRect> rects = CategoryButtons.layoutCategoryButtons(widths, 10, 20, 200);
        assertEquals(widths.size(), rects.size());
        for (CategoryButtons.ButtonRect rect : rects) {
            assertEquals(UiTheme.BUTTON_HEIGHT, rect.height());
            assertTrue(rect.x() >= 10);
            assertTrue(rect.x() + rect.width() <= 210);
        }
        assertTrue(CategoryButtons.computeCategoryButtonsHeight(widths, 200) > UiTheme.BUTTON_HEIGHT);

        CategoryButtons.TagPopupLayout popup = CategoryButtons.computeTagPopupLayout(
                180, 220, 60, 20,
                List.of(40, 45, 50, 42, 48, 40, 40, 40, 40, 40, 60),
                9,
                20, 20, 240, 240,
                400, 300);
        assertEquals(2, popup.columnWidths().size());
        assertTrue(popup.x() >= 4 && popup.x() + popup.width() <= 256);
        assertTrue(popup.y() >= 4 && popup.y() + popup.height() <= 256);
    }
}
