package net.felix.utilities.Overall.ui;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.felix.CCLiveUtilities;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.Community.chat.ignore.ChatIgnoreScreen;
import net.felix.Community.chat.rules.ChatRulesScreen;
import net.felix.utilities.Aincraft.kills.KillsUtilityDraggableOverlay;
import net.felix.utilities.Aincraft.materials.tracker.MaterialTrackerDraggableOverlay;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.DragOverlay.detail.ClipboardSettingsPanel;
import net.felix.utilities.DragOverlay.detail.DetailSettingsPanel;
import net.felix.utilities.DragOverlay.detail.TrackerDetailSettings;
import net.felix.utilities.DragOverlay.detail.TrackerSettingsPanel;
import net.felix.utilities.DragOverlay.editor.OverlayEditorScreen;
import net.felix.utilities.DragOverlay.editor.OverlayEditorUtility;
import net.felix.utilities.DragOverlay.editor.OverlayListPanel;
import net.felix.utilities.Factory.mklevel.ui.MkOverviewScreen;
import net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay;
import net.felix.utilities.Overall.eventsound.ui.EventSoundListScreen;
import net.felix.utilities.Overall.npcalerts.ui.NpcAlertsDetailScreen;
import net.felix.utilities.Overall.npcalerts.ui.NpcAlertsSettingsScreen;
import net.felix.utilities.Town.kits.ui.KitViewScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Populates {@link UiSearchIndex} with non-option sources (F6 widgets and details, NPC alerts,
 * keybinds, menus) and provides pure entry-building and label helpers for unit testing.
 */
public final class UiSearchSources {

    private static final Logger LOGGER = LoggerFactory.getLogger("CCLive-Utilities");

    public static final String PATH_F6 = "F6";
    public static final String PATH_NPC_ALERTS = "NPC Alerts";
    public static final String PATH_KEYBINDS = "Tastenbelegung";
    public static final String PATH_MENU = "Menü";
    public static final String PATH_COMMANDS = "Befehle";

    public static final Set<String> MOD_COMMAND_ROOTS = Set.of(
            "cclive", "bp", "cards-statues", "mats", "chat"
    );

    public record CommanderMeta(
            BooleanSupplier toggleGetter,
            BooleanSupplier toggleAvailable,
            Runnable toggleAction,
            boolean dropsParent
    ) {
        public boolean hasToggle() {
            return toggleAction != null;
        }
    }

    public record F6WidgetSpec(String displayName, String overlayKey, List<String> detailLabels, Runnable open) {
    }

    public record NpcAlertSpec(String displayName, String configKey, Runnable open) {
    }

    public record KeybindSpec(String title, String keyLabel, Runnable open) {
    }

    public record MenuSpec(String title, String keywords, boolean allowed, boolean preservesParent, Runnable open) {
    }

    public record ConfigOptionSpec(String title, String path, String keywords, Runnable open) {
    }

    private UiSearchSources() {
    }

    /** Returns the short German type label for a search source type. */
    public static String typeLabel(UiSearchIndex.SourceType sourceType) {
        if (sourceType == null) {
            return "";
        }
        return switch (sourceType) {
            case F6_WIDGET -> "F6";
            case KEYBIND -> "Taste";
            case MENU -> "Menü";
            case CONFIG_OPTION -> "Option";
            case COMMAND -> "Befehl";
        };
    }

    /** Returns the right-hand row badge for an entry (including current key label for keybinds). */
    public static String rightLabel(UiSearchIndex.Entry entry) {
        if (entry == null) {
            return "";
        }
        if (entry.sourceType() == UiSearchIndex.SourceType.KEYBIND && !entry.keywords().isBlank()) {
            return typeLabel(entry.sourceType()) + " · " + entry.keywords();
        }
        return typeLabel(entry.sourceType());
    }

