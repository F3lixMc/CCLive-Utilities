package net.felix.utilities.Other.hud;

import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Sounds of animations with their own volume setting, otherwise only the master volume counts.
 *
 * @param volume from 0 to 1, nothing is played at 0
 */
public record EffectSounds(DoubleSupplier volume) {

	public void play(SoundEvent sound, float pitch, float loudness) {
		playDelayed(sound, pitch, loudness, 0);
	}

	public void playDelayed(SoundEvent sound, float pitch, float loudness, long delayMs) {
		float setting = (float) volume.getAsDouble();
		if (setting <= 0) {
			return;
		}
		SoundInstance instance = new SimpleSoundInstance(sound.location(), SoundSource.MASTER, loudness * setting, pitch,
				SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
		int ticks = (int) (delayMs / 50);
		if (ticks > 0) {
			Minecraft.getInstance().getSoundManager().playDelayed(instance, ticks);
		} else {
			Minecraft.getInstance().getSoundManager().play(instance);
		}
	}
}
