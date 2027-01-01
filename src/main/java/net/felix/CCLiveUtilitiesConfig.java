package net.felix;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.isxander.yacl3.api.*;
import dev.isxander.yacl3.api.controller.*;
import dev.isxander.yacl3.config.v2.api.ConfigClassHandler;
import dev.isxander.yacl3.config.v2.api.ConfigField;
import dev.isxander.yacl3.config.v2.api.ConfigSerializer;
import dev.isxander.yacl3.config.v2.api.FieldAccess;
import dev.isxander.yacl3.config.v2.api.SerialEntry;
import dev.isxander.yacl3.config.v2.api.serializer.GsonConfigSerializerBuilder;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.felix.utilities.Aincraft.cointracker.CoinTrackerDisplayMode;
import net.felix.utilities.Aincraft.materials.tracker.MaterialTrackerDisplayMode;
import net.felix.utilities.DragOverlay.editor.F6ButtonPlace;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockLink;
import net.felix.utilities.DragOverlay.editor.F6TransparencyPreview;
import net.felix.utilities.DragOverlay.OverlayType;
import net.felix.utilities.Farmworld.collections.tracker.ResourceTrackerDisplayMode;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Other.util.JsonConfigFiles;
import net.felix.utilities.Overall.searchbar.ItemDisplayMode;
import net.felix.utilities.Town.schmied.SchmiedItemDisplayMode;
import net.felix.utilities.Overall.eventsound.ui.EventSoundListScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class CCLiveUtilitiesConfig {
    public static final ConfigClassHandler<CCLiveUtilitiesConfig> HANDLER = ConfigClassHandler.createBuilder(CCLiveUtilitiesConfig.class)
            .id(Identifier.fromNamespaceAndPath(CCLiveUtilities.MOD_ID, "config"))
            .serializer(config -> new CrashSafeSerializer<>(config, configFile(), GsonConfigSerializerBuilder.create(config)
                    .setPath(configFile())
                    .build()))
            .build();

    private static java.nio.file.Path configFile() {
        return CCLiveUtilities.getConfigDir().resolve("cclive-utilities").resolve("cclive-utilities.json");
    }

    /** YACL writes the file in place; this adds the backup on load and the forced write after each save. */
    private static final class CrashSafeSerializer<T> extends ConfigSerializer<T> {
        private final java.nio.file.Path file;
        private final ConfigSerializer<T> yacl;

        CrashSafeSerializer(ConfigClassHandler<T> config, java.nio.file.Path file, ConfigSerializer<T> yacl) {
            super(config);
            this.file = file;
            this.yacl = yacl;
        }

        @Override
        public void save() {
            yacl.save();
            try {
                JsonConfigFiles.saveLater(file, java.nio.file.Files.readString(file));
            } catch (java.io.IOException e) {
                System.err.println("❌ [CCLiveUtilities] Einstellungen nicht gesichert: " + e.getMessage());
            }
        }

        @Override
        public LoadResult loadSafely(java.util.Map<ConfigField<?>, FieldAccess<?>> fields) {
            JsonConfigFiles.readObject(file);
            return yacl.loadSafely(fields);
        }
    }
    
    /**
     * Löscht die Config-Datei und schreibt sie mit den Standardwerten neu.
     */
    public static boolean resetToDefaults() {
        try {
            CCLiveUtilitiesConfig fresh = new CCLiveUtilitiesConfig();
            CCLiveUtilitiesConfig live = HANDLER.instance();
            for (java.lang.reflect.Field field : CCLiveUtilitiesConfig.class.getDeclaredFields()) {
                if (!field.isAnnotationPresent(SerialEntry.class)) {
                    continue;
                }
                field.setAccessible(true);
                field.set(live, field.get(fresh));
            }
            java.nio.file.Path configPath = CCLiveUtilities.getConfigDir()
                    .resolve("cclive-utilities")
                    .resolve("cclive-utilities.json");
            java.nio.file.Files.deleteIfExists(configPath);
            HANDLER.save();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // Migration: Verschiebe alte Config-Datei von config/ nach config/cclive-utilities/
    public static void migrateConfigLocation() {
        try {
            java.nio.file.Path oldConfigPath = CCLiveUtilities.getConfigDir().resolve("cclive-utilities.json");
            java.nio.file.Path newConfigDir = CCLiveUtilities.getConfigDir().resolve("cclive-utilities");
            java.nio.file.Path newConfigPath = newConfigDir.resolve("cclive-utilities.json");
            
            // Erstelle neuen Ordner falls nicht vorhanden
            if (!java.nio.file.Files.exists(newConfigDir)) {
                java.nio.file.Files.createDirectories(newConfigDir);
            }
            
            // Verschiebe alte Datei falls vorhanden und neue noch nicht existiert
            if (java.nio.file.Files.exists(oldConfigPath) && !java.nio.file.Files.exists(newConfigPath)) {
                java.nio.file.Files.move(oldConfigPath, newConfigPath);
            }
        } catch (Exception e) {
            // Silent error handling
        }
    }
    
    // Migration von String zu Enum
    public static void migrateOverlayType() {
        CCLiveUtilitiesConfig config = HANDLER.instance();
        if (config.equipmentDisplayOverlayTypeString != null && !config.equipmentDisplayOverlayTypeString.isEmpty()) {
            // Migriere von String zu Enum
            if ("Bild-Overlays".equals(config.equipmentDisplayOverlayTypeString)) {
                config.equipmentDisplayOverlayType = OverlayType.CUSTOM;
            } else if ("Schwarze Overlays".equals(config.equipmentDisplayOverlayTypeString)) {
                config.equipmentDisplayOverlayType = OverlayType.BLACK;
            } else if ("Kein Hintergrund".equals(config.equipmentDisplayOverlayTypeString)) {
                config.equipmentDisplayOverlayType = OverlayType.NONE;
            } else {
                config.equipmentDisplayOverlayType = OverlayType.CUSTOM; // Standardwert
            }
            // Lösche den alten String-Wert
            config.equipmentDisplayOverlayTypeString = null;
            // Speichere die migrierte Konfiguration
            HANDLER.save();
        }
        
        // Migration für Blueprint Viewer Overlay-Typ (nur wenn noch auf Standardwert)
        if (config.blueprintViewerOverlayType == OverlayType.CUSTOM) {
            if (config.blueprintViewerShowBackground) {
                config.blueprintViewerOverlayType = OverlayType.CUSTOM; // true = CUSTOM (Bild-Overlay)
            } else {
                config.blueprintViewerOverlayType = OverlayType.NONE; // false = NONE (Kein Hintergrund)
            }
        }
        // blueprintViewerShowBackground wird für Abwärtskompatibilität beibehalten
        
        // Migration für Karten Overlay-Typ (nur wenn noch auf Standardwert)
        if (config.cardOverlayType == OverlayType.CUSTOM) {
            if (config.cardShowBackground) {
                config.cardOverlayType = OverlayType.CUSTOM; // true = CUSTOM (Bild-Overlay)
            } else {
                config.cardOverlayType = OverlayType.NONE; // false = NONE (Kein Hintergrund)
            }
        }
        // cardShowBackground wird für Abwärtskompatibilität beibehalten
        
        // Migration für Statuen Overlay-Typ (nur wenn noch auf Standardwert)
        if (config.statueOverlayType == OverlayType.CUSTOM) {
            if (config.statueShowBackground) {
                config.statueOverlayType = OverlayType.CUSTOM; // true = CUSTOM (Bild-Overlay)
            } else {
                config.statueOverlayType = OverlayType.NONE; // false = NONE (Kein Hintergrund)
            }
        }
        // statueShowBackground wird für Abwärtskompatibilität beibehalten
        
        // Migration für hoverStatsChosenStat von String zu Enum
        if (config.hoverStatsChosenStatString != null && !config.hoverStatsChosenStatString.isEmpty()) {
            config.hoverStatsChosenStat = net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType.fromString(config.hoverStatsChosenStatString);
            config.hoverStatsChosenStatString = null;
            HANDLER.save();
        }
    }

    /**
     * Konvertiert blueprintViewerY von Prozent (0–100) auf Pixel, falls noch nicht migriert.
     */
    public static void migrateBlueprintViewerYToPixels() {
        CCLiveUtilitiesConfig config = HANDLER.instance();
        if (config.blueprintViewerYStoredAsPixels) {
            return;
        }
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }
        int screenHeight = client.getWindow().getGuiScaledHeight();
        config.blueprintViewerY = screenHeight * config.blueprintViewerY / 100;
        config.blueprintViewerYStoredAsPixels = true;
        HANDLER.save();
    }
    
    /**
     * Migriert Config-Felder: Fügt fehlende Felder mit Default-Werten hinzu
     * Dies stellt sicher, dass bei Updates neue Felder automatisch zur Config hinzugefügt werden
     */
    /**
     * Benennt gespeicherte Config-Keys von tabInfo/showTabInfo zu npcAlerts/showNpcAlerts um.
     */
    public static void migrateTabInfoToNpcAlerts() {
        try {
            JsonObject raw = readRawConfigJson();
            if (raw == null) {
                return;
            }
            boolean changed = false;
            java.util.List<String> keys = new java.util.ArrayList<>(raw.keySet());
            for (String key : keys) {
                String newKey = null;
                if (key.startsWith("showTabInfo")) {
                    newKey = "showNpcAlerts" + key.substring("showTabInfo".length());
                } else if (key.startsWith("tabInfo")) {
                    newKey = "npcAlerts" + key.substring("tabInfo".length());
                }
                if (newKey != null) {
                    if (!raw.has(newKey)) {
                        raw.add(newKey, raw.get(key));
                    }
                    raw.remove(key);
                    changed = true;
                }
            }
            if (changed) {
                writeRawConfigJson(raw);
                HANDLER.load();
            }
        } catch (Exception ignored) {
        }
    }

    /** Übernimmt alten Opt-out-Schalter {@code trackerActivityEnabled} → {@code dataTrackingEnabled}. */
    public static void migrateTrackerActivityToDataTracking() {
        try {
            JsonObject raw = readRawConfigJson();
            if (raw == null) {
                return;
            }
            boolean changed = false;
            if (raw.has("trackerActivityEnabled")) {
                if (!raw.has("dataTrackingEnabled") || raw.get("dataTrackingEnabled").isJsonNull()) {
                    raw.add("dataTrackingEnabled", raw.get("trackerActivityEnabled"));
                }
                raw.remove("trackerActivityEnabled");
                changed = true;
            }
            if (changed) {
                writeRawConfigJson(raw);
                HANDLER.load();
            }
        } catch (Exception ignored) {
        }
    }

    private static void writeRawConfigJson(JsonObject raw) throws java.io.IOException {
        com.google.gson.Gson gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
        JsonConfigFiles.writeDurably(configFile(), gson.toJson(raw));
    }

    public static void migrateConfigFields() {
        migrateTabInfoToNpcAlerts();
        migrateTrackerActivityToDataTracking();
        boolean configChanged = false;
        try {
            CCLiveUtilitiesConfig loadedConfig = HANDLER.instance();
            CCLiveUtilitiesConfig defaultConfig = new CCLiveUtilitiesConfig(); // Neue Instanz = alle Default-Werte
            JsonObject rawConfig = readRawConfigJson();
            if (rawConfig != null) {
                // Durchlaufe alle Felder der Config-Klasse
                java.lang.reflect.Field[] fields = CCLiveUtilitiesConfig.class.getDeclaredFields();
                for (java.lang.reflect.Field field : fields) {
                    // Prüfe ob das Feld mit @SerialEntry annotiert ist
                    if (field.isAnnotationPresent(SerialEntry.class)) {
                        field.setAccessible(true);

                        try {
                            Object defaultValue = field.get(defaultConfig);
                            String fieldName = field.getName();

                            // Nur migrieren, wenn das Feld in der Datei fehlt oder null ist
                            boolean missingInFile = !rawConfig.has(fieldName) || rawConfig.get(fieldName).isJsonNull();
                            if (missingInFile && defaultValue != null) {
                                field.set(loadedConfig, defaultValue);
                                configChanged = true;
                            }
                        } catch (IllegalAccessException e) {
                            // Feld konnte nicht gelesen/geschrieben werden, überspringe
                        }
                    }
                }
            }

            if (repairOverlayFlagDesync(loadedConfig)) {
                configChanged = true;
            }
            if (restoreClipboardTimeFlag(loadedConfig, rawConfig)) {
                configChanged = true;
            }
            if (net.felix.utilities.DragOverlay.dock.OverlayDockStore.sanitizePersisted()) {
                configChanged = true;
            }

            // Speichere Config nur wenn Änderungen vorgenommen wurden
            if (configChanged) {
                HANDLER.save();
            }
        } catch (Exception e) {
            // Silent error handling - Migration schlägt fehl, aber Mod funktioniert weiter
        }
    }

    /**
     * Der Merge hat die Restzeit unter einem zweiten Schalter abgelegt.
     * Fehlt der neue Eintrag, bleibt der bereits gespeicherte Schalter gültig.
     */
    private static boolean restoreClipboardTimeFlag(CCLiveUtilitiesConfig loaded, JsonObject raw) {
        if (loaded == null || raw == null) {
            return false;
        }
        boolean hasApprox = raw.has("clipboardApproxTimeEnabled") && !raw.get("clipboardApproxTimeEnabled").isJsonNull();
        if (hasApprox) {
            return false;
        }
        if (!raw.has("clipboardShowTargetTime") || raw.get("clipboardShowTargetTime").isJsonNull()) {
            return false;
        }
        boolean saved = raw.get("clipboardShowTargetTime").getAsBoolean();
        loaded.clipboardApproxTimeEnabled = saved;
        loaded.clipboardShowTargetTime = saved;
        return true;
    }

    /**
     * Repariert aus dem Sync geratene *Enabled / show*-Flags, die Overlays im Picker
     * dauerhaft deaktiviert erscheinen lassen (bis die Config gelöscht wird).
     */
    private static boolean repairOverlayFlagDesync(CCLiveUtilitiesConfig c) {
        boolean changed = false;
        changed |= alignBoolPair(v -> c.bossHPEnabled = v, () -> c.bossHPEnabled,
                v -> c.showBossHP = v, () -> c.showBossHP);
        changed |= alignBoolPair(v -> c.factoryLevelEnabled = v, () -> c.factoryLevelEnabled,
                v -> c.showFactoryLevel = v, () -> c.showFactoryLevel);
        changed |= alignBoolPair(v -> c.materialTrackerEnabled = v, () -> c.materialTrackerEnabled,
                v -> c.showMaterialTracker = v, () -> c.showMaterialTracker);
        changed |= alignBoolPair(v -> c.killsUtilityEnabled = v, () -> c.killsUtilityEnabled,
                v -> c.showKillsUtility = v, () -> c.showKillsUtility);
        changed |= alignBoolPair(v -> c.coinTrackerEnabled = v, () -> c.coinTrackerEnabled,
                v -> c.showCoinTracker = v, () -> c.showCoinTracker);
        changed |= alignBoolPair(v -> c.clipboardEnabled = v, () -> c.clipboardEnabled,
                v -> c.showClipboard = v, () -> c.showClipboard);
        changed |= alignBoolPair(v -> c.aspectOverlayEnabled = v, () -> c.aspectOverlayEnabled,
                v -> c.showAspectOverlay = v, () -> c.showAspectOverlay);
        changed |= alignBoolPair(v -> c.hideWrongClassEnabled = v, () -> c.hideWrongClassEnabled,
                v -> c.showHideWrongClassButton = v, () -> c.showHideWrongClassButton);
        changed |= alignBoolPair(v -> c.cardEnabled = v, () -> c.cardEnabled,
                v -> c.showCard = v, () -> c.showCard);
        changed |= alignBoolPair(v -> c.statueEnabled = v, () -> c.statueEnabled,
                v -> c.showStatue = v, () -> c.showStatue);
        changed |= alignBoolPair(v -> c.miningOverlayEnabled = v, () -> c.miningOverlayEnabled,
                v -> c.showMiningOverlay = v, () -> c.showMiningOverlay);
        changed |= alignBoolPair(v -> c.lumberjackOverlayEnabled = v, () -> c.lumberjackOverlayEnabled,
                v -> c.showLumberjackOverlay = v, () -> c.showLumberjackOverlay);

        // Parent-Flag für Karten/Statuen wiederherstellen
        boolean anyCardsStatues = c.cardEnabled || c.showCard || c.statueEnabled || c.showStatue;
        if (anyCardsStatues && !c.cardsStatuesEnabled) {
            c.cardsStatuesEnabled = true;
            changed = true;
        }

        // Mining/Lumberjack-Hauptflag vs. Kind-Flags
        boolean anyMiningChild = (c.miningOverlayEnabled && c.showMiningOverlay)
                || (c.lumberjackOverlayEnabled && c.showLumberjackOverlay);
        if (c.miningLumberjackOverlayEnabled && !anyMiningChild) {
            c.miningOverlayEnabled = true;
            c.showMiningOverlay = true;
            c.lumberjackOverlayEnabled = true;
            c.showLumberjackOverlay = true;
            changed = true;
        } else if (!c.miningLumberjackOverlayEnabled && anyMiningChild) {
            c.miningLumberjackOverlayEnabled = true;
            changed = true;
        }

        return changed;
    }

    private static boolean alignBoolPair(
            java.util.function.Consumer<Boolean> setA,
            java.util.function.BooleanSupplier getA,
            java.util.function.Consumer<Boolean> setB,
            java.util.function.BooleanSupplier getB) {
        boolean a = getA.getAsBoolean();
        boolean b = getB.getAsBoolean();
        if (a == b) {
            return false;
        }
        // OR: wenn eines an ist, beide an → Overlay wieder klickbar/aktivierbar
        boolean synced = a || b;
        setA.accept(synced);
        setB.accept(synced);
        return true;
    }

    /**
     * Liest die aktuelle Config-Datei als JsonObject, um fehlende Felder zu erkennen
     */
    private static JsonObject readRawConfigJson() {
        try {
            java.nio.file.Path configPath = CCLiveUtilities.getConfigDir()
                    .resolve("cclive-utilities")
                    .resolve("cclive-utilities.json");
            if (!java.nio.file.Files.exists(configPath)) {
                return null;
            }
            String content = java.nio.file.Files.readString(configPath);
            return JsonParser.parseString(content).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }
    
    // General Settings
    @SerialEntry
    public boolean enableMod = true;
    
    @SerialEntry
    public boolean showDebugInfo = false;
    
    @SerialEntry
    public boolean showPlayerNametagIcon = true; // Mod-Icon über Spielernamen anzeigen
    
    // Chat Settings
    @SerialEntry
    public boolean chatIconEnabled = true; // Chat-Icon hinter Spielernamen im Chat anzeigen

    /** Sichtbarkeit Default-Minecraft-Chat (persistiert). */
    @SerialEntry
    public boolean chatShowDefault = true;

    /** CCLive-Chat ist vom Modus-Besitzer verboten und bleibt aus. */
    @SerialEntry
    public boolean chatShowCCLive = false;

    /**
     * Schreibziel wenn beide Chats sichtbar sind: {@code "default"} oder {@code "cclive"}.
     * Standard: default.
     */
    @SerialEntry
    public String chatWriteMode = "default";

    /**
     * Zuletzt erkannte eigene Chat-Namensfarbe (0xRRGGBB).
     * 0xFFFFFF = unbekannt/weiß. Erstes Zeichen bei Gradient.
     */
    @SerialEntry
    public int ownChatNameColorRgb = 0xFFFFFF;

    /**
     * Eigene Chat-Namensfarben pro Buchstabe, Komma-getrennt ({@code #RRGGBB,#RRGGBB}).
     * Leer = nur {@link #ownChatNameColorRgb} verwenden.
     */
    @SerialEntry
    public String ownChatNameColors = "";
    
    // Leaderboard Settings
    @SerialEntry
    /** Opt-out: bei false keine Uploads an das CCLive-Backend (Register, Scores, Profil, Icon-Sync). Downloads bleiben erlaubt. */
    public boolean dataTrackingEnabled = true;

    /**
     * Zuletzt erfolgreich verarbeitete Season-ID für lokalen Progress-Reset.
     * Sentinel {@code -1} = noch nie verarbeitet (nicht als echte Season interpretieren).
     */
    @SerialEntry
    public int lastProcessedSeasonId = -1;

    /** Preseason-Status zur zuletzt verarbeiteten Season (nur gültig wenn lastProcessedSeasonId != -1). */
    @SerialEntry
    public boolean lastProcessedPreseason = false;

    /** ISO-8601-UTC Zeitpunkt des letzten lokalen Season-Resets (Diagnose); leer bis zum ersten Reset. */
    @SerialEntry
    public String lastSeasonResetAt = "";

    /**
     * Config-Schalter + Server-Gate (PlayLegend / Dev / Bypass-Spieler).
     * Für Feature-Rendering statt direktem {@code enableMod}-Zugriff verwenden.
     */
    public static boolean isModRuntimeEnabled() {
        return HANDLER.instance().enableMod
            && net.felix.utilities.Other.server.ServerConnectionGate.areFeaturesAllowed();
    }
    /**
     * Opt-in Datentracking + nur auf erlaubtem Server (PlayLegend) bzw. Dev.
     * Bypass-Spieler ohne erkannte PlayLegend-IP: Features an, Uploads aus.
     */
    public static boolean isDataTrackingEnabled() {
        return HANDLER.instance().dataTrackingEnabled
            && net.felix.utilities.Other.server.ServerConnectionGate.isDataUploadAllowed();
    }
    
    // Debug Settings
    @SerialEntry
    public boolean updateCheckerEnabled = true;
    
    @SerialEntry
    public int zeichenConfigVersion = 0; // Version der geladenen zeichen.json vom Server
    
    @SerialEntry
    public int itemsConfigVersion = 0; // Version der geladenen items.json vom Server
    
    @SerialEntry
    public int aincraftConfigVersion = 0; // Version der geladenen Aincraft.json vom Server
    
    @SerialEntry
    public int aspekteConfigVersion = 0; // Version der geladenen Aspekte.json vom Server
    
    @SerialEntry
    public int blueprintsConfigVersion = 0; // Version der geladenen blueprints.json vom Server
    
    @SerialEntry
    public int cardsstatuesConfigVersion = 0; // Version der geladenen CardsStatues.json vom Server
    
    @SerialEntry
    public int collectionsConfigVersion = 0; // Version der geladenen Collections.json vom Server
    
    @SerialEntry
    public int essenzConfigVersion = 0; // Version der geladenen Essenz.json vom Server
    
    @SerialEntry
    public int farmworldConfigVersion = 0; // Version der geladenen Farmworld.json vom Server
    
    @SerialEntry
    public int kitsConfigVersion = 0; // Version der geladenen Kits.json vom Server
    
    @SerialEntry
    public int mklevelConfigVersion = 0; // Version der geladenen MKLevel.json vom Server
    
    @SerialEntry
    public boolean blueprintDebugging = false;
    
    @SerialEntry
    public boolean leaderboardDebugging = false;

    @SerialEntry
    public boolean chatDebugging = false;

    @SerialEntry
    public boolean buildShareEnabled = true;

    /** Sentinel: Icon wird links oben am Container positioniert. */
    public static final int BUILD_SHARE_DEFAULT_X = -1;
    public static final int BUILD_SHARE_DEFAULT_Y = -1;

    @SerialEntry
    public int buildShareOverlayX = BUILD_SHARE_DEFAULT_X;

    @SerialEntry
    public int buildShareOverlayY = BUILD_SHARE_DEFAULT_Y;

    @SerialEntry
    public float buildShareOverlayScale = 1.0f;
    
    // Player Stats Debug Settings
    @SerialEntry
    public boolean playerStatsDebugging = false;
    
    @SerialEntry
    public boolean debugFunctionsEnabled = false; // Debug Funktionen aktivieren/deaktivieren

    @SerialEntry
    public boolean farmzoneDebugTracker = false; // Logs block changes and module sounds of the farm zone
    
    // Player Hover Stats Settings
    @SerialEntry
    public net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType hoverStatsChosenStat = net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType.PLAYTIME; // Stat die in Chat-Hover-Events angezeigt wird
    
    // Migration für hoverStatsChosenStat von String zu Enum
    @SerialEntry
    public String hoverStatsChosenStatString = null; // Für Migration (veraltet)

    // Equipment Display Settings
    @SerialEntry
    public boolean equipmentDisplayEnabled = true;
    
    @SerialEntry
    public boolean showEquipmentDisplay = true;
    
    @SerialEntry
    public Color equipmentDisplayTextColor = new Color(0xE6FFFFFF); // Textfarbe (etwas transparenter)
    
    @SerialEntry
    public Color equipmentDisplayHeaderColor = new Color(0xFFFFFF00); // Überschriftenfarbe (Gelb)
    
    @SerialEntry
    public int equipmentDisplayArmorX = 1; // X-Position der Rüstungsanzeige (optimiert)
    
    @SerialEntry
    public int equipmentDisplayArmorY = 382; // Y-Position der Rüstungsanzeige (Pixel vom unteren Rand, optimiert)
    
    // equipmentDisplayShowBackground wurde durch equipmentDisplayOverlayType ersetzt
    // true = CUSTOM/BLACK, false = NONE
    
    @SerialEntry
    public OverlayType equipmentDisplayOverlayType = OverlayType.CUSTOM; // CUSTOM = Bild-Overlays, BLACK = Schwarze Overlays
    
    // Migration von String zu Enum
    @SerialEntry
    public String equipmentDisplayOverlayTypeString = "Bild-Overlays"; // Für Migration von alten Konfigurationen

    // Karten und Statuen Overlay Type Settings
    @SerialEntry
    public OverlayType cardOverlayType = OverlayType.CUSTOM; // CUSTOM = Bild-Overlays, BLACK = Schwarze Overlays, NONE = Kein Hintergrund
    
    @SerialEntry
    public OverlayType statueOverlayType = OverlayType.CUSTOM; // CUSTOM = Bild-Overlays, BLACK = Schwarze Overlays, NONE = Kein Hintergrund
    
    // Migration von Boolean zu Enum für Karten und Statuen
    @SerialEntry
    public boolean cardShowBackground = true; // Schwarzer Hintergrund für Card Overlay (veraltet, wird durch cardOverlayType ersetzt)
    
    @SerialEntry
    public boolean statueShowBackground = true; // Schwarzer Hintergrund für Statue Overlay (veraltet, wird durch statueOverlayType ersetzt)

    // Kills Utility Settings
    @SerialEntry
    public boolean killsUtilityEnabled = true;
    
    @SerialEntry
    public boolean showKillsUtility = true;
    
    @SerialEntry
    public int killsUtilityX = 789; // X-Position der Kills-Anzeige (Pixel vom rechten Rand, optimiert)
    
    @SerialEntry
    public int killsUtilityY = 116; // Y-Position der Kills-Anzeige (Pixel vom oberen Rand, optimiert)
    
    @SerialEntry
    public Color killsUtilityHeaderColor = new Color(0xFFFFFF00); // Überschriftenfarbe (Gelb)
    
    @SerialEntry
    public Color killsUtilityTextColor = new Color(0xE6FFFFFF); // Textfarbe (Weiß mit Transparenz)
    
    @SerialEntry
    public boolean killsUtilityShowBackground = true; // Schwarzer Hintergrund für Kills Utility
    
    @SerialEntry
    public float killsUtilityScale = 1.0f; // Skalierung der Kills-Anzeige (0.5f bis 2.0f)
    
    @SerialEntry
    public boolean killsUtilityShowRequiredKills = true; // "Benötigte Kills" Zeile anzeigen
    
    @SerialEntry
    public boolean killsUtilityShowNextLevel = true; // "Nächste Ebene" Zeile anzeigen

    // Pricklet tracker settings
    @SerialEntry
    public boolean prickletTrackerEnabled = true;

    @SerialEntry
    public int prickletTrackerX = 734;

    @SerialEntry
    public int prickletTrackerY = 290;

    @SerialEntry
    public Color prickletTrackerHeaderColor = new Color(0xFFFFFF00);

    @SerialEntry
    public Color prickletTrackerTextColor = new Color(0xE6FFFFFF);

    @SerialEntry
    public boolean prickletTrackerShowBackground = true;

    @SerialEntry
    public float prickletTrackerScale = 1.0f;

    @SerialEntry
    public RateDisplayUnit prickletTrackerRateUnit = RateDisplayUnit.PER_HOUR;

    @SerialEntry
    public boolean prickletSlotsEnabled = true; // rarity background and element icon in menus

    @SerialEntry
    public boolean prickletTooltipEnabled = true; // compact Pricklet tooltip with wrapped lines

    // Shred tracker settings
    @SerialEntry
    public boolean shredTrackerEnabled = true;

    @SerialEntry
    public int shredTrackerX = 734;

    @SerialEntry
    public int shredTrackerY = 210;

    @SerialEntry
    public Color shredTrackerHeaderColor = new Color(0xFFFFFF00);

    @SerialEntry
    public Color shredTrackerTextColor = new Color(0xE6FFFFFF);

    @SerialEntry
    public boolean shredTrackerShowBackground = true;

    @SerialEntry
    public float shredTrackerScale = 1.0f;

    @SerialEntry
    public RateDisplayUnit shredTrackerRateUnit = RateDisplayUnit.PER_MINUTE;

    // Coin Tracker Settings
    @SerialEntry
    public boolean coinTrackerEnabled = true;

    @SerialEntry
    public boolean showCoinTracker = true;

    @SerialEntry
    public int coinTrackerX = 734;

    @SerialEntry
    public int coinTrackerY = 286;

    @SerialEntry
    public Color coinTrackerHeaderColor = new Color(0xFFFFFF00);

    @SerialEntry
    public Color coinTrackerTextColor = new Color(0xE6FFFFFF);

    @SerialEntry
    public boolean coinTrackerShowBackground = true;

    @SerialEntry
    public float coinTrackerScale = 1.0f;

    /** Rangliste im Spielerinventar. Die Position bleibt am Inventar, nur Größe und Sichtbarkeit sind frei. */
    @SerialEntry
    public boolean leaderboardVisible = true;

    @SerialEntry
    public float leaderboardScale = net.felix.Community.leaderboards.panel.LeaderboardInventoryOverlay.DEFAULT_SCALE;

    @SerialEntry
    public CoinTrackerDisplayMode coinTrackerDisplayMode = CoinTrackerDisplayMode.OVERLAY;


    /** Rate im Amboss-Lager, im Sammler und in der Clipboard-Zeit. */
    @SerialEntry
    public boolean ambossRateEnabled = false;

    /** Rate im Schmelzofen-Lager, im Sammler und in der Clipboard-Zeit. */
    @SerialEntry
    public boolean ofenRateEnabled = false;

    /** Anzeige der Amboss- und Ofen-Rate. Intern bleibt die Rechnung pro Minute. */
    @SerialEntry
    public RateDisplayUnit ambossOfenRateUnit = RateDisplayUnit.PER_MINUTE;

    // Schmied Tracker Settings
    @SerialEntry
    public boolean schmiedTrackerEnabled = true;

    /** Einmalig: die frühere Standardtaste F7 der Schmied-Rahmen wird gelöst. */
    @SerialEntry
    public boolean schmiedFramesF7Released = false;

    /** 0 = vollständig dunkel, 100 = vollständig durchsichtig. 87 entspricht dem bisherigen Alpha 0x20 am nächsten. */
    @SerialEntry
    public int f6MenuBackgroundTransparency = 87;

    @SerialEntry
    public F6ButtonPlace f6ButtonPlace = F6ButtonPlace.TOP;

    /** Commander (Command-Palette) aktivieren oder deaktivieren. */
    @SerialEntry
    public boolean commanderEnabled = true;

    /** Magnetisches Andocken. Aus heißt: keine neuen Kanten, gespeicherte bleiben aktiv. */
    @SerialEntry
    public boolean overlayMagnetEnabled = true;

    @SerialEntry
    public List<OverlayDockLink> overlayDockLinks = new ArrayList<>();

    /** Modsprache, gesetzt durch die PlayLegend-Systemmeldung. {@code de} oder {@code en}. */
    @SerialEntry
    public String modLanguage = "de";
    
    @SerialEntry
    public boolean showSchmiedTracker = true;
    
    @SerialEntry
    public boolean showMaterialTooltips = true; // Material tooltips in hover events
    
    @SerialEntry
    public boolean showSchmiedezustaendeInAusrüstungsMenü = true; // Schmiedezustände in Ausrüstungs-Menüs anzeigen
    
    // Informationen Utility Settings
    @SerialEntry
    public boolean informationenUtilityEnabled = true; // Informationen Utility aktivieren
    
    @SerialEntry
    public boolean showEbenenInSpecialInventory = true; // Ebenen in speziellem Inventar "㬉" anzeigen

    @SerialEntry
    public boolean moblexiconHpEnabled = true; // HP-Anzeige im Moblexicon

    @SerialEntry
    public boolean moblexiconCardsStatuesInfoEnabled = true; // Karten/Statuen-Effektinfo im Moblexicon
    
    @SerialEntry
    public boolean showEbenenInNormalInventories = true; // Ebenen in normalen Inventaren anzeigen
    
    @SerialEntry
    public boolean showWaveDisplay = true; // Wellen-Anzeige bei Essenzen aktivieren
    
    @SerialEntry
    public boolean showBlueprintFloorNumber = true; // Ebenen-Nummer bei Bauplänen anzeigen
    
    @SerialEntry
    public boolean showItemViewer = true; // Item Viewer anzeigen

    @SerialEntry
    public String itemViewerMaxSlots = "360"; // Maximale Slot-Anzahl im Item Viewer (Textfeld)

    /** Standard und Fallback für {@link #itemViewerMaxSlots}. */
    public static final int DEFAULT_ITEM_VIEWER_MAX_SLOTS = 360;

    public static int getItemViewerMaxSlots() {
        try {
            int value = Integer.parseInt(HANDLER.instance().itemViewerMaxSlots.trim());
            return Math.max(1, value);
        } catch (NumberFormatException ignored) {
            return DEFAULT_ITEM_VIEWER_MAX_SLOTS;
        }
    }
    
    // Farmwelt Settings
    @SerialEntry
    public boolean showModuleInformation = true; // Informationen für Module anzeigen
    
    @SerialEntry
    public boolean showLicenseInformation = true; // Informationen für Lizenzen anzeigen
    
    @SerialEntry
    public boolean miningLumberjackOverlayEnabled = true; // Holzfäller / Bergbau Overlay ein/aus

    @SerialEntry
    public ResourceTrackerDisplayMode resourceTrackerDisplayMode = ResourceTrackerDisplayMode.OVERLAY;

    @SerialEntry
    public boolean resourceTrackerRateEnabled = false;

    // Mining & Lumberjack Overlay Settings
    @SerialEntry
    public boolean miningOverlayEnabled = true; // Bergbau Overlay aktivieren
    
    @SerialEntry
    public boolean showMiningOverlay = true; // Bergbau Overlay anzeigen
    
    @SerialEntry
    public int miningOverlayX = 0; // X-Position des Bergbau Overlays (am linken Bildschirmrand)
    
    @SerialEntry
    public int miningOverlayY = 109; // Y-Position des Bergbau Overlays (mittig am linken Rand)
    
    @SerialEntry
    public boolean miningOverlayShowBackground = true; // Schwarzer Hintergrund für Bergbau Overlay
    
    @SerialEntry
    public boolean lumberjackOverlayEnabled = true; // Holzfäller Overlay aktivieren
    
    @SerialEntry
    public boolean showLumberjackOverlay = true; // Holzfäller Overlay anzeigen
    
    @SerialEntry
    public int lumberjackOverlayX = 10; // X-Position des Holzfäller Overlays
    
    @SerialEntry
    public int lumberjackOverlayY = 100; // Y-Position des Holzfäller Overlays
    
    @SerialEntry
    public boolean lumberjackOverlayShowBackground = true; // Schwarzer Hintergrund für Holzfäller Overlay
    
    @SerialEntry
    public float miningLumberjackOverlayScale = 1.0f; // Skalierung der Mining/Holzfäller Overlays

    

    
    @SerialEntry
    public int schmiedTrackerX = 5; // X-Position des Schmied Trackers (optimiert)
    
    @SerialEntry
    public int schmiedTrackerY = 100; // Y-Position des Schmied Trackers (optimiert)
    
    @SerialEntry
    public boolean schmiedTrackerShowBackground = true; // Schwarzer Hintergrund für Schmied Tracker
    
    @SerialEntry
    public net.felix.utilities.Town.schmied.SchmiedItemDisplayMode schmiedTrackerItemDisplayMode = net.felix.utilities.Town.schmied.SchmiedItemDisplayMode.BORDER; // Anzeigemodus für Schmied-Items (Rahmen oder Hintergrund)
    
    @SerialEntry
    public boolean hideUncraftableEnabled = true; // Hide Uncraftable Button aktiviert
    
    @SerialEntry
    public boolean hideUncraftableUseUnicodeDetection = true; // Unicode-Zeichen Erkennung für Crafting-Status
    

    
    @SerialEntry
    public boolean hideUncraftableUseImprovedDetection = true; // Verbesserte Unicode-Erkennung
    
    @SerialEntry
    public boolean hideUncraftableUseAlternativeAnalysis = true; // Alternative Analyse-Methode
    
    @SerialEntry
    public int hideUncraftableButtonX = -195; // X-Position des Hide Uncraftable Buttons (Offset)
    
    @SerialEntry
    public int hideUncraftableButtonY = 103; // Y-Position des Hide Uncraftable Buttons (Offset)
    
    @SerialEntry
    public float hideUncraftableButtonScale = 1.0f; // Skalierung des Hide Uncraftable Buttons
    
    @SerialEntry
    public boolean hideWrongClassEnabled = true; // Hide Wrong Class Button aktiviert
    
    @SerialEntry
    public boolean showHideWrongClassButton = true; // Hide Wrong Class Button anzeigen/ausblenden
    
    @SerialEntry
    public int hideWrongClassButtonX = -195; // X-Position des Hide Wrong Class Buttons (Offset)
    
    @SerialEntry
    public int hideWrongClassButtonY = 126; // Y-Position des Hide Wrong Class Buttons (Offset)
    
    @SerialEntry
    public float hideWrongClassButtonScale = 1.0f; // Skalierung des Hide Wrong Class Buttons
    
    // Kit Filter Button Positions
    @SerialEntry
    public int kitFilterButton1X = -215; // X-Position des Kit Filter Button 1 (Offset)
    
    @SerialEntry
    public int kitFilterButton1Y = 119; // Y-Position des Kit Filter Button 1 (Offset)
    
    @SerialEntry
    public float kitFilterButton1Scale = 1.0f; // Skalierung des Kit Filter Button 1
    
    @SerialEntry
    public int kitFilterButton2X = -215; // X-Position des Kit Filter Button 2 (Offset)
    
    @SerialEntry
    public int kitFilterButton2Y = 117; // Y-Position des Kit Filter Button 2 (Offset)
    
    @SerialEntry
    public float kitFilterButton2Scale = 1.0f; // Skalierung des Kit Filter Button 2
    
    @SerialEntry
    public int kitFilterButton3X = -215; // X-Position des Kit Filter Button 3 (Offset)
    
    @SerialEntry
    public int kitFilterButton3Y = 115; // Y-Position des Kit Filter Button 3 (Offset)
    
    @SerialEntry
    public float kitFilterButton3Scale = 1.0f; // Skalierung des Kit Filter Button 3
    
    // Kit Filter Button Selections (persistent)
    @SerialEntry
    public String kitFilterButton1KitType = ""; // Kit-Typ für Button 1 (z.B. "MÜNZ_KIT")
    
    @SerialEntry
    public int kitFilterButton1Level = 1; // Level für Button 1 (1-7)
    
    @SerialEntry
    public String kitFilterButton1CustomKitId = ""; // Eigene Kit-ID für Button 1
    
    @SerialEntry
    public boolean kitFilterButton1NeuKit = false; // Neu-Tab Kit für Button 1
    
    @SerialEntry
    public String kitFilterButton2KitType = ""; // Kit-Typ für Button 2
    
    @SerialEntry
    public int kitFilterButton2Level = 1; // Level für Button 2 (1-7)
    
    @SerialEntry
    public String kitFilterButton2CustomKitId = ""; // Eigene Kit-ID für Button 2
    
    @SerialEntry
    public boolean kitFilterButton2NeuKit = false; // Neu-Tab Kit für Button 2
    
    @SerialEntry
    public String kitFilterButton3KitType = ""; // Kit-Typ für Button 3
    
    @SerialEntry
    public int kitFilterButton3Level = 1; // Level für Button 3 (1-7)
    
    @SerialEntry
    public String kitFilterButton3CustomKitId = ""; // Eigene Kit-ID für Button 3
    
    @SerialEntry
    public boolean kitFilterButton3NeuKit = false; // Neu-Tab Kit für Button 3
    
    @SerialEntry
    public boolean kitFilterButtonsEnabled = true; // Kit Filter Buttons ein-/ausblenden
    
    // Schmied Tracker - Individual Settings
    @SerialEntry
    public boolean frostgeschmiedetEnabled = true;
    
    @SerialEntry
    public Color frostgeschmiedetColor = new Color(0x0066FF); // Blau
    
    @SerialEntry
    public boolean lavageschmiedetEnabled = true;
    
    @SerialEntry
    public Color lavageschmiedetColor = new Color(0xcb0e0e); // Rot
    
    @SerialEntry
    public boolean titangeschmiedetEnabled = true;
    
    @SerialEntry
    public Color titangeschmiedetColor = new Color(0x0FD456); // Grün
    
    @SerialEntry
    public boolean drachengeschmiedetEnabled = true;
    
    @SerialEntry
    public Color drachengeschmiedetColor = new Color(0xFF6600); // Orange
    
    @SerialEntry
    public boolean daemonengeschmiedetEnabled = true;
    
    @SerialEntry
    public Color daemonengeschmiedetColor = new Color(0xcf22c9); // Lila
    
    @SerialEntry
    public boolean blitzgeschmiedetEnabled = true;
    
    @SerialEntry
    public Color blitzgeschmiedetColor = new Color(0xFFD700); // Gold
    
    @SerialEntry
    public boolean smithingAuraEnabled = true; // Slot decoration and item aura by smithing state

    @SerialEntry
    public int smithingAuraIntensity = 100; // Percent: item contour and aura

    @SerialEntry
    public int smithingSlotIntensity = 100; // Percent: slot decoration and particles

    @SerialEntry
    public boolean smithingAuraArmorEnabled = true; // Aura around worn armor

    @SerialEntry
    public boolean smithingAuraOthersEnabled = false; // Aura on other players, costs FPS

    @SerialEntry
    public boolean smithingAuraHandEnabled = true; // Aura around items held in the hand

    @SerialEntry
    public boolean sternengeschmiedetEnabled = true;
    
    @SerialEntry
    public boolean sternengeschmiedetRainbow = true; // Regenbogen-Animation
    
    @SerialEntry
    public Color sternengeschmiedetColor = new Color(0xFF00FF); // Normale Farbe (wenn Regenbogen aus)

    @SerialEntry
    public boolean fragmentDropAnimationEnabled = true; // Totem animation with prismarine shard on fragment drop

    @SerialEntry
    public boolean starforgedAnimationEnabled = true; // Big HUD + particle animation on the smithing state "Sternengeschmiedet"

    @SerialEntry
    public boolean statisticsTabEnabled = true; // Master toggle for CC statistics screen

    @SerialEntry
    public boolean ccStatisticsReplaceVanilla = true; // Replace PauseScreen stats button with CC statistics screen

    @SerialEntry
    public boolean itemViewerCraftCount = true; // Number of crafts in the Item Viewer tooltip

    // Material Tracker Settings
    @SerialEntry
    public boolean materialTrackerEnabled = true;
    
    @SerialEntry
    public boolean showMaterialTracker = true;
    
    @SerialEntry
    public int materialTrackerX = 0; // Pixel vom rechten Rand (optimiert)
    
    @SerialEntry
    public int materialTrackerY = 43; // Pixel vom oberen Rand (optimiert)
    
    @SerialEntry
    public boolean materialTrackerShowBackground = true; // Schwarzer Hintergrund für Material Tracker (veraltet, wird durch materialTrackerOverlayType ersetzt)
    
    @SerialEntry
    public boolean materialTrackerUseTexture = true; // Verwende Textur-Hintergrund statt farbigen Hintergrund
    
    @SerialEntry
    public float materialTrackerScale = 1.0f; // Skalierung der Material Tracker-Anzeige (0.5f bis 2.0f)
    
    @SerialEntry
    public OverlayType materialTrackerOverlayType = OverlayType.CUSTOM; // Overlay-Typ für Material Tracker

    @SerialEntry
    public MaterialTrackerDisplayMode materialTrackerDisplayMode = MaterialTrackerDisplayMode.OVERLAY;

    @SerialEntry
    public boolean materialTrackerRateEnabled = false;

    @SerialEntry
    public RateDisplayUnit materialTrackerRateUnit = RateDisplayUnit.PER_MINUTE;

    @SerialEntry
    public RateDisplayUnit resourceTrackerRateUnit = RateDisplayUnit.PER_MINUTE;

    @SerialEntry
    public RateDisplayUnit coinTrackerRateUnit = RateDisplayUnit.PER_MINUTE;

    @SerialEntry
    public RateDisplayUnit killsUtilityRateUnit = RateDisplayUnit.PER_MINUTE;

    @SerialEntry
    public RateDisplayUnit miningLumberjackRateUnit = RateDisplayUnit.PER_MINUTE;

    // Collection Overlay Settings
    @SerialEntry
    public boolean showCollectionOverlay = true;
    
    @SerialEntry
    public int collectionOverlayX = 10; // X-Position des Collection Overlays
    
    @SerialEntry
    public int collectionOverlayY = 10; // Y-Position des Collection Overlays
    
    @SerialEntry
    public float collectionOverlayScale = 1.0f; // Skalierung des Collection Overlays (0.1f bis 5.0f)
    
    @SerialEntry
    public Color collectionOverlayHeaderColor = new Color(0xFFFFFF00); // Überschriftenfarbe (Gelb)
    
    @SerialEntry
    public Color collectionOverlayTextColor = new Color(0xFFFFFFFF); // Textfarbe (Weiß)

    @SerialEntry
    public boolean collectionOverlayShowBlocksNeeded = true; // Benötigte Blöcke anzeigen

    @SerialEntry
    public boolean collectionOverlayShowTimeToNext = true; // Zeit bis zur nächsten Collection anzeigen

    // Combat effects
    @SerialEntry
    public boolean combatEffectsEnabled = true;

    @SerialEntry
    public boolean combatPyrolysisEnabled = true;

    @SerialEntry
    public boolean combatSacrificeMobs = true;

    @SerialEntry
    public boolean combatCoinsEnabled = true;

    @SerialEntry
    public boolean combatMaterialsEnabled = true;

    @SerialEntry
    public boolean combatHideParticles = false;

    @SerialEntry
    public boolean combatMobBarsEnabled = true;

    @SerialEntry
    public boolean combatDamageNumbersEnabled = true;

    @SerialEntry
    public boolean combatDamageNumbersMerged = true;

    @SerialEntry
    public boolean combatDamageNumbersShort = true;

    @SerialEntry
    public boolean combatHitMarkerEnabled = true;

    @SerialEntry
    public boolean combatSacrificeEnabled = true;

    @SerialEntry
    public boolean combatSacrificeCounterEnabled = true;

    @SerialEntry
    public boolean combatMultiKillEnabled = true;

    @SerialEntry
    public boolean combatMeteorEnabled = true;

    @SerialEntry
    public boolean combatLightningEnabled = true;

    @SerialEntry
    public boolean combatCascadeEnabled = true;

    @SerialEntry
    public boolean combatSoundsEnabled = true;

    @SerialEntry
    public int combatVolume = 100; // Percent

    @SerialEntry
    public int combatEffectStrength = 100; // Percent

    // Farm zone HUD
    @SerialEntry
    public boolean farmzoneResourceBarEnabled = true;

    @SerialEntry
    public int farmzoneResourceBarX = -1; // -1 = below the souls

    @SerialEntry
    public int farmzoneResourceBarY = -1; // -1 = below the souls

    @SerialEntry
    public float farmzoneResourceBarScale = 1.0f;

    @SerialEntry
    public boolean farmzoneBlockFlightEnabled = true;

    @SerialEntry
    public boolean farmzoneBlockYieldEnabled = true;

    @SerialEntry
    public boolean farmzoneMultiBreakEffectEnabled = true;

    @SerialEntry
    public boolean farmzoneMultiBreakSoundEnabled = true;

    @SerialEntry
    public int farmzoneMultiBreakVolume = 100; // Percent

    @SerialEntry
    public int farmzoneMultiBreakStrength = 100; // Percent, 0 = minimal

    @SerialEntry
    public boolean farmzoneShockwavesEnabled = false;

    @SerialEntry
    public boolean farmzoneComboEnabled = true;

    // Clipboard Settings
    @SerialEntry
    public boolean clipboardEnabled = false;
    
    @SerialEntry
    public boolean showClipboard = false;
    
    @SerialEntry
    public int clipboardX = 10; // Pixel vom linken Rand (oben links)
    
    @SerialEntry
    public int clipboardY = 10; // Pixel vom oberen Rand (oben links)
    
    @SerialEntry
    public int clipboardWidth = 200; // Breite des Clipboard-Overlays
    
    @SerialEntry
    public int clipboardHeight = 300; // Höhe des Clipboard-Overlays
    
    @SerialEntry
    public float clipboardScale = 1.0f; // Skalierungsfaktor für das gesamte Clipboard-Overlay
    
    @SerialEntry
    public boolean clipboardShowBlueprintShopCosts = false; // Zeige Blueprint Shop Kosten an

    @SerialEntry
    public boolean clipboardShowTargetTime = false; // Gelbe Restzeit an offenen normalen Kosten

    @SerialEntry
    public int clipboardMaxCostLines = 0; // 0 = alle Kostenzeilen, sonst positive Obergrenze inkl. Shop
    
    @SerialEntry
    public int clipboardCurrentPage = 1; // Aktuelle Seite im Clipboard (1-basiert)
    
    @SerialEntry
    public int clipboardTotalPages = 1; // Gesamtanzahl der Seiten im Clipboard
    
    @SerialEntry
    public boolean clipboardMaterialSortEnabled = false; // Material-Sortierung nach Ebenen aktiviert
    
    @SerialEntry
    public boolean clipboardMaterialSortAscending = true; // Material-Sortierung aufsteigend (true) oder absteigend (false)
    
    @SerialEntry
    public boolean clipboardCostDisplayEnabled = false; // Kostenanzeige-Filterung aktiviert
    
    @SerialEntry
    public int clipboardCostDisplayMode = 1; // Kostenanzeige-Modus: 1 = ausblenden, 2 = ans Ende setzen
    
    @SerialEntry
    public boolean clipboardApproxTimeEnabled = false; // Ungefähre Restzeit hinter Materialien/Ressourcen anzeigen

    @SerialEntry
    public boolean clipboardHideEmpty = false; // Clipboard ausblenden, solange kein Bauplan sichtbar ist

    @SerialEntry
    public boolean clipboardHideCompletedBlueprints = false; // Vervollständigte Baupläne aus der Seitenauswahl nehmen

    @SerialEntry
    public int clipboardPage1Quantity = 1; // Herstellungsanzahl der Gesamtliste (Seite 1)

    @SerialEntry
    public List<ClipboardEntryData> clipboardEntries = new ArrayList<>(); // Gespeicherte Clipboard-Einträge
    
    /**
     * Datenklasse für persistente Clipboard-Einträge
     */
    public static class ClipboardEntryData {
        @SerialEntry
        public String blueprintName;
        
        @SerialEntry
        public int quantity;
        
        @SerialEntry
        public Integer clipboardId; // Optional: Interne ID für Baupläne mit doppelten Namen
        
        public ClipboardEntryData() {
            // Für Deserialisierung benötigt
        }
        
        public ClipboardEntryData(String blueprintName, int quantity) {
            this.blueprintName = blueprintName;
            this.quantity = quantity;
            this.clipboardId = null;
        }
        
        public ClipboardEntryData(String blueprintName, int quantity, Integer clipboardId) {
            this.blueprintName = blueprintName;
            this.quantity = quantity;
            this.clipboardId = clipboardId;
        }
    }

    // Modern tooltip settings
    @SerialEntry
    public boolean modernTooltipsEnabled = true; // Dark flat design for every tooltip

    @SerialEntry
    public boolean modernTooltipsSmoothFont = false; // Smooth font instead of the Minecraft font

    @SerialEntry
    public boolean modernTooltipsGear = true; // Compact layout for equipment and blueprints

    @SerialEntry
    public int modernTooltipsScale = 75; // Size in percent, snapped to whole screen pixels

    // Item marker settings
    @SerialEntry
    public boolean markEquippedItems = true; // Marks equipped items in the collections

    @SerialEntry
    public boolean markFullExperienceItems = true; // Marks items with 100% experience in the equipment selection

    @SerialEntry
    public boolean markUpgradableCrystals = true; // Marks power crystals whose upgrade costs are met

    // Search Bar Settings
    @SerialEntry
    public boolean searchBarEnabled = true;
    
    @SerialEntry
    public boolean showSearchBar = true;
    
    @SerialEntry
    public Color searchBarFrameColor = new Color(0xFFFF0000); // Rahmenfarbe (Rot)
    
    @SerialEntry
    public boolean searchBarShowBackground = true; // Schwarzer Hintergrund für Search Bar
    
    @SerialEntry
    public ItemDisplayMode searchBarItemDisplayMode = ItemDisplayMode.BORDER; // Anzeigemodus für gefilterte Items (Rahmen oder Hintergrund)
    
    // Boss HP Settings
    @SerialEntry
    public boolean bossHPEnabled = true;
    
    @SerialEntry
    public boolean showBossHP = true;
    
    @SerialEntry
    public int bossHPX = 854; // X-Position der Boss-HP Anzeige (optimiert)
    
    @SerialEntry
    public int bossHPY = 261; // Y-Position der Boss-HP Anzeige (optimiert)
    
    @SerialEntry
    public Color bossHPTextColor = new Color(0xFFFFFFFF); // Textfarbe (Weiß)
    
    @SerialEntry
    public boolean bossHPShowBackground = true; // Schwarzer Hintergrund für Boss HP
    
    @SerialEntry
    public float bossHPScale = 1.0f; // Scale für Boss HP Overlay
    
    @SerialEntry
    public boolean bossHPShowDPM = true; // DPM (Damage Per Minute) Anzeige im Boss HP Overlay
    
    @SerialEntry
    public boolean bossHPShowLastDmg = true; // Last-Dmg-Zeile im Boss-HP-Overlay
    
    @SerialEntry
    public boolean bossHPShowOverallDmg = true; // Gesamtschaden-Zeile (Overall DMG) im Boss-HP-Overlay

    @SerialEntry
    public boolean bossHPShowEta = true; // Restzeit-Anzeige (ETA) im Boss-HP-Overlay

    // Fabriklevel Progress
    @SerialEntry
    public boolean factoryLevelEnabled = true;

    @SerialEntry
    public boolean showFactoryLevel = true;

    @SerialEntry
    public int factoryLevelX = 8;

    @SerialEntry
    public int factoryLevelY = 36;

    @SerialEntry
    public float factoryLevelScale = 1.0f;

    @SerialEntry
    public boolean factoryLevelShowBackground = true;

    // Essence farm planner (best waves for the selected power crystals)
    @SerialEntry
    public boolean essenceFarmEnabled = true;

    @SerialEntry
    public boolean showEssenceFarm = true;

    @SerialEntry
    public int essenceFarmX = 8;

    @SerialEntry
    public int essenceFarmY = 120;

    @SerialEntry
    public float essenceFarmScale = 1.0f;

    @SerialEntry
    public boolean essenceFarmShowBackground = true;

    @SerialEntry
    public double essenceFarmDropChance = -1.0; // "Essn Drp Chc" in percent (409 = x4.09), -1 = unknown

    @SerialEntry
    public boolean essenceFarmAutoDropChance = true; // take the drop chance from the stats overview automatically

    @SerialEntry
    public boolean essenceFarmDebug = false; // show diagnostic lines in the essence farm overlay
    
    // MkLevel Settings
    @SerialEntry
    public boolean mkLevelEnabled = true; // MkLevel Overlay aktiviert
    
    @SerialEntry
    public float mkLevelScale = 1.0f; // Skalierung des MkLevel Overlays
    
    @SerialEntry
    public int mkLevelX = 135; // X-Position des MkLevel Overlays (-1 = automatisch rechts, >= 0 = absolute X-Position)
    
    @SerialEntry
    public int mkLevelY = 115; // Y-Position des MkLevel Overlays (-1 = am Inventar ausrichten, >= 0 = absolute Position)
    
    // Cards/Statues Settings
    @SerialEntry
    public boolean cardsStatuesEnabled = true;
    
    // Card Settings
    @SerialEntry
    public boolean cardEnabled = true;
    
    @SerialEntry
    public boolean showCard = true;
    
    @SerialEntry
    public int cardX = 151; // X-Position der Karten Anzeige (optimiert)
    
    @SerialEntry
    public int cardY = 125; // Y-Position der Karten Anzeige (optimiert)
    
    @SerialEntry
    public float cardOverlayScale = 1.0f; // Skalierung der Karten-Overlays (0.5f bis 2.0f)
    
    @SerialEntry
    public float cardTextScale = 1.0f; // Zusätzliche Text-Skalierung für Karten-Overlay (nur Text, nicht Hintergrund) - Bereich: 1.0 bis 1.5
    
    // Statue Settings
    @SerialEntry
    public boolean statueEnabled = true;
    
    @SerialEntry
    public boolean showStatue = true;
    
    @SerialEntry
    public int statueX = 151; // X-Position der Statuen Anzeige (optimiert)
    
    @SerialEntry
    public int statueY = 60; // Y-Position der Statuen Anzeige (optimiert)
    
    @SerialEntry
    public float statueOverlayScale = 1.0f; // Skalierung der Statuen-Overlays (0.5f bis 2.0f)
    
    @SerialEntry
    public float statueTextScale = 1.0f; // Zusätzliche Text-Skalierung für Statuen-Overlay (nur Text, nicht Hintergrund) - Bereich: 1.0 bis 1.5



    // Animation Blocker Settings
    @SerialEntry
    public boolean animationBlockerEnabled = true;
    
    // Kill Animation Utility Settings
    @SerialEntry
    public boolean killAnimationUtilityEnabled = false;
    

    
    // Individual Animation Blocker Settings
    @SerialEntry
    public boolean epicDropsBlockingEnabled = false;
    
    @SerialEntry
    public boolean legendaryDropsBlockingEnabled = false;
    
    @SerialEntry
    public boolean loggingLevelUpBlockingEnabled = false;
        
    @SerialEntry
    public boolean miningLevelUpBlockingEnabled = false;

    @SerialEntry
    public boolean fishingLevelUpBlockingEnabled = false;
    
    @SerialEntry
    public boolean moblexiconBlockingEnabled = false;
    
    @SerialEntry
    public boolean airshipBlockingEnabled = false;
    

    // Blueprint Viewer Settings
    @SerialEntry
    public boolean blueprintViewerEnabled = true;
    
    @SerialEntry
    public boolean showBlueprintViewer = true;
    
    @SerialEntry
    public int blueprintViewerX = 654; // X-Position des Blueprint Viewers (Pixel vom rechten Rand)
    
    @SerialEntry
    public int blueprintViewerY = 199; // Y-Position des Blueprint Viewers (Pixel vom oberen Rand)

    @SerialEntry
    public boolean blueprintViewerYStoredAsPixels = true;
    
    @SerialEntry
    public OverlayType blueprintViewerOverlayType = OverlayType.CUSTOM; // Overlay-Typ für Blueprint Viewer
    
    @SerialEntry
    public boolean blueprintViewerShowBackground = true; // Textur-Hintergrund für Blueprint Viewer (veraltet, wird durch blueprintViewerOverlayType ersetzt)
    
    @SerialEntry
    public float blueprintViewerScale = 1.0f; // Skalierung der Blueprint-Anzeige (0.5f bis 2.0f)
    
    @SerialEntry
    public boolean blueprintViewerMissingMode = false; // Missing Mode: Zeige nur fehlende Baupläne (gefundene werden ausgeblendet)

    @SerialEntry
    public boolean blueprintViewerKitFilterEnabled = false; // BP Viewer auf die ItemViewer-Kitauswahl von Button 0 einschränken

    /** Nur Moblexicon: grüner Haken / rotes Kreuz bei gefundenen bzw. fehlenden Bauplänen in den Tooltips. */
    @SerialEntry
    public boolean moblexiconBlueprintCheckmarksEnabled = false;

    // Aspect Overlay Settings
    @SerialEntry
    public boolean aspectOverlayEnabled = true;
    
    @SerialEntry
    public boolean showAspectOverlay = true;
    
    @SerialEntry
    public int aspectOverlayX = 530; // X-Position des Aspect Overlays (Pixel vom rechten Rand)
    
    @SerialEntry
    public int aspectOverlayY = 120; // Y-Position des Aspect Overlays (Pixel vom oberen Rand)
    
    @SerialEntry
    public boolean aspectOverlayShowBackground = true; // Schwarzer Hintergrund für Aspect Overlay
    
    @SerialEntry
    public int chatAspectOverlayX = 7; // X-Position des Chat Aspect Overlays (Pixel vom linken Rand)
    
    @SerialEntry
    public int chatAspectOverlayY = 15; // Y-Position des Chat Aspect Overlays (Pixel vom oberen Rand)
    
    @SerialEntry
    public boolean chatAspectOverlayEnabled = true; // Chat Aspect Overlay aktivieren

    @SerialEntry
    public int starAspectOverlayX = 7; // X-Position des Star Aspect Overlays (für Items mit ⭐) (Pixel vom linken Rand)
    
    @SerialEntry
    public int starAspectOverlayY = 15; // Y-Position des Star Aspect Overlays (für Items mit ⭐) (Pixel vom oberen Rand)

    // Overlay Editor Settings
    @SerialEntry
    public boolean overlayEditorEnabled = true; // Overlay Editor aktivieren
    
    @SerialEntry
    public boolean showOverlayEditor = true; // Overlay Editor anzeigen

    // NPC Alerts Prozent-Einstellungen
    @SerialEntry
    public boolean showNpcAlertsForschungPercent = true; // Prozente für Forschung anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsAmbossPercent = true; // Prozente für Amboss anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsSchmelzofenPercent = true; // Prozente für Schmelzofen anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsJaegerPercent = true; // Prozente für Jäger anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsSeelenPercent = true; // Prozente für Seelen anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsEssenzenPercent = true; // Prozente für Essenzen anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsRecyclerPercent = true; // Prozente für Recycler anzeigen (gilt für alle 3 Slots)
    
    @SerialEntry
    public boolean npcAlertsMachtkristallePercentOver100 = true; // Prozent im Overlay über 100 % anzeigen
    
    @SerialEntry
    public boolean showNpcAlertsMachtkristalleLevel = true; // Level im Machtkristall-Overlay anzeigen
    
    // NPC Alerts Separate Overlay Settings
    @SerialEntry
    public boolean npcAlertsForschungSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsAmbossSeparateOverlay = false;

    @SerialEntry
    public boolean npcAlertsAmbossSlot2Separate = false;
    
    @SerialEntry
    public boolean npcAlertsSchmelzofenSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsJaegerSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsSeelenSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsEssenzenSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsKomboKisteSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleSeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleSlot1Separate = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleSlot2Separate = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleSlot3Separate = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleOption = false; // Machtkristall-spezifische Option
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot1SeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot1Separate = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot2SeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot2Separate = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot3SeparateOverlay = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot3Separate = false;
    
    // NPC Alerts Warn-Schwellen
    /** Forschung: Warnung wenn verbleibender Wert &lt;= Schwelle (0–23); -1 = deaktiviert */
    @SerialEntry
    public int npcAlertsForschungWarnValue = -1;
    
    @SerialEntry
    public double npcAlertsAmbossWarnPercent = -1.0;
    
    @SerialEntry
    public double npcAlertsSchmelzofenWarnPercent = -1.0;
    
    @SerialEntry
    public double npcAlertsJaegerWarnPercent = -1.0;
    
    @SerialEntry
    public double npcAlertsSeelenWarnPercent = -1.0;
    
    @SerialEntry
    public double npcAlertsEssenzenWarnPercent = -1.0;
    
    /** Rechter Wert in „X / Y“; Warnung wenn Kombowert (links) diesen Wert erreicht oder überschreitet */
    @SerialEntry
    public int npcAlertsKomboKisteZielwert = 1000;
    
    @SerialEntry
    public double npcAlertsRecyclerWarnPercent = -1.0;
    
    @SerialEntry
    public double npcAlertsMachtkristalleWarnPercent = -1.0;
    
    // NPC Alerts Show Icon Settings
    @SerialEntry
    public boolean npcAlertsForschungShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsAmbossShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsSchmelzofenShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsSeelenShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsEssenzenShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsKomboKisteShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsJaegerShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot1ShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot2ShowIcon = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerSlot3ShowIcon = false;
    
    // NPC Alerts Show Background Settings
    @SerialEntry
    public boolean npcAlertsForschungShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsAmbossShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsSchmelzofenShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsJaegerShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsSeelenShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsEssenzenShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsKomboKisteShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsRecyclerShowBackground = true;
    
    @SerialEntry
    public boolean npcAlertsForschungScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsAmbossScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsSchmelzofenScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsJaegerScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsSeelenScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsEssenzenScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsKomboKisteScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerScreenMessage = false;
    
    @SerialEntry
    public boolean npcAlertsForschungScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsAmbossScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsSchmelzofenScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsJaegerScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsSeelenScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsEssenzenScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsKomboKisteScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsMachtkristalleScreenMessageWhenOverlayDisabled = false;
    
    @SerialEntry
    public boolean npcAlertsRecyclerScreenMessageWhenOverlayDisabled = false;
    
    // NPC Alerts Text Colors
    @SerialEntry
    public Color npcAlertsForschungTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsAmbossTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsSchmelzofenTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsJaegerTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsSeelenTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsEssenzenTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsKomboKisteTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsMachtkristalleTextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsRecyclerSlot1TextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsRecyclerSlot2TextColor = new Color(0xFFFFFFFF);
    
    @SerialEntry
    public Color npcAlertsRecyclerSlot3TextColor = new Color(0xFFFFFFFF);
    
    // NPC Alerts Percent Colors
    @SerialEntry
    public Color npcAlertsForschungPercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsAmbossPercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsSchmelzofenPercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsJaegerPercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsSeelenPercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsEssenzenPercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsMachtkristallePercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsRecyclerSlot1PercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsRecyclerSlot2PercentColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color npcAlertsRecyclerSlot3PercentColor = new Color(0xFFFFFF00);
    
    // NPC Alerts Main Overlay Settings
    /** Alle NPC Alerts-Overlays sichtbar; nur Sichtbarkeit, ändert keine einzelnen showNpcAlerts-Schalter. */
    @SerialEntry
    public boolean npcAlertsOverlaysVisible = false;
    
    @SerialEntry
    public int npcAlertsMainOverlayX = 5;
    
    @SerialEntry
    public int npcAlertsMainOverlayY = 5;
    
    @SerialEntry
    public float npcAlertsMainOverlayScale = 1.0f;
    
    @SerialEntry
    public boolean npcAlertsMainOverlayShowBackground = true;
    
    // NPC Alerts Utility Enabled
    @SerialEntry
    public boolean npcAlertsUtilityEnabled = false;
    
    // NPC Alerts Scales
    @SerialEntry
    public float npcAlertsForschungScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsAmbossScale = 1.0f;

    @SerialEntry
    public float npcAlertsAmbossSlot2Scale = 1.0f;
    
    @SerialEntry
    public float npcAlertsSchmelzofenScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsJaegerScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsSeelenScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsEssenzenScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsKomboKisteScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsMachtkristalleScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsMachtkristalleSlot1Scale = 1.0f;
    
    @SerialEntry
    public float npcAlertsMachtkristalleSlot2Scale = 1.0f;
    
    @SerialEntry
    public float npcAlertsMachtkristalleSlot3Scale = 1.0f;
    
    @SerialEntry
    public float npcAlertsRecyclerScale = 1.0f;
    
    @SerialEntry
    public float npcAlertsRecyclerSlot1Scale = 1.0f;
    
    @SerialEntry
    public float npcAlertsRecyclerSlot2Scale = 1.0f;
    
    @SerialEntry
    public float npcAlertsRecyclerSlot3Scale = 1.0f;
    
    // NPC Alerts Show Settings
    @SerialEntry
    public boolean showNpcAlertsRecyclerSlot1 = true;
    
    @SerialEntry
    public boolean showNpcAlertsRecyclerSlot2 = true;
    
    @SerialEntry
    public boolean showNpcAlertsRecyclerSlot3 = true;
    
    // NPC Alerts Show Settings
    @SerialEntry
    public boolean showNpcAlertsForschung = true;
    
    @SerialEntry
    public boolean showNpcAlertsAmboss = true;

    @SerialEntry
    public boolean showNpcAlertsAmbossSlot2 = true;
    
    @SerialEntry
    public boolean showNpcAlertsSchmelzofen = true;
    
    @SerialEntry
    public boolean showNpcAlertsJaeger = true;
    
    @SerialEntry
    public boolean showNpcAlertsSeelen = true;
    
    @SerialEntry
    public boolean showNpcAlertsEssenzen = true;
    
    @SerialEntry
    public boolean showNpcAlertsKomboKiste = true;
    
    @SerialEntry
    public boolean showNpcAlertsMachtkristalle = true;
    
    @SerialEntry
    public boolean showNpcAlertsMachtkristalleSlot1 = true;
    
    @SerialEntry
    public boolean showNpcAlertsMachtkristalleSlot2 = true;
    
    @SerialEntry
    public boolean showNpcAlertsMachtkristalleSlot3 = true;
    
    // NPC Alerts Position Settings
    @SerialEntry
    public int npcAlertsForschungX = 10;
    
    @SerialEntry
    public int npcAlertsForschungY = 10;
    
    @SerialEntry
    public int npcAlertsAmbossX = 10;
    
    @SerialEntry
    public int npcAlertsAmbossY = 50;

    @SerialEntry
    public int npcAlertsAmbossSlot2X = 10;

    @SerialEntry
    public int npcAlertsAmbossSlot2Y = 70;
    
    @SerialEntry
    public int npcAlertsSchmelzofenX = 10;
    
    @SerialEntry
    public int npcAlertsSchmelzofenY = 90;
    
    @SerialEntry
    public int npcAlertsJaegerX = 10;
    
    @SerialEntry
    public int npcAlertsJaegerY = 130;
    
    @SerialEntry
    public int npcAlertsSeelenX = 10;
    
    @SerialEntry
    public int npcAlertsSeelenY = 170;
    
    @SerialEntry
    public int npcAlertsEssenzenX = 10;
    
    @SerialEntry
    public int npcAlertsEssenzenY = 210;
    
    @SerialEntry
    public int npcAlertsKomboKisteX = 10;
    
    @SerialEntry
    public int npcAlertsKomboKisteY = 230;
    
    @SerialEntry
    public int npcAlertsMachtkristalleX = 10;
    
    @SerialEntry
    public int npcAlertsMachtkristalleY = 250;
    
    @SerialEntry
    public int npcAlertsMachtkristalleSlot1X = 10;
    
    @SerialEntry
    public int npcAlertsMachtkristalleSlot1Y = 10;
    
    @SerialEntry
    public int npcAlertsMachtkristalleSlot2X = 10;
    
    @SerialEntry
    public int npcAlertsMachtkristalleSlot2Y = 10;
    
    @SerialEntry
    public int npcAlertsMachtkristalleSlot3X = 10;
    
    @SerialEntry
    public int npcAlertsMachtkristalleSlot3Y = 10;
    
    @SerialEntry
    public int npcAlertsRecyclerX = 10;
    
    @SerialEntry
    public int npcAlertsRecyclerY = 290;
    
    @SerialEntry
    public int npcAlertsRecyclerSlot1X = 10;
    
    @SerialEntry
    public int npcAlertsRecyclerSlot1Y = 290;
    
    @SerialEntry
    public int npcAlertsRecyclerSlot2X = 10;
    
    @SerialEntry
    public int npcAlertsRecyclerSlot2Y = 330;
    
    @SerialEntry
    public int npcAlertsRecyclerSlot3X = 10;
    
    @SerialEntry
    public int npcAlertsRecyclerSlot3Y = 370;
    
    // Boss HP Settings (fehlende Variablen)
    @SerialEntry
    public Color bossHPDPMColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color bossHPPercentageColor = new Color(0xFFFF5555);
    
    @SerialEntry
    public boolean bossHPShowPercentage = true;
    
    // Mining Lumberjack Overlay Colors
    @SerialEntry
    public Color miningLumberjackOverlayHeaderColor = new Color(0xFFFFFF00);
    
    @SerialEntry
    public Color miningLumberjackOverlayTextColor = new Color(0xFFFFFFFF);

    private static Option<Boolean> dataTrackingOption;
    private static Option<net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType> hoverStatsOption;
    private static Option<Boolean> chatIconOption;
    private static Option<Boolean> nametagIconOption;
    private static boolean dataTrackingUiBuilt = false;

    private static void ensureDataTrackingUiOptions() {
        if (dataTrackingUiBuilt) {
            boolean trackingOn = HANDLER.instance().dataTrackingEnabled;
            if (hoverStatsOption != null) hoverStatsOption.setAvailable(trackingOn);
            if (chatIconOption != null) chatIconOption.setAvailable(trackingOn);
            if (nametagIconOption != null) nametagIconOption.setAvailable(trackingOn);
            return;
        }
        dataTrackingUiBuilt = true;

        hoverStatsOption = Option.<net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType>createBuilder()
                .name(Component.literal("Hover Stats: Gewählter Stat"))
                .description(OptionDescription.of(Component.literal(
                        "Welcher Wert soll anderen Spielern angezeigt werden, wenn sie im Chat über deinen Namen hovern?\n\n"
                                + "- Spielzeit\n- Max Coins\n- Gesendete Nachrichten\n- Gefundene Baupläne\n- Max Schaden\n- Schmiedelevel\n\n"
                                + "!!! Erfordert ein aktives 'Daten Tracking'.")))
                .binding(
                        net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType.PLAYTIME,
                        () -> HANDLER.instance().hoverStatsChosenStat != null
                                ? HANDLER.instance().hoverStatsChosenStat
                                : net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType.PLAYTIME,
                        newVal -> HANDLER.instance().hoverStatsChosenStat = newVal)
                .controller(opt -> EnumControllerBuilder.create(opt)
                        .enumClass(net.felix.Community.profile.PlayerHoverStatsUtility.HoverStatsType.class)
                        .formatValue(value -> value != null
                                ? Component.literal(value.getDisplayName())
                                : Component.literal("Spielzeit")))
                .available(HANDLER.instance().dataTrackingEnabled)
                .build();

        chatIconOption = Option.<Boolean>createBuilder()
                .name(Component.literal("Mod-Icon im Chat"))
                .description(OptionDescription.of(Component.literal(
                        "Zeigt dein Mod-Icon hinter deinem Namen im Chat für andere an und erlaubt es dir, die Icons anderer Spieler zu sehen.\n\n"
                                + "!!! Erfordert ein aktives 'Daten Tracking'.")))
                .binding(true, () -> HANDLER.instance().chatIconEnabled, newVal -> HANDLER.instance().chatIconEnabled = newVal)
                .controller(TickBoxControllerBuilder::create)
                .available(HANDLER.instance().dataTrackingEnabled)
                .build();

        nametagIconOption = Option.<Boolean>createBuilder()
                .name(Component.literal("Mod-Icon über Spielernamen"))
                .description(OptionDescription.of(Component.literal(
                        "Zeigt das Mod-Icon über dem Kopf von Spielern an, die die Mod installiert haben.\n\n"
                                + "!!! Erfordert ein aktives 'Daten Tracking'.")))
                .binding(true, () -> HANDLER.instance().showPlayerNametagIcon, newVal -> HANDLER.instance().showPlayerNametagIcon = newVal)
                .controller(TickBoxControllerBuilder::create)
                .available(HANDLER.instance().dataTrackingEnabled)
                .build();

        dataTrackingOption = Option.<Boolean>createBuilder()
                .name(Component.literal("CCLive Community Features"))
                .description(OptionDescription.of(Component.literal(
                        "Aktiviert die Online-Features der Mod.\n\n"
                                + "AN (Empfohlen): Ermöglicht die Teilnahme an globalen custom Leaderboards, "
                                + "die Anzeige von custom Hover-Stats im Chat, exklusive Spieler-Icons "
                                + "und ein optionales Websitekonto. Dabei werden deine Minecraft-UUID und der aktuelle "
                                + "Anzeigename serverseitig der Community-Identität zugeordnet. Historische Anzeigenamen "
                                + "können gespeichert werden, gelten aber nicht als Kontoübernahme. "
                                + "Öffentliche Profil-Codes sind keine Zugangsdaten. Es werden keine Microsoft-Zugangsdaten übertragen.\n\n"
                                + "AUS: Es werden keinerlei Daten gesendet (Vollständiges Opt-out). "
                                + "Dadurch verlierst du jedoch den Zugriff auf alle oben genannten Community-Features. "
                                + "Der Update-Checker bleibt aktiv.")))
                .binding(true, () -> HANDLER.instance().dataTrackingEnabled, newVal -> HANDLER.instance().dataTrackingEnabled = newVal)
                .controller(TickBoxControllerBuilder::create)
                .addListener((opt, event) -> {
                    if (event != OptionEventListener.Event.STATE_CHANGE
                            && event != OptionEventListener.Event.INITIAL) {
                        return;
                    }
                    boolean enabled = Boolean.TRUE.equals(opt.pendingValue());
                    hoverStatsOption.setAvailable(enabled);
                    chatIconOption.setAvailable(enabled);
                    nametagIconOption.setAvailable(enabled);
                    if (!enabled) {
                        net.felix.Community.playericon.PlayerIconUtility.clearPlayers();
                    }
                })
                .build();

    }


    private static OptionGroup buildDataTrackingGroup() {
        ensureDataTrackingUiOptions();
        return OptionGroup.createBuilder()
                .name(Component.literal("Daten Tracking"))
                .option(dataTrackingOption)
                .build();
    }

    private static OptionGroup buildLeaderboardsAndIconsGroup() {
        ensureDataTrackingUiOptions();
        return OptionGroup.createBuilder()
                .name(Component.literal("Leaderboards & Icons"))
                .option(hoverStatsOption)
                .option(chatIconOption)
                .option(nametagIconOption)
                .build();
    }

    public static int f6BackgroundAlpha(int percent) {
        return net.felix.utilities.DragOverlay.editor.F6MenuBackground.alpha(percent);
    }

    public static int f6MenuBackgroundColor() {
        return net.felix.utilities.DragOverlay.editor.F6MenuBackground.color(HANDLER.instance().f6MenuBackgroundTransparency);
    }

    private static OptionGroup buildF6MenuGroup() {
        AtomicReference<Option<Integer>> transparency = new AtomicReference<>();
        Option<Integer> option = Option.<Integer>createBuilder()
                .name(net.felix.utilities.Overall.language.ModTexts.text("cclive.f6.transparency_option"))
                .description(OptionDescription.createBuilder()
                        .text(net.felix.utilities.Overall.language.ModTexts.text("cclive.f6.transparency_description"))
                        .customImage(new F6TransparencyPreview(() -> transparency.get().pendingValue()))
                        .build())
                .binding(87, () -> HANDLER.instance().f6MenuBackgroundTransparency, value -> HANDLER.instance().f6MenuBackgroundTransparency = value)
                .controller(slider -> IntegerSliderControllerBuilder.create(slider).range(0, 100).step(1))
                .build();
        transparency.set(option);
        return OptionGroup.createBuilder()
                .name(net.felix.utilities.Overall.language.ModTexts.text("cclive.f6.group"))
                .option(option)
                .build();
    }

    public static Screen createConfigScreen(Screen parent) {
        // Beim erneuten Öffnen Availability an aktuellen Config-Stand anpassen
        dataTrackingUiBuilt = false;
        YetAnotherConfigLib lib = YetAnotherConfigLib.createBuilder()
                .title(Component.literal("CCLive Utilities Configuration"))
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Overall"))
                        .tooltip(Component.literal("Allgemeine Einstellungen für verschiedene Utilities"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Informationen Anzeige"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ebenen Nummer im Moblexicon "))
                                        .description(OptionDescription.of(Component.literal("Ebenen Nummer im Moblexicon anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showEbenenInSpecialInventory, newVal -> HANDLER.instance().showEbenenInSpecialInventory = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("HP-Anzeige im Moblexicon"))
                                        .description(OptionDescription.of(Component.literal("Mob-HP im Moblexicon anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().moblexiconHpEnabled, newVal -> HANDLER.instance().moblexiconHpEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Karten/Statuen Info im Moblexicon"))
                                        .description(OptionDescription.of(Component.literal("Effekt-Informationen für Karten und Statuen im Moblexicon anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().moblexiconCardsStatuesInfoEnabled, newVal -> HANDLER.instance().moblexiconCardsStatuesInfoEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Materialien Fundort"))
                                        .description(OptionDescription.of(Component.literal("Materialien Fundort anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showEbenenInNormalInventories, newVal -> HANDLER.instance().showEbenenInNormalInventories = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Bauplan Ebene"))
                                        .description(OptionDescription.of(Component.literal("Ebenen-Nummer bei Bauplänen anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showBlueprintFloorNumber, newVal -> HANDLER.instance().showBlueprintFloorNumber = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("ItemViewer"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Item Viewer anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Item Viewer in Inventaren anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showItemViewer, newVal -> HANDLER.instance().showItemViewer = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Herstellungen anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeigt im Tooltip eines Bauplans, wie oft das Item schon hergestellt wurde")))
                                        .binding(true, () -> HANDLER.instance().itemViewerCraftCount, newVal -> HANDLER.instance().itemViewerCraftCount = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<String>createBuilder()
                                        .name(Component.literal("Maximale Slot-Anzahl"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Maximale Anzahl an Slots pro Seite (Standard: 360). Spalten und Zeilen passen sich an verfügbaren Platz an.")))
                                        .binding("360",
                                                () -> HANDLER.instance().itemViewerMaxSlots,
                                                newVal -> {
                                                    HANDLER.instance().itemViewerMaxSlots = newVal;
                                                    net.felix.utilities.Overall.itemviewer.ui.ViewerLayout.onMaxSlotsConfigChanged();
                                                })
                                        .controller(StringControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Statistiken"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("CC-Statistiken aktiviert"))
                                        .description(OptionDescription.of(Component.literal("Aktiviert die CactusClicker Statistik-Übersicht")))
                                        .binding(true, () -> HANDLER.instance().statisticsTabEnabled, newVal -> HANDLER.instance().statisticsTabEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Statistiken im Escape-Menü ersetzen"))
                                        .description(OptionDescription.of(Component.literal("Öffnet über \"Statistiken\" im Pausenmenü die CC-Statistiken statt der Minecraft-Statistiken")))
                                        .binding(true, () -> HANDLER.instance().ccStatisticsReplaceVanilla, newVal -> HANDLER.instance().ccStatisticsReplaceVanilla = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Event-Sounds"))
                                .option(ButtonOption.createBuilder()
                                        .name(Component.literal("Event-Sounds"))
                                        .text(Component.literal("Öffnen"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Sounds für Schmiedezustände, Bauplan-Drops und eigene Chat-Nachrichten")))
                                        .action((screen, button) -> {
                                            Minecraft client = Minecraft.getInstance();
                                            if (client != null) {
                                                client.gui.setScreen(new EventSoundListScreen(screen));
                                            }
                                        })
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Wellen Anzeige"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Wellen Anzeige bei Essenzen"))
                                        .description(OptionDescription.of(Component.literal("Zeigt die Wellen-Nummer bei Essenz-Items in Tooltips an")))
                                        .binding(true, () -> HANDLER.instance().showWaveDisplay, newVal -> HANDLER.instance().showWaveDisplay = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Aspekt Anzeige"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aspekt Anzeige aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Aspekt Anzeige aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().aspectOverlayEnabled && HANDLER.instance().showAspectOverlay, newVal -> {
                                            HANDLER.instance().aspectOverlayEnabled = newVal;
                                            HANDLER.instance().showAspectOverlay = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aspekt Overlay im Chat"))
                                        .description(OptionDescription.of(Component.literal("Aspekt Overlay in Chat-Nachrichten ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().chatAspectOverlayEnabled, newVal -> HANDLER.instance().chatAspectOverlayEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Suchleiste"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Suchleiste Ein/Aus"))
                                        .description(OptionDescription.of(Component.literal("Suchleiste aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().searchBarEnabled, newVal -> HANDLER.instance().searchBarEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Rahmenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe der Rahmen um gefilterte Items in der Suchleiste")))
                                        .binding(new Color(0xFFFF0000), () -> HANDLER.instance().searchBarFrameColor, newVal -> HANDLER.instance().searchBarFrameColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<ItemDisplayMode>createBuilder()
                                        .name(Component.literal("Item-Markierungs Art"))
                                        .description(OptionDescription.of(Component.literal("Rahmen, Hintergrund oder nicht passende Items ausblenden")))
                                        .binding(ItemDisplayMode.BORDER, () -> HANDLER.instance().searchBarItemDisplayMode, newVal -> HANDLER.instance().searchBarItemDisplayMode = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                                .enumClass(ItemDisplayMode.class)
                                                .formatValue(mode -> {
                                                    if (mode == ItemDisplayMode.BORDER) {
                                                        return Component.literal("Rahmen");
                                                    }
                                                    if (mode == ItemDisplayMode.BACKGROUND) {
                                                        return Component.literal("Hintergrund");
                                                    }
                                                    return Component.literal("Falsche Ausblenden");
                                                }))
                                        .build())

                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Pricklets"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Pricklet Tracker"))
                                        .description(OptionDescription.of(Component.literal("Zeigt in Aincraft, Fabrik und Farmzone, wie viele Pricklets und Dornen in dieser Session nach Seltenheit gedroppt sind. Die Session startet beim Bereichswechsel neu")))
                                        .binding(true, () -> HANDLER.instance().prickletTrackerEnabled, newVal -> HANDLER.instance().prickletTrackerEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<RateDisplayUnit>createBuilder()
                                        .name(Component.literal("Rate"))
                                        .description(OptionDescription.of(Component.literal("Pricklets und Dornen pro Minute oder pro Stunde")))
                                        .binding(RateDisplayUnit.PER_HOUR, () -> HANDLER.instance().prickletTrackerRateUnit, newVal -> HANDLER.instance().prickletTrackerRateUnit = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                                .enumClass(RateDisplayUnit.class)
                                                .formatValue(v -> Component.literal(v.switcherLabel())))
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Seltenheit und Element in Menüs"))
                                        .description(OptionDescription.of(Component.literal("Färbt den Slot-Hintergrund von Pricklets in ihrer Seltenheitsfarbe und zeigt unten rechts ein Icon für ihr Element. Bei gezüchteten Pricklets steht das Hauptelement unten links und das Sekundärelement unten rechts. Ewige Pricklets schimmern")))
                                        .binding(true, () -> HANDLER.instance().prickletSlotsEnabled, newVal -> HANDLER.instance().prickletSlotsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Kompakter Tooltip"))
                                        .description(OptionDescription.of(Component.literal("Lange Zeilen im Pricklet-Tooltip werden umgebrochen, damit er nicht über den ganzen Bildschirm geht. Bei gezüchteten Pricklets stehen beide Elternteile nebeneinander (nur mit modernen Tooltips)")))
                                        .binding(true, () -> HANDLER.instance().prickletTooltipEnabled, newVal -> HANDLER.instance().prickletTooltipEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Item-Markierungen"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ausgerüstete Items markieren"))
                                        .description(OptionDescription.of(Component.literal("Markiert ausgerüstete Items in der Waffen, Rüstungs und Werkzeug Sammlung sowie der Nebenhand mit grünen Ecken und einer Brustplatte")))
                                        .binding(true, () -> HANDLER.instance().markEquippedItems, newVal -> HANDLER.instance().markEquippedItems = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Items mit 100% Erfahrung markieren"))
                                        .description(OptionDescription.of(Component.literal("Zeigt in der Ausrüstungsauswahl und beim Aufwerten einen goldenen Pfeil an Items mit 100% Erfahrung")))
                                        .binding(true, () -> HANDLER.instance().markFullExperienceItems, newVal -> HANDLER.instance().markFullExperienceItems = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aufwertbare Machtkristalle markieren"))
                                        .description(OptionDescription.of(Component.literal("Zeigt im Menü Machtkristalle Verbessern einen goldenen Pfeil an Machtkristallen, deren XP und Kosten erfüllt sind")))
                                        .binding(true, () -> HANDLER.instance().markUpgradableCrystals, newVal -> HANDLER.instance().markUpgradableCrystals = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Tooltips"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Moderne Tooltips"))
                                        .description(OptionDescription.of(Component.literal("Zeigt alle Tooltips im modernen, dunklen Design mit Maus-Icons statt [Linksklick] usw.")))
                                        .binding(true, () -> HANDLER.instance().modernTooltipsEnabled, newVal -> HANDLER.instance().modernTooltipsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Glatte Schrift"))
                                        .description(OptionDescription.of(Component.literal("Verwendet in modernen Tooltips eine kleinere, glatte Schrift statt der Minecraft-Schrift")))
                                        .binding(false, () -> HANDLER.instance().modernTooltipsSmoothFont, newVal -> HANDLER.instance().modernTooltipsSmoothFont = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Kompakte Ausrüstung und Baupläne"))
                                        .description(OptionDescription.of(Component.literal("Ordnet Tooltips von Ausrüstung und Bauplänen kompakt an: Modifier als Badges, Kosten mit Icons")))
                                        .binding(true, () -> HANDLER.instance().modernTooltipsGear, newVal -> HANDLER.instance().modernTooltipsGear = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Tooltip Größe"))
                                        .description(OptionDescription.of(Component.literal("Größe der modernen Tooltips in Prozent. Wird auf ganze Bildschirmpixel gerundet, zu große Tooltips werden automatisch verkleinert")))
                                        .binding(75, () -> HANDLER.instance().modernTooltipsScale, newVal -> HANDLER.instance().modernTooltipsScale = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(50, 200).step(5))
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Animations"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Talismanfragment Animation"))
                                        .description(OptionDescription.of(Component.literal("Spielt die Totem-Animation mit einer Prismarinscherbe ab, wenn ein Talismanfragment gefunden wird")))
                                        .binding(true, () -> HANDLER.instance().fragmentDropAnimationEnabled, newVal -> HANDLER.instance().fragmentDropAnimationEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Sternengeschmiedet Animation"))
                                        .description(OptionDescription.of(Component.literal("Spielt eine große Animation ab, wenn ein Item beim Schmied den Schmiedezustand Sternengeschmiedet erhält")))
                                        .binding(true, () -> HANDLER.instance().starforgedAnimationEnabled, newVal -> HANDLER.instance().starforgedAnimationEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Animation Blocker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Epic Drops blockieren"))
                                        .description(OptionDescription.of(Component.literal("Epic Drops Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().epicDropsBlockingEnabled, newVal -> HANDLER.instance().epicDropsBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Legendary Drops blockieren"))
                                        .description(OptionDescription.of(Component.literal("Legendary Drops Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().legendaryDropsBlockingEnabled, newVal -> HANDLER.instance().legendaryDropsBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Holzfäller Level Up blockieren"))
                                        .description(OptionDescription.of(Component.literal("Holzfäller Level Up Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().loggingLevelUpBlockingEnabled, newVal -> HANDLER.instance().loggingLevelUpBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())   
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Bergbau Level Up blockieren"))
                                        .description(OptionDescription.of(Component.literal("Bergbau Level Up Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().miningLevelUpBlockingEnabled, newVal -> HANDLER.instance().miningLevelUpBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Angeln Level Up blockieren"))
                                        .description(OptionDescription.of(Component.literal("Angeln Level Up Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().fishingLevelUpBlockingEnabled, newVal -> HANDLER.instance().fishingLevelUpBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Moblexicon blockieren"))
                                        .description(OptionDescription.of(Component.literal("Moblexicon Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().moblexiconBlockingEnabled, newVal -> HANDLER.instance().moblexiconBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Luftschiff blockieren"))
                                        .description(OptionDescription.of(Component.literal("Luftschiff Animationen blockieren")))
                                        .binding(false, () -> HANDLER.instance().airshipBlockingEnabled, newVal -> HANDLER.instance().airshipBlockingEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())  
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Monster Todesanimationen Ein/Aus"))
                                        .description(OptionDescription.of(Component.literal("Monster Todesanimationen aktivieren oder deaktivieren")))
                                        .binding(false, () -> HANDLER.instance().killAnimationUtilityEnabled, newVal -> HANDLER.instance().killAnimationUtilityEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Schmiedezustand-Effekte"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Slot-Deko und Aura aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Dekoriert Slots und Items in jedem Inventar, in der Hotbar und am Mauszeiger passend zum Schmiedezustand. Ersetzt die Schmiedezustand-Rahmen und nutzt deren Farben")))
                                        .binding(true, () -> HANDLER.instance().smithingAuraEnabled, newVal -> HANDLER.instance().smithingAuraEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Aura-Intensität"))
                                        .description(OptionDescription.of(Component.literal("Stärke der Item-Kontur und Aura in Prozent. 0 blendet sie aus")))
                                        .binding(100, () -> HANDLER.instance().smithingAuraIntensity, newVal -> HANDLER.instance().smithingAuraIntensity = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(0, 100).step(1))
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Slot-Effekt-Intensität"))
                                        .description(OptionDescription.of(Component.literal("Stärke der Slot-Deko, Glut, Strahlen und Sterne in Prozent. 0 blendet sie aus")))
                                        .binding(100, () -> HANDLER.instance().smithingSlotIntensity, newVal -> HANDLER.instance().smithingSlotIntensity = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(0, 100).step(1))
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aura in der Hand"))
                                        .description(OptionDescription.of(Component.literal("Zeigt die Aura auch um Items in der Hand")))
                                        .binding(true, () -> HANDLER.instance().smithingAuraHandEnabled, newVal -> HANDLER.instance().smithingAuraHandEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aura an der Rüstung"))
                                        .description(OptionDescription.of(Component.literal("Zeigt die Aura auch um getragene Rüstung (Third-Person)")))
                                        .binding(true, () -> HANDLER.instance().smithingAuraArmorEnabled, newVal -> HANDLER.instance().smithingAuraArmorEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aura bei anderen Spielern"))
                                        .description(OptionDescription.of(Component.literal("Zeigt die Aura an Hand-Items und Rüstung auch bei anderen Spielern. Kostet FPS, vor allem wenn viele Spieler in der Nähe sind")))
                                        .binding(false, () -> HANDLER.instance().smithingAuraOthersEnabled, newVal -> HANDLER.instance().smithingAuraOthersEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(buildF6MenuGroup())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Commander"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Commander aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Command-Palette aktivieren oder deaktivieren. Die Taste ist unter Tastenbelegung frei wählbar.")))
                                        .binding(true, () -> HANDLER.instance().commanderEnabled, newVal -> HANDLER.instance().commanderEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .build())
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Fabrik"))
                        .tooltip(Component.literal("Einstellungen für Fabrik-bezogene Utilities"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Boss HP"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Boss HP aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Boss-HP Anzeige aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().bossHPEnabled && HANDLER.instance().showBossHP, newVal -> {
                                            HANDLER.instance().bossHPEnabled = newVal;
                                            HANDLER.instance().showBossHP = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den Text in der Boss-HP Anzeige")))
                                        .binding(new Color(0xFFFFFFFF), () -> HANDLER.instance().bossHPTextColor, newVal -> HANDLER.instance().bossHPTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hintergrund anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Schwarzen Hintergrund hinter der Boss HP Anzeige anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().bossHPShowBackground, newVal -> HANDLER.instance().bossHPShowBackground = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("DPM anzeigen"))
                                        .description(OptionDescription.of(Component.literal("DPM (Damage Per Minute) Anzeige im Boss HP Overlay ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().bossHPShowDPM, newVal -> HANDLER.instance().bossHPShowDPM = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Last Dmg anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeile „Last Dmg“ (Schaden im letzten Messfenster) im Boss-HP-Overlay ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().bossHPShowLastDmg, newVal -> HANDLER.instance().bossHPShowLastDmg = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Gesamtschaden anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeile „Overall DMG“ (kumulativer Schaden und Prozent) im Boss-HP-Overlay ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().bossHPShowOverallDmg, newVal -> HANDLER.instance().bossHPShowOverallDmg = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Restzeit anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeile „Benötigte Zeit“ (geschätzte Restzeit basierend auf DPM und aktueller Boss-HP) im Boss-HP-Overlay ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().bossHPShowEta, newVal -> HANDLER.instance().bossHPShowEta = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Fabriklevel Progress"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Fabriklevel-Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Zeigt in der Fabrik das nächste Ziellevel und eine geschätzte Restzeit")))
                                        .binding(true, () -> HANDLER.instance().factoryLevelEnabled && HANDLER.instance().showFactoryLevel, newVal -> {
                                            HANDLER.instance().factoryLevelEnabled = newVal;
                                            HANDLER.instance().showFactoryLevel = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hintergrund anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Schwarzen Hintergrund hinter dem Fabriklevel-Tracker anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().factoryLevelShowBackground, newVal -> HANDLER.instance().factoryLevelShowBackground = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        // Essence farm planner: same groups as its F6 detail screen
                        .groups(net.felix.utilities.Factory.essencefarm.EssenceFarmSettingsScreen.groups())
                        .build())
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Stadt"))
                        .tooltip(Component.literal("Einstellungen für Stadt-bezogene Utilities"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Ausrüstungsanzeige"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ausrüstungsanzeige Ein/Aus"))
                                        .description(OptionDescription.of(Component.literal("Ausrüstungsanzeige aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().equipmentDisplayEnabled, newVal -> HANDLER.instance().equipmentDisplayEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den normalen Text in der Ausrüstungsanzeige")))
                                        .binding(new Color(0xE6FFFFFF), () -> HANDLER.instance().equipmentDisplayTextColor, newVal -> HANDLER.instance().equipmentDisplayTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Überschriftenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für die Überschriften (Prozentwerte/Flatwerte) in der Ausrüstungsanzeige")))
                                        .binding(new Color(0xFFFFFF00), () -> HANDLER.instance().equipmentDisplayHeaderColor, newVal -> HANDLER.instance().equipmentDisplayHeaderColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<OverlayType>createBuilder()
                                        .name(Component.literal("Overlay-Typ"))
                                        .description(OptionDescription.of(Component.literal("Wähle den Hintergrund-Typ für die Ausrüstungsanzeige:\n• Bild-Overlay \n• Schwarzes Overlay \n• Kein Hintergrund ")))
                                        .binding(OverlayType.CUSTOM, () -> HANDLER.instance().equipmentDisplayOverlayType, newVal -> HANDLER.instance().equipmentDisplayOverlayType = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                            .enumClass(OverlayType.class)
                                            .formatValue(v -> switch (v) {
                                                case CUSTOM -> Component.literal("Bild-Overlay");
                                                case BLACK -> Component.literal("Schwarzes Overlay");
                                                case NONE -> Component.literal("Kein Hintergrund");
                                            }))
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("KitFilter"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Kit Filter Buttons Ein/Aus"))
                                        .description(OptionDescription.of(Component.literal("Kit Filter Buttons in Baupläne Inventaren ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().kitFilterButtonsEnabled, newVal -> HANDLER.instance().kitFilterButtonsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Amboss/Ofen"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Amboss"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Rate im Amboss anzeigen. Aus blendet die Rate auch im Clipboard aus.")))
                                        .binding(false,
                                                () -> HANDLER.instance().ambossRateEnabled,
                                                newVal -> HANDLER.instance().ambossRateEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ofen"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Rate im Schmelzofen anzeigen. Aus blendet die Rate auch im Clipboard aus.")))
                                        .binding(false,
                                                () -> HANDLER.instance().ofenRateEnabled,
                                                newVal -> HANDLER.instance().ofenRateEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für Amboss und Ofen (X/min ↔ X/h)",
                                        () -> HANDLER.instance().ambossOfenRateUnit,
                                        v -> HANDLER.instance().ambossOfenRateUnit = v))
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Schmied Tracker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Schmied Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Schmied Tracker aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().schmiedTrackerEnabled, newVal -> HANDLER.instance().schmiedTrackerEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<SchmiedItemDisplayMode>createBuilder()
                                        .name(Component.literal("Schmiedezustand Markierungs Art"))
                                        .description(OptionDescription.of(Component.literal("Rahmen oder Hintergrund für Schmiedezustand Items")))
                                        .binding(SchmiedItemDisplayMode.BORDER, () -> HANDLER.instance().schmiedTrackerItemDisplayMode, newVal -> HANDLER.instance().schmiedTrackerItemDisplayMode = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                                .enumClass(SchmiedItemDisplayMode.class)
                                                .formatValue(mode -> {
                                                    if (mode == SchmiedItemDisplayMode.BORDER) {
                                                        return Component.literal("Rahmen");
                                                    }
                                                    return Component.literal("Hintergrund");
                                                }))
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hide Uncraftable Button"))
                                        .description(OptionDescription.of(Component.literal("Hide Uncraftable Button in Baupläne Inventaren aktivieren")))
                                        .binding(true, () -> HANDLER.instance().hideUncraftableEnabled, newVal -> HANDLER.instance().hideUncraftableEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hide Wrong Class Button"))
                                        .description(OptionDescription.of(Component.literal("Hide Wrong Class Button in Baupläne Inventaren ein- oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().hideWrongClassEnabled && HANDLER.instance().showHideWrongClassButton, newVal -> {
                                            HANDLER.instance().hideWrongClassEnabled = newVal;
                                            HANDLER.instance().showHideWrongClassButton = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Frostgeschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Frostgeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().frostgeschmiedetEnabled, newVal -> HANDLER.instance().frostgeschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Frostgeschmiedete Items")))
                                        .binding(new Color(0x0066FF), () -> HANDLER.instance().frostgeschmiedetColor, newVal -> HANDLER.instance().frostgeschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Lavageschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Lavageschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().lavageschmiedetEnabled, newVal -> HANDLER.instance().lavageschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Lavageschmiedete Items")))
                                        .binding(new Color(0xcb0e0e), () -> HANDLER.instance().lavageschmiedetColor, newVal -> HANDLER.instance().lavageschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Titangeschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Titangeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().titangeschmiedetEnabled, newVal -> HANDLER.instance().titangeschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Titangeschmiedete Items")))
                                        .binding(new Color(0x0FD456), () -> HANDLER.instance().titangeschmiedetColor, newVal -> HANDLER.instance().titangeschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Drachengeschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Drachengeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().drachengeschmiedetEnabled, newVal -> HANDLER.instance().drachengeschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Drachengeschmiedete Items")))
                                        .binding(new Color(0xFF6600), () -> HANDLER.instance().drachengeschmiedetColor, newVal -> HANDLER.instance().drachengeschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Dämonengeschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Dämonengeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().daemonengeschmiedetEnabled, newVal -> HANDLER.instance().daemonengeschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Dämonengeschmiedete Items")))
                                        .binding(new Color(0xcf22c9), () -> HANDLER.instance().daemonengeschmiedetColor, newVal -> HANDLER.instance().daemonengeschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Blitzgeschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Blitzgeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().blitzgeschmiedetEnabled, newVal -> HANDLER.instance().blitzgeschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Blitzgeschmiedete Items")))
                                        .binding(new Color(0xFFD700), () -> HANDLER.instance().blitzgeschmiedetColor, newVal -> HANDLER.instance().blitzgeschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Sternengeschmiedet"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Rahmen für Sternengeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().sternengeschmiedetEnabled, newVal -> HANDLER.instance().sternengeschmiedetEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Farbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für Sternengeschmiedete Items")))
                                        .binding(new Color(0xFF00FF), () -> HANDLER.instance().sternengeschmiedetColor, newVal -> HANDLER.instance().sternengeschmiedetColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Regenbogen"))
                                        .description(OptionDescription.of(Component.literal("Regenbogen-Animation für Sternengeschmiedete Items Ein/Aus")))
                                        .binding(true, () -> HANDLER.instance().sternengeschmiedetRainbow, newVal -> HANDLER.instance().sternengeschmiedetRainbow = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .build())
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Aincraft"))
                        .tooltip(Component.literal("Einstellungen für Aincraft-bezogene Utilities"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Material Tracker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Material Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Material Tracker aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().materialTrackerEnabled && HANDLER.instance().showMaterialTracker, newVal -> {
                                            HANDLER.instance().materialTrackerEnabled = newVal;
                                            HANDLER.instance().showMaterialTracker = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für Materialien (X/min ↔ X/h)",
                                        () -> HANDLER.instance().materialTrackerRateUnit,
                                        v -> HANDLER.instance().materialTrackerRateUnit = v))
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Kill Tracker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Kill Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Kill Tracker aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().killsUtilityEnabled && HANDLER.instance().showKillsUtility, newVal -> {
                                            HANDLER.instance().killsUtilityEnabled = newVal;
                                            HANDLER.instance().showKillsUtility = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für Kills (KPM/KPH)",
                                        () -> HANDLER.instance().killsUtilityRateUnit,
                                        v -> HANDLER.instance().killsUtilityRateUnit = v))
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Überschriftenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für die Überschrift in der Kills-Anzeige")))
                                        .binding(new Color(0xFFFFFF00), () -> HANDLER.instance().killsUtilityHeaderColor, newVal -> HANDLER.instance().killsUtilityHeaderColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den Text in der Kills-Anzeige")))
                                        .binding(new Color(0xE6FFFFFF), () -> HANDLER.instance().killsUtilityTextColor, newVal -> HANDLER.instance().killsUtilityTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hintergrund anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Schwarzen Hintergrund hinter dem Kill Tracker anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().killsUtilityShowBackground, newVal -> HANDLER.instance().killsUtilityShowBackground = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Benötigte Kills anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeile 'Benötigte Kills' im Kill Tracker anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().killsUtilityShowRequiredKills, newVal -> HANDLER.instance().killsUtilityShowRequiredKills = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Nächste Ebene anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeile 'Nächste Ebene' im Kill Tracker anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().killsUtilityShowNextLevel, newVal -> HANDLER.instance().killsUtilityShowNextLevel = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Coin Tracker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Coin Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Liest Coins aus der HUD-Bossbar in Aincraft-Ebenen (floor_X) und zeigt Session-Statistiken an")))
                                        .binding(true, () -> HANDLER.instance().coinTrackerEnabled && HANDLER.instance().showCoinTracker, newVal -> {
                                            HANDLER.instance().coinTrackerEnabled = newVal;
                                            HANDLER.instance().showCoinTracker = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für Coins (CPM/CPH)",
                                        () -> HANDLER.instance().coinTrackerRateUnit,
                                        v -> HANDLER.instance().coinTrackerRateUnit = v))
                                .option(Option.<CoinTrackerDisplayMode>createBuilder()
                                        .name(Component.literal("CPM-Anzeige Position"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Wo Coins pro Minute angezeigt werden:\n"
                                                        + "• Overlay – CPM im Coin Tracker Overlay\n"
                                                        + "• Scoreboard – CPM im Scoreboard")))
                                        .binding(CoinTrackerDisplayMode.OVERLAY,
                                                () -> HANDLER.instance().coinTrackerDisplayMode,
                                                newVal -> HANDLER.instance().coinTrackerDisplayMode = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                                .enumClass(CoinTrackerDisplayMode.class)
                                                .formatValue(mode -> switch (mode) {
                                                    case OVERLAY -> Component.literal("Overlay");
                                                    case SCOREBOARD -> Component.literal("Scoreboard");
                                                }))
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Überschriftenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für die Überschrift im Coin Tracker")))
                                        .binding(new Color(0xFFFFFF00), () -> HANDLER.instance().coinTrackerHeaderColor, newVal -> HANDLER.instance().coinTrackerHeaderColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den Text im Coin Tracker")))
                                        .binding(new Color(0xE6FFFFFF), () -> HANDLER.instance().coinTrackerTextColor, newVal -> HANDLER.instance().coinTrackerTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hintergrund anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Schwarzen Hintergrund hinter dem Coin Tracker anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().coinTrackerShowBackground, newVal -> HANDLER.instance().coinTrackerShowBackground = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Fetzen Tracker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Fetzen Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Zeigt in Aincraft-Ebenen die gefarmten Pergamentfetzen: jeder gefundene Bauplan zählt 1/3 seines Fetzen-Preises im Bauplan Shop")))
                                        .binding(true, () -> HANDLER.instance().shredTrackerEnabled, newVal -> HANDLER.instance().shredTrackerEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für Pergamentfetzen (X/min ↔ X/h)",
                                        () -> HANDLER.instance().shredTrackerRateUnit,
                                        v -> HANDLER.instance().shredTrackerRateUnit = v))
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Überschriftenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für die Überschrift im Fetzen Tracker")))
                                        .binding(new Color(0xFFFFFF00), () -> HANDLER.instance().shredTrackerHeaderColor, newVal -> HANDLER.instance().shredTrackerHeaderColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den Text im Fetzen Tracker")))
                                        .binding(new Color(0xE6FFFFFF), () -> HANDLER.instance().shredTrackerTextColor, newVal -> HANDLER.instance().shredTrackerTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Hintergrund anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Schwarzen Hintergrund hinter dem Fetzen Tracker anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().shredTrackerShowBackground, newVal -> HANDLER.instance().shredTrackerShowBackground = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Kampf"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Alle Kampf-Animationen"))
                                        .description(OptionDescription.of(Component.literal("Schaltet alle Kampf-Animationen und -Töne aus, ohne die einzelnen Einstellungen zu ändern")))
                                        .binding(true, () -> HANDLER.instance().combatEffectsEnabled, newVal -> HANDLER.instance().combatEffectsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("HP-Leisten"))
                                        .description(OptionDescription.of(Component.literal("Ersetzt die Namen der Gegner durch eine HP-Leiste mit Name, Stack und HP")))
                                        .binding(true, () -> HANDLER.instance().combatMobBarsEnabled, newVal -> HANDLER.instance().combatMobBarsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Schadenszahlen"))
                                        .description(OptionDescription.of(Component.literal("Ersetzt die Schadenszahlen durch animierte Zahlen direkt am Gegner")))
                                        .binding(true, () -> HANDLER.instance().combatDamageNumbersEnabled, newVal -> HANDLER.instance().combatDamageNumbersEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Schadenszahlen bündeln"))
                                        .description(OptionDescription.of(Component.literal("Fasst schnelle Treffer auf denselben Gegner zu einer Summe zusammen")))
                                        .binding(true, () -> HANDLER.instance().combatDamageNumbersMerged, newVal -> HANDLER.instance().combatDamageNumbersMerged = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Schadenszahlen kürzen"))
                                        .description(OptionDescription.of(Component.literal("Kürzt große Zahlen ab 10.000")))
                                        .binding(true, () -> HANDLER.instance().combatDamageNumbersShort, newVal -> HANDLER.instance().combatDamageNumbersShort = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Treffer-Anzeige"))
                                        .description(OptionDescription.of(Component.literal("Das Fadenkreuz blitzt bei Treffern, Krits und Kills unterschiedlich auf")))
                                        .binding(true, () -> HANDLER.instance().combatHitMarkerEnabled, newVal -> HANDLER.instance().combatHitMarkerEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Opferungs-Animation"))
                                        .description(OptionDescription.of(Component.literal("Gegner, die durch den Machtkristall der Opferung sterben, schweben als Seelen nach oben")))
                                        .binding(true, () -> HANDLER.instance().combatSacrificeEnabled, newVal -> HANDLER.instance().combatSacrificeEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Opferung: Gegner schweben mit"))
                                        .description(OptionDescription.of(Component.literal("Zusätzlich zum Seelen-Effekt schwebt der Gegner selbst nach oben. Ausgeschaltet stirbt er normal am Boden")))
                                        .binding(true, () -> HANDLER.instance().combatSacrificeMobs, newVal -> HANDLER.instance().combatSacrificeMobs = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Opferungs-Zähler"))
                                        .description(OptionDescription.of(Component.literal("Ring um das Fadenkreuz mit den Kills bis zur nächsten Opferung. Mehrfachtreffer zählen mit. Verschwindet, wenn mehrere Opferungen ausbleiben")))
                                        .binding(true, () -> HANDLER.instance().combatSacrificeCounterEnabled, newVal -> HANDLER.instance().combatSacrificeCounterEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Multikill-Anzeige"))
                                        .description(OptionDescription.of(Component.literal("Zeigt über dem Fadenkreuz, wie viele Gegner fast gleichzeitig gestorben sind (ab 3)")))
                                        .binding(true, () -> HANDLER.instance().combatMultiKillEnabled, newVal -> HANDLER.instance().combatMultiKillEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Coins fliegen ins HUD"))
                                        .description(OptionDescription.of(Component.literal("Besiegte Gegner lassen Coins fallen, die oben in die Coin-Anzeige fliegen")))
                                        .binding(true, () -> HANDLER.instance().combatCoinsEnabled, newVal -> HANDLER.instance().combatCoinsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Materialien fliegen"))
                                        .description(OptionDescription.of(Component.literal("Materialien fallen aus den Gegnern und fliegen zur Anzeige über der Hotbar")))
                                        .binding(true, () -> HANDLER.instance().combatMaterialsEnabled, newVal -> HANDLER.instance().combatMaterialsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Übrige Partikel ausblenden"))
                                        .description(OptionDescription.of(Component.literal("Blendet auf den Ebenen alle Partikel aus, die nicht zu den Kampf-Animationen gehören")))
                                        .binding(false, () -> HANDLER.instance().combatHideParticles, newVal -> HANDLER.instance().combatHideParticles = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Meteor-Animation"))
                                        .description(OptionDescription.of(Component.literal("Ersetzt den Feuerball vom Aspekt des Meteors")))
                                        .binding(true, () -> HANDLER.instance().combatMeteorEnabled, newVal -> HANDLER.instance().combatMeteorEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Pyrolyse-Animation"))
                                        .description(OptionDescription.of(Component.literal("Ersetzt die Flammen vom Aspekt der Pyrolyse durch eine Feuerexplosion")))
                                        .binding(true, () -> HANDLER.instance().combatPyrolysisEnabled, newVal -> HANDLER.instance().combatPyrolysisEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Blitz-Animation"))
                                        .description(OptionDescription.of(Component.literal("Ersetzt die Blitze vom Aspekt des Blitzes")))
                                        .binding(true, () -> HANDLER.instance().combatLightningEnabled, newVal -> HANDLER.instance().combatLightningEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Kaskaden-Animation"))
                                        .description(OptionDescription.of(Component.literal("Ersetzt den Rauch vom Aspekt der Kaskade durch Energiebögen")))
                                        .binding(true, () -> HANDLER.instance().combatCascadeEnabled, newVal -> HANDLER.instance().combatCascadeEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Töne"))
                                        .description(OptionDescription.of(Component.literal("Töne zu den Animationen")))
                                        .binding(true, () -> HANDLER.instance().combatSoundsEnabled, newVal -> HANDLER.instance().combatSoundsEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Lautstärke der Töne"))
                                        .description(OptionDescription.of(Component.literal("Lautstärke in Prozent. Hängt sonst nur von der Gesamtlautstärke ab")))
                                        .binding(100, () -> HANDLER.instance().combatVolume, newVal -> HANDLER.instance().combatVolume = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(0, 100).step(1))
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Effektstärke"))
                                        .description(OptionDescription.of(Component.literal("Menge der Details und Anzahl gleichzeitiger Effekte in Prozent. Weniger schont die FPS")))
                                        .binding(100, () -> HANDLER.instance().combatEffectStrength, newVal -> HANDLER.instance().combatEffectStrength = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(10, 100).step(5))
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Karten"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Karten anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Karten Overlay anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().cardsStatuesEnabled && HANDLER.instance().cardEnabled && HANDLER.instance().showCard, newVal -> {
                                            HANDLER.instance().showCard = newVal;
                                            HANDLER.instance().cardEnabled = newVal;
                                            if (newVal) {
                                                HANDLER.instance().cardsStatuesEnabled = true;
                                            }
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<OverlayType>createBuilder()
                                        .name(Component.literal("Overlay-Typ"))
                                        .description(OptionDescription.of(Component.literal("Wähle den Hintergrund-Typ für die Karten:\n• Bild-Overlay \n• Schwarzes Overlay \n• Kein Hintergrund ")))
                                        .binding(OverlayType.CUSTOM, () -> HANDLER.instance().cardOverlayType, newVal -> {
                                            HANDLER.instance().cardOverlayType = newVal;
                                            HANDLER.save();
                                        })
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                            .enumClass(OverlayType.class)
                                            .formatValue(v -> switch (v) {
                                                case CUSTOM -> Component.literal("Bild-Overlay");
                                                case BLACK -> Component.literal("Schwarzes Overlay");
                                                case NONE -> Component.literal("Kein Hintergrund");
                                            }))
                                        .build())
                                .option(Option.<Float>createBuilder()
                                        .name(Component.literal("Text-Größe"))
                                        .description(OptionDescription.of(Component.literal("Text-Größe für Karten-Overlay (1.0 = normal, 1.5 = 50% größer)")))
                                        .binding(1.0f, () -> HANDLER.instance().cardTextScale, newVal -> HANDLER.instance().cardTextScale = newVal)
                                        .controller(opt -> FloatSliderControllerBuilder.create(opt)
                                                .range(1.0f, 1.5f)
                                                .step(0.1f))
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Statuen"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Statuen anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Statuen Overlay anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().cardsStatuesEnabled && HANDLER.instance().statueEnabled && HANDLER.instance().showStatue, newVal -> {
                                            HANDLER.instance().showStatue = newVal;
                                            HANDLER.instance().statueEnabled = newVal;
                                            if (newVal) {
                                                HANDLER.instance().cardsStatuesEnabled = true;
                                            }
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<OverlayType>createBuilder()
                                        .name(Component.literal("Overlay-Typ"))
                                        .description(OptionDescription.of(Component.literal("Wähle den Hintergrund-Typ für die Statuen:\n• Bild-Overlay \n• Schwarzes Overlay \n• Kein Hintergrund ")))
                                        .binding(OverlayType.CUSTOM, () -> HANDLER.instance().statueOverlayType, newVal -> {
                                            HANDLER.instance().statueOverlayType = newVal;
                                            HANDLER.save();
                                        })
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                            .enumClass(OverlayType.class)
                                            .formatValue(v -> switch (v) {
                                                case CUSTOM -> Component.literal("Bild-Overlay");
                                                case BLACK -> Component.literal("Schwarzes Overlay");
                                                case NONE -> Component.literal("Kein Hintergrund");
                                            }))
                                        .build())
                                .option(Option.<Float>createBuilder()
                                        .name(Component.literal("Text-Größe"))
                                        .description(OptionDescription.of(Component.literal("Text-Größe für Statuen-Overlay (1.0 = normal, 1.5 = 50% größer)")))
                                        .binding(1.0f, () -> HANDLER.instance().statueTextScale, newVal -> HANDLER.instance().statueTextScale = newVal)
                                        .controller(opt -> FloatSliderControllerBuilder.create(opt)
                                                .range(1.0f, 1.5f)
                                                .step(0.1f))
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Blueprint Tracker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Blueprint Tracker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Blueprint Tracker aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().blueprintViewerEnabled, newVal -> {
                                            HANDLER.instance().blueprintViewerEnabled = newVal;
                                            net.felix.utilities.Aincraft.blueprints.viewer.BPViewerUtility.resetHotkeyVisibility();
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Blueprint Tracker Overlay anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Blueprint Tracker Overlay anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showBlueprintViewer, newVal -> {
                                            HANDLER.instance().showBlueprintViewer = newVal;
                                            net.felix.utilities.Aincraft.blueprints.viewer.BPViewerUtility.resetHotkeyVisibility();
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<OverlayType>createBuilder()
                                        .name(Component.literal("Overlay-Typ"))
                                        .description(OptionDescription.of(Component.literal("Wähle den Hintergrund-Typ für den Blueprint Tracker:\n• Bild-Overlay \n• Schwarzes Overlay \n• Kein Hintergrund ")))
                                        .binding(OverlayType.CUSTOM, () -> HANDLER.instance().blueprintViewerOverlayType, newVal -> {
                                            HANDLER.instance().blueprintViewerOverlayType = newVal;
                                            HANDLER.save();
                                        })
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                            .enumClass(OverlayType.class)
                                            .formatValue(v -> switch (v) {
                                                case CUSTOM -> Component.literal("Bild-Overlay");
                                                case BLACK -> Component.literal("Schwarzes Overlay");
                                                case NONE -> Component.literal("Kein Hintergrund");
                                            }))
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Missing Mode"))
                                        .description(OptionDescription.of(Component.literal("Im Missing Mode werden nur fehlende Baupläne angezeigt. Gefundene Baupläne werden ausgeblendet.")))
                                        .binding(false, () -> HANDLER.instance().blueprintViewerMissingMode, newVal -> HANDLER.instance().blueprintViewerMissingMode = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Haken im Moblexicon"))
                                        .description(OptionDescription.of(Component.literal("Zeigt im Moblexicon grüne Haken bzw. rote Kreuze bei Bauplan-Tooltips (nur dort, keine anderen Menüs).")))
                                        .binding(false, () -> HANDLER.instance().moblexiconBlueprintCheckmarksEnabled, newVal -> HANDLER.instance().moblexiconBlueprintCheckmarksEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .build())
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Farmwelt"))
                        .tooltip(Component.literal("Einstellungen für Farmwelt-bezogene Utilities"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Informations Anzeige"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Informationen für Module"))
                                        .description(OptionDescription.of(Component.literal("Informationen für Module in Inventaren anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showModuleInformation, newVal -> HANDLER.instance().showModuleInformation = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Informationen für Lizenzen"))
                                        .description(OptionDescription.of(Component.literal("Informationen für Lizenzen in Inventaren anzeigen oder ausblenden")))
                                        .binding(true, () -> HANDLER.instance().showLicenseInformation, newVal -> HANDLER.instance().showLicenseInformation = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Holzfäller/Bergbau"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Holzfäller/Bergbau Overlay ein/aus"))
                                        .description(OptionDescription.of(Component.literal("Aktiviert oder deaktiviert sowohl das Holzfäller- als auch das Bergbau-Overlay")))
                                        .binding(true, () -> {
                                            var c = HANDLER.instance();
                                            return c.miningLumberjackOverlayEnabled
                                                    && ((c.miningOverlayEnabled && c.showMiningOverlay)
                                                    || (c.lumberjackOverlayEnabled && c.showLumberjackOverlay));
                                        }, newVal -> {
                                            var c = HANDLER.instance();
                                            c.miningLumberjackOverlayEnabled = newVal;
                                            c.miningOverlayEnabled = newVal;
                                            c.lumberjackOverlayEnabled = newVal;
                                            c.showMiningOverlay = newVal;
                                            c.showLumberjackOverlay = newVal;
                                        })
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für XP (XP/Min ↔ XP/h)",
                                        () -> HANDLER.instance().miningLumberjackRateUnit,
                                        v -> HANDLER.instance().miningLumberjackRateUnit = v))
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Überschriftenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für die Überschriften (Bergbau/Holzfäller)")))
                                        .binding(new Color(0xFFFFFF00), () -> HANDLER.instance().miningLumberjackOverlayHeaderColor, newVal -> HANDLER.instance().miningLumberjackOverlayHeaderColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den normalen Text im Holzfäller/Bergbau Overlay")))
                                        .binding(new Color(0xFFFFFFFF), () -> HANDLER.instance().miningLumberjackOverlayTextColor, newVal -> HANDLER.instance().miningLumberjackOverlayTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Collection"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Collection Overlay ein/aus"))
                                        .description(OptionDescription.of(Component.literal("Collection Overlay aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().showCollectionOverlay, newVal -> HANDLER.instance().showCollectionOverlay = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(rateUnitOption("Rate-Einheit",
                                        "Rate-Einheit für Blöcke und Ressourcen (X/min ↔ X/h)",
                                        () -> HANDLER.instance().resourceTrackerRateUnit,
                                        v -> HANDLER.instance().resourceTrackerRateUnit = v))
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Überschriftenfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für die Überschrift (Collection:)")))
                                        .binding(new Color(0xFFFFFF00), () -> HANDLER.instance().collectionOverlayHeaderColor, newVal -> HANDLER.instance().collectionOverlayHeaderColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Color>createBuilder()
                                        .name(Component.literal("Textfarbe"))
                                        .description(OptionDescription.of(Component.literal("Farbe für den normalen Text im Collection Overlay")))
                                        .binding(new Color(0xFFFFFFFF), () -> HANDLER.instance().collectionOverlayTextColor, newVal -> HANDLER.instance().collectionOverlayTextColor = newVal)
                                        .controller(ColorControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Benötigte Blöcke anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeigt die noch benötigten Blöcke bis zur nächsten Collection im Overlay")))
                                        .binding(true, () -> HANDLER.instance().collectionOverlayShowBlocksNeeded, newVal -> HANDLER.instance().collectionOverlayShowBlocksNeeded = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Benötigte Zeit anzeigen"))
                                        .description(OptionDescription.of(Component.literal("Zeigt die geschätzte Zeit bis zur nächsten Collection im Overlay")))
                                        .binding(true, () -> HANDLER.instance().collectionOverlayShowTimeToNext, newVal -> HANDLER.instance().collectionOverlayShowTimeToNext = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ressourcen/min aktivieren"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Ressourcen pro Minute berechnen und anzeigen (Collection-Overlay oder Scoreboard)")))
                                        .binding(false,
                                                () -> HANDLER.instance().resourceTrackerRateEnabled,
                                                newVal -> HANDLER.instance().resourceTrackerRateEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<ResourceTrackerDisplayMode>createBuilder()
                                        .name(Component.literal("Ressourcen/min-Anzeige Position"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Wo Ressourcen pro Minute angezeigt werden:\n"
                                                        + "• Overlay – im Collection-Overlay\n"
                                                        + "• Scoreboard – hinter dem Ressourcennamen im Scoreboard")))
                                        .binding(ResourceTrackerDisplayMode.OVERLAY,
                                                () -> HANDLER.instance().resourceTrackerDisplayMode,
                                                newVal -> HANDLER.instance().resourceTrackerDisplayMode = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                                .enumClass(ResourceTrackerDisplayMode.class)
                                                .formatValue(mode -> switch (mode) {
                                                    case OVERLAY -> Component.literal("Overlay");
                                                    case SCOREBOARD -> Component.literal("Scoreboard");
                                                }))
                                        .build())
                                .build())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Farmzone"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ressourcen-Anzeige"))
                                        .description(OptionDescription.of(Component.literal("Zeigt unter den Seelen den Bestand der Ressource im aktuellen Biom. Position und Größe im F6-Menü")))
                                        .binding(true, () -> HANDLER.instance().farmzoneResourceBarEnabled, newVal -> HANDLER.instance().farmzoneResourceBarEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Fliegende Blöcke"))
                                        .description(OptionDescription.of(Component.literal("Abgebaute Blöcke fliegen in die Ressourcen-Anzeige")))
                                        .binding(true, () -> HANDLER.instance().farmzoneBlockFlightEnabled, newVal -> HANDLER.instance().farmzoneBlockFlightEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Ertrag pro Block"))
                                        .description(OptionDescription.of(Component.literal("Zeigt am fliegenden Block, wie viel er gebracht hat")))
                                        .binding(true, () -> HANDLER.instance().farmzoneBlockYieldEnabled, newVal -> HANDLER.instance().farmzoneBlockYieldEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Effekt für Erzbrecher und Holzhacker"))
                                        .description(OptionDescription.of(Component.literal("Animation, wenn ein Modul mehrere Blöcke auf einmal abbaut")))
                                        .binding(true, () -> HANDLER.instance().farmzoneMultiBreakEffectEnabled, newVal -> HANDLER.instance().farmzoneMultiBreakEffectEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Schockwellen und Strahlen"))
                                        .description(OptionDescription.of(Component.literal("Zusätzliche Schockwellen, Strahlen und ein Finale beim Effekt der Module")))
                                        .binding(false, () -> HANDLER.instance().farmzoneShockwavesEnabled, newVal -> HANDLER.instance().farmzoneShockwavesEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Kombo"))
                                        .description(OptionDescription.of(Component.literal("Zählt neben der Ressourcen-Anzeige die Blöcke, die ohne längere Pause abgebaut wurden")))
                                        .binding(true, () -> HANDLER.instance().farmzoneComboEnabled, newVal -> HANDLER.instance().farmzoneComboEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Töne für Erzbrecher und Holzhacker"))
                                        .description(OptionDescription.of(Component.literal("Aufsteigende Tonfolge zum Effekt der Module. Ersetzt den Ton des Servers")))
                                        .binding(true, () -> HANDLER.instance().farmzoneMultiBreakSoundEnabled, newVal -> HANDLER.instance().farmzoneMultiBreakSoundEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Lautstärke der Modul-Töne"))
                                        .description(OptionDescription.of(Component.literal("Lautstärke in Prozent. Hängt sonst nur von der Gesamtlautstärke ab")))
                                        .binding(100, () -> HANDLER.instance().farmzoneMultiBreakVolume, newVal -> HANDLER.instance().farmzoneMultiBreakVolume = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(0, 100).step(1))
                                        .build())
                                .option(Option.<Integer>createBuilder()
                                        .name(Component.literal("Effektstärke für Erzbrecher und Holzhacker"))
                                        .description(OptionDescription.of(Component.literal("Menge der Details, Helligkeit und Größe des Moduleffekts in Prozent. 0 zeichnet nur einen minimalen Effekt")))
                                        .binding(100, () -> HANDLER.instance().farmzoneMultiBreakStrength, newVal -> HANDLER.instance().farmzoneMultiBreakStrength = newVal)
                                        .controller(opt -> IntegerSliderControllerBuilder.create(opt).range(0, 200).step(5))
                                        .build())
                                .build())
                        .build())
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Verschiedenes"))
                        .tooltip(Component.literal("Verschiedene Einstellungen"))
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("F6 Menü"))
                                .option(Option.<F6ButtonPlace>createBuilder()
                                        .name(Component.literal("Position der F6-Buttons"))
                                        .description(OptionDescription.of(Component.literal(
                                                "Oben ist die aktuelle Leiste. Unten setzt sie wieder an den unteren Rand.")))
                                        .binding(F6ButtonPlace.TOP,
                                                () -> HANDLER.instance().f6ButtonPlace,
                                                newVal -> HANDLER.instance().f6ButtonPlace = newVal)
                                        .controller(opt -> EnumControllerBuilder.create(opt)
                                                .enumClass(F6ButtonPlace.class)
                                                .formatValue(place -> Component.literal(
                                                        place == F6ButtonPlace.BOTTOM ? "Unten" : "Oben")))
                                        .build())
                                .build())
                        .group(buildDataTrackingGroup())
                        .group(buildLeaderboardsAndIconsGroup())
                        .group(OptionGroup.createBuilder()
                                .name(Component.literal("Update Checker"))
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Update Checker aktivieren"))
                                        .description(OptionDescription.of(Component.literal("Automatische Update-Prüfung beim Server-Beitritt aktivieren oder deaktivieren")))
                                        .binding(true, () -> HANDLER.instance().updateCheckerEnabled, newVal -> HANDLER.instance().updateCheckerEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .build())
                        .build())
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Debug"))
                        .tooltip(Component.literal("Debug-Einstellungen für Entwickler und fortgeschrittene Benutzer"))
                        
                        .option(Option.<Boolean>createBuilder()
                                .name(Component.literal("Blueprint Debugging"))
                                .description(OptionDescription.of(Component.literal("Aktiviert Debug-Nachrichten und -Commands für das Blueprint-System")))
                                .binding(false, () -> HANDLER.instance().blueprintDebugging, newVal -> HANDLER.instance().blueprintDebugging = newVal)
                                .controller(TickBoxControllerBuilder::create)
                                .build())
                        .option(Option.<Boolean>createBuilder()
                                .name(Component.literal("Leaderboard Debugging"))
                                .description(OptionDescription.of(Component.literal("Aktiviert Debug-Nachrichten und -Commands für das Leaderboard-System")))
                                .binding(false, () -> HANDLER.instance().leaderboardDebugging, newVal -> HANDLER.instance().leaderboardDebugging = newVal)
                                .controller(TickBoxControllerBuilder::create)
                                .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Chat Debugging"))
                                        .description(OptionDescription.of(Component.literal(
                                        "Debug-Logs für CCLive-Chat und Item-Shares (Kopieren, Upload, Resolve)")))
                                        .binding(false, () -> HANDLER.instance().chatDebugging, newVal -> HANDLER.instance().chatDebugging = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                                .option(Option.<Boolean>createBuilder()
                                        .name(Component.literal("Build-Share"))
                                        .description(OptionDescription.of(Component.literal(
                                        "Build aus Ausrüstung-/Karten-Inventar erkennen, Übersicht anzeigen und hochladen")))
                                        .binding(true, () -> HANDLER.instance().buildShareEnabled, newVal -> HANDLER.instance().buildShareEnabled = newVal)
                                        .controller(TickBoxControllerBuilder::create)
                                        .build())
                        .option(Option.<Boolean>createBuilder()
                                .name(Component.literal("Player Stats Debugging"))
                                .description(OptionDescription.of(Component.literal("Aktiviert Debug-Nachrichten für Player-Stats und den Schmiedeskill im Chat und in der Konsole")))
                                .binding(false, () -> HANDLER.instance().playerStatsDebugging, newVal -> HANDLER.instance().playerStatsDebugging = newVal)
                                .controller(TickBoxControllerBuilder::create)
                                .build())

                        .option(Option.<Boolean>createBuilder()
                                .name(Component.literal("Farmzone Debug Tracker"))
                                .description(OptionDescription.of(Component.literal("Loggt in der Farmzone jeden Blockwechsel und jeden Modul-Ton mit der Entscheidung des Detektors. Standardmäßig aus")))
                                .binding(false, () -> HANDLER.instance().farmzoneDebugTracker, newVal -> HANDLER.instance().farmzoneDebugTracker = newVal)
                                .controller(TickBoxControllerBuilder::create)
                                .build())
                        .option(Option.<Boolean>createBuilder()
                                .name(Component.literal("Debug Funktionen"))
                                .description(OptionDescription.of(Component.literal("Debug Funktionen\n-ItemHoverLogger (F8)\n-InventoryNameLogger (F9)\n-ScoreboardLogger (F10)\n-BossBarLogger (F12)")))
                                .binding(false, () -> HANDLER.instance().debugFunctionsEnabled, newVal -> HANDLER.instance().debugFunctionsEnabled = newVal)
                                .controller(TickBoxControllerBuilder::create)
                                .build())
                        .build())
                .categories(net.felix.api.CCLiveAddons.configCategories())
                .save(() -> {
                    HANDLER.save();
                    net.felix.api.CCLiveAddons.saveOptions();
                })
                .build();
        return net.felix.utilities.Overall.ui.UiConfigScreen.createOrFallback(lib, parent);
    }

    private static Option<RateDisplayUnit> rateUnitOption(
            String name,
            String description,
            java.util.function.Supplier<RateDisplayUnit> getter,
            java.util.function.Consumer<RateDisplayUnit> setter) {
        return Option.<RateDisplayUnit>createBuilder()
                .name(Component.literal(name))
                .description(OptionDescription.of(Component.literal(description)))
                .binding(RateDisplayUnit.PER_MINUTE, getter, setter)
                .controller(opt -> EnumControllerBuilder.create(opt)
                        .enumClass(RateDisplayUnit.class)
                        .formatValue(unit -> Component.literal(
                                RateDisplayUnit.orDefault(unit) == RateDisplayUnit.PER_HOUR ? "X/h" : "X/min")))
                .build();
    }
} 
