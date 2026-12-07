package net.felix.utilities.Overall.tooltip;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Aincraft.materials.data.MaterialDatabase;
import net.felix.utilities.Aincraft.materials.data.MaterialFloorInfo;
import net.felix.mixin.ClientTextTooltipAccess;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.felix.utilities.Overall.itemviewer.ui.ItemStackCache;
import net.felix.utilities.Overall.itemviewer.ui.ViewerState;
import net.felix.utilities.Overall.tooltip.TooltipLayout.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2ic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws every tooltip in a flat dark design. A {@link TooltipTemplate} decides what is shown,
 * this class measures and draws its blocks. Called by {@code DrawContextMixin}.
 */
public final class ModernTooltip extends TooltipCanvas {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities");

	private static final int ACCENT = 0x4C8DFF;
	private static final int ASPECT = 0xFCA800;

	private static final int PAD = 6;
	private static final int GAP = 4;
	private static final int MAX_FLOW_WIDTH = 300;
	private static final int OPTIONS_WIDTH = 190;
	private static final int SCREEN_MARGIN = 2;

	private static boolean failed;

	/** Layout of the last tooltip. A tooltip usually stays the same for many frames. */
	private static ModernTooltip last;
	private static List<Object> lastKey;

	private List<ClientTooltipComponent> components;
	private final List<Block> blocks;
	private final Map<Aspect, List<Line>> aspectLines = new IdentityHashMap<>();
	private int height;
	private int width;

	private ModernTooltip(Font font, List<Block> blocks, List<ClientTooltipComponent> components) {
		super(font);
		this.blocks = blocks;
		this.components = components;
	}

	public static boolean isEnabled() {
		return !failed && CCLiveUtilitiesConfig.HANDLER.instance().modernTooltipsEnabled
				&& CCLiveUtilitiesConfig.isModRuntimeEnabled();
	}

	/** @return true if the tooltip was drawn, false if vanilla has to draw it */
	public static boolean draw(GuiGraphicsExtractor graphics, Font font, List<ClientTooltipComponent> components,
			int x, int y, ClientTooltipPositioner positioner) {
		if (!isEnabled() || components.isEmpty()) {
			return false;
		}
		try {
			drawTooltip(graphics, font, components, x, y, positioner);
			return true;
		} catch (RuntimeException e) {
			LOGGER.error("Modern tooltip failed, using the vanilla tooltip until restart", e);
			failed = true;
			return false;
		}
	}

	private static void drawTooltip(GuiGraphicsExtractor graphics, Font font, List<ClientTooltipComponent> components,
			int mouseX, int mouseY, ClientTooltipPositioner positioner) {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		List<Line> lines = new ArrayList<>(components.size());
		for (ClientTooltipComponent component : components) {
			lines.add(component instanceof ClientTextTooltipAccess text ? line(font, text.cclive$text()) : null);
		}
		ItemStack stack = hoveredStack(lines.getFirst());
		int accent = accent(lines.getFirst());

		int guiScale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		int pixels = Math.max(1, Math.round(guiScale * config.modernTooltipsScale / 100f));
		List<TooltipTemplate> templates = TooltipTemplate.Registry.enabled();
		boolean smooth = config.modernTooltipsSmoothFont;
		// Other components can change without notice. Icons and fonts change with the server pack, so renew regularly
		List<Object> key = lines.contains(null) ? null : List.of(lines, templates, smooth, pixels, guiScale,
				graphics.guiWidth(), graphics.guiHeight(), stack.isEmpty(), System.currentTimeMillis() / 5000);
		if (key == null || !key.equals(lastKey)) {
			last = new ModernTooltip(font, TooltipTemplate.Registry.build(templates, lines), components);
			last.graphics = graphics;
			last.layout(stack, guiScale, pixels, smooth);
			lastKey = key;
		}
		last.graphics = graphics;
		last.components = components;
		last.draw(stack, accent, guiScale, mouseX, mouseY, positioner);
	}

