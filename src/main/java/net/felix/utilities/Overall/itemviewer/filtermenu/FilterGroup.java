package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.List;

public class FilterGroup {

    enum SectionKind {
        CHIPS,
        MODIFIERS,
        COST_ROWS,
        ATTRIBUTE_ROWS
    }

    final String title;
    final SectionKind kind;
    final List<FilterOption> options;
    int columnX;
    int columnWidth;
    int headerY;
    int bottomY;
    int cardX;
    int cardY;
    int cardWidth;
    int cardHeight;

    FilterGroup(String title, List<FilterOption> options) {
        this(title, SectionKind.CHIPS, options);
    }

    FilterGroup(String title, SectionKind kind, List<FilterOption> options) {
        this.title = title;
        this.kind = kind;
        this.options = options;
    }
}
