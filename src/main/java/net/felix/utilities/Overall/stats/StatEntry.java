package net.felix.utilities.Overall.stats;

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
		String label,
		Supplier<String> value,
		Supplier<String> subLine,
		boolean error
) {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/stats");

	/** Evaluated snapshot of a {@link StatEntry} safe for rendering and filtering. */
	public record Resolved(StatIcon icon, String label, String value, String subLine, boolean error) {
	}

	public StatEntry {
		icon = icon == null ? StatIcon.OVERVIEW : icon;
		label = label == null ? "" : label;
		value = Objects.requireNonNull(value, "value");
		subLine = subLine == null ? () -> "" : subLine;
	}

	public StatEntry(String label, Supplier<String> value) {
		this(StatIcon.OVERVIEW, label, value, () -> "", false);
	}

	public StatEntry(String label, Supplier<String> value, Supplier<String> subLine) {
		this(StatIcon.OVERVIEW, label, value, subLine, false);
	}

	public static StatEntry of(StatIcon icon, String label, Supplier<String> value) {
		return new StatEntry(icon, label, value, () -> "", false);
	}

	public static StatEntry of(StatIcon icon, String label, Supplier<String> value, String subLine) {
		String safeSub = subLine == null ? "" : subLine;
		return new StatEntry(icon, label, value, () -> safeSub, false);
	}

	public static StatEntry of(StatIcon icon, String label, Supplier<String> value, Supplier<String> subLine) {
		return new StatEntry(icon, label, value, subLine, false);
	}

	public static StatEntry error(String label, String detail) {
		String safeDetail = detail == null ? "" : detail;
		return new StatEntry(StatIcon.WARNING, label, () -> "Fehler", () -> safeDetail, true);
	}

	/** Evaluates value and sub-line safely; exceptions yield an error card instead of crashing. */
	public Resolved resolve() {
		try {
			String resolvedValue = value.get();
			String resolvedSub = subLine.get();
			return new Resolved(
					icon,
					label,
					resolvedValue == null ? "-" : resolvedValue,
					resolvedSub == null ? "" : resolvedSub,
					error);
		} catch (Throwable t) {
			LOGGER.error("Stat entry '{}' failed to evaluate", label, t);
			String detail = t.getClass().getSimpleName()
					+ (t.getMessage() != null && !t.getMessage().isBlank() ? ": " + t.getMessage() : "");
			return new Resolved(StatIcon.WARNING, label, "Fehler", detail, true);
		}
	}
}