	private void layout(ItemStack stack, int guiScale, int pixels, boolean smooth) {
		int maxWidth = graphics.guiWidth() - SCREEN_MARGIN * 2;
		int maxHeight = graphics.guiHeight() - SCREEN_MARGIN * 2;
		// Whole screen pixels per layout pixel keep the text sharp, so shrink in these steps
		while (true) {
			density = pixels;
			height = measure(stack, smooth);
			float scale = pixels / (float) guiScale;
			if (pixels == 1 || width * scale <= maxWidth && height * scale <= maxHeight) {
				break;
			}
			pixels--;
		}
		float scale = Math.min(density / guiScale, Math.min(maxWidth / (float) width, maxHeight / (float) height));
		density = scale * guiScale;
	}

	private void draw(ItemStack stack, int accent, int guiScale, int mouseX, int mouseY, ClientTooltipPositioner positioner) {
		float scale = density / guiScale;
		int innerWidth = Math.round((width - PAD * 2) * scale);
		int innerHeight = Math.round((height - PAD * 2) * scale);
		Vector2ic position = positioner.positionTooltip(graphics.guiWidth(), graphics.guiHeight(), mouseX, mouseY,
				innerWidth, innerHeight);
		float left = Math.clamp(position.x() - PAD * scale, SCREEN_MARGIN,
				Math.max(SCREEN_MARGIN, graphics.guiWidth() - SCREEN_MARGIN - width * scale));
		float top = Math.clamp(position.y() - PAD * scale, SCREEN_MARGIN,
				Math.max(SCREEN_MARGIN, graphics.guiHeight() - SCREEN_MARGIN - height * scale));

		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(Math.round(left * guiScale) / (float) guiScale, Math.round(top * guiScale) / (float) guiScale);
		pose.scale(scale, scale);
		roundRect(0, 0, width, height, 4, mix(BORDER, accent, 0.55f));
		roundRect(1, 1, width - 2, height - 2, 3, PANEL);
		drawBlocks(stack, accent);
		pose.popMatrix();
	}

	// ---- Layout ----

	private int measure(ItemStack stack, boolean smooth) {
		selectFont(smooth);
		int content = 0;
		for (int i = 0; i < blocks.size(); i++) {
			content = Math.max(content, blockWidth(blocks.get(i), i, stack));
		}
		width = content + PAD * 2;
		int total = PAD * 2;
		for (int i = 0; i < blocks.size(); i++) {
			if (blocks.get(i) instanceof Aspect aspect) {
				aspectLines.put(aspect, TooltipLayout.wrap(aspect.text(), content - 12, this::runsWidth));
			}
			total += blockHeight(blocks.get(i), i, stack);
		}
		return total;
	}

	private void drawBlocks(ItemStack stack, int accent) {
		int y = PAD;
		for (int i = 0; i < blocks.size(); i++) {
			Block block = blocks.get(i);
			drawBlock(block, i, y, stack, accent, i + 1 < blocks.size());
			y += blockHeight(block, i, stack);
		}
	}

	private static boolean isTitle(Block block, int index) {
		return index == 0 && block instanceof TextBlock;
	}

