package net.felix.mixin;

import net.felix.utilities.Aincraft.combat.CombatFeature;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public abstract class CombatParticleMixin {

	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private void cclive$hideParticles(Particle particle, CallbackInfo ci) {
		if (CombatFeature.hidesParticles()) {
			ci.cancel();
		}
	}
}
