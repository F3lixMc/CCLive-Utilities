package net.felix.mixin;

import net.felix.utilities.Overall.smithingaura.SmithingAura;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Passes the smithing state of the stack on to its render state. */
@Mixin(ItemModelResolver.class)
public class ItemModelResolverMixin {

	@Inject(method = "appendItemLayers", at = @At("HEAD"))
	private void cclive$resolveSmithingState(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context,
			Level level, ItemOwner owner, int seed, CallbackInfo ci) {
		SmithingAura.onItemResolved(state, stack, context, owner);
	}
}
