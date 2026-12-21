package net.felix.mixin;

import net.felix.utilities.Aincraft.combat.CombatFeature;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class CombatPacketMixin {

	@Inject(method = "handleAddEntity", at = @At("HEAD"), cancellable = true)
	private void cclive$spawn(ClientboundAddEntityPacket packet, CallbackInfo ci) {
		cancelIf(CombatFeature.onSpawn(packet), ci);
	}

	@Inject(method = "handleExplosion", at = @At("HEAD"), cancellable = true)
	private void cclive$explosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		cancelIf(CombatFeature.onExplosion(packet), ci);
	}

	@Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
	private void cclive$particles(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		cancelIf(CombatFeature.onParticles(packet), ci);
	}

	@Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
	private void cclive$entityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		cancelIf(CombatFeature.onEntityEvent(packet), ci);
	}

	/** At HEAD the mob still has its old health. */
	@Inject(method = "handleSetEntityData", at = @At("HEAD"))
	private void cclive$entityData(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
		CombatFeature.onEntityData(packet);
	}

	@Inject(method = "handleDamageEvent", at = @At("HEAD"))
	private void cclive$damage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
		CombatFeature.onDamage(packet);
	}

	private static void cancelIf(boolean handled, CallbackInfo ci) {
		if (handled) {
			ci.cancel();
		}
	}
}
