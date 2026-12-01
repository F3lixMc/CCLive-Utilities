package net.felix.utilities.Overall.ui;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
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
import net.felix.utilities.DragOverlay.keybind.DetailKeybindActions;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindBindings;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCatalog;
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
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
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

    private static volatile Field detailWidgetsField;
    private static volatile boolean detailWidgetsFieldResolved;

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
     * Adds F6 widgets, NPC alerts, keybinds, and menus to the main config screen's search index.
     * Each source runs in its own try/catch so a single failure never breaks the screen.
     */
    public static void addConfigPageSources(UiSearchIndex index, Screen currentScreen,
                                            Set<UiSearchIndex.Entry> dropsParentOut) {
        runSource("F6-Widgets", () -> addLiveF6Sources(index, currentScreen, null));
        runSource("NPC-Alerts", () -> addLiveNpcAlertSources(index, currentScreen));
        runSource("Tastenbelegungen", () -> addLiveKeybindSources(index, currentScreen));
        runSource("Menüs", () -> addLiveMenuSources(index, currentScreen, dropsParentOut, false));
    }

    /**
     * Adds detail settings, NPC alerts, keybinds, menus, and config options to the F6 overlay
     * list's search index. Each source runs in its own try/catch.
     */
    public static void addOverlayListSources(UiSearchIndex index, OverlayEditorScreen editor) {
        runSource("F6-Detailoptionen", () -> addLiveF6Sources(index, editor, editor));
        runSource("NPC-Alerts", () -> addLiveNpcAlertSources(index, editor));
        runSource("Tastenbelegungen", () -> addLiveKeybindSources(index, editor));
        runSource("Menüs", () -> addLiveMenuSources(index, editor, null, true));
        runSource("Konfiguration", () -> addLiveConfigOptionSources(index, editor));
    }

    private static void runSource(String name, Runnable task) {
        try {
            task.run();
        } catch (Exception e) {
            LOGGER.error("Failed to build search source '{}'", name, e);
        }
    }

    private static void addLiveF6Sources(UiSearchIndex index, Screen currentScreen, OverlayEditorScreen existingEditor) {
        OverlayEditorScreen sourceEditor = existingEditor != null ? existingEditor : new OverlayEditorScreen(currentScreen);
        List<OverlayListPanel.Entry> entries = sourceEditor.buildOverlayListEntries();
        Minecraft client = Minecraft.getInstance();
        Font font = client != null ? client.font : null;

        List<F6WidgetSpec> specs = new ArrayList<>(entries.size());
        for (OverlayListPanel.Entry entry : entries) {
            DraggableOverlay overlay = entry.overlay();
            String key = overlay != null ? OverlayEditorScreen.overlayKey(overlay) : null;
            List<String> detailLabels = entry.hasDetails() && overlay != null
                    ? collectDetailLabels(overlay, font)
                    : List.of();
            Runnable open = existingEditor != null
                    ? () -> existingEditor.openDetailPanelForEntry(entry)
                    : () -> OverlayEditorScreen.openFor(currentScreen, key);
            specs.add(new F6WidgetSpec(entry.displayName(), key, detailLabels, open));
        }
        addF6WidgetEntries(index, specs);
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
            specs.add(new KeybindSpec(title, keyLabel, () -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null) {
                    mc.gui.setScreen(new KeyBindsScreen(currentScreen, mc.options));
                }
            }));
        }
        addKeybindEntries(index, specs);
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
                        OverlayEditorUtility.setOverlayEditorOpen(false);
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new ChatIgnoreScreen());
                    }
                }),
                new MenuSpec("Chatregeln", "chat rules regeln", true, false, () -> {
                    if (inEditor) {
                        OverlayEditorUtility.setOverlayEditorOpen(false);
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new ChatRulesScreen());
                    }
                }),
                new MenuSpec("MK-Übersicht", "mk machtkristalle uebersicht", true, false, () -> {
                    if (inEditor) {
                        OverlayEditorUtility.setOverlayEditorOpen(false);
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
                new MenuSpec("HUD-Editor (F6)", "hud editor overlay f6", true, true, () -> {
                    if (inEditor) {
                        return;
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) {
                        mc.gui.setScreen(new OverlayEditorScreen(currentScreen));
                        OverlayEditorUtility.setOverlayEditorOpen(true);
                    }
                })
        );
        addMenuEntries(index, menus, dropsParentOut);
    }

    private static void addLiveConfigOptionSources(UiSearchIndex index, Screen editorParent) {
        Screen created = CCLiveUtilitiesConfig.createConfigScreen(editorParent);
        if (created instanceof UiConfigScreen configScreen) {
            configScreen.copyConfigOptionsTo(index, editorParent);
        }
    }

    private static List<String> collectDetailLabels(DraggableOverlay overlay, Font font) {
        List<String> labels = new ArrayList<>();
        DetailSettingsPanel panel = createDetailPanel(overlay, font);
        Field widgetsField = resolveDetailWidgetsField();
        if (panel != null && widgetsField != null) {
            try {
                panel.rebuild(font);
                @SuppressWarnings("unchecked")
                List<AbstractWidget> widgets = (List<AbstractWidget>) widgetsField.get(panel);
                if (widgets != null) {
                    for (AbstractWidget widget : widgets) {
                        String text = widget.getMessage().getString();
                        if (text != null && !text.isBlank()) {
                            labels.add(text);
                        }
                    }
                }
                if (panel instanceof ClipboardSettingsPanel) {
                    labels.add("Maximale Zeilen");
                }
                return labels;
            } catch (Exception e) {
                LOGGER.warn("Failed to inspect detail panel widgets for '{}'", overlay.getOverlayName(), e);
                labels.clear();
            }
        }
        // Fallback without Font or reflection for TrackerDetailSettings + keybinds.
        DetailKeybindCatalog.Panel keybindPanel = DetailKeybindBindings.panelFor(overlay);
        for (KeyMapping mapping : DetailKeybindBindings.mappings(keybindPanel)) {
            labels.add(DetailKeybindActions.rowLabel(mapping));
        }
        if (overlay instanceof ClipboardDraggableOverlay) {
            labels.add("Maximale Zeilen");
        }
        if (TrackerDetailSettings.supports(overlay)) {
            for (TrackerDetailSettings.Button button : TrackerDetailSettings.buttons(overlay, null)) {
                if (button.label() != null && !button.label().isBlank()) {
                    labels.add(button.label());
                }
            }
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

    private static Field resolveDetailWidgetsField() {
        if (detailWidgetsFieldResolved) {
            return detailWidgetsField;
        }
        try {
            Field field = DetailSettingsPanel.class.getDeclaredField("widgets");
            field.setAccessible(true);
            detailWidgetsField = field;
        } catch (ReflectiveOperationException e) {
            LOGGER.warn("Could not access DetailSettingsPanel.widgets", e);
        } finally {
            detailWidgetsFieldResolved = true;
        }
        return detailWidgetsField;
    }
}
