package net.felix.utilities.Overall.tooltip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.felix.utilities.Overall.tooltip.TooltipLayout.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Colors, text, icons and shapes of the modern tooltips. Coordinates are layout pixels from the top left corner of
 * the tooltip. Widths are cached for the life of the canvas, i.e. while the tooltip stays the same.
 */
public class TooltipCanvas {

	// Same colors as the dark menus of the mod
	public static final int PANEL = 0xFF141519;
	public static final int SURFACE = 0xFF1C1E24;
	public static final int BORDER = 0xFF2E323C;
	public static final int TEXT = 0xE8EAED;
	public static final int MUTED = 0x9AA0AC;
	public static final int SELECTED = 0x55E07A;
	public static final int LINE = 10;
	public static final int ICON = 8;
	public static final int TAG_HEIGHT = 10;

	private static final int MOUSE_WIDTH = 8;
	private static final int OWN_WIDTH = TooltipIcons.OWN_COUNT * 16;
	private static final int OWN_HEIGHT = 36;
	private static final int BOLD_OFFSET = 0xE000;
	private static final FontDescription[] FONTS = new FontDescription[7];
	private static final Identifier OWN_ICONS =
			Identifier.fromNamespaceAndPath("cclive-utilities", "textures/gui/tooltip_icons.png");
	private static final Map<String, Boolean> TEXTURES = new HashMap<>();
	private static final Map<String, ItemStack> ITEMS = new HashMap<>();
	private static long texturesCheckedAt;

	static {
		for (int density = 2; density < FONTS.length; density++) {
			FONTS[density] = new FontDescription.Resource(
					Identifier.fromNamespaceAndPath("cclive-utilities", "tooltip_" + density));
		}
	}

	protected final Font font;
	protected GuiGraphicsExtractor graphics;
	/** Screen pixels per layout pixel. */
	protected float density;
	private FontDescription smoothFont;
	private final Map<List<Run>, Integer> runWidths = new IdentityHashMap<>();
	private final Map<String, Integer> stringWidths = new HashMap<>();
	private final Map<List<Run>, List<Run>> boldRuns = new IdentityHashMap<>();
	private final Map<List<Run>, List<Inline>> inlines = new IdentityHashMap<>();

	protected TooltipCanvas(Font font) {
		this.font = font;
	}

	/** Has to be called after a change of the density, the fonts have different widths. */
	protected final void selectFont(boolean smooth) {
		smoothFont = smooth ? FONTS[Math.clamp(Math.round(density), 2, FONTS.length - 1)] : null;
		runWidths.clear();
		stringWidths.clear();
	}

	public record Size(int width, int height) {
	}

	public interface CellDrawer {
		void draw(int index, int x, int y);
	}

	/** Places cells in rows. Only measures if there is no drawer. */
	public static Size flow(int count, IntUnaryOperator cellWidth, int cellHeight, int gapX, int gapY, int maxWidth, CellDrawer drawer) {
		int x = 0;
		int y = 0;
		int widest = 0;
		for (int i = 0; i < count; i++) {
			int cell = cellWidth.applyAsInt(i);
			if (x > 0 && x + cell > maxWidth) {
				x = 0;
				y += cellHeight + gapY;
			}
			if (drawer != null) {
				drawer.draw(i, x, y);
			}
			widest = Math.max(widest, x + cell);
			x += cell + gapX;
		}
		return new Size(widest, y + cellHeight);
	}

	public int lineWidth(Line line) {
		int total = 0;
		for (Inline inline : inlines(line)) {
			total += inlineWidth(inline);
		}
		return line.right().isEmpty() ? total : total + 12 + runsWidth(line.right());
	}

	private List<Inline> inlines(Line line) {
		return inlines.computeIfAbsent(line.runs(), TooltipLayout::inlines);
	}

	private int inlineWidth(Inline inline) {
		return switch (inline) {
			case Text text -> runsWidth(text.runs());
			case Mouse mouse -> (mouse.shift() ? keyWidth("Shift") + 2 : 0) + MOUSE_WIDTH + 4;
			case Key key -> keyWidth(key.name()) + 4;
		};
	}

	public void drawLine(Line line, int x, int y, int available, boolean center) {
		if (center && line.centered()) {
			x += Math.max(0, (available - lineWidth(line)) / 2);
		}
		int cursor = x;
		for (Inline inline : inlines(line)) {
			switch (inline) {
				case Text text -> drawRuns(text.runs(), cursor, y);
				case Mouse mouse -> {
					int mouseX = cursor;
					if (mouse.shift()) {
						drawKey("Shift", cursor, y - 1);
						mouseX += keyWidth("Shift") + 2;
					}
					drawMouse(mouse.button(), mouseX, y - 1);
				}
				case Key key -> drawKey(key.name(), cursor, y - 1);
			}
			cursor += inlineWidth(inline);
		}
		if (!line.right().isEmpty()) {
			drawRuns(line.right(), x + available - runsWidth(line.right()), y);
		}
	}