    /**
     * Filters search results for the F6 overlay list's secondary section, dropping top-level F6
     * widget entries that are already shown as toggle rows above.
     */
    public static List<UiSearchIndex.SearchResult> secondaryResults(UiSearchIndex index, String query) {
        if (index == null || query == null || query.isBlank()) {
            return List.of();
        }
        List<UiSearchIndex.SearchResult> all = index.search(query);
        List<UiSearchIndex.SearchResult> filtered = new ArrayList<>(all.size());
        for (UiSearchIndex.SearchResult result : all) {
            UiSearchIndex.Entry entry = result.entry();
            if (entry.sourceType() == UiSearchIndex.SourceType.F6_WIDGET && PATH_F6.equals(entry.path())) {
                continue;
            }
            filtered.add(result);
        }
        return filtered;
    }

    public static void addF6WidgetEntries(UiSearchIndex index, List<F6WidgetSpec> widgets) {
        if (index == null || widgets == null) {
            return;
        }
        for (F6WidgetSpec widget : widgets) {
            if (widget == null || widget.displayName() == null || widget.displayName().isBlank()) {
                continue;
            }
            index.add(widget.displayName(), PATH_F6, "", UiSearchIndex.SourceType.F6_WIDGET, widget.open());
            if (widget.detailLabels() == null) {
                continue;
            }
            String detailPath = PATH_F6 + " > " + widget.displayName();
            for (String detailLabel : widget.detailLabels()) {
                if (detailLabel != null && !detailLabel.isBlank()) {
                    index.add(detailLabel, detailPath, "", UiSearchIndex.SourceType.F6_WIDGET, widget.open());
                }
            }
        }
    }

    public static void addNpcAlertEntries(UiSearchIndex index, List<NpcAlertSpec> rows) {
        if (index == null || rows == null) {
            return;
        }
        for (NpcAlertSpec row : rows) {
            if (row == null || row.displayName() == null || row.displayName().isBlank()) {
                continue;
            }
            index.add(row.displayName(), PATH_NPC_ALERTS, "", UiSearchIndex.SourceType.MENU, row.open());
        }
    }

    public static void addKeybindEntries(UiSearchIndex index, List<KeybindSpec> keybinds) {
        if (index == null || keybinds == null) {
            return;
        }
        for (KeybindSpec keybind : keybinds) {
            if (keybind == null || keybind.title() == null || keybind.title().isBlank()) {
                continue;
            }
            index.add(keybind.title(), PATH_KEYBINDS, keybind.keyLabel(), UiSearchIndex.SourceType.KEYBIND, keybind.open());
        }
    }

    public static void addMenuEntries(UiSearchIndex index, List<MenuSpec> menus,
                                      Collection<UiSearchIndex.Entry> dropsParentOut) {
        if (index == null || menus == null) {
            return;
        }
        for (MenuSpec menu : menus) {
            if (menu == null || !menu.allowed() || menu.title() == null || menu.title().isBlank()) {
                continue;
            }
            UiSearchIndex.Entry entry = index.add(
                    menu.title(), PATH_MENU, menu.keywords(), UiSearchIndex.SourceType.MENU, menu.open());
            if (!menu.preservesParent() && dropsParentOut != null) {
                dropsParentOut.add(entry);
            }
        }
    }

    public static void addConfigOptionEntries(UiSearchIndex index, List<ConfigOptionSpec> options) {
        if (index == null || options == null) {
            return;
        }
        for (ConfigOptionSpec option : options) {
            if (option == null || option.title() == null || option.title().isBlank()) {
                continue;
            }
            index.add(option.title(), option.path(), option.keywords(), UiSearchIndex.SourceType.CONFIG_OPTION, option.open());
        }
    }

    /**
     * Adds F6 widgets, NPC alerts, and menus to the main config screen's search index.
     * Keybinds are indexed directly by {@link UiConfigScreen} as editable rows.
     * Each source runs in its own try/catch so a single failure never breaks the screen.
     */
    public static void addConfigPageSources(UiSearchIndex index, Screen currentScreen,
                                            Set<UiSearchIndex.Entry> dropsParentOut) {
        runSource("F6-Widgets", () -> addLiveF6Sources(index, currentScreen, null, null));
        runSource("NPC-Alerts", () -> addLiveNpcAlertSources(index, currentScreen));
        runSource("Menüs", () -> addLiveMenuSources(index, currentScreen, dropsParentOut, false));
    }

