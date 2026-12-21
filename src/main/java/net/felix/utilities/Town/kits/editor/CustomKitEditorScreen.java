package net.felix.utilities.Town.kits.editor;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Collections;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.itemviewer.data.ItemCatalog;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu;
import net.felix.utilities.Overall.itemviewer.kit.KitEditorMode;
import net.felix.utilities.Overall.itemviewer.search.SearchFieldState;
import net.felix.utilities.Overall.itemviewer.tooltip.ItemTooltipBuilder;
import net.felix.utilities.Overall.itemviewer.ui.FilterOverlayControls;
import net.felix.utilities.Overall.itemviewer.ui.ViewerInputHandler;
import net.felix.utilities.Overall.itemviewer.ui.ViewerPosition;
import net.felix.utilities.Overall.itemviewer.ui.ViewerState;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Town.kits.data.BuildSlotMapping;
import net.felix.utilities.Town.kits.data.CustomKit;
import net.felix.utilities.Town.kits.data.CustomKitManager;
import net.felix.utilities.Town.kits.filter.KitFilterUtility;
import net.felix.utilities.Town.kits.ui.KitSelectionScreen;
import net.felix.utilities.Town.kits.ui.KitViewScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Editor zum Erstellen/Bearbeiten eines eigenen Kits.
 */
public class CustomKitEditorScreen extends Screen {

    private static final int SLOT_SIZE = 18;
    private static final int GRID_SPACING = SLOT_SIZE + 2;
    private static final int GRID_COLUMNS = 7;
    private static final int GRID_ROWS = 4; // 4 rows of equipment slots below the name/icon bar
    private static final int PANEL_PREFERRED_WIDTH = 220;
    private static final int PANEL_PREFERRED_HEIGHT = 360;
    private static final Component EMPTY_ITEM_SLOT_TOOLTIP =
            Component.literal("Klicke mit der linken Maustaste auf ein Item, um es auszuwählen");
    private static final int ICON_PICKER_COLUMNS = 3;
    private static final int ICON_PICKER_ROWS = 5;
    private static final int EXTRA_LABEL_GAP = 4;
    private static final Item[] PRESET_ICON_ITEMS = {
            Items.CACTUS,
            Items.GOLD_NUGGET,
            Items.DIAMOND_SWORD,
            Items.CHORUS_FRUIT,
            Items.ANVIL,
            Items.DIAMOND_PICKAXE,
            Items.SOUL_TORCH,
            Items.FURNACE,
            Items.DIAMOND_AXE,
            Items.NETHER_STAR,
            Items.DIAMOND_CHESTPLATE,
            Items.DIAMOND_HOE,
            Items.WITHER_SKELETON_SKULL,
            Items.SHIELD,
            Items.FISHING_ROD
    };

    public enum PickTarget {
        ADD_ITEM,
        ICON
    }

    private final int buttonIndex;
    private final Screen returnScreen;
    private final AbstractContainerScreen<?> itemViewerScreen;
    private final CustomKit kit;
    private final boolean editingExisting;
    private final UiScrollArea scrollArea = new UiScrollArea();

    private UiSearchField nameField;
    private UiButton doneButton;
    private UiButton cancelButton;
    private UiButton deleteButton;
    private UiButton confirmDeleteButton;
    private UiButton confirmCancelDialogButton;
    private boolean showDeleteConfirmation = false;

    private PickTarget pickTarget = PickTarget.ADD_ITEM;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int gridStartX;
    private int gridStartY;
    private int iconSlotX;
    private int iconSlotY;
    private int iconPickerX;
    private int iconPickerY;
    private int iconPickerWidth;
    private int iconPickerHeight;
    private int iconPickerGridStartX;
    private int iconPickerGridStartY;
    private ItemData hoveredSlotItem = null;
    private boolean hoveredEmptyItemSlot = false;
    private String hoveredPresetIconName = null;
    private int extraPanelX;
    private int extraPanelY;
    private Integer selectedEquipmentIndex;
    private Integer selectedFishingTypeIndex;
    private Integer selectedCrystalIndex;

    public CustomKitEditorScreen(int buttonIndex, Screen returnScreen, AbstractContainerScreen<?> itemViewerScreen) {
        super(Component.literal("Eigenes Kit"));
        this.buttonIndex = buttonIndex;
        this.returnScreen = returnScreen;
        this.itemViewerScreen = itemViewerScreen;
        this.kit = new CustomKit();
        this.kit.origin = CustomKit.Origin.MANUAL;
        this.editingExisting = false;
    }

    public CustomKitEditorScreen(int buttonIndex, Screen returnScreen, AbstractContainerScreen<?> itemViewerScreen, CustomKit existing) {
        super(Component.literal("Eigenes Kit"));
        this.buttonIndex = buttonIndex;
        this.returnScreen = returnScreen;
        this.itemViewerScreen = itemViewerScreen;
        this.kit = existing != null ? existing.copy() : new CustomKit();
        this.kit.ensureEquipmentEntries();
        this.editingExisting = existing != null;
    }

