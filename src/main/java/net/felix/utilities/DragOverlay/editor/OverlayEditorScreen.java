package net.felix.utilities.DragOverlay.editor;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Overall.language.ModTexts;
import net.felix.Community.buildshare.BuildShareDraggableOverlay;
import net.felix.Community.leaderboards.panel.LeaderboardDraggableOverlay;
import net.felix.utilities.Aincraft.blueprints.viewer.BPViewerUtility;
import net.felix.utilities.Aincraft.blueprints.viewer.BlueprintViewerDraggableOverlay;
import net.felix.utilities.Aincraft.cardsstatues.overlay.CardsDraggableOverlay;
import net.felix.utilities.Aincraft.cardsstatues.overlay.StatuesDraggableOverlay;
import net.felix.utilities.Aincraft.cointracker.CoinTrackerDraggableOverlay;
import net.felix.utilities.Aincraft.shreds.ShredTracker;
import net.felix.utilities.Aincraft.kills.KillsUtilityDraggableOverlay;
import net.felix.utilities.Aincraft.materials.tracker.MaterialTrackerDraggableOverlay;
import net.felix.utilities.Factory.bosshp.BossHPDraggableOverlay;
import net.felix.utilities.Factory.essencefarm.EssenceFarmDraggableOverlay;
import net.felix.utilities.Factory.factorylevel.FactoryLevelDraggableOverlay;
import net.felix.utilities.Factory.factorylevel.FactoryLevelTracker;
import net.felix.utilities.Factory.mklevel.overlay.MkLevelDraggableOverlay;
import net.felix.utilities.Farmworld.collections.overlay.CollectionDraggableOverlay;
import net.felix.utilities.Farmworld.farmzone.hud.ResourceBar;
import net.felix.utilities.Farmworld.collections.tracker.CollectionTracker;
import net.felix.utilities.Farmworld.farmzone.FarmzoneScoreboard;
import net.felix.utilities.Farmworld.miningxp.overlay.MiningLumberjackDraggableOverlay;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.DragOverlay.detail.ClipboardSettingsPanel;
import net.felix.utilities.DragOverlay.detail.DetailSettingsPanel;
import net.felix.utilities.DragOverlay.detail.TrackerDetailSettings;
import net.felix.utilities.DragOverlay.detail.TrackerSettingsPanel;
import net.felix.utilities.DragOverlay.dock.OverlayDockLayout;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindActions;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockLink;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockRect;
import net.felix.utilities.DragOverlay.dock.resolve.OverlayDockEngine;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockSide;
import net.felix.utilities.DragOverlay.dock.resolve.OverlayDockSnap;
import net.felix.utilities.DragOverlay.dock.OverlayDockStore;
import net.felix.utilities.Overall.aspekte.overlay.ChatAspectOverlayDraggableOverlay;
import net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay;
import net.felix.utilities.Overall.npcalerts.overlay.draggable.AspectDraggableOverlay;
import net.felix.utilities.Overall.npcalerts.overlay.draggable.NpcAlertsMainDraggableOverlay;
import net.felix.utilities.Overall.npcalerts.overlay.draggable.NpcAlertsSeparateDraggableOverlay;
import net.felix.utilities.Overall.npcalerts.overlay.draggable.StarAspectDraggableOverlay;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiConfigScreen;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.felix.utilities.Town.kits.filter.KitFilterButtonDraggableOverlay;
import net.felix.utilities.Town.schmied.HideUncraftableButtonDraggableOverlay;
import net.felix.utilities.Town.schmied.HideWrongClassButtonDraggableOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Screen für das Drag-and-Drop-Positionieren von Overlays
 */
public class OverlayEditorScreen extends Screen {
    
    private static final Identifier DOCK_MAGNET_ICON = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/gui/magnet.png");
    private static final int MIN_OVERLAY_RESIZE_WIDTH = 20;
    private static final int MIN_OVERLAY_RESIZE_HEIGHT = 6;
    private static final int GUIDE_COLOR = UiTheme.ACCENT;
    private static final int GROUP_FILL_COLOR = 0x304C8DFF;
    private static final long ARROW_BURST_GAP_MS = 500L;
    private static final int INSTRUCTIONS_HEADER_HEIGHT = 20;
    private static final int INSTRUCTIONS_LINE_HEIGHT = 11;

    private static boolean instructionsExpanded = false;

    private record GroupMember(DraggableOverlay overlay, OverlayGroupGeometry.Member geometry) {
    }

    private final List<DraggableOverlay> overlays = new ArrayList<>();
    private DraggableOverlay draggingOverlay = null;
    private DraggableOverlay resizingOverlay = null;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;
    private int resizeStartX = 0;
    private int resizeStartY = 0;
    private int resizeStartWidth = 0;
    private int resizeStartHeight = 0;
    private int resizeStartOverlayX = 0; // Speichere die ursprüngliche X-Position beim Resize-Start
    private int dragStartX = 0;
    private int dragStartY = 0;
    private boolean dragDetached = false;
    private OverlayDockSnap.Candidate snapOffer;
    private int dragRawX = 0;
    private int dragRawY = 0;
    private OverlayGroupGeometry.Snap dragGuideSnap = null;

    private final OverlayUndoStack undoStack = new OverlayUndoStack();
    private OverlayUndoStack.Snapshot gestureBefore = null;
    private DraggableOverlay selectedOverlay = null;

    private boolean groupDragging = false;
    private List<GroupMember> dragGroupMembers = List.of();
    private OverlayGroupGeometry.Bounds dragGroupStartBounds = null;

    private boolean groupResizing = false;
    private List<GroupMember> resizeGroupMembers = List.of();
    private GroupMember resizeGroupRoot = null;

    private boolean arrowBurstOpen = false;
    private long arrowBurstLastTime = 0L;
    private OverlayUndoStack.Snapshot arrowBurstBefore = null;
    private DraggableOverlay arrowBurstOverlay = null;
    private boolean arrowBurstGroup = false;
    private int arrowBurstDx = 0;
    private int arrowBurstDy = 0;
    private List<GroupMember> arrowBurstMembers = List.of();
    private OverlayGroupGeometry.Bounds arrowBurstStartBounds = null;
    
    private UiButton doneButton;
    private UiButton resetButton;
    private UiButton overlayButton;
    private StringWidget titleWidget;
    private F6TransparencySlider transparencySlider;
    private boolean editorButtonsVisible = true;
    
    // Store the previous screen so we can restore it
    private Screen previousScreen;
    
    // Overlay settings & detail panels
    private final OverlayListPanel overlayListPanel = new OverlayListPanel();
    private DetailSettingsPanel activeDetailPanel = null;
    private String pendingDetailOverlayKey = null;

    public OverlayEditorScreen() {
        this(currentGuiScreen());
    }

    public OverlayEditorScreen(Screen previousScreen) {
        super(ModTexts.text("cclive.f6.screen"));
        this.previousScreen = previousScreen;
        initializeOverlays();
    }

    private static Screen currentGuiScreen() {
        Minecraft client = Minecraft.getInstance();
        return client != null ? client.gui.screen() : null;
    }

