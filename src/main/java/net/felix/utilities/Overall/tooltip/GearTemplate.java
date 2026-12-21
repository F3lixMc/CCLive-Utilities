package net.felix.utilities.Overall.tooltip;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.utilities.Overall.tooltip.TooltipLayout.*;

import static net.felix.utilities.Overall.tooltip.TooltipLayout.*;

/** Compact layout of equipment and blueprints. Lines without a known meaning stay text. */
public class GearTemplate implements TooltipTemplate {

	private static final Pattern PLAIN_CLICK = Pattern.compile(
			"^(Shift\\s*[+-]?\\s*)?(Links|Rechts|Mittel)klick(?!\\s*:).*", Pattern.CASE_INSENSITIVE);
	/** Vanilla line of dyed items, e.g. cosmetics. */
	private static final Pattern DYED = Pattern.compile("^(Color|Farbe): #\\p{XDigit}{6}$|^(Dyed|Gefärbt)$");
	private static final Pattern BADGE = Pattern.compile("^[⦁•●·]\\s*\\[(.+)]$");
	private static final Pattern VALUE = Pattern.compile("^\\[?(\\p{L}[\\p{L} ]*?)]?:?\\s+([\\d.,]+\\p{L}{0,3}%?)$");
	private static final Pattern STAT = Pattern.compile("^([+-]\\s?[\\d.,]+\\p{L}{0,3}\\s?%?)\\s+(\\p{L}.*)$");
	private static final Pattern COST = Pattern.compile(
			"^([\\d.,]+\\p{L}{0,3})\\s*/\\s*([\\d.,]+\\p{L}{0,3})\\s+(.+?)(?:\\s*[(\\[]([^()\\[\\]]+)[)\\]])?$");

	@Override
	public boolean matches(List<Line> lines) {
		// The filter of the shop is called "[Bauplan]" only
		if (lines.getFirst().plain().trim().indexOf("[Bauplan]") > 0) {
			return true;
		}
		boolean statistics = false;
		boolean gear = false;
		for (Line line : lines) {
			if (line == null) {
				continue;
			}
			String text = line.plain().trim();
			statistics |= text.equals("Statistik");
			gear |= text.startsWith("[Item Score]") || text.startsWith("Erfahrung [") || text.equals("[Eigenschaften]");
		}
		return statistics && gear;
	}

	@Override
	public List<Block> build(List<Line> lines) {
		return new Builder(lines).build();
	}

	/** Goes through the lines and collects the blocks. Subclasses handle the lines of their tooltips in {@link #special}. */
	protected static class Builder {
		protected final List<Block> blocks = new ArrayList<>();
		protected final List<Block> trailing = new ArrayList<>();
		protected final List<Tag> tags = new ArrayList<>();
		protected final List<String> subtitle = new ArrayList<>();
		/** The aspect whose text is being read. */
		protected Aspect aspect;
		private final List<Line> lines;
		private final List<Run> rarity = new ArrayList<>();
		private Values values;
		/** Still in the lines below the name, where the type of the item is. */
		private boolean top = true;

		protected Builder(List<Line> lines) {
			this.lines = lines;
		}

		public final List<Block> build() {
			blocks.add(new Header(title(lines.getFirst(), tags), tags, subtitle, rarity));
			for (int i = 1; i < lines.size(); i++) {
				Line line = lines.get(i);
				if (line == null) {
					blocks.add(new Other(i));
				} else if (line.blank()) {
					top &= subtitle.isEmpty();
					aspect = null;
				} else {
					i += add(line, i + 1 < lines.size() ? lines.get(i + 1) : null);
				}
			}
			blocks.addAll(trailing);
			return blocks;
		}

		/** @return true if the line was handled */
		protected boolean special(String text, List<Run> runs, Line line) {
			return false;
		}

		/** Start of the aspect name in a line that begins an aspect, or -1. */
		protected int aspectStart(String text) {
			return text.startsWith("⭐") || text.startsWith("★") ? 1 : text.startsWith("Enthält: ") ? "Enthält: ".length() : -1;
		}

