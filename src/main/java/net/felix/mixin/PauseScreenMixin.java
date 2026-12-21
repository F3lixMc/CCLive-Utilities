package net.felix.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Supplier;
import net.felix.utilities.Overall.stats.CcStatisticsScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Replaces the pause menu's "Statistiken" button action with {@link CcStatisticsScreen} when enabled.
 */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {

	@Shadow
	@Final
	private static Component STATS;

	@WrapOperation(
			method = "createPauseMenu",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/screens/PauseScreen;openScreenButton(Lnet/minecraft/network/chat/Component;Ljava/util/function/Supplier;)Lnet/minecraft/client/gui/components/Button;"))
	private Button cclive$replaceStatsButton(PauseScreen instance, Component text, Supplier<Screen> screenSupplier,
			Operation<Button> original) {
		if (text == STATS || (text != null && text.equals(STATS))) {
			Supplier<Screen> wrapped = () -> CcStatisticsScreen.shouldReplaceVanillaPauseButton()
					? new CcStatisticsScreen(instance)
					: screenSupplier.get();
			return original.call(instance, text, wrapped);
		}
		return original.call(instance, text, screenSupplier);
	}
}
