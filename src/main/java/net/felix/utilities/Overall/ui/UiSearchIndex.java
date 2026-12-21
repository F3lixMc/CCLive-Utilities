package net.felix.utilities.Overall.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Pure, YACL-independent search index with ranked matching across title, path and keywords.
 */
public final class UiSearchIndex {

    public enum SourceType {
        CONFIG_OPTION,
        F6_WIDGET,
        KEYBIND,
        MENU,
        COMMAND
    }

    public record Entry(
            String title,
            String path,
            String keywords,
            SourceType sourceType,
            Runnable open
    ) {
        public Entry {
            title = title == null ? "" : title;
            path = path == null ? "" : path;
            keywords = keywords == null ? "" : keywords;
            sourceType = sourceType == null ? SourceType.CONFIG_OPTION : sourceType;
        }
    }

    public record SearchResult(Entry entry, int rank) {
    }

    public static final int RANK_TITLE_PREFIX = 0;
    public static final int RANK_TITLE_CONTAINS = 1;
    public static final int RANK_TITLE_WORDS = 2;
    public static final int RANK_PATH_OR_KEYWORDS = 3;

    private final List<Entry> entries = new ArrayList<>();

    public void add(Entry entry) {
        entries.add(Objects.requireNonNull(entry, "entry"));
    }

    public Entry add(String title, String path, String keywords, SourceType sourceType, Runnable open) {
        Entry entry = new Entry(title, path, keywords, sourceType, open);
        entries.add(entry);
        return entry;
    }

    public boolean replace(Entry oldEntry, Entry newEntry) {
        if (oldEntry == null || newEntry == null) {
            return false;
        }
        int idx = entries.indexOf(oldEntry);
        if (idx < 0) {
            return false;
        }
        entries.set(idx, newEntry);
        return true;
    }

    public void clear() {
        entries.clear();
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    /**
     * Searches all indexed entries using {@link UiSearchField#matches(String, String)} and sorts
     * matches by relevance: title prefix, title contains, multi-word title match, then path/keywords.
     */
    public List<SearchResult> search(String query) {
        String normalizedQuery = UiSearchField.normalize(query).trim();
        if (normalizedQuery.isEmpty()) {
            List<SearchResult> all = new ArrayList<>(entries.size());
            for (Entry entry : entries) {
                all.add(new SearchResult(entry, RANK_TITLE_PREFIX));
            }
            return all;
        }

        List<SearchResult> results = new ArrayList<>();
        for (Entry entry : entries) {
            String candidate = entry.title() + " " + entry.path() + " " + entry.keywords();
            if (!UiSearchField.matches(query, candidate)) {
                continue;
            }
            results.add(new SearchResult(entry, rankOf(query, normalizedQuery, entry)));
        }
        results.sort(Comparator.comparingInt(SearchResult::rank)
                .thenComparingInt(r -> r.entry().sourceType() == SourceType.CONFIG_OPTION ? 0 : 1));
        return results;
    }

    public List<Entry> searchEntries(String query) {
        List<SearchResult> ranked = search(query);
        List<Entry> out = new ArrayList<>(ranked.size());
        for (SearchResult result : ranked) {
            out.add(result.entry());
        }
        return out;
    }

    private static int rankOf(String rawQuery, String normalizedQuery, Entry entry) {
        String normalizedTitle = UiSearchField.normalize(entry.title()).trim();
        if (normalizedTitle.startsWith(normalizedQuery)) {
            return RANK_TITLE_PREFIX;
        }
        if (normalizedTitle.contains(normalizedQuery)) {
            return RANK_TITLE_CONTAINS;
        }
        if (UiSearchField.matches(rawQuery, entry.title())) {
            return RANK_TITLE_WORDS;
        }
        return RANK_PATH_OR_KEYWORDS;
    }
}
