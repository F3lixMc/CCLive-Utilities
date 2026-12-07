package net.felix.mixin;

import java.util.List;
import net.felix.Community.chat.buildshare.BuildShareManager;
import net.felix.Community.chat.buildshare.BuildShareOverviewLayout;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin for GuiGraphicsExtractor to disable the dark inventory overlay for Equipment Display screens.
 */
@SuppressWarnings("unused")
@Mixin(GuiGraphicsExtractor.class)
public class DrawContextMixin {

    @Inject(method = "fillGradient", at = @At("HEAD"), cancellable = true)
    private void disableInventoryDarkOverlay(
        int x1, int y1, int x2, int y2, int colorTop, int colorBottom, CallbackInfo ci
    ) {
        // Prüfen, ob es der dunkle Inventar-Overlay ist (die typischen Farben)
        if (colorTop == 0xC0101010 && colorBottom == 0xD0101010) {
            // Prüfen, ob wir in einem "Ausrüstung" Inventar sind
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.gui.screen() instanceof AbstractContainerScreen<?> handledScreen) {
                String title = handledScreen.getTitle().getString();
                if (ZeichenUtility.containsEquipmentDisplay(title)) { //Equipment Display
                    ci.cancel(); // Rendering abbrechen → Overlay wird nicht gezeichnet
                }
            }
        }
    }

    /**
     * Chat-Hover in 26.1+: componentHoverEffect → Font.split(~200px) → setTooltipForNextFrame.
     * Build-Share: Vanilla abbrechen und skaliertes Spaltenpanel direkt zeichnen.
     */
    @Inject(method = "componentHoverEffect", at = @At("HEAD"), cancellable = true)
    private void cclive$replaceBuildShareHover(Font font, Style style, int mouseX, int mouseY, CallbackInfo ci) {
        if (net.felix.Community.chat.ChatContextMenu.hidesPlayerStatsHover()) {
            ci.cancel();
            return;
        }
        String shareId = BuildShareManager.extractShareIdFromStyle(style);
        if (shareId == null || shareId.isEmpty()) {
            return;
        }
        GuiGraphicsExtractor self = (GuiGraphicsExtractor) (Object) this;
        if (BuildShareOverviewLayout.renderHoveredShare(self, shareId, mouseX, mouseY)) {
            ci.cancel();
        }
    }
    
    /**
     * Blockiert Item-Tooltips wenn das Hilfe-Overlay vom ItemViewer offen ist
     * Blockiert alle Tooltips außer bekannten Button-Tooltips (z.B. "Hilfs Übersicht", "Favoriten", etc.)
     * Funktioniert für alle Screens, einschließlich InventoryScreen (Spieler-Inventar)
     */
    @Inject(method = "extractDeferredElements", at = @At("RETURN"))
    private void cclive$drawFittedItemTooltip(int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        net.felix.utilities.Overall.itemviewer.tooltip.ItemTooltipPresenter.render((GuiGraphicsExtractor) (Object) this);
    }

    /** Every tooltip ends up here, so the modern design replaces the vanilla drawing at this point. */
    @Inject(method = "tooltip", at = @At("HEAD"), cancellable = true)
    private void cclive$drawModernTooltip(
        Font font, List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> components, int x, int y,
        net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner,
        net.minecraft.resources.Identifier style, boolean extraSpace, CallbackInfo ci
    ) {
        if (net.felix.utilities.Overall.tooltip.ModernTooltip.draw(
                (GuiGraphicsExtractor) (Object) this, font, components, x, y, positioner)) {
            ci.cancel();
        }
    }

    @Inject(method = "setComponentTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V", at = @At("HEAD"), cancellable = true)
    private void blockItemTooltipsWhenHelpOverlayOpen(Font textRenderer, List<Component> lines, int x, int y, CallbackInfo ci) {
        // Blockiere nur wenn Hilfe-Overlay offen ist
        if (net.felix.utilities.Overall.itemviewer.ui.FilterOverlayControls.isOverlayOpen()) {
            if (lines == null || lines.isEmpty()) {
                return;
            }
            
            // Liste bekannter Button-Tooltip-Texte, die NICHT blockiert werden sollen
            java.util.Set<String> allowedButtonTooltips = java.util.Set.of(
                "Hilfs Übersicht",
                "Filter",
                "Sonderzeichen",
                "Favoriten",
                "Linksklick: Nach Kit Suchen",
                "Rechtsklick: Kit auswählen",
                "ItemViewer einklappen",
                "ItemViewer ausklappen",
                "Anzahl",
                "Keine vorherige Seite",
                "Keine nächste Seite"
            );
            
            // Prüfe ob es ein bekannter Button-Tooltip ist
            boolean isAllowedTooltip = false;
            for (Component line : lines) {
                if (line != null) {
                    String text = line.getString().trim();
                    // Entferne Formatierungs-Codes für Vergleich
                    String cleanText = text.replaceAll("§[0-9a-fk-or]", "");
                    if (allowedButtonTooltips.contains(cleanText)) {
                        isAllowedTooltip = true;
                        break;
                    }
                    // Prüfe auch auf Hotkey-Zeilen (z.B. "(Hotkey: I)")
                    if (cleanText.startsWith("(Hotkey:")) {
                        isAllowedTooltip = true;
                        break;
                    }
                    // Clipboard-Seiten-Navigation (z.B. "Seite 2")
                    if (cleanText.startsWith("Seite ")) {
                        isAllowedTooltip = true;
                        break;
                    }
                    // Filter-Menü: Dropdown- und Operator-Tooltips
                    if (cleanText.startsWith("Klicken um ") && cleanText.endsWith("-Liste zu öffnen")) {
                        isAllowedTooltip = true;
                        break;
                    }
                    if (cleanText.startsWith("Klicken zum wechseln")) {
                        isAllowedTooltip = true;
                        break;
                    }
                }
            }
            
            // Blockiere alle Tooltips außer den erlaubten Button-Tooltips
            // Item-Tooltips haben normalerweise mehrere Zeilen oder enthalten Item-Informationen
            // Button-Tooltips haben normalerweise nur 1-2 Zeilen und sind in der erlaubten Liste
            // Diese Blockierung funktioniert für alle Screens, einschließlich InventoryScreen
            if (!isAllowedTooltip) {
                ci.cancel();
            }
        }
    }
}