    private void computePanelLayout() {
        panelWidth = UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
        panelHeight = UiPanel.fitSize(PANEL_PREFERRED_HEIGHT, this.height);
        panelX = UiPanel.centeredOrigin(this.width, panelWidth);
        ViewerPosition viewer = KitEditorMode.resolveKitEditorViewerPosition();
        if (viewer != null && viewer.viewerX - UiTheme.PADDING - panelWidth >= 8) {
            panelX = Math.min(panelX, viewer.viewerX - UiTheme.PADDING - panelWidth);
        }
        panelY = UiPanel.centeredOrigin(this.height, panelHeight);

        iconSlotX = contentX();
        iconSlotY = topRowY();

        scrollArea.setViewHeight(viewHeight());
        scrollArea.setContentHeight(bodyContentHeight());
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        int actualGridWidth = (GRID_COLUMNS - 1) * GRID_SPACING + SLOT_SIZE;
        gridStartX = viewX() + Math.max(0, (viewWidth() - actualGridWidth) / 2);
        gridStartY = viewY() + 2 - scrollArea.getScrollOffset();
        extraPanelX = viewX();
        extraPanelY = gridStartY + GRID_ROWS * GRID_SPACING + 6;

        int pickerGridWidth = (ICON_PICKER_COLUMNS - 1) * GRID_SPACING + SLOT_SIZE;
        int pickerGridHeight = (ICON_PICKER_ROWS - 1) * GRID_SPACING + SLOT_SIZE;
        iconPickerWidth = UiPanel.fitSize(pickerGridWidth + UiTheme.PADDING * 2, this.width);
        iconPickerHeight = UiPanel.fitSize(UiPanel.TITLE_BAR_HEIGHT + pickerGridHeight + UiTheme.PADDING * 2, this.height);
        iconPickerX = panelX >= iconPickerWidth + 12
                ? panelX - UiTheme.GAP - iconPickerWidth
                : Math.max(8, panelX + UiTheme.PADDING);
        iconPickerY = Math.max(8, Math.min(panelY, this.height - iconPickerHeight - 8));
        iconPickerGridStartX = iconPickerX + (iconPickerWidth - pickerGridWidth) / 2;
        iconPickerGridStartY = iconPickerY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int bodyContentHeight() {
        int gridH = GRID_ROWS * GRID_SPACING;
        int fishingH = 12 + BuildSlotMapping.FISHING_COMPONENT_TYPES.length * GRID_SPACING;
        int crystalH = 6 + 12 + SLOT_SIZE + 4;
        return 2 + gridH + 6 + fishingH + crystalH;
    }

    @Override
    protected void init() {
        super.init();
        String prevName = nameField != null ? nameField.getValue() : kit.name;
        clearWidgets();

        KitEditorMode.startKitEditorMode(itemViewerScreen, this::onItemPickedFromViewer);
        KitEditorMode.setKitEditorPickTarget(pickTarget);
        computePanelLayout();

        int nameFieldX = iconSlotX + SLOT_SIZE + UiTheme.GAP;
        int nameFieldWidth = Math.max(40, contentWidth() - SLOT_SIZE - UiTheme.GAP);
        nameField = new UiSearchField(this.font, nameFieldX, topRowY() - 1, nameFieldWidth, UiTheme.BUTTON_HEIGHT, Component.literal("Kit-Name"));
        nameField.setPlaceholder("Kit-Name");
        nameField.setMaxLength(64);
        nameField.setValue(prevName == null ? "" : prevName);
        nameField.setFocused(false);
        this.addRenderableWidget(nameField);

        int footerY = footerY();
        int fullW = contentWidth();
        if (editingExisting) {
            int btnW = Math.max(20, (fullW - UiTheme.GAP * 2) / 3);
            int lastW = Math.max(20, fullW - (btnW + UiTheme.GAP) * 2);
            deleteButton = new UiButton(contentX(), footerY, btnW, UiTheme.BUTTON_HEIGHT,
                    Component.literal("Löschen"), UiButton.Variant.DANGER, this::openDeleteConfirmation);
            doneButton = new UiButton(contentX() + btnW + UiTheme.GAP, footerY, btnW, UiTheme.BUTTON_HEIGHT,
                    Component.literal("Fertig"), UiButton.Variant.PRIMARY, this::onDone);
            cancelButton = new UiButton(contentX() + (btnW + UiTheme.GAP) * 2, footerY, lastW, UiTheme.BUTTON_HEIGHT,
                    Component.literal("Abbrechen"), UiButton.Variant.NORMAL, this::onCancel);
            this.addRenderableWidget(deleteButton);
            this.addRenderableWidget(doneButton);
            this.addRenderableWidget(cancelButton);
        } else {
            int btnW = Math.max(20, (fullW - UiTheme.GAP) / 2);
            int cancelW = Math.max(20, fullW - btnW - UiTheme.GAP);
            doneButton = new UiButton(contentX(), footerY, btnW, UiTheme.BUTTON_HEIGHT,
                    Component.literal("Fertig"), UiButton.Variant.PRIMARY, this::onDone);
            cancelButton = new UiButton(contentX() + btnW + UiTheme.GAP, footerY, cancelW, UiTheme.BUTTON_HEIGHT,
                    Component.literal("Abbrechen"), UiButton.Variant.NORMAL, this::onCancel);
            this.addRenderableWidget(doneButton);
            this.addRenderableWidget(cancelButton);
        }

        if (showDeleteConfirmation) {
            setEditorWidgetsVisible(false);
            initDeleteConfirmationButtons();
        }
    }

    private void getItemSlotPosition(int itemIndex, int[] out) {
        out[0] = gridStartX + (itemIndex % GRID_COLUMNS) * GRID_SPACING;
        out[1] = gridStartY + (itemIndex / GRID_COLUMNS) * GRID_SPACING;
    }

    private void onItemPickedFromViewer(ItemData item, PickTarget target) {
        if (item == null) {
            return;
        }
        if (target == PickTarget.ICON) {
            if (item.id != null && !item.id.isEmpty()) {
                kit.iconItemId = item.id;
            }
            if (item.name != null && !item.name.isEmpty()) {
                kit.iconItemName = item.name;
            }
            clearIconFocus();
        } else if (item.name != null && !item.name.isEmpty()) {
            applyPickedItem(item);
        }
    }

    private void applyPickedItem(ItemData item) {
        kit.ensureEquipmentEntries();
        if (BuildSlotMapping.isFishingComponent(item) || BuildSlotMapping.matchFishingComponentType(item) != null) {
            String type = BuildSlotMapping.matchFishingComponentType(item);
            if (type == null) {
                return;
            }
            upsertFishingComponent(type, item.name);
            return;
        }
        if (BuildSlotMapping.isPowerCrystal(item)) {
            upsertPowerCrystal(item.name);
            return;
        }
        if (BuildSlotMapping.isFishingRod(item)) {
            return;
        }
        CustomKitSlotAssigner.EquipmentAdd result = CustomKitSlotAssigner.addOrOfferReplace(kit, item, false);
        if (result.result == CustomKitSlotAssigner.AddResult.NEEDS_REPLACE) {
            BuildSlotMapping.PieceType type = BuildSlotMapping.resolvePieceType(item);
            Integer slot = result.occupiedSlot;
            if (selectedEquipmentIndex != null && selectedEquipmentIndex >= 0
                    && selectedEquipmentIndex < kit.equipmentEntries.size()) {
                CustomKit.EquipmentEntry selected = kit.equipmentEntries.get(selectedEquipmentIndex);
                if (selected != null && selected.inventorySlot != null && type != null
                        && BuildSlotMapping.pieceTypeForSlot(selected.inventorySlot) == type) {
                    slot = selected.inventorySlot;
                }
            }
            if (slot != null && type != null) {
                CustomKitSlotAssigner.replaceSlot(kit, slot, item, type);
            }
        }
        selectedEquipmentIndex = null;
    }

    private void upsertFishingComponent(String type, String itemName) {
        if (kit.fishingComponents == null) {
            kit.fishingComponents = new java.util.ArrayList<>();
        }
        for (CustomKit.FishingComponent component : kit.fishingComponents) {
            if (component != null && type.equalsIgnoreCase(component.type)) {
                component.itemName = itemName;
                kit.fishingRodComponentsEdited = true;
                return;
            }
        }
        kit.fishingComponents.add(new CustomKit.FishingComponent(type, itemName));
        kit.fishingRodComponentsEdited = true;
    }

    private void upsertPowerCrystal(String name) {
        if (kit.powerCrystalNames == null) {
            kit.powerCrystalNames = new java.util.ArrayList<>();
        }
        if (selectedCrystalIndex != null && selectedCrystalIndex >= 0
                && selectedCrystalIndex < kit.powerCrystalNames.size()) {
            kit.powerCrystalNames.set(selectedCrystalIndex, name);
            selectedCrystalIndex = null;
            kit.powerCrystalOverviewEdited = true;
            return;
        }
        if (kit.powerCrystalNames.size() >= 3) {
            kit.powerCrystalNames.set(2, name);
        } else if (!kit.powerCrystalNames.contains(name)) {
            kit.powerCrystalNames.add(name);
        }
        kit.powerCrystalOverviewEdited = true;
        if (kit.powerCrystalNames.isEmpty()) {
            kit.originalPowerCrystalOverview = null;
        }
    }

    private boolean isMouseOverNameField(double mouseX, double mouseY) {
        if (nameField == null || !nameField.isVisible()) {
            return false;
        }
        return mouseX >= nameField.getX() && mouseX < nameField.getX() + nameField.getWidth()
                && mouseY >= nameField.getY() && mouseY < nameField.getY() + nameField.getHeight();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        computePanelLayout();
        Minecraft client = Minecraft.getInstance();
        ViewerState.updateMousePosition(mouseX, mouseY);

        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX, panelY, panelWidth, panelHeight, mouseX, mouseY);

        hoveredSlotItem = null;
        hoveredEmptyItemSlot = false;
        hoveredPresetIconName = null;

        boolean iconHovered = !showDeleteConfirmation
                && mouseX >= iconSlotX && mouseX < iconSlotX + SLOT_SIZE
                && mouseY >= iconSlotY && mouseY < iconSlotY + SLOT_SIZE;
        renderSlot(context, iconSlotX, iconSlotY, pickTarget == PickTarget.ICON, iconHovered);
        ItemStack iconStack = kit.createIconStack();
        if (!iconStack.isEmpty()) {
            context.item(iconStack, iconSlotX + 1, iconSlotY + 1, 0);
        }
        if (iconHovered) {
            hoveredSlotItem = resolveItemData(kit.iconItemName);
        }

        int vx = viewX();
        int vy = viewY();
        int vw = viewWidth();
        int vh = viewHeight();
        boolean pointerInView = !showDeleteConfirmation && scrollArea.isMouseInViewport(mouseX, mouseY, vx, vy, vw, vh);

        context.enableScissor(vx, vy, vx + vw, vy + vh);
        renderItemList(context, mouseX, mouseY, pointerInView);
        renderExtraSlots(context, mouseX, mouseY, pointerInView);
        context.disableScissor();

        scrollArea.drawScrollbar(context, contentX() + contentWidth() - UiScrollArea.scrollbarWidth(), vy, vh);

        if (!showDeleteConfirmation) {
            // The filter and help overlays are drawn at the end of super, so the viewer must come first.
            KitEditorMode.renderKitEditorItemViewer(context, client, mouseX, mouseY);
            super.extractRenderState(context, mouseX, mouseY, delta);
            if (FilterOverlayControls.isOverlayOpen()) {
                return;
            }
            if (pickTarget == PickTarget.ICON) {
                renderIconPicker(context, mouseX, mouseY);
            }
            if (hoveredSlotItem != null) {
                ItemTooltipBuilder.updateAspectOverlayForItem(hoveredSlotItem);
                ItemTooltipBuilder.renderItemTooltip(context, hoveredSlotItem, mouseX, mouseY);
            } else if (hoveredPresetIconName != null) {
                context.setComponentTooltipForNextFrame(
                        this.font,
                        Collections.singletonList(Component.literal(hoveredPresetIconName)),
                        mouseX,
                        mouseY
                );
            } else if (hoveredEmptyItemSlot) {
                context.setComponentTooltipForNextFrame(this.font, Collections.singletonList(EMPTY_ITEM_SLOT_TOOLTIP), mouseX, mouseY);
            }
            return;
        }

        renderDeleteConfirmationDialog(context, mouseX, mouseY);
        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    private void renderIconPicker(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        hoveredPresetIconName = null;
        UiPanel.drawPanel(context, this.font, "Icon", iconPickerX, iconPickerY, iconPickerWidth, iconPickerHeight, mouseX, mouseY);

        for (int i = 0; i < PRESET_ICON_ITEMS.length; i++) {
            int col = i % ICON_PICKER_COLUMNS;
            int row = i / ICON_PICKER_COLUMNS;
            int slotX = iconPickerGridStartX + col * GRID_SPACING;
            int slotY = iconPickerGridStartY + row * GRID_SPACING;
            boolean hovered = mouseX >= slotX && mouseX < slotX + SLOT_SIZE
                    && mouseY >= slotY && mouseY < slotY + SLOT_SIZE;
            boolean selected = isPresetIconSelected(PRESET_ICON_ITEMS[i]);
            renderSlot(context, slotX, slotY, selected, hovered);

            ItemStack stack = new ItemStack(PRESET_ICON_ITEMS[i]);
            context.item(stack, slotX + 1, slotY + 1, 0);
            if (hovered) {
                hoveredPresetIconName = stack.getHoverName().getString();
            }
        }
    }

    private boolean isPresetIconSelected(Item item) {
        if (item == null || kit.iconItemId == null) {
            return false;
        }
        Identifier presetId = BuiltInRegistries.ITEM.getKey(item);
        Identifier kitId = Identifier.tryParse(kit.iconItemId);
        if (kitId == null) {
            return false;
        }
        boolean idMatches = presetId.equals(kitId);
        boolean noCustomName = kit.iconItemName == null || kit.iconItemName.isEmpty();
        return idMatches && noCustomName;
    }

    private void selectPresetIcon(Item item) {
        if (item == null) {
            return;
        }
        kit.iconItemId = BuiltInRegistries.ITEM.getKey(item).toString();
        kit.iconItemName = null;
        clearIconFocus();
    }

    private void clearIconFocus() {
        if (pickTarget == PickTarget.ICON) {
            pickTarget = PickTarget.ADD_ITEM;
            KitEditorMode.setKitEditorPickTarget(PickTarget.ADD_ITEM);
        }
    }

    private boolean handleIconPickerClick(double mouseX, double mouseY) {
        if (pickTarget != PickTarget.ICON) {
            return false;
        }
        if (UiPanel.isCloseHovered(iconPickerX, iconPickerY, iconPickerWidth, mouseX, mouseY)) {
            clearIconFocus();
            return true;
        }
        for (int i = 0; i < PRESET_ICON_ITEMS.length; i++) {
            int col = i % ICON_PICKER_COLUMNS;
            int row = i / ICON_PICKER_COLUMNS;
            int slotX = iconPickerGridStartX + col * GRID_SPACING;
            int slotY = iconPickerGridStartY + row * GRID_SPACING;
            if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE
                    && mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
                selectPresetIcon(PRESET_ICON_ITEMS[i]);
                return true;
            }
        }
        return mouseX >= iconPickerX && mouseX < iconPickerX + iconPickerWidth
                && mouseY >= iconPickerY && mouseY < iconPickerY + iconPickerHeight;
    }

