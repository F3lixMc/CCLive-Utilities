package net.felix.utilities.Other.devtools;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Zentrale DevTools-GUI.
 */
public class DevToolsScreen extends Screen {

    private static final int PANEL_PREFERRED_WIDTH = 300;
    private static final int PANEL_PREFERRED_HEIGHT = 200;
    private static final int ROW_HEIGHT = 24;
    private static final int ICON = 16;
    private static final int ICON_BTN_SIZE = 20;
    private static final int MODE_BTN_WIDTH = 28;
    private static final int HOTKEY_BTN_WIDTH = 44;

    private static final int SLOT_ICON = 0;
    private static final int SLOT_MODE = 1;
    private static final int SLOT_DESC = 3;
    private static final int SLOT_HOTKEY = 8;

    private final UiScrollArea scrollArea = new UiScrollArea();
    private final List<ToolRowWidgets> rowWidgets = new ArrayList<>();
    private final List<AbstractWidget> allRowWidgets = new ArrayList<>();

    private String hoverToolId;
    private int hoverSlot = -1;

    public DevToolsScreen() {
        super(Component.literal("DevTools"));
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        rowWidgets.clear();
        allRowWidgets.clear();

        List<DevTool> tools = DevToolsRegistry.all();
        for (DevTool tool : tools) {
            UiButton iconBtn = new UiButton(0, 0, ICON_BTN_SIZE, ICON_BTN_SIZE, Component.empty(),
                UiButton.Variant.NORMAL, () -> DevToolsStateStore.setEnabled(tool.id(), !DevToolsStateStore.isEnabled(tool.id())));
            addRowWidget(iconBtn);

            UiButton modeBtn = null;
            if (!tool.modes().isEmpty()) {
                modeBtn = new UiButton(0, 0, MODE_BTN_WIDTH, ICON_BTN_SIZE, Component.empty(),
                    UiButton.Variant.NORMAL, () -> {
                        if (tool instanceof ItemDataReaderDevTool) {
                            ItemDataReaderDevTool.cycleMode();
                        } else {
                            cycleGenericMode(tool);
                        }
                    });
                addRowWidget(modeBtn);
            }

            UiButton hotkeyBtn = new UiButton(0, 0, HOTKEY_BTN_WIDTH, ICON_BTN_SIZE, Component.empty(),
                UiButton.Variant.NORMAL, () -> DevToolsHotkeyDispatcher.beginHotkeyCapture(tool.id(), () -> {
                }));
            addRowWidget(hotkeyBtn);

            rowWidgets.add(new ToolRowWidgets(tool, iconBtn, modeBtn, hotkeyBtn));
        }

        int closeW = Math.min(100, contentWidth());
        int closeX = panelX() + (panelWidth() - closeW) / 2;
        addRenderableWidget(new UiButton(closeX, footerY(), closeW, UiTheme.BUTTON_HEIGHT,
            Component.literal("Schließen"), UiButton.Variant.NORMAL, this::onClose));

        layoutRows();
    }

    private void addRowWidget(AbstractWidget widget) {
        allRowWidgets.add(widget);
        addWidget(widget);
    }

