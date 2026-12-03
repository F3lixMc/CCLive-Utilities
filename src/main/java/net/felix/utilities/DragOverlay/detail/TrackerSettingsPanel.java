package net.felix.utilities.DragOverlay.detail;

import java.util.List;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Aincraft.kills.KillTrackerColors;
import net.felix.utilities.Aincraft.kills.KillsUtilityDraggableOverlay;
import net.felix.utilities.Aincraft.materials.tracker.MaterialTrackerDisplayMode;
import net.felix.utilities.Aincraft.materials.tracker.MaterialTrackerDraggableOverlay;
import net.felix.utilities.DragOverlay.DraggableOverlay;
import net.felix.utilities.DragOverlay.OverlayType;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindBindings;
import net.felix.utilities.DragOverlay.keybind.DetailKeybindCatalog;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

/**
 * Unified detail panel for Material Tracker, Kill Tracker, and TrackerDetailSettings overlays.
 */
public final class TrackerSettingsPanel extends DetailSettingsPanel {

    public enum Kind {
        MATERIAL,
        KILLS,
        TRACKER_DETAIL
    }

    private final Kind kind;
    private final DraggableOverlay overlay;
    private final Screen returnTo;
    private final String title;

    private TrackerSettingsPanel(Kind kind, DraggableOverlay overlay, Screen returnTo,
                                 String title, Runnable closeCallback) {
        super(closeCallback);
        this.kind = kind;
        this.overlay = overlay;
        this.returnTo = returnTo;
        this.title = title;
    }

    public static TrackerSettingsPanel material(Screen returnTo, Runnable closeCallback) {
        return new TrackerSettingsPanel(Kind.MATERIAL, null, returnTo, "Material Tracker", closeCallback);
    }

    public static TrackerSettingsPanel kills(Screen returnTo, Runnable closeCallback) {
        return new TrackerSettingsPanel(Kind.KILLS, null, returnTo, "Kill Tracker", closeCallback);
    }

    public static TrackerSettingsPanel forOverlay(DraggableOverlay overlay, Screen returnTo, Runnable closeCallback) {
        String title = TrackerDetailSettings.title(overlay);
        return new TrackerSettingsPanel(Kind.TRACKER_DETAIL, overlay, returnTo,
            title == null ? "" : title, closeCallback);
    }