	public int keyWidth(String name) {
		return stringWidth(name) + 6;
	}

	public void drawKey(String name, int x, int y) {
		int keyWidth = keyWidth(name);
		roundRect(x, y, keyWidth, 10, 2, 0xFF4A5060);
		roundRect(x, y, keyWidth, 9, 2, 0xFF343946);
		drawString(name, x + 3, y + 1, TEXT);
	}

	/** As tall as a key, in whole screen pixels per texture pixel. The texture has a 16 and a 20 pixel version. */
	public void drawMouse(int button, int x, int y) {
		int target = Math.round(10 * density);
		int small = 15 * Math.max(1, Math.round(target / 15f));
		int large = 20 * Math.max(1, Math.round(target / 20f));
		boolean useSmall = Math.abs(small - target) < Math.abs(large - target);
		int pixel = useSmall ? small / 15 : large / 20;
		int cell = useSmall ? 16 : 20;
		int artHeight = useSmall ? small : large;
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.scale(1f / density, 1f / density);
		graphics.blit(RenderPipelines.GUI_TEXTURED, OWN_ICONS, Math.round(x * density) - (useSmall ? 2 : 3) * pixel,
				Math.round(y * density) + (target - artHeight) / 2, button * cell * pixel, useSmall ? 0f : 16f * pixel,
				cell * pixel, cell * pixel, OWN_WIDTH * pixel, OWN_HEIGHT * pixel);
		pose.popMatrix();
	}

	public Line bold(Line line) {
		return new Line(bold(line.runs()), line.right(), line.centered());
	}

	public List<Run> bold(List<Run> runs) {
		return boldRuns.computeIfAbsent(runs, TooltipCanvas::makeBold);
	}

	private static List<Run> makeBold(List<Run> runs) {
		List<Run> result = new ArrayList<>(runs.size());
		for (Run run : runs) {
			result.add(new Run(run.text(), run.color(), style(run).withBold(true)));
		}
		return result;
	}

	private static Style style(Run run) {
		return run.style() instanceof Style style ? style : Style.EMPTY;
	}

	public int runsWidth(List<Run> runs) {
		return runs.isEmpty() ? 0 : runWidths.computeIfAbsent(runs, r -> font.width(sequence(r)));
	}

	public int stringWidth(String text) {
		return text.isEmpty() ? 0 : stringWidths.computeIfAbsent(text, t -> font.width(sequence(List.of(new Run(t, TEXT, null)))));
	}

	public void drawRuns(List<Run> runs, int x, int y) {
		if (!runs.isEmpty()) {
			graphics.text(font, sequence(runs), x, y, 0xFF000000 | TEXT, false);
		}
	}

	public void drawString(String text, int x, int y, int color) {
		drawRuns(List.of(new Run(text, color, null)), x, y);
	}

	/** Text in the smooth font. Glyphs of the server stay in their own font. */
	private FormattedCharSequence sequence(List<Run> runs) {
		return sink -> {
			int index = 0;
			for (Run run : runs) {
				Style original = style(run);
				boolean replaceable = smoothFont != null && FontDescription.DEFAULT.equals(original.getFont());
				// The simulated bold of bitmap fonts is hard to read at this size
				Style glyph = original.withBold(false).withColor(isServerGlyphText(run.text()) ? run.color() : readable(run.color()));
				Style smooth = replaceable ? glyph.withFont(smoothFont) : glyph;
				for (int i = 0; i < run.text().length(); ) {
					int codePoint = run.text().codePointAt(i);
					i += Character.charCount(codePoint);
					boolean useSmooth = replaceable && isSmooth(codePoint);
					boolean useBold = useSmooth && original.isBold() && codePoint < 0x180;
					if (!sink.accept(index++, useSmooth ? smooth : glyph, useBold ? codePoint + BOLD_OFFSET : codePoint)) {
						return false;
					}
				}
			}
			return true;
		};
	}

	/** Characters contained in the smooth font. */
	private static boolean isSmooth(int c) {
		return c >= 0x20 && c < 0x7F || c >= 0xA0 && c < 0x180
				|| c == 0x2013 || c == 0x2014 || c == 0x2018 || c == 0x2019 || c >= 0x201C && c <= 0x201E
				|| c == 0x2022 || c == 0x2026 || c == 0x20AC || c >= 0x2190 && c <= 0x2193 || c == 0x2212;
	}

	private static boolean isServerGlyphText(String text) {
		return text.chars().anyMatch(c -> c >= 0x3400 && c <= 0x4DBF);
	}

