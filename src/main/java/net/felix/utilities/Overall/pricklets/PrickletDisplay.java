package net.felix.utilities.Overall.pricklets;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Overall.animation.AnimationMath;
import net.felix.utilities.Overall.pricklets.Pricklets.Element;
import net.felix.utilities.Overall.pricklets.Pricklets.Elements;
import net.felix.utilities.Overall.pricklets.Pricklets.Rarity;
import net.felix.utilities.Overall.tooltip.TooltipCanvas;
import net.felix.utilities.Overall.tooltip.TooltipLayout;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Block;
import net.felix.utilities.Overall.tooltip.TooltipLayout.CustomBlock;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Gap;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Line;
import net.felix.utilities.Overall.tooltip.TooltipLayout.TextBlock;
import net.felix.utilities.Overall.tooltip.TooltipTemplate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * How Pricklets look in menus: rarity colored slot background, element icons in the bottom corners and a compact
 * tooltip whose long lines wrap instead of stretching the tooltip over the whole screen.
 */
public final class PrickletDisplay {

	/** Pricklet facts of an item; null in the cache means "not a Pricklet". */
	record Info(Rarity rarity, Elements elements) {
	}

	private static final Info NONE = new Info(null, null);
	/** Lore components are immutable, so parsing once per instance is enough (weak keys compare by identity). */
	private static final Cache<ItemLore, Info> INFO = CacheBuilder.newBuilder().weakKeys().build();
	private static final Map<String, ItemStack> ICONS = new ConcurrentHashMap<>();
	private static final int BACKGROUND_ALPHA = 0x70;
	/** Text wider than this wraps; keeps the tooltip at a readable width. */
	static final int MAX_LINE_WIDTH = 210;
	/** Element icons are drawn at half size and overlap the slot edge by one pixel. */
	private static final int ICON_LEFT = -1;
	private static final int ICON_RIGHT = 9;
	private static final int ETERNAL_ALPHA = 0x98;
	/** One shimmer band crosses a slot per period; neighboring slots follow with a small delay. */
	private static final long SHIMMER_PERIOD_MS = 2_400L;
	private static final int SHIMMER_COLOR = 0xFFF8DC;
	private static final int SHIMMER_HALF_WIDTH = 6;
	private static final float SHIMMER_ALPHA = 0.7f;

	private PrickletDisplay() {
	}

	public static void initialize() {
		TooltipTemplate.Registry.register(new Template(),
				() -> CCLiveUtilitiesConfig.HANDLER.instance().prickletTooltipEnabled);
	}

	// ---- slots ----

	private static boolean slotsEnabled() {
		return ServerConnectionGate.areFeaturesAllowed()
				&& CCLiveUtilitiesConfig.HANDLER.instance().prickletSlotsEnabled;
	}

	/** Rarity background behind the item; the pose is at the container's origin. */
	public static void drawSlotsBack(GuiGraphicsExtractor graphics, Iterable<Slot> slots) {
		if (!slotsEnabled()) {
			return;
		}
		for (Slot slot : slots) {
			Info info = slot.isActive() ? info(slot.getItem()) : null;
			if (info != null) {
				drawBackground(graphics, slot.x, slot.y, info.rarity());
			}
		}
	}

	private static void drawBackground(GuiGraphicsExtractor graphics, int x, int y, Rarity rarity) {
		boolean eternal = rarity == Rarity.ETERNAL;
		int alpha = eternal ? ETERNAL_ALPHA : BACKGROUND_ALPHA;
		graphics.fill(x, y, x + 16, y + 16, (alpha << 24) | rarity.color);
		if (eternal) {
			drawShimmer(graphics, x, y);
		}
	}

	/** Diagonal light band that moves over the slot and fades out towards its edges. */
	private static void drawShimmer(GuiGraphicsExtractor graphics, int x, int y) {
		long time = Math.floorMod(System.currentTimeMillis() - (x + y) * 6L, SHIMMER_PERIOD_MS);
		// Column + row runs from 0 to 30; the band starts and ends completely outside
		float center = time / (float) SHIMMER_PERIOD_MS * (30 + SHIMMER_HALF_WIDTH * 2) - SHIMMER_HALF_WIDTH;
		int first = Math.max(0, (int) Math.ceil(center - SHIMMER_HALF_WIDTH));
		int last = Math.min(30, (int) Math.floor(center + SHIMMER_HALF_WIDTH));
		for (int diagonal = first; diagonal <= last; diagonal++) {
			float strength = AnimationMath.shimmer(diagonal, center, SHIMMER_HALF_WIDTH);
			int color = AnimationMath.argb(strength * SHIMMER_ALPHA, SHIMMER_COLOR);
			for (int row = Math.max(0, diagonal - 15); row <= Math.min(15, diagonal); row++) {
				int column = x + diagonal - row;
				graphics.fill(column, y + row, column + 1, y + row + 1, color);
			}
		}
	}

