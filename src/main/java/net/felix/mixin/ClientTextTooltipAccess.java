package net.felix.mixin;

import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Text of a finished tooltip line, for the modern tooltips. */
@Mixin(ClientTextTooltip.class)
public interface ClientTextTooltipAccess {
    @Accessor("text")
    FormattedCharSequence cclive$text();
}
