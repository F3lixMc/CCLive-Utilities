package net.felix.utilities.Overall.ui;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

/**
 * Scroll state with pure math helpers and flat scrollbar rendering.
 */
public final class UiScrollArea {

    private static final int SCROLLBAR_WIDTH = 4;
    private static final int MIN_THUMB_HEIGHT = 12;

    private int scrollOffset;
    private int contentHeight;
    private int viewHeight;
    private boolean draggingScrollbar;
    private double dragGrabOffset;

    public int getScrollOffset() {
        return scrollOffset;
    }

    public void setScrollOffset(int scrollOffset) {
        this.scrollOffset = clampScroll(scrollOffset, contentHeight, viewHeight);
    }

    public void setContentHeight(int contentHeight) {
        this.contentHeight = Math.max(0, contentHeight);
        this.scrollOffset = clampScroll(this.scrollOffset, this.contentHeight, this.viewHeight);
    }

    public void setViewHeight(int viewHeight) {
        this.viewHeight = Math.max(0, viewHeight);
        this.scrollOffset = clampScroll(this.scrollOffset, this.contentHeight, this.viewHeight);
    }

    public int getContentHeight() {
        return contentHeight;
    }

    public int getViewHeight() {
        return viewHeight;
    }

    public int getMaxScroll() {
        return maxScroll(contentHeight, viewHeight);
    }

    public boolean isScrollable() {
        return getMaxScroll() > 0;
    }

    public boolean isRowVisible(int rowTop, int rowBottom, int viewTop, int viewBottom) {
        return rowBottom > viewTop && rowTop < viewBottom;
    }

    /** Clamps a scroll offset to the valid range. */
    public static int clampScroll(int scrollOffset, int contentHeight, int viewHeight) {
        int max = maxScroll(contentHeight, viewHeight);
        if (scrollOffset <= 0) {
            return 0;
        }
        if (scrollOffset >= max) {
            return max;
        }
        return scrollOffset;
    }

    /** Returns the maximum scroll offset. */
    public static int maxScroll(int contentHeight, int viewHeight) {
        return Math.max(0, contentHeight - viewHeight);
    }

    /** Returns the scrollbar thumb height for the given content and view height. */
    public static int thumbHeight(int contentHeight, int viewHeight) {
        if (contentHeight <= 0 || viewHeight <= 0 || contentHeight <= viewHeight) {
            return Math.max(0, viewHeight);
        }
        int thumb = (int) Math.round((double) viewHeight * viewHeight / contentHeight);
        if (thumb < MIN_THUMB_HEIGHT) {
            thumb = MIN_THUMB_HEIGHT;
        }
        if (thumb > viewHeight) {
            thumb = viewHeight;
        }
        return thumb;
    }

    /** Returns the scrollbar thumb top position relative to the view top. */
    public static int thumbY(int scrollOffset, int contentHeight, int viewHeight) {
        int max = maxScroll(contentHeight, viewHeight);
        if (max <= 0) {
            return 0;
        }
        int thumb = thumbHeight(contentHeight, viewHeight);
        int travel = Math.max(1, viewHeight - thumb);
        int clamped = clampScroll(scrollOffset, contentHeight, viewHeight);
        return (int) Math.round((double) clamped / max * travel);
    }

