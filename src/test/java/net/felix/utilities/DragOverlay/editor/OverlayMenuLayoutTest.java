package net.felix.utilities.DragOverlay.editor;

import net.felix.utilities.DragOverlay.detail.DetailSettingsPanel;
import net.felix.utilities.Overall.npcalerts.ui.NpcAlertsSettingsScreen;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayMenuLayoutTest {

    @Test
    void rowIndexAtMatchesScrolledViewportAndRejectsOutsideHits() {
        int listX = 16;
        int listTop = 64;
        int listWidth = 280;
        int listBottom = 200;
        int rowHeight = UiTheme.ROW;
        int rowCount = 12;

        // Top and bottom of row 0 without scroll.
        assertEquals(0, NpcAlertsSettingsScreen.rowIndexAt(listX, listTop, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));
        assertEquals(0, NpcAlertsSettingsScreen.rowIndexAt(listX + 50, listTop + rowHeight - 1, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));
        assertEquals(1, NpcAlertsSettingsScreen.rowIndexAt(listX + 50, listTop + rowHeight, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));

        // With scroll offset = 10px, row 0 ends at listTop + 12.
        assertEquals(0, NpcAlertsSettingsScreen.rowIndexAt(listX + 20, listTop + 11, listX, listTop, listWidth, listBottom, rowHeight, 10, rowCount));
        assertEquals(1, NpcAlertsSettingsScreen.rowIndexAt(listX + 20, listTop + 12, listX, listTop, listWidth, listBottom, rowHeight, 10, rowCount));

        // Outside viewport bounds must return -1.
        assertEquals(-1, NpcAlertsSettingsScreen.rowIndexAt(listX - 1, listTop + 5, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));
        assertEquals(-1, NpcAlertsSettingsScreen.rowIndexAt(listX + listWidth, listTop + 5, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));
        assertEquals(-1, NpcAlertsSettingsScreen.rowIndexAt(listX + 10, listTop - 1, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));
        assertEquals(-1, NpcAlertsSettingsScreen.rowIndexAt(listX + 10, listBottom, listX, listTop, listWidth, listBottom, rowHeight, 0, rowCount));

        // Empty tail area below the last row must return -1.
        assertEquals(-1, NpcAlertsSettingsScreen.rowIndexAt(listX + 10, listTop + rowHeight * 2, listX, listTop, listWidth, listBottom, rowHeight, 0, 2));
        assertEquals(-1, NpcAlertsSettingsScreen.rowIndexAt(listX + 10, listTop + 5, listX, listTop, listWidth, listBottom, rowHeight, 0, 0));
    }

    @Test
    void rowLabelClickMissesToggleTrackWhileRowIndexAtHitsRow() {
        int listX = 16;
        int listTop = 64;
        int listWidth = 280;
        int listBottom = 220;
        int rowHeight = UiTheme.ROW;
        int gearSpace = 12 + UiTheme.GAP * 2;
        int toggleWidth = listWidth - gearSpace;

        // Click on the row label opens settings (rowIndexAt >= 0) and does not hit the toggle track.
        double labelClickX = listX + 24;
        double rowClickY = listTop + rowHeight + rowHeight / 2.0;
        assertEquals(1, NpcAlertsSettingsScreen.rowIndexAt(labelClickX, rowClickY, listX, listTop, listWidth, listBottom, rowHeight, 0, 5));
        assertFalse(UiToggle.isTrackHit(labelClickX, rowClickY, listX, listTop + rowHeight, toggleWidth, rowHeight));

        // Click on the gear icon also hits the row and misses the toggle track.
        double gearClickX = listX + listWidth - 6;
        assertEquals(1, NpcAlertsSettingsScreen.rowIndexAt(gearClickX, rowClickY, listX, listTop, listWidth, listBottom, rowHeight, 0, 5));
        assertFalse(UiToggle.isTrackHit(gearClickX, rowClickY, listX, listTop + rowHeight, toggleWidth, rowHeight));

        // Click on the switch track hits the toggle track.
        double trackClickX = UiToggle.trackX(listX, toggleWidth) + 4;
        assertTrue(UiToggle.isTrackHit(trackClickX, rowClickY, listX, listTop + rowHeight, toggleWidth, rowHeight));
    }

    @Test
    void detailPanelsFitAndScrollAt320x240() {
        int panelW = DetailSettingsPanel.panelWidth(320);
        int panelH = DetailSettingsPanel.panelHeight(240, 400);
        assertEquals(304, panelW);
        assertEquals(224, panelH);

        int viewH = panelH - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2;
        assertTrue(viewH > 0);
        assertTrue(UiScrollArea.maxScroll(400, viewH) > 0);
        assertEquals(400 - viewH, UiScrollArea.clampScroll(9999, 400, viewH));
    }
}
