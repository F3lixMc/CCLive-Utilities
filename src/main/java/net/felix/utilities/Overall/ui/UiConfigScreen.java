package net.felix.utilities.Overall.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Controller;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.ListOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionEventListener;
import dev.isxander.yacl3.api.OptionFlag;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.PlaceholderCategory;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.utils.OptionUtils;
import dev.isxander.yacl3.gui.YACLScreen;
import dev.isxander.yacl3.gui.controllers.BooleanController;
import dev.isxander.yacl3.gui.controllers.ColorController;
import dev.isxander.yacl3.gui.controllers.TickBoxController;
import dev.isxander.yacl3.gui.controllers.cycling.ICyclingController;
import dev.isxander.yacl3.gui.controllers.dropdown.AbstractDropdownController;
import dev.isxander.yacl3.gui.controllers.slider.ISliderController;
import dev.isxander.yacl3.gui.controllers.string.number.NumberFieldController;
import java.awt.Color;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.felix.CCLiveUtilities;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindActions;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Modern config screen that renders a YetAnotherConfigLib model with sidebar navigation and search.
 */
public class UiConfigScreen extends Screen {

    private static final Logger LOGGER = LoggerFactory.getLogger("CCLive-Utilities");

    private static final int PANEL_PREFERRED_WIDTH = 600;
    private static final int PANEL_SINGLE_CATEGORY_WIDTH = 480;
    private static final int PANEL_PREFERRED_HEIGHT = 420;
    private static final int NARROW_BREAKPOINT = 420;
    private static final int MIN_SIDEBAR_WIDTH = 84;
    private static final int SIDEBAR_ROW_HEIGHT = 20;
    private static final int SEARCH_HEIGHT = 20;
    private static final int HEADER_HEIGHT = 20;
    private static final int BREADCRUMB_HEIGHT = 18;
    private static final int RESET_SIZE = 14;
    private static final int TOGGLE_WIDTH = 28;
    private static final int DOT_SIZE = 4;
    public static final String KEYBINDS_CATEGORY_ID = "keybinds:Tastenbelegung";
    private static final String KEYBINDS_HINT = "Änderungen werden sofort gespeichert (unabhängig von Speichern/Abbrechen).";

    private static final Map<String, SessionState> SESSION_STATES = new HashMap<>();

    /** Pure keybind input for unit-testable category grouping. */
    public record KeybindRecord(String id, String categoryId, String categoryName, String displayName) {
    }

    /** Pure grouped keybind output produced by {@link #groupKeybinds(List)}. */
    public record KeybindGroupRecord(String categoryId, String categoryName, List<KeybindRecord> entries) {
    }

    /** Pure sidebar category input for unit-testable flattening. */
    public record SidebarGroup(String id, String name) {
    }

    /** Pure sidebar group input for unit-testable flattening. */
    public record SidebarCategory(String id, String name, List<SidebarGroup> groups) {
    }

    /** Flattened sidebar row produced by {@link #flattenSidebar(List, Set)}. */
    public record SidebarItem(boolean isGroup, String categoryId, String groupId,
                              String label, boolean expandable, boolean expanded) {
    }

    private static final class SessionState {
        String selectedCategoryId;
        String selectedGroupId;
        final Set<String> expandedCategoryIds = new HashSet<>();
    }

    private record CategoryModel(String id, String name, String tooltip, ConfigCategory category,
                                 List<GroupModel> groups, boolean isPlaceholder,
                                 PlaceholderCategory placeholder) {
    }

    private record GroupModel(String id, String name, String description, boolean root,
                              List<OptionRow> rows, List<KeybindRow> keybindRows) {
    }

    private sealed interface ContentEntry permits GroupHeaderEntry, BreadcrumbEntry, HintContentEntry,
            OptionContentEntry, KeybindContentEntry, ActionContentEntry {
        int y();
        int height();
    }

    private record GroupHeaderEntry(String title, String description, int y, int height) implements ContentEntry {
    }

    private record BreadcrumbEntry(String breadcrumb, int y, int height) implements ContentEntry {
    }

    private record HintContentEntry(String text, int y, int height) implements ContentEntry {
    }

    private record OptionContentEntry(OptionRow row, int y, int height) implements ContentEntry {
    }

    private record KeybindContentEntry(KeybindRow row, int y, int height) implements ContentEntry {
    }

    private record ActionContentEntry(UiSearchIndex.Entry entry, int y, int height) implements ContentEntry {
    }

    private static final class KeybindRow {
        final String groupId;
        final String breadcrumb;
        final String displayName;
        final KeyMapping mapping;
        final UiButton button;
        UiSearchIndex.Entry searchEntry;

        KeybindRow(String groupId, String breadcrumb, String displayName, KeyMapping mapping, UiButton button) {
            this.groupId = groupId;
            this.breadcrumb = breadcrumb;
            this.displayName = displayName;
            this.mapping = mapping;
            this.button = button;
        }
    }

    private record OptionRow(
            String categoryId,
            String groupId,
            String breadcrumb,
            Option<?> option,
            AbstractWidget widget,
            Runnable syncFromOption,
            boolean resettable,
            boolean classicFallback,
            boolean isToggle
    ) {
    }

    private final YetAnotherConfigLib library;
    private final Screen parent;
    private final SessionState session;
    private final UiSearchIndex searchIndex = new UiSearchIndex();
    private final Map<UiSearchIndex.Entry, OptionRow> entryToRow = new IdentityHashMap<>();
    private final Map<UiSearchIndex.Entry, KeybindRow> entryToKeybindRow = new IdentityHashMap<>();
    private final Set<UiSearchIndex.Entry> dropsParentEntries = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<CategoryModel> categories = new ArrayList<>();
    private final List<OptionRow> allRows = new ArrayList<>();
    private final List<KeybindRow> allKeybindRows = new ArrayList<>();
    private final List<SidebarCategory> sidebarCategories = new ArrayList<>();
    private final List<ContentEntry> visibleContent = new ArrayList<>();
    private final List<AbstractWidget> contentWidgets = new ArrayList<>();

    private final UiScrollArea sidebarScroll = new UiScrollArea();
    private final UiScrollArea contentScroll = new UiScrollArea();

    private UiSearchField searchField;
    private UiButton cancelButton;
    private UiButton saveButton;
    private String searchQuery = "";
    private boolean extraSourcesLoaded;
    private boolean pendingSync;

    private UiDropdown openDropdown;
    private UiColorField openColorField;

    private boolean confirmDialogOpen;
    private Runnable pendingNavigationAction;
    /** Options the user had edited when a search result opened another screen; null when none did. */
    private Set<Option<?>> editedBeforeLeaving;
    private UiButton confirmSaveButton;
    private UiButton confirmDiscardButton;
    private UiButton confirmBackButton;

    public UiConfigScreen(YetAnotherConfigLib library, Screen parent) {
        super(library != null && library.title() != null ? library.title() : Component.literal("Einstellungen"));
        this.library = Objects.requireNonNull(library, "library");
        this.parent = parent;
        String sessionKey = this.title.getString();
        this.session = SESSION_STATES.computeIfAbsent(sessionKey, k -> new SessionState());
        buildModel();
        ensureValidSelection();
    }

    /**
     * Creates a {@link UiConfigScreen}, logging and falling back to YACL's generated screen on error.
     */
    public static Screen createOrFallback(YetAnotherConfigLib library, Screen parent) {
        try {
            return new UiConfigScreen(library, parent);
        } catch (Exception e) {
            LOGGER.error("Failed to build UiConfigScreen, falling back to YACL generateScreen", e);
            return library.generateScreen(parent);
        }
    }

    /** Flattens categories and expanded groups into visible sidebar items. */
    public static List<SidebarItem> flattenSidebar(List<SidebarCategory> categories, Set<String> expandedCategoryIds) {
        if (categories == null || categories.isEmpty()) {
            return List.of();
        }
        List<SidebarItem> out = new ArrayList<>();
        for (SidebarCategory category : categories) {
            List<SidebarGroup> groups = category.groups() == null ? List.of() : category.groups();
            boolean expandable = !groups.isEmpty();
            boolean expanded = expandable && expandedCategoryIds != null && expandedCategoryIds.contains(category.id());
            out.add(new SidebarItem(false, category.id(), null, category.name(), expandable, expanded));
            if (expanded) {
                for (SidebarGroup group : groups) {
                    out.add(new SidebarItem(true, category.id(), group.id(), group.name(), false, false));
                }
            }
        }
        return out;
    }

    private void buildModel() {
        List<ConfigCategory> rawCategories = library.categories();
        for (int catIdx = 0; catIdx < rawCategories.size(); catIdx++) {
            ConfigCategory category = rawCategories.get(catIdx);
            String catName = textOf(category.name(), "Kategorie " + (catIdx + 1));
            String catId = catIdx + ":" + catName;
            String catTooltip = textOf(category.tooltip(), "");

            if (category instanceof PlaceholderCategory placeholder) {
                CategoryModel catModel = new CategoryModel(catId, catName, catTooltip, category, List.of(), true, placeholder);
                categories.add(catModel);
                sidebarCategories.add(new SidebarCategory(catId, catName, List.of()));
                continue;
            }

            List<GroupModel> groupModels = new ArrayList<>();
            List<SidebarGroup> sidebarGroups = new ArrayList<>();
            List<OptionGroup> rawGroups = category.groups();

            for (int grpIdx = 0; grpIdx < rawGroups.size(); grpIdx++) {
                OptionGroup group = rawGroups.get(grpIdx);
                String grpName = textOf(group.name(), "");
                String grpId = catId + "/" + grpIdx + ":" + grpName;
                String grpDesc = group.description() != null ? textOf(group.description().text(), "") : "";
                boolean root = group.isRoot() || grpName.isBlank();
                String breadcrumb = root ? catName : catName + " > " + grpName;

                List<OptionRow> groupRows = new ArrayList<>();
                if (group instanceof ListOption<?> listOption) {
                    OptionRow row = createOptionRow(catId, grpId, breadcrumb, listOption, catTooltip, grpDesc);
                    groupRows.add(row);
                    allRows.add(row);
                } else {
                    for (Option<?> option : group.options()) {
                        OptionRow row = createOptionRow(catId, grpId, breadcrumb, option, catTooltip, grpDesc);
                        groupRows.add(row);
                        allRows.add(row);
                    }
                }
                groupModels.add(new GroupModel(grpId, grpName, grpDesc, root, groupRows, List.of()));
                if (!root) {
                    sidebarGroups.add(new SidebarGroup(grpId, grpName));
                }
            }

            categories.add(new CategoryModel(catId, catName, catTooltip, category, groupModels, false, null));
            sidebarCategories.add(new SidebarCategory(catId, catName, sidebarGroups));
        }

        buildKeybindCategory();
    }

