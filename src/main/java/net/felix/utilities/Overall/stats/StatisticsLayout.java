package net.felix.utilities.Overall.stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;

/**
 * Pure geometry, responsive grid layout, and search-filtering math for {@link CcStatisticsScreen}.
 */
public final class StatisticsLayout {

	public static final int PANEL_PREFERRED_WIDTH = 640;
	public static final int PANEL_PREFERRED_HEIGHT = 420;
	public static final int NARROW_BREAKPOINT = 420;
	public static final int SIDEBAR_ROW_HEIGHT = 22;
	public static final int SECTION_HEADER_HEIGHT = 18;
	public static final int SECTION_HEADER_SUB_HEIGHT = 28;
	public static final int CARD_HEIGHT = 44;
	public static final int CARD_GAP = 6;
	public static final int SECTION_GAP = 8;
	public static final int MIN_CARD_WIDTH = 150;
	public static final int MAX_COLUMNS = 3;
	/** Compact sections (short labels and values) fit more, narrower cards. */
	public static final int COMPACT_MIN_CARD_WIDTH = 105;
	public static final int COMPACT_MAX_COLUMNS = 4;
	public static final int SEARCH_HEIGHT = 20;
	/** Card chrome: icon left, text right of it; shared by layout and drawing. */
	public static final int CARD_ICON_SIZE = 24;
	public static final int CARD_PADDING_X = 7;
	public static final int CARD_TEXT_GAP = 6;

	public record ResolvedSection(String title, String subTitle, List<StatEntry.Resolved> entries, boolean compact) {
		public ResolvedSection(String title, String subTitle, List<StatEntry.Resolved> entries) {
			this(title, subTitle, entries, false);
		}

		public ResolvedSection(String title, List<StatEntry.Resolved> entries) {
			this(title, "", entries, false);
		}
	}

	public record ResolvedCategory(String id, String title, StatIcon icon, List<ResolvedSection> sections) {
	}

	public record HeaderPlacement(String title, String subTitle, int y, int height) {
		public HeaderPlacement(String title, int y, int height) {
			this(title, "", y, height);
		}
	}

	public record CardPlacement(StatEntry.Resolved entry, int x, int y, int width, int height) {
	}

	public record ContentPlan(List<HeaderPlacement> headers, List<CardPlacement> cards, int totalHeight) {
	}

	private StatisticsLayout() {
	}

