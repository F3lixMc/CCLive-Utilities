package net.felix.utilities.Overall.eventsound.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.eventsound.chat.EventSoundMatcher;
import net.felix.utilities.Overall.eventsound.config.EventSoundStore;
import net.felix.utilities.Overall.eventsound.data.EventSoundKind;
import net.felix.utilities.Overall.eventsound.data.EventSoundRule;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Auswahl des Schmiedezustands, bei dem ein Sound abgespielt wird.
 */
public final class SmithingStateScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 240;
    private static final int ROW_STEP = UiTheme.BUTTON_HEIGHT + UiTheme.GAP;

    private final Screen listScreen;
    private final Screen backScreen;
    private final EventSoundRule editing;
    private final UiScrollArea scrollArea = new UiScrollArea();
    private final List<UiButton> stateButtons = new ArrayList<>();

    public SmithingStateScreen(Screen listScreen, Screen backScreen) {
        this(listScreen, backScreen, null);
    }

    public SmithingStateScreen(Screen listScreen, Screen backScreen, EventSoundRule editing) {
        super(Component.literal("Schmiedezustand"));
        this.listScreen = listScreen;
        this.backScreen = backScreen;
        this.editing = editing;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        stateButtons.clear();

        for (String state : EventSoundMatcher.SMITHING_STATES) {
            UiButton button = EventSoundUi.button(state, () -> choose(state), 0, 0, 10, UiTheme.BUTTON_HEIGHT);
            stateButtons.add(button);
            addWidget(button);
        }

        addRenderableWidget(EventSoundUi.button("Zurück", UiButton.Variant.NORMAL, this::onClose,
            contentX(), footerY(), contentWidth(), UiTheme.BUTTON_HEIGHT, null));

        syncStateLayout();
    }

    private void syncStateLayout() {
        int viewH = listHeight();
        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(stateButtons.size() * ROW_STEP);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int x = contentX();
        int buttonW = scrollArea.isScrollable()
            ? Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
        for (int i = 0; i < stateButtons.size(); i++) {
            UiButton button = stateButtons.get(i);
            button.setX(x);
            button.setY(listTop() + i * ROW_STEP - scrollArea.getScrollOffset());
            button.setWidth(buttonW);
            button.setHeight(UiTheme.BUTTON_HEIGHT);
        }
        scrollArea.updateWidgetVisibility(x, listTop(), buttonW, viewH, stateButtons);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        syncStateLayout();
        super.extractRenderState(context, mouseX, mouseY, delta);
        int viewW = scrollArea.isScrollable()
            ? Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
        scrollArea.renderWidgets(context, mouseX, mouseY, delta, contentX(), listTop(), viewW, listHeight(), stateButtons);
        scrollArea.drawScrollbar(context, contentX() + contentWidth() - UiScrollArea.scrollbarWidth(), listTop(), listHeight());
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
                syncStateLayout();
                return true;
            }
        }
        if (!scrollArea.isMouseInViewport(event.x(), event.y(), contentX(), listTop(), contentWidth(), listHeight())) {
            stateButtons.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            syncStateLayout();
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
            syncStateLayout();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(backScreen);
        }
    }

    private int panelWidth() {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
    }

    private int panelHeight() {
        int preferred = UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING * 2
            + EventSoundMatcher.SMITHING_STATES.size() * ROW_STEP
            + UiTheme.GAP + UiTheme.BUTTON_HEIGHT;
        return UiPanel.fitSize(preferred, this.height);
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

    private int listTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int listHeight() {
        return Math.max(0, footerY() - UiTheme.GAP - listTop());
    }

    private void choose(String state) {
        if (this.minecraft == null) {
            return;
        }
        if (editing != null) {
            editing.kind = EventSoundKind.SMITHING;
            editing.target = state;
            this.minecraft.gui.setScreen(backScreen);
            return;
        }
        EventSoundRule rule = EventSoundStore.findSmithing(state).orElseGet(() -> {
            EventSoundRule created = new EventSoundRule();
            created.kind = EventSoundKind.SMITHING;
            created.target = state;
            return created;
        });
        this.minecraft.gui.setScreen(new EventSoundEditScreen(listScreen, rule));
    }
}
