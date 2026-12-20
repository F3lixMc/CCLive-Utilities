package net.felix.utilities.Overall.tabwidgets;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.utilities.Factory.mklevel.data.PowerCrystalLevelUtility;

/**
 * How a widget value is shown. A new look is one constant plus its case in the renderer;
 * unknown widgets fall back to {@link #PLAIN} with the server's own colors.
 */
public enum TabWidgetStyle {
	/** "138 / 2,283", "6,750 / 6,750 Materialien", "46,392,029 / 85,245,159 [30]". */
	PROGRESS,
	/** "↑ 0%" or "↑ 25% [Name 12:00]". */
	BOOSTER,
	PLAIN;

	private static final Pattern FRACTION = Pattern.compile(
			"^([\\d.,]+)([a-zA-Z]*)\\s*/\\s*([\\d.,]+)([a-zA-Z]*)\\s*(.*)$");
	private static final Pattern LEVEL = Pattern.compile("\\[(\\d+)]");
	private static final Pattern PERCENT = Pattern.compile("\\[(\\d+(?:[.,]\\d+)?)%]");
	private static final Pattern BOOST = Pattern.compile("^↑\\s*([\\d.,]+)%\\s*(.*)$");

	/** Parsed "current / max" value; {@code ratio} is -1 when the units differ. */
	public record Progress(String current, String max, double ratio, String rest, int level) {
	}

	/** Power crystal widget: level from the required XP, progress in percent (100 = level up ready). */
	public record Crystal(int level, double percent) {
	}

	/** Parsed booster value. */
	public record Boost(String percent, boolean active, String rest) {
	}

	public static TabWidgetStyle of(String line) {
		if (progress(line) != null) {
			return PROGRESS;
		}
		return boost(line) != null ? BOOSTER : PLAIN;
	}

	public static Progress progress(String line) {
		if (line == null) {
			return null;
		}
		Matcher m = FRACTION.matcher(line.trim());
		if (!m.matches()) {
			return null;
		}
		String rest = m.group(5).trim();
		int level = -1;
		Matcher lv = LEVEL.matcher(rest);
		if (lv.find()) {
			level = Integer.parseInt(lv.group(1));
			rest = (rest.substring(0, lv.start()) + rest.substring(lv.end())).trim();
		}
		double ratio = -1;
		double current = number(m.group(1));
		double max = number(m.group(3));
		if (current == 0) {
			// Zero is empty whatever the unit of the maximum ("0 / 5,850dw").
			ratio = 0;
		} else if (m.group(2).equalsIgnoreCase(m.group(4)) && current > 0 && max > 0) {
			ratio = current / max;
		}
		return new Progress(m.group(1) + m.group(2), m.group(3) + m.group(4), ratio, rest, level);
	}

	/** Crystal data for a "[Machtkristall der Gier]" widget with "79916425235/69453766050 XP [100%]". */
	public static Crystal crystal(String title, String line) {
		if (title == null || !(title.startsWith("Machtkristall ") || title.startsWith("Power Crystal "))) {
			return null;
		}
		Progress p = progress(line);
		if (p == null) {
			return null;
		}
		long current = (long) number(p.current());
		long required = (long) number(p.max());
		int level = PowerCrystalLevelUtility.levelFromRequiredXp(required);
		Matcher m = PERCENT.matcher(p.rest());
		double percent = m.find() ? Double.parseDouble(m.group(1).replace(',', '.'))
				: PowerCrystalLevelUtility.calculatePercent(current, required);
		return new Crystal(level, percent);
	}

	public static Boost boost(String line) {
		if (line == null) {
			return null;
		}
		Matcher m = BOOST.matcher(line.trim());
		if (!m.matches()) {
			return null;
		}
		return new Boost(m.group(1), number(m.group(1)) > 0, m.group(2).trim());
	}

	/** Server numbers use "," for thousands; a single "." or "," with 1-2 digits after it is a decimal point. */
	static double number(String text) {
		String t = text.trim();
		if (t.isEmpty()) {
			return -1;
		}
		if (t.matches("\\d+[.,]\\d{1,2}")) {
			t = t.replace(',', '.');
		} else {
			t = t.replace(",", "").replace(".", "");
		}
		try {
			return Double.parseDouble(t);
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
