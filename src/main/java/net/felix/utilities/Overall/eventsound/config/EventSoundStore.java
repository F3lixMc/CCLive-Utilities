package net.felix.utilities.Overall.eventsound.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.felix.utilities.Overall.eventsound.data.EventSoundKind;
import net.felix.utilities.Overall.eventsound.data.EventSoundRule;
import net.felix.utilities.Overall.eventsound.sound.EventSoundLibrary;
import net.felix.utilities.Other.util.JsonConfigFiles;

/**
 * Lädt und speichert die Event-Sound-Regeln als JSON.
 */
public final class EventSoundStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int BUILTIN_VERSION = 1;
    private static final String STARFORGED_RULE_ID = "builtin-sternengeschmiedet";
    private static final List<EventSoundRule> RULES = new ArrayList<>();
    private static int builtinVersion;
    private static boolean loaded;

    private EventSoundStore() {
    }

    public static void load() {
        synchronized (RULES) {
            RULES.clear();
            builtinVersion = 0;
            FileContents saved = JsonConfigFiles.readWithBackup(EventSoundPaths.rulesFile(),
                    content -> GSON.fromJson(content, FileContents.class));
            if (saved != null) {
                builtinVersion = Math.max(0, saved.builtinVersion);
                if (saved.rules != null) {
                    for (EventSoundRule rule : saved.rules) {
                        if (rule != null && rule.kind != null && rule.id != null && !rule.id.isBlank()) {
                            RULES.add(rule);
                        }
                    }
                }
            }
            if (builtinVersion < BUILTIN_VERSION) {
                if (RULES.stream().noneMatch(EventSoundStore::isStarforgedRule)) {
                    RULES.add(starforgedRule());
                }
                builtinVersion = BUILTIN_VERSION;
                write();
            }
            loaded = true;
        }
    }

    public static List<EventSoundRule> rules() {
        synchronized (RULES) {
            if (!loaded) {
                load();
            }
            List<EventSoundRule> copies = new ArrayList<>();
            for (EventSoundRule rule : RULES) {
                copies.add(rule.copy());
            }
            return Collections.unmodifiableList(copies);
        }
    }

    public static Optional<EventSoundRule> findSmithing(String state) {
        return rules().stream()
                .filter(rule -> rule.kind == EventSoundKind.SMITHING && state.equals(rule.target))
                .findFirst();
    }

    public static Optional<EventSoundRule> findBlueprint(String name) {
        return rules().stream()
                .filter(rule -> rule.kind == EventSoundKind.BLUEPRINT && name.equals(rule.target))
                .findFirst();
    }

    public static void save(EventSoundRule rule) {
        if (rule == null || rule.kind == null || rule.id == null) {
            return;
        }
        rule.volume = Math.max(0f, Math.min(1f, rule.volume));
        synchronized (RULES) {
            if (!loaded) {
                load();
            }
            RULES.removeIf(existing -> sameSlot(existing, rule));
            RULES.add(rule.copy());
            write();
        }
    }

    public static void remove(String id) {
        if (id == null) {
            return;
        }
        synchronized (RULES) {
            if (!loaded) {
                load();
            }
            if (RULES.removeIf(rule -> id.equals(rule.id))) {
                write();
            }
        }
    }

    private static boolean sameSlot(EventSoundRule existing, EventSoundRule rule) {
        if (existing.id.equals(rule.id)) {
            return true;
        }
        if (rule.kind == EventSoundKind.SMITHING && existing.kind == EventSoundKind.SMITHING) {
            return rule.target != null && rule.target.equals(existing.target);
        }
        if (rule.kind == EventSoundKind.BLUEPRINT && existing.kind == EventSoundKind.BLUEPRINT) {
            return rule.target != null && rule.target.equals(existing.target);
        }
        return false;
    }

    private static boolean isStarforgedRule(EventSoundRule rule) {
        return rule.kind == EventSoundKind.SMITHING && "Sternengeschmiedet".equals(rule.target);
    }

    private static EventSoundRule starforgedRule() {
        EventSoundRule rule = new EventSoundRule();
        rule.id = STARFORGED_RULE_ID;
        rule.kind = EventSoundKind.SMITHING;
        rule.target = "Sternengeschmiedet";
        rule.soundFile = EventSoundLibrary.BUNDLED_STARFORGED;
        rule.volume = 1f;
        rule.fromServer = true;
        rule.fromPlayer = false;
        return rule;
    }

    private static void write() {
        FileContents contents = new FileContents();
        contents.builtinVersion = builtinVersion;
        contents.rules = new ArrayList<>(RULES);
        JsonConfigFiles.saveLater(EventSoundPaths.rulesFile(), GSON.toJson(contents));
    }

    public static void resetForTests() {
        synchronized (RULES) {
            RULES.clear();
            builtinVersion = 0;
            loaded = false;
        }
    }

    private static final class FileContents {
        int builtinVersion;
        List<EventSoundRule> rules = new ArrayList<>();
    }
}