    public DraggableOverlay overlay() {
        return overlay;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public String title() {
        return title;
    }

    @Override
    protected void populateRows(Font font) {
        switch (kind) {
            case MATERIAL -> populateMaterial();
            case KILLS -> populateKills();
            case TRACKER_DETAIL -> populateTrackerDetail();
        }
    }

    private void populateMaterial() {
        CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
        int y = addKeybindSection(DetailKeybindCatalog.Panel.MATERIAL, 0);
        y += UiTheme.GAP;

        y = addDynamicButton(y,
            () -> RateDisplayUnit.orDefault(config.materialTrackerRateUnit).settingsSwitcherLabel(),
            () -> true,
            () -> {
                config.materialTrackerRateUnit = RateDisplayUnit.orDefault(config.materialTrackerRateUnit).toggled();
                CCLiveUtilitiesConfig.HANDLER.save();
            }, null);
        y += UiTheme.GAP;

        y = addDynamicButton(y,
            () -> "Overlay-Typ: " + overlayTypeLabel(config.materialTrackerOverlayType),
            () -> true,
            () -> {
                config.materialTrackerOverlayType = nextOverlayType(config.materialTrackerOverlayType);
                CCLiveUtilitiesConfig.HANDLER.save();
            }, null);
        y += UiTheme.GAP;

        y = addDynamicToggle(y,
            () -> RateDisplayUnit.orDefault(config.materialTrackerRateUnit).withBase("Materialien"),
            () -> config.materialTrackerRateEnabled,
            value -> {
                config.materialTrackerRateEnabled = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            });
        y += UiTheme.GAP;

        y = addDynamicButton(y,
            () -> "Anzeige: " + (config.materialTrackerDisplayMode == MaterialTrackerDisplayMode.SCOREBOARD
                ? "Scoreboard" : "Overlay"),
            () -> config.materialTrackerRateEnabled,
            () -> {
                config.materialTrackerDisplayMode = config.materialTrackerDisplayMode == MaterialTrackerDisplayMode.SCOREBOARD
                    ? MaterialTrackerDisplayMode.OVERLAY
                    : MaterialTrackerDisplayMode.SCOREBOARD;
                CCLiveUtilitiesConfig.HANDLER.save();
            }, null);

        contentHeight = y;
    }

    private void populateKills() {
        CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
        int y = addKeybindSection(DetailKeybindCatalog.Panel.KILLS, 0);
        y += UiTheme.GAP;

        y = addDynamicButton(y,
            () -> RateDisplayUnit.orDefault(config.killsUtilityRateUnit).settingsSwitcherLabel(),
            () -> true,
            () -> {
                config.killsUtilityRateUnit = RateDisplayUnit.orDefault(config.killsUtilityRateUnit).toggled();
                CCLiveUtilitiesConfig.HANDLER.save();
            }, null);
        y += UiTheme.GAP;

        y = addToggle(y, "Hintergrund",
            () -> config.killsUtilityShowBackground,
            value -> {
                config.killsUtilityShowBackground = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            });
        y = addToggle(y, "Benötigte Kills",
            () -> config.killsUtilityShowRequiredKills,
            value -> {
                config.killsUtilityShowRequiredKills = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            });
        y = addToggle(y, "Nächste Ebene",
            () -> config.killsUtilityShowNextLevel,
            value -> {
                config.killsUtilityShowNextLevel = value;
                CCLiveUtilitiesConfig.HANDLER.save();
            });
        y += UiTheme.GAP;

        y = addButton(y, "Farben", true, () -> {
            Minecraft client = Minecraft.getInstance();
            if (client != null) {
                client.gui.setScreen(KillTrackerColors.createScreen(returnTo));
            }
        }, null);

        contentHeight = y;
    }

    private void populateTrackerDetail() {
        DetailKeybindCatalog.Panel keybindPanel = DetailKeybindBindings.panelFor(overlay);
        int y = addKeybindSection(keybindPanel, 0);
        y += UiTheme.GAP;

        List<TrackerDetailSettings.Button> buttons = TrackerDetailSettings.buttons(overlay, returnTo);
        for (int i = 0; i < buttons.size(); i++) {
            final int index = i;
            TrackerDetailSettings.Button control = buttons.get(i);
            if (control.isToggle()) {
                y = addDynamicToggle(y,
                    () -> latestControl(index, control).label(),
                    () -> latestControl(index, control).toggleState().getAsBoolean(),
                    value -> {
                        TrackerDetailSettings.Button current = latestControl(index, control);
                        if (current.toggleState().getAsBoolean() != value) {
                            current.onClick().run();
                        }
                    });
            } else {
                y = addDynamicButton(y,
                    () -> latestControl(index, control).label(),
                    () -> latestControl(index, control).enabled(),
                    () -> latestControl(index, control).onClick().run(),
                    control.onRightClick() != null
                        ? () -> {
                            TrackerDetailSettings.Button current = latestControl(index, control);
                            if (current.onRightClick() != null) {
                                current.onRightClick().run();
                            }
                        }
                        : null);
                y += UiTheme.GAP;
            }
        }
        contentHeight = y;
    }

    private TrackerDetailSettings.Button latestControl(int index, TrackerDetailSettings.Button fallback) {
        if (overlay == null) {
            return fallback;
        }
        List<TrackerDetailSettings.Button> current = TrackerDetailSettings.buttons(overlay, returnTo);
        if (index >= 0 && index < current.size()) {
            return current.get(index);
        }
        return fallback;
    }

    private static String overlayTypeLabel(OverlayType type) {
        return switch (type) {
            case CUSTOM -> "Bild-Overlay";
            case BLACK -> "Schwarzes Overlay";
            case NONE -> "Kein Hintergrund";
        };
    }

    private static OverlayType nextOverlayType(OverlayType type) {
        return switch (type) {
            case CUSTOM -> OverlayType.BLACK;
            case BLACK -> OverlayType.NONE;
            case NONE -> OverlayType.CUSTOM;
        };
    }

    public static boolean supports(DraggableOverlay overlay) {
        return overlay instanceof ClipboardDraggableOverlay
            || overlay instanceof MaterialTrackerDraggableOverlay
            || overlay instanceof KillsUtilityDraggableOverlay
            || TrackerDetailSettings.supports(overlay);
    }
}
