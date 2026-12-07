package net.felix.utilities.Farmworld.collections.overlay;

import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

/**
 * Draggable Overlay für das Collection Overlay
 */
public class CollectionDraggableOverlay implements DraggableOverlay {
    
    private static final int DEFAULT_WIDTH = 200;
    private static final int LINE_HEIGHT = 11;
    private static final int PADDING = 5;
    
    @Override
    public String getOverlayName() {
        return "Collection";
    }
    
    @Override
    public String dockId() {
        return net.felix.utilities.DragOverlay.dock.model.OverlayDockIds.COLLECTION;
    }

    @Override
    public int undockedX() {
        return CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayX;
    }
    
    @Override
    public int undockedY() {
        return CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayY;
    }

    @Override
    public int getX() {
        return net.felix.utilities.DragOverlay.dock.OverlayDockLayout.x(this);
    }
    
    @Override
    public int getY() {
        return net.felix.utilities.DragOverlay.dock.OverlayDockLayout.y(this);
    }
    
    @Override
    public int getWidth() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            float scale = CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale;
            if (scale <= 0) scale = 1.0f;
            return (int) (DEFAULT_WIDTH * scale);
        }
        int unscaledWidth = getUnscaledWidth(client);
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale;
        if (scale <= 0) scale = 1.0f;
        return (int) (unscaledWidth * scale);
    }
    
    @Override
    public int getHeight() {
        int unscaledHeight = getUnscaledHeight();
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale;
        if (scale <= 0) scale = 1.0f;
        return (int) (unscaledHeight * scale);
    }
    
    private int getUnscaledWidth(Minecraft client) {
        // Use the actual overlay width from CollectionOverlay (same as KillsUtility pattern)
        return client != null ? CollectionOverlay.getCurrentCollectionOverlayWidth(client) : DEFAULT_WIDTH;
    }
    
    private int getUnscaledHeight() {
        // Use the actual overlay height from CollectionOverlay
        return CollectionOverlay.getCurrentCollectionOverlayHeight();
    }
    
    @Override
    public void setPosition(int x, int y) {
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayX = x;
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayY = y;
    }
    
    @Override
    public void setSize(int width, int height) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        
        // Get current unscaled dimensions
        int unscaledWidth = getUnscaledWidth(client);
        int unscaledHeight = getUnscaledHeight();
        
        // Calculate scale based on width and height
        float scaleX = (float) width / unscaledWidth;
        float scaleY = (float) height / unscaledHeight;
        float scale = (scaleX + scaleY) / 2.0f;
        
        // Clamp scale to reasonable values (0.1 to 5.0)
        scale = Math.max(0.1f, Math.min(5.0f, scale));
        
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale = scale;
    }
    
    @Override
    public void renderInEditMode(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        
        // Get unscaled dimensions and position
        int unscaledWidth = getUnscaledWidth(client);
        int unscaledHeight = getUnscaledHeight();
        int x = getX();
        int y = getY();
        
        // Get scale
        float scale = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.effectiveScale(
                dockId(), CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale);
        
        int scaledWidth = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownWidth(this);
        int scaledHeight = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownHeight(this);
        
        // Render border for edit mode (unscaled, so it's always visible)
        context.outline(x, y, scaledWidth, scaledHeight, 0xFFFF0000);
        
        // Use Matrix transformations for scaling
        Matrix3x2fStack matrices = context.pose();
        matrices.pushMatrix();
        
        // Translate to position and scale from there
        matrices.translate(x, y);
        matrices.scale(scale, scale);
        
        // Render background (scaled, relative to matrix)
        context.fill(0, 0, unscaledWidth, unscaledHeight, 0x80000000);
        
        // Render overlay name (scaled, relative to matrix)
        context.text(
            client.font,
            getOverlayName(),
            PADDING, PADDING,
            0xFFFFFFFF,
            true
        );
        
        // Render sample text with "-" instead of example values (scaled, relative positions)
        int currentY = PADDING + 15;
        context.text(
            client.font,
            "Zeit: -",
            PADDING, currentY,
            0xFFFFFFFF,
            true
        );
        
        currentY += LINE_HEIGHT;
        context.text(
            client.font,
            "Abgebaut: -",
            PADDING, currentY,
            0xFFFFFFFF,
            true
        );
        
        currentY += LINE_HEIGHT;
        context.text(
            client.font,
            RateDisplayUnit.orDefault(CCLiveUtilitiesConfig.HANDLER.instance().resourceTrackerRateUnit)
                    .formatLabeledRate("Blöcke", "-"),
            PADDING, currentY,
            0xFFFFFFFF,
            true
        );

        if (CollectionOverlay.isCollectionBlocksNeededVisible()) {
            currentY += LINE_HEIGHT;
            context.text(
                client.font,
                "Benötigte Blöcke: -",
                PADDING, currentY,
                0xFFFFFFFF,
                true
            );
        }

        if (CollectionOverlay.isCollectionTimeToNextVisible()) {
            currentY += LINE_HEIGHT;
            context.text(
                client.font,
                "Nächste Collection: -",
                PADDING, currentY,
                0xFFFFFFFF,
                true
            );
        }

        if (CollectionOverlay.usesOverlayResourceRateDisplay()) {
            currentY += LINE_HEIGHT;
            context.text(
                client.font,
                "Ressource: -",
                PADDING, currentY,
                0xFFFFFFFF,
                true
            );
        }
        
        matrices.popMatrix();
    }
    
    @Override
    public void savePosition() {
        // Position is already saved in setPosition()
    }
    
    @Override
    public boolean isEnabled() {
        
        if (!CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
            return false;
        }
return CCLiveUtilitiesConfig.HANDLER.instance().showCollectionOverlay;
    }
    
    @Override
    public Component getTooltip() {
        return Component.literal("Collection - Shows collection progress and statistics");
    }
    
    @Override
    public void resetToDefault() {
        net.felix.utilities.DragOverlay.dock.OverlayDockStore.removeLinksInvolving(dockId());
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayX = 10;
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayY = 10;
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale = 1.0f;
    }
    
    @Override
    public float getScale() {
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale;
        return scale <= 0f ? 1.0f : scale;
    }

    @Override
    public void setScale(float scale) {
        if (!Float.isFinite(scale)) {
            return;
        }
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale = Math.max(0.1f, Math.min(5.0f, scale));
    }

    @Override
    public void resetSizeToDefault() {
        CCLiveUtilitiesConfig.HANDLER.instance().collectionOverlayScale = 1.0f;
    }
}

