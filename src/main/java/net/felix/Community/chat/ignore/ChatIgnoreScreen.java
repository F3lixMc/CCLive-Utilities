package net.felix.Community.chat.ignore;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.felix.Community.chat.ChatPlayerSearch;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Liste der ignorierten Spieler für das lokale Konto. Dieselbe Liste wie das Rechtsklick-Menü.
 * Vorschläge zeichnen nur Text und lassen das Suchfeld stehen. Die Listen scrollen, das Feld nicht.
 */
public class ChatIgnoreScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 320;
    private static final int PANEL_PREFERRED_HEIGHT = 240;
    private static final int TITLE_BAR = UiPanel.TITLE_BAR_HEIGHT;
    private static final int FIELD_HEIGHT = 20;
    private static final int BUTTON_WIDTH = 80;
    private static final int REMOVE_WIDTH = 74;
    private static final int ROW_HEIGHT = ChatIgnoreLayout.LIST_ROW;
    private static final int DROPDOWN_ROW = ChatIgnoreLayout.DROPDOWN_ROW;
    private static final int STATUS_GAP = 12;
    private static final int BOTTOM_BUTTON_HEIGHT = UiTheme.BUTTON_HEIGHT;

    private final Runnable listener = this::refreshButtons;
    private final AtomicBoolean pending = new AtomicBoolean(false);
    private final ChatIgnoreTyping typing = new ChatIgnoreTyping();
    private final UiScrollArea listScroll = new UiScrollArea();
    private final List<UiButton> removeButtons = new ArrayList<>();
    private UiSearchField nameBox;
    private boolean refreshing;
    private boolean listening;
    private boolean applying;
    private String draft = "";
    private String status = "";
    private int mouseX;
    private int mouseY;
    private int suggestionScroll;
    private List<ChatIgnoreRules.Match> suggestions = List.of();

    public ChatIgnoreScreen() {
        super(Component.literal("Ignorierte Spieler"));
    }

    public static void open() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(() -> client.gui.setScreen(new ChatIgnoreScreen()));
        }
    }

    @Override
    protected void init() {
        super.init();
        if (!listening) {
            ChatIgnoreList.shared().addListener(listener);
            listening = true;
        }
        removeButtons.clear();
        ensureField();
        layoutWidgets();
    }

    private void ensureField() {
        if (nameBox != null) {
            return;
        }
        nameBox = new UiSearchField(this.font, 0, 0, 10, FIELD_HEIGHT, Component.literal("Spielername"));
        nameBox.setPlaceholder("Spielername");
        nameBox.setMaxLength(32);
        nameBox.setResponder(this::onType);
    }

    private void layoutWidgets() {
        clearWidgets();
        removeButtons.clear();
        ensureField();

        int panelX = panelX();
        int panelY = panelY();
        int panelW = panelWidth();
        int contentX = panelX + UiTheme.PADDING;
        int contentW = panelW - UiTheme.PADDING * 2;
        int fieldW = Math.max(60, contentW - BUTTON_WIDTH - UiTheme.GAP);
        int fieldY = panelY + TITLE_BAR + UiTheme.PADDING;

        nameBox.setX(contentX);
        nameBox.setY(fieldY);
        nameBox.setWidth(fieldW);
        nameBox.setHeight(FIELD_HEIGHT);
        addRenderableWidget(nameBox);

        addRenderableWidget(new UiButton(contentX + fieldW + UiTheme.GAP, fieldY, BUTTON_WIDTH, FIELD_HEIGHT,
            Component.literal("Hinzufügen"), UiButton.Variant.PRIMARY, this::addName));

        int closeY = panelY + panelHeight() - UiTheme.PADDING - BOTTOM_BUTTON_HEIGHT;
        int closeW = Math.min(100, contentW);
        int closeX = panelX + (panelW - closeW) / 2;
        addRenderableWidget(new UiButton(closeX, closeY, closeW, BOTTOM_BUTTON_HEIGHT,
            Component.literal("Schließen"), UiButton.Variant.NORMAL, this::onClose));

        syncRemoveButtons(currentNames());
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

    private int fieldY() {
        return panelY() + TITLE_BAR + UiTheme.PADDING;
    }

    private int listTop() {
        return fieldY() + FIELD_HEIGHT + UiTheme.GAP;
    }

    private int listBottom() {
        return panelY() + panelHeight() - UiTheme.PADDING - BOTTOM_BUTTON_HEIGHT - UiTheme.GAP;
    }

    private int listHeight() {
        return Math.max(0, listBottom() - listTop());
    }

    private int listViewportWidth() {
        return Math.max(40, contentWidth() - REMOVE_WIDTH - UiTheme.GAP - UiScrollArea.scrollbarWidth() - 2);
    }

    private int removeX() {
        return contentX() + listViewportWidth() + UiTheme.GAP;
    }

    private void onType(String value) {
        if (applying || nameBox == null) {
            return;
        }
        draft = value == null ? "" : value;
        typing.replaceText(draft, nameBox.getCursorPosition(), nameBox.getCursorPosition());
        if (draft.trim().length() < 2) {
            ChatPlayerSearch.cancel();
            suggestions = List.of();
            status = "";
            suggestionScroll = 0;
            syncRemoveButtons(currentNames());
            return;
        }
        status = "Suche …";
        suggestions = List.of();
        suggestionScroll = 0;
        syncRemoveButtons(currentNames());
        long generation = typing.generation();
        ChatPlayerSearch.search(draft, result -> showSearch(generation, result));
    }

    private void showSearch(long generation, ChatPlayerSearch.Result result) {
        if (nameBox == null || result == null) {
            return;
        }
        String current = nameBox.getValue() == null ? "" : nameBox.getValue();
        if (!ChatPlayerSearch.isCurrent(generation, result.query(), typing.generation(), current)) {
            return;
        }
        List<ChatIgnoreRules.Match> shown = ChatIgnoreRules.suggestions(
            result.matches(),
            ChatIgnoreList.localPlayerName(),
            result.selfId());
        if (!typing.offer(generation, result.query(), shown, result.error())) {
            return;
        }
        suggestions = typing.suggestions();
        status = typing.status();
        suggestionScroll = 0;
        syncRemoveButtons(currentNames());
    }

    private void addName() {
        String account = ChatIgnoreList.localAccountId();
        if (account == null || nameBox == null || !pending.compareAndSet(false, true)) {
            return;
        }
        String name = nameBox.getValue() == null ? "" : nameBox.getValue().trim();
        if (name.isEmpty()) {
            pending.set(false);
            return;
        }
        status = "Suche …";
        ChatPlayerSearch.search(name, result -> finishAdd(account, name, result));
    }

    private void finishAdd(String account, String name, ChatPlayerSearch.Result result) {
        pending.set(false);
        if (nameBox == null || result == null) {
            return;
        }
        if (result.error() != null) {
            status = result.error();
            return;
        }
        typing.replaceText(name, name.length(), name.length());
        String problem = typing.submit(result.matches(), ChatIgnoreList.localPlayerName(), result.selfId());
        if (problem != null) {
            status = problem;
            return;
        }
        ChatIgnoreRules.Match match = ChatIgnoreRules.confirmed(
            name, result.matches(), ChatIgnoreList.localPlayerName(), result.selfId());
        draft = "";
        suggestions = List.of();
        status = "";
        suggestionScroll = 0;
        applying = true;
        nameBox.setValue("");
        applying = false;
        ChatIgnoreList.shared().ignore(account, match.name(), match.playerId());
    }

    private void pick(ChatIgnoreRules.Match match) {
        if (nameBox == null || match == null || match.name() == null) {
            return;
        }
        typing.pick(match);
        applying = true;
        nameBox.setValue(match.name());
        nameBox.setCursorPosition(match.name().length());
        nameBox.setHighlightPos(nameBox.getCursorPosition());
        applying = false;
        nameBox.setFocused(true);
        draft = match.name();
        long generation = typing.generation();
        ChatPlayerSearch.search(match.name(), result -> showSearch(generation, result));
    }

    private List<String> currentNames() {
        String account = ChatIgnoreList.localAccountId();
        return account == null ? List.of() : ChatIgnoreList.shared().names(account);
    }

    private void syncRemoveButtons(List<String> names) {
        int viewHeight = listHeight();
        listScroll.setViewHeight(viewHeight);
        listScroll.setContentHeight(names.size() * ROW_HEIGHT);
        listScroll.setScrollOffset(listScroll.getScrollOffset());
        suggestionScroll = clampSuggestionScroll();

        int visibleRows = visibleListRows();
        int start = firstVisibleRow();
        int slots = Math.min(visibleRows, Math.max(0, names.size() - start));
        while (removeButtons.size() > slots) {
            removeWidget(removeButtons.remove(removeButtons.size() - 1));
        }
        while (removeButtons.size() < slots) {
            int slot = removeButtons.size();
            UiButton button = new UiButton(removeX(), listRowY(slot) + 1, REMOVE_WIDTH, 18,
                Component.literal("Entfernen"), UiButton.Variant.DANGER, () -> {
                    int index = firstVisibleRow() + slot;
                    List<String> current = currentNames();
                    if (index >= 0 && index < current.size()) {
                        removeName(current.get(index));
                    }
                });
            removeButtons.add(button);
            addWidget(button);
        }
        for (int slot = 0; slot < removeButtons.size(); slot++) {
            UiButton button = removeButtons.get(slot);
            int rowY = listRowY(slot);
            button.setX(removeX());
            button.setY(rowY + 1);
            button.visible = true;
            button.active = true;
        }
        listScroll.updateWidgetVisibility(contentX(), listTop(), contentWidth(), listHeight(), removeButtons);
        for (int slot = 0; slot < removeButtons.size(); slot++) {
            UiButton button = removeButtons.get(slot);
            if (button.visible && listRowCoveredByDropdown(slot)) {
                button.visible = false;
                button.active = false;
            }
        }
    }

    private int firstVisibleRow() {
        if (ROW_HEIGHT <= 0) {
            return 0;
        }
        return Math.max(0, listScroll.getScrollOffset() / ROW_HEIGHT);
    }

    private int visibleListRows() {
        if (ROW_HEIGHT <= 0 || listHeight() <= 0) {
            return 0;
        }
        return Math.max(0, (listHeight() + ROW_HEIGHT - 1) / ROW_HEIGHT + 1);
    }

    private int listRowY(int slot) {
        int index = firstVisibleRow() + slot;
        return listTop() + index * ROW_HEIGHT - listScroll.getScrollOffset();
    }

    private boolean listRowCoveredByDropdown(int slot) {
        int visibleSuggestions = dropdownVisibleRows();
        if (visibleSuggestions <= 0) {
            return false;
        }
        int dropBottom = listTop() + visibleSuggestions * DROPDOWN_ROW;
        int rowTop = listRowY(slot);
        return rowTop < dropBottom && rowTop + ROW_HEIGHT > listTop();
    }

    private int dropdownVisibleRows() {
        if (suggestions.isEmpty()) {
            return 0;
        }
        int maxRows = Math.max(0, listHeight() / DROPDOWN_ROW);
        return Math.min(ChatIgnoreLayout.VISIBLE_SUGGESTIONS, Math.min(maxRows, suggestions.size()));
    }

    private int clampSuggestionScroll() {
        int max = Math.max(0, suggestions.size() - dropdownVisibleRows());
        if (suggestionScroll < 0) {
            return 0;
        }
        if (suggestionScroll > max) {
            return max;
        }
        return suggestionScroll;
    }

    private void removeName(String name) {
        String account = ChatIgnoreList.localAccountId();
        if (account == null) {
            return;
        }
        ChatIgnoreList.shared().unignore(account, name);
    }

    private void refreshButtons() {
        if (refreshing) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() != this) {
            return;
        }
        refreshing = true;
        boolean focused = nameBox != null && nameBox.isFocused();
        client.execute(() -> {
            try {
                if (client.gui.screen() == this) {
                    String oldDraft = draft;
                    int oldScroll = listScroll.getScrollOffset();
                    layoutWidgets();
                    if (nameBox.getValue() == null || !nameBox.getValue().equals(oldDraft)) {
                        applying = true;
                        nameBox.setValue(oldDraft);
                        applying = false;
                    }
                    listScroll.setScrollOffset(oldScroll);
                    syncRemoveButtons(currentNames());
                    if (focused) {
                        nameBox.setFocused(true);
                    }
                }
            } finally {
                refreshing = false;
            }
        });
    }

    private int suggestionAt(double pointerX, double pointerY) {
        int rows = dropdownVisibleRows();
        if (rows <= 0) {
            return -1;
        }
        int x = contentX();
        int y = listTop();
        int w = contentWidth();
        int h = rows * DROPDOWN_ROW;
        if (pointerX < x || pointerX >= x + w || pointerY < y || pointerY >= y + h) {
            return -1;
        }
        int slot = (int) ((pointerY - y) / DROPDOWN_ROW);
        int index = suggestionScroll + slot;
        return index >= 0 && index < suggestions.size() ? index : -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (KeyBindingUtility.legacyMouseButton(event.button()) == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), event.x(), event.y())) {
                onClose();
                return true;
            }
            int row = suggestionAt(event.x(), event.y());
            if (row >= 0) {
                pick(suggestions.get(row));
                return true;
            }
            // Scrollbar click for the ignore list.
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (listScroll.mouseClicked(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), trackX, listTop(), listHeight())) {
                syncRemoveButtons(currentNames());
                return true;
            }
        }
        listScroll.updateWidgetVisibility(contentX(), listTop(), contentWidth(), listHeight(), removeButtons);
        for (int slot = 0; slot < removeButtons.size(); slot++) {
            UiButton button = removeButtons.get(slot);
            if (button.visible && listRowCoveredByDropdown(slot)) {
                button.visible = false;
                button.active = false;
            }
        }
        // Half-scrolled rows must not react outside the list; the next frame restores the state.
        if (!listScroll.isMouseInViewport(event.x(), event.y(), contentX(), listTop(), contentWidth(), listHeight())) {
            removeButtons.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (listScroll.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            syncRemoveButtons(currentNames());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (listScroll.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (nameBox != null && nameBox.isFocused()
            && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            addName();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical == 0) {
            return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        }
        int rows = dropdownVisibleRows();
        if (rows > 0) {
            int dropH = rows * DROPDOWN_ROW;
            if (mouseX >= contentX() && mouseX < contentX() + contentWidth() && mouseY >= listTop() && mouseY < listTop() + dropH) {
                int max = Math.max(0, suggestions.size() - rows);
                int delta = vertical > 0 ? -1 : 1;
                suggestionScroll = Math.max(0, Math.min(max, suggestionScroll + delta));
                syncRemoveButtons(currentNames());
                return true;
            }
        }
        int before = listScroll.getScrollOffset();
        if (listScroll.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listHeight())) {
            if (listScroll.getScrollOffset() != before) {
                syncRemoveButtons(currentNames());
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        ChatIgnoreList.shared().removeListener(listener);
        super.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, "Ignorierte Spieler", panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        super.extractRenderState(context, mouseX, mouseY, delta);

        List<String> names = currentNames();
        int x = contentX();
        int listTop = listTop();
        int listBottom = listBottom();
        int listW = contentWidth();
        int viewH = listHeight();
        listScroll.setViewHeight(viewH);
        listScroll.setContentHeight(names.size() * ROW_HEIGHT);

        if (names.isEmpty()) {
            context.text(this.font, "Keine Spieler ignoriert.", x, listTop + 2, UiTheme.TEXT_MUTED, false);
        } else {
            int first = firstVisibleRow();
            int visible = visibleListRows();
            context.enableScissor(x, listTop, x + listW, listBottom);
            for (int slot = 0; slot < visible; slot++) {
                int index = first + slot;
                if (index >= names.size()) {
                    break;
                }
                int rowY = listTop + index * ROW_HEIGHT - listScroll.getScrollOffset();
                if (rowY + ROW_HEIGHT <= listTop || rowY >= listBottom) {
                    continue;
                }
                boolean rowHovered = mouseX >= x && mouseX < x + listW && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT
                    && mouseY >= listTop && mouseY < listBottom;
                if (rowHovered) {
                    context.fill(x, rowY, x + listW, rowY + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
                }
                context.text(this.font, names.get(index), x, rowY + 5, UiTheme.TEXT, false);
            }
            context.disableScissor();

            int trackX = x + listW - UiScrollArea.scrollbarWidth();
            listScroll.drawScrollbar(context, trackX, listTop, viewH);
        }

        int[] originalY = new int[removeButtons.size()];
        for (int slot = 0; slot < removeButtons.size(); slot++) {
            UiButton button = removeButtons.get(slot);
            originalY[slot] = button.getY();
            if (listRowCoveredByDropdown(slot)) {
                button.setY(listTop() - 1000);
            }
        }
        listScroll.renderWidgets(context, mouseX, mouseY, delta, contentX(), listTop(), contentWidth(), listHeight(), removeButtons);
        for (int slot = 0; slot < removeButtons.size(); slot++) {
            removeButtons.get(slot).setY(originalY[slot]);
        }

        drawDropdown(context);
    }

    private void drawDropdown(GuiGraphicsExtractor context) {
        int x = contentX();
        int y = listTop();
        int w = contentWidth();
        if (!suggestions.isEmpty()) {
            int rows = dropdownVisibleRows();
            int h = rows * DROPDOWN_ROW;
            context.fill(x, y, x + w, y + h, UiTheme.SURFACE);
            UiPanel.drawBorder(context, x, y, w, h, UiTheme.BORDER);
            String typed = nameBox == null || nameBox.getValue() == null ? "" : nameBox.getValue().trim();
            int hover = suggestionAt(mouseX, mouseY);
            int start = suggestionScroll;
            for (int slot = 0; slot < rows; slot++) {
                int index = start + slot;
                if (index >= suggestions.size()) {
                    break;
                }
                ChatIgnoreRules.Match match = suggestions.get(index);
                boolean over = index == hover;
                boolean chosen = match.name().equalsIgnoreCase(typed);
                if (over || chosen) {
                    int rowY = y + slot * DROPDOWN_ROW;
                    context.fill(x + 1, rowY, x + w - 1, rowY + DROPDOWN_ROW, over ? 0x33FFFFFF : 0x22FFFFFF);
                }
                context.text(this.font, match.name(), x + 4, y + slot * DROPDOWN_ROW + 2, UiTheme.TEXT, false);
            }
            return;
        }
        if (status != null && !status.isEmpty()) {
            context.text(this.font, status, x, y + 2, 0xFFD0C080, false);
        }
    }
}
