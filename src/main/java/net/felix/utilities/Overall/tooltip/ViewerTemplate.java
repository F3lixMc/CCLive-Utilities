package net.felix.utilities.Overall.tooltip;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.utilities.Overall.tooltip.TooltipLayout.*;

import static net.felix.utilities.Overall.tooltip.TooltipLayout.*;

/** Tooltips of the item viewer. They have the content of {@link GearTemplate} in other words. */
public final class ViewerTemplate extends GearTemplate {

	private static final Pattern COST = Pattern.compile(
			"^([\\d.,]+\\p{L}{0,3})\\s+(\\p{L}.*?)(?:\\s*[(\\[]([^()\\[\\]]+)[)\\]])?$");
	private static final Pattern FLOOR = Pattern.compile("^\\[?Ebene (\\d+)]?$");
	private static final Pattern FORGING = Pattern.compile("^\\[(.+)] möglich$");
	private static final Pattern CRAFTABLE = Pattern.compile("^Kosten:\\s+(\\d+x) Herstellbar$");
	private static final Pattern STATUS = Pattern.compile("^Status: \\[((?:Nicht )?Gefunden)]$");

	@Override
	public boolean matches(List<Line> lines) {
		for (Line line : lines) {
			String text = line == null ? "" : line.plain().trim();
			if (text.startsWith("[ItemScore] ") || text.equals("Bauplan-Shop:") || STATUS.matcher(text).matches()) {
				return true;
			}
		}
		return false;
	}

	@Override
	public List<Block> build(List<Line> lines) {
		return new ViewerBuilder(lines).build();
	}

	private static final class ViewerBuilder extends Builder {
		private boolean costs;

		private ViewerBuilder(List<Line> lines) {
			super(lines);
		}

		@Override
		protected int aspectStart(String text) {
			return text.startsWith("Aspekt: ") ? "Aspekt: ".length() : super.aspectStart(text);
		}

		@Override
		protected void addSubtitle(String text) {
			// Same order as the items of the server
			int dash = text.indexOf(" - ");
			if (dash >= 0) {
				subtitle.add(text.substring(dash + 3));
				subtitle.add(text.substring(0, dash));
			} else {
				super.addSubtitle(text);
			}
		}

		@Override
		protected boolean special(String text, List<Run> runs, Line line) {
			return property(text, runs, line) || section(text, line) || favorite(text, runs) || cost(text, runs);
		}

		private boolean property(String text, List<Run> runs, Line line) {
			Matcher floor = FLOOR.matcher(text);
			Matcher forging = FORGING.matcher(text);
			Matcher status = STATUS.matcher(text);
			if (text.startsWith("minecraft:")) {
				trailing.add(new TextBlock(line));
			} else if (floor.matches()) {
				tags.add(new Tag("e" + floor.group(1), WHITE));
			} else if (forging.matches()) {
				tags.add(new Tag(forging.group(1), colorAt(runs, forging.start(1))));
			} else if (status.matches()) {
				aspect = null;
				addValue("Status", status.group(1), colorAt(runs, status.start(1)));
			} else {
				Matcher craftable = CRAFTABLE.matcher(text);
				if (!craftable.matches()) {
					return false;
				}
				aspect = null;
				costs = true;
				addValue("Herstellbar", craftable.group(1), colorAt(runs, craftable.start(1)));
			}
			return true;
		}

		private boolean section(String text, Line line) {
			boolean shop = text.equals("Bauplan-Shop:");
			if (!shop && !text.equals("Kosten:")) {
				return false;
			}
			costs = true;
			aspect = null;
			if (shop) {
				blocks.add(new TextBlock(line));
			}
			return true;
		}

		private boolean favorite(String text, List<Run> runs) {
			if (text.equals("Zu Favoriten hinzufügen:") || text.equals("Aus Favoriten entfernen:")) {
				return true;
			}
			if (!text.startsWith("Mit Rechtsklick ")) {
				return false;
			}
			String action = text.contains("entfernen") ? "Favorit entfernen" : "Favorit hinzufügen";
			addHint(new Line(List.of(new Run("[Rechtsklick] " + action, color(runs), null)), List.of(), false));
			return true;
		}

		private boolean cost(String text, List<Run> runs) {
			Matcher cost = COST.matcher(text);
			if (!costs || !cost.matches()) {
				return false;
			}
			addCost(cost.group(2), "", cost.group(1), color(runs), cost.group(3),
					cost.group(3) == null ? WHITE : colorAt(runs, cost.start(3)));
			return true;
		}
	}
}
