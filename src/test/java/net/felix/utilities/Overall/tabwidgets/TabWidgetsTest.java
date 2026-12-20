package net.felix.utilities.Overall.tabwidgets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.felix.utilities.Overall.tabwidgets.TabWidgets.Widget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabWidgetsTest {

	/** Pads one tab column to 20 rows. */
	private static List<String> column(String... rows) {
		List<String> out = new ArrayList<>(Arrays.asList(rows));
		while (out.size() < TabWidgets.ROWS_PER_COLUMN) {
			out.add("");
		}
		return out;
	}

	/** Columns 1 and 3 of the screenshot plus two empty columns: 80 entries like the server sends. */
	private static List<String> tab() {
		List<String> rows = new ArrayList<>();
		rows.addAll(column(
				"[Forschung]", "8 / 23",
				"[Amboss Kapazität]", "138 / 2,283", "138 / 2,237",
				"[Schmelzofen Kapazität]", "2,471 / 479",
				"[Seelen Kapazität]", "0 / 5,850dw",
				"[Schmiede Skill]", "6,607,940 / 22,172 XP [100]",
				"[Philosophenstein Energie]", "Energie: 8,000"));
		rows.addAll(column(
				"[Bergbau]", "46,392,029 / 85,245,159 [30]",
				"[Recycler Slot 1]", "6,750 / 6,750 Materialien",
				"[Kosten Talentpunkt]", "∞ Seelen"));
		rows.addAll(column(
				"[Blockertrag Booster]", "↑ 0%", "",
				"[Materialien Boost]", "↑ 25% [F3lix 12:00]"));
		rows.addAll(column());
		return rows;
	}

	@Test
	void groupsWidgetsPerColumnWithAllValueRows() {
		List<Widget> widgets = TabWidgets.parse(tab());
		assertEquals(11, widgets.size());
		Widget amboss = widgets.get(1);
		assertEquals("Amboss Kapazität", amboss.title());
		assertEquals(List.of("138 / 2,283", "138 / 2,237"), amboss.lines());
		assertEquals(0, amboss.column());
		assertEquals(1, widgets.get(6).column());
		assertEquals("Bergbau", widgets.get(6).title());
		assertEquals(2, TabWidgets.lastColumn(widgets));
	}

	@Test
	void columnBreakEndsAWidget() {
		List<String> rows = column("x", "x", "x", "x", "x", "x", "x", "x", "x", "x",
				"x", "x", "x", "x", "x", "x", "x", "x", "[Angeln]", "5,557,134 / 6,322,109 [23]");
		rows.addAll(column("10 / 20"));
		List<Widget> widgets = TabWidgets.parse(rows);
		assertEquals(1, widgets.size());
		assertEquals(List.of("5,557,134 / 6,322,109 [23]"), widgets.get(0).lines());
	}

	@Test
	void titleNeedsBracketsAroundTheWholeRow() {
		assertEquals("Machtkristall der Gier", TabWidgets.title("[Machtkristall der Gier]"));
		assertNull(TabWidgets.title("Spieler [Admin]"));
	}

	@Test
	void progressReadsLevelUnitsAndOverflow() {
		TabWidgetStyle.Progress mining = TabWidgetStyle.progress("46,392,029 / 85,245,159 [30]");
		assertEquals(30, mining.level());
		assertEquals(46_392_029.0 / 85_245_159.0, mining.ratio(), 1e-9);

		TabWidgetStyle.Progress recycler = TabWidgetStyle.progress("6,750 / 6,750 Materialien");
		assertEquals(1.0, recycler.ratio(), 1e-9);
		assertEquals("Materialien", recycler.rest());

		assertEquals(0.0, TabWidgetStyle.progress("0 / 5,850dw").ratio(), 1e-9);
		assertEquals(-1, TabWidgetStyle.progress("5 / 5,850dw").ratio(), 1e-9);
		assertTrue(TabWidgetStyle.progress("2,471 / 479").ratio() > 1);
		assertEquals(TabWidgetStyle.PLAIN, TabWidgetStyle.of("Energie: 8,000"));
		assertEquals(TabWidgetStyle.PLAIN, TabWidgetStyle.of("Nächste Ebene freigeschaltet"));
	}

	@Test
	void crystalTakesLevelFromRequiredXpAndPercentFromServer() {
		TabWidgetStyle.Crystal zeit = TabWidgetStyle.crystal("Machtkristall der Zeit", "29796274896/39005629900 XP [76%]");
		assertEquals(29_796_274_896.0 / 39_005_629_900.0 * 100.0, zeit.percent(), 1e-6);
		TabWidgetStyle.Crystal gier = TabWidgetStyle.crystal("Machtkristall der Gier", "79916425235/69453766050 XP [100%]");
		assertTrue(gier.percent() > 100, "server caps at 100%, our value must not");
		assertEquals(net.felix.utilities.Factory.mklevel.data.PowerCrystalLevelUtility.levelFromRequiredXp(39_005_629_900L),
				zeit.level());
		assertTrue(zeit.level() > 0);
		assertNull(TabWidgetStyle.crystal("Bergbau", "46,392,029 / 85,245,159 [38]"));
		assertNull(TabWidgetStyle.crystal("Kein Machtkristall ausgewählt", ""));
	}

	@Test
	void boosterIsActiveOnlyAboveZero() {
		assertFalse(TabWidgetStyle.boost("↑ 0%").active());
		TabWidgetStyle.Boost active = TabWidgetStyle.boost("↑ 25% [F3lix 12:00]");
		assertTrue(active.active());
		assertEquals("[F3lix 12:00]", active.rest());
		assertEquals(TabWidgetStyle.BOOSTER, TabWidgetStyle.of("↑ 0%"));
	}
}
