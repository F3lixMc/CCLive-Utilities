package net.felix.Community.chat.buildshare;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.felix.CCLiveUtilities;
import net.felix.Community.chat.ChatTooltipLine;
import net.felix.Community.chat.share.ShareKitImportHelper;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.tooltip.ItemTooltipBuilder;
import net.felix.utilities.Overall.itemviewer.ui.ItemStackCache;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Town.equipment.EquipmentDisplayUtility;
import net.felix.utilities.Town.kits.data.BuildSlotMapping;
import net.felix.utilities.Town.kits.data.BuildSlotMapping.EquipmentCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Lokale Build-Share-Vorschau mit equipmentinventory_open_both.png.
 * Nur Anschauen/Hovern — keine Inventaraktionen.
 * Slot 0 im Kartenraster = Toggle für Prozent-/Flat-Overlays (links/rechts).
 */
public class BuildShareViewScreen extends Screen {

    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        CCLiveUtilities.MOD_ID, "textures/gui/equipmentinventory_open_both.png");
    private static final int TEX_SIZE = 256;
    private static final int PANEL_PREFERRED_WIDTH =
        TEX_SIZE + UiTheme.PADDING * 2 + UiScrollArea.scrollbarWidth() + UiTheme.GAP;
    private static final int PANEL_PREFERRED_HEIGHT =
        UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING * 2 + TEX_SIZE;

    /** Oberes Doppelkisten-Raster: Itemfläche Slot 0 relativ zum PNG. */
    private static final int EQUIP_ORIGIN_X = 48;
    private static final int EQUIP_ORIGIN_Y = 52;
    private static final int SLOT_STRIDE = 18;
    private static final int ITEM_SIZE = 16;

    /**
     * Unteres Kartenraster: Ursprung Spielerinventar-Slot 0 (PNG gemessen).
     * Layout (· = leer, Zahl = Kartenplatz 1–20):
     *  ·  1  2  3  4  5  6  7  ·
     *  ·  8  9 10 11 12 13 14  ·
     *  · 15 16 17  · 18 19 20  ·
     * Stats-Toggle: linke · der 3. Zeile (Slot 18), zusätzlich −2px X.
     * Save-Kit: rechte · der 3. Zeile (Slot 26), zusätzlich +2px X.
     */
    private static final int CARD_ORIGIN_X = 48;
    private static final int CARD_ORIGIN_Y = 173;
    private static final int STATS_TOGGLE_SLOT = 18;
    private static final int STATS_TOGGLE_X_NUDGE = -2;
    private static final int SAVE_KIT_SLOT = 26;
    private static final int SAVE_KIT_X_NUDGE = 2;
    private static final int[] CARD_TARGET_SLOTS = {
        1, 2, 3, 4, 5, 6, 7,
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 23, 24, 25
    };

    private static volatile BuildShareViewScreen activeInstance;

    private final BuildShareManager.BuildSnapshot snapshot;
    private final Screen previousScreen;
    private final boolean kitPreviewMode;
    private final Map<Integer, ItemData> equipmentSlots = new HashMap<>();
    private final Map<Integer, ItemData> cardSlots = new HashMap<>();
    private final UiScrollArea scrollArea = new UiScrollArea();

    private int leftPos;
    private int topPos;
    private ItemData hoveredItem;
    private boolean statsToggleHovered;
    private boolean saveKitHovered;
    /** Nach erfolgreichem Speichern kurz grünes Feedback-Highlight. */
    private long saveKitFlashUntilMs;
    /** Standard: Overlays aus; Button toggelt links/rechts. */
    private boolean showStatOverlays;
    private EquipmentDisplayUtility.AggregatedStats cachedStats;
    private int leftScrollOffset;
    private int rightScrollOffset;
    /** Erst nach Loslassen des Öffnen-Klicks: sonst schließt der gleiche Klick sofort wieder. */
    private boolean acceptOutsideClose;
    private final long openedAtMs = System.currentTimeMillis();

    public static boolean isActive() {
        return activeInstance != null;
    }

    public static BuildShareViewScreen getActive() {
        return activeInstance;
    }

    public BuildShareViewScreen(BuildShareManager.BuildSnapshot snapshot, Screen previousScreen) {
        this(snapshot, previousScreen, false);
    }

    public BuildShareViewScreen(BuildShareManager.BuildSnapshot snapshot, Screen previousScreen, boolean kitPreviewMode) {
        super(Component.literal(
            snapshot != null && snapshot.kitName != null && !snapshot.kitName.isEmpty()
                ? snapshot.kitName
                : "Build"));
        this.snapshot = snapshot;
        this.previousScreen = previousScreen;
        this.kitPreviewMode = kitPreviewMode;
        activeInstance = this;
        BuildShareManager.clearLastHoveredShareId();
        loadItems();
        cachedStats = computeStatsFromFakeItems();
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getWindow() != null) {
            this.width = client.getWindow().getGuiScaledWidth();
            this.height = client.getWindow().getGuiScaledHeight();
            recomputeLayout();
        }
    }

    private void loadItems() {
        if (snapshot == null) {
            return;
        }
        BuildShareManager.normalizeSnapshot(snapshot);
        if (snapshot.equipment != null) {
            placeCategory("armor", EquipmentCategory.ARMOR);
            placeCategory("weapons", EquipmentCategory.WEAPONS);
            placeCategory("tools", EquipmentCategory.TOOLS);
            placeCategory("modules", EquipmentCategory.MODULES);
            placeLockedModules();
        }
        if (snapshot.powerCrystalNames != null && !snapshot.powerCrystalNames.isEmpty()
                && snapshot.powerCrystalOverview != null) {
            equipmentSlots.put(
                BuildSlotMapping.POWER_CRYSTAL_OVERVIEW_SLOT,
                snapshot.powerCrystalOverview);
        }
        placeCardsCompact();
    }

    private void placeCategory(String key, EquipmentCategory category) {
        BuildShareManager.CategoryBucket bucket = snapshot.equipment.get(key);
        if (bucket == null || bucket.items == null) {
            return;
        }
        int[] mapped = category.getSlots();
        for (int i = 0; i < bucket.items.size(); i++) {
            ItemData item = bucket.items.get(i);
            if (item == null) {
                continue;
            }
            int slot;
            if (bucket.slotIndices != null && i < bucket.slotIndices.size()
                    && bucket.slotIndices.get(i) != null) {
                slot = bucket.slotIndices.get(i);
            } else if (i < mapped.length) {
                slot = mapped[i];
            } else {
                continue;
            }
            equipmentSlots.put(slot, item);
        }
    }

    private void placeLockedModules() {
        BuildShareManager.CategoryBucket bucket = snapshot.equipment.get("modules");
        if (bucket == null || bucket.lockedItems == null || bucket.lockedSlotIndices == null) {
            return;
        }
        for (int i = 0; i < bucket.lockedItems.size() && i < bucket.lockedSlotIndices.size(); i++) {
            ItemData item = bucket.lockedItems.get(i);
            Integer slot = bucket.lockedSlotIndices.get(i);
            if (item != null && slot != null) {
                equipmentSlots.put(slot, item);
            }
        }
    }

    /** Nur belegte Karten, kompakt auf die 20 Zielplätze (Reihenfolge 1–20). */
    private void placeCardsCompact() {
        if (snapshot.cards == null || snapshot.cards.items == null) {
            return;
        }
        int placed = 0;
        for (ItemData item : snapshot.cards.items) {
            if (item == null || placed >= CARD_TARGET_SLOTS.length) {
                continue;
            }
            cardSlots.put(CARD_TARGET_SLOTS[placed], item);
            placed++;
        }
    }

    /**
     * Wie EquipmentDisplayUtility: Stats aus Ausrüstungs-Slots (ohne Module),
     * Tooltip-Zeilen aus Share-Snapshot ({@code chatTooltip}).
     */
    private EquipmentDisplayUtility.AggregatedStats computeStatsFromFakeItems() {
        EquipmentDisplayUtility.AggregatedStats out = new EquipmentDisplayUtility.AggregatedStats();
        Set<Integer> statSlots = new HashSet<>();
        for (int s : BuildSlotMapping.getEquipmentStatSlots()) {
            statSlots.add(s);
        }
        for (Map.Entry<Integer, ItemData> entry : equipmentSlots.entrySet()) {
            if (entry.getKey() == null || !statSlots.contains(entry.getKey())) {
                continue;
            }
            ItemData item = entry.getValue();
            if (item == null) {
                continue;
            }
            List<Component> lines = new ArrayList<>();
            if (item.chatTooltip != null && !item.chatTooltip.isEmpty()) {
                for (ChatTooltipLine tip : ChatTooltipLine.filterShareDisplayTooltipLines(item.chatTooltip)) {
                    if (tip != null) {
                        lines.add(tip.toComponent());
                    }
                }
            } else if (item.name != null) {
                lines.add(Component.literal(item.name));
            }
            EquipmentDisplayUtility.accumulateTooltipLines(out, lines);
        }
        return out;
    }

    @Override
    protected void init() {
        super.init();
        recomputeLayout();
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

    private int viewX() {
        return panelX() + UiTheme.PADDING;
    }

    private int viewY() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int viewWidth() {
        int full = Math.max(1, panelWidth() - UiTheme.PADDING * 2);
        return scrollArea.isScrollable()
            ? Math.max(1, full - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : full;
    }

    private int viewHeight() {
        return Math.max(1, panelHeight() - UiPanel.TITLE_BAR_HEIGHT - UiTheme.PADDING * 2);
    }

    private void recomputeLayout() {
        scrollArea.setViewHeight(viewHeight());
        scrollArea.setContentHeight(TEX_SIZE);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());
        int vw = viewWidth();
        leftPos = viewX() + Math.max(0, (vw - TEX_SIZE) / 2);
        topPos = viewY() - scrollArea.getScrollOffset();
    }

    private int slotScreenX(int texX) {
        return leftPos + texX;
    }

    private int slotScreenY(int texY) {
        return topPos + texY;
    }

    private int equipTexX(int containerSlot) {
        return EQUIP_ORIGIN_X + (containerSlot % 9) * SLOT_STRIDE;
    }

    private int equipTexY(int containerSlot) {
        return EQUIP_ORIGIN_Y + (containerSlot / 9) * SLOT_STRIDE;
    }

    private int cardTexX(int playerInvSlot) {
        return CARD_ORIGIN_X + (playerInvSlot % 9) * SLOT_STRIDE;
    }

    private int cardTexY(int playerInvSlot) {
        return CARD_ORIGIN_Y + (playerInvSlot / 9) * SLOT_STRIDE;
    }

    private int statsButtonX() {
        return slotScreenX(cardTexX(STATS_TOGGLE_SLOT)) + STATS_TOGGLE_X_NUDGE;
    }

    private int statsButtonY() {
        return slotScreenY(cardTexY(STATS_TOGGLE_SLOT));
    }

    private boolean isOverStatsToggle(double mouseX, double mouseY) {
        if (!isInsideViewport(mouseX, mouseY)) {
            return false;
        }
        int x = statsButtonX();
        int y = statsButtonY();
        return mouseX >= x && mouseX < x + ITEM_SIZE && mouseY >= y && mouseY < y + ITEM_SIZE;
    }

    private int saveKitButtonX() {
        return slotScreenX(cardTexX(SAVE_KIT_SLOT)) + SAVE_KIT_X_NUDGE;
    }

    private int saveKitButtonY() {
        return slotScreenY(cardTexY(SAVE_KIT_SLOT));
    }

    private boolean isOverSaveKit(double mouseX, double mouseY) {
        if (!isInsideViewport(mouseX, mouseY)) {
            return false;
        }
        int x = saveKitButtonX();
        int y = saveKitButtonY();
        return mouseX >= x && mouseX < x + ITEM_SIZE && mouseY >= y && mouseY < y + ITEM_SIZE;
    }

    private boolean isInsideViewport(double mouseX, double mouseY) {
        return scrollArea.isMouseInViewport(mouseX, mouseY, viewX(), viewY(), viewWidth(), viewHeight());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        recomputeLayout();
        hoveredItem = null;
        statsToggleHovered = isOverStatsToggle(mouseX, mouseY);
        saveKitHovered = !kitPreviewMode && isOverSaveKit(mouseX, mouseY);

        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        int vx = viewX();
        int vy = viewY();
        int vw = viewWidth();
        int vh = viewHeight();
        context.enableScissor(vx, vy, vx + vw, vy + vh);

        try {
            context.blit(RenderPipelines.GUI_TEXTURED, TEXTURE,
                leftPos, topPos, 0.0f, 0.0f, TEX_SIZE, TEX_SIZE, TEX_SIZE, TEX_SIZE);
        } catch (Exception e) {
            context.fill(leftPos, topPos, leftPos + TEX_SIZE, topPos + TEX_SIZE, UiTheme.SURFACE);
        }

        // Stats-Toggle-Slot: Hover-Highlight (Icon steckt in der PNG)
        int btnX = statsButtonX();
        int btnY = statsButtonY() + 2; // Highlight 2px tiefer als Slot-Origin
        if (statsToggleHovered) {
            context.fill(btnX, btnY, btnX + ITEM_SIZE, btnY + ITEM_SIZE, 0x80FFFFFF);
        }
        if (showStatOverlays) {
            context.fill(btnX, btnY, btnX + ITEM_SIZE, btnY + ITEM_SIZE, 0x4022AAFF);
        }

        if (!kitPreviewMode) {
            int saveX = saveKitButtonX();
            int saveY = saveKitButtonY() + 2;
            if (System.currentTimeMillis() < saveKitFlashUntilMs) {
                context.fill(saveX, saveY, saveX + ITEM_SIZE, saveY + ITEM_SIZE, 0x8022AA55);
            } else if (saveKitHovered) {
                context.fill(saveX, saveY, saveX + ITEM_SIZE, saveY + ITEM_SIZE, 0x80FFFFFF);
            }
        }

        boolean pointerInView = isInsideViewport(mouseX, mouseY);
        for (Map.Entry<Integer, ItemData> entry : equipmentSlots.entrySet()) {
            int slot = entry.getKey();
            int x = slotScreenX(equipTexX(slot));
            int y = slotScreenY(equipTexY(slot));
            renderSlotItem(context, entry.getValue(), x, y, mouseX, mouseY, pointerInView);
        }

        for (Map.Entry<Integer, ItemData> entry : cardSlots.entrySet()) {
            int slot = entry.getKey();
            int x = slotScreenX(cardTexX(slot));
            int y = slotScreenY(cardTexY(slot));
            renderSlotItem(context, entry.getValue(), x, y, mouseX, mouseY, pointerInView);
        }

        context.disableScissor();

        int trackX = panelX() + panelWidth() - UiTheme.PADDING - UiScrollArea.scrollbarWidth();
        scrollArea.drawScrollbar(context, trackX, vy, vh);

        if (showStatOverlays && cachedStats != null) {
            EquipmentDisplayUtility.renderOverlaysAt(
                context,
                panelX(), panelY(), panelWidth(), panelHeight(),
                cachedStats.percentageStats,
                cachedStats.absoluteStats,
                cachedStats.totalArmor,
                true,
                leftScrollOffset,
                rightScrollOffset,
                true);
        }

        if (hoveredItem != null) {
            renderShareTooltip(context, hoveredItem, mouseX, mouseY);
        } else if (saveKitHovered) {
            context.setComponentTooltipForNextFrame(this.font, List.of(
                Component.literal("Als eigenes Kit speichern")
            ), mouseX, mouseY);
        } else if (statsToggleHovered) {
            context.setComponentTooltipForNextFrame(this.font, List.of(
                Component.literal(showStatOverlays
                    ? "Stats-Ansicht ausblenden"
                    : "Stats-Ansicht einblenden (Prozent / Flat)")
            ), mouseX, mouseY);
        }

        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    private void renderSlotItem(
            GuiGraphicsExtractor context, ItemData item, int x, int y, int mouseX, int mouseY, boolean pointerInView) {
        if (item == null) {
            return;
        }
        ItemStack stack = ItemStackCache.createDisplayStack(item);
        if (stack != null && !stack.isEmpty()) {
            context.item(stack, x, y, 0);
        }
        if (pointerInView && mouseX >= x && mouseX < x + ITEM_SIZE && mouseY >= y && mouseY < y + ITEM_SIZE) {
            context.fill(x, y, x + ITEM_SIZE, y + ITEM_SIZE, 0x80FFFFFF);
            hoveredItem = item;
        }
    }

    private void renderShareTooltip(GuiGraphicsExtractor context, ItemData item, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (item.chatTooltip != null && !item.chatTooltip.isEmpty()) {
            for (ChatTooltipLine line : ChatTooltipLine.filterShareDisplayTooltipLines(item.chatTooltip)) {
                if (line == null) {
                    continue;
                }
                String plain = line.plainText();
                if (plain.isEmpty()) {
                    lines.add(Component.literal(" "));
                } else {
                    lines.add(line.toComponent());
                }
            }
        } else {
            lines.addAll(ItemTooltipBuilder.buildTooltipLinesForItem(item, false));
        }
        if (!lines.isEmpty()) {
            context.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        }
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        int px = panelX();
        int py = panelY();
        return mouseX >= px && mouseX < px + panelWidth()
            && mouseY >= py && mouseY < py + panelHeight();
    }

    /** Scroll auf Prozent-/Flat-Overlays (wenn eingeblendet). */
    public boolean handleStatOverlayScroll(double mouseX, double mouseY, double vertical) {
        if (!showStatOverlays || cachedStats == null) {
            return false;
        }
        boolean[] hover = EquipmentDisplayUtility.computeOverlayHover(
            (int) mouseX, (int) mouseY,
            panelX(), panelY(), panelWidth(), panelHeight(),
            cachedStats.percentageStats, cachedStats.absoluteStats,
            true);
        int scrollAmount = (int) (vertical * 12);
        int baseVisible = 14;
        if (hover[0]) {
            leftScrollOffset -= scrollAmount;
            leftScrollOffset = Math.max(0, leftScrollOffset);
            int maxScroll = Math.max(0, cachedStats.percentageStats.size() - baseVisible) * 12;
            leftScrollOffset = Math.min(leftScrollOffset, maxScroll);
            return true;
        }
        if (hover[1]) {
            rightScrollOffset -= scrollAmount;
            rightScrollOffset = Math.max(0, rightScrollOffset);
            int maxScroll = Math.max(0, cachedStats.absoluteStats.size() - baseVisible) * 12;
            rightScrollOffset = Math.min(rightScrollOffset, maxScroll);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        recomputeLayout();
        // Öffnen-Klick aus dem Chat nicht als „außerhalb“ werten
        if (!acceptOutsideClose || System.currentTimeMillis() - openedAtMs < 250L) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0 && UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mx, my)) {
            onClose();
            return true;
        }
        if (button == 0) {
            int trackX = panelX() + panelWidth() - UiTheme.PADDING - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mx, my, button, trackX, viewY(), viewHeight())) {
                return true;
            }
        }
        if (!kitPreviewMode && button == 0 && isOverSaveKit(mx, my)) {
            ShareKitImportHelper.SaveResult result = ShareKitImportHelper.saveSnapshotAsCustomKit(snapshot);
            ShareKitImportHelper.sendFeedback(result);
            if (result != null && result.ok) {
                saveKitFlashUntilMs = System.currentTimeMillis() + 900L;
            }
            return true;
        }
        if (button == 0 && isOverStatsToggle(mx, my)) {
            showStatOverlays = !showStatOverlays;
            if (!showStatOverlays) {
                leftScrollOffset = 0;
                rightScrollOffset = 0;
            } else if (cachedStats == null) {
                cachedStats = computeStatsFromFakeItems();
            }
            return true;
        }
        if (!isInsidePanel(mx, my)) {
            onClose();
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        acceptOutsideClose = true;
        scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()));
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), viewY(), viewHeight())) {
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (handleStatOverlayScroll(mouseX, mouseY, vertical)) {
            return true;
        }
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, viewX(), viewY(),
                panelWidth() - UiTheme.PADDING * 2, viewHeight())) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        BuildShareManager.clearLastHoveredShareId();
        BuildShareManager.getInstance().invalidatePendingOpens();
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.gui.setScreen(previousScreen);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
