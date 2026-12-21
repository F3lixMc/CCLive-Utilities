package net.felix.utilities.Factory.mklevel.overlay;

import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

/**
 * Draggable Overlay für das MkLevel Overlay
 */
public class MkLevelDraggableOverlay implements DraggableOverlay {
    
    private static final int DEFAULT_WIDTH = 200;
    private static final int DEFAULT_HEIGHT = 166; // Standard inventory height
    
    @Override
    public String getOverlayName() {
        return "MKLevel";
    }
    
    @Override
    public String dockId() {
        return net.felix.utilities.DragOverlay.dock.model.OverlayDockIds.MK_LEVEL;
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
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow() == null) return 0;
        
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int xPos = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelX;
        
        // Wenn xPos -1 ist, berechne automatisch rechts (für Kompatibilität)
        if (xPos == -1) {
            int scaledWidth = getWidth();
            return screenWidth - scaledWidth - 10; // 10px Abstand vom rechten Rand
        }
        
        // Ansonsten verwende die absolute X-Position (obere linke Ecke)
        return xPos;
    }
    
    @Override
    public int undockedY() {
        // Y-Position: -1 = am Inventar ausrichten, >= 0 = absolute Position
        // Buttons are rendered above the overlay, so we need to shift Y up by button height
        int yOffset = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelY;
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale;
        if (scale <= 0) scale = 1.0f;
        
        int buttonHeight = 20; // Unscaled button height
        int scaledButtonHeight = Math.round(buttonHeight * scale);
        
        if (yOffset == -1) {
            // Im F6-Editor: Wenn -1, zeige eine Standard-Position (zentriert)
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.getWindow() != null) {
                int screenHeight = client.getWindow().getGuiScaledHeight();
                // Shift up by button height to include buttons in the overlay area
                return (screenHeight - getHeight()) / 2 - scaledButtonHeight;
            }
        }
        // Shift up by button height to include buttons in the overlay area
        return yOffset - scaledButtonHeight;
    }
    
    /**
     * Berechnet die unskalierte Breite
     */
    private int calculateUnscaledWidth() {
        return DEFAULT_WIDTH;
    }
    
    /**
     * Berechnet die unskalierte Höhe
     */
    private int calculateUnscaledHeight() {
        // Höhe entspricht der Inventar-Höhe (wird dynamisch angepasst)
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gui.screen() == null) {
            // Use cached height if available (from last render)
            int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
            if (cachedHeight > 0) {
                return cachedHeight;
            }
            return DEFAULT_HEIGHT;
        }
        
        // Wenn wir im F6-Editor sind, verwende die gecachte Höhe (aus dem letzten Render)
        // Das vermeidet Reflection-Probleme auf dem Server
        if (client.gui.screen() instanceof net.felix.utilities.DragOverlay.editor.OverlayEditorScreen) {
            int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
            if (cachedHeight > 0) {
                return cachedHeight;
            }
        }
        
        net.minecraft.client.gui.screens.Screen screenToCheck = client.gui.screen();
        
        // Wenn wir im F6-Editor sind, versuche auf previousScreen zuzugreifen (Fallback)
        if (client.gui.screen() instanceof net.felix.utilities.DragOverlay.editor.OverlayEditorScreen) {
            try {
                java.lang.reflect.Field previousScreenField = net.felix.utilities.DragOverlay.editor.OverlayEditorScreen.class.getDeclaredField("previousScreen");
                previousScreenField.setAccessible(true);
                net.minecraft.client.gui.screens.Screen previousScreen = (net.minecraft.client.gui.screens.Screen) previousScreenField.get(client.gui.screen());
                
                if (previousScreen != null && previousScreen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
                    // Prüfe ob es das MkLevel Inventar ist
                    net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> handledScreen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) previousScreen;
                    net.minecraft.network.chat.Component titleText = handledScreen.getTitle();
                    String title = net.felix.utilities.Aincraft.information.tooltip.TooltipTextCleaner.getPlainTextFromText(titleText);
                    String titleWithUnicode = titleText.getString(); // Behält Unicode-Zeichen für Essence Harvester UI
                    
                    // Prüfe sowohl "Machtkristalle Verbessern" als auch Essence Harvester UI
                    if (ZeichenUtility.isMkLevelInventoryTitle(title, titleWithUnicode)) {
                        screenToCheck = previousScreen;
                    } else {
                        // Not MkLevel inventory, use cached height
                        int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
                        if (cachedHeight > 0) {
                            return cachedHeight;
                        }
                        return DEFAULT_HEIGHT;
                    }
                } else {
                    // Not a AbstractContainerScreen, use cached height
                    int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
                    if (cachedHeight > 0) {
                        return cachedHeight;
                    }
                    return DEFAULT_HEIGHT;
                }
            } catch (Exception e) {
                // Use cached height as fallback
                int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
                if (cachedHeight > 0) {
                    return cachedHeight;
                }
                return DEFAULT_HEIGHT;
            }
        }
        
        // Versuche die tatsächliche Inventar-Höhe zu bekommen (für normale Screens, nicht F6-Editor)
        if (screenToCheck instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> handledScreen) {
            try {
                java.lang.reflect.Field bgHeightField = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField("imageHeight");
                bgHeightField.setAccessible(true);
                int height = bgHeightField.getInt(handledScreen);
                return height;
            } catch (Exception e) {
                // Use cached height as fallback
                int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
                if (cachedHeight > 0) {
                    return cachedHeight;
                }
            }
        }
        
        // Final fallback: use cached height or default
        int cachedHeight = net.felix.utilities.Factory.mklevel.data.MkLevelState.getMkLevelLastKnownHeight();
        if (cachedHeight > 0) {
            return cachedHeight;
        }
        return DEFAULT_HEIGHT;
    }
    
    @Override
    public int getWidth() {
        // Return scaled width
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale;
        if (scale <= 0) scale = 1.0f; // Safety check
        return Math.round(calculateUnscaledWidth() * scale);
    }
    
    @Override
    public int getHeight() {
        // Return scaled height - ensure we use the same calculation as the real overlay
        // Include button height in the total height
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale;
        if (scale <= 0) scale = 1.0f; // Safety check
        
        int unscaledHeight = calculateUnscaledHeight();
        int buttonHeight = 20; // Unscaled button height
        int totalUnscaledHeight = unscaledHeight + buttonHeight; // Include buttons
        int scaledHeight = Math.round(totalUnscaledHeight * scale);
        
        return scaledHeight;
    }
    
    @Override
    public void setPosition(int x, int y) {
        // Speichere die absolute X-Position (obere linke Ecke)
        // Dies ermöglicht, dass die obere linke Ecke beim Resize fixiert bleibt
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelX = x;
        
        // Y-Position: Speichere die absolute Y-Position
        // -1 = am Inventar ausrichten, >= 0 = absolute Position
        // Since getY() shifts up by button height, we need to add it back when saving
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale;
        if (scale <= 0) scale = 1.0f;
        
        int buttonHeight = 20; // Unscaled button height
        int scaledButtonHeight = Math.round(buttonHeight * scale);
        
        // Add button height back to get the actual overlay Y position (without button offset)
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelY = y + scaledButtonHeight;
    }
    
    @Override
    public void setSize(int width, int height) {
        // Get current unscaled dimensions
        int unscaledWidth = calculateUnscaledWidth();
        int unscaledHeight = calculateUnscaledHeight();
        
        // Calculate scale based on width and height
        float scaleX = (float) width / unscaledWidth;
        float scaleY = (float) height / unscaledHeight;
        float scale = (scaleX + scaleY) / 2.0f;
        
        // Clamp scale to reasonable values (0.1 to 5.0)
        scale = Math.max(0.1f, Math.min(5.0f, scale));
        
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale = scale;
    }
    
    @Override
    public float getScale() {
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale;
        return scale <= 0f ? 1.0f : scale;
    }

    @Override
    public void setScale(float scale) {
        if (!Float.isFinite(scale)) {
            return;
        }
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale = Math.max(0.1f, Math.min(5.0f, scale));
    }

    @Override
    public void resetSizeToDefault() {
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale = 1.0f;
    }
    
    @Override
    public void renderInEditMode(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int width = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownWidth(this);
        int height = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownHeight(this);
        
        // Get scale
        float scale = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.effectiveScale(
                dockId(), CCLiveUtilitiesConfig.HANDLER.instance().mkLevelScale);
        
        // Calculate button height (scaled)
        int buttonHeight = 20; // Unscaled button height
        int scaledButtonHeight = Math.round(buttonHeight * scale);
        
        // Render background for button area (above overlay)
        context.fill(x, y, x + width, y + scaledButtonHeight, 0x80000000);
        
        // Render background for overlay area (below buttons)
        context.fill(x, y + scaledButtonHeight, x + width, y + height, 0x80000000);
        
        // Render preview with scale using matrix transformation
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            // Matrix should start at the actual overlay position (not including buttons)
            // Since getY() returns position including button offset, we need to add it back
            Matrix3x2fStack matrices = context.pose();
            matrices.pushMatrix();
            matrices.translate(x, y + scaledButtonHeight); // Start at actual overlay position
            matrices.scale(scale, scale);
            
            int unscaledWidth = calculateUnscaledWidth();
            int padding = 5;
            int lineHeight = 12;
            int searchBarHeight = MkLevelOverlayRenderer.SEARCH_BAR_HEIGHT;
            int unscaledButtonHeight = 20; // Unscaled button height
            int textX = padding;
            
            // Draw buttons above overlay (at negative Y, aligned with top edge)
            int buttonY = -unscaledButtonHeight;
            int tabCount = 3;
            int buttonWidth = unscaledWidth / tabCount;
            String[] tabLabels = {"Einzelne", "Kombiniert", "Gesamt"};
            
            for (int i = 0; i < tabCount; i++) {
                int buttonX = i * buttonWidth;
                int buttonBgColor = i == 0 ? 0xFF404040 : 0xFF202020;
                int buttonBorderColor = i == 0 ? 0xFFFFFF00 : 0xFF808080;
                context.fill(buttonX, buttonY, buttonX + buttonWidth, buttonY + unscaledButtonHeight, buttonBgColor);
                context.outline(buttonX, buttonY, buttonWidth, unscaledButtonHeight, buttonBorderColor);
                
                String buttonText = tabLabels[i];
                int textWidth = client.font.width(buttonText);
                int textXButton = buttonX + (buttonWidth - textWidth) / 2;
                int textYButton = buttonY + (unscaledButtonHeight - client.font.lineHeight) / 2;
                context.text(client.font, buttonText, textXButton, textYButton, 0xFFFFFFFF, false);
            }
            
            // Draw search bar
            int searchBarY = MkLevelOverlayRenderer.VERTICAL_INSET;
            int searchBarWidth = unscaledWidth - padding * 2;
            context.fill(padding, searchBarY, padding + searchBarWidth, searchBarY + searchBarHeight, 0xFF000000);
            context.outline(padding, searchBarY, searchBarWidth, searchBarHeight, 0xFF808080);
            
            // Draw search text placeholder
            String searchPlaceholder = "Suchen...";
            int searchTextY = searchBarY + (searchBarHeight - client.font.lineHeight) / 2;
            context.text(client.font, searchPlaceholder, padding + 2, searchTextY, 0xFF808080, false);
            
            int contentY = searchBarY + searchBarHeight + 2;
            int bottom = MkLevelOverlayRenderer.contentBottom(calculateUnscaledHeight());
            int fontHeight = client.font.lineHeight;
            String[] previewLines = {"-Level 2", " Pferd T1, x3.000", "-Level 3", " Lohe T1, x4.000"};
            int capacity = 0;
            int probeY = contentY;
            while (probeY + fontHeight <= bottom && capacity < 40) {
                capacity++;
                probeY += lineHeight;
            }
            int textY = contentY;
            if (capacity > 0) {
                int lastGlyphBottom = contentY + (capacity - 1) * lineHeight + fontHeight;
                textY += Math.max(0, Math.min(bottom - lastGlyphBottom, lineHeight - fontHeight));
            }
            for (int lineIndex = 0; lineIndex < capacity; lineIndex++) {
                String previewLine = previewLines[lineIndex % previewLines.length];
                int previewColor = previewLine.startsWith("-") ? 0xFFFFFF00 : 0xFFFFFFFF;
                context.text(client.font, previewLine, textX, textY, previewColor, true);
                textY += lineHeight;
            }
            
            matrices.popMatrix();
        }
        
        // Render border for edit mode (scaled) - around entire area including buttons
        // Rendered last so it appears on top of the buttons
        context.outline(x, y, width, height, 0xFFFF0000);
    }
    
    @Override
    public void savePosition() {
        CCLiveUtilitiesConfig.HANDLER.save();
    }
    
    @Override
    public boolean isEnabled() {
        return CCLiveUtilitiesConfig.isModRuntimeEnabled() &&
               CCLiveUtilitiesConfig.HANDLER.instance().informationenUtilityEnabled &&
               CCLiveUtilitiesConfig.HANDLER.instance().mkLevelEnabled;
    }
    
    @Override
    public Component getTooltip() {
        return Component.literal("MKLevel Overlay - Zeigt Level, Essence und Amount für Machtkristalle Verbessern");
    }
    
    @Override
    public void resetToDefault() {
        net.felix.utilities.DragOverlay.dock.OverlayDockStore.removeLinksInvolving(dockId());
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelX = 135;
        CCLiveUtilitiesConfig.HANDLER.instance().mkLevelY = 115;
        savePosition();
    }
}

