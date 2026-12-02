package net.felix.utilities.DragOverlay.detail;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindActions;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindBindings;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCatalog;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Shared base for F6 detail settings panels using the UI kit panel, buttons, toggles, and scrollbar.
 */
public abstract class DetailSettingsPanel {

    public static final int PANEL_PREFERRED_WIDTH = 320;
    public static final int PANEL_MAX_HEIGHT = 360;
    protected static final int HEADER_HEIGHT = 16;

    protected final UiScrollArea scrollArea = new UiScrollArea();
    protected final List<Row> rows = new ArrayList<>();
    protected final List<AbstractWidget> widgets = new ArrayList<>();
    protected AbstractWidget focusedWidget;
    protected int contentHeight;
    private Runnable closeCallback;

    protected DetailSettingsPanel(Runnable closeCallback) {
        this.closeCallback = closeCallback;
    }

    public abstract String title();

    protected abstract void populateRows(Font font);

    public boolean handlesFocusedInput() {
        return false;
    }

    protected void onBeforeClose() {
    }

    protected boolean handleCustomClick(double mouseX, double mouseY, int viewX, int viewY, int viewW, Font font) {
        return false;
    }

    protected void onAnyWidgetAreaClick(double mouseX, double mouseY) {
    }

    protected void renderCustomRow(GuiGraphicsExtractor context, Font font, CustomRow row,
                                   int x, int rowY, int width, int mouseX, int mouseY) {
    }

    public void rebuild(Font font) {
        rows.clear();
        widgets.clear();
        focusedWidget = null;
        populateRows(font);
        syncDynamicState();
    }

    /** Builds the rows and returns their labels for the search. */
    public List<String> searchLabels(Font font) {
        rebuild(font);
        return widgets.stream().map(widget -> widget.getMessage().getString())
                .filter(label -> !label.isBlank()).toList();
    }

    public void close() {
        onBeforeClose();
        DetailKeybindActions.abort();
        scrollArea.setScrollOffset(0);
        clearWidgetFocus();
        if (closeCallback != null) {
            closeCallback.run();
        }
    }

    protected void clearWidgetFocus() {
        if (focusedWidget != null) {
            focusedWidget.setFocused(false);
            focusedWidget = null;
        }
    }

    protected int addKeybindSection(DetailKeybindCatalog.Panel panel, int y) {
        if (DetailKeybindCatalog.hasKeybinds(panel)) {
            y = addHeader(y, "Keybinds");
            for (KeyMapping mapping : DetailKeybindBindings.mappings(panel)) {
                y = addDynamicButton(y, () -> DetailKeybindActions.rowLabel(mapping), () -> true,
                    () -> DetailKeybindActions.begin(mapping), null);
                y += UiTheme.GAP;
            }
        }
        return addHeader(y, "Haupt Einstellungen");
    }

    protected int addHeader(int y, String title) {
        rows.add(new HeaderRow(y, HEADER_HEIGHT, title));
        return y + HEADER_HEIGHT;
    }

    protected int addToggle(int y, String label, BooleanSupplier getter, Consumer<Boolean> setter) {
        return addDynamicToggle(y, () -> label, getter, setter);
    }

    protected int addDynamicToggle(int y, Supplier<String> labelSupplier, BooleanSupplier getter, Consumer<Boolean> setter) {
        UiToggle toggle = new UiToggle(0, 0, 10, UiTheme.ROW, Component.literal(labelSupplier.get()), getter.getAsBoolean(), value -> {
            setter.accept(value);
            syncDynamicState();
        });
        rows.add(new WidgetRow(y, UiTheme.ROW, toggle, labelSupplier, null, getter, null, true));
        widgets.add(toggle);
        return y + UiTheme.ROW;
    }

    protected int addButton(int y, String label, boolean enabled, Runnable onClick, Runnable onRightClick) {
        return addDynamicButton(y, () -> label, () -> enabled, onClick, onRightClick);
    }

