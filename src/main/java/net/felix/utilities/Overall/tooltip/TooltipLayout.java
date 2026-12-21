package net.felix.utilities.Overall.tooltip;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The parts of a modern tooltip: lines (input) and blocks (output of a {@link TooltipTemplate}, drawn by
 * {@link ModernTooltip}), plus text helpers for templates. The text logic is independent of Minecraft classes:
 * styles are passed through as opaque objects.
 */
public final class TooltipLayout {

	public static final int WHITE = 0xFFFFFF;

	/** Text with one style. */
	public record Run(String text, int color, Object style) {
	}

	/** A line without alignment spacers. {@code right} is the part that was pushed to the right edge. */
	public record Line(List<Run> runs, List<Run> right, boolean centered) {
		public String plain() {
			return text(runs);
		}

		public boolean blank() {
			return plain().isBlank() && right.isEmpty();
		}
	}

	/** Part of a line: text, a mouse button or a key. */
	public sealed interface Inline permits Text, Mouse, Key {
	}

	public record Text(List<Run> runs) implements Inline {
	}

	/** {@code button}: 0 left, 1 right, 2 middle, 3 any. */
	public record Mouse(int button, boolean shift) implements Inline {
	}

	public record Key(String name) implements Inline {
	}

	public sealed interface Block permits TextBlock, Gap, Header, Badges, Values, Progress, Stats, Costs, Aspect, Hints, Options, Other, CustomBlock {
	}

	public record TextBlock(Line line) implements Block {
	}

	public record Gap() implements Block {
	}

	public record Tag(String text, int color) {
	}

	public record Header(List<Run> name, List<Tag> tags, List<String> subtitle, List<Run> rarity) implements Block {
	}

	public record Badges(List<Tag> tags) implements Block {
	}

	public record Value(String label, String value, int color) {
	}

	public record Values(List<Value> values) implements Block {
	}

	/** {@code suffix} is the text behind the bar, usually the percentage. */
	public record Progress(List<Run> label, float fraction, int color, String suffix) implements Block {
	}

	public record Stat(String value, String name, int valueColor, int color) {
	}

	public record Stats(List<Stat> stats) implements Block {
	}

	public record Cost(String name, String current, String required, int color, String location, int locationColor) {
	}

	public record Costs(List<Cost> costs) implements Block {
	}

	public record Aspect(List<Run> title, boolean shiftHint, List<Line> text) implements Block {
	}

	public record Hints(List<Line> lines) implements Block {
	}

	/** An entry of a filter. {@code badge}: a modifier category with its own icon. Color -1: none of its own. */
	public record Option(String text, int color, boolean selected, boolean badge) {
	}

	public record Options(List<Option> options) implements Block {
	}

	/** A block that measures and draws itself, for content the other blocks do not cover. */
	public non-sealed interface CustomBlock extends Block {
		int width(TooltipCanvas canvas);

		int height(TooltipCanvas canvas);

		/** @param width space between the paddings of the tooltip */
		void draw(TooltipCanvas canvas, int x, int y, int width);
	}

	/** A component that is not text, referenced by its index in the original list. */
	public record Other(int index) implements Block {
	}

