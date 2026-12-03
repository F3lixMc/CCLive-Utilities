package net.felix.utilities.Factory.bosshp;

import java.math.BigInteger;
import java.util.Locale;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

/**
 * Draggable Overlay für die Boss HP Anzeige
 */
public class BossHPDraggableOverlay implements DraggableOverlay {
    
    private static final int PADDING = 4;
    
    @Override
    public String getOverlayName() {
        return "BossHP";
    }
    
    @Override
    public String dockId() {
        return net.felix.utilities.DragOverlay.dock.model.OverlayDockIds.BOSS_HP;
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
        // Calculate X position using the same logic as Mining/Holzfäller overlays
        // baseX is the left edge position (like Mining overlays)
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return CCLiveUtilitiesConfig.HANDLER.instance().bossHPX;
        }
        
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int baseX = CCLiveUtilitiesConfig.HANDLER.instance().bossHPX;
        int overlayWidth = getWidth(); // Use scaled width for positioning
        
        // Determine if overlay is on left or right side of screen
        boolean isOnLeftSide = baseX < screenWidth / 2;
        
        // Calculate X position based on side (same logic as Mining overlays)
        int x;
        if (isOnLeftSide) {
            // On left side: keep left edge fixed, expand to the right
            x = baseX;
        } else {
            // On right side: keep right edge fixed, expand to the left
            // Right edge is: baseX (since baseX is on the right side, it represents the right edge)
            // Keep this right edge fixed, so left edge moves left when width increases
            x = baseX - overlayWidth;
        }
        