    private void layoutRows() {
        int viewH = listHeight();
        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(rowWidgets.size() * ROW_HEIGHT);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int x = contentX();
        int rowW = rowWidth();
        int top = listTop();
        int scroll = scrollArea.getScrollOffset();
        String capturingId = DevToolsHotkeyDispatcher.getCapturingToolId();

        for (int i = 0; i < rowWidgets.size(); i++) {
            ToolRowWidgets row = rowWidgets.get(i);
            int ry = top + i * ROW_HEIGHT - scroll;
            int widgetY = ry + (ROW_HEIGHT - ICON_BTN_SIZE) / 2;

            row.iconBtn.setX(x);
            row.iconBtn.setY(widgetY);

            if (row.modeBtn != null) {
                DevToolMode mode = resolveMode(row.tool);
                row.modeBtn.setX(x + ICON_BTN_SIZE + UiTheme.GAP);
                row.modeBtn.setY(widgetY);
                row.modeBtn.setMessage(Component.literal(mode != null ? mode.shortLabel() : ""));
            }

            row.hotkeyBtn.setX(x + rowW - HOTKEY_BTN_WIDTH);
            row.hotkeyBtn.setY(widgetY);
            Integer hotkey = DevToolsStateStore.getHotkey(row.tool.id());
            String hotkeyLabel = capturingId != null && capturingId.equals(row.tool.id())
                ? "..."
                : DevToolsHotkeyDispatcher.formatKey(hotkey);
            row.hotkeyBtn.setMessage(Component.literal(truncate(hotkeyLabel, 5)));
        }
        scrollArea.updateWidgetVisibility(x, top, rowW, viewH, allRowWidgets);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        hoverToolId = null;
        hoverSlot = -1;

        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        layoutRows();
        super.extractRenderState(context, mouseX, mouseY, delta);

        int x = contentX();
        int top = listTop();
        int rowW = rowWidth();
        int viewH = listHeight();
        int bottom = top + viewH;
        boolean pointerInView = scrollArea.isMouseInViewport(mouseX, mouseY, x, top, rowW, viewH);

        context.enableScissor(x, top, x + rowW, bottom);
        for (int i = 0; i < rowWidgets.size(); i++) {
            int ry = top + i * ROW_HEIGHT - scrollArea.getScrollOffset();
            if (ry + ROW_HEIGHT <= top || ry >= bottom) {
                continue;
            }
            if (pointerInView && mouseX >= x && mouseX < x + rowW && mouseY >= ry && mouseY < ry + ROW_HEIGHT) {
                context.fill(x, ry, x + rowW, ry + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }
        }
        context.disableScissor();

        scrollArea.renderWidgets(context, mouseX, mouseY, delta, x, top, rowW, viewH, allRowWidgets);

        context.enableScissor(x, top, x + rowW, bottom);
        for (int i = 0; i < rowWidgets.size(); i++) {
            ToolRowWidgets row = rowWidgets.get(i);
            int ry = top + i * ROW_HEIGHT - scrollArea.getScrollOffset();
            if (ry + ROW_HEIGHT <= top || ry >= bottom) {
                continue;
            }
            boolean enabled = DevToolsStateStore.isEnabled(row.tool.id());
            int iconBtnX = row.iconBtn.getX();
            int iconBtnY = row.iconBtn.getY();
            drawToolIcon(context, row.tool, iconBtnX + 2, iconBtnY + 2);
            UiPanel.drawBorder(context, iconBtnX, iconBtnY, ICON_BTN_SIZE, ICON_BTN_SIZE,
                enabled ? UiTheme.SUCCESS : UiTheme.DANGER);

            int descStartX = x + ICON_BTN_SIZE + UiTheme.GAP + (row.modeBtn != null ? MODE_BTN_WIDTH + UiTheme.GAP : 0);
            int descEndX = row.hotkeyBtn.getX() - UiTheme.GAP;
            int descAreaW = Math.max(0, descEndX - descStartX);
            String desc = trim(row.tool.description(), descAreaW);
            int descY = ry + (ROW_HEIGHT - this.font.lineHeight) / 2;
            context.text(this.font, Component.literal(desc), descStartX, descY, UiTheme.TEXT, false);

            if (pointerInView) {
                updateHover(row, ry, descStartX, descAreaW, mouseX, mouseY);
            }
        }
        context.disableScissor();

        scrollArea.drawScrollbar(context, x + contentWidth() - UiScrollArea.scrollbarWidth(), top, viewH);

        if (DevToolsHotkeyDispatcher.isCapturingHotkey()) {
            String hint = trim("Taste drücken… (Entf=löschen, ESC=abbrechen)", contentWidth());
            context.text(this.font, Component.literal(hint), x, captureHintY(), 0xFFD0C080, false);
        }

        if (hoverToolId != null && hoverSlot >= 0) {
            renderHoverTooltip(context, mouseX, mouseY);
        }
    }

    private void drawToolIcon(GuiGraphicsExtractor context, DevTool tool, int x, int y) {
        Identifier tex = tool.iconTexture();
        if (tex != null) {
            try {
                // blit(width,height,texW,texH) sampelt width×height aus der Textur —
                // bei 64px-Quelle daher per Pose auf 16×16 skalieren (sonst nur Ecke).
                int texSize = Math.max(1, tool.iconTextureSize());
                if (texSize == ICON) {
                    context.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, ICON, ICON, ICON, ICON);
                } else {
                    float scale = ICON / (float) texSize;
                    context.pose().pushMatrix();
                    context.pose().translate(x, y);
                    context.pose().scale(scale, scale);
                    context.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0f, 0f, texSize, texSize, texSize, texSize);
                    context.pose().popMatrix();
                }
                return;
            } catch (Exception ignored) {
            }
        }
        String fallback = tool.iconFallback();
        int tw = this.font.width(fallback);
        context.text(this.font, Component.literal(fallback),
            x + (ICON - tw) / 2, y + (ICON - this.font.lineHeight) / 2, UiTheme.TEXT, false);
    }

    private void updateHover(ToolRowWidgets row, int ry, int descX, int descW, int mouseX, int mouseY) {
        if (row.iconBtn.isMouseOver(mouseX, mouseY)) {
            hoverToolId = row.tool.id();
            hoverSlot = SLOT_ICON;
            return;
        }
        if (row.modeBtn != null && row.modeBtn.isMouseOver(mouseX, mouseY)) {
            hoverToolId = row.tool.id();
            hoverSlot = SLOT_MODE;
            return;
        }
        if (row.hotkeyBtn.isMouseOver(mouseX, mouseY)) {
            hoverToolId = row.tool.id();
            hoverSlot = SLOT_HOTKEY;
            return;
        }
        if (mouseX >= descX && mouseX < descX + descW && mouseY >= ry && mouseY < ry + ROW_HEIGHT) {
            hoverToolId = row.tool.id();
            hoverSlot = SLOT_DESC;
        }
    }

    private void renderHoverTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        DevTool tool = DevToolsRegistry.get(hoverToolId);
        if (tool == null) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        if (hoverSlot == SLOT_ICON) {
            boolean on = DevToolsStateStore.isEnabled(tool.id());
            lines.add(Component.literal(on ? "An" : "Aus"));
            for (String line : tool.hoverLines()) {
                lines.add(Component.literal(line));
            }
        } else if (hoverSlot == SLOT_MODE && !tool.modes().isEmpty()) {
            for (DevToolMode mode : tool.modes()) {
                lines.add(Component.literal(mode.hoverLabel()));
            }
        } else if (hoverSlot == SLOT_HOTKEY) {
            String conflict = DevToolsHotkeyDispatcher.getHotkeyConflictMessage(tool.id());
            if (conflict != null) {
                lines.add(Component.literal(conflict).withColor(0xFF5555));
            }
            if (DevToolsHotkeyDispatcher.isCapturingHotkey()
                && tool.id().equals(DevToolsHotkeyDispatcher.getCapturingToolId())) {
                lines.add(Component.literal("Taste drücken…"));
                lines.add(Component.literal("Entf = löschen, ESC = abbrechen"));
            } else {
                Integer hk = DevToolsStateStore.getHotkey(tool.id());
                lines.add(Component.literal("Hotkey: " + DevToolsHotkeyDispatcher.formatKey(hk)));
                lines.add(Component.literal("Klick zum Zuweisen"));
            }
        } else if (hoverSlot == SLOT_DESC) {
            for (String line : tool.hoverLines()) {
                lines.add(Component.literal(line));
            }
        }
        if (!lines.isEmpty()) {
            context.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        }
    }

    private DevToolMode resolveMode(DevTool tool) {
        if (tool instanceof ItemDataReaderDevTool) {
            return ItemDataReaderDevTool.resolveMode();
        }
        String modeId = DevToolsStateStore.getModeId(tool.id());
        for (DevToolMode mode : tool.modes()) {
            if (mode.id().equals(modeId)) {
                return mode;
            }
        }
        return tool.modes().isEmpty() ? null : tool.modes().get(0);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), event.x(), event.y())) {
                onClose();
                return true;
            }
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(event.x(), event.y(), button, trackX, listTop(), listHeight())) {
                layoutRows();
                return true;
            }
        }
        if (!scrollArea.isMouseInViewport(event.x(), event.y(), contentX(), listTop(), rowWidth(), listHeight())) {
            allRowWidgets.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            layoutRows();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listHeight())) {
            layoutRows();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private void cycleGenericMode(DevTool tool) {
        List<DevToolMode> modes = tool.modes();
        if (modes.isEmpty()) {
            return;
        }
        String current = DevToolsStateStore.getModeId(tool.id());
        int idx = 0;
        for (int i = 0; i < modes.size(); i++) {
            if (modes.get(i).id().equals(current)) {
                idx = i;
                break;
            }
        }
        DevToolMode next = modes.get((idx + 1) % modes.size());
        DevToolsStateStore.setModeId(tool.id(), next.id());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (DevToolsHotkeyDispatcher.isCapturingHotkey()) {
            return DevToolsHotkeyDispatcher.handleScreenKeyPress(event.key(), event.keycode(), event.modifiers());
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        DevToolsHotkeyDispatcher.cancelHotkeyCapture();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private String trim(String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (this.font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        return this.font.plainSubstrByWidth(value, Math.max(0, maxWidth - this.font.width(ellipsis))) + ellipsis;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max);
    }

    public static void open() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.gui.setScreen(new DevToolsScreen());
        }
    }

    private int panelWidth() {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
    }

    private int panelHeight() {
        return UiPanel.fitSize(PANEL_PREFERRED_HEIGHT, this.height);
    }

    private int panelX() {
        return UiPanel.centeredOrigin(this.width, panelWidth());
    }

    private int panelY() {
        return UiPanel.centeredOrigin(this.height, panelHeight());
    }

    private int contentX() {
        return panelX() + UiTheme.PADDING;
    }

    private int contentWidth() {
        return Math.max(40, panelWidth() - UiTheme.PADDING * 2);
    }

    private int rowWidth() {
        return scrollArea.isScrollable()
            ? Math.max(40, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
    }

    private int listTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int captureHintY() {
        return footerY() - this.font.lineHeight - UiTheme.GAP;
    }

    private int listHeight() {
        int reserve = DevToolsHotkeyDispatcher.isCapturingHotkey()
            ? this.font.lineHeight + UiTheme.GAP * 2
            : UiTheme.GAP;
        return Math.max(0, footerY() - reserve - listTop());
    }

    private record ToolRowWidgets(DevTool tool, UiButton iconBtn, UiButton modeBtn, UiButton hotkeyBtn) {
    }
}
