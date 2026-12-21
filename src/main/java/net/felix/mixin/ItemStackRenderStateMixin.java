package net.felix.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.felix.utilities.Overall.smithingaura.ItemSmithingState;
import net.felix.utilities.Overall.smithingaura.SmithingAura;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the smithing state of the stack and draws the aura along with the item model. */
@Mixin(ItemStackRenderState.class)
public abstract class ItemStackRenderStateMixin implements SmithingAura.StateHolder {

	@Shadow
	ItemDisplayContext displayContext;

	@Unique
	private ItemSmithingState cclive$smithingState;

	@Override
	public void cclive$setSmithingState(ItemSmithingState state) {
		cclive$smithingState = state;
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void cclive$clearSmithingState(CallbackInfo ci) {
		cclive$smithingState = null;
	}

	@Inject(method = "submit", at = @At("TAIL"))
	private void cclive$submitSmithingAura(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay,
			int outlineColor, CallbackInfo ci) {
		if (cclive$smithingState != null && SmithingAura.hasWorldAura(displayContext)) {
			SmithingAura.submitHeld((ItemStackRenderState) (Object) this, cclive$smithingState, displayContext, poseStack, collector);
		}
	}
}
