package net.felix.utilities.Overall.stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Overall.crafting.CraftStats;
import net.felix.utilities.Overall.crafting.CraftTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Tab on the vanilla statistics screen. A new kind of statistics only needs another section in {@link #rows}. */
public final class StatisticsTab extends GridLayoutTab {

	private static final int ROW_WIDTH = 280;
	private static final int ROW_HEIGHT = 14;
	private static final int HEADER_COLOR = 0xFFFFFF55;
	private static final int COLOR_EVEN = 0xFFFFFFFF;
	private static final int COLOR_ODD = 0xFFBABABA;

	/** One line; a null value makes it a section header, an empty label and value a gap. */
	record Row(String label, String value) {
	}

	private final RowList list;

	public StatisticsTab() {
		super(Component.literal("CactusClicker"));
		list = new RowList(Minecraft.getInstance(), rows(CraftTracker.stats()));
		layout.addChild(list, 1, 1);
	}

	public static boolean isEnabled() {
		return CCLiveUtilitiesConfig.isModRuntimeEnabled()
				&& CCLiveUtilitiesConfig.HANDLER.instance().statisticsTabEnabled;
	}

	@Override
	public void doLayout(ScreenRectangle area) {
		list.updateSizeAndPosition(area.width(), area.height(), area.top());
		super.doLayout(area);
	}

	// ------------------------------------------------------------------ content (pure)

	static List<Row> rows(CraftStats stats) {
		List<Row> rows = new ArrayList<>();
		addCraftSection(rows, stats);
		addFarmSection(rows, stats);
		addItemSection(rows, stats.itemsByCount());
		return rows;
	}

	private static void addCraftSection(List<Row> rows, CraftStats stats) {
		startSection(rows, "Schmied");
		rows.add(new Row("Crafts", number(stats.crafts())));
		rows.add(new Row("Sternmögliche Crafts", number(stats.starCrafts())));
		rows.add(new Row("Sternengeschmiedet", number(stats.stars())));
		// The fraction is shown because stars from before the rate was tracked are not part of it.
		rows.add(new Row("Sternquote", stats.starCrafts() == 0L ? "-"
				: String.format(Locale.GERMANY, "%.2f %% (%,d / %,d)", stats.starCraftRate() * 100.0,
						stats.starCraftStars(), stats.starCrafts())));
	}

	private static void addFarmSection(List<Row> rows, CraftStats stats) {
		startSection(rows, "Aincraft");
		rows.add(new Row("Pergamentfetzen gefarmt", number(stats.paperShreds())));
	}

	private static void addItemSection(List<Row> rows, Map<String, Long> items) {
		startSection(rows, "Hergestellte Items");
		items.forEach((item, count) -> rows.add(new Row(item, number(count))));
		if (items.isEmpty()) {
			rows.add(new Row("Noch keine Items hergestellt", ""));
		}
	}

	private static void startSection(List<Row> rows, String title) {
		if (!rows.isEmpty()) {
			rows.add(new Row("", ""));
		}
		rows.add(new Row(title, null));
	}

	private static String number(long value) {
		return String.format(Locale.GERMANY, "%,d", value);
	}

	// ------------------------------------------------------------------ list

	private static final class RowList extends ObjectSelectionList<RowEntry> {

		RowList(Minecraft client, List<Row> rows) {
			super(client, 0, 0, 0, ROW_HEIGHT);
			int index = 0;
			for (Row row : rows) {
				index = row.value() == null ? 0 : index + 1;
				addEntry(new RowEntry(row, index));
			}
		}

		@Override
		public int getRowWidth() {
			return ROW_WIDTH;
		}

		// The screen draws background and separators itself.
		@Override
		protected void extractListBackground(GuiGraphicsExtractor graphics) {
		}

		@Override
		protected void extractListSeparators(GuiGraphicsExtractor graphics) {
		}
	}

	private static final class RowEntry extends ObjectSelectionList.Entry<RowEntry> {

		private final Row row;
		private final int color;

		RowEntry(Row row, int index) {
			this.row = row;
			this.color = row.value() == null ? HEADER_COLOR : index % 2 == 0 ? COLOR_EVEN : COLOR_ODD;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered,
				float partialTick) {
			var font = Minecraft.getInstance().font;
			int y = getContentYMiddle() - font.lineHeight / 2;
			graphics.text(font, row.label(), getContentX() + 2, y, color);
			if (row.value() != null) {
				graphics.text(font, row.value(), getContentRight() - font.width(row.value()) - 4, y, color);
			}
		}

		@Override
		public Component getNarration() {
			return Component.literal(row.label()).append(CommonComponents.SPACE)
					.append(row.value() == null ? "" : row.value());
		}
	}
}