	/** Element icon in the bottom right corner; bred Pricklets have the main one left and the secondary one right. */
	public static void drawSlotsFront(GuiGraphicsExtractor graphics, Iterable<Slot> slots) {
		if (!slotsEnabled()) {
			return;
		}
		for (Slot slot : slots) {
			Info info = slot.isActive() ? info(slot.getItem()) : null;
			if (info == null) {
				continue;
			}
			Elements elements = info.elements();
			drawIcon(graphics, elements.main(), slot.x + (elements.bred() ? ICON_LEFT : ICON_RIGHT), slot.y + 9);
			if (elements.bred()) {
				drawIcon(graphics, elements.secondary(), slot.x + ICON_RIGHT, slot.y + 9);
			}
		}
	}

	private static void drawIcon(GuiGraphicsExtractor graphics, Element element, int x, int y) {
		ItemStack icon = element == null ? ItemStack.EMPTY : icon(element);
		if (icon.isEmpty()) {
			return;
		}
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(0.5f, 0.5f);
		graphics.fakeItem(icon, 0, 0);
		pose.popMatrix();
	}

	static Info info(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return null;
		}
		Info cached = INFO.getIfPresent(lore);
		if (cached == null) {
			cached = parse(stack, lore);
			INFO.put(lore, cached);
		}
		return cached == NONE ? null : cached;
	}

	private static Info parse(ItemStack stack, ItemLore lore) {
		List<String> lines = new ArrayList<>();
		for (Component line : lore.lines()) {
			lines.add(line.getString());
		}
		if (!Pricklets.isPricklet(lines)) {
			return NONE;
		}
		Integer color = stack.getHoverName().visit((style, text) -> {
			if (text.chars().anyMatch(Character::isLetter)) {
				TextColor textColor = style.getColor();
				return java.util.Optional.of(textColor != null ? textColor.getValue() : 0xFFFFFF);
			}
			return java.util.Optional.<Integer>empty();
		}, Style.EMPTY).orElse(null);
		return new Info(Pricklets.rarityOf(color), Pricklets.elementsOf(lines));
	}

	private static ItemStack icon(Element element) {
		return ICONS.computeIfAbsent(element.iconItem, id -> BuiltInRegistries.ITEM.get(Identifier.parse(id))
				.map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY));
	}

	// ---- tooltip ----

	/**
	 * Pricklet tooltips: the generic layout, but text lines wrap at {@link #MAX_LINE_WIDTH} and the two parents of a
	 * bred Pricklet stand next to each other.
	 */
	static final class Template implements TooltipTemplate {

		@Override
		public boolean matches(List<Line> lines) {
			List<String> text = new ArrayList<>();
			for (Line line : lines) {
				if (line != null) {
					text.add(TooltipLayout.text(line.runs()));
				}
			}
			return Pricklets.isPricklet(text);
		}

		@Override
		public List<Block> build(List<Line> lines) {
			List<Block> blocks = new ArrayList<>(TooltipTemplate.Generic.INSTANCE.build(lines));
			int maxWidth = joinParents(blocks) ? Parents.MAX_WIDTH : MAX_LINE_WIDTH;
			for (int i = 1; i < blocks.size(); i++) {
				if (blocks.get(i) instanceof TextBlock text && text.line().right().isEmpty()) {
					blocks.set(i, new Wrapped(text.line(), maxWidth));
				}
			}
			return blocks;
		}

		/** Replaces the sections of both parents by one {@link Parents} block; false if there are none. */
		private static boolean joinParents(List<Block> blocks) {
			int main = find(blocks, 1, "Haupt-Elternteil:");
			int secondary = main < 0 ? -1 : find(blocks, main + 1, "Sekundärer Elternteil:");
			if (secondary < 0) {
				return false;
			}
			int end = secondary + 1;
			while (end < blocks.size() && !endsParents(blocks.get(end))) {
				end++;
			}
			Parents parents = new Parents(column(blocks.subList(main, secondary)), column(blocks.subList(secondary, end)));
			blocks.subList(main, end).clear();
			blocks.add(main, parents);
			return true;
		}

		private static int find(List<Block> blocks, int from, String prefix) {
			for (int i = from; i < blocks.size(); i++) {
				if (startsWith(blocks.get(i), prefix)) {
					return i;
				}
			}
			return -1;
		}

		private static boolean startsWith(Block block, String prefix) {
			return block instanceof TextBlock text && text.line().plain().strip().startsWith(prefix);
		}

		/** Thorns, costs, click hints and everything that is not text belong to the whole Pricklet. */
		private static boolean endsParents(Block block) {
			return switch (block) {
				case Gap ignored -> false;
				case TextBlock text -> startsWith(block, "Dornen:") || startsWith(block, "Kosten:")
						|| TooltipLayout.isHint(text.line().runs());
				default -> true;
			};
		}

		/** Text lines of a section without the gaps at its end; a gap in between becomes a blank line. */
		private static List<Line> column(List<Block> section) {
			List<Line> column = new ArrayList<>();
			for (Block block : section) {
				column.add(block instanceof TextBlock text ? text.line() : new Line(List.of(), List.of(), false));
			}
			while (column.getLast().blank()) {
				column.removeLast();
			}
			return List.copyOf(column);
		}
	}

	/** Gap the tooltip adds below every custom block; a text line has none. */
	private static final int BLOCK_GAP = 4;

	private static List<Line> wrap(TooltipCanvas canvas, Line line, int maxWidth) {
		return canvas.lineWidth(line) <= maxWidth ? List.of(line)
				: TooltipLayout.wrap(List.of(line), maxWidth, canvas::runsWidth);
	}

	private static int widest(TooltipCanvas canvas, List<Line> rows) {
		return rows.stream().mapToInt(canvas::lineWidth).max().orElse(0);
	}

	/** Draws the rows below each other; blank ones only take {@link #BLOCK_GAP}. */
	private static void drawRows(TooltipCanvas canvas, List<Line> rows, int x, int y, int width) {
		int rowY = y;
		for (Line row : rows) {
			if (!row.blank()) {
				canvas.drawLine(row, x, rowY, width, false);
			}
			rowY += rowHeight(row);
		}
	}

	private static int rowHeight(Line row) {
		return row.blank() ? BLOCK_GAP : TooltipCanvas.LINE;
	}

	/** A text line that breaks into several lines when it is wider than {@code maxWidth}. */
	record Wrapped(Line line, int maxWidth) implements CustomBlock {

		@Override
		public int width(TooltipCanvas canvas) {
			return widest(canvas, wrap(canvas, line, maxWidth));
		}

		@Override
		public int height(TooltipCanvas canvas) {
			return wrap(canvas, line, maxWidth).size() * TooltipCanvas.LINE - BLOCK_GAP;
		}

		@Override
		public void draw(TooltipCanvas canvas, int x, int y, int width) {
			drawRows(canvas, wrap(canvas, line, maxWidth), x, y, width);
		}
	}

	/** Main parent on the left, secondary parent on the right, each with its own wrapped lines. */
	record Parents(List<Line> main, List<Line> secondary) implements CustomBlock {
		private static final int COLUMN_WIDTH = 155;
		private static final int COLUMN_GAP = 12;
		static final int MAX_WIDTH = COLUMN_WIDTH * 2 + COLUMN_GAP;

		private static List<Line> rows(TooltipCanvas canvas, List<Line> column) {
			return column.stream().flatMap(line -> wrap(canvas, line, COLUMN_WIDTH).stream()).toList();
		}

		private static int height(List<Line> rows) {
			return rows.stream().mapToInt(PrickletDisplay::rowHeight).sum();
		}

		@Override
		public int width(TooltipCanvas canvas) {
			return widest(canvas, rows(canvas, main)) + COLUMN_GAP + widest(canvas, rows(canvas, secondary));
		}

		@Override
		public int height(TooltipCanvas canvas) {
			return Math.max(height(rows(canvas, main)), height(rows(canvas, secondary)));
		}

		@Override
		public void draw(TooltipCanvas canvas, int x, int y, int width) {
			List<Line> left = rows(canvas, main);
			int leftWidth = widest(canvas, left);
			drawRows(canvas, left, x, y, leftWidth);
			drawRows(canvas, rows(canvas, secondary), x + leftWidth + COLUMN_GAP, y, width - leftWidth - COLUMN_GAP);
		}
	}
}
