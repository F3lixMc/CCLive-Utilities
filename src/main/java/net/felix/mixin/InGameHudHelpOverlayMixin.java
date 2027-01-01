package net.felix.mixin;

import net.felix.utilities.Overall.itemviewer.ui.FilterOverlayControls;
import net.felix.utilities.Overall.itemviewer.ui.HelpOverlay;
import net.felix.utilities.Overall.smithingaura.SmithingAura;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin für Gui, um das Hilfe-Overlay nach allen Screen-Render-Layern zu rendern
 * Wird am RETURN-Punkt injiziert, um sicherzustellen, dass es wirklich über allen Items liegt
 */
@SuppressWarnings("unused")
@Mixin(Hud.class)
public abstract class InGameHudHelpOverlayMixin {

    /** Hides the HUD (and thereby the chat) like F1 while an animation runs. */
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void cclive$updateHudVisibility(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        net.felix.utilities.Overall.animation.AnimationControl.updateHudVisibility();
    }

    /** Drawn here instead of as HUD elements, because those are skipped while the HUD is hidden. */
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void cclive$renderAnimations(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        net.felix.utilities.Overall.animation.AnimationControl.renderHud(context);
    }
    
    /**
     * Injiziert am RETURN-Punkt der render-Methode, um sicherzustellen, dass das Hilfe-Overlay
     * wirklich nach allen Screen-Render-Layern gerendert wird (auch nach Items)
     */
    @Inject(method = "extractRenderState", at = @At(value = "RETURN"))
    private void renderHelpOverlayAtReturn(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        // Rendere Help-Overlay nur wenn ein Screen offen ist und das Overlay geöffnet ist
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        if (client == null || client.gui.screen() == null || !FilterOverlayControls.isOverlayOpen()) {
            return;
        }
        // Das HUD liegt vor dem Inventar. Dort zeichnet InventoryScreenMixin die Hilfe nach der Rangliste.
        if (client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
            return;
        }
        HelpOverlay.renderHelpOverlay(context);
        FilterOverlayControls.renderFilterOverlay(context);
    }

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void cclive$smithingAuraBack(GuiGraphicsExtractor context, int x, int y, DeltaTracker tickCounter, Player player,
            ItemStack stack, int number, CallbackInfo ci) {
        SmithingAura.drawHotbarSlotBack(context, x, y, player, stack, number);
    }

    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void cclive$smithingAuraFront(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        SmithingAura.drawHotbarFront(context);
    }
}

