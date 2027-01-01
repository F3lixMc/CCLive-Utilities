package net.felix.utilities.Overall.eventsound.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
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
 * Auswahl, welche Art von Event angelegt wird.
 */
public final class EventSoundTypeScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 240;
    private static final int PANEL_PREFERRED_HEIGHT = 176;
    private static final int ROW_STEP = UiTheme.BUTTON_HEIGHT + UiTheme.GAP;

    private final Screen listScreen;
    private final UiScrollArea scrollArea = new UiScrollArea();
    private final List<UiButton> optionButtons = new ArrayList<>();

    public EventSoundTypeScreen(Screen listScreen) {
        super(Component.literal("Event hinzufügen"));
        this.listScreen = listScreen;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        optionButtons.clear();

        optionButtons.add(EventSoundUi.button("Schmiedezustand", this::openSmithing, 0, 0, 10, UiTheme.BUTTON_HEIGHT));
        optionButtons.add(EventSoundUi.button("Bauplan-Drop", this::openBlueprint, 0, 0, 10, UiTheme.BUTTON_HEIGHT));
        optionButtons.add(EventSoundUi.button("Custom", this::openCustom, 0, 0, 10, UiTheme.BUTTON_HEIGHT));
        for (UiButton button : optionButtons) {
            addWidget(button);
        }

        int footerW = contentWidth();
        addRenderableWidget(EventSoundUi.button("Zurück", UiButton.Variant.NORMAL, this::onClose,
            contentX(), footerY(), footerW, UiTheme.BUTTON_HEIGHT, null));

        syncOptionLayout();
    }

    private void syncOptionLayout() {
        int viewH = listHeight();
        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(optionButtons.size() * ROW_STEP);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int x = contentX();
        int buttonW = scrollArea.isScrollable()
            ? Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
        for (int i = 0; i < optionButtons.size(); i++) {
            UiButton button = optionButtons.get(i);
            button.setX(x);
            button.setY(listTop() + i * ROW_STEP - scrollArea.getScrollOffset());
            button.setWidth(buttonW);
            button.setHeight(UiTheme.BUTTON_HEIGHT);
        }
        scrollArea.updateWidgetVisibility(x, listTop(), buttonW, viewH, optionButtons);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);
        EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, "Wähle, wobei ein Sound kommt.", contentWidth()),
            contentX(), subtitleY(), UiTheme.TEXT_MUTED);

        syncOptionLayout();
        super.extractRenderState(context, mouseX, mouseY, delta);
        int viewW = scrollArea.isScrollable()
            ? Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
        scrollArea.renderWidgets(context, mouseX, mouseY, delta, contentX(), listTop(), viewW, listHeight(), optionButtons);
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
                syncOptionLayout();
                return true;
            }
        }
        if (!scrollArea.isMouseInViewport(event.x(), event.y(), contentX(), listTop(), contentWidth(), listHeight())) {
            optionButtons.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            syncOptionLayout();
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
            syncOptionLayout();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(listScreen);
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
        return Math.max(20, panelWidth() - UiTheme.PADDING * 2);
    }

    private int subtitleY() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int listTop() {
        return subtitleY() + this.font.lineHeight + UiTheme.GAP + 2;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int listHeight() {
        return Math.max(0, footerY() - UiTheme.GAP - listTop());
    }

    private void openSmithing() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new SmithingStateScreen(listScreen, this));
        }
    }

    private void openBlueprint() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new BlueprintPickScreen(listScreen, this));
        }
    }

    private void openCustom() {
        if (this.minecraft == null) {
            return;
        }
        EventSoundRule rule = new EventSoundRule();
        rule.kind = EventSoundKind.CUSTOM;
        this.minecraft.gui.setScreen(new EventSoundEditScreen(listScreen, rule));
    }
}