    /** Returns scroll offset from a mouse Y position on the scrollbar track. */
    public static int scrollFromMouse(double mouseY, int trackTop, int viewHeight, int contentHeight) {
        int max = maxScroll(contentHeight, viewHeight);
        if (max <= 0 || viewHeight <= 0) {
            return 0;
        }
        int thumb = thumbHeight(contentHeight, viewHeight);
        int travel = Math.max(1, viewHeight - thumb);
        double ratio = (mouseY - trackTop - thumb / 2.0) / travel;
        return clampScroll((int) Math.round(ratio * max), contentHeight, viewHeight);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double vertical,
                                 int viewX, int viewY, int viewWidth, int viewHeight) {
        if (vertical == 0 || !isInside(mouseX, mouseY, viewX, viewY, viewWidth, viewHeight)) {
            return false;
        }
        if (!isScrollable()) {
            return false;
        }
        int delta = vertical > 0 ? -UiTheme.ROW : UiTheme.ROW;
        setScrollOffset(scrollOffset + delta);
        return true;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button,
                                int trackX, int trackY, int trackHeight) {
        if (button != 0 || !isScrollable()) {
            return false;
        }
        if (!isInside(mouseX, mouseY, trackX, trackY, SCROLLBAR_WIDTH, trackHeight)) {
            return false;
        }
        int thumb = thumbHeight(contentHeight, viewHeight);
        int thumbTop = trackY + thumbY(scrollOffset, contentHeight, viewHeight);
        if (mouseY >= thumbTop && mouseY < thumbTop + thumb) {
            draggingScrollbar = true;
            dragGrabOffset = mouseY - thumbTop;
        } else {
            draggingScrollbar = true;
            dragGrabOffset = thumb / 2.0;
            setScrollOffset(scrollFromMouse(mouseY, trackY, trackHeight, contentHeight));
        }
        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                int trackY, int trackHeight) {
        if (!draggingScrollbar || button != 0 || !isScrollable()) {
            return false;
        }
        int thumb = thumbHeight(contentHeight, viewHeight);
        int travel = Math.max(1, trackHeight - thumb);
        double ratio = (mouseY - trackY - dragGrabOffset) / travel;
        int max = getMaxScroll();
        setScrollOffset(clampScroll((int) Math.round(ratio * max), contentHeight, viewHeight));
        return true;
    }

    public boolean mouseReleased(int button) {
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return false;
    }

    public void drawScrollbar(GuiGraphicsExtractor context, int trackX, int trackY, int trackHeight) {
        if (!isScrollable() || trackHeight <= 0) {
            return;
        }
        context.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + trackHeight, UiTheme.SURFACE);
        int thumb = thumbHeight(contentHeight, viewHeight);
        int thumbTop = trackY + thumbY(scrollOffset, contentHeight, viewHeight);
        int thumbColor = draggingScrollbar ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT;
        context.fill(trackX, thumbTop, trackX + SCROLLBAR_WIDTH, thumbTop + thumb, thumbColor);
    }

    /**
     * Scissors to the viewport and renders only widgets that intersect it. Widgets outside the
     * viewport are made invisible/inactive so they are neither drawn nor clickable.
     */
    public void renderWidgets(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta,
                              int viewX, int viewY, int viewWidth, int viewHeight,
                              List<? extends AbstractWidget> widgets) {
        updateWidgetVisibility(viewX, viewY, viewWidth, viewHeight, widgets);
        context.enableScissor(viewX, viewY, viewX + viewWidth, viewY + viewHeight);
        for (AbstractWidget widget : widgets) {
            if (widget.visible) {
                widget.extractRenderState(context, mouseX, mouseY, delta);
            }
        }
        context.disableScissor();
    }

    /** Updates widget visibility/active state so only widgets inside the viewport are clickable. */
    public void updateWidgetVisibility(int viewX, int viewY, int viewWidth, int viewHeight,
                                       List<? extends AbstractWidget> widgets) {
        int viewBottom = viewY + viewHeight;
        int viewRight = viewX + viewWidth;
        for (AbstractWidget widget : widgets) {
            boolean inView = widget.getX() < viewRight
                && widget.getX() + widget.getWidth() > viewX
                && widget.getY() < viewBottom
                && widget.getY() + widget.getHeight() > viewY;
            widget.visible = inView;
            widget.active = inView;
        }
    }

    public boolean isMouseInViewport(double mouseX, double mouseY, int viewX, int viewY, int viewWidth, int viewHeight) {
        return isInside(mouseX, mouseY, viewX, viewY, viewWidth, viewHeight);
    }

    public static int scrollbarWidth() {
        return SCROLLBAR_WIDTH;
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