    /**
     * Adds detail settings, NPC alerts, keybinds, menus, and config options to the F6 overlay
     * list's search index. Each source runs in its own try/catch.
     */
    public static void addOverlayListSources(UiSearchIndex index, OverlayEditorScreen editor) {
        runSource("F6-Detailoptionen", () -> addLiveF6Sources(index, editor, editor, null));
        runSource("NPC-Alerts", () -> addLiveNpcAlertSources(index, editor));
        runSource("Tastenbelegungen", () -> addLiveKeybindSources(index, editor));
        runSource("Menüs", () -> addLiveMenuSources(index, editor, null, true));
        runSource("Konfiguration", () -> addLiveConfigOptionSources(index, editor, null));
    }

    /**
     * Populates the Commander palette search index with all sources (config options, F6 widgets,
     * NPC alerts, keybinds, menus, and no-argument client commands of this mod).
     */
    public static void addCommanderSources(UiSearchIndex index, Screen previousScreen,
                                           Map<UiSearchIndex.Entry, CommanderMeta> metaOut) {
        OverlayEditorScreen existingEditor = previousScreen instanceof OverlayEditorScreen editor ? editor : null;
        Set<UiSearchIndex.Entry> dropsParent = Collections.newSetFromMap(new IdentityHashMap<>());
        runSource("Konfiguration", () -> addLiveConfigOptionSources(index, previousScreen, metaOut));
        runSource("F6-Widgets", () -> addLiveF6Sources(index, previousScreen, existingEditor, metaOut));
        runSource("NPC-Alerts", () -> addLiveNpcAlertSources(index, previousScreen));
        runSource("Tastenbelegungen", () -> addLiveKeybindSources(index, previousScreen));
        runSource("Menüs", () -> addLiveMenuSources(index, previousScreen, dropsParent, existingEditor != null));
        for (UiSearchIndex.Entry entry : dropsParent) {
            metaOut.put(entry, new CommanderMeta(null, null, null, true));
        }
        runSource("Befehle", () -> addLiveCommandSources(index, metaOut));
    }

    /** Commands that delete data or only serve testing; too risky for a palette that runs them on Enter. */
    private static final Set<String> UNSAFE_COMMAND_SEGMENTS = Set.of(
            "reset", "confirm", "delete", "test", "fragment_animation_test", "export-glyphs"
    );

    /** Returns true for staff, dev, test or data-deleting command paths that the Commander must never offer. */
    public static boolean isExcludedCommanderCommand(List<String> segments) {
        if (segments == null || segments.isEmpty()) {
            return true;
        }
        if (segments.stream().anyMatch(UNSAFE_COMMAND_SEGMENTS::contains)) {
            return true;
        }
        String first = segments.get(0);
        if ("mod".equals(first) || "perms".equals(first) || "devtools".equals(first)) {
            return true;
        }
        if (segments.size() >= 2 && "cclive".equals(first)) {
            String second = segments.get(1);
            return "mod".equals(second) || "perms".equals(second) || "devtools".equals(second);
        }
        return false;
    }

    /**
     * Collects executable no-argument literal command paths from {@code dispatcher}, restricted to
     * {@code allowedRoots}, respecting {@link CommandNode#canUse(Object)} and {@code excludedPath}.
     */
    public static <S> List<String> collectNoArgCommands(
            CommandDispatcher<S> dispatcher,
            S source,
            Set<String> allowedRoots,
            Predicate<List<String>> excludedPath) {
        if (dispatcher == null || allowedRoots == null || allowedRoots.isEmpty()) {
            return List.of();
        }
        Set<String> collected = new LinkedHashSet<>();
        Set<CommandNode<S>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (CommandNode<S> child : dispatcher.getRoot().getChildren()) {
            if (!(child instanceof LiteralCommandNode<S> literal) || !allowedRoots.contains(literal.getName())) {
                continue;
            }
            collectLiteralCommands(literal, source, new ArrayList<>(), excludedPath, collected, visited);
        }
        List<String> out = new ArrayList<>(collected);
        Collections.sort(out);
        return out;
    }

