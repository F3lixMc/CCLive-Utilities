package net.felix.utilities.Overall.tabwidgets;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure grouping of the Cactus Clicker tab list into widgets. The server fills the tab with
 * fake entries, column by column; a widget is a "[Title]" row followed by its value rows.
 */
public final class TabWidgets {

	/** Rows per tab column, as in vanilla ({@code PlayerTabOverlay.MAX_ROWS_PER_COL}). */
	public static final int ROWS_PER_COLUMN = 20;

	private static final Pattern TITLE = Pattern.compile("^\\[(.+)]$");

	private TabWidgets() {
	}

	/**
	 * One widget; {@code rows} are indices into the input list so the caller can keep the
	 * original styled text, {@code lines} the plain value text.
	 */
	public record Widget(String title, int column, int titleRow, List<Integer> rows, List<String> lines) {
		public String firstLine() {
			return lines.isEmpty() ? "" : lines.get(0);
		}
	}

	/** Title of a widget row, or null when the row is no title. */
	public static String title(String row) {
		if (row == null) {
			return null;
		}
		Matcher m = TITLE.matcher(row.trim());
		return m.matches() ? m.group(1).trim() : null;
	}

	/** Column of an entry for {@code total} entries laid out like vanilla (column major). */
	public static int column(int index, int total) {
		int columns = Math.max(1, (total + ROWS_PER_COLUMN - 1) / ROWS_PER_COLUMN);
		int rows = (total + columns - 1) / columns;
		return rows <= 0 ? 0 : index / rows;
	}

	/**
	 * Widgets in tab order. A widget ends at the next title, a blank row or a column break;
	 * rows before the first title are ignored.
	 */
	public static List<Widget> parse(List<String> rows) {
		List<Widget> out = new ArrayList<>();
		String title = null;
		int titleRow = -1;
		int column = -1;
		List<Integer> indices = new ArrayList<>();
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < rows.size(); i++) {
			String row = rows.get(i) == null ? "" : rows.get(i).trim();
			int col = column(i, rows.size());
			String rowTitle = title(row);
			boolean ends = rowTitle != null || row.isEmpty() || col != column;
			if (ends && title != null) {
				out.add(new Widget(title, column, titleRow, List.copyOf(indices), List.copyOf(lines)));
				title = null;
			}
			if (rowTitle != null) {
				title = rowTitle;
				titleRow = i;
				column = col;
				indices.clear();
				lines.clear();
			} else if (title != null && !row.isEmpty()) {
				indices.add(i);
				lines.add(row);
			}
		}
		if (title != null) {
			out.add(new Widget(title, column, titleRow, List.copyOf(indices), List.copyOf(lines)));
		}
		return out;
	}

	/** Largest column index used by any widget, or -1. */
	public static int lastColumn(List<Widget> widgets) {
		int last = -1;
		for (Widget w : widgets) {
			last = Math.max(last, w.column());
		}
		return last;
	}
}