    private ItemData resolveItemData(String itemName) {
        if (itemName == null || itemName.isEmpty()) {
            return null;
        }
        return ItemCatalog.findItemByNameFuzzy(itemName);
    }

    private void renderItemList(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean pointerInView) {
        kit.ensureEquipmentEntries();
        int maxItems = GRID_COLUMNS * GRID_ROWS;
        int[] pos = new int[2];
        int count = kit.equipmentEntries.size();
        for (int i = 0; i < count; i++) {
            getItemSlotPosition(i, pos);
            boolean hovered = pointerInView && mouseX >= pos[0] && mouseX < pos[0] + SLOT_SIZE
                    && mouseY >= pos[1] && mouseY < pos[1] + SLOT_SIZE;
            boolean selected = selectedEquipmentIndex != null && selectedEquipmentIndex == i;
            renderSlot(context, pos[0], pos[1], selected, hovered);
            CustomKit.EquipmentEntry entry = kit.equipmentEntries.get(i);
            String name = entry != null ? entry.jeiName : null;
            ItemStack itemStack = kit.createItemDisplayStack(name);
            if (!itemStack.isEmpty()) {
                context.item(itemStack, pos[0] + 1, pos[1] + 1, 0);
            }
            if (hovered) {
                hoveredSlotItem = resolveItemData(name);
            }
        }

        if (count < maxItems) {
            getItemSlotPosition(count, pos);
            boolean hovered = pointerInView && mouseX >= pos[0] && mouseX < pos[0] + SLOT_SIZE
                    && mouseY >= pos[1] && mouseY < pos[1] + SLOT_SIZE;
            renderSlot(context, pos[0], pos[1], false, hovered);
            if (hovered) {
                hoveredEmptyItemSlot = true;
            }
        }
    }