    /**
     * Opens the F6 editor with the overlay list open and, when {@code overlayKey} has detail
     * settings, its detail panel open on top.
     */
    public static void openFor(Screen previous, String overlayKey) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        OverlayEditorScreen editor = new OverlayEditorScreen(previous);
        editor.overlayListPanel.setOpen(true);
        editor.pendingDetailOverlayKey = overlayKey;
        OverlayEditorUtility.setOverlayEditorOpen(true);
        client.gui.setScreen(editor);
    }
    
    public void refreshOverlays() {
        finishArrowBurst();
        clearGestureState();
        String selectedKey = selectedOverlay != null ? overlayKey(selectedOverlay) : null;

        // Entferne alle npcAlerts-Overlays aus der Liste
        overlays.removeIf(overlay -> overlay instanceof NpcAlertsMainDraggableOverlay || overlay instanceof NpcAlertsSeparateDraggableOverlay);
        
        // Prüfe ob wir in einem Inventar oder im Chat sind
        boolean isInAnyInventoryRefresh = isInAnyInventoryScreen();
        boolean isInChatScreenRefresh = isInChatScreen();
        
        // Füge npcAlerts-Overlays wieder hinzu (basierend auf aktuellen Config-Werten)
        // Nur außerhalb von Inventaren und außerhalb des Chats anzeigen
        if (CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsUtilityEnabled && !isInAnyInventoryRefresh && !isInChatScreenRefresh) {
            // Haupt-Overlay - immer hinzufügen wenn NPC Alerts Utility aktiviert ist (wird nur gerendert wenn enabled)
            overlays.add(new NpcAlertsMainDraggableOverlay());
            
            // Separate Overlays - immer hinzufügen (werden nur gerendert wenn enabled)
            overlays.add(new NpcAlertsSeparateDraggableOverlay("forschung", "forschung", "Forschung"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("amboss", "amboss", "Amboss"));
            if (net.felix.utilities.Overall.npcalerts.overlay.AmbossSlots.slot2SeparateOverlay()) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("ambossSlot2", "ambossSlot2", "Amboss Slot 2"));
            }
            overlays.add(new NpcAlertsSeparateDraggableOverlay("schmelzofen", "schmelzofen", "Schmelzofen"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("jaeger", "jaeger", "Jäger"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("seelen", "seelen", "Seelen"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("essenzen", "essenzen", "Essenzen"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("komboKiste", "komboKiste", "Kombo Kiste"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalle", "machtkristalle", "Machtkristalle"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("recycler", "recycler", "Recycler"));
            
            // Einzelne MK-Slot Overlays (nur wenn "Separates Overlay", "Einzeln" aktiviert sind UND Slot aktiviert ist)
            if (CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSeparateOverlay) {
                if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalleSlot1 && 
                    CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSlot1Separate) {
                    overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalleSlot1", "machtkristalleSlot1", "MK Slot 1"));
                }
                if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalleSlot2 && 
                    CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSlot2Separate) {
                    overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalleSlot2", "machtkristalleSlot2", "MK Slot 2"));
                }
                if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalleSlot3 && 
                    CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSlot3Separate) {
                    overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalleSlot3", "machtkristalleSlot3", "MK Slot 3"));
                }
            }
            
            // Einzelne Recycler-Slot Overlays (nur wenn "Separates Overlay", "Einzeln" aktiviert sind UND Slot aktiviert ist)
            if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot1 && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot1SeparateOverlay && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot1Separate) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("recyclerSlot1", "recyclerSlot1", "Recycler Slot 1"));
            }
            
            if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot2 && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot2SeparateOverlay && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot2Separate) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("recyclerSlot2", "recyclerSlot2", "Recycler Slot 2"));
            }
            
            if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot3 && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot3SeparateOverlay && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot3Separate) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("recyclerSlot3", "recyclerSlot3", "Recycler Slot 3"));
            }
        }
        if (selectedKey != null) {
            selectedOverlay = findOverlayByKey(selectedKey);
        }
        overlayListPanel.refreshEntries(buildOverlayListEntries(), this::onToggleOverlayEntry, this::addWidget, this::removeWidget);
        overlayListPanel.syncLayout(width, height, detailPanelOpen());
    }
    
    private void initializeOverlays() {
        // Biom-Erkennung aktualisieren, damit Collection/Mining-Overlays im F6-Menü erscheinen
        FarmzoneScoreboard.refreshFarmzoneScoreboardCache(Minecraft.getInstance());

        // Check if we're in a chat screen
        boolean isInChatScreen = isInChatScreen();
        
        // Check if we're in a blueprint inventory screen (where Hide Uncraftable button and Aspect Overlay work)
        boolean isInBlueprintInventory = isInInventoryScreen();
        
        // Check if we're in any inventory screen
        boolean isInAnyInventory = isInAnyInventoryScreen();
        
        // BossHP overlay is only available in dimensions that match the player name
        // And only when NOT in any inventory
        if (isInPlayerNameDimension() && !isInAnyInventory) {
            overlays.add(new BossHPDraggableOverlay());
        }

        if (FactoryLevelTracker.isInFactory()) {
            overlays.add(new FactoryLevelDraggableOverlay());
            overlays.add(new EssenceFarmDraggableOverlay());
        }
        
        if (isInChatScreen) {
            // In chat screen, show chat-specific overlays
            overlays.add(new ChatAspectOverlayDraggableOverlay());
        } else if (isInBlueprintInventory) {
            // In blueprint inventory screens, show overlays that are relevant
            // AspectOverlay is only shown in blueprint inventories
            overlays.add(new AspectDraggableOverlay());
            
            // Hide Uncraftable and Hide Wrong Class buttons are only in blueprint inventories
            overlays.add(new HideUncraftableButtonDraggableOverlay());
            overlays.add(new HideWrongClassButtonDraggableOverlay());
            
            // Check if we're in a Kit Filter relevant inventory
            if (isInKitFilterInventory()) {
                overlays.add(new KitFilterButtonDraggableOverlay(1));
                overlays.add(new KitFilterButtonDraggableOverlay(2));
                overlays.add(new KitFilterButtonDraggableOverlay(3));
            }
        }
        
        // Star Aspect Overlay - available ONLY in inventories EXCEPT blueprint inventories and "Machtkristalle Verbessern" inventory
        // This is for items with "⭐" in tooltip, different from the blueprint Aspect Overlay
        if (isInAnyInventory && !isInBlueprintInventory && !isInMkLevelInventory()) {
            overlays.add(new StarAspectDraggableOverlay());
        }
        
        if (!isInBlueprintInventory
                && net.felix.utilities.Overall.pricklets.PrickletTracker.currentArea(Minecraft.getInstance()) != null) {
            overlays.add(new net.felix.utilities.Overall.pricklets.PrickletTracker.Overlay());
        }

        if (!isInBlueprintInventory) {
            // Check if player is in a floor dimension
            boolean isInFloorDimension = isInFloorDimension();
            
            if (isInFloorDimension) {
                // In floor dimensions, only show floor-specific overlays
                overlays.add(new CardsDraggableOverlay());
                overlays.add(new StatuesDraggableOverlay());
                overlays.add(new BlueprintViewerDraggableOverlay());
                overlays.add(new MaterialTrackerDraggableOverlay());
                overlays.add(new KillsUtilityDraggableOverlay());
                overlays.add(new CoinTrackerDraggableOverlay());
                overlays.add(new ShredTracker.Overlay());
            } else {
                // Mining/Lumberjack overlay - not available in player name dimension or in any inventory
                // The actual overlay will only show in-game when not in player name dimension or floor dimension
                // Only show if biome is detected in scoreboard
                if (!isInPlayerNameDimension() && !isInventoryOpen() && CollectionTracker.isBiomDetected()) {
                    overlays.add(new MiningLumberjackDraggableOverlay());
                }
                
                // Collection overlay - not available in player name dimension or in any inventory
                // The actual overlay will only show in-game when not in player name dimension or floor dimension
                // Only show if biome is detected in scoreboard
                if (!isInPlayerNameDimension() && !isInventoryOpen() && CollectionTracker.isBiomDetected()) {
                    overlays.add(new CollectionDraggableOverlay());
                    overlays.add(new ResourceBar());
                }
                
                // MkLevel overlay - only available in "Machtkristalle Verbessern" inventory
                if (isInMkLevelInventory()) {
                    overlays.add(new MkLevelDraggableOverlay());
                }
                
                // Note: Aspect Overlay and Hide Uncraftable Button are only available in blueprint inventories
                // Note: Star Aspect Overlay is available in all inventories EXCEPT blueprint inventories
                // Note: Equipment Display is only available in equipment chest inventories (with Unicode characters 㬃, 㬄, 㬅, 㬆)
                // Note: Cards, Statues, BlueprintViewer, Material Tracker, and Kills are only available in floor dimensions
                // Note: MkLevel Overlay is only available in "Machtkristalle Verbessern" inventory
            }
        }
        
        // NPC Alerts Overlays - nur außerhalb von Inventaren und außerhalb des Chats anzeigen
        if (CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsUtilityEnabled && !isInAnyInventory && !isInChatScreen) {
            // Haupt-Overlay - immer hinzufügen wenn NPC Alerts Utility aktiviert ist (wird nur gerendert wenn enabled)
            NpcAlertsMainDraggableOverlay mainOverlay = new NpcAlertsMainDraggableOverlay();
            overlays.add(mainOverlay);
            
            // Separate Overlays - immer hinzufügen (werden nur gerendert wenn enabled)
            overlays.add(new NpcAlertsSeparateDraggableOverlay("forschung", "forschung", "Forschung"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("amboss", "amboss", "Amboss"));
            if (net.felix.utilities.Overall.npcalerts.overlay.AmbossSlots.slot2SeparateOverlay()) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("ambossSlot2", "ambossSlot2", "Amboss Slot 2"));
            }
            overlays.add(new NpcAlertsSeparateDraggableOverlay("schmelzofen", "schmelzofen", "Schmelzofen"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("jaeger", "jaeger", "Jäger"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("seelen", "seelen", "Seelen"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("essenzen", "essenzen", "Essenzen"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("komboKiste", "komboKiste", "Kombo Kiste"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalle", "machtkristalle", "Machtkristalle"));
            overlays.add(new NpcAlertsSeparateDraggableOverlay("recycler", "recycler", "Recycler"));
            
            // Einzelne MK-Slot Overlays (nur wenn "Separates Overlay", "Einzeln" aktiviert sind UND Slot aktiviert ist)
            if (CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSeparateOverlay) {
                if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalleSlot1 && 
                    CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSlot1Separate) {
                    overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalleSlot1", "machtkristalleSlot1", "MK Slot 1"));
                }
                if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalleSlot2 && 
                    CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSlot2Separate) {
                    overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalleSlot2", "machtkristalleSlot2", "MK Slot 2"));
                }
                if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsMachtkristalleSlot3 && 
                    CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsMachtkristalleSlot3Separate) {
                    overlays.add(new NpcAlertsSeparateDraggableOverlay("machtkristalleSlot3", "machtkristalleSlot3", "MK Slot 3"));
                }
            }
            
            // Einzelne Recycler-Slot Overlays (nur wenn "Separates Overlay", "Einzeln" aktiviert sind UND Slot aktiviert ist)
            if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot1 && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot1SeparateOverlay && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot1Separate) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("recyclerSlot1", "recyclerSlot1", "Recycler Slot 1"));
            }
            
            if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot2 && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot2SeparateOverlay && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot2Separate) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("recyclerSlot2", "recyclerSlot2", "Recycler Slot 2"));
            }
            
            if (CCLiveUtilitiesConfig.HANDLER.instance().showNpcAlertsRecyclerSlot3 && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot3SeparateOverlay && 
                CCLiveUtilitiesConfig.HANDLER.instance().npcAlertsRecyclerSlot3Separate) {
                overlays.add(new NpcAlertsSeparateDraggableOverlay("recyclerSlot3", "recyclerSlot3", "Recycler Slot 3"));
            }
        }
        
        // Rangliste nur im eigenen Spielerinventar. Die Position bleibt an der Inventarkante.
        if (previousScreen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
            overlays.add(new LeaderboardDraggableOverlay());
        }

        // Clipboard is available everywhere
        overlays.add(new ClipboardDraggableOverlay());
        if (isBuildShareEditorContext()) {
            overlays.add(new BuildShareDraggableOverlay());
        }
    }

    /** Build-Share nur im Kleiderschrank und im Equipment, nicht in jedem F6-Menü. */
    private boolean isBuildShareEditorContext() {
        if (!(previousScreen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)) {
            return false;
        }
        String title = screen.getTitle().getString();
        return ZeichenUtility.containsEquipmentDisplay(title) || ZeichenUtility.isWardrobeFullTitle(title);
    }
    
    /**
     * Check if the player is currently in a chat screen
     */
    private boolean isInChatScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            return false;
        }
        
        // Check if the current screen is a ChatScreen
        return client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
    }
    
    /**
     * Check if the player is currently in any inventory screen (AbstractContainerScreen)
     */
    private boolean isInAnyInventoryScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            return false;
        }
        
        // Check if the current screen is a AbstractContainerScreen (inventory-like screen)
        return client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
    }
    
    /**
     * Check if the player is currently in a blueprint inventory screen where Hide Uncraftable button and Aspect Overlay work
     */
    private boolean isInInventoryScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            return false;
        }
        
        // Check if the current screen is a AbstractContainerScreen (inventory-like screen)
        if (!(client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen)) {
            return false;
        }
        
        // Get the screen title to check if it's a blueprint inventory
        net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> handledScreen = 
            (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) client.gui.screen();
        
        String title = handledScreen.getTitle().getString();
        
        // Remove Minecraft formatting codes and Unicode characters for comparison
        String cleanTitle = title.replaceAll("§[0-9a-fk-or]", "")
                               .replaceAll("[\\u3400-\\u4DBF]", "");
        
        // Check if the clean title contains any of the allowed blueprint inventory names
        // (same logic as in AbstractContainerScreenMixin.isBlueprintInventory())
        return cleanTitle.contains("Baupläne [Waffen]") ||
               cleanTitle.contains("Baupläne [Rüstung]") ||
               cleanTitle.contains("Baupläne [Werkzeuge]") ||
               cleanTitle.contains("Bauplan [Shop]") ||
               cleanTitle.contains("Favorisierte [Rüstungsbaupläne]") ||
               cleanTitle.contains("Favorisierte [Waffenbaupläne]") ||
               cleanTitle.contains("Favorisierte [Werkzeugbaupläne]") ||
               cleanTitle.contains("Favorisierte [Shop-Baupläne]");
    }
    
    /**
     * Check if the player is currently in a Kit Filter relevant inventory
     */
    private boolean isInKitFilterInventory() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            return false;
        }
        
        // Check if the current screen is a AbstractContainerScreen (inventory-like screen)
        if (!(client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen)) {
            return false;
        }
        
        // Get the screen title to check if it's a Kit Filter relevant inventory
        net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> handledScreen = 
            (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) client.gui.screen();
        
        String title = handledScreen.getTitle().getString();
        
        // Remove Minecraft formatting codes and Unicode characters for comparison
        String cleanTitle = title.replaceAll("§[0-9a-fk-or]", "")
                               .replaceAll("[\\u3400-\\u4DBF]", "");
        
        // Check if the clean title contains Kit Filter relevant inventory names
        // (same logic as KitFilterUtility.isRelevantInventory())
        return cleanTitle.contains("Baupläne [Waffen]") || cleanTitle.contains("Blueprints [Weapons]") ||
               cleanTitle.contains("Baupläne [Rüstung]") || cleanTitle.contains("Blueprints [Armor]") ||
               cleanTitle.contains("Baupläne [Werkzeuge]") || cleanTitle.contains("Blueprints [Tools]") ||
               cleanTitle.contains("Bauplan [Shop]") || cleanTitle.contains("Blueprint Store") ||
               cleanTitle.contains("Favorisierte [Rüstungsbaupläne]") || cleanTitle.contains("Favorited [Armor Blueprints]") ||
               cleanTitle.contains("Favorisierte [Waffenbaupläne]") || cleanTitle.contains("Favorited [Weapon Blueprints]") ||
               cleanTitle.contains("Favorisierte [Werkzeugbaupläne]") || cleanTitle.contains("Favorited [Tools Blueprints]") ||
               cleanTitle.contains("CACTUS_CLICKER.blueprints.favorites.title.tools");
    }
    
    /**
     * Check if the player is currently in a floor dimension
     */
    private boolean isInFloorDimension() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return false;
        }
        
        // Check if the player is in a floor dimension by checking the dimension identifier
        String dimensionId = client.level.dimension().identifier().toString();
        
        // Floor dimensions typically have "floor" in their identifier
        return dimensionId.contains("floor") || dimensionId.contains("dungeon");
    }
    
    /**
     * Check if the player is currently in the "Machtkristalle Verbessern" inventory
     */
    private boolean isInMkLevelInventory() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            return false;
        }
        
        // Check if the current screen is a AbstractContainerScreen (inventory-like screen)
        if (!(client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen)) {
            return false;
        }
        
        // Get the screen title to check if it's the MkLevel inventory
        net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> handledScreen = 
            (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) client.gui.screen();
        
        String title = handledScreen.getTitle().getString();
        
        // Check if the title contains "Machtkristalle Verbessern" or the Glyph "㮌" (Essence Harvester UI)
        return ZeichenUtility.isMkLevelInventoryTitle(
                net.felix.utilities.Aincraft.information.tooltip.TooltipTextCleaner.getPlainTextFromText(handledScreen.getTitle()),
                title);
    }
    
    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractTransparentBackground(GuiGraphicsExtractor context) {
    }

    @Override
    protected void init() {
        clearWidgets();
        super.init();
        transparencySlider = null;
        doneButton = null;
        resetButton = null;
        overlayButton = null;

        // Title
        titleWidget = new StringWidget(
            ModTexts.text("cclive.f6.title"),
            font
        );
        int buttonHeight = UiTheme.BUTTON_HEIGHT;
        int buttonWidth = 80;
        int buttonSpacing = 10;
        int magnetSize = 20;
        int resetTextW = font.width(ModTexts.text("cclive.f6.reset_all")) + 14;
        int resetWidth = width >= 520 ? Math.max(buttonWidth, Math.min(112, resetTextW)) : buttonWidth;
        int totalButtonsWidth = 3 * buttonWidth + resetWidth + 4 * buttonSpacing + magnetSize;
        int startX = Math.max(0, (width - totalButtonsWidth) / 2);
        boolean buttonsOnTop = CCLiveUtilitiesConfig.HANDLER.instance().f6ButtonPlace != F6ButtonPlace.BOTTOM;
        int buttonY = buttonsOnTop ? 5 : Math.max(5, height - 30);
        int titleY = 5;
        if (editorButtonsVisible) {
            int gap = 4;
            int sliderWidth = 118;
            int sliderHeight = 28;
            int sliderX = startX - gap - sliderWidth;
            if (sliderX < 2) {
                sliderX = 2;
                int needed = sliderX + sliderWidth + gap;
                if (startX < needed) {
                    startX = needed;
                }
                if (startX + totalButtonsWidth > width - 2) {
                    buttonSpacing = 4;
                    int available = Math.max(0, width - 2 - needed);
                    buttonWidth = Math.max(32, (available - 4 * buttonSpacing - magnetSize) / 4);
                    resetWidth = buttonWidth;
                    totalButtonsWidth = 4 * buttonWidth + 4 * buttonSpacing + magnetSize;
                    startX = needed;
                }
            }
            int sliderY = buttonsOnTop ? 5 : Math.max(5, buttonY - (sliderHeight - buttonHeight) / 2);
            transparencySlider = new F6TransparencySlider(sliderX, sliderY, sliderWidth, sliderHeight);
            addRenderableWidget(transparencySlider);
            if (buttonsOnTop) {
                titleY = Math.max(5 + buttonHeight, 5 + sliderHeight) + 5;
            }
        }
        titleWidget.setPosition(width / 2 - titleWidget.getWidth() / 2, titleY);
        addRenderableWidget(titleWidget);

        if (editorButtonsVisible) {
            // Done Button
            doneButton = new UiButton(startX, buttonY, buttonWidth, buttonHeight,
                ModTexts.text("cclive.f6.done"), UiButton.Variant.PRIMARY, this::onClose);
            addRenderableWidget(doneButton);

            // NPC Alerts Button
            UiButton npcAlertsButton = new UiButton(
                startX + buttonWidth + buttonSpacing, buttonY, buttonWidth, buttonHeight,
                ModTexts.text("cclive.f6.npc_alerts"), UiButton.Variant.NORMAL, () -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null) {
                        client.gui.setScreen(new net.felix.utilities.Overall.npcalerts.ui.NpcAlertsSettingsScreen(this));
                    }
                });
            addRenderableWidget(npcAlertsButton);

            // Overlay Button
            overlayButton = new UiButton(
                startX + 2 * (buttonWidth + buttonSpacing), buttonY, buttonWidth, buttonHeight,
                ModTexts.text("cclive.f6.overlay"), UiButton.Variant.NORMAL, () -> {
                    overlayListPanel.setOpen(!overlayListPanel.isOpen());
                    overlayListPanel.syncLayout(width, height, detailPanelOpen());
                });
            addRenderableWidget(overlayButton);

            // Reset Button
            resetButton = new UiButton(
                startX + 3 * (buttonWidth + buttonSpacing), buttonY, resetWidth, buttonHeight,
                ModTexts.text("cclive.f6.reset_all"), UiButton.Variant.NORMAL, this::resetAllOverlays);
            addRenderableWidget(resetButton);
            int magnetX = startX + 3 * (buttonWidth + buttonSpacing) + resetWidth + buttonSpacing;
            addRenderableWidget(new OverlayMagnetButton(magnetX, buttonY));
        }

        overlayListPanel.attachWidgets(font, width, height, this::buildOverlayListEntries,
            this::onToggleOverlayEntry, this::addWidget, this::removeWidget);
        overlayListPanel.setHost(this);
        boolean openedPendingDetail = false;
        if (pendingDetailOverlayKey != null) {
            String targetKey = pendingDetailOverlayKey;
            pendingDetailOverlayKey = null;
            for (OverlayListPanel.Entry entry : buildOverlayListEntries()) {
                if (entry.overlay() != null && targetKey.equals(overlayKey(entry.overlay()))) {
                    if (entry.hasDetails()) {
                        openDetailPanelForEntry(entry);
                        openedPendingDetail = true;
                    }
                    break;
                }
            }
        }
        overlayListPanel.syncLayout(width, height, detailPanelOpen());
        if (activeDetailPanel != null && !openedPendingDetail) {
            activeDetailPanel.rebuild(font);
        }
    }
    
    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        F6MenuBackground.setSuppressUnderlyingDim(true);
        try {
            // The config page would hide the game and the overlays behind the editor.
            if (previousScreen != null && !(previousScreen instanceof UiConfigScreen)) {
                previousScreen.extractRenderState(context, mouseX, mouseY, delta);
            }
        } finally {
            F6MenuBackground.setSuppressUnderlyingDim(false);
        }

        context.fill(0, 0, width, height, CCLiveUtilitiesConfig.f6MenuBackgroundColor());
        OverlayDockLayout.syncEditor(overlays, width, height);
        updateSnapOffer();

        // Render all overlays in edit mode
        for (DraggableOverlay overlay : overlays) {
            if (overlay.isDrawnInEditor()) {
                overlay.renderInEditMode(context, mouseX, mouseY, delta);
                
                // Render resize handle and reset handle if hovering over the overlay
                if (overlay.isHovered(mouseX, mouseY)) {
                    renderResizeHandle(context, overlay, mouseX, mouseY);
                    renderResetHandle(context, overlay, mouseX, mouseY);
                }
            }
        }
        renderGuideLines(context);
        renderSelectionAndGroupOutline(context, mouseX, mouseY);
        renderDockMarkers(context);
        
        // Render instructions collapsible panel
        renderInstructions(context, mouseX, mouseY);
        
        // Render buttons and title
        super.extractRenderState(context, mouseX, mouseY, delta);
        
        // Render overlay settings panel and detail panel on top
        if (overlayListPanel.isOpen()) {
            overlayListPanel.render(context, font, width, height, mouseX, mouseY, delta, buildOverlayListEntries());
        }
        if (activeDetailPanel != null) {
            activeDetailPanel.render(context, font, width, height, mouseX, mouseY, delta);
        }
        if (!settingsUiOpen()) {
            renderOverlayHandleTooltips(context, mouseX, mouseY);
        }
    }
    
    private void renderOverlayHandleTooltips(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        for (int i = overlays.size() - 1; i >= 0; i--) {
            DraggableOverlay overlay = overlays.get(i);
            if (!overlay.isDrawnInEditor()) {
                continue;
            }
            
            if (isOverlayResetHandle(mouseX, mouseY, overlay)) {
                context.setComponentTooltipForNextFrame(font, List.of(ModTexts.text("cclive.f6.tooltip.reset_size")), mouseX, mouseY);
                return;
            }
            if (isOverlayResizeHandle(mouseX, mouseY, overlay)) {
                context.setComponentTooltipForNextFrame(font, List.of(ModTexts.text("cclive.f6.tooltip.resize")), mouseX, mouseY);
                return;
            }
        }
    }
    
    private boolean isOverlayResizeHandle(int mouseX, int mouseY, DraggableOverlay overlay) {
        int handleSize = 10;
        int x = overlay.getX() + OverlayDockLayout.shownWidth(overlay) - handleSize;
        int y = overlay.getY() + OverlayDockLayout.shownHeight(overlay) - handleSize;
        return mouseX >= x && mouseX <= x + handleSize && mouseY >= y && mouseY <= y + handleSize;
    }
    
    private boolean isOverlayResetHandle(int mouseX, int mouseY, DraggableOverlay overlay) {
        int handleSize = 10;
        int x = overlay.getX() + OverlayDockLayout.shownWidth(overlay) - handleSize;
        int y = overlay.getY();
        return mouseX >= x && mouseX <= x + handleSize && mouseY >= y && mouseY <= y + handleSize;
    }
    
    private void renderResizeHandle(GuiGraphicsExtractor context, DraggableOverlay overlay, int mouseX, int mouseY) {
        int handleSize = 10;
        int x = overlay.getX() + OverlayDockLayout.shownWidth(overlay) - handleSize;
        int y = overlay.getY() + OverlayDockLayout.shownHeight(overlay) - handleSize;
        boolean hovered = isOverlayResizeHandle(mouseX, mouseY, overlay);

        context.fill(x, y, x + handleSize, y + handleSize, hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, handleSize, handleSize, hovered ? UiTheme.ACCENT : UiTheme.BORDER);

        // Draw diagonal arrow from top-left to bottom-right
        int arrowLength = handleSize - 4;
        for (int i = 0; i < arrowLength; i++) {
            int px = x + 2 + i;
            int py = y + 2 + i;
            if (px < x + handleSize - 1 && py < y + handleSize - 1) {
                context.fill(px, py, px + 1, py + 1, UiTheme.TEXT);
            }
        }

        // Bottom-right corner arrowhead
        context.fill(x + handleSize - 3, y + handleSize - 2, x + handleSize - 1, y + handleSize - 1, UiTheme.TEXT);
        context.fill(x + handleSize - 2, y + handleSize - 3, x + handleSize - 1, y + handleSize - 2, UiTheme.TEXT);

        // Top-left corner arrowhead
        context.fill(x + 1, y + 1, x + 3, y + 2, UiTheme.TEXT);
        context.fill(x + 1, y + 2, x + 2, y + 3, UiTheme.TEXT);
    }
    
    private void renderResetHandle(GuiGraphicsExtractor context, DraggableOverlay overlay, int mouseX, int mouseY) {
        int handleSize = 10;
        int x = overlay.getX() + OverlayDockLayout.shownWidth(overlay) - handleSize;
        int y = overlay.getY();
        boolean hovered = isOverlayResetHandle(mouseX, mouseY, overlay);

        context.fill(x, y, x + handleSize, y + handleSize, hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, handleSize, handleSize, hovered ? UiTheme.ACCENT : UiTheme.BORDER);
        
        // Draw "<-" text (scaled down to fit better, centered)
        float scale = 0.7f;
        String arrowText = "<-";
        int textWidth = font.width(arrowText);
        int textHeight = font.lineHeight;
        
        // Calculate centered position (accounting for scale)
        float scaledTextWidth = textWidth * scale;
        float scaledTextHeight = textHeight * scale;
        float textX = x + (handleSize - scaledTextWidth) / 2.0f;
        float textY = y + (handleSize - scaledTextHeight) / 2.0f;
        
        Matrix3x2fStack matrices = context.pose();
        matrices.pushMatrix();
        matrices.translate(textX, textY);
        matrices.scale(scale, scale);
        context.text(font, arrowText, 0, 0, UiTheme.TEXT, false);
        matrices.popMatrix();
    }

    private String[] instructionLines() {
        return new String[] {
            ModTexts.get("cclive.f6.instruction.move"),
            ModTexts.get("cclive.f6.instruction.resize"),
            ModTexts.get("cclive.f6.instruction.nudge"),
            ModTexts.get("cclive.f6.instruction.group"),
            ModTexts.get("cclive.f6.instruction.group_resize"),
            ModTexts.get("cclive.f6.instruction.undo"),
            ModTexts.get("cclive.f6.instruction.guides"),
            ModTexts.get("cclive.f6.instruction.close"),
            ModTexts.get("cclive.f6.instruction.buttons")
        };
    }

    private int[] instructionsBoxBounds(String[] lines) {
        String title = ModTexts.get("cclive.f6.controls");
        int maxW = font.width(title) + 18;
        if (instructionsExpanded) {
            for (String line : lines) {
                maxW = Math.max(maxW, font.width(line));
            }
        }
        int panelW = Math.min(Math.max(40, width - 16), Math.max(88, maxW + UiTheme.PADDING * 2));
        int panelH = instructionsExpanded
            ? INSTRUCTIONS_HEADER_HEIGHT + UiTheme.PADDING + lines.length * INSTRUCTIONS_LINE_HEIGHT + UiTheme.PADDING
            : INSTRUCTIONS_HEADER_HEIGHT;
        boolean buttonsOnTop = CCLiveUtilitiesConfig.HANDLER.instance().f6ButtonPlace != F6ButtonPlace.BOTTOM;
        int bottomY = (!buttonsOnTop && editorButtonsVisible && width < 520) ? height - 36 : height - UiTheme.PADDING;
        int x = UiTheme.PADDING;
        int y = Math.max(UiTheme.PADDING, bottomY - panelH);
        return new int[] { x, y, panelW, panelH };
    }

    private void renderInstructions(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        String[] lines = instructionLines();
        int[] bounds = instructionsBoxBounds(lines);
        int x = bounds[0];
        int y = bounds[1];
        int w = bounds[2];
        int h = bounds[3];

        boolean headerHovered = !settingsUiOpen()
            && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + INSTRUCTIONS_HEADER_HEIGHT;
        context.fill(x, y, x + w, y + h, UiTheme.PANEL);
        context.fill(x + 1, y + 1, x + w - 1, y + INSTRUCTIONS_HEADER_HEIGHT,
            headerHovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, w, h, UiTheme.BORDER);
        if (instructionsExpanded) {
            context.fill(x + 1, y + INSTRUCTIONS_HEADER_HEIGHT - 1, x + w - 1, y + INSTRUCTIONS_HEADER_HEIGHT, UiTheme.BORDER);
        }

        String title = ModTexts.get("cclive.f6.controls");
        String indicator = instructionsExpanded ? "-" : "+";
        int textY = y + (INSTRUCTIONS_HEADER_HEIGHT - font.lineHeight) / 2;
        int maxTitleW = Math.max(0, w - UiTheme.PADDING * 2 - font.width(indicator) - UiTheme.GAP);
        context.text(font, font.plainSubstrByWidth(title, maxTitleW), x + UiTheme.PADDING, textY, UiTheme.TEXT, false);
        context.text(font, indicator, x + w - UiTheme.PADDING - font.width(indicator), textY, UiTheme.TEXT_MUTED, false);

        if (!instructionsExpanded) {
            return;
        }
        int lineY = y + INSTRUCTIONS_HEADER_HEIGHT + UiTheme.PADDING;
        int maxLineW = Math.max(0, w - UiTheme.PADDING * 2);
        for (String line : lines) {
            context.text(font, font.plainSubstrByWidth(line, maxLineW), x + UiTheme.PADDING, lineY, UiTheme.TEXT_MUTED, false);
            lineY += INSTRUCTIONS_LINE_HEIGHT;
        }
    }

    private boolean handleInstructionsClick(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        int[] bounds = instructionsBoxBounds(instructionLines());
        int x = bounds[0];
        int y = bounds[1];
        int w = bounds[2];
        int h = bounds[3];
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            return false;
        }
        if (mouseY < y + INSTRUCTIONS_HEADER_HEIGHT) {
            instructionsExpanded = !instructionsExpanded;
        }
        return true;
    }

    private boolean isShiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    private boolean isAltDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LALT)
                || InputConstants.isKeyDown(InputConstants.KEY_RALT);
    }

    private static boolean hasShiftModifier(int modifiers) {
        return (modifiers & InputConstants.MOD_SHIFT) != 0;
    }

    private static boolean hasControlModifier(int modifiers) {
        return (modifiers & InputConstants.MOD_CONTROL) != 0;
    }

    private boolean settingsUiOpen() {
        return overlayListPanel.isOpen() || activeDetailPanel != null;
    }

    private boolean detailPanelOpen() {
        return activeDetailPanel != null;
    }

    private void clearActiveDetailPanel() {
        activeDetailPanel = null;
        DetailKeybindActions.abort();
        overlayListPanel.syncLayout(width, height, false);
    }

    private void clearGestureState() {
        draggingOverlay = null;
        resizingOverlay = null;
        snapOffer = null;
        dragGuideSnap = null;
        gestureBefore = null;
        groupDragging = false;
        dragGroupMembers = List.of();
        dragGroupStartBounds = null;
        groupResizing = false;
        resizeGroupMembers = List.of();
        resizeGroupRoot = null;
        OverlayDockLayout.clearEditorDragSkip();
    }

    private OverlayGroupGeometry.Bounds boundsOf(DraggableOverlay overlay) {
        return new OverlayGroupGeometry.Bounds(overlay.getX(), overlay.getY(),
                OverlayDockLayout.shownWidth(overlay), OverlayDockLayout.shownHeight(overlay));
    }

    public static String overlayKey(DraggableOverlay overlay) {
        String id = overlay.dockId();
        if (id != null && !id.isBlank()) {
            return id;
        }
        return overlay.getClass().getName() + ":" + overlay.getOverlayName();
    }

    private DraggableOverlay findOverlayByKey(String key) {
        for (DraggableOverlay overlay : overlays) {
            if (key.equals(overlayKey(overlay))) {
                return overlay;
            }
        }
        return null;
    }

    private OverlayUndoStack.Snapshot captureSnapshot() {
        Map<String, OverlayUndoStack.OverlayState> states = new LinkedHashMap<>();
        for (DraggableOverlay overlay : overlays) {
            states.put(overlayKey(overlay),
                    new OverlayUndoStack.OverlayState(overlay.undockedX(), overlay.undockedY(), overlay.getScale()));
        }
        return new OverlayUndoStack.Snapshot(states, OverlayDockStore.links());
    }

    private void pushUndo(OverlayUndoStack.Snapshot before) {
        if (before != null) {
            undoStack.push(before, captureSnapshot());
        }
    }

    private void restoreSnapshot(OverlayUndoStack.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        // Restore scales first because side-dependent positions can depend on scale.
        for (DraggableOverlay overlay : overlays) {
            OverlayUndoStack.OverlayState state = snapshot.overlays().get(overlayKey(overlay));
            if (state != null && Float.isFinite(state.scale())
                    && Float.compare(state.scale(), overlay.getScale()) != 0) {
                overlay.setScale(state.scale());
            }
        }
        for (DraggableOverlay overlay : overlays) {
            OverlayUndoStack.OverlayState state = snapshot.overlays().get(overlayKey(overlay));
            if (state != null
                    && (state.undockedX() != overlay.undockedX() || state.undockedY() != overlay.undockedY())) {
                overlay.setPosition(state.undockedX(), state.undockedY());
            }
        }
        OverlayDockStore.replaceAll(snapshot.links());
        OverlayDockLayout.invalidate();
        OverlayDockLayout.syncEditor(overlays, width, height);
        CCLiveUtilitiesConfig.HANDLER.save();
    }

    private boolean handleUndoRedo(net.minecraft.client.input.KeyEvent event) {
        if (draggingOverlay != null || resizingOverlay != null || DetailKeybindCapture.blocksModHotkeys()
                || settingsUiOpen() || getFocused() instanceof net.minecraft.client.gui.components.EditBox
                || (transparencySlider != null && getFocused() == transparencySlider)) {
            return false;
        }
        if (!hasControlModifier(event.modifiers())) {
            return false;
        }
        // key() is the physical US key; shortcutKey() follows the keyboard layout (QWERTZ swaps Y and Z).
        int keyCode = event.shortcutKey();
        boolean shift = hasShiftModifier(event.modifiers());
        if (keyCode == 'z' && !shift) {
            restoreSnapshot(undoStack.undo(captureSnapshot()));
            return true;
        }
        if (keyCode == 'y' || (keyCode == 'z' && shift)) {
            restoreSnapshot(undoStack.redo(captureSnapshot()));
            return true;
        }
        return false;
    }

    private Set<String> groupIds(DraggableOverlay root) {
        if (root == null) {
            return Set.of();
        }
        return OverlayGroupGeometry.component(root.dockId(), OverlayDockStore.links());
    }

    private List<GroupMember> groupMembers(DraggableOverlay root) {
        if (root == null || root.dockId() == null || root.dockId().isBlank()) {
            return List.of();
        }
        List<OverlayGroupGeometry.Member> candidates = new ArrayList<>();
        Map<String, DraggableOverlay> byId = new LinkedHashMap<>();
        for (DraggableOverlay overlay : overlays) {
            String id = overlay.dockId();
            if (id == null || id.isBlank()) {
                continue;
            }
            byId.put(id, overlay);
            candidates.add(new OverlayGroupGeometry.Member(
                    id,
                    overlay.getX(),
                    overlay.getY(),
                    OverlayDockLayout.shownWidth(overlay),
                    OverlayDockLayout.shownHeight(overlay),
                    overlay.isDrawnInEditor()));
        }
        List<OverlayGroupGeometry.Member> drawn = OverlayGroupGeometry.group(
                root.dockId(), candidates, OverlayDockStore.links());
        List<GroupMember> members = new ArrayList<>(drawn.size());
        for (OverlayGroupGeometry.Member member : drawn) {
            DraggableOverlay overlay = byId.get(member.id());
            if (overlay != null) {
                members.add(new GroupMember(overlay, member));
            }
        }
        return members;
    }

    private GroupMember findGroupRoot(DraggableOverlay fallback, List<GroupMember> members) {
        Set<String> drawnIds = new HashSet<>();
        for (GroupMember member : members) {
            drawnIds.add(member.geometry().id());
        }
        String rootId = OverlayGroupGeometry.groupRootId(fallback.dockId(), drawnIds, OverlayDockStore.links());
        for (GroupMember member : members) {
            if (member.geometry().id().equals(rootId)) {
                return member;
            }
        }
        for (GroupMember member : members) {
            if (member.overlay() == fallback) {
                return member;
            }
        }
        return members.get(0);
    }

    private OverlayGroupGeometry.Bounds unionOf(List<GroupMember> members) {
        List<OverlayGroupGeometry.Member> records = new ArrayList<>(members.size());
        for (GroupMember member : members) {
            records.add(member.geometry());
        }
        return OverlayGroupGeometry.union(records);
    }

    private List<OverlayGroupGeometry.Bounds> otherBounds(DraggableOverlay movingOverlay, Set<String> excludedIds) {
        List<OverlayGroupGeometry.Bounds> others = new ArrayList<>();
        for (DraggableOverlay overlay : overlays) {
            if (overlay == movingOverlay || !overlay.isDrawnInEditor()) {
                continue;
            }
            String id = overlay.dockId();
            if (id != null && excludedIds != null && excludedIds.contains(id)) {
                continue;
            }
            others.add(boundsOf(overlay));
        }
        return others;
    }

    private OverlayDockSnap.Candidate dockCandidate(int x, int y) {
        if (isAltDown() || !dragDetached || !OverlayDockStore.isMagnetEnabled() || draggingOverlay == null) {
            return null;
        }
        String id = draggingOverlay.dockId();
        if (id == null || id.isBlank()) {
            return null;
        }
        return OverlayDockSnap.findBest(id,
                new OverlayDockRect(x, y, OverlayDockLayout.shownWidth(draggingOverlay),
                        OverlayDockLayout.shownHeight(draggingOverlay)),
                snapParticipants(id), snapOffer, true, OverlayDockStore.links(), width, height);
    }

    private void applyGroupDrag(int mouseX, int mouseY, Set<String> ids) {
        int rawRootX = mouseX - dragOffsetX;
        int rawRootY = mouseY - dragOffsetY;
        int rawDx = rawRootX - dragStartX;
        int rawDy = rawRootY - dragStartY;
        dragRawX = rawRootX;
        dragRawY = rawRootY;
        dragGuideSnap = null;

        OverlayGroupGeometry.Delta delta = OverlayGroupGeometry.clampDelta(
                dragGroupStartBounds, new OverlayGroupGeometry.Delta(rawDx, rawDy), width, height);
        if (!isAltDown() && dragGroupStartBounds != null) {
            OverlayGroupGeometry.Bounds moving = dragGroupStartBounds.withPos(
                    dragGroupStartBounds.x() + rawDx, dragGroupStartBounds.y() + rawDy);
            OverlayGroupGeometry.Snap snap = OverlayGroupGeometry.snap(
                    moving, otherBounds(draggingOverlay, ids), width, height);
            if (snap.hasVertical() || snap.hasHorizontal()) {
                delta = OverlayGroupGeometry.clampDelta(dragGroupStartBounds,
                        new OverlayGroupGeometry.Delta(rawDx + snap.dx(), rawDy + snap.dy()), width, height);
                OverlayGroupGeometry.Bounds finalBounds = dragGroupStartBounds.withPos(
                        dragGroupStartBounds.x() + delta.dx(), dragGroupStartBounds.y() + delta.dy());
                OverlayGroupGeometry.Snap filtered = OverlayGroupGeometry.filterClampedGuides(
                        snap, moving, finalBounds);
                if (filtered.hasVertical() || filtered.hasHorizontal()) {
                    dragGuideSnap = filtered;
                }
            }
        }

        for (GroupMember member : dragGroupMembers) {
            DraggableOverlay overlay = member.overlay();
            if (overlay.allowsMove() && canDragOverlay(overlay)) {
                overlay.setPosition(member.geometry().x() + delta.dx(), member.geometry().y() + delta.dy());
            }
        }
        OverlayDockLayout.invalidatePositions();
    }

    /** Matches the size of a directly linked widget when close; the dimension of the shared edge comes first. */
    private boolean snapSizeToLinked(DraggableOverlay overlay) {
        String id = overlay.dockId();
        if (isAltDown() || id == null || id.isBlank() || !OverlayDockStore.isMagnetEnabled()) {
            return false;
        }
        List<Integer> widths = new ArrayList<>();
        List<Integer> heights = new ArrayList<>();
        boolean widthFirst = false;
        for (OverlayDockLink link : OverlayDockStore.links()) {
            if (link == null || !(id.equals(link.attachedId) || id.equals(link.anchorId))) {
                continue;
            }
            DraggableOverlay other = overlayByDockId(id.equals(link.attachedId) ? link.anchorId : link.attachedId);
            if (other == null || !other.isDrawnInEditor()) {
                continue;
            }
            widths.add(other.getWidth());
            heights.add(other.getHeight());
            widthFirst |= link.side == OverlayDockSide.TOP || link.side == OverlayDockSide.BOTTOM;
        }
        return snapSize(overlay, widthFirst, widthFirst ? widths : heights)
                || snapSize(overlay, !widthFirst, widthFirst ? heights : widths);
    }

    private static boolean snapSize(DraggableOverlay overlay, boolean isWidth, List<Integer> targets) {
        int size = isWidth ? overlay.getWidth() : overlay.getHeight();
        int target = OverlayGroupGeometry.snapSize(size, targets);
        if (target <= 0) {
            return false;
        }
        if (size == target) {
            return true;
        }
        float scale = overlay.getScale();
        if (!Float.isFinite(scale) || size <= 0) {
            overlay.setSize(isWidth ? target : overlay.getWidth(), isWidth ? overlay.getHeight() : target);
            return (isWidth ? overlay.getWidth() : overlay.getHeight()) == target;
        }
        // Widgets round their scaled size differently, so probe around the ideal scale.
        for (int step = 0; step <= 12; step++) {
            float offset = ((step + 1) / 2) * 0.25f * (step % 2 == 0 ? -1 : 1);
            overlay.setScale(scale * (target + offset) / size);
            if ((isWidth ? overlay.getWidth() : overlay.getHeight()) == target) {
                return true;
            }
        }
        overlay.setScale(scale);
        return false;
    }

    private boolean applyGroupResize(int newWidth, int newHeight) {
        if (resizingOverlay == null || resizeGroupRoot == null) {
            return false;
        }
        resizingOverlay.setSize(newWidth, newHeight);
        float targetScale = resizingOverlay.getScale();
        if (!Float.isFinite(targetScale)) {
            return false;
        }
        for (GroupMember member : resizeGroupMembers) {
            DraggableOverlay overlay = member.overlay();
            if (overlay != resizingOverlay && Float.isFinite(overlay.getScale())) {
                overlay.setScale(targetScale);
            }
        }

        // Compute every frame from the group root's gesture-start geometry, then clamp once.
        OverlayGroupGeometry.Member startRoot = resizeGroupRoot.geometry();
        int rootNewW = Math.max(1, resizeGroupRoot.overlay().getWidth());
        int rootNewH = Math.max(1, resizeGroupRoot.overlay().getHeight());
        int rootNewX = startRoot.x();
        int rootNewY = startRoot.y();
        if (!(resizeGroupRoot.overlay() instanceof MkLevelDraggableOverlay) && startRoot.x() >= width / 2) {
            int rightEdgeBefore = startRoot.x() + startRoot.w();
            rootNewX = rightEdgeBefore - rootNewW;
        }

        Map<String, OverlayDockRect> rects = new LinkedHashMap<>();
        for (GroupMember member : resizeGroupMembers) {
            DraggableOverlay overlay = member.overlay();
            String id = overlay.dockId();
            if (id == null) {
                continue;
            }
            int w = Math.max(1, overlay.getWidth());
            int h = Math.max(1, overlay.getHeight());
            if (overlay == resizeGroupRoot.overlay()) {
                rects.put(id, new OverlayDockRect(rootNewX, rootNewY, w, h));
            } else {
                rects.put(id, new OverlayDockRect(member.geometry().x(), member.geometry().y(), w, h));
            }
        }

        List<OverlayDockLink> links = OverlayDockStore.links();
        Set<String> placedFromRoot = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        String rootId = resizeGroupRoot.overlay().dockId();
        if (rootId != null && rects.containsKey(rootId)) {
            placedFromRoot.add(rootId);
            queue.add(rootId);
        }
        while (!queue.isEmpty()) {
            String anchorId = queue.removeFirst();
            OverlayDockRect anchorRect = rects.get(anchorId);
            for (OverlayDockLink link : links) {
                if (link != null && link.isStructural() && anchorId.equals(link.anchorId)
                        && rects.containsKey(link.attachedId) && placedFromRoot.add(link.attachedId)) {
                    rects.put(link.attachedId, OverlayDockEngine.placeAttached(
                            anchorRect, rects.get(link.attachedId), link));
                    queue.addLast(link.attachedId);
                }
            }
        }

        List<OverlayGroupGeometry.Member> resizedMembers = new ArrayList<>(rects.size());
        for (Map.Entry<String, OverlayDockRect> entry : rects.entrySet()) {
            OverlayDockRect rect = entry.getValue();
            resizedMembers.add(new OverlayGroupGeometry.Member(
                    entry.getKey(), rect.x(), rect.y(), rect.w(), rect.h(), true));
        }
        OverlayGroupGeometry.Bounds union = OverlayGroupGeometry.union(resizedMembers);
        OverlayGroupGeometry.Delta clamp = OverlayGroupGeometry.clampDelta(
                union, OverlayGroupGeometry.Delta.NONE, width, height);

        if (resizeGroupRoot.overlay().allowsMove() && canDragOverlay(resizeGroupRoot.overlay())) {
            resizeGroupRoot.overlay().setPosition(rootNewX + clamp.dx(), rootNewY + clamp.dy());
        }
        for (GroupMember member : resizeGroupMembers) {
            DraggableOverlay overlay = member.overlay();
            String id = overlay.dockId();
            if (overlay != resizeGroupRoot.overlay() && (id == null || !placedFromRoot.contains(id))
                    && overlay.allowsMove() && canDragOverlay(overlay)) {
                overlay.setPosition(member.geometry().x() + clamp.dx(), member.geometry().y() + clamp.dy());
            }
        }

        OverlayDockLayout.invalidatePositions();
        OverlayDockLayout.syncEditor(overlays, width, height);
        return true;
    }

    private void renderGuideLines(GuiGraphicsExtractor context) {
        if (dragGuideSnap == null || draggingOverlay == null) {
            return;
        }
        OverlayGroupGeometry.Guide vertical = dragGuideSnap.vertical();
        if (vertical != null && width > 0) {
            int vx = Math.max(0, Math.min(vertical.position(), width - 1));
            context.fill(vx, Math.max(0, vertical.start()),
                    vx + 1, Math.min(height, vertical.end()), GUIDE_COLOR);
        }
        OverlayGroupGeometry.Guide horizontal = dragGuideSnap.horizontal();
        if (horizontal != null && height > 0) {
            int hy = Math.max(0, Math.min(horizontal.position(), height - 1));
            context.fill(Math.max(0, horizontal.start()), hy,
                    Math.min(width, horizontal.end()), hy + 1, GUIDE_COLOR);
        }
    }

    private void renderSelectionAndGroupOutline(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (selectedOverlay != null && selectedOverlay.isDrawnInEditor()) {
            context.outline(selectedOverlay.getX(), selectedOverlay.getY(),
                    OverlayDockLayout.shownWidth(selectedOverlay),
                    OverlayDockLayout.shownHeight(selectedOverlay), UiTheme.ACCENT);
        }
        List<GroupMember> outlinedMembers = List.of();
        if (groupDragging && draggingOverlay != null) {
            outlinedMembers = dragGroupMembers;
        } else if (groupResizing && resizingOverlay != null) {
            outlinedMembers = resizeGroupMembers;
        } else if (draggingOverlay == null && resizingOverlay == null && !settingsUiOpen() && isShiftDown()) {
            DraggableOverlay hovered = OverlayHitOrder.topmost(overlays,
                    overlay -> overlay.isDrawnInEditor() && overlay.isHovered(mouseX, mouseY));
            if (hovered != null && groupIds(hovered).size() > 1) {
                outlinedMembers = groupMembers(hovered);
            }
        }
        for (GroupMember member : outlinedMembers) {
            DraggableOverlay overlay = member.overlay();
            if (!overlay.isDrawnInEditor()) {
                continue;
            }
            int mx = overlay.getX();
            int my = overlay.getY();
            int mw = OverlayDockLayout.shownWidth(overlay);
            int mh = OverlayDockLayout.shownHeight(overlay);
            context.fill(mx, my, mx + mw, my + mh, GROUP_FILL_COLOR);
            context.outline(mx, my, mw, mh, GUIDE_COLOR);
        }
    }

    private boolean isArrowKey(int keyCode) {
        return keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT
                || keyCode == InputConstants.KEY_UP || keyCode == InputConstants.KEY_DOWN;
    }

    private void startArrowBurst(boolean group) {
        if (selectedOverlay == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Set<String> ids = groupIds(selectedOverlay);
        boolean wantGroup = group && ids.size() > 1;
        if (arrowBurstOpen && (now - arrowBurstLastTime > ARROW_BURST_GAP_MS
                || arrowBurstOverlay != selectedOverlay || arrowBurstGroup != wantGroup)) {
            finishArrowBurst();
        }
        if (arrowBurstOpen) {
            arrowBurstLastTime = now;
            return;
        }
        arrowBurstOpen = true;
        arrowBurstLastTime = now;
        arrowBurstBefore = captureSnapshot();
        arrowBurstOverlay = selectedOverlay;
        arrowBurstGroup = wantGroup;
        arrowBurstDx = 0;
        arrowBurstDy = 0;
        arrowBurstMembers = arrowBurstGroup
                ? groupMembers(arrowBurstOverlay)
                : List.of(new GroupMember(arrowBurstOverlay, new OverlayGroupGeometry.Member(
                        arrowBurstOverlay.dockId(),
                        arrowBurstOverlay.getX(),
                        arrowBurstOverlay.getY(),
                        OverlayDockLayout.shownWidth(arrowBurstOverlay),
                        OverlayDockLayout.shownHeight(arrowBurstOverlay),
                        true)));
        arrowBurstStartBounds = unionOf(arrowBurstMembers);
    }

    private void finishArrowBurst() {
        if (!arrowBurstOpen) {
            return;
        }
        arrowBurstOpen = false;
        for (GroupMember member : arrowBurstMembers) {
            DraggableOverlay overlay = member.overlay();
            if (overlay.allowsMove() && canDragOverlay(overlay)) {
                overlay.savePosition();
            }
        }
        CCLiveUtilitiesConfig.HANDLER.save();
        OverlayUndoStack.Snapshot before = arrowBurstBefore;
        arrowBurstBefore = null;
        arrowBurstMembers = List.of();
        arrowBurstStartBounds = null;
        arrowBurstOverlay = null;
        arrowBurstGroup = false;
        pushUndo(before);
    }

    private void applyArrowNudge() {
        if (arrowBurstStartBounds == null || arrowBurstOverlay == null) {
            return;
        }
        OverlayGroupGeometry.Delta delta = OverlayGroupGeometry.clampDelta(
                arrowBurstStartBounds, new OverlayGroupGeometry.Delta(arrowBurstDx, arrowBurstDy), width, height);
        // Keep the clamped delta so pushing past the screen edge does not build a dead zone.
        arrowBurstDx = delta.dx();
        arrowBurstDy = delta.dy();
        for (GroupMember member : arrowBurstMembers) {
            DraggableOverlay overlay = member.overlay();
            if (overlay.allowsMove() && canDragOverlay(overlay)) {
                overlay.setPosition(member.geometry().x() + delta.dx(), member.geometry().y() + delta.dy());
            }
        }
        if (!arrowBurstGroup) {
            String id = arrowBurstOverlay.dockId();
            if (id != null && !id.isBlank() && OverlayDockStore.involves(id)
                    && OverlayDockLayout.shouldDetach(delta.dx(), delta.dy())) {
                if (OverlayDockStore.removeLinksInvolving(id)) {
                    CCLiveUtilitiesConfig.HANDLER.save();
                }
            }
        }
        OverlayDockLayout.invalidatePositions();
    }

    private boolean handleArrowNudge(net.minecraft.client.input.KeyEvent event) {
        int keyCode = event.key();
        if (!isArrowKey(keyCode) || selectedOverlay == null || !selectedOverlay.isDrawnInEditor()
                || !selectedOverlay.allowsMove() || !canDragOverlay(selectedOverlay)) {
            return false;
        }
        if (settingsUiOpen() || getFocused() instanceof net.minecraft.client.gui.components.EditBox
                || (transparencySlider != null && getFocused() == transparencySlider)) {
            return false;
        }
        int step = hasControlModifier(event.modifiers()) ? 10 : 1;
        int dx = 0;
        int dy = 0;
        if (keyCode == InputConstants.KEY_LEFT) {
            dx = -step;
        } else if (keyCode == InputConstants.KEY_RIGHT) {
            dx = step;
        } else if (keyCode == InputConstants.KEY_UP) {
            dy = -step;
        } else if (keyCode == InputConstants.KEY_DOWN) {
            dy = step;
        } else {
            return false;
        }
        startArrowBurst(hasShiftModifier(event.modifiers()));
        if (arrowBurstOverlay == null) {
            return false;
        }
        arrowBurstDx += dx;
        arrowBurstDy += dy;
        applyArrowNudge();
        return true;
    }
    
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        finishArrowBurst();
        if (activeDetailPanel != null) {
            // A click beside the panel only closes it and never reaches the list or an overlay behind it.
            activeDetailPanel.mouseClicked(event, doubled, font, width, height);
            return true;
        }

        if (overlayListPanel.isOpen()) {
            return overlayListPanel.handleMouseClicked(event, doubled, width, height,
                this::openDetailPanelForEntry,
                () -> clickListWidget(event, doubled));
        }

        if (draggingOverlay != null || resizingOverlay != null) {
            return true;
        }

        if (handleInstructionsClick(mouseX, mouseY, button)) {
            return true;
        }

        if (super.mouseClicked(event, doubled)) {
            return true;
        }

        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            int clickX = (int) mouseX;
            int clickY = (int) mouseY;
            DraggableOverlay top = OverlayHitOrder.topmost(overlays, overlay -> overlay.isDrawnInEditor()
                    && (overlay.isResetArea(clickX, clickY) || overlay.isResizeArea(clickX, clickY) || overlay.isHovered(clickX, clickY)));
            if (top != null) {
                selectedOverlay = top;
                if (top.isResetArea(clickX, clickY)) {
                    OverlayUndoStack.Snapshot before = captureSnapshot();
                    top.resetSizeToDefault();
                    OverlayDockLayout.invalidatePositions();
                    top.savePosition();
                    CCLiveUtilitiesConfig.HANDLER.save();
                    pushUndo(before);
                    return true;
                }
                if (top.isResizeArea(clickX, clickY) && canDragOverlay(top)) {
                    resizingOverlay = top;
                    gestureBefore = captureSnapshot();
                    resizeStartX = clickX;
                    resizeStartY = clickY;
                    resizeStartWidth = top.getWidth();
                    resizeStartHeight = top.getHeight();
                    resizeStartOverlayX = top.getX();
                    groupResizing = hasShiftModifier(event.modifiers()) && Float.isFinite(top.getScale());
                    resizeGroupMembers = List.of();
                    resizeGroupRoot = null;
                    if (groupResizing) {
                        Set<String> ids = groupIds(top);
                        List<GroupMember> members = ids.size() > 1 ? groupMembers(top) : List.of();
                        if (!members.isEmpty()) {
                            resizeGroupMembers = members;
                            resizeGroupRoot = findGroupRoot(top, members);
                        } else {
                            groupResizing = false;
                        }
                    }
                    return true;
                }
                if (top.isHovered(clickX, clickY) && canDragOverlay(top) && top.allowsMove()) {
                    draggingOverlay = top;
                    gestureBefore = captureSnapshot();
                    dragOffsetX = clickX - top.getX();
                    dragOffsetY = clickY - top.getY();
                    dragStartX = top.getX();
                    dragStartY = top.getY();
                    dragRawX = dragStartX;
                    dragRawY = dragStartY;
                    dragGuideSnap = null;
                    dragDetached = top.dockId() == null || top.dockId().isBlank() || !OverlayDockStore.involves(top.dockId());
                    snapOffer = null;
                    groupDragging = false;
                    dragGroupMembers = List.of();
                    dragGroupStartBounds = null;
                    Set<String> ids = groupIds(top);
                    if (hasShiftModifier(event.modifiers()) && ids.size() > 1) {
                        List<GroupMember> members = groupMembers(top);
                        OverlayGroupGeometry.Bounds bounds = unionOf(members);
                        if (bounds != null) {
                            groupDragging = true;
                            dragGroupMembers = members;
                            dragGroupStartBounds = bounds;
                        }
                    }
                    if (!groupDragging && top.dockId() != null && !top.dockId().isBlank()) {
                        OverlayDockLayout.setEditorDragSkip(top.dockId());
                    }
                    return true;
                }
                return true;
            }
            selectedOverlay = null;
        }

        return false;
    }
    
    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        if (activeDetailPanel != null && activeDetailPanel.mouseDragged(event, deltaX, deltaY, width, height)) {
            return true;
        }
        if (overlayListPanel.isOpen() && overlayListPanel.mouseDragged(event, width, height)) {
            return true;
        }
        if (transparencySlider != null && transparencySlider.isDragging()) {
            transparencySlider.mouseDragged(event, deltaX, deltaY);
            return true;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (draggingOverlay != null) {
                // Check if dragging is still allowed (might have changed dimension or opened inventory)
                if (!canDragOverlay(draggingOverlay)) {
                    clearGestureState();
                    return false;
                }
                
                if (groupDragging) {
                    applyGroupDrag((int) mouseX, (int) mouseY, groupIds(draggingOverlay));
                    return true;
                }

                int shownWidth = OverlayDockLayout.shownWidth(draggingOverlay);
                int shownHeight = OverlayDockLayout.shownHeight(draggingOverlay);
                int newX = (int) mouseX - dragOffsetX;
                int newY = (int) mouseY - dragOffsetY;

                // Keep overlay within screen bounds
                newX = Math.max(0, Math.min(newX, width - shownWidth));
                newY = Math.max(0, Math.min(newY, height - shownHeight));
                dragRawX = newX;
                dragRawY = newY;
                dragGuideSnap = null;

                detachIfPulledAway(draggingOverlay, newX, newY);

                int drawX = newX;
                int drawY = newY;
                OverlayDockSnap.Candidate dock = dockCandidate(newX, newY);
                if (dock != null) {
                    // Show the widget where it will dock; the raw mouse position still decides when it lets go.
                    drawX = dock.snappedX();
                    drawY = dock.snappedY();
                } else if (dragDetached && !isAltDown()) {
                    OverlayGroupGeometry.Bounds moving = new OverlayGroupGeometry.Bounds(newX, newY, shownWidth, shownHeight);
                    Set<String> ids = draggingOverlay.dockId() == null ? Set.of() : Set.of(draggingOverlay.dockId());
                    OverlayGroupGeometry.Snap snap = OverlayGroupGeometry.snap(
                            moving, otherBounds(draggingOverlay, ids), width, height);
                    if (snap.hasVertical() || snap.hasHorizontal()) {
                        drawX = Math.max(0, Math.min(newX + snap.dx(), width - shownWidth));
                        drawY = Math.max(0, Math.min(newY + snap.dy(), height - shownHeight));
                        OverlayGroupGeometry.Bounds finalBounds = new OverlayGroupGeometry.Bounds(
                                drawX, drawY, shownWidth, shownHeight);
                        OverlayGroupGeometry.Snap filtered = OverlayGroupGeometry.filterClampedGuides(
                                snap, moving, finalBounds);
                        if (filtered.hasVertical() || filtered.hasHorizontal()) {
                            dragGuideSnap = filtered;
                        }
                    }
                }

                draggingOverlay.setPosition(drawX, drawY);
                OverlayDockLayout.invalidatePositions();
                return true;
            }
            
            if (resizingOverlay != null) {
                // Check if resizing is still allowed (might have changed dimension or opened inventory)
                if (!canDragOverlay(resizingOverlay)) {
                    clearGestureState();
                    return false;
                }
                
                int deltaWidth = (int) mouseX - resizeStartX;
                int deltaHeight = (int) mouseY - resizeStartY;
                
                int newWidth = Math.max(MIN_OVERLAY_RESIZE_WIDTH, resizeStartWidth + deltaWidth);
                int newHeight = Math.max(MIN_OVERLAY_RESIZE_HEIGHT, resizeStartHeight + deltaHeight);

                if (groupResizing && applyGroupResize(newWidth, newHeight)) {
                    return true;
                }
                
                // Setze die neue Größe
                resizingOverlay.setSize(newWidth, newHeight);
                if (snapSizeToLinked(resizingOverlay)) {
                    newWidth = resizingOverlay.getWidth();
                    newHeight = resizingOverlay.getHeight();
                }

                // Berechne die neue Position basierend auf der Bildschirmseite
                Minecraft client = Minecraft.getInstance();
                if (client != null && client.getWindow() != null) {
                    int screenWidth = client.getWindow().getGuiScaledWidth();
                    int screenHeight = client.getWindow().getGuiScaledHeight();
                    int currentY = resizingOverlay.getY();
                    
                    // Prüfe, ob es das MkLevel-Overlay ist (sollte immer von oben links vergrößern)
                    boolean isMkLevelOverlay = resizingOverlay instanceof MkLevelDraggableOverlay;
                    
                    int newX;
                    int newY = currentY;
                    
                    if (isMkLevelOverlay) {
                        // Für MkLevel: Obere linke Ecke immer fixiert
                        newX = resizeStartOverlayX;
                        // Stelle sicher, dass das Overlay nicht aus dem Bildschirm ragt
                        if (newX + newWidth > screenWidth) {
                            newX = screenWidth - newWidth;
                        }
                    } else {
                        // Bestimme ob das Overlay auf der linken oder rechten Seite ist
                        // Verwende die ursprüngliche Position, nicht die aktuelle (die könnte durch getX() falsch berechnet sein)
                        boolean isOnRightSide = resizeStartOverlayX >= screenWidth / 2;
                        
                        if (isOnRightSide) {
                            // Auf der rechten Seite: Rechte Kante fix halten
                            // Berechne die Position der rechten Kante vor dem Resize
                            int rightEdgeBefore = resizeStartOverlayX + resizeStartWidth;
                            // Neue X-Position: Rechte Kante minus neue Breite
                            newX = rightEdgeBefore - newWidth;
                            // Stelle sicher, dass das Overlay nicht aus dem Bildschirm ragt
                            newX = Math.max(0, Math.min(newX, screenWidth - newWidth));
                        } else {
                            // Auf der linken Seite: Linke Kante fix halten (X bleibt gleich)
                            newX = resizeStartOverlayX;
                            // Stelle sicher, dass das Overlay nicht aus dem Bildschirm ragt
                            if (newX + newWidth > screenWidth) {
                                newX = screenWidth - newWidth;
                            }
                        }
                    }
                    
                    // Stelle sicher, dass Y innerhalb der Bildschirmgrenzen bleibt
                    newY = Math.max(0, Math.min(newY, screenHeight - newHeight));
                    
                    // Setze die neue Position
                    resizingOverlay.setPosition(newX, newY);
                }
                
                OverlayDockLayout.invalidatePositions();
                return true;
            }
        }
        
        return super.mouseDragged(event, deltaX, deltaY);
    }
    
    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (activeDetailPanel != null && activeDetailPanel.mouseReleased(event)) {
            return true;
        }
        if (overlayListPanel.isOpen() && overlayListPanel.mouseReleased(event)) {
            return true;
        }
        if (transparencySlider != null && transparencySlider.isDragging()) {
            super.mouseReleased(event);
            transparencySlider.stopDragging();
            CCLiveUtilitiesConfig.HANDLER.save();
            return true;
        }
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (draggingOverlay != null) {
                if (groupDragging) {
                    for (GroupMember member : dragGroupMembers) {
                        if (member.overlay().allowsMove() && canDragOverlay(member.overlay())) {
                            member.overlay().savePosition();
                        }
                    }
                    CCLiveUtilitiesConfig.HANDLER.save();
                } else {
                    commitDock(draggingOverlay);
                    OverlayDockLayout.clearEditorDragSkip();
                    draggingOverlay.savePosition();
                }
                pushUndo(gestureBefore);
                clearGestureState();
                return true;
            }
            
            if (resizingOverlay != null) {
                if (groupResizing) {
                    for (GroupMember member : resizeGroupMembers) {
                        member.overlay().savePosition();
                    }
                    CCLiveUtilitiesConfig.HANDLER.save();
                } else {
                    resizingOverlay.savePosition();
                }
                pushUndo(gestureBefore);
                clearGestureState();
                return true;
            }
        }
        
        return super.mouseReleased(event);
    }
    
    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int keyCode = event.key();
        if (DetailKeybindCapture.blocksModHotkeys()) {
            if (DetailKeybindCapture.isCapturing()) {
                DetailKeybindActions.onKey(keyCode);
            }
            return true;
        }
        if (activeDetailPanel != null) {
            if (activeDetailPanel.handlesFocusedInput()) {
                return activeDetailPanel.keyPressed(event);
            }
            if (keyCode == InputConstants.KEY_ESCAPE) {
                activeDetailPanel.close();
                return true;
            }
            if (activeDetailPanel.keyPressed(event)) {
                return true;
            }
        }
        if (activeDetailPanel == null
                && (event.modifiers() & InputConstants.MOD_CONTROL) != 0
                && (event.modifiers() & InputConstants.MOD_ALT) == 0
                && Character.toLowerCase(event.shortcutKey()) == 'f') {
            overlayListPanel.setOpen(true);
            overlayListPanel.syncLayout(width, height, false);
            overlayListPanel.focusSearch(this::setFocused);
            return true;
        }
        if (overlayListPanel.isOpen() && activeDetailPanel == null) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                overlayListPanel.setOpen(false);
                overlayListPanel.syncLayout(width, height, detailPanelOpen());
                setFocused(null);
                return true;
            }
            if (overlayListPanel.keyPressed(event)) {
                return true;
            }
            if (overlayListPanel.isSearchFocused() || getFocused() instanceof net.minecraft.client.gui.components.EditBox) {
                super.keyPressed(event);
                return true;
            }
            if (super.keyPressed(event)) {
                return true;
            }
        }

        if (keyCode == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }

        if (!isArrowKey(keyCode)) {
            finishArrowBurst();
        }

        if (OverlayEditorUtility.matchesEditorBarKey(event)) {
            editorButtonsVisible = !editorButtonsVisible;
            init();
            return true;
        }

        if (draggingOverlay == null && transparencySlider != null && getFocused() == transparencySlider
                && transparencySlider.keyPressed(event)) {
            CCLiveUtilitiesConfig.HANDLER.save();
            return true;
        }
        
        // Also close with the configured overlay editor key (toggle behavior)
        // Use the same key binding as outside inventories
        if (OverlayEditorUtility.getOverlayEditorKeyMapping() != null) {
            if (OverlayEditorUtility.getOverlayEditorKeyMapping().matches(new net.minecraft.client.input.KeyEvent(keyCode, -1, 0))) {
                onClose();
                return true;
            }
        }

        if (handleUndoRedo(event)) {
            return true;
        }
        
        // Arrow key movement when holding an overlay with left mouse button
        if (draggingOverlay != null) {
            // Check if dragging is still allowed (might have changed dimension or opened inventory)
            if (!canDragOverlay(draggingOverlay)) {
                clearGestureState();
                return false;
            }

            boolean leftMousePressed = Minecraft.getInstance().mouseHandler.isLeftPressed();
            if (isArrowKey(keyCode) && leftMousePressed) {
                int step = hasControlModifier(event.modifiers()) ? 10 : 1;
                int dx = 0;
                int dy = 0;
                if (keyCode == InputConstants.KEY_LEFT) {
                    dx = -step;
                } else if (keyCode == InputConstants.KEY_RIGHT) {
                    dx = step;
                } else if (keyCode == InputConstants.KEY_UP) {
                    dy = -step;
                } else if (keyCode == InputConstants.KEY_DOWN) {
                    dy = step;
                }

                if (groupDragging) {
                    List<OverlayGroupGeometry.Member> current = new ArrayList<>(dragGroupMembers.size());
                    for (GroupMember member : dragGroupMembers) {
                        DraggableOverlay overlay = member.overlay();
                        current.add(new OverlayGroupGeometry.Member(
                                overlay.dockId(),
                                overlay.getX(),
                                overlay.getY(),
                                OverlayDockLayout.shownWidth(overlay),
                                OverlayDockLayout.shownHeight(overlay),
                                overlay.isDrawnInEditor()));
                    }
                    OverlayGroupGeometry.Bounds currentUnion = OverlayGroupGeometry.union(current);
                    OverlayGroupGeometry.Delta clamped = OverlayGroupGeometry.clampDelta(
                            currentUnion, new OverlayGroupGeometry.Delta(dx, dy), width, height);
                    if (clamped.dx() != 0 || clamped.dy() != 0) {
                        int oldRootX = draggingOverlay.getX();
                        int oldRootY = draggingOverlay.getY();
                        for (GroupMember member : dragGroupMembers) {
                            DraggableOverlay overlay = member.overlay();
                            if (overlay.allowsMove() && canDragOverlay(overlay)) {
                                overlay.setPosition(overlay.getX() + clamped.dx(), overlay.getY() + clamped.dy());
                            }
                        }
                        int newRawX = oldRootX + clamped.dx();
                        int newRawY = oldRootY + clamped.dy();
                        dragOffsetX -= (newRawX - dragRawX);
                        dragOffsetY -= (newRawY - dragRawY);
                        dragRawX = newRawX;
                        dragRawY = newRawY;
                        dragGuideSnap = null;
                        OverlayDockLayout.invalidatePositions();
                        OverlayDockLayout.syncEditor(overlays, width, height);
                        return true;
                    }
                } else {
                    int currentX = draggingOverlay.getX();
                    int currentY = draggingOverlay.getY();
                    int newX = Math.max(0, Math.min(currentX + dx, width - OverlayDockLayout.shownWidth(draggingOverlay)));
                    int newY = Math.max(0, Math.min(currentY + dy, height - OverlayDockLayout.shownHeight(draggingOverlay)));
                    if (newX != currentX || newY != currentY) {
                        draggingOverlay.setPosition(newX, newY);
                        dragOffsetX -= (newX - dragRawX);
                        dragOffsetY -= (newY - dragRawY);
                        dragRawX = newX;
                        dragRawY = newY;
                        dragGuideSnap = null;
                        detachIfPulledAway(draggingOverlay, newX, newY);
                        OverlayDockLayout.invalidatePositions();
                        return true;
                    }
                }
            }
        }

        if (draggingOverlay == null && resizingOverlay == null && handleArrowNudge(event)) {
            return true;
        }
        
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (activeDetailPanel != null && vertical != 0
                && activeDetailPanel.mouseScrolled(mouseX, mouseY, vertical, width, height)) {
            return true;
        }
        if (overlayListPanel.isOpen() && vertical != 0
                && overlayListPanel.mouseScrolled(mouseX, mouseY, vertical, width, height)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }
    
    private void updateSnapOffer() {
        OverlayDockSnap.Candidate previous = snapOffer;
        snapOffer = null;
        if (draggingOverlay == null || groupDragging || !dragDetached || isAltDown()
                || !OverlayDockStore.isMagnetEnabled()) {
            return;
        }
        String id = draggingOverlay.dockId();
        if (id == null || id.isBlank()) {
            return;
        }
        snapOffer = OverlayDockSnap.findBest(
                id,
                new OverlayDockRect(dragRawX, dragRawY,
                        OverlayDockLayout.shownWidth(draggingOverlay),
                        OverlayDockLayout.shownHeight(draggingOverlay)),
                snapParticipants(id),
                previous,
                true,
                OverlayDockStore.links(),
                width,
                height);
    }

    private List<OverlayDockSnap.Participant> snapParticipants(String draggedId) {
        List<OverlayDockSnap.Participant> participants = new java.util.ArrayList<>();
        for (DraggableOverlay overlay : overlays) {
            if (overlay == null || !overlay.isDrawnInEditor()) {
                continue;
            }
            String id = overlay.dockId();
            if (id == null || id.isBlank() || id.equals(draggedId)) {
                continue;
            }
            participants.add(new OverlayDockSnap.Participant(id,
                    new OverlayDockRect(overlay.getX(), overlay.getY(), overlay.getWidth(), overlay.getHeight())));
        }
        return participants;
    }

    private void detachIfPulledAway(DraggableOverlay overlay, int x, int y) {
        if (dragDetached || overlay.dockId() == null || overlay.dockId().isBlank()) {
            return;
        }
        if (!OverlayDockLayout.shouldDetach(x - dragStartX, y - dragStartY)) {
            return;
        }
        if (OverlayDockStore.removeLinksInvolving(overlay.dockId())) {
            CCLiveUtilitiesConfig.HANDLER.save();
        }
        dragDetached = true;
    }

    private void commitDock(DraggableOverlay overlay) {
        String id = overlay.dockId();
        if (!dragDetached || isAltDown() || id == null || id.isBlank() || !OverlayDockStore.isMagnetEnabled()) {
            return;
        }
        OverlayDockLayout.syncEditor(overlays, width, height);
        OverlayDockSnap.Candidate fresh = OverlayDockSnap.revalidate(
                id,
                new OverlayDockRect(dragRawX, dragRawY,
                        OverlayDockLayout.shownWidth(overlay),
                        OverlayDockLayout.shownHeight(overlay)),
                snapParticipants(id),
                snapOffer,
                true,
                OverlayDockStore.links(),
                width,
                height);
        if (fresh == null) {
            return;
        }
        overlay.setPosition(fresh.snappedX(), fresh.snappedY());
        OverlayDockStore.setAttachment(fresh.toLink());
    }

    private void renderDockMarkers(GuiGraphicsExtractor context) {
        if (snapOffer != null) {
            drawDockMark(context, snapOffer.dragIconX(), snapOffer.dragIconY(), UiTheme.ACCENT, UiTheme.TEXT);
            drawDockMark(context, snapOffer.anchorIconX(), snapOffer.anchorIconY(), UiTheme.ACCENT, UiTheme.TEXT);
        }
        if (!OverlayDockStore.isMagnetEnabled()) {
            return;
        }
        for (OverlayDockLink link : OverlayDockStore.links()) {
            DraggableOverlay attached = overlayByDockId(link.attachedId);
            DraggableOverlay anchor = overlayByDockId(link.anchorId);
            if (attached == null || anchor == null || !attached.isDrawnInEditor() || !anchor.isDrawnInEditor()) {
                continue;
            }
            int attachedX = attached.getX();
            int attachedY = attached.getY();
            int anchorX = anchor.getX();
            int anchorY = anchor.getY();
            int markX;
            int markY;
            switch (link.side) {
                case BOTTOM -> {
                    markX = (Math.max(attachedX, anchorX) + Math.min(attachedX + attached.getWidth(), anchorX + anchor.getWidth())) / 2;
                    markY = anchorY + anchor.getHeight();
                }
                case TOP -> {
                    markX = (Math.max(attachedX, anchorX) + Math.min(attachedX + attached.getWidth(), anchorX + anchor.getWidth())) / 2;
                    markY = anchorY;
                }
                case RIGHT -> {
                    markX = anchorX + anchor.getWidth();
                    markY = (Math.max(attachedY, anchorY) + Math.min(attachedY + attached.getHeight(), anchorY + anchor.getHeight())) / 2;
                }
                case LEFT -> {
                    markX = anchorX;
                    markY = (Math.max(attachedY, anchorY) + Math.min(attachedY + attached.getHeight(), anchorY + anchor.getHeight())) / 2;
                }
                default -> {
                    continue;
                }
            }
            drawDockMark(context, markX, markY, 0x50202848, 0x60FFFFFF);
        }
    }

    private DraggableOverlay overlayByDockId(String id) {
        for (DraggableOverlay overlay : overlays) {
            if (overlay != null && id.equals(overlay.dockId())) {
                return overlay;
            }
        }
        return null;
    }

    private void drawDockMark(GuiGraphicsExtractor context, int centerX, int centerY, int fill, int outline) {
        int size = 10;
        int x = centerX - size / 2;
        int y = centerY - size / 2;
        context.fill(x, y, x + size, y + size, fill);
        context.outline(x, y, size, size, outline);
        int icon = size - 2;
        Matrix3x2fStack matrices = context.pose();
        matrices.pushMatrix();
        matrices.translate(x + 1, y + 1);
        matrices.scale(icon / 24f, icon / 24f);
        context.blit(RenderPipelines.GUI_TEXTURED, DOCK_MAGNET_ICON, 0, 0, 0.0f, 0.0f, 24, 24, 24, 24);
        matrices.popMatrix();
    }

    private void resetAllOverlays() {
        OverlayUndoStack.Snapshot before = captureSnapshot();
        OverlayDockStore.clearAll();
        OverlayDockLayout.invalidate();
        for (DraggableOverlay overlay : overlays) {
            if (overlay.isConfigEnabled()) {
                overlay.resetToDefault();
                clampOverlayToScreen(overlay);
                overlay.savePosition();
            }
        }
        OverlayDockLayout.syncEditor(overlays, width, height);
        CCLiveUtilitiesConfig.HANDLER.save();
        pushUndo(before);
    }

    private void clampOverlayToScreen(DraggableOverlay overlay) {
        int maxX = Math.max(0, width - OverlayDockLayout.shownWidth(overlay));
        int maxY = Math.max(0, height - OverlayDockLayout.shownHeight(overlay));
        int x = overlay.undockedX();
        int y = overlay.undockedY();
        int clampedX = Math.max(0, Math.min(x, maxX));
        int clampedY = Math.max(0, Math.min(y, maxY));
        if (clampedX != x || clampedY != y) {
            overlay.setPosition(clampedX, clampedY);
        }
    }
    
    @Override
    public void onClose() {
        finishArrowBurst();
        clearGestureState();
        undoStack.clear();
        // Save all overlay positions
        for (DraggableOverlay overlay : overlays) {
            overlay.savePosition();
        }
        
        // Save configuration
        CCLiveUtilitiesConfig.HANDLER.save();
        
        // Reset the overlay editor open status
        OverlayEditorUtility.setOverlayEditorOpen(false);
        OverlayDockLayout.onEditorClosed();
        if (activeDetailPanel != null) {
            activeDetailPanel.close();
        }
        overlayListPanel.setOpen(false);
        
        // Restore the previous screen instead of closing
        Minecraft client = Minecraft.getInstance();
        if (client != null && previousScreen != null) {
            client.gui.setScreen(previousScreen);
        } else {
            super.onClose();
        }
    }
    
    @Override
    public boolean isPauseScreen() {
        return false;
    }
    
    /**
     * Check if the player is currently in a dimension that matches their player name
     */
    private boolean isInPlayerNameDimension() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return false;
        }
        
        String playerName = client.player.getName().getString().toLowerCase();
        String dimensionPath = client.level.dimension().identifier().getPath();
        
        // Check if dimension matches player name (player is in their own dimension)
        return dimensionPath.equals(playerName);
    }
    
    /**
     * Check if the player is currently in the Overworld dimension
     */
    private boolean isInOverworld() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return false;
        }
        
        // Check if the dimension is the Overworld
        return client.level.dimension() == net.minecraft.world.level.Level.OVERWORLD;
    }
    
    /**
     * Check if an inventory screen is currently open
     */
    private boolean isInventoryOpen() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            return false;
        }
        
        // Check if the current screen is an inventory-like screen (AbstractContainerScreen)
        return client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
    }
    
    /**
     * Check if dragging is allowed for the given overlay
     */
    private boolean canDragOverlay(DraggableOverlay overlay) {
        // Mining/Lumberjack overlay can only be dragged in Overworld and not in inventories
        if (overlay instanceof MiningLumberjackDraggableOverlay) {
            return isInOverworld() && !isInventoryOpen();
        }
        // All other overlays can be dragged normally
        return true;
    }
    
    /**
     * Erstellt die Liste der Overlays für das Overlay-Settings-Panel.
     * Kit-Filter-Buttons werden als ein Eintrag "Kit Filter" gruppiert.
     */
    public List<OverlayListPanel.Entry> buildOverlayListEntries() {
        List<OverlayListPanel.Entry> displayList = new ArrayList<>();
        boolean hasKitFilterButtons = false;
        boolean kitFilterEnabled = false;

        for (DraggableOverlay overlay : overlays) {
            if (overlay instanceof NpcAlertsMainDraggableOverlay || overlay instanceof NpcAlertsSeparateDraggableOverlay) {
                continue;
            }
            if (overlay instanceof KitFilterButtonDraggableOverlay) {
                hasKitFilterButtons = true;
                if (overlay.isConfigEnabled()) {
                    kitFilterEnabled = true;
                }
            } else {
                displayList.add(new OverlayListPanel.Entry(
                    overlay.getOverlayName(),
                    overlay.isConfigEnabled(),
                    overlay,
                    false,
                    hasDetailSettings(overlay)));
            }
        }

        if (hasKitFilterButtons) {
            displayList.add(new OverlayListPanel.Entry("Kit Filter", kitFilterEnabled, null, true, false));
        }

        return displayList;
    }

    public void toggleOverlayEntry(OverlayListPanel.Entry entry) {
        onToggleOverlayEntry(entry);
    }

    private void onToggleOverlayEntry(OverlayListPanel.Entry entry) {
        if (entry.kitFilterGroup()) {
            CCLiveUtilitiesConfig.HANDLER.instance().kitFilterButtonsEnabled =
                !CCLiveUtilitiesConfig.HANDLER.instance().kitFilterButtonsEnabled;
        } else if (entry.overlay() != null) {
            toggleOverlayEnabled(entry.overlay());
        }
        CCLiveUtilitiesConfig.HANDLER.save();
        overlayListPanel.syncEnabledStates(buildOverlayListEntries());
    }

    /** Only the list widgets react while the panel is open, not the editor buttons it may cover. */
    private boolean clickListWidget(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        for (var child : List.copyOf(children())) {
            if ((child instanceof UiSearchField || child instanceof UiToggle) && child.mouseClicked(event, doubled)) {
                setFocused(child);
                setDragging(event.button() == InputConstants.MOUSE_BUTTON_LEFT);
                return true;
            }
        }
        setFocused(null);
        return false;
    }

    public void openOverlayList() {
        DetailKeybindActions.abort();
        activeDetailPanel = null;
        overlayListPanel.setOpen(true);
        overlayListPanel.syncLayout(width, height, false);
    }

    public void openDetailPanelForEntry(OverlayListPanel.Entry entry) {
        DraggableOverlay overlay = entry.overlay();
        if (overlay == null || !hasDetailSettings(overlay)) {
            return;
        }
        DetailKeybindActions.abort();
        if (overlay instanceof MaterialTrackerDraggableOverlay) {
            activeDetailPanel = TrackerSettingsPanel.material(this, this::clearActiveDetailPanel);
        } else if (overlay instanceof KillsUtilityDraggableOverlay) {
            activeDetailPanel = TrackerSettingsPanel.kills(this, this::clearActiveDetailPanel);
        } else if (overlay instanceof ClipboardDraggableOverlay) {
            activeDetailPanel = new ClipboardSettingsPanel(this::clearActiveDetailPanel);
        } else if (TrackerDetailSettings.supports(overlay)) {
            activeDetailPanel = TrackerSettingsPanel.forOverlay(overlay, this, this::clearActiveDetailPanel);
        } else {
            return;
        }
        activeDetailPanel.rebuild(font);
        overlayListPanel.syncLayout(width, height, true);
    }

    private static boolean hasDetailSettings(DraggableOverlay overlay) {
        return TrackerSettingsPanel.supports(overlay);
    }
    
    /**
     * Schaltet ein Overlay ein/aus
     * Synchronisiert sowohl die *Enabled als auch die show* Optionen
     */
    private void toggleOverlayEnabled(DraggableOverlay overlay) {
        CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
        
        if (overlay instanceof BossHPDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showBossHP = newValue;
            config.bossHPEnabled = newValue;
        } else if (overlay instanceof FactoryLevelDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showFactoryLevel = newValue;
            config.factoryLevelEnabled = newValue;
        } else if (overlay instanceof EssenceFarmDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showEssenceFarm = newValue;
            config.essenceFarmEnabled = newValue;
        } else if (overlay instanceof CardsDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showCard = newValue;
            config.cardEnabled = newValue;
            if (newValue) {
                config.cardsStatuesEnabled = true;
            }
        } else if (overlay instanceof StatuesDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showStatue = newValue;
            config.statueEnabled = newValue;
            if (newValue) {
                config.cardsStatuesEnabled = true;
            }
        } else if (overlay instanceof BlueprintViewerDraggableOverlay) {
            // Nur showBlueprintViewer togglen (gleichgestellt mit "Blueprint Tracker Overlay anzeigen" in Config)
            config.showBlueprintViewer = !config.showBlueprintViewer;
            BPViewerUtility.resetHotkeyVisibility();
        } else if (overlay instanceof MaterialTrackerDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.materialTrackerEnabled = newValue;
            config.showMaterialTracker = newValue;
        } else if (overlay instanceof KillsUtilityDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.killsUtilityEnabled = newValue;
            config.showKillsUtility = newValue;
        } else if (overlay instanceof ShredTracker.Overlay) {
            config.shredTrackerEnabled = !config.shredTrackerEnabled;
        } else if (overlay instanceof net.felix.utilities.Overall.pricklets.PrickletTracker.Overlay) {
            config.prickletTrackerEnabled = !config.prickletTrackerEnabled;
        } else if (overlay instanceof CoinTrackerDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.coinTrackerEnabled = newValue;
            config.showCoinTracker = newValue;
            if (newValue) {
                // Overlay-Picker steuert das Overlay selbst → Anzeige auf Overlay setzen
                config.coinTrackerDisplayMode = net.felix.utilities.Aincraft.cointracker.CoinTrackerDisplayMode.OVERLAY;
            }
        } else if (overlay instanceof LeaderboardDraggableOverlay) {
            config.leaderboardVisible = !config.leaderboardVisible;
        } else if (overlay instanceof MiningLumberjackDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.miningLumberjackOverlayEnabled = newValue;
            config.miningOverlayEnabled = newValue;
            config.lumberjackOverlayEnabled = newValue;
            config.showMiningOverlay = newValue;
            config.showLumberjackOverlay = newValue;
        } else if (overlay instanceof CollectionDraggableOverlay) {
            config.showCollectionOverlay = !config.showCollectionOverlay;
        } else if (overlay instanceof ResourceBar) {
            config.farmzoneResourceBarEnabled = !config.farmzoneResourceBarEnabled;
        } else if (overlay instanceof AspectDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showAspectOverlay = newValue;
            config.aspectOverlayEnabled = newValue;
        } else if (overlay instanceof StarAspectDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.showAspectOverlay = newValue;
            config.aspectOverlayEnabled = newValue;
        } else if (overlay instanceof ChatAspectOverlayDraggableOverlay) {
            config.chatAspectOverlayEnabled = !config.chatAspectOverlayEnabled;
        } else if (overlay instanceof HideUncraftableButtonDraggableOverlay) {
            config.hideUncraftableEnabled = !config.hideUncraftableEnabled;
        } else if (overlay instanceof HideWrongClassButtonDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.hideWrongClassEnabled = newValue;
            config.showHideWrongClassButton = newValue;
        } else if (overlay instanceof KitFilterButtonDraggableOverlay) {
            config.kitFilterButtonsEnabled = !config.kitFilterButtonsEnabled;
        } else if (overlay instanceof MkLevelDraggableOverlay) {
            config.mkLevelEnabled = !config.mkLevelEnabled;
        } else if (overlay instanceof ClipboardDraggableOverlay) {
            boolean newValue = !overlay.isConfigEnabled();
            config.clipboardEnabled = newValue;
            config.showClipboard = newValue;
        } else if (overlay instanceof BuildShareDraggableOverlay) {
            config.buildShareEnabled = !config.buildShareEnabled;
        }
        if (overlay.dockId() != null && !overlay.dockId().isBlank() && !overlay.isConfigEnabled()) {
            OverlayDockStore.removeLinksInvolving(overlay.dockId());
        }
    }
}


