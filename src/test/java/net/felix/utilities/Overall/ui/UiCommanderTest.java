package net.felix.utilities.Overall.ui;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiCommanderTest {

    private record DummySource(boolean allowSecret) {
    }

    @Test
    void mixesAndRanksAllSourceTypesIncludingCommands() {
        UiSearchIndex index = new UiSearchIndex();
        UiSearchIndex.Entry cmd = index.add(
                "/cclive kits", UiSearchSources.PATH_COMMANDS, "cclive kits",
                UiSearchIndex.SourceType.COMMAND, () -> {});
        UiSearchIndex.Entry menu = index.add(
                "Kits", UiSearchSources.PATH_MENU, "kits uebersicht",
                UiSearchIndex.SourceType.MENU, () -> {});
        UiSearchIndex.Entry option = index.add(
                "Kits Filter aktivieren", "Town > Kits", "",
                UiSearchIndex.SourceType.CONFIG_OPTION, () -> {});
        UiSearchIndex.Entry f6 = index.add(
                "Kits Button", UiSearchSources.PATH_F6, "",
                UiSearchIndex.SourceType.F6_WIDGET, () -> {});
        UiSearchIndex.Entry keybind = index.add(
                "Taste für Kits", UiSearchSources.PATH_KEYBINDS, "G",
                UiSearchIndex.SourceType.KEYBIND, () -> {});

        List<UiSearchIndex.Entry> results = index.searchEntries("kits");
        assertEquals(List.of(option, menu, f6, cmd, keybind), results);
        assertEquals("Befehl", UiSearchSources.typeLabel(UiSearchIndex.SourceType.COMMAND));
        assertEquals("Befehl", UiSearchSources.rightLabel(cmd));
    }

    @Test
    void recentHistoryDeduplicatesNewestFirstAndCapsAtEight() {
        List<UiCommander.RecentKey> history = List.of();
        for (int i = 1; i <= 10; i++) {
            history = UiCommander.recordRecent(history, new UiCommander.RecentKey(
                    UiSearchIndex.SourceType.CONFIG_OPTION, "Option " + i, "Overall"), UiCommander.MAX_RECENT);
        }
        assertEquals(8, history.size());
        assertEquals("Option 10", history.get(0).title());
        assertEquals("Option 3", history.get(7).title());

        // Re-using an older entry moves it to the front without increasing size.
        history = UiCommander.recordRecent(history, new UiCommander.RecentKey(
                UiSearchIndex.SourceType.CONFIG_OPTION, "Option 5", "Overall"), UiCommander.MAX_RECENT);
        assertEquals(8, history.size());
        assertEquals("Option 5", history.get(0).title());
        assertEquals("Option 10", history.get(1).title());
        assertEquals(1, history.stream().filter(k -> "Option 5".equals(k.title())).count());
    }

    @Test
    void emptySearchShowsRecentWhenAvailableOtherwiseTopLevelMenus() {
        UiSearchIndex.Entry menu1 = new UiSearchIndex.Entry(
                "Event-Sounds", UiSearchSources.PATH_MENU, "", UiSearchIndex.SourceType.MENU, () -> {});
        UiSearchIndex.Entry menu2 = new UiSearchIndex.Entry(
                "Kits", UiSearchSources.PATH_MENU, "", UiSearchIndex.SourceType.MENU, () -> {});
        UiSearchIndex.Entry npcAlert = new UiSearchIndex.Entry(
                "Forschung", UiSearchSources.PATH_NPC_ALERTS, "", UiSearchIndex.SourceType.MENU, () -> {});
        UiSearchIndex.Entry option = new UiSearchIndex.Entry(
                "Commander aktivieren", "Overall > Commander", "", UiSearchIndex.SourceType.CONFIG_OPTION, () -> {});
        UiSearchIndex.Entry command = new UiSearchIndex.Entry(
                "/cclive help", UiSearchSources.PATH_COMMANDS, "cclive help", UiSearchIndex.SourceType.COMMAND, () -> {});
        List<UiSearchIndex.Entry> all = List.of(option, menu1, npcAlert, command, menu2);

        // No recent history -> falls back to top-level PATH_MENU entries only.
        assertEquals(List.of(menu1, menu2),
                UiCommander.selectEmptySearchEntries(List.of(), all, UiCommander.MAX_RECENT));

        // Non-matching recent history -> also falls back to menus.
        List<UiCommander.RecentKey> staleRecent = List.of(
                new UiCommander.RecentKey(UiSearchIndex.SourceType.F6_WIDGET, "Boss HP", UiSearchSources.PATH_F6));
        assertEquals(List.of(menu1, menu2),
                UiCommander.selectEmptySearchEntries(staleRecent, all, UiCommander.MAX_RECENT));

        // Matching recent history -> returned in recent order (newest first), skipping missing items.
        List<UiCommander.RecentKey> recent = List.of(
                UiCommander.RecentKey.of(command),
                new UiCommander.RecentKey(UiSearchIndex.SourceType.F6_WIDGET, "Missing", UiSearchSources.PATH_F6),
                UiCommander.RecentKey.of(option));
        assertEquals(List.of(command, option),
                UiCommander.selectEmptySearchEntries(recent, all, UiCommander.MAX_RECENT));
    }

    @Test
    void selectionMovementWrapsAndScrollFollowsSelection() {
        assertEquals(-1, UiCommander.moveSelection(0, 1, 0));
        assertEquals(0, UiCommander.moveSelection(-1, 1, 5));
        assertEquals(4, UiCommander.moveSelection(-1, -1, 5));
        assertEquals(1, UiCommander.moveSelection(0, 1, 5));
        assertEquals(0, UiCommander.moveSelection(4, 1, 5));
        assertEquals(4, UiCommander.moveSelection(0, -1, 5));

        int rowH = 22;
        int viewH = 8 * rowH;
        // 12 rows total, rows 0..7 fit in view [0..176].
        assertEquals(0, UiCommander.scrollForSelection(0, 0, rowH, viewH, 12));
        assertEquals(0, UiCommander.scrollForSelection(7, 0, rowH, viewH, 12));
        assertEquals(rowH, UiCommander.scrollForSelection(8, 0, rowH, viewH, 12));
        assertEquals(4 * rowH, UiCommander.scrollForSelection(11, 0, rowH, viewH, 12));
        // Moving back up scrolls viewport up cleanly.
        assertEquals(2 * rowH, UiCommander.scrollForSelection(2, 4 * rowH, rowH, viewH, 12));
    }

    @Test
    void groupsKeybindsFromPlainRecordsInCategoryOrder() {
        List<UiConfigScreen.KeybindRecord> records = List.of(
                new UiConfigScreen.KeybindRecord("1", "cclive-utilities:overall", "Allgemein", "Commander"),
                new UiConfigScreen.KeybindRecord("2", "cclive-utilities:kills", "Kill Tracker", "Umschalten"),
                new UiConfigScreen.KeybindRecord("3", "cclive-utilities:overall", "Allgemein", "Coin Reset"),
                new UiConfigScreen.KeybindRecord("4", "", "Ignoriert", "Ungültig"),
                new UiConfigScreen.KeybindRecord("5", "cclive-utilities:addon", "", "Addon Taste")
        );

        List<UiConfigScreen.KeybindGroupRecord> groups = UiConfigScreen.groupKeybinds(records);
        assertEquals(3, groups.size());

        assertEquals("cclive-utilities:overall", groups.get(0).categoryId());
        assertEquals("Allgemein", groups.get(0).categoryName());
        assertEquals(List.of("Commander", "Coin Reset"),
                groups.get(0).entries().stream().map(UiConfigScreen.KeybindRecord::displayName).toList());

        assertEquals("cclive-utilities:kills", groups.get(1).categoryId());
        assertEquals(1, groups.get(1).entries().size());

        assertEquals("cclive-utilities:addon", groups.get(2).categoryId());
        assertEquals("cclive-utilities:addon", groups.get(2).categoryName());
    }

    @Test
    void commandFilteringKeepsNoArgModCommandsRespectsRequiresAndDropsStaffAndDev() {
        CommandDispatcher<DummySource> dispatcher = new CommandDispatcher<>();
        AtomicBoolean allowSecret = new AtomicBoolean(false);

        dispatcher.register(LiteralArgumentBuilder.<DummySource>literal("cclive")
                .then(LiteralArgumentBuilder.<DummySource>literal("help").executes(c -> 1))
                .then(LiteralArgumentBuilder.<DummySource>literal("secret")
                        .requires(DummySource::allowSecret)
                        .executes(c -> 1))
                .then(LiteralArgumentBuilder.<DummySource>literal("mod")
                        .executes(c -> 1)
                        .then(LiteralArgumentBuilder.<DummySource>literal("panel").executes(c -> 1)))
                .then(LiteralArgumentBuilder.<DummySource>literal("perms")
                        .then(LiteralArgumentBuilder.<DummySource>literal("list").executes(c -> 1)))
                .then(LiteralArgumentBuilder.<DummySource>literal("devtools").executes(c -> 1))
                .then(LiteralArgumentBuilder.<DummySource>literal("report")
                        .then(com.mojang.brigadier.builder.RequiredArgumentBuilder
                                .<DummySource, String>argument("player", StringArgumentType.word())
                                .executes(c -> 1))));

        dispatcher.register(LiteralArgumentBuilder.<DummySource>literal("bp")
                .then(LiteralArgumentBuilder.<DummySource>literal("reset").executes(c -> 1)));
        dispatcher.register(LiteralArgumentBuilder.<DummySource>literal("cards-statues")
                .then(LiteralArgumentBuilder.<DummySource>literal("show").executes(c -> 1)));
        dispatcher.register(LiteralArgumentBuilder.<DummySource>literal("chat")
                .then(com.mojang.brigadier.builder.RequiredArgumentBuilder
                        .<DummySource, String>argument("mode", StringArgumentType.word())
                        .executes(c -> 1)));
        dispatcher.register(LiteralArgumentBuilder.<DummySource>literal("fcc")
                .then(LiteralArgumentBuilder.<DummySource>literal("test").executes(c -> 1)));

        List<String> withoutSecret = UiSearchSources.collectNoArgCommands(
                dispatcher,
                new DummySource(false),
                UiSearchSources.MOD_COMMAND_ROOTS,
                UiSearchSources::isExcludedCommanderCommand);
        assertEquals(List.of("bp reset", "cards-statues show", "cclive help"), withoutSecret);

        allowSecret.set(true);
        List<String> withSecret = UiSearchSources.collectNoArgCommands(
                dispatcher,
                new DummySource(allowSecret.get()),
                UiSearchSources.MOD_COMMAND_ROOTS,
                UiSearchSources::isExcludedCommanderCommand);
        assertEquals(List.of("bp reset", "cards-statues show", "cclive help", "cclive secret"), withSecret);
        assertFalse(withSecret.contains("cclive"));
        assertFalse(withSecret.contains("chat"));
        assertTrue(withSecret.stream().noneMatch(c -> c.startsWith("cclive mod")
                || c.startsWith("cclive perms") || c.startsWith("cclive devtools")));
    }
}