    protected int addDynamicButton(int y, Supplier<String> labelSupplier, BooleanSupplier enabledSupplier,
                                   Runnable onClick, Runnable onRightClick) {
        UiButton button = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT,
            Component.literal(labelSupplier.get()), UiButton.Variant.NORMAL, () -> {
                if (onClick != null) {
                    onClick.run();
                }
                syncDynamicState();
            });
        button.active = enabledSupplier.getAsBoolean();
        rows.add(new WidgetRow(y, UiTheme.BUTTON_HEIGHT, button, labelSupplier, enabledSupplier, null, onRightClick, false));
        widgets.add(button);
        return y + UiTheme.BUTTON_HEIGHT;
    }

    protected void syncDynamicState() {
        for (Row row : rows) {
            if (row instanceof WidgetRow widgetRow) {
                if (widgetRow.dynamicLabel != null) {
                    widgetRow.widget.setMessage(Component.literal(widgetRow.dynamicLabel.get()));
                }
                if (widgetRow.dynamicEnabled != null) {
                    widgetRow.widget.active = widgetRow.dynamicEnabled.getAsBoolean();
                }
                if (widgetRow.toggleState != null && widgetRow.widget instanceof UiToggle toggle) {
                    toggle.setValue(widgetRow.toggleState.getAsBoolean(), false);
                }
            }
        }
    }

    public static int panelWidth(int screenWidth) {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, screenWidth);
    }

    public static int panelHeight(int screenHeight, int contentHeight) {
        int chrome = UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING * 2;
        int desired = Math.max(chrome + UiTheme.ROW, chrome + contentHeight);
        return Math.min(desired, UiPanel.fitSize(PANEL_MAX_HEIGHT, screenHeight));
    }

    public void render(GuiGraphicsExtractor context, Font font, int screenWidth, int screenHeight,
                       int mouseX, int mouseY, float delta) {
        syncDynamicState();

        int panelW = panelWidth(screenWidth);
        int panelH = panelHeight(screenHeight, contentHeight);
        int panelX = UiPanel.centeredOrigin(screenWidth, panelW);
        int panelY = UiPanel.centeredOrigin(screenHeight, panelH);

        UiPanel.drawBackdrop(context, screenWidth, screenHeight);
        UiPanel.drawPanel(context, font, title(), panelX, panelY, panelW, panelH, mouseX, mouseY);

        int viewX = panelX + UiTheme.PADDING;
        int viewY = panelY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        int contentW = panelW - UiTheme.PADDING * 2;
        int viewW = Math.max(40, contentW - UiScrollArea.scrollbarWidth() - 2);
        int viewH = Math.max(1, panelH - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2);

        layoutWidgets(viewX, viewY, viewW, viewH);

        int scroll = scrollArea.getScrollOffset();
        int viewBottom = viewY + viewH;
        boolean inViewport = scrollArea.isMouseInViewport(mouseX, mouseY, viewX, viewY, viewW, viewH);

        context.enableScissor(viewX, viewY, viewX + viewW, viewBottom);
        for (Row row : rows) {
            int rowY = viewY + row.yOffset - scroll;
            if (!scrollArea.isRowVisible(rowY, rowY + row.height, viewY, viewBottom)) {
                continue;
            }
            if (row instanceof HeaderRow headerRow) {
                int textY = rowY + (headerRow.height - font.lineHeight) / 2;
                context.text(font, headerRow.title, viewX, textY, UiTheme.ACCENT, false);
            } else if (row instanceof WidgetRow widgetRow && widgetRow.hoverHighlight
                    && inViewport && isInside(mouseX, mouseY, viewX, rowY, viewW, row.height)) {
                context.fill(viewX, rowY, viewX + viewW, rowY + row.height, UiTheme.SURFACE_HOVER);
            } else if (row instanceof CustomRow customRow) {
                renderCustomRow(context, font, customRow, viewX, rowY, viewW, mouseX, mouseY);
            }
        }
        context.disableScissor();

        // Render widgets inside scissor while preserving per-widget dynamic active state.
        scrollArea.renderWidgets(context, mouseX, mouseY, delta, viewX, viewY, viewW, viewH, widgets);
        restoreDynamicActiveState();

        int trackX = panelX + panelW - UiTheme.PADDING - UiScrollArea.scrollbarWidth();
        scrollArea.drawScrollbar(context, trackX, viewY, viewH);
    }

    private void layoutWidgets(int viewX, int viewY, int viewW, int viewH) {
        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(contentHeight);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());
        int scroll = scrollArea.getScrollOffset();
        for (Row row : rows) {
            if (row instanceof WidgetRow widgetRow) {
                widgetRow.widget.setX(viewX);
                widgetRow.widget.setY(viewY + widgetRow.yOffset - scroll);
                widgetRow.widget.setWidth(viewW);
                widgetRow.widget.setHeight(widgetRow.height);
            }
        }
        scrollArea.updateWidgetVisibility(viewX, viewY, viewW, viewH, widgets);
        restoreDynamicActiveState();
    }

    private void restoreDynamicActiveState() {
        for (Row row : rows) {
            if (row instanceof WidgetRow widgetRow && widgetRow.dynamicEnabled != null) {
                widgetRow.widget.active = widgetRow.widget.visible && widgetRow.dynamicEnabled.getAsBoolean();
            }
        }
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubled, Font font, int screenWidth, int screenHeight) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        boolean leftClick = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
        boolean rightClick = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;

        int panelW = panelWidth(screenWidth);
        int panelH = panelHeight(screenHeight, contentHeight);
        int panelX = UiPanel.centeredOrigin(screenWidth, panelW);
        int panelY = UiPanel.centeredOrigin(screenHeight, panelH);

        if (!isInside(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            if (leftClick) {
                close();
            }
            return false;
        }

        if (leftClick && UiPanel.isCloseHovered(panelX, panelY, panelW, mouseX, mouseY)) {
            close();
            return true;
        }

        int viewX = panelX + UiTheme.PADDING;
        int viewY = panelY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        int contentW = panelW - UiTheme.PADDING * 2;
        int viewW = Math.max(40, contentW - UiScrollArea.scrollbarWidth() - 2);
        int viewH = Math.max(1, panelH - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2);

        if (leftClick) {
            int trackX = panelX + panelW - UiTheme.PADDING - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, viewY, viewH)) {
                layoutWidgets(viewX, viewY, viewW, viewH);
                return true;
            }
        }

        if (!scrollArea.isMouseInViewport(mouseX, mouseY, viewX, viewY, viewW, viewH)) {
            return true;
        }

        if (leftClick && handleCustomClick(mouseX, mouseY, viewX, viewY, viewW, font)) {
            clearWidgetFocus();
            return true;
        }
        onAnyWidgetAreaClick(mouseX, mouseY);

        layoutWidgets(viewX, viewY, viewW, viewH);
        for (Row row : rows) {
            if (!(row instanceof WidgetRow widgetRow)) {
                continue;
            }
            AbstractWidget widget = widgetRow.widget;
            if (!widget.visible || !widget.active) {
                continue;
            }
            if (rightClick && widgetRow.onRightClick != null && widget.isMouseOver(mouseX, mouseY)) {
                Minecraft client = Minecraft.getInstance();
                if (client != null) {
                    widget.playDownSound(client.getSoundManager());
                }
                widgetRow.onRightClick.run();
                syncDynamicState();
                focusWidget(widget);
                return true;
            }
            if (leftClick && widget.mouseClicked(event, doubled)) {
                focusWidget(widget);
                return true;
            }
        }
        return true;
    }

    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY,
                                int screenWidth, int screenHeight) {
        int panelW = panelWidth(screenWidth);
        int panelH = panelHeight(screenHeight, contentHeight);
        int panelY = UiPanel.centeredOrigin(screenHeight, panelH);
        int viewY = panelY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        int viewH = Math.max(1, panelH - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2);
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        return scrollArea.mouseDragged(event.x(), event.y(), button, viewY, viewH);
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()));
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double vertical, int screenWidth, int screenHeight) {
        int panelW = panelWidth(screenWidth);
        int panelH = panelHeight(screenHeight, contentHeight);
        int panelX = UiPanel.centeredOrigin(screenWidth, panelW);
        int panelY = UiPanel.centeredOrigin(screenHeight, panelH);
        int viewX = panelX + UiTheme.PADDING;
        int viewY = panelY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        int viewW = panelW - UiTheme.PADDING * 2;
        int viewH = Math.max(1, panelH - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2);
        return scrollArea.mouseScrolled(mouseX, mouseY, vertical, viewX, viewY, viewW, viewH);
    }

    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            close();
            return true;
        }
        if (event.key() == InputConstants.KEY_TAB) {
            cycleFocus((event.modifiers() & InputConstants.MOD_SHIFT) == 0);
            return true;
        }
        if (focusedWidget != null && focusedWidget.visible && focusedWidget.active && focusedWidget.keyPressed(event)) {
            syncDynamicState();
            return true;
        }
        return false;
    }

    private void focusWidget(AbstractWidget widget) {
        if (focusedWidget == widget) {
            return;
        }
        if (focusedWidget != null) {
            focusedWidget.setFocused(false);
        }
        focusedWidget = widget;
        if (focusedWidget != null) {
            focusedWidget.setFocused(true);
        }
    }

    private void cycleFocus(boolean forward) {
        List<AbstractWidget> focusable = new ArrayList<>();
        for (AbstractWidget widget : widgets) {
            if (widget.visible && widget.active) {
                focusable.add(widget);
            }
        }
        if (focusable.isEmpty()) {
            clearWidgetFocus();
            return;
        }
        int current = focusedWidget != null ? focusable.indexOf(focusedWidget) : -1;
        int next;
        if (current < 0) {
            next = forward ? 0 : focusable.size() - 1;
        } else {
            next = (current + (forward ? 1 : -1) + focusable.size()) % focusable.size();
        }
        focusWidget(focusable.get(next));
    }

    protected static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    protected abstract static class Row {
        final int yOffset;
        final int height;

        Row(int yOffset, int height) {
            this.yOffset = yOffset;
            this.height = height;
        }
    }

    private static final class HeaderRow extends Row {
        final String title;

        HeaderRow(int yOffset, int height, String title) {
            super(yOffset, height);
            this.title = title;
        }
    }

    private static final class WidgetRow extends Row {
        final AbstractWidget widget;
        final Supplier<String> dynamicLabel;
        final BooleanSupplier dynamicEnabled;
        final BooleanSupplier toggleState;
        final Runnable onRightClick;
        final boolean hoverHighlight;

        WidgetRow(int yOffset, int height, AbstractWidget widget,
                  Supplier<String> dynamicLabel, BooleanSupplier dynamicEnabled,
                  BooleanSupplier toggleState, Runnable onRightClick, boolean hoverHighlight) {
            super(yOffset, height);
            this.widget = widget;
            this.dynamicLabel = dynamicLabel;
            this.dynamicEnabled = dynamicEnabled;
            this.toggleState = toggleState;
            this.onRightClick = onRightClick;
            this.hoverHighlight = hoverHighlight;
        }
    }

    protected abstract static class CustomRow extends Row {
        protected CustomRow(int yOffset, int height) {
            super(yOffset, height);
        }
    }
}
