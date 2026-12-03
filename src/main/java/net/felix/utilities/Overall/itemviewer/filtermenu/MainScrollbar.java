package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.function.ToIntFunction;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuDimensions.SCROLLBAR_GAP;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuLayout.layoutGroups;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.contentHeight;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.mainScroll;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.scrollOffset;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.scrollbarDragging;
import static net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenuState.viewportHeight;

/**
 * Scrollbar des Filter-Menues auf Basis von UiScrollArea.
 */
public final class MainScrollbar {

    private MainScrollbar() {
    }

    static int clampScrollOffset(int offset) {
        mainScroll.setScrollOffset(offset);
        return mainScroll.getScrollOffset();
    }

    static void finalizeScrollLayout(PanelLayout layout, Font tr) {
        finalizeScrollLayout(layout, tr::width, tr.lineHeight);
    }

    static void finalizeScrollLayout(PanelLayout layout, ToIntFunction<String> textWidth, int lineHeight) {
        layoutGroups(textWidth, lineHeight, layout.contentX, layout.contentTop, layout.contentWidth);
        viewportHeight = Math.max(1, layout.contentBottom - layout.contentTop);
        mainScroll.setViewHeight(viewportHeight);
        // Only measured here: setting the shorter height without scrollbar would clamp the offset every frame.
        layout.scrollable = contentHeight > viewportHeight;
        if (layout.scrollable) {
            int scrollContentWidth = Math.max(40, layout.contentWidth - UiScrollArea.scrollbarWidth() - SCROLLBAR_GAP);
            layoutGroups(textWidth, lineHeight, layout.contentX, layout.contentTop, scrollContentWidth);
            layout.scrollBarX = layout.contentX + layout.contentWidth - UiScrollArea.scrollbarWidth();
            layout.contentScrollRight = layout.scrollBarX - SCROLLBAR_GAP;
        } else {
            layout.scrollBarX = 0;
            layout.contentScrollRight = layout.contentX + layout.contentWidth;
        }
        mainScroll.setContentHeight(contentHeight);
        scrollOffset = mainScroll.getScrollOffset();
    }

    static void renderScrollbar(GuiGraphicsExtractor context, PanelLayout layout) {
        if (!layout.scrollable) {
            return;
        }
        mainScroll.drawScrollbar(context, layout.scrollBarX, layout.contentTop, layout.contentBottom - layout.contentTop);
    }

    static boolean handleScrollbarClick(double mouseX, double mouseY, PanelLayout layout) {
        if (!layout.scrollable) {
            return false;
        }
        int trackHeight = layout.contentBottom - layout.contentTop;
        if (mainScroll.mouseClicked(mouseX, mouseY, 0, layout.scrollBarX, layout.contentTop, trackHeight)) {
            scrollbarDragging = true;
            scrollOffset = mainScroll.getScrollOffset();
            return true;
        }
        return false;
    }

    static boolean handleScrollbarDrag(double mouseX, double mouseY, int button, PanelLayout layout) {
        if (!scrollbarDragging || button != 0) {
            return false;
        }
        int trackHeight = layout.contentBottom - layout.contentTop;
        boolean handled = mainScroll.mouseDragged(mouseX, mouseY, button, layout.contentTop, trackHeight);
        scrollOffset = mainScroll.getScrollOffset();
        return handled;
    }

    static boolean handleScrollbarRelease(int button) {
        if (button != 0) {
            return false;
        }
        boolean released = mainScroll.mouseReleased(button);
        scrollbarDragging = false;
        return released;
    }

    static boolean handleAreaScroll(double mouseX, double mouseY, double vertical, PanelLayout layout) {
        boolean scrolled = mainScroll.mouseScrolled(
                mouseX, mouseY, vertical,
                layout.contentX, layout.contentTop, layout.contentWidth, layout.contentBottom - layout.contentTop);
        scrollOffset = mainScroll.getScrollOffset();
        return scrolled;
    }
}