        // Ensure overlay stays within screen bounds
        return Math.max(0, Math.min(x, screenWidth - overlayWidth));
    }
    
    @Override
    public int undockedY() {
        return CCLiveUtilitiesConfig.HANDLER.instance().bossHPY;
    }
    
    /**
     * Calculate unscaled width (without applying scale factor)
     * Uses actual boss data to calculate real width dynamically
     */
    private int calculateUnscaledWidth() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return 200; // Fallback width

        // Get actual boss data to calculate real width (exactly like the standard overlay)
        BossData bossData = getCurrentBossData();
        if (bossData != null) {
            String bossText = bossData.getBossText();

            if (bossText != null && !bossText.isEmpty()) {
                String[] parts = bossText.split("\\|{5}");
                if (parts.length >= 2) {
                    String displayText = parts[0].trim();
                    String rawHP = parts[1].trim();
                    
                    // Format HP with thousand separator (exactly like standard overlay)
                    String displayHP = "";
                    BigInteger currentHP = null;
                    try {
                        currentHP = new BigInteger(rawHP);
                        displayHP = net.felix.utilities.Factory.bosshp.BossHPUtility.formatBigInteger(currentHP);
                    } catch (NumberFormatException e) {
                        displayHP = rawHP;
                    }

                    String nameWithColon = displayHP.isEmpty() ? displayText : (displayText + ": ");
                    int nameWidth = client.font.width(nameWithColon);
                    int hpWidth = displayHP.isEmpty() ? 0 : client.font.width(displayHP);
                    
                    // Calculate percentage text (exactly like standard overlay)
                    String percentageText = null;
                    BigInteger initialBossHP = net.felix.utilities.Factory.bosshp.BossHPUtility.getInitialBossHP();
                    if (!displayHP.isEmpty() && 
                        net.felix.utilities.Factory.bosshp.BossHPUtility.isBossActive() &&
                        CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowPercentage &&
                        initialBossHP != null && currentHP != null && 
                        initialBossHP.compareTo(BigInteger.ZERO) > 0) {
                        // Calculate percentage: (currentHP / initialBossHP) * 100
                        double percentage = currentHP.doubleValue() / initialBossHP.doubleValue() * 100.0;
                        // Format with one decimal place
                        percentageText = String.format(Locale.US, "%.1f%%", percentage);
                    }
                    
                    int separatorWidth = percentageText != null ? client.font.width("|") : 0;
                    int percentageWidth = percentageText != null ? client.font.width(percentageText) : 0;
                    
                    // Use exact same calculation as standard overlay (including percentage if applicable)
                    int firstLineWidth = nameWidth + (displayHP.isEmpty() ? 0 : 4 + hpWidth + 
                        (percentageText != null ? 5 + separatorWidth + 5 + percentageWidth : 0));
                    
                    // Calculate DPM text (exactly like standard overlay)
                    String dpmText = null;
                    if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowDPM) {
                        dpmText = net.felix.utilities.Factory.bosshp.BossHPUtility.getFormattedDpmText();
                    }
                    
                    int dpmWidth = dpmText != null ? client.font.width(dpmText) : 0;
                    
                    String etaLine = null;
                    if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowEta && currentHP != null) {
                        etaLine = net.felix.utilities.Factory.bosshp.BossHPUtility.getFormattedEtaText(currentHP);
                    }
                    int etaWidth = etaLine != null ? client.font.width(etaLine) : 0;
                    
                    String lastDmgLine = null;
                    String overallDmgLine = null;
                    if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowLastDmg && initialBossHP != null && currentHP != null) {
                        java.math.BigInteger ld = net.felix.utilities.Factory.bosshp.BossHPUtility.getDisplayedLastDamage();
                        String lastVal = ld == null ? "-" : net.felix.utilities.Factory.bosshp.BossHPUtility.formatBigInteger(ld);
                        int cd = net.felix.utilities.Factory.bosshp.BossHPUtility.getLastDmgIntervalCountdown();
                        lastDmgLine = "Last Dmg: " + lastVal + " | " + cd + "s";
                    }
                    if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowOverallDmg && initialBossHP != null && currentHP != null
                        && initialBossHP.compareTo(BigInteger.ZERO) > 0) {
                        BigInteger totalDealt = initialBossHP.subtract(currentHP);
                        if (totalDealt.compareTo(BigInteger.ZERO) < 0) {
                            totalDealt = BigInteger.ZERO;
                        }
                        double removedPct = totalDealt.doubleValue() / initialBossHP.doubleValue() * 100.0;
                        overallDmgLine = "Overall DMG: " + net.felix.utilities.Factory.bosshp.BossHPUtility.formatBigInteger(totalDealt)
                            + " | " + String.format(Locale.US, "%.1f%%", removedPct);
                    }
                    int lastDmgWidth = lastDmgLine != null ? client.font.width(lastDmgLine) : 0;
                    int overallDmgWidth = overallDmgLine != null ? client.font.width(overallDmgLine) : 0;
                    
                    int totalWidth = Math.max(
                        firstLineWidth,
                        Math.max(dpmWidth, Math.max(etaWidth, Math.max(lastDmgWidth, overallDmgWidth)))
                    );
                    
                    return totalWidth + PADDING * 2;
                }
            }
        }

        // No boss data available - calculate width for preview text (compact preview)
        // Use smaller example values for preview to keep overlay compact
        String previewText = "Boss-Name: XXXX";
        int previewWidth = client.font.width(previewText);
        
        // Add HP width estimate (use smaller value for preview)
        String previewHP = "100,000";
        int previewHPWidth = client.font.width(previewHP);
        previewWidth += 10 + previewHPWidth; // 10 pixels spacing + HP width
        
        // Add percentage width if enabled (use smaller value for preview)
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowPercentage) {
            String previewPercentageText = "50.0%";
            int percentageWidth = client.font.width(previewPercentageText);
            int separatorWidth = client.font.width("|");
            previewWidth += 5 + separatorWidth + 5 + percentageWidth; // Spacing + separator + spacing + percentage
        }
        
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowDPM) {
            String dpmText = "DPM: -";
            previewWidth = Math.max(previewWidth, client.font.width(dpmText));
        }
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowEta) {
            previewWidth = Math.max(previewWidth, client.font.width("Benötigte Zeit: 9:59:59"));
        }
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowLastDmg) {
            previewWidth = Math.max(previewWidth, client.font.width("Last Dmg: 9,999,999 | 5s"));
        }
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowOverallDmg) {
            previewWidth = Math.max(previewWidth, client.font.width("Overall DMG: 9,999,999 | 100.0%"));
        }
        return previewWidth + PADDING * 2;
    }
    
    /**
     * Calculate unscaled height (without applying scale factor)
     * Uses actual boss data to calculate real height dynamically
     */
    private int calculateUnscaledHeight() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return 20; // Fallback height
        
        final int LINE_SPACING = 2; // Abstand zwischen Zeilen
        
        // Height includes: first line (Boss-Name + HP) + optionally DPM line
        int height = client.font.lineHeight + PADDING * 2; // First line
        
        boolean shouldShowDPM = CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowDPM;
        
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowOverallDmg) {
            height += client.font.lineHeight + LINE_SPACING;
        }
        if (shouldShowDPM) {
            height += client.font.lineHeight + LINE_SPACING;
        }
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowLastDmg) {
            height += client.font.lineHeight + LINE_SPACING;
        }
        if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowEta) {
            height += client.font.lineHeight + LINE_SPACING;
        }
        
        return height;
    }
    
    @Override
    public int getWidth() {
        // Return scaled width
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale;
        if (scale <= 0) scale = 1.0f; // Safety check
        return Math.round(calculateUnscaledWidth() * scale);
    }
    
    @Override
    public int getHeight() {
        // Return scaled height
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale;
        if (scale <= 0) scale = 1.0f; // Safety check
        return Math.round(calculateUnscaledHeight() * scale);
    }
    
    @Override
    public void setPosition(int x, int y) {
        // Calculate baseX using the same logic as Mining/Holzfäller overlays
        // We need to reverse the calculation: from the actual x position, calculate baseX
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            CCLiveUtilitiesConfig.HANDLER.instance().bossHPX = x;
            CCLiveUtilitiesConfig.HANDLER.instance().bossHPY = y;
            return;
        }
        
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int overlayWidth = getWidth(); // Use scaled width for positioning
        
        // Determine if overlay is on left or right side of screen
        boolean isOnLeftSide = x < screenWidth / 2;
        
        // Calculate baseX based on side (reverse of getX() calculation)
        int baseX;
        if (isOnLeftSide) {
            // On left side: baseX is the same as x (left edge)
            baseX = x;
        } else {
            // On right side: baseX is the right edge (x + overlayWidth)
            // We store the right edge as baseX so it stays fixed when width changes
            baseX = x + overlayWidth;
        }
        
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPX = baseX;
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPY = y;
    }
    
    @Override
    public void renderInEditMode(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int x = getX(); // This is now the left edge position
        int y = getY();
        int width = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownWidth(this);
        int height = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.shownHeight(this);
        
        // Get scale
        float scale = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.effectiveScale(
                dockId(), CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale);
        
        // Get unscaled dimensions
        int unscaledWidth = calculateUnscaledWidth();
        
        // Render background at the left edge position (scaled)
        context.fill(x, y, x + width, y + height, 0x80000000);
        
        // Render border for edit mode (scaled)
        context.outline(x, y, width, height, 0xFFFF0000);
        
        // Render preview text "Boss-Name: XXXX" and optionally "DPM: XXXX" with scale
        // Always show "XXXX" in preview, never real HP values
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            final int LINE_SPACING = 2;
            String previewText = "Boss-Name: XXXX";
            
            // Use Matrix transformations for scaling
            Matrix3x2fStack matrices = context.pose();
            matrices.pushMatrix();
            
            // Translate to position and scale from there
            matrices.translate(x, y);
            matrices.scale(scale, scale);
            
            // Render preview text (first line) - centered horizontally
            int textWidth = client.font.width(previewText);
            int textX = (unscaledWidth - textWidth) / 2;
            int textY = PADDING;
            
            context.text(client.font, previewText, textX, textY, 0xFFFFFFFF, false);
            
            int lineY = PADDING + client.font.lineHeight + LINE_SPACING;
            if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowOverallDmg) {
                String overallPreview = "Overall DMG: XXXX | XX.X%";
                int ow = client.font.width(overallPreview);
                context.text(client.font, overallPreview, (unscaledWidth - ow) / 2, lineY, 0xFFFFFF00, false);
                lineY += client.font.lineHeight + LINE_SPACING;
            }
            if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowDPM) {
                String dpmText = "DPM: -";
                int dpmTextWidth = client.font.width(dpmText);
                int dpmTextX = (unscaledWidth - dpmTextWidth) / 2;
                context.text(client.font, dpmText, dpmTextX, lineY, 0xFFFFFF00, false);
                lineY += client.font.lineHeight + LINE_SPACING;
            }
            if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowLastDmg) {
                String lastPreview = "Last Dmg: XXXX | 5s";
                int lw = client.font.width(lastPreview);
                context.text(client.font, lastPreview, (unscaledWidth - lw) / 2, lineY, 0xFFFFFF00, false);
                lineY += client.font.lineHeight + LINE_SPACING;
            }
            if (CCLiveUtilitiesConfig.HANDLER.instance().bossHPShowEta) {
                String etaPreview = "Benötigte Zeit: -";
                int etaTextWidth = client.font.width(etaPreview);
                int etaTextX = (unscaledWidth - etaTextWidth) / 2;
                context.text(client.font, etaPreview, etaTextX, lineY, 0xFFFFFF00, false);
            }
            
            matrices.popMatrix();
        }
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
return CCLiveUtilitiesConfig.HANDLER.instance().bossHPEnabled && 
               CCLiveUtilitiesConfig.HANDLER.instance().showBossHP;
    }
    
    @Override
    public Component getTooltip() {
        return Component.literal("Boss HP - Shows boss health information");
    }
    
    @Override
    public void resetToDefault() {
        net.felix.utilities.DragOverlay.dock.OverlayDockStore.removeLinksInvolving(dockId());
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPX = 854;
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPY = 261;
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
        
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale = scale;
    }
    
    @Override
    public float getScale() {
        float scale = CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale;
        return scale <= 0f ? 1.0f : scale;
    }

    @Override
    public void setScale(float scale) {
        if (!Float.isFinite(scale)) {
            return;
        }
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale = Math.max(0.1f, Math.min(5.0f, scale));
    }

    @Override
    public void resetSizeToDefault() {
        CCLiveUtilitiesConfig.HANDLER.instance().bossHPScale = 1.0f;
    }
    
    /**
     * Data class for boss information
     */
    private static class BossData {
        private final String bossText;
        
        public BossData(String bossText) {
            this.bossText = bossText;
        }
        
        public String getBossText() {
            return bossText;
        }
    }
    
    /**
     * Get current boss data from BossHPUtility using public methods
     * Only returns real boss data, no test content
     */
    private BossData getCurrentBossData() {
        try {
            // Get real boss data using public methods
            String bossName = net.felix.utilities.Factory.bosshp.BossHPUtility.getCurrentBossName();
            String bossText = net.felix.utilities.Factory.bosshp.BossHPUtility.getCurrentBossText();
            
            // Only return real boss data, no test content
            if (bossName != null && bossText != null && !bossName.isEmpty() && !bossText.isEmpty()) {
                // Parse HP from boss text (format: "BossName|||||HP|||||")
                String[] parts = bossText.split("\\|{5}");
                if (parts.length >= 2) {
                    return new BossData(bossText);
                }
            }
            
            // No real boss data available
            
            return null;
        } catch (Exception e) {
            // If getting data fails, return null
            return null;
        }
    }
}
