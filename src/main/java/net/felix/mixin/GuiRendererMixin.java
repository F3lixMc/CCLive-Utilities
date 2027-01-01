package net.felix.mixin;

import net.felix.utilities.Overall.smithingaura.SmithingAura;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the smithing aura where the items lie in the item atlas. Known before the GUI meshes are built. */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin {

	@Inject(method = "prepare", at = @At("HEAD"))
	private void cclive$beginAuraFrame(CallbackInfo ci) {
		SmithingAura.beginGuiFrame();
	}

	@Inject(method = "submitBlitFromItemAtlas", at = @At("HEAD"))
	private void cclive$recordAtlasSlot(GuiItemRenderState item, GuiItemAtlas.SlotView slot, CallbackInfo ci) {
		SmithingAura.recordAtlasSlot(item, slot);
	}
}
