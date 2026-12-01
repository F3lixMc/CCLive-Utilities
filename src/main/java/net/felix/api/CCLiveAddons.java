package net.felix.api;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.OptionGroup;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads the installed {@link CCLiveAddon}s. A failing addon is logged and never breaks the main mod. */
public final class CCLiveAddons {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/addons");
	private static final List<CCLiveAddon> ADDONS = new ArrayList<>();

	private CCLiveAddons() {
	}

	public static void initialize() {
		for (EntrypointContainer<CCLiveAddon> container : FabricLoader.getInstance()
				.getEntrypointContainers("cclive-utilities", CCLiveAddon.class)) {
			String id = container.getProvider().getMetadata().getId();
			try {
				CCLiveAddon addon = container.getEntrypoint();
				addon.onInitialize();
				ADDONS.add(addon);
				LOGGER.info("Loaded addon {}", id);
			} catch (Exception | LinkageError e) {
				LOGGER.error("Addon {} failed to load", id, e);
			}
		}
	}

	/** The "Addons" config tab, or an empty list if no addon has options. */
	public static List<ConfigCategory> configCategories() {
		List<OptionGroup> groups = new ArrayList<>();
		for (CCLiveAddon addon : ADDONS) {
			try {
				OptionGroup group = addon.createOptions();
				if (group != null) {
					groups.add(group);
				}
			} catch (Exception | LinkageError e) {
				LOGGER.error("Options of addon {} failed", addon.getClass().getName(), e);
			}
		}
		return groups.isEmpty() ? List.of()
				: List.of(ConfigCategory.createBuilder().name(Component.literal("Addons")).groups(groups).build());
	}

	public static void saveOptions() {
		for (CCLiveAddon addon : ADDONS) {
			try {
				addon.saveOptions();
			} catch (Exception | LinkageError e) {
				LOGGER.error("Saving options of addon {} failed", addon.getClass().getName(), e);
			}
		}
	}
}
