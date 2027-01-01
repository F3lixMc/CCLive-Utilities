package net.felix.utilities.Overall.eventsound.ui;

import java.time.Duration;
import net.felix.CCLiveUtilities;
import net.felix.utilities.Overall.eventsound.data.EventSoundKind;
import net.felix.utilities.Overall.eventsound.sound.EventSoundPlayer;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Gemeinsame Fläche für die Event-Sound-Menüs.
 */
final class EventSoundUi {
    private static final Identifier GEAR = Identifier.fromNamespaceAndPath(CCLiveUtilities.MOD_ID, "textures/alert_icons/alert_icons_settings.png");

    private EventSoundUi() {
    }

    static UiButton button(String label, Runnable onPress, int x, int y, int width, int height) {
        return button(label, UiButton.Variant.NORMAL, onPress, x, y, width, height, null);
    }

    static UiButton button(String label, Runnable onPress, int x, int y, int width, int height, String tooltip) {
        return button(label, UiButton.Variant.NORMAL, onPress, x, y, width, height, tooltip);
    }

    static UiButton button(String label, UiButton.Variant variant, Runnable onPress, int x, int y, int width, int height, String tooltip) {
        UiButton button = new UiButton(x, y, width, height, Component.literal(label), variant, onPress);
        if (tooltip != null && !tooltip.isBlank()) {
            button.setTooltip(Tooltip.create(Component.literal(tooltip)));
            button.setTooltipDelay(Duration.ZERO);
        }
        return button;
    }

    static UiButton stopButton(int x, int y) {
        return button("Stop", UiButton.Variant.NORMAL, EventSoundPlayer::stopAll, x, y, 56, UiTheme.BUTTON_HEIGHT, "Stoppt alle gerade laufenden Event-Sounds");
    }

    static void hoverTip(GuiGraphicsExtractor context, Font font, String text, int mouseX, int mouseY) {
        if (text == null || text.isBlank()) {
            return;
        }
        context.setTooltipForNextFrame(font, Component.literal(text), mouseX, mouseY);
    }

    static int kindColor(EventSoundKind kind) {
        if (kind == EventSoundKind.SMITHING) {
            return 0xFFFFAA00;
        }
        if (kind == EventSoundKind.BLUEPRINT) {
            return 0xFF3DDCFF;
        }
        return 0xFFC080FF;
    }

    static void drawGear(GuiGraphicsExtractor context, int x, int y, int size) {
        try {
            context.blit(RenderPipelines.GUI_TEXTURED, GEAR, x, y, 0.0f, 0.0f, size, size, size, size);
        } catch (RuntimeException ignored) {
            context.fill(x + 2, y + 2, x + size - 2, y + size - 2, UiTheme.TEXT);
        }
    }

    static void dim(GuiGraphicsExtractor context, int width, int height) {
        UiPanel.drawBackdrop(context, width, height);
    }

    static void surfaceBox(GuiGraphicsExtractor context, int x, int y, int width, int height) {
        context.fill(x, y, x + width, y + height, UiTheme.PANEL);
        UiPanel.drawBorder(context, x, y, width, height, UiTheme.BORDER);
    }

    static void text(GuiGraphicsExtractor context, Font font, String value, int x, int y, int color) {
        int opaque = (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
        context.text(font, value, x, y, opaque, false);
    }

    static String trim(Font font, String value, int width) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= width) {
            return value;
        }
        String ellipsis = "...";
        return font.plainSubstrByWidth(value, Math.max(0, width - font.width(ellipsis))) + ellipsis;
    }

    static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    static void drawBlueprintMessage(GuiGraphicsExtractor context, Font font, int x, int y, int width, String name, int nameColor) {
        context.fill(x, y, x + width, y + 22, UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, width, 22, UiTheme.BORDER);
        boolean empty = name == null || name.isBlank();
        String shownName = empty ? "<Name>" : name;
        int color = empty ? UiTheme.TEXT_MUTED : nameColor;
        int fixed = font.width("[Legend] Du erhältst  - [Bauplan]");
        String shown = trim(font, shownName, Math.max(8, width - 16 - fixed));
        int textX = x + 8;
        int textY = y + 7;
        textX = piece(context, font, "[", textX, textY, 0xFFFFFFFF);
        textX = piece(context, font, "Legend", textX, textY, 0xFFFFAA00);
        textX = piece(context, font, "] Du erhältst ", textX, textY, 0xFFFFFFFF);
        textX = piece(context, font, shown, textX, textY, color);
        textX = piece(context, font, " - ", textX, textY, 0xFFFFFFFF);
        piece(context, font, "[Bauplan]", textX, textY, 0xFF00AAAA);
    }

    private static int piece(GuiGraphicsExtractor context, Font font, String value, int x, int y, int color) {
        text(context, font, value, x, y, color);
        return x + font.width(value);
    }
}