	private int blockWidth(Block block, int index, ItemStack stack) {
		int icon = stack.isEmpty() ? 0 : 20;
		return switch (block) {
			case TextBlock text -> isTitle(block, index)
					? icon + lineWidth(bold(text.line())) : lineWidth(text.line());
			case Gap ignored -> 0;
			case Header header -> icon + Math.max(
					runsWidth(bold(header.name())) + (header.tags().isEmpty() ? 0 : 10 + flowWidth(header.tags(), false)),
					stringWidth(subtitle(header)) + (header.rarity().isEmpty() ? 0 : 10 + runsWidth(header.rarity())));
			case Badges badges -> badgesFlow(badges, null).width();
			case Values values -> valuesFlow(values, null).width();
			case Progress progress -> runsWidth(progress.label()) + 90 + stringWidth(progress.suffix()) + 10;
			case Stats stats -> statColumns(stats) * statWidth(stats) + (statColumns(stats) - 1) * 8;
			case Costs costs -> {
				int widest = 0;
				for (Cost cost : costs.costs()) {
					widest = Math.max(widest, ICON + 4 + stringWidth(cost.name()) + locationWidth(cost) + 16
							+ stringWidth(cost.current() + " / " + cost.required()));
				}
				yield widest + 8;
			}
			case Aspect aspect -> {
				int widest = runsWidth(bold(aspect.title())) + (aspect.shiftHint() ? keyWidth("Shift") + 8 : 0);
				for (Line line : aspect.text()) {
					widest = Math.max(widest, lineWidth(line));
				}
				yield widest + 12;
			}
			case Hints hints -> {
				int cell = hintCell(hints);
				yield hintColumns(hints) == 2 ? cell * 2 + 10 : cell;
			}
			case Options options -> optionsFlow(options, null).width();
			case CustomBlock custom -> custom.width(this);
			case Other other -> components.get(other.index()).getWidth(font);
		};
	}

	private int blockHeight(Block block, int index, ItemStack stack) {
		boolean last = index == blocks.size() - 1;
		int gap = last ? 0 : GAP;
		return switch (block) {
			case TextBlock text -> {
				if (isTitle(block, index)) {
					int title = stack.isEmpty() ? LINE - 1 : 16;
					yield last ? title : title + 7;
				}
				yield LINE - (last ? 1 : 0);
			}
			case Gap ignored -> GAP;
			case Header ignored -> 20 + (last ? 0 : 7);
			case Badges badges -> badgesFlow(badges, null).height() + gap;
			case Values values -> valuesFlow(values, null).height() + gap;
			case Progress ignored -> LINE + (index + 1 < blocks.size() && blocks.get(index + 1) instanceof TextBlock ? 0 : last ? 0 : 2);
			case Stats stats -> Math.ceilDiv(stats.stats().size(), statColumns(stats)) * LINE + gap;
			case Costs costs -> costs.costs().size() * LINE + 5 + gap;
			case Aspect aspect -> LINE * (1 + aspectLines.get(aspect).size()) + 4 + gap;
			case Hints hints -> Math.ceilDiv(hints.lines().size(), hintColumns(hints)) * (LINE + 1) - (last ? 1 : 0);
			case Options options -> optionsFlow(options, null).height() + (last || blocks.get(index + 1) instanceof Gap ? 0 : gap);
			case CustomBlock custom -> custom.height(this) + gap;
			case Other other -> components.get(other.index()).getHeight(font);
		};
	}

