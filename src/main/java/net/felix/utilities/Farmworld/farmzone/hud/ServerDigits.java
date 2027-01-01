package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.HashMap;
import java.util.Map;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Text in the font of the server HUD. Falls back to the normal font if the pack lacks a glyph. */
final class ServerDigits {

	/** The server font is drawn lower than the normal font (ascent -4 instead of 7). */
	private static final int DROP = 11;
	/** The server moves its glyphs together by one pixel. */
	private static final int TIGHTEN = 1;

	private final Map<Character, Character> glyphs = new HashMap<>();

	/** Reads the glyphs again, the resource pack may have changed. */
	void reset() {
		glyphs.clear();
	}

	int width(String text) {
		String server = toServerFont(text);
		Font font = Minecraft.getInstance().font;
		return server != null ? font.width(server) - TIGHTEN * server.length() : font.width(text);
	}

	/** Draws at the origin of the pose. */
	void draw(GuiGraphicsExtractor context, String text, int color) {
		String server = toServerFont(text);
		Font font = Minecraft.getInstance().font;
		if (server == null) {
			context.text(font, text, 0, 0, color, true);
			return;
		}
		int x = 0;
		for (int i = 0; i < server.length(); i++) {
			String glyph = server.substring(i, i + 1);
			context.text(font, glyph, x, -DROP, color, true);
			x += font.width(glyph) - TIGHTEN;
		}
	}

	private String toServerFont(String text) {
		if (glyphs.isEmpty()) {
			ZeichenUtility.getAincraftFontFirstLine().forEach((glyph, decoded) -> {
				if (decoded.length() == 1) {
					glyphs.put(decoded.charAt(0), glyph);
				}
			});
		}
		StringBuilder result = new StringBuilder();
		for (char character : text.toCharArray()) {
			Character glyph = glyphs.get(character);
			if (glyph == null) {
				return null;
			}
			result.append(glyph.charValue());
		}
		return result.toString();
	}
}
