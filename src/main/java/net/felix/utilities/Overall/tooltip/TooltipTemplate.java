package net.felix.utilities.Overall.tooltip;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Overall.tooltip.TooltipLayout.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.felix.utilities.Overall.tooltip.TooltipLayout.*;

/**
 * Decides what a kind of tooltip looks like. To add one: implement {@link #matches} and {@link #build} and register it
 * with {@link Registry#register}. Results are cached, so both run only when the content of the tooltip changes.
 * A null line is a component that is not text, it belongs into the blocks as {@link Other} with its index.
 */
public interface TooltipTemplate {

	boolean matches(List<Line> lines);

	List<Block> build(List<Line> lines);

	/** Registered templates, the first enabled one that matches is used, otherwise {@link Generic}. */
	final class Registry {
		private record Entry(TooltipTemplate template, BooleanSupplier enabled) {
		}

		private static final List<Entry> ENTRIES = new ArrayList<>();

		private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities");

		static {
			register(new GearTemplate(), () -> CCLiveUtilitiesConfig.HANDLER.instance().modernTooltipsGear);
			register(new ViewerTemplate(), () -> CCLiveUtilitiesConfig.HANDLER.instance().modernTooltipsGear);
		}

		private Registry() {
		}

		/**
		 * Later templates come before earlier ones, so a new one can replace a part of a template of the mod.
		 *
		 * @param enabled config option of the template
		 */
		public static void register(TooltipTemplate template, BooleanSupplier enabled) {
			ENTRIES.addFirst(new Entry(template, enabled));
		}

		/** Enabled templates in the order they are asked. */
		public static List<TooltipTemplate> enabled() {
			return ENTRIES.stream().filter(entry -> entry.enabled().getAsBoolean()).map(Entry::template).toList();
		}

		public static List<Block> build(List<TooltipTemplate> templates, List<Line> lines) {
			if (!lines.isEmpty() && lines.getFirst() != null) {
				for (TooltipTemplate template : templates) {
					try {
						if (template.matches(lines)) {
							return template.build(lines);
						}
					} catch (RuntimeException e) {
						LOGGER.error("Tooltip template {} failed and is switched off until restart", template.getClass().getName(), e);
						ENTRIES.removeIf(entry -> entry.template() == template);
					}
				}
			}
			return Generic.INSTANCE.build(lines);
		}
	}

	/** Every tooltip without a template of its own: the lines in their order, filters and progress bars as blocks. */
	final class Generic implements TooltipTemplate {
		public static final Generic INSTANCE = new Generic();
		private static final Pattern OPTION = Pattern.compile("^([→•])\\s*(?:⦁\\s*)?(\\[)?([^\\[\\]]+?)]?$");

		private Generic() {
		}

		@Override
		public boolean matches(List<Line> lines) {
			return true;
		}

		@Override
		public List<Block> build(List<Line> lines) {
			List<Block> blocks = new ArrayList<>();
			for (int i = 0; i < lines.size(); i++) {
				Line line = lines.get(i);
				if (line == null) {
					blocks.add(new Other(i));
				} else if (line.blank()) {
					if (blocks.size() > 1 && !(blocks.getLast() instanceof Gap)) {
						blocks.add(new Gap());
					}
				} else {
					Options options = i == 0 ? null : options(lines, i);
					if (options != null) {
						blocks.add(options);
						i += options.options().size() - 1;
						if (blocks.getFirst() instanceof TextBlock title) {
							blocks.set(0, new TextBlock(withoutBrackets(title.line())));
						}
						continue;
					}
					Progress progress = i == 0 ? null : progress(line);
					blocks.add(progress != null ? progress : new TextBlock(line));
				}
			}
			while (!blocks.isEmpty() && blocks.getLast() instanceof Gap) {
				blocks.removeLast();
			}
			return blocks;
		}

		/** The entries of a filter starting at a line, exactly one of them selected, or null. */
		private static Options options(List<Line> lines, int start) {
			List<Option> options = new ArrayList<>();
			int selected = 0;
			for (int i = start; i < lines.size() && lines.get(i) != null; i++) {
				List<Run> runs = trim(lines.get(i).runs());
				Matcher matcher = OPTION.matcher(text(runs));
				if (!matcher.matches()) {
					break;
				}
				boolean active = matcher.group(1).equals("→");
				selected += active ? 1 : 0;
				String name = matcher.group(3);
				int rarity = rarityColor(name);
				// Only modifiers have a color of their own, the rest is green or red depending on the selection
				boolean badge = matcher.group(2) != null && rarity < 0;
				int color = badge ? colorAt(runs, matcher.start(3)) : rarity;
				options.add(new Option(name, color, active, badge));
			}
			return options.size() > 1 && selected == 1 ? new Options(options) : null;
		}

		/** Color of a rarity name, or -1. */
		private static int rarityColor(String name) {
			return switch (name) {
				case "Gewöhnlich" -> WHITE;
				case "Außergewöhnlich" -> 0x1EFF00;
				case "Selten" -> 0x0070DD;
				case "Episch" -> 0xA335EE;
				case "Legendär" -> 0xFF8000;
				default -> -1;
			};
		}

		private static Line withoutBrackets(Line line) {
			List<Run> runs = new ArrayList<>();
			for (Run run : line.runs()) {
				runs.add(new Run(run.text().replaceAll("[\\[\\]]", ""), run.color(), run.style()));
			}
			return new Line(trim(runs), line.right(), line.centered());
		}
	}
}
