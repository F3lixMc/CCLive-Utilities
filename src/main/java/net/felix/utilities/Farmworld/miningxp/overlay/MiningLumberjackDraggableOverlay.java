package net.felix.utilities.Farmworld.miningxp.overlay;

import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Draggable Overlay für Mining und Lumberjack Overlays
 * Beide Overlays teilen sich die gleiche Position
 */
public class MiningLumberjackDraggableOverlay implements DraggableOverlay {
    
    private static final int LINE_HEIGHT = 12;
    private static final int PADDING = 5;
    
    @Override
    public String getOverlayName() {
        return "Mining / Holzfäller";
    }
    
    @Override
    public String dockId() {
        return net.felix.utilities.DragOverlay.dock.model.OverlayDockIds.MINING;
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
    public int undockedX() {
        // Calculate X position using the same logic as renderMiningOverlay()
        // Use unscaled width for positioning (same as actual overlay)
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayX;
        }
        
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int baseX = CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayX;
        int overlayWidth = calculateUnscaledWidth(); // Use unscaled width for positioning
        int minOverlayWidth = 100;
        
        // Determine if overlay is on left or right side of screen
        boolean isOnLeftSide = baseX < screenWidth / 2;
        
        // Calculate X position based on side (same logic as renderMiningOverlay)
        int x;
        if (isOnLeftSide) {
            // On left side: keep left edge fixed, expand to the right
            x = baseX;
        } else {
            // On right side: keep right edge fixed, expand to the left
            // Right edge at minimum width is: baseX + minOverlayWidth
            // Keep this right edge fixed, so left edge moves left when width increases
            int rightEdge = baseX + minOverlayWidth;
            x = rightEdge - overlayWidth;
        }
        
		return x;
    }
    
    @Override
    public int undockedY() {
        return CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayY;
    }
    
    private int calculateUnscaledWidth() {
        // Calculate unscaled width using the exact same logic as renderMiningOverlay() and renderLumberjackOverlay()
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) {
            return 200;
        }
        
        // Use the exact same calculation as in renderMiningOverlay() and renderLumberjackOverlay()
        int padding = 5;
        int minOverlayWidth = 100;
        
        // Check which overlay is currently being displayed
        CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
        boolean showMining = config.miningOverlayEnabled && config.showMiningOverlay;
        boolean showLumberjack = config.lumberjackOverlayEnabled && config.showLumberjackOverlay;
        
        // Calculate width for mining overlay (same logic as renderMiningOverlay)
        String miningHeader = MiningLumberjackOverlay.getMiningOverlayHeader();
        String[] miningTexts = MiningLumberjackOverlay.getMiningOverlayTexts(client);
        int miningMaxWidth = client.font.width(miningHeader);
        for (String line : miningTexts) {
            if (!line.equals(miningHeader)) {
                miningMaxWidth = Math.max(miningMaxWidth, client.font.width(line));
            }
        }
        miningMaxWidth = Math.max(miningMaxWidth, minOverlayWidth);
        int miningWidth = miningMaxWidth + padding * 2;
        
        // Calculate width for lumberjack overlay (same logic as renderLumberjackOverlay)
        String lumberjackHeader = MiningLumberjackOverlay.getLumberjackOverlayHeader();
        String[] lumberjackTexts = MiningLumberjackOverlay.getLumberjackOverlayTexts(client);
        int lumberjackMaxWidth = client.font.width(lumberjackHeader);
        for (String line : lumberjackTexts) {
            if (!line.equals(lumberjackHeader)) {
                lumberjackMaxWidth = Math.max(lumberjackMaxWidth, client.font.width(line));
            }
        }
        lumberjackMaxWidth = Math.max(lumberjackMaxWidth, minOverlayWidth);
        int lumberjackWidth = lumberjackMaxWidth + padding * 2;
        