	private static final Pattern MOUSE = Pattern.compile(
			"\\[\\s*(Shift\\s*[+-]?\\s*)?(Links|Rechts|Mittel|Maus)?klick\\s*](\\s*:)?\\s*"
					+ "|(?<!\\p{L})(Shift\\s*[+-]?\\s*)?(Links|Rechts|Mittel)klick(?!\\p{L})(\\s*:)?\\s*",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern HOTKEY = Pattern.compile("^\\s*\\(?(.*?)\\s*(?:mit )?Hotkey:\\s*([^)]+?)\\)?\\s*$");
	static final Pattern SHIFT_INFO = Pattern.compile("\\(Shift für (?:mehr )?Info\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern BAR = Pattern.compile("\\[?([\\u2580-\\u259F\\u25A0-\\u25AF]{6,})]?\\s*(.*)$");
	private static final Pattern PERCENT = Pattern.compile("([\\d.,]+)\\s*%");
	private static final Pattern TITLE_TAG = Pattern.compile("\\[([^\\[\\]]+)]");
	private static final Pattern FLOOR = Pattern.compile("Ebene (\\d+)");
	private static final int SPLIT_WIDTH = 10;

	private TooltipLayout() {
	}

	public static String text(List<Run> runs) {
		StringBuilder builder = new StringBuilder();
		for (Run run : runs) {
			builder.append(run.text());
		}
		return builder.toString();
	}

	/** The runs between two char positions of the joined text. */
	public static List<Run> sub(List<Run> runs, int from, int to) {
		List<Run> result = new ArrayList<>();
		int position = 0;
		for (Run run : runs) {
			int start = Math.max(from - position, 0);
			int end = Math.min(to - position, run.text().length());
			if (start < end) {
				result.add(new Run(run.text().substring(start, end), run.color(), run.style()));
			}
			position += run.text().length();
		}
		return result;
	}

	public static List<Run> trim(List<Run> runs) {
		String text = text(runs);
		int from = 0;
		int to = text.length();
		while (from < to && Character.isWhitespace(text.charAt(from))) {
			from++;
		}
		while (to > from && Character.isWhitespace(text.charAt(to - 1))) {
			to--;
		}
		return sub(runs, from, to);
	}

	/** Color of the first visible character. */
	public static int color(List<Run> runs) {
		for (Run run : runs) {
			if (!run.text().isBlank()) {
				return run.color();
			}
		}
		return WHITE;
	}

	/** Color of the first visible character from a char position on. */
	public static int colorAt(List<Run> runs, int position) {
		return color(sub(runs, position, Integer.MAX_VALUE));
	}

	/**
	 * Removes the alignment spacers of the server. They are made for the Minecraft font and
	 * would misalign every other one. Spacers within a composed glyph text are kept.
	 */
	public static Line align(List<Run> runs, IntPredicate spacer, IntUnaryOperator advance) {
		String text = text(runs);
		int start = 0;
		int lead = 0;
		while (start < text.length() && spacer.test(text.charAt(start))) {
			lead += advance.applyAsInt(text.charAt(start++));
		}
		int end = text.length();
		while (end > start && (spacer.test(text.charAt(end - 1)) || text.charAt(end - 1) == ' ')) {
			end--;
		}
		int split = -1;
		int splitEnd = -1;
		for (int i = start; i < end && split < 0; ) {
			if (!spacer.test(text.charAt(i))) {
				i++;
				continue;
			}
			int gap = 0;
			int from = i;
			while (i < end && spacer.test(text.charAt(i))) {
				gap += advance.applyAsInt(text.charAt(i++));
			}
			if (gap >= SPLIT_WIDTH) {
				split = from;
				splitEnd = i;
			}
		}
		if (split < 0) {
			return new Line(sub(runs, start, end), List.of(), lead >= SPLIT_WIDTH);
		}
		// A title can carry a suffix behind its closing spacers, it stays centered without them
		return new Line(trim(sub(runs, start, split)), withoutSpacers(sub(runs, splitEnd, end), spacer), false);
	}

	private static List<Run> withoutSpacers(List<Run> runs, IntPredicate spacer) {
		List<Run> result = new ArrayList<>();
		for (Run run : runs) {
			StringBuilder kept = new StringBuilder();
			run.text().chars().filter(c -> !spacer.test(c)).forEach(c -> kept.append((char) c));
			if (!kept.isEmpty()) {
				result.add(new Run(kept.toString(), run.color(), run.style()));
			}
		}
		return trim(result);
	}

	/** Splits a line into text, mouse buttons and keys. */
	public static List<Inline> inlines(List<Run> runs) {
		List<Inline> result = new ArrayList<>();
		String text = text(runs);
		Matcher hotkey = HOTKEY.matcher(text);
		if (hotkey.matches()) {
			result.add(new Key(hotkey.group(2)));
			if (!hotkey.group(1).isBlank()) {
				result.add(new Text(sub(runs, hotkey.start(1), hotkey.end(1))));
			}
			return result;
		}
		int position = 0;
		Matcher mouse = MOUSE.matcher(text);
		while (mouse.find()) {
			addText(result, sub(runs, position, mouse.start()));
			boolean shift = mouse.group(1) != null || mouse.group(4) != null;
			String button = mouse.group(2) != null ? mouse.group(2) : mouse.group(5);
			// "[Shift-Klick]" without a button name means Shift + left click.
			int index = button == null && shift ? 0 : buttonIndex(button);
			result.add(new Mouse(index, shift));
			position = mouse.end();
		}
		List<Run> rest = sub(runs, position, text.length());
		Matcher shift = SHIFT_INFO.matcher(text(rest));
		if (shift.find()) {
			addText(result, trim(sub(rest, 0, shift.start())));
			result.add(new Key("Shift"));
			result.add(new Text(List.of(new Run("Mehr Info", 0x9AA0AC, null))));
		} else {
			addText(result, rest);
		}
		return result;
	}

	private static void addText(List<Inline> target, List<Run> runs) {
		if (!runs.isEmpty()) {
			target.add(new Text(runs));
		}
	}

	private static int buttonIndex(String name) {
		return name == null ? 3 : switch (Character.toLowerCase(name.charAt(0))) {
			case 'l' -> 0;
			case 'r' -> 1;
			default -> name.equalsIgnoreCase("Mittel") ? 2 : 3;
		};
	}

	/** Progress bar drawn with block characters, or null. */
	public static Progress progress(Line line) {
		String text = line.plain();
		Matcher matcher = BAR.matcher(text);
		if (!matcher.find()) {
			return null;
		}
		String bar = matcher.group(1);
		int color = colorAt(line.runs(), matcher.start(1));
		float fraction;
		Matcher percent = PERCENT.matcher(matcher.group(2));
		if (percent.find()) {
			fraction = parse(percent.group(1)) / 100f;
		} else {
			int filled = 0;
			while (filled < bar.length() && bar.charAt(filled) == bar.charAt(0)
					&& colorAt(line.runs(), matcher.start(1) + filled) == color) {
				filled++;
			}
			fraction = filled / (float) bar.length();
		}
		return new Progress(trim(sub(line.runs(), 0, matcher.start())), Math.clamp(fraction, 0f, 1f), color, matcher.group(2).trim());
	}

	private static float parse(String number) {
		try {
			return Float.parseFloat(number.replace(',', '.'));
		} catch (NumberFormatException e) {
			return 0f;
		}
	}

	/** Line that starts with a mouse button or a key. */
	public static boolean isHint(List<Run> runs) {
		List<Inline> inlines = inlines(runs);
		return !inlines.isEmpty() && !(inlines.getFirst() instanceof Text);
	}

	/** Joins the lines to one text and breaks it again at the given width. */
	public static List<Line> wrap(List<Line> lines, int width, ToIntFunction<List<Run>> measure) {
		List<Run> all = new ArrayList<>();
		for (Line line : lines) {
			if (!all.isEmpty()) {
				all.add(new Run(" ", WHITE, null));
			}
			all.addAll(trim(line.runs()));
		}
		String text = text(all);
		List<Line> result = new ArrayList<>();
		int start = 0;
		int end = 0;
		for (int i = 0; i <= text.length(); i++) {
			if (i < text.length() && text.charAt(i) != ' ') {
				continue;
			}
			if (end > start && measure.applyAsInt(sub(all, start, i)) > width) {
				result.add(new Line(trim(sub(all, start, end)), List.of(), false));
				start = end + 1;
			}
			end = i;
		}
		if (start < text.length()) {
			result.add(new Line(trim(sub(all, start, text.length())), List.of(), false));
		}
		return result;
	}

	/** Separates "[+30] Name [Sternengeschmiedet]" and "Name - [Bauplan] [e97]" into name and tags. */
	public static List<Run> title(Line line, List<Tag> tags) {
		List<Run> all = new ArrayList<>(line.runs());
		if (!line.right().isEmpty()) {
			all.add(new Run(" ", WHITE, null));
			all.addAll(line.right());
		}
		String text = text(all);
		Matcher matcher = TITLE_TAG.matcher(text);
		int from = 0;
		int to = text.length();
		while (matcher.find()) {
			tags.add(new Tag(matcher.group(1), colorAt(all, matcher.start(1))));
			if (text.substring(0, matcher.start()).isBlank()) {
				from = matcher.end();
			} else {
				to = Math.min(to, matcher.start());
			}
		}
		List<Run> name = trim(sub(all, from, Math.max(from, to)));
		String plain = text(name);
		return plain.endsWith(" -") ? trim(sub(name, 0, plain.length() - 2)) : name;
	}

	public static List<Run> unbracket(List<Run> runs) {
		String text = text(runs);
		return text.startsWith("[") && text.endsWith("]") ? sub(runs, 1, text.length() - 1) : runs;
	}

	/** One glyph of the server font, e.g. the rarity. */
	public static boolean isGlyph(String text) {
		return text.length() == 1 && text.charAt(0) >= '㐀' && text.charAt(0) <= '䶿'
				|| text.length() == 1 && text.charAt(0) >= '' && text.charAt(0) <= '';
	}

	/** The last block if it has this type, otherwise a new one. Collects consecutive lines in one block. */
	public static <T extends Block> T last(List<Block> blocks, Class<T> type, java.util.function.Supplier<T> factory) {
		if (type.isInstance(blocks.getLast())) {
			return type.cast(blocks.getLast());
		}
		T block = factory.get();
		blocks.add(block);
		return block;
	}

	/** Short form of a cost location: "Ebene 97" becomes "e97". */
	public static String shortLocation(String location) {
		Matcher matcher = FLOOR.matcher(location);
		return matcher.matches() ? "e" + matcher.group(1) : location;
	}

	/** Floor of a cost location, or 0. */
	public static int floor(String location) {
		Matcher matcher = FLOOR.matcher(location);
		return matcher.matches() ? Integer.parseInt(matcher.group(1)) : 0;
	}
}
