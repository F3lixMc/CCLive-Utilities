package net.felix.mixin;

import net.felix.utilities.Aincraft.cointracker.CoinTrackerCustomSidebar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SuppressWarnings("unused")
@Mixin(Hud.class)
public abstract class InGameHudScoreboardMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    public abstract Font getFont();

    /**
     * Modern tab list: Hud calls PlayerTabOverlay.extractRenderState here; we draw instead when
     * Cactus Clicker widgets are present. Wrapped in Hud because injections into PlayerTabOverlay
     * never fired in game with LabyMod.
     */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
            method = "extractTabList",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V")
    )
    private void cclive$modernTab(net.minecraft.client.gui.components.PlayerTabOverlay tabList, GuiGraphicsExtractor context,
            int screenWidth, net.minecraft.world.scores.Scoreboard scoreboard, Objective objective,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        if (!net.felix.utilities.Overall.tabwidgets.ModernTab.render(context, screenWidth, minecraft)) {
            original.call(tabList, context, screenWidth, scoreboard, objective);
        }
    }

    @Inject(
            method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void cclive$replaceScoreboardSidebar(
            GuiGraphicsExtractor context,
            Objective objective,
            CallbackInfo ci) {
        if (!CoinTrackerCustomSidebar.shouldReplaceVanillaSidebar()) {
            return;
        }

        ci.cancel();
        CoinTrackerCustomSidebar.render(context, objective, getFont(), minecraft);
    }
}
