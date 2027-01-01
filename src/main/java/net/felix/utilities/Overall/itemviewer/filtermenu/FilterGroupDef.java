package net.felix.utilities.Overall.itemviewer.filtermenu;

import java.util.List;

public class FilterGroupDef {
    final String title;
    final FilterGroup.SectionKind kind;
    final List<FilterOptionDef> options;

    FilterGroupDef(String title, List<FilterOptionDef> options) {
        this(title, FilterGroup.SectionKind.CHIPS, options);
    }

    FilterGroupDef(String title, FilterGroup.SectionKind kind, List<FilterOptionDef> options) {
        this.title = title;
        this.kind = kind;
        this.options = options;
    }
}
