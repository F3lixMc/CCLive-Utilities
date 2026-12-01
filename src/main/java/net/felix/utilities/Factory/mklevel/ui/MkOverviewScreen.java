package net.felix.utilities.Factory.mklevel.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Factory.mklevel.data.MkLevelDatabase;
import net.felix.utilities.Factory.mklevel.data.MkLevelState;
import net.felix.utilities.Factory.mklevel.overlay.MkLevelOverlayRenderer;
import net.felix.utilities.Factory.mklevel.overlay.MkLevelOverlayTab;
import net.felix.utilities.Factory.mklevel.overlay.MkLevelRenderLine;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Dieselbe Machtkristall-Liste wie im Menü: Einzelne, Kombiniert und Gesamt.
 */
public final class MkOverviewScreen extends Screen {

    private static final MkLevelOverlayTab[] TABS = {
            MkLevelOverlayTab.INDIVIDUAL,
            MkLevelOverlayTab.COMBINED,
            MkLevelOverlayTab.TOTAL_ESSENCES
    };
    private static final String[] TAB_LABELS = {"Einzelne", "Kombiniert", "Gesamt"};

    private static final int PANEL_PREFERRED_WIDTH = 360;
    private static final int PANEL_PREFERRED_HEIGHT = 420;
    private static final int SEARCH_HEIGHT = 20;

    private static final int[] SAVED_SCROLL = new int[TABS.length];
    private static int savedTab;

    private final UiScrollArea scrollArea = new UiScrollArea();
    private final List<UiButton> tabButtons = new ArrayList<>();
    private UiSearchField search;
    private MkLevelOverlayTab tab = TABS[Math.floorMod(savedTab, TABS.length)];
    private String appliedSearch = "";

    public MkOverviewScreen() {
        super(Component.literal("Machtkristalle"));
    }

