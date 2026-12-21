package net.felix.utilities.DragOverlay.editor;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.dock.OverlayDockStore;
import net.felix.utilities.Overall.language.ModTexts;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/** 20×20-Schalter direkt rechts neben „Alles zurücksetzen“. */
public final class OverlayMagnetButton extends AbstractWidget {
	private static final Identifier ICON = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/gui/magnet.png");

	public OverlayMagnetButton(int x, int y) {
		super(x, y, 20, 20, ModTexts.text("cclive.f6.magnet"));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (!this.active || !this.visible) {
			return false;
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !isMouseOver(event.x(), event.y())) {
			return false;
		}
		toggleMagnet();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!this.active || !this.visible || !this.isFocused()) {
			return false;
		}
		if (event.key() == InputConstants.KEY_RETURN
				|| event.key() == InputConstants.KEY_NUMPADENTER
				|| event.key() == InputConstants.KEY_SPACE) {
			toggleMagnet();
			return true;
		}
		return false;
	}

	private void toggleMagnet() {
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			playDownSound(client.getSoundManager());
		}
		OverlayDockStore.setMagnetEnabled(!OverlayDockStore.isMagnetEnabled());
		CCLiveUtilitiesConfig.HANDLER.save();
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		boolean enabled = OverlayDockStore.isMagnetEnabled();
		boolean hovered = isHoveredOrFocused();
		int fill = enabled
				? (hovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT)
				: (hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
		graphics.fill(getX(), getY(), getX() + width, getY() + height, fill);
		UiPanel.drawBorder(graphics, getX(), getY(), width, height, UiTheme.BORDER);
		if (isFocused()) {
			UiPanel.drawBorder(graphics, getX() - 1, getY() - 1, width + 2, height + 2, UiTheme.ACCENT);
		}
		Matrix3x2fStack matrices = graphics.pose();
		matrices.pushMatrix();
		matrices.translate(getX() + 2, getY() + 2);
		matrices.scale(16f / 24f, 16f / 24f);
		graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, 0, 0, 0.0f, 0.0f, 24, 24, 24, 24);
		matrices.popMatrix();
		if (isHovered()) {
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				graphics.setComponentTooltipForNextFrame(client.font, List.of(
						ModTexts.text("cclive.f6.magnet"),
						ModTexts.text("cclive.f6.magnet_keep")
				), mouseX, mouseY);
			}
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