	private void drawBlock(Block block, int index, int y, ItemStack stack, int accent, boolean separator) {
		int inner = width - PAD * 2;
		switch (block) {
			case TextBlock text -> {
				if (isTitle(block, index)) {
					int height = drawStack(stack, y) ? 16 : LINE - 1;
					drawLine(bold(text.line()), stack.isEmpty() ? PAD : PAD + 20, y + (height - 8) / 2,
							stack.isEmpty() ? inner : inner - 20, false);
					if (separator) {
						separator(y + height + 3, accent);
					}
				} else {
					drawLine(text.line(), PAD, y, inner, true);
				}
			}
			case Gap ignored -> {
			}
			case Header header -> {
				int x = drawStack(stack, y + 2) ? PAD + 20 : PAD;
				drawRuns(bold(header.name()), x, y + 1);
				drawString(subtitle(header), x, y + 11, MUTED);
				int tagX = width - PAD - flowWidth(header.tags(), false);
				for (Tag tag : header.tags()) {
					tagX += drawTag(tag, tagX, y, false) + 3;
				}
				drawRuns(header.rarity(), width - PAD - runsWidth(header.rarity()), y + 13);
				if (separator) {
					separator(y + 23, accent);
				}
			}
			case Badges badges -> badgesFlow(badges, y);
			case Values values -> {
				valuesFlow(values, y);
			}
			case Progress progress -> {
				int label = runsWidth(progress.label());
				drawRuns(progress.label(), PAD, y);
				int suffix = stringWidth(progress.suffix());
				int x = PAD + (label == 0 ? 0 : label + 5);
				int bar = inner - (x - PAD) - (suffix == 0 ? 0 : suffix + 5);
				roundRect(x, y + 2, bar, 5, 2, BORDER);
				if (progress.fraction() > 0f) {
					roundRect(x, y + 2, Math.max(4, Math.round(bar * progress.fraction())), 5, 2, 0xFF000000 | progress.color());
				}
				drawString(progress.suffix(), width - PAD - suffix, y, progress.color());
			}
			case Stats stats -> {
				int columns = statColumns(stats);
				for (int i = 0; i < stats.stats().size(); i++) {
					Stat stat = stats.stats().get(i);
					int x = PAD + i % columns * (statWidth(stats) + 8);
					int rowY = y + i / columns * LINE;
					drawIcon(TooltipIcons.stat(stat.name()), x, rowY);
					String value = stat.value();
					drawString(value, x + ICON + 4, rowY, stat.valueColor());
					drawString(stat.name(), x + ICON + 8 + statValueWidth(stats), rowY, stat.color());
				}
			}
			case Costs costs -> {
				roundRect(PAD, y, inner, costs.costs().size() * LINE + 4, 3, SURFACE);
				int rowY = y + 2;
				for (Cost cost : costs.costs()) {
					int x = PAD + 4;
					drawIcon(costIcon(cost), x, rowY + 1);
					x += ICON + 4;
					drawString(cost.name(), x, rowY + 1, TEXT);
					if (!cost.location().isEmpty()) {
						drawString(TooltipLayout.shortLocation(cost.location()), x + stringWidth(cost.name()) + 4, rowY + 1,
								cost.locationColor());
					}
					String required = cost.current().isEmpty() ? cost.required() : " / " + cost.required();
					int right = width - PAD - 4 - stringWidth(required);
					drawString(required, right, rowY + 1, cost.current().isEmpty() ? cost.color() : MUTED);
					drawString(cost.current(), right - stringWidth(cost.current()), rowY + 1, cost.color());
					rowY += LINE;
				}
			}
			case Aspect aspect -> {
				int height = LINE * (1 + aspectLines.get(aspect).size()) + 4;
				roundRect(PAD, y, inner, height, 2, mix(PANEL, ASPECT, 0.12f));
				roundRect(PAD, y, 2, height, 1, 0xFF000000 | ASPECT);
				drawRuns(bold(aspect.title()), PAD + 7, y + 3);
				if (aspect.shiftHint()) {
					drawKey("Shift", width - PAD - 4 - keyWidth("Shift"), y + 2);
				}
				int rowY = y + 3 + LINE;
				for (Line line : aspectLines.get(aspect)) {
					drawLine(line, PAD + 7, rowY, inner - 12, true);
					rowY += LINE;
				}
			}
			case Hints hints -> {
				int columns = hintColumns(hints);
				int cell = columns == 2 ? (inner + 10) / 2 : 0;
				for (int i = 0; i < hints.lines().size(); i++) {
					drawLine(hints.lines().get(i), PAD + i % columns * cell, y + i / columns * (LINE + 1), inner, true);
				}
			}
			case Options options -> optionsFlow(options, y);
			case CustomBlock custom -> custom.draw(this, PAD, y, inner);
			case Other other -> {
				ClientTooltipComponent component = components.get(other.index());
				component.extractText(graphics, font, PAD, y);
				component.extractImage(font, PAD, y, inner, component.getHeight(font), graphics);
			}
		}
	}

