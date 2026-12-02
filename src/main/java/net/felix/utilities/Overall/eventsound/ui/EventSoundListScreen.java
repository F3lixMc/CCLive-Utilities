package net.felix.utilities.Overall.eventsound.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.eventsound.config.EventSoundStore;
import net.felix.utilities.Overall.eventsound.data.EventSoundKind;
import net.felix.utilities.Overall.eventsound.data.EventSoundRule;
import net.felix.utilities.Overall.eventsound.sound.EventSoundPlayer;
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
 * Liste der gespeicherten Event-Sounds.
 */
public final class EventSoundListScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 460;
    private static final int PANEL_PREFERRED_HEIGHT = 360;
    private static final int SEARCH_HEIGHT = 20;
    private static final int ROW_HEIGHT = UiTheme.ROW;
    private static final int ICON = 16;
    private static final int ROW_BUTTON_SIZE = 18;

    private final Screen parent;
    private final UiScrollArea scrollArea = new UiScrollArea();
    private final List<UiButton> playButtons = new ArrayList<>();
    private final List<UiButton> deleteButtons = new ArrayList<>();
    private final List<UiButton> rowWidgets = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private UiSearchField searchField;
    private String searchQuery = "";

    public EventSoundListScreen(Screen parent) {
        super(Component.literal("Event-Sounds"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        playButtons.clear();
        deleteButtons.clear();
        rowWidgets.clear();

        if (searchField == null) {
            searchField = new UiSearchField(this.font, 0, 0, 10, SEARCH_HEIGHT, Component.literal("Suche"));
            searchField.setPlaceholder("Suchen...");
            searchField.setResponder(value -> {
                searchQuery = value == null ? "" : value;
                scrollArea.setScrollOffset(0);
                syncRowButtons(filteredRules());
            });
        }
        int contentX = contentX();
        int contentW = contentWidth();
        searchField.setX(contentX);
        searchField.setY(searchY());
        searchField.setWidth(contentW);
        searchField.setHeight(SEARCH_HEIGHT);
        addRenderableWidget(searchField);

        int footerY = footerY();
        int remaining = Math.max(1, contentW);
        int plusW = Math.min(24, Math.max(1, remaining / 5));
        remaining -= plusW + UiTheme.GAP;
        int stopW = Math.min(56, Math.max(1, remaining / 2));
        int fertigW = Math.min(80, Math.max(1, remaining - stopW - UiTheme.GAP));
        addRenderableWidget(EventSoundUi.button("+", UiButton.Variant.PRIMARY, this::openType,
            contentX, footerY, plusW, UiTheme.BUTTON_HEIGHT, "Event hinzufügen"));
        UiButton stop = EventSoundUi.stopButton(contentX + plusW + UiTheme.GAP, footerY);
        stop.setWidth(stopW);
        addRenderableWidget(stop);
        addRenderableWidget(EventSoundUi.button("Fertig", UiButton.Variant.NORMAL, this::onClose,
            contentX + contentW - fertigW, footerY, fertigW, UiTheme.BUTTON_HEIGHT, null));

        syncRowButtons(filteredRules());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        List<EventSoundRule> rules = filteredRules();
        syncRowButtons(rules);

        super.extractRenderState(context, mouseX, mouseY, delta);

        int listX = contentX();
        int listY = listTop();
        int listW = contentWidth();
        int listH = listHeight();
        int listBottom = listY + listH;
        int trackW = UiScrollArea.scrollbarWidth();
        int rowW = Math.max(1, listW - trackW - 2);

        rows.clear();
        String hoveredTip = null;
        context.enableScissor(listX, listY, listX + rowW, listBottom);
        for (int index = 0; index < rules.size(); index++) {
            int rowY = listY + index * ROW_HEIGHT - scrollArea.getScrollOffset();
            if (rowY + ROW_HEIGHT <= listY || rowY >= listBottom) {
                continue;
            }
            EventSoundRule rule = rules.get(index);
            int deleteX = listX + rowW - ROW_BUTTON_SIZE - 2;
            int speakerX = deleteX - ROW_BUTTON_SIZE - 4;
            int gearX = speakerX - ICON - 4;
            int gearY = rowY + (ROW_HEIGHT - ICON) / 2;
            boolean inView = mouseY >= listY && mouseY < listBottom;
            boolean gearHover = inView && EventSoundUi.inside(mouseX, mouseY, gearX, gearY, ICON, ICON);
            boolean speakerHover = inView && EventSoundUi.inside(mouseX, mouseY, speakerX, rowY + 2, ROW_BUTTON_SIZE, ROW_BUTTON_SIZE);
            boolean deleteHover = inView && EventSoundUi.inside(mouseX, mouseY, deleteX, rowY + 2, ROW_BUTTON_SIZE, ROW_BUTTON_SIZE);
            boolean rowHover = inView && EventSoundUi.inside(mouseX, mouseY, listX, rowY, rowW, ROW_HEIGHT);
            if (rowHover) {
                context.fill(listX, rowY, listX + rowW, rowY + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }
            context.fill(listX, rowY + 2, listX + 3, rowY + ROW_HEIGHT - 2, EventSoundUi.kindColor(rule.kind));

            String sound = rule.soundFile == null || rule.soundFile.isBlank() ? "Kein Sound" : rule.soundFile;
            int labelWidth = Math.max(0, gearX - listX - 12);
            if (rowW > 220) {
                int soundX = Math.max(listX + 90, gearX - 96);
                EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, sound, 90), soundX, rowY + 6, UiTheme.TEXT_MUTED);
                labelWidth = Math.max(0, soundX - listX - 14);
            }
            EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, rule.listLabel(), labelWidth), listX + 8, rowY + 6, UiTheme.TEXT);

            if (gearHover) {
                context.fill(gearX - 1, gearY - 1, gearX + ICON + 1, gearY + ICON + 1, 0x40FFFFFF);
                hoveredTip = "Einstellungen öffnen";
            } else if (speakerHover) {
                hoveredTip = "Sound abspielen";
            } else if (deleteHover) {
                hoveredTip = "Event entfernen";
            }
            EventSoundUi.drawGear(context, gearX, gearY, ICON);
            rows.add(new Row(rule, rowY, gearX, gearY));
        }
        context.disableScissor();

        scrollArea.renderWidgets(context, mouseX, mouseY, delta, listX, listY, rowW, listH, rowWidgets);
        scrollArea.drawScrollbar(context, listX + listW - trackW, listY, listH);

        if (rules.isEmpty()) {
            String emptyText = EventSoundStore.rules().isEmpty()
                ? "Noch keine Events. Mit + eines anlegen."
                : "Keine passenden Events gefunden.";
            EventSoundUi.text(context, this.font, emptyText, listX + 4, listY + 6, UiTheme.TEXT_MUTED);
        }
        if (hoveredTip != null) {
            EventSoundUi.hoverTip(context, this.font, hoveredTip, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
                onClose();
                return true;
            }
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, listTop(), listHeight())) {
                syncRowButtons(filteredRules());
                return true;
            }
            if (scrollArea.isMouseInViewport(mouseX, mouseY, contentX(), listTop(), contentWidth() - UiScrollArea.scrollbarWidth() - 2, listHeight())) {
                for (Row row : rows) {
                    int rowOpenWidth = row.gearX + ICON + 2 - contentX();
                    if (EventSoundUi.inside(mouseX, mouseY, contentX(), row.y, rowOpenWidth, ROW_HEIGHT)) {
                        openRule(row.rule.copy());
                        return true;
                    }
                }
            }
        }
        if (!scrollArea.isMouseInViewport(mouseX, mouseY, contentX(), listTop(), contentWidth(), listHeight())) {
            rowWidgets.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            syncRowButtons(filteredRules());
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
            syncRowButtons(filteredRules());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    private List<EventSoundRule> filteredRules() {
        List<EventSoundRule> sorted = new ArrayList<>(EventSoundStore.rules());
        sorted.sort(Comparator.comparingInt(rule -> kindOrder(rule.kind)));
        if (searchQuery == null || searchQuery.isBlank()) {
            return sorted;
        }
        List<EventSoundRule> filtered = new ArrayList<>();
        for (EventSoundRule rule : sorted) {
            String candidate = rule.listLabel() + " " + (rule.soundFile == null ? "" : rule.soundFile);
            if (UiSearchField.matches(searchQuery, candidate)) {
                filtered.add(rule);
            }
        }
        return filtered;
    }

    private void syncRowButtons(List<EventSoundRule> rules) {
        int viewH = listHeight();
        scrollArea.setViewHeight(viewH);
        scrollArea.setContentHeight(rules.size() * ROW_HEIGHT);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int first = firstVisibleRow();
        int visibleSlots = visibleListRows();
        int slots = Math.min(visibleSlots, Math.max(0, rules.size() - first));

        while (playButtons.size() > slots) {
            UiButton play = playButtons.remove(playButtons.size() - 1);
            UiButton delete = deleteButtons.remove(deleteButtons.size() - 1);
            rowWidgets.remove(play);
            rowWidgets.remove(delete);
            removeWidget(play);
            removeWidget(delete);
        }
        while (playButtons.size() < slots) {
            int slot = playButtons.size();
            UiButton play = EventSoundUi.button("♪", UiButton.Variant.NORMAL, () -> {
                List<EventSoundRule> current = filteredRules();
                int index = firstVisibleRow() + slot;
                if (index >= 0 && index < current.size()) {
                    EventSoundRule r = current.get(index);
                    EventSoundPlayer.playFile(r.soundFile, r.volume, r.maxSeconds);
                }
            }, 0, 0, ROW_BUTTON_SIZE, ROW_BUTTON_SIZE, null);
            UiButton delete = EventSoundUi.button("x", UiButton.Variant.DANGER, () -> {
                List<EventSoundRule> current = filteredRules();
                int index = firstVisibleRow() + slot;
                if (index >= 0 && index < current.size()) {
                    EventSoundStore.remove(current.get(index).id);
                    syncRowButtons(filteredRules());
                }
            }, 0, 0, ROW_BUTTON_SIZE, ROW_BUTTON_SIZE, null);
            playButtons.add(play);
            deleteButtons.add(delete);
            rowWidgets.add(play);
            rowWidgets.add(delete);
            addWidget(play);
            addWidget(delete);
        }

        int listX = contentX();
        int rowW = Math.max(1, contentWidth() - UiScrollArea.scrollbarWidth() - 2);
        int deleteX = listX + rowW - ROW_BUTTON_SIZE - 2;
        int speakerX = deleteX - ROW_BUTTON_SIZE - 4;
        for (int slot = 0; slot < slots; slot++) {
            int rowY = listTop() + (first + slot) * ROW_HEIGHT - scrollArea.getScrollOffset();
            UiButton play = playButtons.get(slot);
            play.setX(speakerX);
            play.setY(rowY + 2);
            UiButton delete = deleteButtons.get(slot);
            delete.setX(deleteX);
            delete.setY(rowY + 2);
        }
        scrollArea.updateWidgetVisibility(listX, listTop(), rowW, viewH, rowWidgets);
    }

    private int firstVisibleRow() {
        return Math.max(0, scrollArea.getScrollOffset() / ROW_HEIGHT);
    }

    private int visibleListRows() {
        int h = listHeight();
        if (h <= 0) {
            return 0;
        }
        return Math.max(0, (h + ROW_HEIGHT - 1) / ROW_HEIGHT + 1);
    }

    private static int kindOrder(EventSoundKind kind) {
        if (kind == EventSoundKind.BLUEPRINT) {
            return 0;
        }
        if (kind == EventSoundKind.CUSTOM) {
            return 1;
        }
        return 2;
    }

    private void openType() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new EventSoundTypeScreen(this));
        }
    }

    private void openRule(EventSoundRule rule) {
        if (this.minecraft == null) {
            return;
        }
        this.minecraft.gui.setScreen(new EventSoundEditScreen(this, rule));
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
        return panelWidth() - UiTheme.PADDING * 2;
    }

    private int searchY() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int listTop() {
        return searchY() + SEARCH_HEIGHT + UiTheme.GAP;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int listHeight() {
        return Math.max(0, footerY() - UiTheme.GAP - listTop());
    }

    private record Row(EventSoundRule rule, int y, int gearX, int gearY) {
    }
}