	public static int panelWidth(int screenWidth) {
		return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, screenWidth);
	}

	public static int panelHeight(int screenHeight) {
		return UiPanel.fitSize(PANEL_PREFERRED_HEIGHT, screenHeight);
	}

	public static int sidebarWidth(int panelWidth, int screenWidth, int categoryCount) {
		if (categoryCount <= 0 || panelWidth <= 0) {
			return 0;
		}
		int inner = Math.max(0, panelWidth - UiTheme.PADDING * 2);
		if (screenWidth < NARROW_BREAKPOINT) {
			return Math.max(88, Math.min(116, (int) Math.round(inner * 0.31)));
		}
		return Math.min(150, Math.max(110, inner / 4));
	}

	public static int columnCount(int availableWidth) {
		return columnCount(availableWidth, false);
	}

	public static int columnCount(int availableWidth, boolean compact) {
		if (availableWidth <= 0) {
			return 1;
		}
		int minWidth = compact ? COMPACT_MIN_CARD_WIDTH : MIN_CARD_WIDTH;
		int maxColumns = compact ? COMPACT_MAX_COLUMNS : MAX_COLUMNS;
		return Math.max(1, Math.min(maxColumns, (availableWidth + CARD_GAP) / (minWidth + CARD_GAP)));
	}

	/**
	 * Column count where every card is at least {@code requiredCardWidth} wide, so its text fits without being
	 * cut off. Never more columns than {@link #columnCount(int, boolean)} allows, never fewer than one.
	 */
	public static int columnCount(int availableWidth, boolean compact, int requiredCardWidth) {
		int columns = columnCount(availableWidth, compact);
		while (columns > 1 && cardWidth(availableWidth, columns) < requiredCardWidth) {
			columns--;
		}
		return columns;
	}

	/** Card width needed to show text of width {@code textWidth} next to the icon. */
	public static int requiredCardWidth(int textWidth) {
		return CARD_PADDING_X + CARD_ICON_SIZE + CARD_TEXT_GAP + Math.max(0, textWidth) + CARD_PADDING_X;
	}

	public static int cardWidth(int availableWidth, int columns) {
		int cols = Math.max(1, columns);
		return Math.max(60, (availableWidth - CARD_GAP * (cols - 1)) / cols);
	}

	/** Resolves all lazy {@link StatEntry} suppliers once for a refresh snapshot. */
	public static List<ResolvedCategory> resolveAll(List<StatCategory> categories) {
		if (categories == null || categories.isEmpty()) {
			return List.of();
		}
		List<ResolvedCategory> out = new ArrayList<>(categories.size());
		for (StatCategory category : categories) {
			List<ResolvedSection> resolvedSections = new ArrayList<>(category.sections().size());
			for (StatCategory.Section section : category.sections()) {
				List<StatEntry.Resolved> resolvedEntries = new ArrayList<>(section.entries().size());
				for (StatEntry entry : section.entries()) {
					resolvedEntries.add(entry.resolve());
				}
				resolvedSections.add(new ResolvedSection(section.title(), section.subTitle(), List.copyOf(resolvedEntries),
						section.compact()));
			}
			out.add(new ResolvedCategory(category.id(), category.title(), category.icon(), List.copyOf(resolvedSections)));
		}
		return List.copyOf(out);
	}

	/** Selects the active category's sections or searches across all categories when {@code query} is non-blank. */
	public static List<ResolvedSection> visibleSections(
			List<ResolvedCategory> categories, String selectedCategoryId, String query) {
		if (categories == null || categories.isEmpty()) {
			return List.of();
		}
		if (query == null || query.isBlank()) {
			for (ResolvedCategory category : categories) {
				if (Objects.equals(category.id(), selectedCategoryId)) {
					return category.sections();
				}
			}
			return categories.get(0).sections();
		}

		List<ResolvedSection> matches = new ArrayList<>();
		for (ResolvedCategory category : categories) {
			for (ResolvedSection section : category.sections()) {
				List<StatEntry.Resolved> matchedEntries = new ArrayList<>();
				for (StatEntry.Resolved entry : section.entries()) {
					String candidate = category.title() + " " + section.title() + " " + section.subTitle() + " "
							+ entry.label() + " " + entry.value() + " " + entry.subLine();
					if (UiSearchField.matches(query, candidate)) {
						matchedEntries.add(entry);
					}
				}
				if (!matchedEntries.isEmpty()) {
					String headerTitle = section.title().isBlank() || section.title().equals(category.title())
							? category.title()
							: category.title() + " · " + section.title();
					matches.add(new ResolvedSection(headerTitle, section.subTitle(), List.copyOf(matchedEntries), section.compact()));
				}
			}
		}
		return List.copyOf(matches);
	}

	/** Computes relative card and header positions inside a scroll area of width {@code availableWidth}. */
	public static ContentPlan planContent(List<ResolvedSection> sections, int availableWidth) {
		return planContent(sections, availableWidth, entry -> 0);
	}

	/**
	 * Like {@link #planContent(List, int)}, but uses fewer columns in a section while the widest card text
	 * (measured by {@code textWidth}) would not fit.
	 */
	public static ContentPlan planContent(List<ResolvedSection> sections, int availableWidth,
			ToIntFunction<StatEntry.Resolved> textWidth) {
		if (sections == null || sections.isEmpty()) {
			return new ContentPlan(List.of(), List.of(), 0);
		}
		int width = Math.max(80, availableWidth);
		List<HeaderPlacement> headers = new ArrayList<>();
		List<CardPlacement> cards = new ArrayList<>();

		int y = 0;
		for (int s = 0; s < sections.size(); s++) {
			ResolvedSection section = sections.get(s);
			if (s > 0) {
				y += SECTION_GAP;
			}
			if (section.title() != null && !section.title().isBlank()) {
				boolean hasSub = section.subTitle() != null && !section.subTitle().isBlank();
				int headerHeight = hasSub ? SECTION_HEADER_SUB_HEIGHT : SECTION_HEADER_HEIGHT;
				headers.add(new HeaderPlacement(section.title(), section.subTitle(), y, headerHeight));
				y += headerHeight;
			}
			List<StatEntry.Resolved> entries = section.entries();
			if (entries.isEmpty()) {
				continue;
			}
			if (entries.size() == 1 && entries.get(0).error()) {
				cards.add(new CardPlacement(entries.get(0), 0, y, width, CARD_HEIGHT));
				y += CARD_HEIGHT;
				continue;
			}
			int widestText = 0;
			for (StatEntry.Resolved entry : entries) {
				widestText = Math.max(widestText, textWidth.applyAsInt(entry));
			}
			int columns = columnCount(width, section.compact(), requiredCardWidth(widestText));
			int tileWidth = cardWidth(width, columns);
			int rows = (entries.size() + columns - 1) / columns;
			for (int i = 0; i < entries.size(); i++) {
				int col = i % columns;
				int row = i / columns;
				int cardX = col * (tileWidth + CARD_GAP);
				int cardY = y + row * (CARD_HEIGHT + CARD_GAP);
				// Stretch last column by up to remainder pixels so the right edge stays flush.
				int w = (col == columns - 1) ? Math.max(tileWidth, width - cardX) : tileWidth;
				cards.add(new CardPlacement(entries.get(i), cardX, cardY, w, CARD_HEIGHT));
			}
			y += rows * CARD_HEIGHT + Math.max(0, rows - 1) * CARD_GAP;
		}
		return new ContentPlan(List.copyOf(headers), List.copyOf(cards), y);
	}
}
