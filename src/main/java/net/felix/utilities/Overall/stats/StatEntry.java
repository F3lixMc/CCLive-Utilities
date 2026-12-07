package net.felix.utilities.Overall.stats;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Single statistic entry displayed as a card/tile.
 * Values are evaluated via suppliers so data collection stays decoupled from UI rendering.
 */
public record StatEntry(
		StatIcon icon,
		String itemIconName,
		StatScope scope,
		String label,
		Supplier<String> value,
		Supplier<String> subLine,
		boolean error,
		Supplier<List<Segment>> subSegments
) {

	/** Colored piece of a sub-line; color is RGB. */
	public record Segment(String text, int color) {
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/stats");

	/** Evaluated snapshot of a {@link StatEntry} safe for rendering and filtering. */
	public record Resolved(
			StatIcon icon,
			String itemIconName,
			StatScope scope,
			String label,
			String value,
			String subLine,
			boolean error,
			List<Segment> subSegments
	) {
		public Resolved {
			subSegments = subSegments == null ? List.of() : List.copyOf(subSegments);
		}

		public Resolved(StatIcon icon, String itemIconName, StatScope scope, String label, String value,
				String subLine, boolean error) {
			this(icon, itemIconName, scope, label, value, subLine, error, List.of());
		}

		public Resolved(StatIcon icon, String label, String value, String subLine, boolean error) {
			this(icon, null, StatScope.ALL_TIME, label, value, subLine, error, List.of());
		}
	}

	public StatEntry {
		icon = icon == null ? StatIcon.OVERVIEW : icon;
		itemIconName = itemIconName != null && !itemIconName.isBlank() ? itemIconName : null;
		scope = scope == null ? StatScope.ALL_TIME : scope;
		label = label == null ? "" : label;
		value = Objects.requireNonNull(value, "value");
		subLine = subLine == null ? () -> "" : subLine;
		subSegments = subSegments == null ? List::of : subSegments;
	}

	public StatEntry(StatIcon icon, String itemIconName, StatScope scope, String label, Supplier<String> value,
			Supplier<String> subLine, boolean error) {
		this(icon, itemIconName, scope, label, value, subLine, error, null);
	}

	/** Card whose sub-line is drawn in colored pieces; the plain text is kept for search and tooltips. */
	public static StatEntry colored(StatIcon icon, StatScope scope, String label, Supplier<String> value,
			Supplier<List<Segment>> segments) {
		Supplier<String> plain = () -> {
			StringBuilder text = new StringBuilder();
			for (Segment segment : segments.get()) {
				text.append(segment.text());
			}
			return text.toString();
		};
		return new StatEntry(icon, null, scope, label, value, plain, false, segments);
	}

	public StatEntry(StatIcon icon, String label, Supplier<String> value, Supplier<String> subLine, boolean error) {
		this(icon, null, StatScope.ALL_TIME, label, value, subLine, error);
	}

	public StatEntry(String label, Supplier<String> value) {
		this(StatIcon.OVERVIEW, null, StatScope.ALL_TIME, label, value, () -> "", false);
	}

	public StatEntry(String label, Supplier<String> value, Supplier<String> subLine) {
		this(StatIcon.OVERVIEW, null, StatScope.ALL_TIME, label, value, subLine, false);
	}

	public static StatEntry of(StatIcon icon, String label, Supplier<String> value) {
		return new StatEntry(icon, null, StatScope.ALL_TIME, label, value, () -> "", false);
	}

	public static StatEntry of(StatIcon icon, String label, Supplier<String> value, String subLine) {
		String safeSub = subLine == null ? "" : subLine;
		return new StatEntry(icon, null, StatScope.ALL_TIME, label, value, () -> safeSub, false);
	}

	public static StatEntry of(StatIcon icon, String label, Supplier<String> value, Supplier<String> subLine) {
		return new StatEntry(icon, null, StatScope.ALL_TIME, label, value, subLine, false);
	}

	public static StatEntry of(StatIcon icon, StatScope scope, String label, Supplier<String> value, Supplier<String> subLine) {
		return new StatEntry(icon, null, scope, label, value, subLine, false);
	}

	public static StatEntry of(StatIcon icon, StatScope scope, String label, Supplier<String> value, String subLine) {
		String safeSub = subLine == null ? "" : subLine;
		return new StatEntry(icon, null, scope, label, value, () -> safeSub, false);
	}

	public static StatEntry ofItem(
			String itemIconName,
			StatIcon fallbackIcon,
			StatScope scope,
			String label,
			Supplier<String> value,
			Supplier<String> subLine) {
		return new StatEntry(fallbackIcon, itemIconName, scope, label, value, subLine, false);
	}

	public static StatEntry error(String label, String detail) {
		String safeDetail = detail == null ? "" : detail;
		return new StatEntry(StatIcon.WARNING, null, StatScope.ALL_TIME, label, () -> "Fehler", () -> safeDetail, true);
	}

	/** Evaluates value and sub-line safely; exceptions yield an error card instead of crashing. */
	public Resolved resolve() {
		try {
			String resolvedValue = value.get();
			String resolvedSub = subLine.get();
			return new Resolved(
					icon,
					itemIconName,
					scope,
					label,
					resolvedValue == null ? "-" : resolvedValue,
					resolvedSub == null ? "" : resolvedSub,
					error,
					subSegments.get());
		} catch (Throwable t) {
			LOGGER.error("Stat entry '{}' failed to evaluate", label, t);
			String detail = t.getClass().getSimpleName()
					+ (t.getMessage() != null && !t.getMessage().isBlank() ? ": " + t.getMessage() : "");
			return new Resolved(StatIcon.WARNING, null, scope, label, "Fehler", detail, true);
		}
	}
}