    private int fishingRowY(int index) {
        return extraPanelY + 12 + index * GRID_SPACING;
    }

    private int crystalSectionY() {
        return fishingRowY(BuildSlotMapping.FISHING_COMPONENT_TYPES.length) + 6;
    }

    private void renderExtraSlots(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean pointerInView) {
        context.text(this.font, "Angelkomponenten", extraPanelX, extraPanelY, UiTheme.ACCENT, false);
        String[] types = BuildSlotMapping.FISHING_COMPONENT_TYPES;
        int maxLabelW = Math.max(20, viewWidth() - SLOT_SIZE - EXTRA_LABEL_GAP);
        for (int i = 0; i < types.length; i++) {
            int x = extraPanelX;
            int slotY = fishingRowY(i);
            boolean selected = selectedFishingTypeIndex != null && selectedFishingTypeIndex == i;
            boolean hovered = pointerInView && mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= slotY && mouseY < slotY + SLOT_SIZE;
            renderSlot(context, x, slotY, selected, hovered);
            CustomKit.FishingComponent component = fishingComponent(types[i]);
            String label = types[i];
            if (component != null) {
                ItemStack stack = kit.createItemDisplayStack(component.itemName);
                if (!stack.isEmpty()) {
                    context.item(stack, x + 1, slotY + 1, 0);
                }
                if (component.itemName != null && !component.itemName.isEmpty()) {
                    label = component.itemName;
                }
                if (hovered) {
                    hoveredSlotItem = resolveItemData(component.itemName);
                }
            }
            context.text(this.font, trim(label, maxLabelW), x + SLOT_SIZE + EXTRA_LABEL_GAP, slotY + 5, UiTheme.TEXT_MUTED, false);
        }
        int y = crystalSectionY();
        context.text(this.font, "Machtkristalle", extraPanelX, y, UiTheme.ACCENT, false);
        y += 12;
        int crystalCount = kit.powerCrystalNames != null ? kit.powerCrystalNames.size() : 0;
        for (int i = 0; i < 3; i++) {
            int x = extraPanelX + i * GRID_SPACING;
            boolean selected = selectedCrystalIndex != null && selectedCrystalIndex == i;
            boolean hovered = pointerInView && mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE;
            renderSlot(context, x, y, selected, hovered);
            if (i < crystalCount) {
                String name = kit.powerCrystalNames.get(i);
                ItemStack stack = kit.createItemDisplayStack(name);
                if (!stack.isEmpty()) {
                    context.item(stack, x + 1, y + 1, 0);
                }
                if (hovered) {
                    hoveredSlotItem = resolveItemData(name);
                }
            } else if (hovered) {
                hoveredEmptyItemSlot = true;
            }
        }
    }

