package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindActions;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture;
import net.felix.utilities.DragOverlay.keybind.ModHotkeyGate;
import net.felix.utilities.Factory.mklevel.data.MkLevelState;
import net.felix.utilities.Other.devtools.DevToolsScreen;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.keybinding.KeyCategories;
import net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay;
import net.felix.utilities.Overall.itemviewer.search.SearchFieldState;
import net.felix.utilities.Overall.searchbar.SearchBarUtility;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Command-palette overlay ("Commander") providing unified search, quick toggles, menus, keybinds,
 * and no-argument mod client commands.
 */
public class UiCommander extends Screen {

    public static final int MAX_RECENT = 8;
    private static final int MAX_VISIBLE_ROWS = 8;
    private static final int PREFERRED_WIDTH = 380;
    private static final int SEARCH_HEIGHT = 20;
    private static final int ROW_HEIGHT = UiTheme.ROW;

    /** Session-wide recent history (newest first, max {@value #MAX_RECENT}). */
    private static final List<RecentKey> SESSION_RECENT = new ArrayList<>();
    private static final Set<Integer> HANDLED_WHILE_DOWN = new HashSet<>();
    private static KeyMapping commanderKeyMapping;
    private static boolean initialized;
    /** The key that opened the palette is still down, so its character must not reach the search field. */
    private static boolean openingKeyHeld;

    /** Stable identity for an entry across screen openings in the current session. */
    public record RecentKey(UiSearchIndex.SourceType sourceType, String title, String path) {
        public RecentKey {
            sourceType = sourceType == null ? UiSearchIndex.SourceType.CONFIG_OPTION : sourceType;
            title = title == null ? "" : title;
            path = path == null ? "" : path;
        }

        public static RecentKey of(UiSearchIndex.Entry entry) {
            return new RecentKey(entry.sourceType(), entry.title(), entry.path());
        }
    }

    private record PaletteItem(
            UiSearchIndex.Entry entry,
            UiSearchSources.CommanderMeta meta,
            UiToggle toggleWidget
    ) {
        boolean hasToggle() {
            return meta != null && meta.hasToggle() && toggleWidget != null;
        }

        boolean dropsParent() {
            return meta != null && meta.dropsParent();
        }

        RecentKey recentKey() {
            return RecentKey.of(entry);
        }
    }

    private final Screen previousScreen;
    private final UiSearchIndex searchIndex = new UiSearchIndex();
    private final Map<UiSearchIndex.Entry, UiSearchSources.CommanderMeta> entryMeta = new IdentityHashMap<>();
    private final Map<UiSearchIndex.Entry, UiToggle> toggleWidgets = new IdentityHashMap<>();
    private final List<PaletteItem> displayedItems = new ArrayList<>();
    private final UiScrollArea scrollArea = new UiScrollArea();

    private UiSearchField searchField;
    private String searchQuery = "";
    private int selectedIndex = -1;
    private boolean configEditedCaptured;

    public UiCommander(Screen previousScreen) {
        super(Component.literal("Commander"));
        this.previousScreen = previousScreen;
        UiSearchSources.addCommanderSources(searchIndex, previousScreen, entryMeta);
        for (UiSearchIndex.Entry entry : searchIndex.entries()) {
            UiSearchSources.CommanderMeta meta = entryMeta.get(entry);
            if (meta != null && meta.hasToggle()) {
                boolean initial = meta.toggleGetter().getAsBoolean();
                toggleWidgets.put(entry, new UiToggle(0, 0, 40, ROW_HEIGHT, Component.empty(), initial, null));
            }
        }
        rebuildDisplayedItems();
    }

