package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.ArrayList;
import java.util.List;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.HudMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Timing and sounds of the effect when a module (Erzbrecher, Holzhacker) breaks several blocks. */
final class MultiBreakEffect {

	/** Delay between two blocks, the server breaks them almost at once. */
	static final long STEP_MS = 55L;
	static final long STRIKE_MS = 900L;
	static final long OPENING_MS = 650L;
	static final long FINALE_MS = 800L;
	/** Pause after the last block before the finale. */
	private static final long FINALE_DELAY_MS = 120L;
	private static final int FINALE_MIN_BLOCKS = 3;
	private static final int MAX_STRIKES = 40;
	/** Major pentatonic scale in semitones, so the rising notes always sound good. */
	private static final int[] SCALE = {0, 2, 4, 7, 9};
	private static final int MAX_NOTE = 12;

	/** Look and sound of a module. A new module is one more constant. */
	enum Style {
		ORE(0xFF9A2E, 0xFFF0B8, 0x8C4A16, new MultiBreakLook.Lightning()) {
			@Override
			void openingSound() {
				play(SoundEvents.TRIDENT_THUNDER.value(), 1.7f, 0.5f);
				play(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 1);
			}

			@Override
			void strikeSound(float pitch) {
				play(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 1);
				play(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f + pitch * 0.4f, 0.8f);
			}
		},
		WOOD(0x5FD13A, 0xE4FFC9, 0x2F6B1F, new MultiBreakLook.Blade()) {
			@Override
			void openingSound() {
				play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 1);
				play(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.5f, 0.4f);
			}

			@Override
			void strikeSound(float pitch) {
				play(SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), pitch, 1);
				play(SoundEvents.AXE_STRIP.value(), 0.7f + pitch * 0.4f, 0.8f);
			}
		};

		/** The three colors are also the frame of the resource bar. */
		final int color;
		final int highlight;
		final int shade;
		private final MultiBreakLook look;

		Style(int color, int highlight, int shade, MultiBreakLook look) {
			this.color = color;
			this.highlight = highlight;
			this.shade = shade;
			this.look = look;
		}

		abstract void openingSound();

		abstract void strikeSound(float pitch);

		private static void finaleSound() {
			play(SoundEvents.FIREWORK_ROCKET_BLAST, 1.2f, 0.8f);
			play(SoundEvents.NOTE_BLOCK_BELL.value(), 2, 1);
		}
	}

	private record Strike(Vec3 from, Vec3 to, Style style, int index, long start) {
	}

	/** Opening or finale. */
	private record Accent(Vec3 center, Style style, float power, boolean opening, long start) {
	}

	private final List<Strike> waiting = new ArrayList<>();
	private final List<Strike> running = new ArrayList<>();
	private final List<Accent> accents = new ArrayList<>();
	private Strike last;

	/** @param index position in the chain, 1 for the first block the module broke */
	void add(Vec3 from, Vec3 to, Style style, int index, long start) {
		if (waiting.size() + running.size() < MAX_STRIKES) {
			waiting.add(new Strike(from, to, style, index, start));
		}
	}

	void clear() {
		waiting.clear();
		running.clear();
		accents.clear();
		last = null;
	}

	/** Runs every tick and every frame. @param shockwaves the finale consists of them, so it needs them */
	void update(long now, boolean sound, boolean shockwaves) {
		running.removeIf(strike -> now - strike.start >= STRIKE_MS);
		accents.removeIf(accent -> now - accent.start >= (accent.opening ? OPENING_MS : FINALE_MS));
		waiting.removeIf(strike -> {
			if (now < strike.start) {
				return false;
			}
			begin(strike, sound);
			return true;
		});
		if (last != null && waiting.isEmpty() && now - last.start >= FINALE_DELAY_MS) {
			if (shockwaves && last.index >= FINALE_MIN_BLOCKS) {
				accents.add(new Accent(last.to, last.style, power(last), false, now));
				if (sound) {
					Style.finaleSound();
				}
			}
			last = null;
		}
	}

	private void begin(Strike strike, boolean sound) {
		if (strike.index == 1) {
			accents.add(new Accent(strike.from, strike.style, 1, true, strike.start));
		}
		if (sound) {
			if (strike.index == 1) {
				strike.style.openingSound();
			}
			strike.style.strikeSound(pitch(strike.index));
		}
		running.add(strike);
		last = strike;
	}

	void render(GuiGraphicsExtractor context, HudGeometry.Projector projector, boolean shockwaves, long now) {
		if (running.isEmpty() && accents.isEmpty()) {
			return;
		}
		HudMesh mesh = new HudMesh();
		for (Accent accent : accents) {
			MultiBreakLook.Brush brush = brush(mesh, projector, accent.style, shockwaves);
			if (accent.opening) {
				accent.style.look.opening(brush, accent.center, now - accent.start);
			} else {
				accent.style.look.finale(brush, accent.center, now - accent.start, accent.power);
			}
		}
		for (Strike strike : running) {
			strike.style.look.strike(brush(mesh, projector, strike.style, shockwaves), strike.from, strike.to,
					now - strike.start, power(strike), strike.to.hashCode() + strike.index);
		}
		mesh.submit(context);
	}

	private static MultiBreakLook.Brush brush(HudMesh mesh, HudGeometry.Projector projector, Style style,
			boolean shockwaves) {
		return new MultiBreakLook.Brush(mesh, projector, style.color, style.highlight, style.shade, shockwaves);
	}

	private static float power(Strike strike) {
		return Math.min(1.5f, 1 + strike.index * 0.03f);
	}

	private static float pitch(int index) {
		int note = Math.min(index - 1, MAX_NOTE - 1);
		int semitones = SCALE[note % SCALE.length] + 12 * (note / SCALE.length);
		return (float) Math.min(2, 0.6 * Math.pow(2, semitones / 12.0));
	}

	/** Own volume setting, otherwise only the master volume counts. */
	private static void play(SoundEvent sound, float pitch, float volume) {
		float setting = CCLiveUtilitiesConfig.HANDLER.instance().farmzoneMultiBreakVolume / 100f;
		Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(
				sound.location(), SoundSource.MASTER, volume * setting, pitch, SoundInstance.createUnseededRandom(),
				false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
	}
}
