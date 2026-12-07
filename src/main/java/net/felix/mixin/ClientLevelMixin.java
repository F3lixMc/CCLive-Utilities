package net.felix.mixin;

import net.felix.utilities.Farmworld.farmzone.hud.FarmzoneHud;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

	/** At HEAD the level still holds the old block. */
	@Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
	private void cclive$onServerBlockChange(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
		FarmzoneHud.onServerBlockChange((ClientLevel) (Object) this, pos, state);
	}

	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
			at = @At("HEAD"), cancellable = true)
	private void cclive$interceptSound(Entity except, double x, double y, double z, Holder<SoundEvent> sound,
			SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
		ClientLevel level = (ClientLevel) (Object) this;
		if (FarmzoneHud.interceptSound(sound.value(),
				() -> level.playSeededSound(except, x, y, z, sound, source, volume, pitch, seed))) {
			ci.cancel();
		}
	}

	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
			at = @At("HEAD"), cancellable = true)
	private void cclive$interceptEntitySound(Entity except, Entity origin, Holder<SoundEvent> sound,
			SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
		ClientLevel level = (ClientLevel) (Object) this;
		if (FarmzoneHud.interceptSound(sound.value(),
				() -> level.playSeededSound(except, origin, sound, source, volume, pitch, seed))) {
			ci.cancel();
		}
	}
}
