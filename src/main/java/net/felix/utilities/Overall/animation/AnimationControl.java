package net.felix.utilities.Overall.animation;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.PauseScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared control for big animations: blocks input, hides the HUD (and thereby any chat) like F1, skips on Escape
 * and draws them although the HUD is hidden. Client thread only.
 */
public final class AnimationControl {

	/** One animation, registered once with {@link #register}. */
	public interface Animation {
		boolean isRunning();

		default boolean blocksInput() {
			return isRunning();
		}

		/** May be true before {@link #isRunning()}, e.g. for a lead-in. */
		default boolean hidesHud() {
			return isRunning();
		}

		/** Skipped by the player with Escape. */
		void cancel();

		void render(GuiGraphicsExtractor g);

		/** True to be drawn on top of an open screen instead of under it. */
		default boolean rendersOverScreens() {
			return false;
		}
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/animation");
	private static final List<Animation> ANIMATIONS = new CopyOnWriteArrayList<>();
	// HUD visibility (F1) before an animation hid it; null while no animation controls it.
	private static Boolean hudHiddenBefore;

	private AnimationControl() {
	}

	public static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(AnimationControl::pollEscape);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
				ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> each(animation -> {
					if (animation.isRunning() && animation.rendersOverScreens()) {
						animation.render(g);
					}
				})));
	}

	public static void register(Animation animation) {
		ANIMATIONS.add(animation);
	}

	public static boolean isRunning() {
		return any(Animation::isRunning);
	}

	/** True while mouse, keyboard and slot clicks are swallowed. Releases always pass. */
	public static boolean isInputBlocked() {
		return any(Animation::blocksInput);
	}

	public static void cancelAll() {
		each(Animation::cancel);
	}

	/** Start of each HUD frame: hides the HUD like F1 or restores the player's own F1 state. */
	public static void updateHudVisibility() {
		Hud hud = Minecraft.getInstance().gui.hud;
		if (any(Animation::hidesHud)) {
			if (hudHiddenBefore == null) {
				hudHiddenBefore = hud.isHidden();
			}
			if (!hud.isHidden()) {
				hud.toggle();
			}
		} else if (hudHiddenBefore != null) {
			if (hud.isHidden() != hudHiddenBefore) {
				hud.toggle();
			}
			hudHiddenBefore = null;
		}
	}

	/** End of each HUD frame; HUD elements would be skipped while the HUD is hidden. */
	public static void renderHud(GuiGraphicsExtractor g) {
		boolean screenOpen = Minecraft.getInstance().gui.screen() != null;
		each(animation -> {
			if (animation.isRunning() && !(screenOpen && animation.rendersOverScreens())) {
				g.nextStratum();
				animation.render(g);
			}
		});
	}

	/** Runs the action for every animation; one that fails is logged and removed, so input and HUD come back. */
	private static void each(Consumer<Animation> action) {
		for (Animation animation : ANIMATIONS) {
			try {
				action.accept(animation);
			} catch (RuntimeException | LinkageError e) {
				ANIMATIONS.remove(animation);
				LOGGER.error("Animation {} failed and was removed", animation.getClass().getName(), e);
			}
		}
	}

	private static boolean any(Predicate<Animation> test) {
		boolean[] result = new boolean[1];
		each(animation -> result[0] |= test.test(animation));
		return result[0];
	}

	/** Besides the keyboard mixin: other mods (e.g. LabyMod) may consume the Escape event before it. */
	private static void pollEscape(Minecraft client) {
		if (isInputBlocked() && InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) {
			cancelAll();
			if (client.gui.screen() instanceof PauseScreen) {
				client.gui.setScreen(null);
			}
		}
	}
}