	private static String subtitle(Header header) {
		return String.join("  ·  ", header.subtitle());
	}

	// The flows draw only if a position is given

	private Size valuesFlow(Values block, Integer drawY) {
		List<Value> values = block.values();
		return flow(values.size(), i -> 8 + (hasIcon(TooltipIcons.stat(values.get(i).label())) ? ICON + 4 : 0)
				+ stringWidth(values.get(i).label()) + 4 + stringWidth(values.get(i).value()),
				TAG_HEIGHT + 2, 4, 2, MAX_FLOW_WIDTH, drawY == null ? null : (i, x, y) -> drawValue(values.get(i), PAD + x, drawY + y));
	}

	private void drawValue(Value value, int x, int y) {
		String icon = TooltipIcons.stat(value.label());
		int textX = x + 4 + (hasIcon(icon) ? ICON + 4 : 0);
		int valueX = textX + stringWidth(value.label()) + 4;
		roundRect(x, y, valueX + stringWidth(value.value()) + 4 - x, TAG_HEIGHT + 2, 2, SURFACE);
		drawIcon(icon, x + 4, y + 2);
		drawString(value.label(), textX, y + 2, MUTED);
		drawString(value.value(), valueX, y + 2, value.color());
	}

	private Size badgesFlow(Badges badges, Integer drawY) {
		List<Tag> tags = badges.tags();
		return flow(tags.size(), i -> tagWidth(tags.get(i), true), TAG_HEIGHT, 3, 2, MAX_FLOW_WIDTH,
				drawY == null ? null : (i, x, y) -> drawTag(tags.get(i), PAD + x, drawY + y, true));
	}

	private Size optionsFlow(Options block, Integer drawY) {
		List<Option> options = block.options();
		return flow(options.size(), i -> optionWidth(options.get(i)), TAG_HEIGHT + 2, 3, 3, OPTIONS_WIDTH,
				drawY == null ? null : (i, x, y) -> drawOption(options.get(i), PAD + x, drawY + y));
	}

	private static String optionIcon(Option option) {
		return option.badge() ? TooltipIcons.modifier(option.text()) : null;
	}

	private int optionWidth(Option option) {
		return stringWidth(option.text()) + 10 + (hasIcon(optionIcon(option)) ? ICON + 2 : 0);
	}

	/** The selected entry is filled. */
	private void drawOption(Option option, int x, int y) {
		int cell = optionWidth(option);
		int height = TAG_HEIGHT + 2;
		boolean colored = option.color() >= 0;
		int color = readable(colored ? option.color() : option.selected() ? SELECTED : MUTED);
		int border = option.selected() ? 0xFF000000 | color : colored ? mix(PANEL, color, 0.45f) : BORDER;
		int fill = option.selected() ? mix(PANEL, color, 0.55f) : colored ? mix(PANEL, color, 0.12f) : SURFACE;
		roundRect(x, y, cell, height, 3, border);
		roundRect(x + 0.5f, y + 0.5f, cell - 1, height - 1, 2.5f, fill);
		int textX = drawIcon(optionIcon(option), x + 4, y + 2) ? x + 4 + ICON + 3 : x + 5;
		drawString(option.text(), textX, y + 2, option.selected() ? 0xFFFFFF : color);
	}

	private int statColumns(Stats stats) {
		return stats.stats().size() > 6 ? 2 : 1;
	}

	private int statWidth(Stats stats) {
		int widest = 0;
		for (Stat stat : stats.stats()) {
			widest = Math.max(widest, stringWidth(stat.name()));
		}
		return ICON + 8 + statValueWidth(stats) + widest;
	}

	private int statValueWidth(Stats stats) {
		int widest = 0;
		for (Stat stat : stats.stats()) {
			widest = Math.max(widest, stringWidth(stat.value()));
		}
		return widest;
	}