    @Override
    protected void init() {
        super.init();
        MkLevelDatabase.loadMkLevelDatabase();
        clearWidgets();
        tabButtons.clear();

        int x = contentX();
        int w = contentWidth();
        int tabY = tabsY();
        int tabW = Math.max(20, (w - UiTheme.GAP * (TABS.length - 1)) / TABS.length);
        for (int index = 0; index < TABS.length; index++) {
            int tabIndex = index;
            int bx = x + index * (tabW + UiTheme.GAP);
            int bw = index == TABS.length - 1 ? Math.max(20, w - (tabW + UiTheme.GAP) * index) : tabW;
            UiButton.Variant variant = TABS[index] == tab ? UiButton.Variant.PRIMARY : UiButton.Variant.NORMAL;
            UiButton tabBtn = new UiButton(bx, tabY, bw, UiTheme.BUTTON_HEIGHT,
                Component.literal(TAB_LABELS[index]), variant, () -> selectTab(tabIndex));
            tabButtons.add(tabBtn);
            addRenderableWidget(tabBtn);
        }

        if (search == null) {
            search = new UiSearchField(this.font, x, searchY(), w, SEARCH_HEIGHT, Component.literal("Suche"));
            search.setPlaceholder("Suche");
            search.setResponder(value -> rememberSearch());
        } else {
            search.setX(x);
            search.setY(searchY());
            search.setWidth(w);
            search.setHeight(SEARCH_HEIGHT);
        }
        addRenderableWidget(search);

        scrollArea.setViewHeight(listHeight());
        scrollArea.setContentHeight(lines().size() * lineHeight());
        scrollArea.setScrollOffset(SAVED_SCROLL[tabIndex()]);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        UiPanel.drawBackdrop(graphics, this.width, this.height);
        UiPanel.drawPanel(graphics, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        rememberSearch();
        List<MkLevelRenderLine> lines = lines();
        int lineH = lineHeight();
        int viewTop = listTop();
        int viewH = listHeight();
        int viewBottom = viewTop + viewH;
        int x = contentX();
        int w = contentWidth();
        int rowW = Math.max(20, w - UiScrollArea.scrollbarWidth() - UiTheme.GAP);

        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(lines.size() * lineH);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());
        saveScroll();

        graphics.enableScissor(x, viewTop, x + rowW, viewBottom);
        int scroll = scrollArea.getScrollOffset();
        for (int index = 0; index < lines.size(); index++) {
            int textY = viewTop + index * lineH - scroll;
            if (textY + lineH <= viewTop || textY >= viewBottom) {
                continue;
            }
            MkLevelRenderLine line = lines.get(index);
            graphics.text(this.font, line.text, x + line.xOffset, textY, line.color, false);
            if (line.hasSecondPart && line.secondPartText != null) {
                graphics.text(this.font, line.secondPartText, x + line.secondPartXOffset, textY, line.secondPartColor, false);
            }
            if (line.hasThirdPart && line.thirdPartText != null) {
                graphics.text(this.font, line.thirdPartText, x + line.thirdPartXOffset, textY, line.thirdPartColor, false);
            }
        }
        graphics.disableScissor();

        scrollArea.drawScrollbar(graphics, x + w - UiScrollArea.scrollbarWidth(), viewTop, viewH);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0 && UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (!isInsidePanel(mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (button == 0) {
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, listTop(), listHeight())) {
                if (search != null) {
                    search.setFocused(false);
                }
                saveScroll();
                return true;
            }
        }
        boolean handled = super.mouseClicked(event, doubled);
        if (search != null && !search.isMouseOver(mouseX, mouseY)) {
            search.setFocused(false);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            saveScroll();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
            saveScroll();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollArea.mouseScrolled(mouseX, mouseY, scrollY, contentX(), listTop(), contentWidth(), listHeight())) {
            saveScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void selectTab(int index) {
        if (index < 0 || index >= TABS.length) {
            return;
        }
        saveScroll();
        tab = TABS[index];
        savedTab = index;
        scrollArea.setViewHeight(listHeight());
        scrollArea.setContentHeight(lines().size() * lineHeight());
        scrollArea.setScrollOffset(SAVED_SCROLL[index]);
        for (int i = 0; i < tabButtons.size(); i++) {
            tabButtons.get(i).setVariant(i == index ? UiButton.Variant.PRIMARY : UiButton.Variant.NORMAL);
        }
    }

    private void saveScroll() {
        SAVED_SCROLL[tabIndex()] = scrollArea.getScrollOffset();
    }

    private void rememberSearch() {
        String value = search == null ? "" : search.getValue();
        if (!value.equals(appliedSearch)) {
            appliedSearch = value;
            scrollArea.setScrollOffset(0);
            saveScroll();
        }
    }

    private int tabIndex() {
        for (int index = 0; index < TABS.length; index++) {
            if (TABS[index] == tab) {
                return index;
            }
        }
        return 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<MkLevelRenderLine> lines() {
        MkLevelOverlayTab previousTab = MkLevelState.mkLevelActiveTab;
        String previousSearch = MkLevelState.mkLevelSearchText;
        MkLevelState.mkLevelActiveTab = tab;
        MkLevelState.mkLevelSearchText = search == null ? "" : search.getValue();
        try {
            return MkLevelOverlayRenderer.buildMkLevelRenderLines(this.minecraft);
        } finally {
            MkLevelState.mkLevelActiveTab = previousTab;
            MkLevelState.mkLevelSearchText = previousSearch;
        }
    }

    private int lineHeight() {
        return this.font.lineHeight + 2;
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        int px = panelX();
        int py = panelY();
        return mouseX >= px && mouseX < px + panelWidth()
            && mouseY >= py && mouseY < py + panelHeight();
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
        return Math.max(20, panelWidth() - UiTheme.PADDING * 2);
    }

    private int tabsY() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int searchY() {
        return tabsY() + UiTheme.BUTTON_HEIGHT + UiTheme.GAP;
    }

    private int listTop() {
        return searchY() + SEARCH_HEIGHT + UiTheme.GAP;
    }

    private int listHeight() {
        return Math.max(0, panelY() + panelHeight() - UiTheme.PADDING - listTop());
    }
}