    private CustomKit.FishingComponent fishingComponent(String type) {
        if (kit.fishingComponents == null) {
            return null;
        }
        for (CustomKit.FishingComponent component : kit.fishingComponents) {
            if (component != null && type.equalsIgnoreCase(component.type)) {
                return component;
            }
        }
        return null;
    }

    private void renderSlot(GuiGraphicsExtractor context, int x, int y, boolean selected, boolean hovered) {
        int bg = selected ? 0xFF285E34 : (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        int border = selected ? UiTheme.SUCCESS : UiTheme.BORDER;
        context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, bg);
        UiPanel.drawBorder(context, x, y, SLOT_SIZE, SLOT_SIZE, border);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        computePanelLayout();
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (showDeleteConfirmation) {
            if (button == 0) {
                int boxW = UiPanel.fitSize(220, this.width);
                int boxH = UiPanel.fitSize(88, this.height);
                int boxX = UiPanel.centeredOrigin(this.width, boxW);
                int boxY = UiPanel.centeredOrigin(this.height, boxH);
                if (UiPanel.isCloseHovered(boxX, boxY, boxW, mouseX, mouseY)) {
                    closeDeleteConfirmation();
                    return true;
                }
            }
            return super.mouseClicked(event, doubled);
        }

        if (button == 0 && !FilterOverlayControls.isOverlayOpen()
                && UiPanel.isCloseHovered(panelX, panelY, panelWidth, mouseX, mouseY)) {
            onCancel();
            return true;
        }

        if (FilterMenu.isOpen()) {
            if (FilterOverlayControls.handleFilterOverlayClick(mouseX, mouseY, button)) {
                return true;
            }
        }

        SearchFieldState.blurSearchFieldFocusUnlessClickOnField(mouseX, mouseY, button);

        if (nameField != null && !isMouseOverNameField(mouseX, mouseY)) {
            nameField.setFocused(false);
        }

        if (button == 0 && handleIconPickerClick(mouseX, mouseY)) {
            return true;
        }

        if (button == 0) {
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (scrollArea.mouseClicked(mouseX, mouseY, button, trackX, viewY(), viewHeight())) {
                return true;
            }
        }

        if (KitEditorMode.isMouseOverKitEditorItemViewer(mouseX, mouseY)) {
            if (ViewerInputHandler.handleMouseClick(mouseX, mouseY, button)) {
                if (button == 0) {
                    clearIconFocus();
                }
                return true;
            }
            if (button == 0) {
                clearIconFocus();
            }
        }

        boolean inView = scrollArea.isMouseInViewport(mouseX, mouseY, viewX(), viewY(), viewWidth(), viewHeight());
        if (button == 0) {
            if (mouseX >= iconSlotX && mouseX < iconSlotX + SLOT_SIZE
                    && mouseY >= iconSlotY && mouseY < iconSlotY + SLOT_SIZE) {
                pickTarget = PickTarget.ICON;
                KitEditorMode.setKitEditorPickTarget(PickTarget.ICON);
                return true;
            }

            if (inView) {
                if (handleExtraSlotClick(mouseX, mouseY, false)) {
                    pickTarget = PickTarget.ADD_ITEM;
                    KitEditorMode.setKitEditorPickTarget(PickTarget.ADD_ITEM);
                    return true;
                }

                int[] pos = new int[2];
                kit.ensureEquipmentEntries();
                for (int i = 0; i < kit.equipmentEntries.size(); i++) {
                    getItemSlotPosition(i, pos);
                    if (mouseX >= pos[0] && mouseX < pos[0] + SLOT_SIZE
                            && mouseY >= pos[1] && mouseY < pos[1] + SLOT_SIZE) {
                        selectedEquipmentIndex = i;
                        pickTarget = PickTarget.ADD_ITEM;
                        KitEditorMode.setKitEditorPickTarget(PickTarget.ADD_ITEM);
                        return true;
                    }
                }

                int maxItems = GRID_COLUMNS * GRID_ROWS;
                if (kit.equipmentEntries.size() < maxItems) {
                    getItemSlotPosition(kit.equipmentEntries.size(), pos);
                    if (mouseX >= pos[0] && mouseX < pos[0] + SLOT_SIZE
                            && mouseY >= pos[1] && mouseY < pos[1] + SLOT_SIZE) {
                        pickTarget = PickTarget.ADD_ITEM;
                        KitEditorMode.setKitEditorPickTarget(PickTarget.ADD_ITEM);
                        return true;
                    }
                }
            }

            clearIconFocus();
        } else if (button == 1 && inView) {
            if (handleExtraSlotClick(mouseX, mouseY, true)) {
                return true;
            }
            int[] pos = new int[2];
            kit.ensureEquipmentEntries();
            for (int i = 0; i < kit.equipmentEntries.size(); i++) {
                getItemSlotPosition(i, pos);
                if (mouseX >= pos[0] && mouseX < pos[0] + SLOT_SIZE
                        && mouseY >= pos[1] && mouseY < pos[1] + SLOT_SIZE) {
                    CustomKitSlotAssigner.removeSlot(kit, i);
                    selectedEquipmentIndex = null;
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseDragged(mouseX, mouseY, button, viewY(), viewHeight())) {
            return true;
        }
        if (FilterMenu.isOpen()) {
            if (FilterOverlayControls.handleFilterOverlayDrag(mouseX, mouseY, button)) {
                return true;
            }
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (scrollArea.mouseReleased(button)) {
            return true;
        }
        if (FilterOverlayControls.handleFilterOverlayRelease(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!showDeleteConfirmation
                && scrollArea.mouseScrolled(mouseX, mouseY, vertical, viewX(), viewY(), contentWidth(), viewHeight())) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private boolean handleExtraSlotClick(double mouseX, double mouseY, boolean rightClick) {
        String[] types = BuildSlotMapping.FISHING_COMPONENT_TYPES;
        for (int i = 0; i < types.length; i++) {
            int x = extraPanelX;
            int slotY = fishingRowY(i);
            if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
                if (rightClick) {
                    removeFishingType(types[i]);
                } else {
                    selectedFishingTypeIndex = i;
                    selectedCrystalIndex = null;
                }
                return true;
            }
        }
        int y = crystalSectionY() + 12;
        for (int i = 0; i < 3; i++) {
            int x = extraPanelX + i * GRID_SPACING;
            if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
                if (rightClick) {
                    removeCrystalAt(i);
                } else {
                    selectedCrystalIndex = i;
                    selectedFishingTypeIndex = null;
                }
                return true;
            }
        }
        return false;
    }

    private void removeFishingType(String type) {
        if (kit.fishingComponents == null) {
            return;
        }
        kit.fishingComponents.removeIf(c -> c != null && type.equalsIgnoreCase(c.type));
        kit.fishingRodComponentsEdited = true;
        selectedFishingTypeIndex = null;
    }

    private void removeCrystalAt(int index) {
        if (kit.powerCrystalNames == null || index < 0 || index >= kit.powerCrystalNames.size()) {
            return;
        }
        kit.powerCrystalNames.remove(index);
        kit.powerCrystalOverviewEdited = true;
        if (kit.powerCrystalNames.isEmpty()) {
            kit.originalPowerCrystalOverview = null;
        }
        selectedCrystalIndex = null;
    }

    private void onDone() {
        String name = nameField.getValue().trim();
        kit.name = name.isEmpty() ? "Neues Kit" : name;
        kit.ensureEquipmentEntries();
        kit.syncDerivedLists();
        kit.rebuildAspectNamesFromEntries();
        if (kit.powerCrystalNames != null && kit.powerCrystalNames.isEmpty()) {
            kit.originalPowerCrystalOverview = null;
        }

        if (editingExisting) {
            CustomKitManager.updateKit(kit);
        } else {
            CustomKitManager.addKit(buttonIndex, kit);
        }

        closeToReturnScreen();
    }

    private void onCancel() {
        closeToReturnScreen();
    }

    private void openDeleteConfirmation() {
        if (!editingExisting || kit.id == null || kit.id.isEmpty()) {
            return;
        }
        showDeleteConfirmation = true;
        setEditorWidgetsVisible(false);
        initDeleteConfirmationButtons();
    }

    private void initDeleteConfirmationButtons() {
        if (confirmDeleteButton != null) {
            this.removeWidget(confirmDeleteButton);
        }
        if (confirmCancelDialogButton != null) {
            this.removeWidget(confirmCancelDialogButton);
        }

        int boxWidth = UiPanel.fitSize(220, this.width);
        int boxHeight = UiPanel.fitSize(88, this.height);
        int boxX = UiPanel.centeredOrigin(this.width, boxWidth);
        int boxY = UiPanel.centeredOrigin(this.height, boxHeight);
        int innerW = Math.max(20, boxWidth - UiTheme.PADDING * 2);
        int buttonWidth = Math.min(80, Math.max(20, (innerW - UiTheme.GAP) / 2));
        int buttonHeight = UiTheme.BUTTON_HEIGHT;
        int buttonsY = boxY + boxHeight - UiTheme.PADDING - buttonHeight;
        int buttonsStartX = boxX + (boxWidth - (buttonWidth * 2 + UiTheme.GAP)) / 2;

        confirmDeleteButton = new UiButton(buttonsStartX, buttonsY, buttonWidth, buttonHeight,
                Component.literal("Löschen"), UiButton.Variant.DANGER, this::performDelete);
        confirmCancelDialogButton = new UiButton(buttonsStartX + buttonWidth + UiTheme.GAP, buttonsY, buttonWidth, buttonHeight,
                Component.literal("Abbrechen"), UiButton.Variant.NORMAL, this::closeDeleteConfirmation);
        this.addRenderableWidget(confirmDeleteButton);
        this.addRenderableWidget(confirmCancelDialogButton);
    }

    private void renderDeleteConfirmationDialog(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        UiPanel.drawBackdrop(context, this.width, this.height);

        int boxWidth = UiPanel.fitSize(220, this.width);
        int boxHeight = UiPanel.fitSize(88, this.height);
        int boxX = UiPanel.centeredOrigin(this.width, boxWidth);
        int boxY = UiPanel.centeredOrigin(this.height, boxHeight);
        UiPanel.drawPanel(context, this.font, "Kit löschen", boxX, boxY, boxWidth, boxHeight, mouseX, mouseY);

        String question = "Wirklich Löschen?";
        int textWidth = this.font.width(question);
        int textX = boxX + (boxWidth - textWidth) / 2;
        int textY = boxY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + 2;
        context.text(this.font, question, textX, textY, UiTheme.TEXT, false);
    }

    private void closeDeleteConfirmation() {
        showDeleteConfirmation = false;
        if (confirmDeleteButton != null) {
            this.removeWidget(confirmDeleteButton);
            confirmDeleteButton = null;
        }
        if (confirmCancelDialogButton != null) {
            this.removeWidget(confirmCancelDialogButton);
            confirmCancelDialogButton = null;
        }
        setEditorWidgetsVisible(true);
    }

    private void setEditorWidgetsVisible(boolean visible) {
        if (nameField != null) {
            nameField.setVisible(visible);
            nameField.setEditable(visible);
            if (!visible) {
                nameField.setFocused(false);
            }
        }
        if (doneButton != null) {
            doneButton.visible = visible;
            doneButton.active = visible;
        }
        if (cancelButton != null) {
            cancelButton.visible = visible;
            cancelButton.active = visible;
        }
        if (deleteButton != null) {
            deleteButton.visible = visible;
            deleteButton.active = visible;
        }
    }

    private void performDelete() {
        if (!editingExisting || kit.id == null || kit.id.isEmpty()) {
            closeDeleteConfirmation();
            return;
        }
        String kitId = kit.id;
        closeDeleteConfirmation();
        CustomKitManager.deleteKit(kitId);
        KitFilterUtility.clearCustomKitSelectionIfDeleted(kitId);
        closeToReturnScreen();
    }

    private void closeToReturnScreen() {
        KitEditorMode.stopKitEditorMode();
        Minecraft client = Minecraft.getInstance();
        if (client != null && returnScreen != null) {
            if (returnScreen instanceof KitSelectionScreen kitScreen) {
                kitScreen.switchToCustomTab(kit.isCopied());
            } else if (returnScreen instanceof KitViewScreen viewScreen) {
                viewScreen.switchToCustomTab(kit.isCopied());
            }
            client.gui.setScreen(returnScreen);
        } else {
            this.onClose();
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.keycode();
        int modifiers = event.modifiers();
        if (keyCode == InputConstants.KEY_ESCAPE) {
            if (showDeleteConfirmation) {
                closeDeleteConfirmation();
                return true;
            }
            onCancel();
            return true;
        }
        if (FilterOverlayControls.handleFilterOverlayKeyPress(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        KitEditorMode.stopKitEditorMode();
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

    private int contentX() {
        return panelX + UiTheme.PADDING;
    }

    private int contentWidth() {
        return Math.max(40, panelWidth - UiTheme.PADDING * 2);
    }

    private int topRowY() {
        return panelY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int viewX() {
        return contentX();
    }

    private int viewY() {
        return topRowY() + UiTheme.BUTTON_HEIGHT + UiTheme.GAP;
    }

    private int footerY() {
        return panelY + panelHeight - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int viewWidth() {
        return Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP);
    }

    private int viewHeight() {
        return Math.max(20, footerY() - UiTheme.GAP - viewY());
    }
}
