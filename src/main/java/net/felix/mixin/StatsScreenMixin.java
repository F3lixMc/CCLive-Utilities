package net.felix.mixin;

import java.util.Arrays;
import net.felix.utilities.Overall.stats.StatisticsTab;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Appends the own tab to the vanilla statistics screen (the bar is built while loading and again after). */
@Mixin(StatsScreen.class)
public abstract class StatsScreenMixin {

	@ModifyArg(method = { "init", "onStatsUpdated" }, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/tabs/MenuTabBar$Builder;addTabs([Lnet/minecraft/client/gui/components/tabs/Tab;)Lnet/minecraft/client/gui/components/tabs/MenuTabBar$Builder;"))
	private Tab[] cclive$addStatisticsTab(Tab[] tabs) {
		if (!StatisticsTab.isEnabled()) {
			return tabs;
		}
		// Last, because vanilla addresses its own tabs by index.
		Tab[] extended = Arrays.copyOf(tabs, tabs.length + 1, Tab[].class);
		extended[tabs.length] = new StatisticsTab();
		return extended;
	}
}