		protected final void addValue(String label, String value, int color) {
			if (values == null) {
				values = new Values(new ArrayList<>());
				blocks.add(values);
			}
			values.values().add(new Value(label, value, color));
		}

		protected final void addHint(Line line) {
			last(blocks, Hints.class, () -> new Hints(new ArrayList<>())).lines().add(line);
		}

		protected final void addCost(String name, String current, String required, int color, String location, int locationColor) {
			last(blocks, Costs.class, () -> new Costs(new ArrayList<>())).costs().add(new Cost(name.trim(), current, required,
					color, location == null ? "" : location, location == null ? WHITE : locationColor));
		}

		/** @return number of following lines that belong to this one */
		private int add(Line line, Line next) {
			List<Run> runs = trim(line.runs());
			String text = text(runs);
			if (text.equals("[Eigenschaften]") || text.equals("Statistik") || text.equals("Benötigt:")) {
				top = false;
				aspect = null;
				return 0;
			}
			if (DYED.matcher(text).matches()) {
				trailing.add(new TextBlock(line));
				return 0;
			}
			if (isGlyph(text)) {
				rarity.addAll(runs);
				aspect = null;
				return 0;
			}
			if (special(text, runs, line)) {
				return 0;
			}
			int aspectStart = aspectStart(text);
			if (aspectStart >= 0) {
				return addAspect(runs, text, aspectStart, next);
			}
			Matcher cost = COST.matcher(text);
			if (isHint(runs) && (aspect == null || !PLAIN_CLICK.matcher(text).matches())) {
				aspect = null;
				addHint(line);
			} else if (cost.matches()) {
				aspect = null;
				addCost(cost.group(3), cost.group(1), cost.group(2), color(runs), cost.group(4),
						cost.group(4) == null ? WHITE : colorAt(runs, cost.start(4)));
			} else if (aspect != null) {
				aspect.text().add(new Line(runs, List.of(), false));
			} else if (!addProperty(line, runs, text)) {
				addText(line, text);
			}
			return 0;
		}

		private int addAspect(List<Run> runs, String text, int start, Line next) {
			Matcher shift = SHIFT_INFO.matcher(text);
			boolean shiftHint = shift.find();
			List<Run> name = trim(sub(runs, start, shiftHint ? shift.start() : text.length()));
			// The hint of blueprints stands on its own line
			boolean ownLine = !shiftHint && next != null && SHIFT_INFO.matcher(next.plain().trim()).matches();
			aspect = new Aspect(unbracket(name), shiftHint || ownLine, new ArrayList<>());
			blocks.add(aspect);
			top = false;
			return ownLine ? 1 : 0;
		}

		/** Modifiers, progress, stats and values. */
		private boolean addProperty(Line line, List<Run> runs, String text) {
			Matcher badge = BADGE.matcher(text);
			Matcher stat = STAT.matcher(text);
			Matcher value = VALUE.matcher(text);
			Progress progress = progress(line);
			if (badge.matches()) {
				last(blocks, Badges.class, () -> new Badges(new ArrayList<>())).tags()
						.add(new Tag(badge.group(1), colorAt(runs, badge.start(1))));
			} else if (progress != null) {
				blocks.add(progress);
			} else if (stat.matches()) {
				last(blocks, Stats.class, () -> new Stats(new ArrayList<>())).stats().add(new Stat(
						stat.group(1), stat.group(2), colorAt(runs, stat.start(1)), colorAt(runs, stat.start(2))));
			} else if (value.matches() && line.right().isEmpty()) {
				addValue(value.group(1), value.group(2), colorAt(runs, value.start(2)));
			} else {
				return false;
			}
			top = false;
			return true;
		}

		private void addText(Line line, String text) {
			if (top && text.chars().allMatch(c -> Character.isLetter(c) || c == ' ' || c == '-')) {
				addSubtitle(text);
				if (!line.right().isEmpty()) {
					subtitle.add(text(line.right()));
				}
			} else {
				top &= subtitle.isEmpty();
				blocks.add(new TextBlock(line));
			}
		}

		protected void addSubtitle(String text) {
			subtitle.add(text);
		}
	}
}