        // Return the width of the overlay that would be displayed, or the maximum if both are enabled
        if (showMining && showLumberjack) {
            // Both enabled: use the maximum width (they share position, so we need to show the wider one)
            return Math.max(miningWidth, lumberjackWidth);
        } else if (showMining) {
            // Only mining enabled
            return miningWidth;
        } else if (showLumberjack) {
            // Only lumberjack enabled
            return lumberjackWidth;
        } else {
            // Neither enabled: use maximum as fallback
            return Math.max(miningWidth, lumberjackWidth);
        }
    }
    
    private int calculateUnscaledHeight() {
        Minecraft client = Minecraft.getInstance();
        int fontHeight = client != null && client.font != null ? client.font.lineHeight : 9;
        return net.felix.utilities.DragOverlay.editor.OverlayInsets.heightForLines(PADDING, LINE_HEIGHT, fontHeight, 5);
    }
    
    @Override
    public int getWidth() {
        // Return scaled width
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale;
        return Math.round(calculateUnscaledWidth() * scale);
    }
    
    @Override
    public int getHeight() {
        // Return scaled height
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale;
        return Math.round(calculateUnscaledHeight() * scale);
    }
    
    @Override
    public void setPosition(int x, int y) {
        // Calculate baseX using the same logic as renderMiningOverlay()
        // We need to reverse the calculation: from the actual x position, calculate baseX
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayX = x;
            CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayY = y;
            return;
        }
        
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int overlayWidth = calculateUnscaledWidth(); // Use unscaled width for positioning
        int minOverlayWidth = 100;
        
        // Determine if overlay is on left or right side of screen
        boolean isOnLeftSide = x < screenWidth / 2;
        
        // Calculate baseX based on side (reverse of getX() calculation)
        int baseX;
        if (isOnLeftSide) {
            // On left side: baseX is the same as x
            baseX = x;
        } else {
            // On right side: baseX is calculated from the right edge
            // Right edge at minimum width is: baseX + minOverlayWidth
            // Actual right edge is: x + overlayWidth
            // We want to keep the right edge at minimum width fixed, so:
            // baseX + minOverlayWidth = x + overlayWidth
            // baseX = x + overlayWidth - minOverlayWidth
            // But we want to keep the right edge at the position where it was when saved
            // So we calculate: rightEdge = x + overlayWidth, then baseX = rightEdge - minOverlayWidth
            int rightEdge = x + overlayWidth;
            baseX = rightEdge - minOverlayWidth;
        }
        
        // Update both mining and lumberjack positions (they share the same position)
        CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayX = baseX;
        CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayY = y;
        // Lumberjack uses the same position (miningOverlayX/Y)
    }
    
    @Override
    public void setSize(int width, int height) {
        // Calculate scale based on unscaled dimensions
        int unscaledWidth = calculateUnscaledWidth();
        int unscaledHeight = calculateUnscaledHeight();
        
        // Calculate scale based on width and height
        float scaleX = (float) width / unscaledWidth;
        float scaleY = (float) height / unscaledHeight;
        float scale = (scaleX + scaleY) / 2.0f;
        
        // Clamp scale to reasonable values (0.1 to 5.0)
        scale = Math.max(0.1f, Math.min(5.0f, scale));
        
        CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale = scale;
    }
    
    @Override
    public void renderInEditMode(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        float scale = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.effectiveScale(
                dockId(), CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale);
        int scaledWidth = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownWidth(this);
        int scaledHeight = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownHeight(this);
        
        // Get actual texts from the overlays to calculate correct width
        // But replace values with "?" for display in editor
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        
        String[] miningTexts = MiningLumberjackOverlay.getMiningOverlayTexts(client);
        String[] lumberjackTexts = MiningLumberjackOverlay.getLumberjackOverlayTexts(client);
        
        // Use the texts from the overlay that has the maximum width (to match getWidth() logic)
        int miningWidth = MiningLumberjackOverlay.getMiningOverlayWidth(client);
        int lumberjackWidth = MiningLumberjackOverlay.getLumberjackOverlayWidth(client);
        String[] texts = miningWidth >= lumberjackWidth ? miningTexts : lumberjackTexts;
        
        // Replace values with "-" for display in editor
        String[] displayTexts = new String[texts.length];
        displayTexts[0] = texts[0]; // Header stays the same
        for (int i = 1; i < texts.length; i++) {
            displayTexts[i] = texts[i].replaceAll(": .+", ": -");
        }

        context.outline(x, y, scaledWidth, scaledHeight, 0xFFFF0000);
        
        // Apply matrix transformations for scaling
        var matrices = context.pose();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale, scale);
        
        // Render background if enabled (within scaled matrix)
        if (CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayShowBackground) {
            int unscaledWidth = calculateUnscaledWidth();
            int unscaledHeight = calculateUnscaledHeight();
            context.fill(0, 0, unscaledWidth, unscaledHeight, 0x80000000);
        }
        
        // Render header (first text) - scaled
        context.text(
            client.font,
            displayTexts[0],
            PADDING, PADDING,
            0xFFFFFF00, // Yellow color like in actual overlay
            true
        );
        
        // Render other texts (lastXP, xpPerMin, timeToNext, requiredXP) - scaled
        int currentY = PADDING + LINE_HEIGHT;
        for (int i = 1; i < displayTexts.length; i++) {
            context.text(
                client.font,
                displayTexts[i],
                PADDING, currentY,
                0xFFFFFFFF,
                true
            );
            currentY += LINE_HEIGHT;
        }
        
        matrices.popMatrix();
    }
    
    @Override
    public void savePosition() {
        // Position is already saved in setPosition()
    }
    
    @Override
    public boolean isEnabled() {
        CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
        // Check if the main toggle is enabled and either overlay is enabled
        return CCLiveUtilitiesConfig.isModRuntimeEnabled() && 
               config.miningLumberjackOverlayEnabled &&
               ((config.miningOverlayEnabled && config.showMiningOverlay) ||
                (config.lumberjackOverlayEnabled && config.showLumberjackOverlay));
    }
    
    @Override
    public Component getTooltip() {
        return Component.literal("Mining / Holzfäller Overlay - Shows XP information for mining and lumberjack activities");
    }
    
    @Override
    public void resetToDefault() {
        net.felix.utilities.DragOverlay.dock.OverlayDockStore.removeLinksInvolving(dockId());
        CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayX = 0;
        CCLiveUtilitiesConfig.HANDLER.instance().miningOverlayY = 109;
        CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale = 1.0f;
    }
    
    @Override
    public float getScale() {
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale;
        return scale <= 0f ? 1.0f : scale;
    }

    @Override
    public void setScale(float scale) {
        if (!Float.isFinite(scale)) {
            return;
        }
        CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale = Math.max(0.1f, Math.min(5.0f, scale));
    }

    @Override
    public void resetSizeToDefault() {
        CCLiveUtilitiesConfig.HANDLER.instance().miningLumberjackOverlayScale = 1.0f;
    }
}

