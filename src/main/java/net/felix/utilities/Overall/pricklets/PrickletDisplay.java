package net.felix.utilities.Overall.pricklets;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Overall.pricklets.Pricklets.Element;
import net.felix.utilities.Overall.pricklets.Pricklets.Rarity;
import net.felix.utilities.Overall.tooltip.TooltipCanvas;
import net.felix.utilities.Overall.tooltip.TooltipLayout;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Block;
import net.felix.utilities.Overall.tooltip.TooltipLayout.CustomBlock;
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
 * How Pricklets look in menus: rarity colored slot background, element icon in the bottom right corner and a compact
 * tooltip whose long lines wrap instead of stretching the tooltip over the whole screen.
 */
public final class PrickletDisplay {

	/** Pricklet facts of an item; null in the cache means "not a Pricklet". */
	record Info(Rarity rarity, Element element) {
	}

	private static final Info NONE = new Info(null, null);
	/** Lore components are immutable, so parsing once per instance is enough (weak keys compare by identity). */
	private static final Cache<ItemLore, Info> INFO = CacheBuilder.newBuilder().weakKeys().build();
	private static final Map<String, ItemStack> ICONS = new ConcurrentHashMap<>();
	private static final int BACKGROUND_ALPHA = 0x70;
	/** Text wider than this wraps; keeps the tooltip at a readable width. */
	static final int MAX_LINE_WIDTH = 210;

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
				graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (BACKGROUND_ALPHA << 24) | info.rarity().color);
			}
		}
	}

	/** Element icon at half size in the bottom right corner, on top of the item. */
	public static void drawSlotsFront(GuiGraphicsExtractor graphics, Iterable<Slot> slots) {
		if (!slotsEnabled()) {
			return;
		}
		for (Slot slot : slots) {
			Info info = slot.isActive() ? info(slot.getItem()) : null;
			if (info == null || info.element() == null) {
				continue;
			}
			ItemStack icon = icon(info.element());
			if (icon.isEmpty()) {
				continue;
			}
			var pose = graphics.pose();
			pose.pushMatrix();
			pose.translate(slot.x + 9, slot.y + 9);
			pose.scale(0.5f, 0.5f);
			graphics.fakeItem(icon, 0, 0);
			pose.popMatrix();
		}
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
		return new Info(Pricklets.rarityOf(color), Pricklets.elementOf(lines));
	}

	private static ItemStack icon(Element element) {
		return ICONS.computeIfAbsent(element.iconItem, id -> BuiltInRegistries.ITEM.get(Identifier.parse(id))
				.map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY));
	}

	// ---- tooltip ----

	/** Pricklet tooltips: the generic layout, but text lines wrap at {@link #MAX_LINE_WIDTH}. */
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
			for (int i = 1; i < blocks.size(); i++) {
				if (blocks.get(i) instanceof TextBlock text && text.line().right().isEmpty()) {
					blocks.set(i, new Wrapped(text.line()));
				}
			}
			return blocks;
		}
	}

	/** A text line that breaks into several lines when it is wider than {@link #MAX_LINE_WIDTH}. */
	record Wrapped(Line line) implements CustomBlock {
		/** Gap the tooltip adds below every custom block; a text line has none. */
		private static final int BLOCK_GAP = 4;

		private List<Line> rows(TooltipCanvas canvas) {
			if (canvas.lineWidth(line) <= MAX_LINE_WIDTH) {
				return List.of(line);
			}
			return TooltipLayout.wrap(List.of(line), MAX_LINE_WIDTH, canvas::runsWidth);
		}

		@Override
		public int width(TooltipCanvas canvas) {
			int widest = 0;
			for (Line row : rows(canvas)) {
				widest = Math.max(widest, canvas.lineWidth(row));
			}
			return widest;
		}

		@Override
		public int height(TooltipCanvas canvas) {
			return rows(canvas).size() * TooltipCanvas.LINE - BLOCK_GAP;
		}

		@Override
		public void draw(TooltipCanvas canvas, int x, int y, int width) {
			int rowY = y;
			for (Line row : rows(canvas)) {
				canvas.drawLine(row, x, rowY, width, false);
				rowY += TooltipCanvas.LINE;
			}
		}
	}
}
