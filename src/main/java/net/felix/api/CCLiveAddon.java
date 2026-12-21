package net.felix.api;

import dev.isxander.yacl3.api.OptionGroup;

/**
 * Entry point of an addon. An addon is a normal Fabric mod that depends on {@code cclive-utilities} and lists its
 * implementation in {@code fabric.mod.json} under {@code "entrypoints": {"cclive-utilities": ["my.AddonClass"]}}.
 * <p>
 * Useful hooks: {@code CraftTracker} (crafts and stars), {@code AnimationControl} (animations that block input and
 * hide the HUD), {@code StarforgedAnimationUtility.playPreview}.
 */
public interface CCLiveAddon {

	/** Called once on the client after the main mod is initialized. */
	void onInitialize();

	/** Options for the "Addons" tab of the mod config, or null for none. Built anew for every config screen. */
	default OptionGroup createOptions() {
		return null;
	}

	/** Called when the config screen saves; the addon stores its own options. */
	default void saveOptions() {
	}
}