	public static boolean hasIcon(String icon) {
		if (icon == null) {
			return false;
		}
		if (icon.startsWith(TooltipIcons.OWN)) {
			return true;
		}
		if (!icon.startsWith("textures/")) {
			return !item(icon).isEmpty();
		}
		long now = System.currentTimeMillis();
		if (now - texturesCheckedAt > 5000) {
			// The server pack can be loaded or changed at any time
			TEXTURES.clear();
			texturesCheckedAt = now;
		}
		return TEXTURES.computeIfAbsent(icon, path -> Minecraft.getInstance().getResourceManager()
				.getResource(Identifier.withDefaultNamespace(path)).isPresent());
	}

	private static ItemStack item(String id) {
		return ITEMS.computeIfAbsent(id, key -> BuiltInRegistries.ITEM.get(Identifier.withDefaultNamespace(key))
				.map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY));
	}

	public boolean drawIcon(String icon, int x, int y) {
		if (!hasIcon(icon)) {
			return false;
		}
		boolean own = icon.startsWith(TooltipIcons.OWN);
		if (own || icon.startsWith("textures/")) {
			// Whole screen pixels per texture pixel, centered in the icon box
			int size = 16 * Math.max(1, Math.round(ICON * density / 16f));
			int offset = Math.round((ICON * density - size) / 2f);
			var pose = graphics.pose();
			pose.pushMatrix();
			pose.scale(1f / density, 1f / density);
			Identifier texture = own ? OWN_ICONS : Identifier.withDefaultNamespace(icon);
			int u = own ? Integer.parseInt(icon.substring(TooltipIcons.OWN.length())) * size : 0;
			graphics.blit(RenderPipelines.GUI_TEXTURED, texture, Math.round(x * density) + offset,
					Math.round(y * density) + offset, u, 0f, size, size,
					own ? OWN_WIDTH * size / 16 : size, own ? OWN_HEIGHT * size / 16 : size);
			pose.popMatrix();
			return true;
		}
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(ICON / 16f, ICON / 16f);
		graphics.fakeItem(item(icon), 0, 0);
		pose.popMatrix();
		return true;
	}

	/** Filled rectangle with round corners, drawn in screen pixels. */
	public void roundRect(float x, float y, float rectWidth, float rectHeight, float radius, int color) {
		int left = Math.round(x * density);
		int top = Math.round(y * density);
		int right = Math.max(left + 1, Math.round((x + rectWidth) * density));
		int bottom = Math.max(top + 1, Math.round((y + rectHeight) * density));
		int r = Math.min(Math.round(radius * density), Math.min(right - left, bottom - top) / 2);
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.scale(1f / density, 1f / density);
		// Rows with the same inset are one rectangle, every rectangle costs time in the GUI renderer. They overlap and
		// span the full height: the renderer rounds the bounds of thin strips and may then put them below the border
		for (int i = 0; i < r; ) {
			int inset = cornerInset(r, i);
			int end = i + 1;
			while (end < r && cornerInset(r, end) == inset) {
				end++;
			}
			graphics.fill(left + inset, top + i, right - inset, bottom - i, color);
			i = end;
		}
		if (top + r < bottom - r) {
			graphics.fill(left, top + r, right, bottom - r, color);
		}
		pose.popMatrix();
	}

	private static int cornerInset(int radius, int row) {
		float dy = radius - row - 0.5f;
		return Math.round(radius - (float) Math.sqrt(radius * radius - dy * dy));
	}

	/** Lightens colors that are too dark for the dark panel. */
	public static int readable(int color) {
		float luminance = ((color >> 16 & 0xFF) * 0.3f + (color >> 8 & 0xFF) * 0.59f + (color & 0xFF) * 0.11f) / 255f;
		return luminance >= 0.5f ? color : mix(color, 0xFFFFFF, (0.5f - luminance) * 0.9f) & 0xFFFFFF;
	}

	/** Opaque color between two colors. */
	public static int mix(int from, int to, float amount) {
		int result = 0xFF;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int a = from >> shift & 0xFF;
			int b = to >> shift & 0xFF;
			result = result << 8 | Math.round(a + (b - a) * amount);
		}
		return result;
	}

	public int tagWidth(Tag tag, boolean icon) {
		return stringWidth(tag.text()) + 8 + (icon && hasIcon(TooltipIcons.modifier(tag.text())) ? ICON + 1 : 0);
	}

	public int drawTag(Tag tag, int x, int y, boolean icon) {
		int color = readable(tag.color());
		int tagWidth = tagWidth(tag, icon);
		roundRect(x, y, tagWidth, TAG_HEIGHT, 3, mix(PANEL, color, 0.5f));
		roundRect(x + 0.5f, y + 0.5f, tagWidth - 1, TAG_HEIGHT - 1, 2.5f, mix(PANEL, color, 0.2f));
		int textX = x + 4;
		if (icon && drawIcon(TooltipIcons.modifier(tag.text()), x + 2, y + 1)) {
			textX = x + 4 + ICON;
		}
		drawString(tag.text(), textX, y + 1, color);
		return tagWidth;
	}
}