    /** Returns the sidebar group ID for a mod key mapping category. */
    public static String keybindGroupId(KeyMapping.Category category) {
        if (category == null || category.id() == null) {
            return "keybinds/unknown";
        }
        return "keybinds/" + category.id();
    }

    /** Groups plain keybind records by category ID while preserving encounter order. */
    public static List<KeybindGroupRecord> groupKeybinds(List<KeybindRecord> records) {
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        Map<String, List<KeybindRecord>> grouped = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (KeybindRecord record : records) {
            if (record == null || record.id() == null || record.id().isBlank()
                    || record.categoryId() == null || record.categoryId().isBlank()) {
                continue;
            }
            String catName = record.categoryName() == null || record.categoryName().isBlank()
                    ? record.categoryId()
                    : record.categoryName();
            names.putIfAbsent(record.categoryId(), catName);
            grouped.computeIfAbsent(record.categoryId(), k -> new ArrayList<>()).add(record);
        }
        List<KeybindGroupRecord> out = new ArrayList<>(grouped.size());
        for (Map.Entry<String, List<KeybindRecord>> entry : grouped.entrySet()) {
            out.add(new KeybindGroupRecord(entry.getKey(), names.get(entry.getKey()),
                    Collections.unmodifiableList(entry.getValue())));
        }
        return Collections.unmodifiableList(out);
    }