    /** Registers the Commander keybinding and client tick handler. */
    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        commanderKeyMapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.cclive-utilities.commander-open",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_F8,
                KeyCategories.of("cclive-utilities", "overall")
        ));
        ClientTickEvents.END_CLIENT_TICK.register(UiCommander::onClientTick);
    }

    public static KeyMapping getCommanderKeyMapping() {
        return commanderKeyMapping;
    }

    public static boolean isCommanderEnabled() {
        return CCLiveUtilitiesConfig.HANDLER.instance().commanderEnabled;
    }

    /** Opens the Commander over the current or given screen when enabled. */
    public static void open(Screen previousScreen) {
        if (!isCommanderEnabled()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || previousScreen instanceof UiCommander) {
            return;
        }
        client.gui.setScreen(new UiCommander(previousScreen));
    }

    /** Screen key-press hook called from {@code ScreenMixin}. */
    public static boolean handleScreenKeyPress(int keyCode, int scanCode, int modifiers) {
        if (!isCommanderEnabled() || DetailKeybindCapture.blocksModHotkeys() || commanderKeyMapping == null) {
            return false;
        }
        if (commanderKeyMapping.isUnbound()) {
            return false;
        }
        if (!commanderKeyMapping.matches(new KeyEvent(keyCode, scanCode, 0))) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.overlay() != null) {
            return false;
        }
        Screen screen = client.gui.screen();
        if (!isEligibleScreen(screen) || isTextFieldFocused(client)) {
            return false;
        }
        if (HANDLED_WHILE_DOWN.contains(keyCode)) {
            return true;
        }
        HANDLED_WHILE_DOWN.add(keyCode);
        ModHotkeyGate.discard(commanderKeyMapping);
        openingKeyHeld = true;
        open(screen);
        return true;
    }

    private static void onClientTick(Minecraft client) {
        DetailKeybindActions.tick();
        HANDLED_WHILE_DOWN.removeIf(key -> !InputConstants.isKeyDown(key));
        if (openingKeyHeld && !isCommanderKeyDown()) {
            openingKeyHeld = false;
        }

        if (client == null || client.getWindow() == null || commanderKeyMapping == null) {
            HANDLED_WHILE_DOWN.clear();
            return;
        }
        if (!isCommanderEnabled() || DetailKeybindCapture.blocksModHotkeys()) {
            ModHotkeyGate.discard(commanderKeyMapping);
            return;
        }
        if (client.gui.screen() != null || client.gui.overlay() != null) {
            ModHotkeyGate.discard(commanderKeyMapping);
            return;
        }
        boolean triggered = false;
        while (commanderKeyMapping.consumeClick()) {
            triggered = true;
        }
        if (!triggered) {
            return;
        }
        if (client.player == null || client.level == null || isTextFieldFocused(client)) {
            return;
        }
        openingKeyHeld = true;
        open(null);
    }

    private static boolean isCommanderKeyDown() {
        if (commanderKeyMapping == null || commanderKeyMapping.isUnbound()) {
            return false;
        }
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(commanderKeyMapping);
        return key.getType() == InputConstants.Type.KEYBOARD && InputConstants.isKeyDown(key.getValue());
    }

    static boolean isEligibleScreen(Screen screen) {
        if (screen == null) {
            return true;
        }
        if (screen instanceof UiCommander || screen instanceof DevToolsScreen || screen instanceof ChatScreen) {
            return false;
        }
        if (screen instanceof AbstractContainerScreen<?> || screen instanceof InventoryScreen) {
            return true;
        }
        return screen.getClass().getPackageName().startsWith("net.felix.");
    }

    static boolean isTextFieldFocused(Minecraft client) {
        if (client == null) {
            return true;
        }
        Screen screen = client.gui.screen();
        if (screen instanceof ChatScreen || screen instanceof UiCommander || screen instanceof DevToolsScreen) {
            return true;
        }
        if (SearchFieldState.isTextFieldFocusedPublic(client)) {
            return true;
        }
        // The filter menu has text fields of its own that are no vanilla widgets.
        if (net.felix.utilities.Overall.itemviewer.ui.FilterOverlayControls.isOverlayOpen()) {
            return true;
        }
        if (SearchBarUtility.isSearchBarFocused() || SearchBarUtility.isHelpScreenOpen()) {
            return true;
        }
        if (ClipboardDraggableOverlay.isQuantityTextFieldFocused()) {
            return true;
        }
        if (MkLevelState.mkLevelSearchFocused) {
            return true;
        }
        if (screen != null) {
            GuiEventListener focused = screen.getFocused();
            while (focused instanceof ContainerEventHandler container) {
                focused = container.getFocused();
            }
            if (focused instanceof EditBox editBox && editBox.isFocused()) {
                return true;
            }
            if (focused instanceof UiSlider slider && slider.isEditing()) {
                return true;
            }
        }
        return false;
    }

    /** Records a used entry in a recent-history list (deduplicated, newest first, capped at {@code maxSize}). */
    public static List<RecentKey> recordRecent(List<RecentKey> history, RecentKey key, int maxSize) {
        List<RecentKey> next = history == null ? new ArrayList<>() : new ArrayList<>(history);
        if (key == null || maxSize <= 0) {
            return Collections.unmodifiableList(next);
        }
        next.remove(key);
        next.add(0, key);
        if (next.size() > maxSize) {
            next = new ArrayList<>(next.subList(0, maxSize));
        }
        return Collections.unmodifiableList(next);
    }

    /**
     * Resolves empty-search results: up to {@code maxRecent} live entries matching {@code recent}
     * (newest first), otherwise a short list of top-level menus ({@link UiSearchSources#PATH_MENU}).
     */
    public static List<UiSearchIndex.Entry> selectEmptySearchEntries(
            List<RecentKey> recent, List<UiSearchIndex.Entry> allEntries, int maxRecent) {
        if (allEntries == null || allEntries.isEmpty()) {
            return List.of();
        }
        if (recent != null && !recent.isEmpty() && maxRecent > 0) {
            List<UiSearchIndex.Entry> resolved = new ArrayList<>();
            for (RecentKey key : recent) {
                UiSearchIndex.Entry match = findMatchingEntry(key, allEntries);
                if (match != null && !resolved.contains(match)) {
                    resolved.add(match);
                    if (resolved.size() >= maxRecent) {
                        break;
                    }
                }
            }
            if (!resolved.isEmpty()) {
                return Collections.unmodifiableList(resolved);
            }
        }
        List<UiSearchIndex.Entry> menus = new ArrayList<>();
        for (UiSearchIndex.Entry entry : allEntries) {
            if (entry != null
                    && entry.sourceType() == UiSearchIndex.SourceType.MENU
                    && UiSearchSources.PATH_MENU.equals(entry.path())) {
                menus.add(entry);
            }
        }
        return Collections.unmodifiableList(menus);
    }

    private static UiSearchIndex.Entry findMatchingEntry(RecentKey key, List<UiSearchIndex.Entry> allEntries) {
        if (key == null) {
            return null;
        }
        for (UiSearchIndex.Entry entry : allEntries) {
            if (entry != null
                    && entry.sourceType() == key.sourceType()
                    && Objects.equals(entry.title(), key.title())
                    && Objects.equals(entry.path(), key.path())) {
                return entry;
            }
        }
        for (UiSearchIndex.Entry entry : allEntries) {
            if (entry != null
                    && entry.sourceType() == key.sourceType()
                    && Objects.equals(entry.title(), key.title())) {
                return entry;
            }
        }
        return null;
    }

    /** Moves selection index by {@code delta} across {@code count} items with wrap-around. */
    public static int moveSelection(int currentIndex, int delta, int count) {
        if (count <= 0) {
            return -1;
        }
        if (currentIndex < 0 || currentIndex >= count) {
            return delta >= 0 ? 0 : count - 1;
        }
        return Math.floorMod(currentIndex + delta, count);
    }

    /** Computes the scroll offset required to keep {@code selectedIndex} inside the viewport. */
    public static int scrollForSelection(int selectedIndex, int currentScroll, int rowHeight,
                                         int viewHeight, int totalCount) {
        int contentHeight = Math.max(0, totalCount * rowHeight);
        int clamped = UiScrollArea.clampScroll(currentScroll, contentHeight, viewHeight);
        if (selectedIndex < 0 || selectedIndex >= totalCount || rowHeight <= 0 || viewHeight <= 0) {
            return clamped;
        }
        int rowTop = selectedIndex * rowHeight;
        int rowBottom = rowTop + rowHeight;
        if (rowTop < clamped) {
            return rowTop;
        }
        if (rowBottom > clamped + viewHeight) {
            return UiScrollArea.clampScroll(rowBottom - viewHeight, contentHeight, viewHeight);
        }
        return clamped;
    }

    private static void pushSessionRecent(RecentKey key) {
        List<RecentKey> updated = recordRecent(SESSION_RECENT, key, MAX_RECENT);
        SESSION_RECENT.clear();
        SESSION_RECENT.addAll(updated);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        if (previousScreen != null && (previousScreen.width != this.width || previousScreen.height != this.height)) {
            previousScreen.resize(this.width, this.height);
        }

        if (searchField == null) {
            searchField = new UiSearchField(this.font, 0, 0, 100, SEARCH_HEIGHT, Component.literal("Commander Suche"));
            searchField.setPlaceholder("Befehl, Option, Menü oder Taste suchen...");
            searchField.setValue(searchQuery);
            searchField.setResponder(value -> {
                String next = value == null ? "" : value;
                if (!next.equals(searchQuery)) {
                    searchQuery = next;
                    scrollArea.setScrollOffset(0);
                    rebuildDisplayedItems();
                }
            });
        }
        addRenderableWidget(searchField);
        layoutWidgets();
        setInitialFocus(searchField);
        searchField.setFocused(true);
    }

    private void rebuildDisplayedItems() {
        displayedItems.clear();
        List<UiSearchIndex.Entry> entries;
        if (searchQuery == null || searchQuery.isBlank()) {
            entries = selectEmptySearchEntries(SESSION_RECENT, searchIndex.entries(), MAX_RECENT);
        } else {
            entries = searchIndex.searchEntries(searchQuery);
        }
        for (UiSearchIndex.Entry entry : entries) {
            displayedItems.add(new PaletteItem(entry, entryMeta.get(entry), toggleWidgets.get(entry)));
        }
        selectedIndex = displayedItems.isEmpty() ? -1 : 0;
        syncScrollMetrics();
    }

    private void layoutWidgets() {
        if (searchField == null) {
            return;
        }
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        searchField.setX(px + UiTheme.PADDING);
        searchField.setY(py + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING);
        searchField.setWidth(Math.max(1, pw - UiTheme.PADDING * 2));
        searchField.setHeight(SEARCH_HEIGHT);
        syncScrollMetrics();
    }

    private void syncScrollMetrics() {
        scrollArea.setViewHeight(listViewportHeight());
        scrollArea.setContentHeight(displayedItems.size() * ROW_HEIGHT);
        scrollArea.setScrollOffset(scrollForSelection(
                selectedIndex, scrollArea.getScrollOffset(), ROW_HEIGHT, listViewportHeight(), displayedItems.size()));
    }

    private int panelWidth() {
        return UiPanel.fitSize(PREFERRED_WIDTH, this.width);
    }

    private int visibleRowCount() {
        return Math.max(1, Math.min(MAX_VISIBLE_ROWS, displayedItems.size()));
    }

    private int listViewportHeight() {
        int maxAllowed = Math.max(ROW_HEIGHT, this.height - 16 - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2 - SEARCH_HEIGHT - UiTheme.GAP);
        return Math.min(maxAllowed, visibleRowCount() * ROW_HEIGHT);
    }

    private int panelHeight() {
        int desired = UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + SEARCH_HEIGHT + UiTheme.GAP + listViewportHeight() + UiTheme.PADDING;
        return Math.min(desired, Math.max(0, this.height - 16));
    }

    private int panelX() {
        return UiPanel.centeredOrigin(this.width, panelWidth());
    }

    private int panelY() {
        int ph = panelHeight();
        int maxPanelY = Math.max(8, this.height - ph - 8);
        int upperThirdY = Math.max(8, this.height / 6);
        return Math.min(upperThirdY, maxPanelY);
    }

    private int listX() {
        return panelX() + UiTheme.PADDING;
    }

    private int listTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + SEARCH_HEIGHT + UiTheme.GAP;
    }

    private int listWidth() {
        return Math.max(1, panelWidth() - UiTheme.PADDING * 2);
    }

    private int rowContentWidth() {
        int track = scrollArea.isScrollable() ? UiScrollArea.scrollbarWidth() + UiTheme.GAP : 0;
        return Math.max(1, listWidth() - track);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        // Drawn manually in extractRenderState so previousScreen never reacts to mouse or draws tooltips.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (previousScreen != null) {
            previousScreen.extractBackground(context, -10000, -10000, delta);
            context.nextStratum();
            previousScreen.extractRenderState(context, -10000, -10000, delta);
            context.nextStratum();
        }
        layoutWidgets();

        UiPanel.drawBackdrop(context, this.width, this.height);
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();
        UiPanel.drawPanel(context, this.font, "Commander", px, py, pw, ph, mouseX, mouseY);

        super.extractRenderState(context, mouseX, mouseY, delta);

        int lx = listX();
        int top = listTop();
        int viewH = listViewportHeight();
        int rowW = rowContentWidth();
        int scroll = scrollArea.getScrollOffset();

        if (displayedItems.isEmpty()) {
            String msg = "Keine passenden Einträge gefunden.";
            context.text(this.font, trim(this.font, msg, Math.max(0, rowW - 8)),
                    lx + 4, top + (ROW_HEIGHT - this.font.lineHeight) / 2, UiTheme.TEXT_MUTED, false);
            return;
        }

        String hoveredTooltip = null;
        context.enableScissor(lx, top, lx + rowW, top + viewH);
        for (int i = 0; i < displayedItems.size(); i++) {
            int rowY = top + i * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= top || rowY >= top + viewH) {
                continue;
            }
            PaletteItem item = displayedItems.get(i);
            boolean selected = i == selectedIndex;
            boolean hovered = inside(mouseX, mouseY, lx, rowY, rowW, ROW_HEIGHT)
                    && scrollArea.isMouseInViewport(mouseX, mouseY, lx, top, rowW, viewH);

            if (selected) {
                context.fill(lx, rowY, lx + rowW, rowY + ROW_HEIGHT, UiTheme.SURFACE);
                context.fill(lx, rowY + 2, lx + 2, rowY + ROW_HEIGHT - 2, UiTheme.ACCENT);
            } else if (hovered) {
                context.fill(lx, rowY, lx + rowW, rowY + ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }

            int rightLimitX;
            if (item.hasToggle()) {
                boolean available = item.meta().toggleAvailable() == null || item.meta().toggleAvailable().getAsBoolean();
                boolean current = item.meta().toggleGetter().getAsBoolean();
                UiToggle toggle = item.toggleWidget();
                toggle.setValue(current, false);
                toggle.active = available;
                toggle.visible = true;
                toggle.setFocused(false);
                int toggleAreaW = Math.max(UiToggle.TRACK_WIDTH + 4, rowW - 4);
                toggle.setX(lx);
                toggle.setY(rowY);
                toggle.setWidth(toggleAreaW);
                toggle.setHeight(ROW_HEIGHT);
                toggle.extractRenderState(context, mouseX, mouseY, delta);
                rightLimitX = UiToggle.trackX(lx, toggleAreaW) - 6;
            } else {
                int chevronX = lx + rowW - 8;
                int chevronY = rowY + (ROW_HEIGHT - 5) / 2;
                drawRightChevron(context, chevronX, chevronY, (selected || hovered) ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT);

                String badge = UiSearchSources.rightLabel(item.entry());
                String shownBadge = trim(this.font, badge, Math.max(20, rowW / 3));
                int badgeW = this.font.width(shownBadge);
                int badgeX = chevronX - 5 - badgeW;
                int badgeY = rowY + (ROW_HEIGHT - this.font.lineHeight) / 2;
                if (!shownBadge.isEmpty()) {
                    context.text(this.font, shownBadge, badgeX, badgeY, UiTheme.TEXT_MUTED, false);
                }
                rightLimitX = shownBadge.isEmpty() ? chevronX - 5 : badgeX - 6;
            }

            UiSearchIndex.Entry entry = item.entry();
            int titleX = lx + 6;
            int maxTitleW = Math.max(0, rightLimitX - titleX);
            String fullTitle = entry.title();
            boolean trimmed = this.font.width(fullTitle) > maxTitleW;
            String shownTitle = trim(this.font, fullTitle, maxTitleW);
            int textY = rowY + (ROW_HEIGHT - this.font.lineHeight) / 2;
            int textColor = item.hasToggle() && !item.toggleWidget().active ? UiTheme.TEXT_MUTED : UiTheme.TEXT;
            context.text(this.font, shownTitle, titleX, textY, textColor, false);

            if (showPathSuffix(entry) && !entry.path().isBlank()) {
                int pathX = titleX + this.font.width(shownTitle);
                int remaining = rightLimitX - pathX;
                if (remaining > 20) {
                    String suffix = trim(this.font, " · " + entry.path(), remaining);
                    if (!suffix.isEmpty()) {
                        context.text(this.font, suffix, pathX, textY, UiTheme.TEXT_MUTED, false);
                    }
                }
            }

            if (hovered && trimmed && !fullTitle.isBlank()) {
                hoveredTooltip = fullTitle;
            }
        }
        context.disableScissor();

        if (scrollArea.isScrollable()) {
            int trackX = lx + listWidth() - UiScrollArea.scrollbarWidth();
            scrollArea.drawScrollbar(context, trackX, top, viewH);
        }

        if (hoveredTooltip != null) {
            int maxTipW = Math.min(240, Math.max(120, this.width - 24));
            context.setTooltipForNextFrame(this.font, this.font.split(Component.literal(hoveredTooltip), maxTipW), mouseX, mouseY);
        }
    }

    private static boolean showPathSuffix(UiSearchIndex.Entry entry) {
        return entry.sourceType() == UiSearchIndex.SourceType.CONFIG_OPTION
                || (entry.sourceType() == UiSearchIndex.SourceType.F6_WIDGET
                && !UiSearchSources.PATH_F6.equals(entry.path()))
                || (entry.sourceType() == UiSearchIndex.SourceType.MENU
                && UiSearchSources.PATH_NPC_ALERTS.equals(entry.path()));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int legacyBtn = KeyBindingUtility.legacyMouseButton(event.button());

        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();

        if (!inside(mouseX, mouseY, px, py, pw, ph)) {
            if (legacyBtn == 0) {
                onClose();
            }
            return true;
        }
        if (legacyBtn == 0 && UiPanel.isCloseHovered(px, py, pw, mouseX, mouseY)) {
            onClose();
            return true;
        }

        if (scrollArea.isScrollable()) {
            int trackX = listX() + listWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, legacyBtn, trackX, listTop(), listViewportHeight())) {
                return true;
            }
        }

        if (searchField != null && searchField.isMouseOver(mouseX, mouseY)) {
            return super.mouseClicked(event, doubled);
        }

        int lx = listX();
        int top = listTop();
        int rowW = rowContentWidth();
        int viewH = listViewportHeight();
        if (legacyBtn == 0 && scrollArea.isMouseInViewport(mouseX, mouseY, lx, top, rowW, viewH)) {
            int pos = (int) Math.floor((mouseY - top + scrollArea.getScrollOffset()) / ROW_HEIGHT);
            if (pos >= 0 && pos < displayedItems.size()) {
                selectedIndex = pos;
                PaletteItem item = displayedItems.get(pos);
                int rowY = top + pos * ROW_HEIGHT - scrollArea.getScrollOffset();
                if (item.hasToggle()) {
                    int toggleAreaW = Math.max(UiToggle.TRACK_WIDTH + 4, rowW - 4);
                    if (UiToggle.isTrackHit(mouseX, mouseY, lx, rowY, toggleAreaW, ROW_HEIGHT)) {
                        toggleItem(item);
                        return true;
                    }
                }
                openItem(item);
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        int legacyBtn = KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseDragged(event.x(), event.y(), legacyBtn, listTop(), listViewportHeight())) {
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
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, listX(), listTop(), listWidth(), listViewportHeight())) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (keyCode == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (keyCode == InputConstants.KEY_DOWN) {
            selectedIndex = moveSelection(selectedIndex, 1, displayedItems.size());
            scrollArea.setScrollOffset(scrollForSelection(
                    selectedIndex, scrollArea.getScrollOffset(), ROW_HEIGHT, listViewportHeight(), displayedItems.size()));
            return true;
        }
        if (keyCode == InputConstants.KEY_UP) {
            selectedIndex = moveSelection(selectedIndex, -1, displayedItems.size());
            scrollArea.setScrollOffset(scrollForSelection(
                    selectedIndex, scrollArea.getScrollOffset(), ROW_HEIGHT, listViewportHeight(), displayedItems.size()));
            return true;
        }
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            if (selectedIndex >= 0 && selectedIndex < displayedItems.size()) {
                PaletteItem item = displayedItems.get(selectedIndex);
                if (item.hasToggle()) {
                    toggleItem(item);
                } else {
                    openItem(item);
                }
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return openingKeyHeld || super.charTyped(event);
    }

    @Override
    public void onClose() {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (client != null) {
            client.gui.setScreen(previousScreen);
        }
    }

    private void toggleItem(PaletteItem item) {
        if (item == null || !item.hasToggle()) {
            return;
        }
        if (item.meta().toggleAvailable() != null && !item.meta().toggleAvailable().getAsBoolean()) {
            return;
        }
        captureConfigStateIfNeeded();
        item.meta().toggleAction().run();
        item.toggleWidget().setValue(item.meta().toggleGetter().getAsBoolean(), false);
        pushSessionRecent(item.recentKey());
    }

    private void openItem(PaletteItem item) {
        if (item == null || item.entry() == null) {
            return;
        }
        pushSessionRecent(item.recentKey());
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (client == null) {
            return;
        }
        Runnable openAction = item.entry().open();
        if (previousScreen instanceof UiConfigScreen uiConfig) {
            UiSearchIndex.SourceType type = item.entry().sourceType();
            if (item.dropsParent() && uiConfig.hasPendingChanges()) {
                uiConfig.requestExternalNavigation(openAction);
                client.gui.setScreen(uiConfig);
                return;
            }
            if (type == UiSearchIndex.SourceType.CONFIG_OPTION || type == UiSearchIndex.SourceType.KEYBIND) {
                if (openAction != null) {
                    openAction.run();
                }
                return;
            }
            uiConfig.prepareForExternalNavigation();
        }
        client.gui.setScreen(previousScreen);
        if (openAction != null) {
            openAction.run();
        }
    }

    private void captureConfigStateIfNeeded() {
        if (!configEditedCaptured && previousScreen instanceof UiConfigScreen uiConfig) {
            configEditedCaptured = true;
            uiConfig.captureEditedBeforeLeavingIfUnset();
        }
    }

    private static void drawRightChevron(GuiGraphicsExtractor context, int x, int y, int color) {
        context.fill(x + 1, y, x + 2, y + 5, color);
        context.fill(x + 2, y + 1, x + 3, y + 4, color);
        context.fill(x + 3, y + 2, x + 4, y + 3, color);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static String trim(Font font, String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisW = font.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return font.plainSubstrByWidth(value, maxWidth);
        }
        return font.plainSubstrByWidth(value, maxWidth - ellipsisW) + ellipsis;
    }
}
