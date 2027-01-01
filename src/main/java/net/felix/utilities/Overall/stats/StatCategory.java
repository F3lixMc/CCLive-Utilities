package net.felix.utilities.Overall.stats;

import java.util.List;

/**
 * Category in the CC statistics sidebar, containing titled sections of {@link StatEntry} cards.
 */
public record StatCategory(
		String id,
		String title,
		StatIcon icon,
		List<Section> sections
) {

	/**
	 * Named section header with an optional sub-line and its stat cards. {@code compact}: short cards, so more of
	 * them fit side by side.
	 */
	public record Section(String title, String subTitle, List<StatEntry> entries, boolean compact) {
		public Section(String title, String subTitle, List<StatEntry> entries) {
			this(title, subTitle, entries, false);
		}

		public Section {
			title = title == null ? "" : title;
			subTitle = subTitle == null ? "" : subTitle;
			entries = entries == null ? List.of() : List.copyOf(entries);
		}

		public Section(String title, List<StatEntry> entries) {
			this(title, "", entries);
		}
	}

	public StatCategory {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("StatCategory id must not be blank");
		}
		title = title == null || title.isBlank() ? id : title;
		icon = icon == null ? StatIcon.OVERVIEW : icon;
		sections = sections == null ? List.of() : List.copyOf(sections);
	}
}