    private void buildKeybindCategory() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null || client.options.keyMappings == null) {
            return;
        }
        List<KeybindRecord> records = new ArrayList<>();
        Map<String, KeyMapping> byId = new HashMap<>();
        int idx = 0;
        for (KeyMapping mapping : client.options.keyMappings) {
            if (mapping == null || mapping.getCategory() == null || mapping.getCategory().id() == null) {
                continue;
            }
            if (!CCLiveUtilities.MOD_ID.equals(mapping.getCategory().id().getNamespace())) {
                continue;
            }
            String groupId = keybindGroupId(mapping.getCategory());
            String groupName = textOf(mapping.getCategory().label(), mapping.getCategory().id().getPath());
            String displayName = Component.translatable(mapping.getName()).getString();
            String id = (idx++) + ":" + mapping.getName();
            records.add(new KeybindRecord(id, groupId, groupName, displayName));
            byId.put(id, mapping);
        }
        List<KeybindGroupRecord> grouped = groupKeybinds(records);
        if (grouped.isEmpty()) {
            return;
        }

        List<GroupModel> groupModels = new ArrayList<>(grouped.size());
        List<SidebarGroup> sidebarGroups = new ArrayList<>(grouped.size());
        for (KeybindGroupRecord group : grouped) {
            String grpId = group.categoryId();
            String grpName = group.categoryName();
            String breadcrumb = "Tastenbelegung > " + grpName;
            List<KeybindRow> kbRows = new ArrayList<>(group.entries().size());
            for (KeybindRecord rec : group.entries()) {
                KeyMapping mapping = byId.get(rec.id());
                if (mapping == null) {
                    continue;
                }
                UiButton button = new UiButton(0, 0, 120, UiTheme.BUTTON_HEIGHT,
                        Component.literal(DetailKeybindActions.buttonLabel(mapping)),
                        UiButton.Variant.NORMAL,
                        () -> {
                            if (searchField != null) {
                                searchField.setFocused(false);
                            }
                            DetailKeybindActions.begin(mapping);
                        });
                KeybindRow kbRow = new KeybindRow(grpId, breadcrumb, rec.displayName(), mapping, button);
                String keyLabel = mapping.getTranslatedKeyMessage().getString();
                UiSearchIndex.Entry indexEntry = searchIndex.add(
                        rec.displayName(),
                        breadcrumb,
                        (grpName + " " + keyLabel).trim(),
                        UiSearchIndex.SourceType.KEYBIND,
                        () -> navigateTo(KEYBINDS_CATEGORY_ID, grpId)
                );
                kbRow.searchEntry = indexEntry;
                entryToKeybindRow.put(indexEntry, kbRow);
                kbRows.add(kbRow);
                allKeybindRows.add(kbRow);
            }
            groupModels.add(new GroupModel(grpId, grpName, "", false, List.of(), kbRows));
            sidebarGroups.add(new SidebarGroup(grpId, grpName));
        }

        categories.add(new CategoryModel(
                KEYBINDS_CATEGORY_ID,
                "Tastenbelegung",
                "Tastenbelegungen für diese Mod",
                null,
                groupModels,
                false,
                null
        ));
        sidebarCategories.add(new SidebarCategory(KEYBINDS_CATEGORY_ID, "Tastenbelegung", sidebarGroups));
    }

    private OptionRow createOptionRow(String catId, String grpId, String breadcrumb,
                                      Option<?> option, String catTooltip, String grpDesc) {
        OptionRow row = buildControlForOption(catId, grpId, breadcrumb, option);
        if (!(option instanceof ButtonOption)) {
            WeakReference<UiConfigScreen> selfRef = new WeakReference<>(this);
            option.addEventListener((opt, event) -> {
                UiConfigScreen screen = selfRef.get();
                if (screen != null && event != OptionEventListener.Event.INITIAL) {
                    screen.pendingSync = true;
                }
            });
        }
        String name = textOf(option.name(), "");
        if (option instanceof LabelOption labelOption) {
            name = textOf(labelOption.label(), name);
        }
        String desc = option.description() != null ? textOf(option.description().text(), "") : "";
        String keywords = (desc + " " + grpDesc + " " + catTooltip).trim();
        UiSearchIndex.Entry indexEntry = searchIndex.add(
                name,
                breadcrumb,
                keywords,
                UiSearchIndex.SourceType.CONFIG_OPTION,
                () -> navigateTo(catId, grpId)
        );
        entryToRow.put(indexEntry, row);
        return row;
    }

    @SuppressWarnings("unchecked")
    private OptionRow buildControlForOption(String catId, String grpId, String breadcrumb, Option<?> option) {
        if (option instanceof ButtonOption buttonOption) {
            Component label = buttonOption.controller() != null
                    ? buttonOption.controller().formatValue()
                    : Component.literal("Ausführen");
            UiButton button = new UiButton(0, 0, 100, UiTheme.BUTTON_HEIGHT, label, UiButton.Variant.NORMAL,
                    () -> runButtonOptionAction(buttonOption));
            return new OptionRow(catId, grpId, breadcrumb, option, button, () -> {}, false, false, false);
        }

        if (option instanceof LabelOption) {
            return new OptionRow(catId, grpId, breadcrumb, option, null, () -> {}, false, false, false);
        }

        if (option instanceof ListOption<?>) {
            UiButton fallbackBtn = classicMenuButton();
            return new OptionRow(catId, grpId, breadcrumb, option, fallbackBtn, () -> {}, false, true, false);
        }

        Controller<?> controller = option.controller();

        if (controller instanceof TickBoxController || controller instanceof BooleanController) {
            Option<Boolean> boolOpt = (Option<Boolean>) option;
            UiToggle toggle = new UiToggle(0, 0, TOGGLE_WIDTH, UiTheme.ROW, Component.empty(),
                    Boolean.TRUE.equals(boolOpt.pendingValue()), val -> {
                boolOpt.requestSet(val);
                pendingSync = true;
            });
            return new OptionRow(catId, grpId, breadcrumb, option, toggle,
                    () -> toggle.setValue(Boolean.TRUE.equals(boolOpt.pendingValue()), false),
                    true, false, true);
        }

        if (controller instanceof ICyclingController<?> cycling) {
            UiDropdown dropdown = new UiDropdown(
                    0, 0, 120, UiTheme.BUTTON_HEIGHT,
                    () -> collectCyclingLabels(cycling),
                    cycling.getPendingValue(),
                    textOf(cycling.formatValue(), ""),
                    idx -> {
                        closePopups();
                        cycling.setPendingValue(idx);
                        pendingSync = true;
                    }
            );
            return new OptionRow(catId, grpId, breadcrumb, option, dropdown,
                    () -> dropdown.setSelection(cycling.getPendingValue(), textOf(cycling.formatValue(), "")),
                    true, false, false);
        }

        if (controller instanceof AbstractDropdownController<?> dropdownCtrl) {
            UiDropdown dropdown = new UiDropdown(
                    0, 0, 120, UiTheme.BUTTON_HEIGHT,
                    dropdownCtrl::getAllowedValues,
                    indexOfValue(dropdownCtrl.getAllowedValues(), dropdownCtrl.getString()),
                    dropdownCtrl.getString(),
                    idx -> {
                        closePopups();
                        List<String> values = dropdownCtrl.getAllowedValues();
                        if (idx >= 0 && idx < values.size()) {
                            dropdownCtrl.setFromString(values.get(idx));
                            pendingSync = true;
                        }
                    }
            );
            return new OptionRow(catId, grpId, breadcrumb, option, dropdown,
                    () -> dropdown.setSelection(
                            indexOfValue(dropdownCtrl.getAllowedValues(), dropdownCtrl.getString()),
                            dropdownCtrl.getString()),
                    true, false, false);
        }

        if (controller instanceof ISliderController<?> slider && !(controller instanceof NumberFieldController<?>)) {
            UiSlider uiSlider = new UiSlider(
                    0, 0, 120, UiTheme.BUTTON_HEIGHT,
                    slider.min(), slider.max(), slider.interval(), slider.pendingValue(),
                    v -> textOf(slider.formatValue(), UiSlider.formatPlainNumber(v, slider.min(), slider.interval())),
                    val -> {
                        slider.setPendingValue(val);
                        pendingSync = true;
                    }
            );
            return new OptionRow(catId, grpId, breadcrumb, option, uiSlider,
                    () -> {
                        if (!uiSlider.isEditing()) {
                            uiSlider.setValue(slider.pendingValue(), false);
                        }
                    },
                    true, false, false);
        }

        if (controller instanceof ColorController colorCtrl) {
            Option<Color> colorOpt = (Option<Color>) option;
            UiColorField colorField = new UiColorField(
                    0, 0, 120, UiTheme.BUTTON_HEIGHT,
                    colorOpt.pendingValue(), colorCtrl.allowAlpha(),
                    c -> {
                        colorOpt.requestSet(c);
                        pendingSync = true;
                    }
            );
            return new OptionRow(catId, grpId, breadcrumb, option, colorField,
                    () -> colorField.setColor(colorOpt.pendingValue(), false),
                    true, false, false);
        }

        if (controller instanceof dev.isxander.yacl3.gui.controllers.string.IStringController<?>) {
            dev.isxander.yacl3.gui.controllers.string.IStringController<?> strCtrl =
                    (dev.isxander.yacl3.gui.controllers.string.IStringController<?>) controller;
            Font textFont = Minecraft.getInstance() != null ? Minecraft.getInstance().font : this.font;
            if (textFont == null) {
                UiButton fallbackBtn = classicMenuButton();
                return new OptionRow(catId, grpId, breadcrumb, option, fallbackBtn, () -> {}, false, true, false);
            }
            UiTextField field = new UiTextField(textFont, 0, 0, 120, UiTheme.BUTTON_HEIGHT, Component.empty());
            final boolean[] programmatic = {false};
            programmatic[0] = true;
            field.setValue(strCtrl.getString());
            programmatic[0] = false;
            field.setValidator(strCtrl::isInputValid);
            field.setResponder(val -> {
                if (programmatic[0]) {
                    return;
                }
                if (strCtrl.isInputValid(val)) {
                    strCtrl.setFromString(val);
                    pendingSync = true;
                }
            });
            return new OptionRow(catId, grpId, breadcrumb, option, field,
                    () -> {
                        String current = strCtrl.getString();
                        if (!field.isFocused() && !Objects.equals(field.getValue(), current)) {
                            programmatic[0] = true;
                            field.setValue(current);
                            programmatic[0] = false;
                        }
                    },
                    true, false, false);
        }

        // Unknown or custom controller without a kit widget: open in classic YACL menu.
        UiButton fallbackBtn = classicMenuButton();
        return new OptionRow(catId, grpId, breadcrumb, option, fallbackBtn, () -> {}, false, true, false);
    }

    private UiButton classicMenuButton() {
        return new UiButton(0, 0, 120, UiTheme.BUTTON_HEIGHT,
                Component.literal("Im klassischen Menü öffnen"),
                UiButton.Variant.NORMAL,
                this::openClassicMenu);
    }

    private void openClassicMenu() {
        DetailKeybindActions.abort();
        closePopups();
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (client == null) {
            return;
        }
        Screen classic;
        try {
            classic = library.generateScreen(this);
        } catch (UnsupportedOperationException alreadyGenerated) {
            classic = new YACLScreen(library, this);
        }
        client.gui.setScreen(classic);
    }

    private void runButtonOptionAction(ButtonOption buttonOption) {
        if (buttonOption == null || buttonOption.action() == null) {
            return;
        }
        DetailKeybindActions.abort();
        closePopups();
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        YACLScreen bridge = new YACLScreen(library, this) {
            @Override
            protected void init() {
                // Child screens close back to this "parent"; redirect immediately to UiConfigScreen.
                Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
                if (mc != null) {
                    mc.gui.setScreen(UiConfigScreen.this);
                }
            }

            @Override
            public void finishOrSave() {
                UiConfigScreen.this.saveAndClose();
            }

            @Override
            public void cancelOrReset() {
                UiConfigScreen.this.cancelAndClose();
            }

            @Override
            public void onClose() {
                Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
                if (mc != null) {
                    mc.gui.setScreen(UiConfigScreen.this);
                }
            }
        };
        buttonOption.action().accept(bridge, buttonOption);
    }

    private static List<String> collectCyclingLabels(ICyclingController<?> cycling) {
        int len = cycling.getCycleLength();
        if (len <= 0) {
            return List.of();
        }
        int saved = cycling.getPendingValue();
        List<String> labels = new ArrayList<>(len);
        try {
            for (int i = 0; i < len; i++) {
                cycling.setPendingValue(i);
                labels.add(textOf(cycling.formatValue(), ""));
            }
        } finally {
            if (saved >= 0 && saved < len) {
                cycling.setPendingValue(saved);
            }
        }
        return labels;
    }

    private static int indexOfValue(List<String> values, String current) {
        if (values == null || current == null) {
            return -1;
        }
        return values.indexOf(current);
    }

    private void ensureValidSelection() {
        if (categories.isEmpty()) {
            session.selectedCategoryId = null;
            session.selectedGroupId = null;
            return;
        }
        CategoryModel selectedCat = findCategory(session.selectedCategoryId);
        if (selectedCat == null) {
            selectedCat = categories.get(0);
            session.selectedCategoryId = selectedCat.id();
            session.selectedGroupId = null;
        }
        if (session.selectedGroupId != null && findGroup(selectedCat, session.selectedGroupId) == null) {
            session.selectedGroupId = null;
        }
    }

    /** Selects the given category and optional group in this config screen. */
    public void selectGroup(String categoryId, String groupId) {
        CategoryModel cat = findCategory(categoryId);
        if (cat == null) {
            return;
        }
        DetailKeybindActions.abort();
        closePopups();
        session.selectedCategoryId = cat.id();
        GroupModel grp = findGroup(cat, groupId);
        if (grp != null && !grp.root()) {
            session.selectedGroupId = grp.id();
            session.expandedCategoryIds.add(cat.id());
        } else {
            session.selectedGroupId = null;
        }
        searchQuery = "";
        if (searchField != null) {
            searchField.setValue("");
        }
        contentScroll.setScrollOffset(0);
        if (this.font != null) {
            rebuildVisibleContent();
        }
    }

    void copyConfigOptionsTo(UiSearchIndex target, Screen parentForOpen) {
        copyConfigOptionsTo(target, parentForOpen, null);
    }

    @SuppressWarnings("unchecked")
    void copyConfigOptionsTo(UiSearchIndex target, Screen parentForOpen,
                             Map<UiSearchIndex.Entry, UiSearchSources.CommanderMeta> metaOut) {
        if (target == null) {
            return;
        }
        for (UiSearchIndex.Entry entry : searchIndex.entries()) {
            OptionRow row = entryToRow.get(entry);
            if (row == null) {
                continue;
            }
            String catId = row.categoryId();
            String grpId = row.groupId();
            UiSearchIndex.Entry added = target.add(
                    entry.title(), entry.path(), entry.keywords(), UiSearchIndex.SourceType.CONFIG_OPTION, () -> {
                        Minecraft client = Minecraft.getInstance();
                        if (client == null) {
                            return;
                        }
                        if (parentForOpen instanceof UiConfigScreen existingConfig) {
                            existingConfig.selectGroup(catId, grpId);
                            client.gui.setScreen(existingConfig);
                            return;
                        }
                        Screen config = net.felix.CCLiveUtilitiesConfig.createConfigScreen(parentForOpen);
                        if (config instanceof UiConfigScreen uiConfig) {
                            uiConfig.selectGroup(catId, grpId);
                        }
                        client.gui.setScreen(config);
                    });
            if (metaOut != null && row.isToggle() && row.option() != null) {
                Option<Boolean> boolOpt = (Option<Boolean>) row.option();
                metaOut.put(added, new UiSearchSources.CommanderMeta(
                        () -> Boolean.TRUE.equals(boolOpt.binding().getValue()),
                        boolOpt::available,
                        () -> {
                            boolean next = !Boolean.TRUE.equals(boolOpt.binding().getValue());
                            boolOpt.requestSet(next);
                            if (!boolOpt.applyValue()) {
                                boolOpt.binding().setValue(next);
                            }
                            if (library.saveFunction() != null) {
                                library.saveFunction().run();
                            } else {
                                net.felix.CCLiveUtilitiesConfig.HANDLER.save();
                            }
                            if (parentForOpen instanceof UiConfigScreen existingConfig) {
                                existingConfig.syncExternalOptionToggle(boolOpt);
                            }
                        },
                        false
                ));
            }
        }
    }

    /** Captures currently edited options before the Commander opens on top of this screen. */
    public void captureEditedBeforeLeavingIfUnset() {
        if (editedBeforeLeaving != null) {
            return;
        }
        editedBeforeLeaving = Collections.newSetFromMap(new IdentityHashMap<>());
        OptionUtils.forEachOptions(library, option -> {
            if (option.changed()) {
                editedBeforeLeaving.add(option);
            }
        });
    }

    /** Records currently edited options right before leaving for a child screen that returns here. */
    public void prepareForExternalNavigation() {
        DetailKeybindActions.abort();
        closePopups();
        setFocused(null);
        editedBeforeLeaving = Collections.newSetFromMap(new IdentityHashMap<>());
        OptionUtils.forEachOptions(library, option -> {
            if (option.changed()) {
                editedBeforeLeaving.add(option);
            }
        });
    }

    /** Shows the unsaved-changes confirmation dialog before running a navigation action. */
    public void requestExternalNavigation(Runnable action) {
        if (action == null) {
            return;
        }
        DetailKeybindActions.abort();
        closePopups();
        setFocused(null);
        pendingNavigationAction = action;
        confirmDialogOpen = true;
    }

    /** Syncs an option toggled from the Commander so returning to this screen preserves the new state. */
    void syncExternalOptionToggle(Option<?> toggled) {
        if (toggled == null) {
            return;
        }
        if (editedBeforeLeaving != null) {
            editedBeforeLeaving.remove(toggled);
        }
        toggled.forgetPendingValue();
        pendingSync = true;
    }

    private void navigateTo(String catId, String grpId) {
        DetailKeybindActions.abort();
        closePopups();
        session.selectedCategoryId = catId;
        session.selectedGroupId = grpId;
        if (grpId != null) {
            session.expandedCategoryIds.add(catId);
        }
        searchQuery = "";
        if (searchField != null) {
            searchField.setValue("");
        }
        contentScroll.setScrollOffset(0);
        rebuildVisibleContent();
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        refreshOptionsChangedElsewhere();

        if (searchField == null) {
            searchField = new UiSearchField(this.font, 0, 0, 100, SEARCH_HEIGHT, Component.literal("Suche"));
            searchField.setPlaceholder("Alle Einstellungen durchsuchen...");
            searchField.setValue(searchQuery);
            searchField.setResponder(value -> {
                String next = value == null ? "" : value;
                if (!next.equals(searchQuery)) {
                    DetailKeybindActions.abort();
                    searchQuery = next;
                    closePopups();
                    contentScroll.setScrollOffset(0);
                    rebuildVisibleContent();
                }
            });
        }
        addRenderableWidget(searchField);

        cancelButton = new UiButton(0, 0, 80, UiTheme.BUTTON_HEIGHT, Component.literal("Abbrechen"),
                UiButton.Variant.NORMAL, this::cancelAndClose);
        saveButton = new UiButton(0, 0, 80, UiTheme.BUTTON_HEIGHT, Component.literal("Speichern"),
                UiButton.Variant.PRIMARY, this::saveAndClose);
        addRenderableWidget(cancelButton);
        addRenderableWidget(saveButton);

        for (OptionRow row : allRows) {
            if (row.widget() != null) {
                addWidget(row.widget());
            }
        }
        for (KeybindRow kbRow : allKeybindRows) {
            addWidget(kbRow.button);
        }

        confirmSaveButton = new UiButton(0, 0, 76, UiTheme.BUTTON_HEIGHT, Component.literal("Speichern"),
                UiButton.Variant.PRIMARY, this::saveAndClose);
        confirmDiscardButton = new UiButton(0, 0, 76, UiTheme.BUTTON_HEIGHT, Component.literal("Verwerfen"),
                UiButton.Variant.DANGER, this::cancelAndClose);
        confirmBackButton = new UiButton(0, 0, 76, UiTheme.BUTTON_HEIGHT, Component.literal("Zurück"),
                UiButton.Variant.NORMAL, () -> {
                    confirmDialogOpen = false;
                    pendingNavigationAction = null;
                });

        layoutChrome();
        syncAllOptionStates();
        rebuildVisibleContent();
    }

    private void layoutChrome() {
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();
        int cx = px + UiTheme.PADDING;
        int cw = Math.max(1, pw - UiTheme.PADDING * 2);

        int searchY = py + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        searchField.setX(cx);
        searchField.setY(searchY);
        searchField.setWidth(cw);
        searchField.setHeight(SEARCH_HEIGHT);

        int bottomY = py + ph - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
        int btnW = Math.min(96, Math.max(64, (cw - UiTheme.GAP) / 2));
        saveButton.setX(px + pw - UiTheme.PADDING - btnW);
        saveButton.setY(bottomY);
        saveButton.setWidth(btnW);
        saveButton.setHeight(UiTheme.BUTTON_HEIGHT);

        cancelButton.setX(saveButton.getX() - UiTheme.GAP - btnW);
        cancelButton.setY(bottomY);
        cancelButton.setWidth(btnW);
        cancelButton.setHeight(UiTheme.BUTTON_HEIGHT);
    }

    private void rebuildVisibleContent() {
        visibleContent.clear();
        contentWidgets.clear();
        for (OptionRow row : allRows) {
            if (row.widget() != null) {
                row.widget().visible = false;
                row.widget().active = false;
            }
        }
        for (KeybindRow kbRow : allKeybindRows) {
            kbRow.button.visible = false;
            kbRow.button.active = false;
        }

        int y = 0;
        if (searchQuery != null && !searchQuery.isBlank()) {
            if (!extraSourcesLoaded && showSidebar()) {
                extraSourcesLoaded = true;
                UiSearchSources.addConfigPageSources(searchIndex, this, dropsParentEntries);
            }
            List<UiSearchIndex.SearchResult> results = searchIndex.search(searchQuery);
            Map<String, List<UiSearchIndex.Entry>> grouped = new LinkedHashMap<>();
            for (UiSearchIndex.SearchResult result : results) {
                grouped.computeIfAbsent(result.entry().path(), k -> new ArrayList<>()).add(result.entry());
            }
            for (Map.Entry<String, List<UiSearchIndex.Entry>> entry : grouped.entrySet()) {
                visibleContent.add(new BreadcrumbEntry(entry.getKey(), y, BREADCRUMB_HEIGHT));
                y += BREADCRUMB_HEIGHT;
                for (UiSearchIndex.Entry searchEntry : entry.getValue()) {
                    OptionRow row = entryToRow.get(searchEntry);
                    KeybindRow kbRow = row == null ? entryToKeybindRow.get(searchEntry) : null;
                    if (row != null) {
                        int h = rowHeight(row);
                        visibleContent.add(new OptionContentEntry(row, y, h));
                        if (row.widget() != null) {
                            contentWidgets.add(row.widget());
                        }
                        y += h;
                    } else if (kbRow != null) {
                        visibleContent.add(new KeybindContentEntry(kbRow, y, UiTheme.ROW));
                        contentWidgets.add(kbRow.button);
                        y += UiTheme.ROW;
                    } else {
                        visibleContent.add(new ActionContentEntry(searchEntry, y, UiTheme.ROW));
                        y += UiTheme.ROW;
                    }
                }
                y += UiTheme.GAP;
            }
        } else {
            CategoryModel cat = findCategory(session.selectedCategoryId);
            if (cat != null) {
                if (KEYBINDS_CATEGORY_ID.equals(cat.id())) {
                    int hintH = hintHeight(KEYBINDS_HINT);
                    visibleContent.add(new HintContentEntry(KEYBINDS_HINT, y, hintH));
                    y += hintH + UiTheme.GAP;
                }
                if (cat.isPlaceholder()) {
                    // PlaceholderCategory has no groups; offer classic menu button directly.
                    // Handled in render if empty.
                } else if (session.selectedGroupId != null) {
                    GroupModel grp = findGroup(cat, session.selectedGroupId);
                    if (grp != null) {
                        y = appendGroupContent(grp, y);
                    }
                } else {
                    for (GroupModel grp : cat.groups()) {
                        y = appendGroupContent(grp, y);
                        y += UiTheme.GAP;
                    }
                }
            }
        }

        contentScroll.setViewHeight(bodyHeight());
        contentScroll.setContentHeight(y);
        syncContentLayout();
    }

    private int appendGroupContent(GroupModel grp, int y) {
        if (!grp.root()) {
            visibleContent.add(new GroupHeaderEntry(grp.name(), grp.description(), y, HEADER_HEIGHT));
            y += HEADER_HEIGHT;
        }
        for (OptionRow row : grp.rows()) {
            int h = rowHeight(row);
            visibleContent.add(new OptionContentEntry(row, y, h));
            if (row.widget() != null) {
                contentWidgets.add(row.widget());
            }
            y += h;
        }
        for (KeybindRow kbRow : grp.keybindRows()) {
            visibleContent.add(new KeybindContentEntry(kbRow, y, UiTheme.ROW));
            contentWidgets.add(kbRow.button);
            y += UiTheme.ROW;
        }
        return y;
    }

    private int hintHeight(String hint) {
        int maxW = Math.max(40, rightContentWidth() - 12);
        List<FormattedCharSequence> lines = this.font.split(Component.literal(hint), maxW);
        return Math.max(16, lines.size() * (this.font.lineHeight + 2) + 4);
    }

    private int rowHeight(OptionRow row) {
        if (row.option instanceof LabelOption labelOption) {
            int maxW = Math.max(40, rightContentWidth() - 12);
            List<FormattedCharSequence> lines = this.font.split(labelOption.label(), maxW);
            return Math.max(UiTheme.ROW, lines.size() * (this.font.lineHeight + 2) + 6);
        }
        return UiTheme.ROW;
    }

    private void syncContentLayout() {
        int rx = rightX();
        int top = bodyTop();
        int viewH = bodyHeight();
        int listW = rightContentWidth();
        int scroll = contentScroll.getScrollOffset();

        contentScroll.setViewHeight(viewH);

        int controlWidth = computeControlWidth(listW);
        int controlRight = rx + listW;

        for (ContentEntry entry : visibleContent) {
            if (entry instanceof OptionContentEntry optEntry) {
                OptionRow row = optEntry.row();
                if (row.widget() == null) {
                    continue;
                }
                int rowY = top + optEntry.y() - scroll;
                int wWidth = row.isToggle ? TOGGLE_WIDTH : controlWidth;
                int wHeight = row.isToggle ? UiTheme.ROW : UiTheme.BUTTON_HEIGHT;
                int wX = controlRight - wWidth;
                int wY = rowY + (optEntry.height() - wHeight) / 2;

                row.widget().setX(wX);
                row.widget().setY(wY);
                row.widget().setWidth(wWidth);
                row.widget().setHeight(wHeight);
            } else if (entry instanceof KeybindContentEntry kbEntry) {
                KeybindRow kbRow = kbEntry.row();
                int rowY = top + kbEntry.y() - scroll;
                int wX = controlRight - controlWidth;
                int wY = rowY + (kbEntry.height() - UiTheme.BUTTON_HEIGHT) / 2;

                kbRow.button.setX(wX);
                kbRow.button.setY(wY);
                kbRow.button.setWidth(controlWidth);
                kbRow.button.setHeight(UiTheme.BUTTON_HEIGHT);
            }
        }

        contentScroll.updateWidgetVisibility(rx, top, listW, viewH, contentWidgets);

        // Enforce live option availability after UiScrollArea updates visibility.
        for (ContentEntry entry : visibleContent) {
            if (entry instanceof OptionContentEntry optEntry && optEntry.row().widget() != null) {
                OptionRow row = optEntry.row();
                row.widget().active = row.widget().visible && row.option().available();
            }
        }
    }

    private void syncAllOptionStates() {
        pendingSync = false;
        for (OptionRow row : allRows) {
            row.syncFromOption.run();
        }
    }

    private boolean showSidebar() {
        return categories.size() > 1;
    }

    private int panelWidth() {
        int preferred = showSidebar() ? PANEL_PREFERRED_WIDTH : PANEL_SINGLE_CATEGORY_WIDTH;
        return UiPanel.fitSize(preferred, this.width);
    }

    private int panelHeight() {
        return UiPanel.fitSize(PANEL_PREFERRED_HEIGHT, this.height);
    }

    private int panelX() {
        return UiPanel.centeredOrigin(this.width, panelWidth());
    }

    private int panelY() {
        return UiPanel.centeredOrigin(this.height, panelHeight());
    }

    private int bodyTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + SEARCH_HEIGHT + UiTheme.PADDING;
    }

    private int bodyBottom() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT - UiTheme.PADDING;
    }

    private int bodyHeight() {
        return Math.max(0, bodyBottom() - bodyTop());
    }

    private int sidebarX() {
        return panelX() + UiTheme.PADDING;
    }

    private int sidebarWidth() {
        if (!showSidebar()) {
            return 0;
        }
        int contentW = Math.max(0, panelWidth() - UiTheme.PADDING * 2);
        if (this.width < NARROW_BREAKPOINT) {
            return Math.max(MIN_SIDEBAR_WIDTH, Math.min(120, (int) Math.round(contentW * 0.32)));
        }
        return Math.min(165, Math.max(116, contentW / 3));
    }

    private int rightX() {
        if (!showSidebar()) {
            return panelX() + UiTheme.PADDING;
        }
        return sidebarX() + sidebarWidth() + 9;
    }

    private int rightTotalWidth() {
        return Math.max(0, panelX() + panelWidth() - UiTheme.PADDING - rightX());
    }

    private int rightContentWidth() {
        int track = contentScroll.isScrollable() ? UiScrollArea.scrollbarWidth() + UiTheme.GAP : 0;
        return Math.max(1, rightTotalWidth() - track);
    }

    private int computeControlWidth(int listWidth) {
        return Math.min(170, Math.max(76, (listWidth * 42) / 100));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (pendingSync) {
            syncAllOptionStates();
        }
        layoutChrome();
        syncContentLayout();

        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(),
                panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        super.extractRenderState(context, mouseX, mouseY, delta);

        int effectiveMouseX = confirmDialogOpen || hasOpenPopup() ? -10000 : mouseX;
        int effectiveMouseY = confirmDialogOpen || hasOpenPopup() ? -10000 : mouseY;

        String pendingTooltip = null;

        if (showSidebar()) {
            pendingTooltip = renderSidebar(context, effectiveMouseX, effectiveMouseY);
        }

        String rightTooltip = renderRightPane(context, effectiveMouseX, effectiveMouseY, delta);
        if (pendingTooltip == null) {
            pendingTooltip = rightTooltip;
        }

        if (openDropdown != null && openDropdown.isOpen()) {
            openDropdown.renderPopup(context, confirmDialogOpen ? -10000 : mouseX,
                    confirmDialogOpen ? -10000 : mouseY, this.width, this.height);
        } else if (openColorField != null && openColorField.isOpen()) {
            openColorField.renderPopup(context, confirmDialogOpen ? -10000 : mouseX,
                    confirmDialogOpen ? -10000 : mouseY, this.width, this.height, delta);
        }

        if (confirmDialogOpen) {
            renderConfirmDialog(context, mouseX, mouseY, delta);
        } else if (pendingTooltip != null && !pendingTooltip.isBlank()) {
            int maxTipW = Math.min(240, Math.max(120, this.width - 24));
            context.setTooltipForNextFrame(this.font, this.font.split(Component.literal(pendingTooltip), maxTipW),
                    mouseX, mouseY);
        }
    }

    private String renderSidebar(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        int sx = sidebarX();
        int sy = bodyTop();
        int sw = sidebarWidth();
        int sh = bodyHeight();

        List<SidebarItem> items = flattenSidebar(sidebarCategories, session.expandedCategoryIds);
        sidebarScroll.setViewHeight(sh);
        sidebarScroll.setContentHeight(items.size() * SIDEBAR_ROW_HEIGHT);

        int trackW = sidebarScroll.isScrollable() ? UiScrollArea.scrollbarWidth() + 2 : 0;
        int listW = Math.max(1, sw - trackW);
        int scroll = sidebarScroll.getScrollOffset();

        // Divider between sidebar and options pane.
        int dividerX = sx + sw + 4;
        context.fill(dividerX, sy, dividerX + 1, sy + sh, UiTheme.BORDER);

        String hoveredTooltip = null;
        context.enableScissor(sx, sy, sx + listW, sy + sh);
        for (int i = 0; i < items.size(); i++) {
            int rowY = sy + i * SIDEBAR_ROW_HEIGHT - scroll;
            if (rowY + SIDEBAR_ROW_HEIGHT <= sy || rowY >= sy + sh) {
                continue;
            }
            SidebarItem item = items.get(i);
            boolean active = item.isGroup()
                    ? Objects.equals(session.selectedGroupId, item.groupId())
                    : Objects.equals(session.selectedCategoryId, item.categoryId()) && session.selectedGroupId == null;
            boolean hovered = inside(mouseX, mouseY, sx, rowY, listW, SIDEBAR_ROW_HEIGHT)
                    && mouseY >= sy && mouseY < sy + sh;

            if (active) {
                context.fill(sx, rowY, sx + listW, rowY + SIDEBAR_ROW_HEIGHT, UiTheme.SURFACE);
                context.fill(sx, rowY + 2, sx + 2, rowY + SIDEBAR_ROW_HEIGHT - 2, UiTheme.ACCENT);
            } else if (hovered) {
                context.fill(sx, rowY, sx + listW, rowY + SIDEBAR_ROW_HEIGHT, UiTheme.SURFACE_HOVER);
            }

            int textX;
            if (item.isGroup()) {
                textX = sx + 16;
            } else {
                if (item.expandable()) {
                    drawTriangle(context, sx + 5, rowY + (SIDEBAR_ROW_HEIGHT - 6) / 2, item.expanded(),
                            active ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
                }
                textX = sx + 14;
            }

            int maxTextW = Math.max(0, sx + listW - 4 - textX);
            String full = item.label();
            boolean trimmed = this.font.width(full) > maxTextW;
            String shown = trim(this.font, full, maxTextW);
            int textY = rowY + (SIDEBAR_ROW_HEIGHT - this.font.lineHeight) / 2;
            int textColor = active ? UiTheme.TEXT : (item.isGroup() ? UiTheme.TEXT_MUTED : UiTheme.TEXT);
            context.text(this.font, shown, textX, textY, textColor, false);

            if (hovered && trimmed) {
                hoveredTooltip = full;
            } else if (hovered && !item.isGroup()) {
                CategoryModel cat = findCategory(item.categoryId());
                if (cat != null && !cat.tooltip().isBlank()) {
                    hoveredTooltip = cat.tooltip();
                }
            }
        }
        context.disableScissor();

        if (sidebarScroll.isScrollable()) {
            sidebarScroll.drawScrollbar(context, sx + sw - UiScrollArea.scrollbarWidth(), sy, sh);
        }
        return hoveredTooltip;
    }

    private String renderRightPane(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int rx = rightX();
        int top = bodyTop();
        int viewH = bodyHeight();
        int listW = rightContentWidth();
        int scroll = contentScroll.getScrollOffset();

        if (visibleContent.isEmpty()) {
            String emptyMsg = (searchQuery != null && !searchQuery.isBlank())
                    ? "Keine passenden Einstellungen gefunden."
                    : "Keine Einstellungen in dieser Kategorie.";
            String shown = trim(this.font, emptyMsg, Math.max(0, listW - 8));
            context.text(this.font, shown, rx + 4, top + 8, UiTheme.TEXT_MUTED, false);
            return null;
        }

        String hoveredTooltip = null;
        context.enableScissor(rx, top, rx + listW, top + viewH);

        for (ContentEntry entry : visibleContent) {
            int rowY = top + entry.y() - scroll;
            if (rowY + entry.height() <= top || rowY >= top + viewH) {
                continue;
            }

            if (entry instanceof GroupHeaderEntry header) {
                String shown = trim(this.font, header.title(), Math.max(0, listW - 8));
                int ty = rowY + (header.height() - this.font.lineHeight) / 2;
                context.text(this.font, shown, rx + 2, ty, UiTheme.ACCENT_HOVER, false);
                context.fill(rx + 2, rowY + header.height() - 2, rx + listW - 2, rowY + header.height() - 1, UiTheme.BORDER);
                if (inside(mouseX, mouseY, rx, rowY, listW, header.height())
                        && mouseY >= top && mouseY < top + viewH && !header.description().isBlank()) {
                    hoveredTooltip = header.description();
                }
            } else if (entry instanceof BreadcrumbEntry crumb) {
                String shown = trim(this.font, crumb.breadcrumb(), Math.max(0, listW - 8));
                int ty = rowY + (crumb.height() - this.font.lineHeight) / 2;
                context.text(this.font, shown, rx + 2, ty, UiTheme.ACCENT, false);
                context.fill(rx + 2, rowY + crumb.height() - 2, rx + listW - 2, rowY + crumb.height() - 1, UiTheme.BORDER);
            } else if (entry instanceof HintContentEntry hint) {
                List<FormattedCharSequence> lines = this.font.split(Component.literal(hint.text()), Math.max(40, listW - 12));
                int ly = rowY + 2;
                for (FormattedCharSequence line : lines) {
                    context.text(this.font, line, rx + 6, ly, UiTheme.TEXT_MUTED, false);
                    ly += this.font.lineHeight + 2;
                }
            } else if (entry instanceof OptionContentEntry optEntry) {
                String tip = renderOptionRow(context, mouseX, mouseY, delta, optEntry, rx, rowY, listW, top, viewH);
                if (tip != null) {
                    hoveredTooltip = tip;
                }
            } else if (entry instanceof KeybindContentEntry kbEntry) {
                String tip = renderKeybindRow(context, mouseX, mouseY, delta, kbEntry, rx, rowY, listW, top, viewH);
                if (tip != null) {
                    hoveredTooltip = tip;
                }
            } else if (entry instanceof ActionContentEntry actionEntry) {
                String tip = renderActionRow(context, mouseX, mouseY, actionEntry, rx, rowY, listW, top, viewH);
                if (tip != null) {
                    hoveredTooltip = tip;
                }
            }
        }

        context.disableScissor();

        if (contentScroll.isScrollable()) {
            int trackX = rx + rightTotalWidth() - UiScrollArea.scrollbarWidth();
            contentScroll.drawScrollbar(context, trackX, top, viewH);
        }
        return hoveredTooltip;
    }

    private String renderOptionRow(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta,
                                   OptionContentEntry optEntry, int rx, int rowY, int listW, int top, int viewH) {
        OptionRow row = optEntry.row();
        Option<?> option = row.option();
        boolean available = option.available();
        boolean hovered = inside(mouseX, mouseY, rx, rowY, listW, optEntry.height())
                && mouseY >= top && mouseY < top + viewH;

        if (hovered && available) {
            context.fill(rx, rowY, rx + listW, rowY + optEntry.height(), UiTheme.SURFACE_HOVER);
        }

        if (option instanceof LabelOption labelOption) {
            List<FormattedCharSequence> lines = this.font.split(labelOption.label(), Math.max(40, listW - 12));
            int ly = rowY + 3;
            for (FormattedCharSequence line : lines) {
                context.text(this.font, line, rx + 6, ly, UiTheme.TEXT_MUTED, false);
                ly += this.font.lineHeight + 2;
            }
            return hovered ? optionDescriptionText(option) : null;
        }

        boolean changed = option.changed();
        if (changed) {
            int dotY = rowY + (optEntry.height() - DOT_SIZE) / 2;
            context.fill(rx + 2, dotY, rx + 2 + DOT_SIZE, dotY + DOT_SIZE, UiTheme.ACCENT);
        }

        AbstractWidget widget = row.widget();
        if (widget != null) {
            widget.active = widget.visible && available;
            widget.extractRenderState(context, mouseX, mouseY, delta);
        }

        boolean showReset = canShowReset(row);
        int resetX = (widget != null ? widget.getX() : rx + listW) - RESET_SIZE - 4;
        boolean resetHovered = drawRowReset(context, showReset, resetX, rowY, optEntry.height(), mouseX, mouseY, top, viewH);

        String fullName = textOf(option.name(), "");
        int labelLimitX = showReset ? resetX - 4 : (widget != null ? widget.getX() - 6 : rx + listW - 4);
        boolean nameTrimmed = drawRowLabel(context, fullName, rx + 8, labelLimitX, rowY, optEntry.height(),
                available ? UiTheme.TEXT : UiTheme.TEXT_MUTED);

        if (resetHovered) {
            return "Auf Standard zurücksetzen";
        }
        if (widget != null && widget.isMouseOver(mouseX, mouseY) && mouseY >= top && mouseY < top + viewH) {
            if (row.classicFallback && this.font.width("Im klassischen Menü öffnen") > Math.max(0, widget.getWidth() - 6)) {
                return "Im klassischen Menü öffnen";
            }
            if (widget instanceof UiDropdown dropdown && dropdown.isTextTrimmed()) {
                return dropdown.getDisplayText();
            }
        }
        // Help text only over the label part, so it never covers the value being edited.
        if (hovered && mouseX < labelLimitX) {
            String desc = optionDescriptionText(option);
            if (nameTrimmed && !fullName.isBlank()) {
                return desc.isBlank() ? fullName : fullName + "\n\n" + desc;
            }
            return desc;
        }
        return null;
    }

    private String renderKeybindRow(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta,
                                    KeybindContentEntry kbEntry, int rx, int rowY, int listW, int top, int viewH) {
        KeybindRow row = kbEntry.row();
        boolean hovered = inside(mouseX, mouseY, rx, rowY, listW, kbEntry.height())
                && mouseY >= top && mouseY < top + viewH;
        if (hovered) {
            context.fill(rx, rowY, rx + listW, rowY + kbEntry.height(), UiTheme.SURFACE_HOVER);
        }

        row.button.setMessage(Component.literal(DetailKeybindActions.buttonLabel(row.mapping)));
        row.button.active = row.button.visible;
        row.button.extractRenderState(context, mouseX, mouseY, delta);

        boolean showReset = !row.mapping.isDefault();
        int resetX = row.button.getX() - RESET_SIZE - 4;
        boolean resetHovered = drawRowReset(context, showReset, resetX, rowY, kbEntry.height(), mouseX, mouseY, top, viewH);

        int labelLimitX = showReset ? resetX - 4 : row.button.getX() - 6;
        boolean nameTrimmed = drawRowLabel(context, row.displayName, rx + 8, labelLimitX, rowY, kbEntry.height(), UiTheme.TEXT);

        if (resetHovered) {
            return "Auf Standard zurücksetzen";
        }
        if (hovered && nameTrimmed && !row.displayName.isBlank()) {
            return row.displayName;
        }
        return null;
    }

    private boolean drawRowReset(GuiGraphicsExtractor context, boolean showReset, int resetX, int rowY, int rowH,
                                 int mouseX, int mouseY, int top, int viewH) {
        if (!showReset) {
            return false;
        }
        int resetY = rowY + (rowH - RESET_SIZE) / 2;
        boolean resetHovered = inside(mouseX, mouseY, resetX, resetY, RESET_SIZE, RESET_SIZE)
                && mouseY >= top && mouseY < top + viewH;
        if (resetHovered) {
            context.fill(resetX, resetY, resetX + RESET_SIZE, resetY + RESET_SIZE, UiTheme.SURFACE);
            UiPanel.drawBorder(context, resetX, resetY, RESET_SIZE, RESET_SIZE, UiTheme.BORDER);
        }
        drawResetArrow(context, resetX, resetY, resetHovered ? UiTheme.ACCENT_HOVER : UiTheme.TEXT_MUTED);
        return resetHovered;
    }

    private boolean drawRowLabel(GuiGraphicsExtractor context, String fullName, int labelX, int labelLimitX,
                                 int rowY, int rowH, int color) {
        int maxLabelW = Math.max(0, labelLimitX - labelX);
        boolean trimmed = this.font.width(fullName) > maxLabelW;
        String shown = trim(this.font, fullName, maxLabelW);
        int labelY = rowY + (rowH - this.font.lineHeight) / 2;
        context.text(this.font, shown, labelX, labelY, color, false);
        return trimmed;
    }

    private String renderActionRow(GuiGraphicsExtractor context, int mouseX, int mouseY,
                                   ActionContentEntry actionEntry, int rx, int rowY, int listW, int top, int viewH) {
        UiSearchIndex.Entry entry = actionEntry.entry();
        boolean hovered = inside(mouseX, mouseY, rx, rowY, listW, actionEntry.height())
                && mouseY >= top && mouseY < top + viewH;
        if (hovered) {
            context.fill(rx, rowY, rx + listW, rowY + actionEntry.height(), UiTheme.SURFACE_HOVER);
        }

        int chevronX = rx + listW - 10;
        int chevronY = rowY + (actionEntry.height() - 5) / 2;
        drawTriangle(context, chevronX, chevronY, false, hovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT);

        String rightLabel = UiSearchSources.rightLabel(entry);
        int maxBadgeW = Math.max(24, listW / 2);
        String shownBadge = trim(this.font, rightLabel, maxBadgeW);
        int badgeW = this.font.width(shownBadge);
        int badgeX = chevronX - 6 - badgeW;
        int textY = rowY + (actionEntry.height() - this.font.lineHeight) / 2;
        if (!shownBadge.isEmpty()) {
            context.text(this.font, shownBadge, badgeX, textY, UiTheme.TEXT_MUTED, false);
        }

        int titleX = rx + 8;
        int titleLimitX = shownBadge.isEmpty() ? chevronX - 6 : badgeX - 6;
        int maxTitleW = Math.max(0, titleLimitX - titleX);
        String fullTitle = entry.title();
        boolean trimmed = this.font.width(fullTitle) > maxTitleW;
        String shownTitle = trim(this.font, fullTitle, maxTitleW);
        context.text(this.font, shownTitle, titleX, textY, UiTheme.TEXT, false);

        if (hovered && trimmed && !fullTitle.isBlank()) {
            return fullTitle;
        }
        return null;
    }

    private void renderConfirmDialog(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0x88000000);
        int dw = UiPanel.fitSize(284, this.width);
        int dh = UiPanel.fitSize(102, this.height);
        int dx = UiPanel.centeredOrigin(this.width, dw);
        int dy = UiPanel.centeredOrigin(this.height, dh);

        UiPanel.drawPanel(context, this.font, "Ungespeicherte Änderungen", dx, dy, dw, dh, mouseX, mouseY);

        int innerX = dx + UiTheme.PADDING;
        int innerW = Math.max(20, dw - UiTheme.PADDING * 2);
        List<FormattedCharSequence> lines = this.font.split(
                Component.literal("Möchtest du deine Änderungen vor dem Schließen speichern?"), innerW);
        int textY = dy + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        for (FormattedCharSequence line : lines) {
            context.text(this.font, line, innerX, textY, UiTheme.TEXT, false);
            textY += this.font.lineHeight + 2;
        }

        int btnY = dy + dh - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
        int gap = UiTheme.GAP;
        int btnW = Math.max(48, (innerW - gap * 2) / 3);
        int totalW = btnW * 3 + gap * 2;
        int startX = dx + (dw - totalW) / 2;

        confirmSaveButton.setX(startX);
        confirmSaveButton.setY(btnY);
        confirmSaveButton.setWidth(btnW);
        confirmSaveButton.setHeight(UiTheme.BUTTON_HEIGHT);

        confirmDiscardButton.setX(startX + btnW + gap);
        confirmDiscardButton.setY(btnY);
        confirmDiscardButton.setWidth(btnW);
        confirmDiscardButton.setHeight(UiTheme.BUTTON_HEIGHT);

        confirmBackButton.setX(startX + (btnW + gap) * 2);
        confirmBackButton.setY(btnY);
        confirmBackButton.setWidth(btnW);
        confirmBackButton.setHeight(UiTheme.BUTTON_HEIGHT);

        confirmSaveButton.extractRenderState(context, mouseX, mouseY, delta);
        confirmDiscardButton.extractRenderState(context, mouseX, mouseY, delta);
        confirmBackButton.extractRenderState(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        int legacyBtn = KeyBindingUtility.legacyMouseButton(event.button());

        if (confirmDialogOpen) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                int dw = UiPanel.fitSize(284, this.width);
                int dx = UiPanel.centeredOrigin(this.width, dw);
                int dy = UiPanel.centeredOrigin(this.height, UiPanel.fitSize(102, this.height));
                if (UiPanel.isCloseHovered(dx, dy, dw, mouseX, mouseY)) {
                    confirmDialogOpen = false;
                    pendingNavigationAction = null;
                    return true;
                }
            }
            if (confirmSaveButton.mouseClicked(event, doubled)
                    || confirmDiscardButton.mouseClicked(event, doubled)
                    || confirmBackButton.mouseClicked(event, doubled)) {
                return true;
            }
            return true;
        }

        if (openDropdown != null && openDropdown.isOpen()) {
            boolean handled = openDropdown.popupMouseClicked(event, this.width, this.height);
            if (!openDropdown.isOpen()) {
                openDropdown = null;
            }
            if (handled) {
                return true;
            }
        }
        if (openColorField != null && openColorField.isOpen()) {
            boolean handled = openColorField.popupMouseClicked(event, this.width, this.height);
            if (!openColorField.isOpen()) {
                openColorField = null;
            }
            if (handled) {
                return true;
            }
        }

        if (legacyBtn == 0 && UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
            DetailKeybindActions.abort();
            onClose();
            return true;
        }

        if (showSidebar()) {
            int sx = sidebarX();
            int sy = bodyTop();
            int sw = sidebarWidth();
            int sh = bodyHeight();
            if (sidebarScroll.isScrollable()) {
                int trackX = sx + sw - UiScrollArea.scrollbarWidth();
                if (sidebarScroll.mouseClicked(mouseX, mouseY, legacyBtn, trackX, sy, sh)) {
                    return true;
                }
            }
            if (legacyBtn == 0 && inside(mouseX, mouseY, sx, sy, sw, sh)) {
                handleSidebarClick(mouseX, mouseY);
                return true;
            }
        }

        int rx = rightX();
        int ry = bodyTop();
        int rw = rightTotalWidth();
        int rh = bodyHeight();
        if (contentScroll.isScrollable()) {
            int trackX = rx + rw - UiScrollArea.scrollbarWidth();
            if (contentScroll.mouseClicked(mouseX, mouseY, legacyBtn, trackX, ry, rh)) {
                return true;
            }
        }

        if (legacyBtn == 0 && contentScroll.isMouseInViewport(mouseX, mouseY, rx, ry, rightContentWidth(), rh)) {
            if (handleResetClick(mouseX, mouseY)) {
                return true;
            }
            if (handleActionRowClick(mouseX, mouseY)) {
                return true;
            }
        }

        // Prevent partially scrolled rows outside the content viewport from reacting.
        if (!contentScroll.isMouseInViewport(mouseX, mouseY, rx, ry, rightContentWidth(), rh)) {
            for (AbstractWidget widget : contentWidgets) {
                widget.active = false;
            }
        }

        if (DetailKeybindCapture.isCapturing() && !isOverVisibleKeybindButton(mouseX, mouseY)) {
            DetailKeybindActions.abort();
        }

        boolean handled = super.mouseClicked(event, doubled);
        if (!handled && legacyBtn == 0) {
            setFocused(null);
        }
        trackOpenPopup();
        return handled;
    }

    private boolean isOverVisibleKeybindButton(double mouseX, double mouseY) {
        for (KeybindRow kbRow : allKeybindRows) {
            if (kbRow.button.visible && kbRow.button.isMouseOver(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    private void handleSidebarClick(double mouseX, double mouseY) {
        int sx = sidebarX();
        int sy = bodyTop();
        int index = (int) ((mouseY - sy + sidebarScroll.getScrollOffset()) / SIDEBAR_ROW_HEIGHT);
        List<SidebarItem> items = flattenSidebar(sidebarCategories, session.expandedCategoryIds);
        if (index < 0 || index >= items.size()) {
            return;
        }
        SidebarItem item = items.get(index);
        DetailKeybindActions.abort();
        closePopups();
        if (item.isGroup()) {
            session.selectedCategoryId = item.categoryId();
            session.selectedGroupId = item.groupId();
        } else {
            if (item.expandable() && mouseX < sx + 14) {
                if (session.expandedCategoryIds.contains(item.categoryId())) {
                    session.expandedCategoryIds.remove(item.categoryId());
                } else {
                    session.expandedCategoryIds.add(item.categoryId());
                }
                return;
            }
            session.selectedCategoryId = item.categoryId();
            session.selectedGroupId = null;
            if (item.expandable() && !session.expandedCategoryIds.contains(item.categoryId())) {
                session.expandedCategoryIds.add(item.categoryId());
            }
        }
        if (searchQuery != null && !searchQuery.isBlank()) {
            searchQuery = "";
            if (searchField != null) {
                searchField.setValue("");
            }
        }
        contentScroll.setScrollOffset(0);
        rebuildVisibleContent();
    }

    private boolean handleResetClick(double mouseX, double mouseY) {
        int top = bodyTop();
        int viewH = bodyHeight();
        int scroll = contentScroll.getScrollOffset();
        for (ContentEntry entry : visibleContent) {
            if (entry instanceof OptionContentEntry optEntry) {
                OptionRow row = optEntry.row();
                if (!canShowReset(row) || row.widget() == null) {
                    continue;
                }
                int rowY = top + optEntry.y() - scroll;
                int resetX = row.widget().getX() - RESET_SIZE - 4;
                int resetY = rowY + (optEntry.height() - RESET_SIZE) / 2;
                if (inside(mouseX, mouseY, resetX, resetY, RESET_SIZE, RESET_SIZE)
                        && mouseY >= top && mouseY < top + viewH) {
                    if (row.widget() instanceof UiSlider slider && slider.isEditing()) {
                        slider.cancelEditing();
                    }
                    if (row.widget() instanceof UiTextField textField) {
                        textField.setFocused(false);
                    }
                    row.option().requestSetDefault();
                    syncAllOptionStates();
                    return true;
                }
            } else if (entry instanceof KeybindContentEntry kbEntry) {
                KeybindRow kbRow = kbEntry.row();
                if (kbRow.mapping.isDefault()) {
                    continue;
                }
                int rowY = top + kbEntry.y() - scroll;
                int resetX = kbRow.button.getX() - RESET_SIZE - 4;
                int resetY = rowY + (kbEntry.height() - RESET_SIZE) / 2;
                if (inside(mouseX, mouseY, resetX, resetY, RESET_SIZE, RESET_SIZE)
                        && mouseY >= top && mouseY < top + viewH) {
                    DetailKeybindActions.resetToDefault(kbRow.mapping);
                    refreshKeybindSearchEntry(kbRow);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleActionRowClick(double mouseX, double mouseY) {
        int rx = rightX();
        int top = bodyTop();
        int viewH = bodyHeight();
        int listW = rightContentWidth();
        if (!contentScroll.isMouseInViewport(mouseX, mouseY, rx, top, listW, viewH)) {
            return false;
        }
        int scroll = contentScroll.getScrollOffset();
        for (ContentEntry entry : visibleContent) {
            if (!(entry instanceof ActionContentEntry actionEntry)) {
                continue;
            }
            int rowY = top + actionEntry.y() - scroll;
            if (inside(mouseX, mouseY, rx, rowY, listW, actionEntry.height())) {
                activateActionEntry(actionEntry.entry());
                return true;
            }
        }
        return false;
    }

    private void activateActionEntry(UiSearchIndex.Entry entry) {
        if (entry == null || entry.open() == null) {
            return;
        }
        DetailKeybindActions.abort();
        closePopups();
        setFocused(null);
        if (dropsParentEntries.contains(entry) && hasPendingChanges()) {
            pendingNavigationAction = entry.open();
            confirmDialogOpen = true;
            return;
        }
        editedBeforeLeaving = Collections.newSetFromMap(new IdentityHashMap<>());
        OptionUtils.forEachOptions(library, option -> {
            if (option.changed()) {
                editedBeforeLeaving.add(option);
            }
        });
        entry.open().run();
    }

    /** Other screens write the config directly; without this, saving here would revert their changes. */
    private void refreshOptionsChangedElsewhere() {
        Set<Option<?>> edited = editedBeforeLeaving;
        editedBeforeLeaving = null;
        if (edited == null) {
            return;
        }
        OptionUtils.forEachOptions(library, option -> {
            if (!edited.contains(option) && option.changed()) {
                option.forgetPendingValue();
            }
        });
    }

    private void trackOpenPopup() {
        openDropdown = null;
        openColorField = null;
        for (AbstractWidget widget : contentWidgets) {
            if (widget instanceof UiDropdown dropdown && dropdown.isOpen()) {
                openDropdown = dropdown;
                return;
            }
            if (widget instanceof UiColorField colorField && colorField.isOpen()) {
                openColorField = colorField;
                return;
            }
        }
    }

    private boolean hasOpenPopup() {
        return (openDropdown != null && openDropdown.isOpen())
                || (openColorField != null && openColorField.isOpen());
    }

    private void closePopups() {
        if (openDropdown != null) {
            openDropdown.close();
            openDropdown = null;
        }
        if (openColorField != null) {
            openColorField.close();
            openColorField = null;
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (confirmDialogOpen) {
            return true;
        }
        if (openDropdown != null && openDropdown.isOpen() && openDropdown.popupMouseDragged(event)) {
            return true;
        }
        if (openColorField != null && openColorField.isOpen() && openColorField.popupMouseDragged(event)) {
            return true;
        }
        int legacyBtn = KeyBindingUtility.legacyMouseButton(event.button());
        if (showSidebar() && sidebarScroll.mouseDragged(event.x(), event.y(), legacyBtn, bodyTop(), bodyHeight())) {
            return true;
        }
        if (contentScroll.mouseDragged(event.x(), event.y(), legacyBtn, bodyTop(), bodyHeight())) {
            syncContentLayout();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (confirmDialogOpen) {
            return true;
        }
        if (openDropdown != null && openDropdown.isOpen() && openDropdown.popupMouseReleased(event)) {
            return true;
        }
        if (openColorField != null && openColorField.isOpen() && openColorField.popupMouseReleased(event)) {
            return true;
        }
        int legacyBtn = KeyBindingUtility.legacyMouseButton(event.button());
        if (showSidebar() && sidebarScroll.mouseReleased(legacyBtn)) {
            return true;
        }
        if (contentScroll.mouseReleased(legacyBtn)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (confirmDialogOpen) {
            return true;
        }
        if (openDropdown != null && openDropdown.isOpen()
                && openDropdown.popupMouseScrolled(mouseX, mouseY, vertical)) {
            return true;
        }
        if (openColorField != null && openColorField.isOpen()) {
            return true;
        }
        if (showSidebar() && sidebarScroll.mouseScrolled(mouseX, mouseY, vertical,
                sidebarX(), bodyTop(), sidebarWidth(), bodyHeight())) {
            return true;
        }
        if (contentScroll.mouseScrolled(mouseX, mouseY, vertical,
                rightX(), bodyTop(), rightTotalWidth(), bodyHeight())) {
            syncContentLayout();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (confirmDialogOpen) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                confirmDialogOpen = false;
                pendingNavigationAction = null;
                return true;
            }
            return true;
        }
        if (DetailKeybindCapture.blocksModHotkeys()) {
            if (DetailKeybindCapture.isCapturing()) {
                DetailKeybindActions.onKey(event.key());
                refreshAllKeybindSearchEntries();
            }
            return true;
        }
        if (openDropdown != null && openDropdown.isOpen()) {
            boolean handled = openDropdown.keyPressed(event);
            if (!openDropdown.isOpen()) {
                openDropdown = null;
            }
            return handled;
        }
        if (openColorField != null && openColorField.isOpen()) {
            boolean handled = openColorField.keyPressed(event);
            if (!openColorField.isOpen()) {
                openColorField = null;
            }
            return handled;
        }
        if (event.key() == InputConstants.KEY_ESCAPE
                && getFocused() instanceof UiSlider slider && slider.isEditing()) {
            return slider.keyPressed(event);
        }
        if ((event.modifiers() & InputConstants.MOD_CONTROL) != 0
                && (event.modifiers() & InputConstants.MOD_ALT) == 0
                && Character.toLowerCase(event.shortcutKey()) == 'f') {
            if (searchField != null) {
                setFocused(searchField);
                searchField.setFocused(true);
                searchField.moveCursorToEnd(false);
                searchField.setHighlightPos(0);
                return true;
            }
        }
        if (searchField != null && searchField.isFocused()
                && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)
                && searchQuery != null && !searchQuery.isBlank()) {
            UiSearchIndex.Entry firstAction = firstActionSearchEntry();
            if (firstAction != null) {
                activateActionEntry(firstAction);
                return true;
            }
        }
        boolean handled = super.keyPressed(event);
        trackOpenPopup();
        return handled;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (confirmDialogOpen || DetailKeybindCapture.blocksModHotkeys()) {
            return true;
        }
        if (openColorField != null && openColorField.isOpen()) {
            return openColorField.charTyped(event);
        }
        return super.charTyped(event);
    }

    @Override
    public void tick() {
        super.tick();
        DetailKeybindActions.tick();
    }

    @Override
    public void removed() {
        DetailKeybindActions.abort();
        super.removed();
    }

    @Override
    public void onClose() {
        DetailKeybindActions.abort();
        if (confirmDialogOpen) {
            confirmDialogOpen = false;
            pendingNavigationAction = null;
            return;
        }
        if (hasOpenPopup()) {
            closePopups();
            return;
        }
        setFocused(null);
        if (hasPendingChanges()) {
            pendingNavigationAction = null;
            confirmDialogOpen = true;
            return;
        }
        closeDirectly();
    }

    private void saveAndClose() {
        DetailKeybindActions.abort();
        closePopups();
        // A button click runs before the focus change, so commit a slider value that is still being typed.
        setFocused(null);
        if (hasPendingChanges()) {
            Set<OptionFlag> flags = new HashSet<>();
            OptionUtils.forEachOptions(library, option -> {
                if (option.applyValue()) {
                    flags.addAll(option.flags());
                }
            });
            OptionUtils.forEachOptions(library, option -> {
                if (option.changed()) {
                    option.forgetPendingValue();
                    LOGGER.error("Option '{}' value mismatch after applying! Reset to binding's getter.",
                            option.name().getString());
                }
            });
            if (library.saveFunction() != null) {
                library.saveFunction().run();
            }
            Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
            for (OptionFlag flag : flags) {
                flag.accept(client);
            }
        }
        finishConfirmOrClose();
    }

    private void cancelAndClose() {
        DetailKeybindActions.abort();
        closePopups();
        OptionUtils.forEachOptions(library, Option::forgetPendingValue);
        finishConfirmOrClose();
    }

    private void finishConfirmOrClose() {
        Runnable followUp = pendingNavigationAction;
        pendingNavigationAction = null;
        confirmDialogOpen = false;
        if (followUp != null) {
            followUp.run();
        } else {
            closeDirectly();
        }
    }

    private UiSearchIndex.Entry firstActionSearchEntry() {
        for (ContentEntry entry : visibleContent) {
            if (entry instanceof ActionContentEntry actionEntry) {
                return actionEntry.entry();
            }
        }
        return null;
    }

    private void closeDirectly() {
        confirmDialogOpen = false;
        pendingNavigationAction = null;
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (client != null) {
            client.gui.setScreen(parent);
        }
    }

    public boolean hasPendingChanges() {
        final boolean[] changed = {false};
        OptionUtils.consumeOptions(library, option -> {
            if (option.changed()) {
                changed[0] = true;
                return true;
            }
            return false;
        });
        return changed[0];
    }

    private void refreshAllKeybindSearchEntries() {
        for (KeybindRow kbRow : allKeybindRows) {
            refreshKeybindSearchEntry(kbRow);
        }
    }

    private void refreshKeybindSearchEntry(KeybindRow kbRow) {
        if (kbRow == null || kbRow.searchEntry == null) {
            return;
        }
        String keyLabel = kbRow.mapping.getTranslatedKeyMessage().getString();
        String groupName = kbRow.breadcrumb.startsWith("Tastenbelegung > ")
                ? kbRow.breadcrumb.substring("Tastenbelegung > ".length())
                : "";
        String newKeywords = (groupName + " " + keyLabel).trim();
        if (newKeywords.equals(kbRow.searchEntry.keywords())) {
            return;
        }
        UiSearchIndex.Entry updated = new UiSearchIndex.Entry(
                kbRow.searchEntry.title(),
                kbRow.searchEntry.path(),
                newKeywords,
                kbRow.searchEntry.sourceType(),
                kbRow.searchEntry.open()
        );
        if (searchIndex.replace(kbRow.searchEntry, updated)) {
            entryToKeybindRow.remove(kbRow.searchEntry);
            kbRow.searchEntry = updated;
            entryToKeybindRow.put(updated, kbRow);
        }
    }

    private boolean canShowReset(OptionRow row) {
        if (!row.resettable || !row.option.available()) {
            return false;
        }
        try {
            return row.option.canResetToDefault() && !row.option.isPendingValueDefault();
        } catch (UnsupportedOperationException e) {
            return false;
        }
    }

    private CategoryModel findCategory(String id) {
        if (id == null) {
            return null;
        }
        for (CategoryModel cat : categories) {
            if (cat.id().equals(id)) {
                return cat;
            }
        }
        return null;
    }

    private static GroupModel findGroup(CategoryModel cat, String id) {
        if (cat == null || id == null) {
            return null;
        }
        for (GroupModel grp : cat.groups()) {
            if (grp.id().equals(id)) {
                return grp;
            }
        }
        return null;
    }

    private static String optionDescriptionText(Option<?> option) {
        OptionDescription desc = option.description();
        return desc == null ? "" : textOf(desc.text(), "");
    }

    private static String textOf(Component component, String fallback) {
        if (component == null) {
            return fallback;
        }
        String text = component.getString();
        return text == null ? fallback : text;
    }

    private static void drawTriangle(GuiGraphicsExtractor context, int x, int y, boolean expanded, int color) {
        if (expanded) {
            context.fill(x, y + 1, x + 5, y + 2, color);
            context.fill(x + 1, y + 2, x + 4, y + 3, color);
            context.fill(x + 2, y + 3, x + 3, y + 4, color);
        } else {
            context.fill(x + 1, y, x + 2, y + 5, color);
            context.fill(x + 2, y + 1, x + 3, y + 4, color);
            context.fill(x + 3, y + 2, x + 4, y + 3, color);
        }
    }

    private static void drawResetArrow(GuiGraphicsExtractor context, int x, int y, int color) {
        // Draw a compact counterclockwise reset arc and arrowhead inside 14x14.
        context.fill(x + 5, y + 3, x + 10, y + 4, color);
        context.fill(x + 9, y + 4, x + 10, y + 10, color);
        context.fill(x + 4, y + 9, x + 10, y + 10, color);
        context.fill(x + 4, y + 7, x + 5, y + 9, color);
        // Arrowhead pointing left-down at top-left of arc.
        context.fill(x + 3, y + 4, x + 6, y + 5, color);
        context.fill(x + 4, y + 3, x + 5, y + 6, color);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static String trim(Font font, String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisW = font.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return font.plainSubstrByWidth(value, maxWidth);
        }
        return font.plainSubstrByWidth(value, maxWidth - ellipsisW) + ellipsis;
    }
}