	private int hintCell(Hints hints) {
		int widest = 0;
		for (Line line : hints.lines()) {
			widest = Math.max(widest, lineWidth(line));
		}
		return widest;
	}

	private int hintColumns(Hints hints) {
		return hints.lines().size() > 1 && hintCell(hints) * 2 + 10 <= MAX_FLOW_WIDTH ? 2 : 1;
	}

	private int locationWidth(Cost cost) {
		return cost.location().isEmpty() ? 0 : 4 + stringWidth(TooltipLayout.shortLocation(cost.location()));
	}

	private static String costIcon(Cost cost) {
		String icon = TooltipIcons.cost(cost.name());
		if (icon != null) {
			return icon;
		}
		int floor = TooltipLayout.floor(cost.location());
		if (floor == 0) {
			MaterialFloorInfo info = MaterialDatabase.getMaterialFloorInfo(cost.name());
			floor = info == null ? 0 : info.floor;
		}
		return TooltipIcons.floor(floor);
	}

	private int flowWidth(List<Tag> tags, boolean icon) {
		int total = -3;
		for (Tag tag : tags) {
			total += tagWidth(tag, icon) + 3;
		}
		return Math.max(0, total);
	}

	private static Line line(Font font, FormattedCharSequence sequence) {
		List<Run> runs = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		Style[] current = new Style[1];
		sequence.accept((index, style, codePoint) -> {
			if (!style.equals(current[0])) {
				flush(runs, text, current[0]);
				current[0] = style;
			}
			text.appendCodePoint(codePoint);
			return true;
		});
		flush(runs, text, current[0]);
		String spacers = ZeichenUtility.getPixelSpacer();
		return TooltipLayout.align(runs, c -> spacers != null && spacers.indexOf(c) >= 0,
				c -> font.width(String.valueOf((char) c)));
	}

	private static void flush(List<Run> runs, StringBuilder text, Style style) {
		if (!text.isEmpty()) {
			int color = style.getColor() == null ? TooltipLayout.WHITE : style.getColor().getValue();
			runs.add(new Run(text.toString(), color & 0xFFFFFF, style));
			text.setLength(0);
		}
	}

	// ---- Icons ----

	private static ItemStack hoveredStack(Line title) {
		net.minecraft.world.inventory.Slot slot = ViewerState.getLastHoveredSlot();
		if (title != null && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>
				&& slot != null && slot.hasItem()) {
			ItemStack stack = slot.getItem();
			String name = letters(stack.getHoverName().getString());
			if (!name.isEmpty() && letters(title.plain() + TooltipLayout.text(title.right())).startsWith(name)) {
				return stack;
			}
		}
		if (title != null && ViewerState.hasItemViewerHover()) {
			ItemStack stack = ItemStackCache.createDisplayStack(ViewerState.getHoveredItemFromGrid());
			String name = letters(stack.getHoverName().getString());
			if (!stack.isEmpty() && letters(title.plain()).equals(name)) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	private static String letters(String text) {
		return text.replaceAll("[\\u3400-\\u4DBF\\s]", "");
	}

	private boolean drawStack(ItemStack stack, int y) {
		if (stack.isEmpty()) {
			return false;
		}
		graphics.fakeItem(stack, PAD, y);
		return true;
	}

	private void separator(int y, int accent) {
		roundRect(PAD, y, width - PAD * 2, 1, 0, mix(BORDER, accent, 0.35f));
	}

	private static int accent(Line title) {
		if (title != null) {
			for (Run run : title.runs()) {
				boolean tag = run.text().contains("[") || run.text().contains("]") || run.text().startsWith("+");
				if (!tag && !run.text().isBlank() && saturated(run.color())) {
					return readable(run.color());
				}
			}
		}
		return ACCENT;
	}

	private static boolean saturated(int color) {
		int r = color >> 16 & 0xFF;
		int g = color >> 8 & 0xFF;
		int b = color & 0xFF;
		return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 40;
	}

}