    private static <S> void collectLiteralCommands(
            LiteralCommandNode<S> node,
            S source,
            List<String> prefix,
            Predicate<List<String>> excludedPath,
            Set<String> out,
            Set<CommandNode<S>> visited) {
        if (!visited.add(node)) {
            return;
        }
        try {
            if (source != null && !node.canUse(source)) {
                return;
            }
            prefix.add(node.getName());
            if (excludedPath != null && excludedPath.test(Collections.unmodifiableList(prefix))) {
                prefix.remove(prefix.size() - 1);
                return;
            }
            if (node.getCommand() != null) {
                out.add(String.join(" ", prefix));
            }
            for (CommandNode<S> child : node.getChildren()) {
                if (child instanceof LiteralCommandNode<S> literalChild) {
                    collectLiteralCommands(literalChild, source, prefix, excludedPath, out, visited);
                }
            }
            prefix.remove(prefix.size() - 1);
        } finally {
            visited.remove(node);
        }
    }

    private static void runSource(String name, Runnable task) {
        try {
            task.run();
        } catch (Exception e) {
            LOGGER.error("Failed to build search source '{}'", name, e);
        }
    }

    private static void addLiveF6Sources(UiSearchIndex index, Screen currentScreen,
                                         OverlayEditorScreen existingEditor,
                                         Map<UiSearchIndex.Entry, CommanderMeta> metaOut) {
        OverlayEditorScreen sourceEditor = existingEditor != null ? existingEditor : new OverlayEditorScreen(currentScreen);
        List<OverlayListPanel.Entry> entries = sourceEditor.buildOverlayListEntries();
        Minecraft client = Minecraft.getInstance();
        Font font = client != null ? client.font : null;

        for (OverlayListPanel.Entry entry : entries) {
            if (entry.displayName() == null || entry.displayName().isBlank()) {
                continue;
            }
            DraggableOverlay overlay = entry.overlay();
            String key = overlay != null ? OverlayEditorScreen.overlayKey(overlay) : null;
            List<String> detailLabels = entry.hasDetails() && overlay != null
                    ? collectDetailLabels(overlay, font)
                    : List.of();
            Runnable open = existingEditor != null
                    ? (entry.hasDetails()
                            ? () -> existingEditor.openDetailPanelForEntry(entry)
                            : existingEditor::openOverlayList)
                    : () -> OverlayEditorScreen.openFor(currentScreen, key);
            UiSearchIndex.Entry widgetEntry = index.add(
                    entry.displayName(), PATH_F6, "", UiSearchIndex.SourceType.F6_WIDGET, open);
            if (metaOut != null) {
                BooleanSupplier getter = () -> entry.kitFilterGroup()
                        ? CCLiveUtilitiesConfig.HANDLER.instance().kitFilterButtonsEnabled
                        : (overlay != null && overlay.isConfigEnabled());
                metaOut.put(widgetEntry, new CommanderMeta(
                        getter,
                        () -> true,
                        () -> sourceEditor.toggleOverlayEntry(entry),
                        false));
            }
            if (!detailLabels.isEmpty()) {
                String detailPath = PATH_F6 + " > " + entry.displayName();
                for (String detailLabel : detailLabels) {
                    if (detailLabel != null && !detailLabel.isBlank()) {
                        index.add(detailLabel, detailPath, "", UiSearchIndex.SourceType.F6_WIDGET, open);
                    }
                }
            }
        }
    }

