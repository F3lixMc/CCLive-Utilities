package net.felix.utilities.Overall.eventsound.ui;

import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.eventsound.chat.EventSoundMatcher;
import net.felix.utilities.Overall.eventsound.config.EventSoundStore;
import net.felix.utilities.Overall.eventsound.data.EventSoundKind;
import net.felix.utilities.Overall.eventsound.data.EventSoundRule;
import net.felix.utilities.Overall.itemviewer.data.ItemCatalog;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.filtermenu.FilterMenu;
import net.felix.utilities.Overall.itemviewer.tooltip.TooltipColors;
import net.felix.utilities.Overall.itemviewer.ui.FilterOverlayControls;
import net.felix.utilities.Overall.itemviewer.ui.HelpOverlay;
import net.felix.utilities.Overall.itemviewer.ui.ViewerInputHandler;
import net.felix.utilities.Overall.itemviewer.ui.ViewerLayout;
import net.felix.utilities.Overall.itemviewer.ui.ViewerPosition;
import net.felix.utilities.Overall.itemviewer.ui.ViewerRenderer;
import net.felix.utilities.Overall.itemviewer.ui.ViewerState;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Zeigt die Chat-Zeile eines Bauplan-Drops und lässt nur Aincraft-Baupläne im ItemViewer wählen.
 */
public final class BlueprintPickScreen extends Screen {
    private final Screen listScreen;
    private final Screen backScreen;
    private final EventSoundRule editing;
    private String selectedName = "";
    private int selectedColor = UiTheme.TEXT_MUTED;
    private String status = "";

    public BlueprintPickScreen(Screen listScreen, Screen backScreen) {
        this(listScreen, backScreen, null);
    }

    public BlueprintPickScreen(Screen listScreen, Screen backScreen, EventSoundRule editing) {
        super(Component.literal("Bauplan-Drop"));
        this.listScreen = listScreen;
        this.backScreen = backScreen;
        this.editing = editing;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        if (selectedName.isEmpty() && editing != null && editing.target != null && !editing.target.isBlank()) {
            ItemData known = ItemCatalog.findItemByName(editing.target);
            if (known != null && "blueprints".equals(known.category)) {
                remember(known);
            } else {
                selectedName = editing.target;
            }
        }
        BlueprintSoundPick.start(this::choose);
        int[] card = cardBounds();
        int inner = Math.max(20, card[2] - UiTheme.PADDING * 2);
        int buttonW = Math.max(1, Math.min(90, (inner - UiTheme.GAP) / 2));
        int buttonY = card[1] + card[3] - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
        addRenderableWidget(EventSoundUi.button("Speichern", UiButton.Variant.PRIMARY, this::save,
            card[0] + UiTheme.PADDING, buttonY, buttonW, UiTheme.BUTTON_HEIGHT, null));
        addRenderableWidget(EventSoundUi.button("Zurück", UiButton.Variant.NORMAL, this::onClose,
            card[0] + UiTheme.PADDING + buttonW + UiTheme.GAP, buttonY, buttonW, UiTheme.BUTTON_HEIGHT, null));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        int[] card = cardBounds();
        UiPanel.drawPanel(context, this.font, "Bauplan auswählen", card[0], card[1], card[2], card[3], mouseX, mouseY);
        int contentX = card[0] + UiTheme.PADDING;
        int contentW = Math.max(20, card[2] - UiTheme.PADDING * 2);
        int subtitleY = card[1] + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, "Wähle einen Bauplan aus.", contentW),
            contentX, subtitleY, UiTheme.TEXT_MUTED);
        int messageY = subtitleY + this.font.lineHeight + UiTheme.PADDING;
        EventSoundUi.drawBlueprintMessage(context, this.font, contentX, messageY, contentW, selectedName, selectedColor);
        if (!status.isEmpty()) {
            EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, status, contentW),
                contentX, messageY + 26, UiTheme.DANGER);
        }
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            ViewerState.updateMousePosition(mouseX, mouseY);
            ViewerRenderer.renderItemViewer(context, client, ViewerLayout.calculateViewerPositionBesideCenteredInventory(this));
        }
        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0) {
            int[] card = cardBounds();
            if (UiPanel.isCloseHovered(card[0], card[1], card[2], mouseX, mouseY)) {
                onClose();
                return true;
            }
        }
        if (HelpOverlay.isHelpOverlayOpen()) {
            HelpOverlay.handleHelpOverlayClick(mouseX, mouseY, button);
            return true;
        }
        if (FilterMenu.isOpen() && FilterOverlayControls.handleFilterOverlayClick(mouseX, mouseY, button)) {
            return true;
        }
        if (ViewerInputHandler.handleMouseClick(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (FilterMenu.isOpen() && FilterOverlayControls.handleFilterOverlayDrag(event.x(), event.y(), button)) {
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (FilterMenu.isOpen() && FilterOverlayControls.handleFilterOverlayRelease(event.x(), event.y(), button)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void removed() {
        BlueprintSoundPick.stop();
        super.removed();
    }

    @Override
    public void onClose() {
        BlueprintSoundPick.stop();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(backScreen);
        }
    }

    private void choose(ItemData item) {
        if (!remember(item)) {
            return;
        }
        status = "";
    }

    private void save() {
        if (this.minecraft == null) {
            return;
        }
        if (selectedName.isBlank()) {
            status = "Bitte einen Bauplan auswählen";
            return;
        }
        if (editing != null) {
            editing.kind = EventSoundKind.BLUEPRINT;
            editing.target = selectedName;
            this.minecraft.gui.setScreen(backScreen);
            return;
        }
        String name = selectedName;
        EventSoundRule rule = EventSoundStore.findBlueprint(name).orElseGet(() -> {
            EventSoundRule created = new EventSoundRule();
            created.kind = EventSoundKind.BLUEPRINT;
            created.target = name;
            return created;
        });
        this.minecraft.gui.setScreen(new EventSoundEditScreen(listScreen, rule));
    }

    private boolean remember(ItemData item) {
        if (item == null || !"blueprints".equals(item.category)) {
            return false;
        }
        String name = EventSoundMatcher.cleanName(item.name);
        if (name.isEmpty()) {
            return false;
        }
        selectedName = name;
        String rarity = item.info == null ? null : item.info.rarity;
        selectedColor = TooltipColors.getRarityColor(rarity);
        return true;
    }

    private int[] cardBounds() {
        ViewerPosition viewer = ViewerLayout.calculateViewerPositionBesideCenteredInventory(this);
        int width = UiPanel.fitSize(420, this.width);
        int beside = viewer.viewerX - 28;
        if (beside > 0) {
            width = Math.min(width, beside);
        }
        int height = UiPanel.fitSize(168, this.height);
        int x = 8;
        int y = UiPanel.centeredOrigin(this.height, height);
        if (viewer.viewerX < width + 24) {
            x = UiPanel.centeredOrigin(this.width, width);
            y = Math.max(8, this.height - height - 8);
        }
        x = Math.min(x, Math.max(8, this.width - width - 8));
        y = Math.min(y, Math.max(8, this.height - height - 8));
        return new int[] { x, y, width, height };
    }
}