    private static void addLiveNpcAlertSources(UiSearchIndex index, Screen currentScreen) {
        List<NpcAlertsSettingsScreen.DetailRow> rows = NpcAlertsSettingsScreen.detailRows();
        List<NpcAlertSpec> specs = new ArrayList<>(rows.size());
        for (NpcAlertsSettingsScreen.DetailRow row : rows) {
            specs.add(new NpcAlertSpec(row.displayName(), row.configKey(), () -> {
                Minecraft client = Minecraft.getInstance();
                if (client == null) {
                    return;
                }
                NpcAlertsSettingsScreen settingsScreen = new NpcAlertsSettingsScreen(currentScreen);
                settingsScreen.init(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
                client.gui.setScreen(new NpcAlertsDetailScreen(settingsScreen, row.displayName(), row.configKey()));
            }));
        }
        addNpcAlertEntries(index, specs);
    }

    private static void addLiveKeybindSources(UiSearchIndex index, Screen currentScreen) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null || client.options.keyMappings == null) {
            return;
        }
        List<KeybindSpec> specs = new ArrayList<>();
        for (KeyMapping mapping : client.options.keyMappings) {
            if (mapping == null || mapping.getCategory() == null || mapping.getCategory().id() == null) {
                continue;
            }
            if (!CCLiveUtilities.MOD_ID.equals(mapping.getCategory().id().getNamespace())) {
                continue;
            }
            String title = Component.translatable(mapping.getName()).getString();
            String keyLabel = mapping.getTranslatedKeyMessage().getString();
            String groupId = UiConfigScreen.keybindGroupId(mapping.getCategory());
            specs.add(new KeybindSpec(title, keyLabel, () -> openConfigGroup(currentScreen, UiConfigScreen.KEYBINDS_CATEGORY_ID, groupId)));
        }
        addKeybindEntries(index, specs);
    }

    private static void openConfigGroup(Screen parent, String categoryId, String groupId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (parent instanceof UiConfigScreen existingConfig) {
            existingConfig.selectGroup(categoryId, groupId);
            mc.gui.setScreen(existingConfig);
            return;
        }
        Screen config = CCLiveUtilitiesConfig.createConfigScreen(parent);
        if (config instanceof UiConfigScreen uiConfig) {
            uiConfig.selectGroup(categoryId, groupId);
        }
        mc.gui.setScreen(config);
    }

    private static void addLiveMenuSources(UiSearchIndex index, Screen currentScreen,
                                           Set<UiSearchIndex.Entry> dropsParentOut, boolean inEditor) {
        boolean kitsAllowed = CCLiveUtilitiesConfig.isModRuntimeEnabled();
        List<MenuSpec> menus = List.of(
                new MenuSpec("Event-Sounds", "eventsound sound ereignis", true, true, () -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new EventSoundListScreen(currentScreen));
                    }
                }),
                new MenuSpec("NPC Alerts", "npc alerts alarme benachrichtigungen", true, true, () -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new NpcAlertsSettingsScreen(currentScreen));
                    }
                }),
                new MenuSpec("Ignorierliste", "ignore ignorieren spieler chat", true, false, () -> {
                    if (inEditor) {
                        OverlayEditorUtility.closeOverlayEditor();
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new ChatIgnoreScreen());
                    }
                }),
                new MenuSpec("Chatregeln", "chat rules regeln", true, false, () -> {
                    if (inEditor) {
                        OverlayEditorUtility.closeOverlayEditor();
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new ChatRulesScreen());
                    }
                }),
                new MenuSpec("MK-Übersicht", "mk machtkristalle uebersicht", true, false, () -> {
                    if (inEditor) {
                        OverlayEditorUtility.closeOverlayEditor();
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new MkOverviewScreen());
                    }
                }),
                new MenuSpec("Kits", "kits uebersicht kitfilter", kitsAllowed, true, () -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new KitViewScreen());
                    }
                }),
                new MenuSpec("CC-Statistiken", "stats statistiken crafting kills coins fetzen schmied",
                        net.felix.utilities.Overall.stats.CcStatisticsScreen.isEnabled(), true, () -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new net.felix.utilities.Overall.stats.CcStatisticsScreen(currentScreen));
                    }
                }),
                new MenuSpec("HUD-Editor (F6)", "hud editor overlay f6", !inEditor, true, () -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new OverlayEditorScreen(currentScreen));
                        OverlayEditorUtility.setOverlayEditorOpen(true);
                    }
                })
        );
        addMenuEntries(index, menus, dropsParentOut);
    }

    private static void addLiveConfigOptionSources(UiSearchIndex index, Screen parentForOpen,
                                                   Map<UiSearchIndex.Entry, CommanderMeta> metaOut) {
        if (parentForOpen instanceof UiConfigScreen existingConfig && metaOut != null) {
            existingConfig.copyConfigOptionsTo(index, existingConfig, metaOut);
            return;
        }
        Screen created = CCLiveUtilitiesConfig.createConfigScreen(parentForOpen);
        if (created instanceof UiConfigScreen configScreen) {
            configScreen.copyConfigOptionsTo(index, parentForOpen, metaOut);
        }
    }

    private static void addLiveCommandSources(UiSearchIndex index, Map<UiSearchIndex.Entry, CommanderMeta> metaOut) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null) {
            return;
        }
        CommandDispatcher<FabricClientCommandSource> dispatcher = ClientCommands.getActiveDispatcher();
        if (dispatcher == null) {
            return;
        }
        if (!(client.player.connection.getSuggestionsProvider() instanceof FabricClientCommandSource source)) {
            return;
        }
        List<String> commands = collectNoArgCommands(
                dispatcher, source, MOD_COMMAND_ROOTS, UiSearchSources::isExcludedCommanderCommand);
        for (String command : commands) {
            UiSearchIndex.Entry entry = index.add(
                    "/" + command,
                    PATH_COMMANDS,
                    command,
                    UiSearchIndex.SourceType.COMMAND,
                    () -> executeClientCommand(command)
            );
            if (metaOut != null) {
                metaOut.put(entry, new CommanderMeta(null, null, null, true));
            }
        }
    }

    private static void executeClientCommand(String command) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null) {
            return;
        }
        CommandDispatcher<FabricClientCommandSource> dispatcher = ClientCommands.getActiveDispatcher();
        if (dispatcher == null) {
            return;
        }
        if (!(client.player.connection.getSuggestionsProvider() instanceof FabricClientCommandSource source)) {
            return;
        }
        try {
            dispatcher.execute(command, source);
        } catch (CommandSyntaxException e) {
            source.sendError(Component.literal(e.getMessage()));
        } catch (Exception e) {
            LOGGER.error("Failed to run client command '/{}'", command, e);
        }
    }

    private static List<String> collectDetailLabels(DraggableOverlay overlay, Font font) {
        List<String> labels = new ArrayList<>();
        DetailSettingsPanel panel = createDetailPanel(overlay, font);
        if (panel == null || font == null) {
            return labels;
        }
        labels.addAll(panel.searchLabels(font));
        if (panel instanceof ClipboardSettingsPanel) {
            labels.add("Maximale Zeilen");
        }
        return labels;
    }

    private static DetailSettingsPanel createDetailPanel(DraggableOverlay overlay, Font font) {
        if (overlay instanceof MaterialTrackerDraggableOverlay) {
            return TrackerSettingsPanel.material(null, () -> {});
        }
        if (overlay instanceof KillsUtilityDraggableOverlay) {
            return TrackerSettingsPanel.kills(null, () -> {});
        }
        if (overlay instanceof ClipboardDraggableOverlay) {
            return font != null ? new ClipboardSettingsPanel(() -> {}) : null;
        }
        if (TrackerDetailSettings.supports(overlay)) {
            return TrackerSettingsPanel.forOverlay(overlay, null, () -> {});
        }
        return null;
    }
}
