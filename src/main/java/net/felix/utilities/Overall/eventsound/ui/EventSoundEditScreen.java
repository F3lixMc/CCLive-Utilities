package net.felix.utilities.Overall.eventsound.ui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.eventsound.config.EventSoundStore;
import net.felix.utilities.Overall.eventsound.data.EventSoundKind;
import net.felix.utilities.Overall.eventsound.data.EventSoundMatchMode;
import net.felix.utilities.Overall.eventsound.data.EventSoundRule;
import net.felix.utilities.Overall.eventsound.sound.EventSoundLibrary;
import net.felix.utilities.Overall.eventsound.sound.EventSoundPlayer;
import net.felix.utilities.Overall.itemviewer.data.ItemCatalog;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.tooltip.TooltipColors;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Sounddatei und Lautstärke für ein Event.
 */
public final class EventSoundEditScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 380;
    private static final int ROW_HEIGHT = 16;
    private static final int FOOTER_PADDING = UiTheme.PADDING + UiTheme.BUTTON_HEIGHT + UiTheme.GAP;
    private static final String CHOOSE_SOUND = "Wähle einen Sound";
    private static final String NEED_MESSAGE = "Bitte eine Nachricht eingeben";
    private static final String MAX_TIME_LABEL = "Max. Spielzeit:";
    private static final String EMPTY_DURATION_HINT = "Leer = volle Länge";
    private static final String[] INFO_LINES = {
            "#Text",
            "Nur der Nachrichtentext wird verglichen.",
            "Farbcodes werden ignoriert.",
            "Groß- und Kleinschreibung muss stimmen.",
            "#Herkunft",
            "Spieler: Nur Nachrichten die vom Spieler kommen",
            "Server: Nur Nachrichten die vom Server kommen",
            "Wenn beide an, aus beiden Quellen",
            "Wenn beide aus, kommt kein Sound.",
            "#Vergleich",
            "Enthält: die Eingabe kommt in der Chat Nachricht vor.",
            "Entspricht: die Eingabe muss mit der Nachricht übereinstimmen.",
            "#Platzhalter",
            "Benutze <name> um einen Platzhalter zu setzen.",
            "<name> entspricht einem Wort.",
            "Beispiel: Du hast <name>fragment gefunden.",
            "Würde bei: 'Du hast Erz-Talismanfragment gefunden' auslösen."
    };

    private final Screen listScreen;
    private final EventSoundRule draft;
    private final UiScrollArea bodyScroll = new UiScrollArea();
    private final UiScrollArea dropdownScroll = new UiScrollArea();
    private final List<AbstractWidget> bodyWidgets = new ArrayList<>();

    private UiButton auswahlButton;
    private UiButton browseButton;
    private UiButton playButton;
    private UiButton stopButtonWidget;
    private UiButton saveButton;
    private UiButton cancelButton;
    private UiButton folderButton;
    private UiSearchField patternBox;
    private UiSearchField durationBox;
    private UiToggle fromPlayerToggle;
    private UiToggle fromServerToggle;
    private UiToggle exactMatchToggle;
    private UiToggle containsMatchToggle;

    private String durationInput;
    private boolean dropdownOpen;
    private boolean draggingVolume;
    private int browseToken;
    private boolean infoHovered;
    private int infoX;
    private int infoY;
    private String status = "";
    private boolean chooseSound;
    private int sliderX;
    private int sliderY;
    private int sliderWidth;
    private int blueprintMessageY;

    public EventSoundEditScreen(Screen listScreen, EventSoundRule draft) {
        super(Component.literal("Sound"));
        this.listScreen = listScreen;
        this.draft = draft;
        this.durationInput = EventSoundRule.formatMaxSeconds(draft.maxSeconds);
    }

    @Override
    protected void init() {
        super.init();
        if (patternBox != null && draft.kind == EventSoundKind.CUSTOM) {
            draft.pattern = patternBox.getValue() == null ? "" : patternBox.getValue();
        }
        if (durationBox != null && durationBox.getValue() != null) {
            durationInput = durationBox.getValue();
        }

        clearWidgets();
        bodyWidgets.clear();

        auswahlButton = EventSoundUi.button("Auswahl", UiButton.Variant.NORMAL, () -> {
            dropdownOpen = !dropdownOpen;
            if (dropdownOpen) {
                dropdownScroll.setScrollOffset(0);
            }
        }, 0, 0, 70, UiTheme.BUTTON_HEIGHT, "Gespeicherten Sound auswählen");
        browseButton = EventSoundUi.button("Durchsuchen", UiButton.Variant.NORMAL, this::browse,
            0, 0, 90, UiTheme.BUTTON_HEIGHT, "Sounddatei vom Computer wählen");
        playButton = EventSoundUi.button("♪", UiButton.Variant.NORMAL, this::playDraft,
            0, 0, 20, UiTheme.BUTTON_HEIGHT, "Sound abspielen");
        stopButtonWidget = EventSoundUi.stopButton(0, 0);

        addBodyWidget(auswahlButton);
        addBodyWidget(browseButton);
        addBodyWidget(playButton);
        addBodyWidget(stopButtonWidget);

        durationBox = new UiSearchField(this.font, 0, 0, 72, UiTheme.BUTTON_HEIGHT, Component.literal(MAX_TIME_LABEL));
        durationBox.setPlaceholder("Sekunden");
        durationBox.setMaxLength(16);
        durationBox.setValue(durationInput == null ? "" : durationInput);
        addBodyWidget(durationBox);

        if (draft.kind == EventSoundKind.CUSTOM) {
            patternBox = new UiSearchField(this.font, 0, 0, 80, UiTheme.BUTTON_HEIGHT, Component.literal("Nachricht"));
            patternBox.setPlaceholder("Nachricht");
            patternBox.setMaxLength(256);
            patternBox.setValue(draft.pattern == null ? "" : draft.pattern);
            addBodyWidget(patternBox);

            fromPlayerToggle = new UiToggle(0, 0, 10, UiTheme.ROW, Component.literal("Gesendet von Spieler"),
                draft.fromPlayer, val -> draft.fromPlayer = val);
            fromServerToggle = new UiToggle(0, 0, 10, UiTheme.ROW, Component.literal("Gesendet von Server"),
                draft.fromServer, val -> draft.fromServer = val);
            exactMatchToggle = new UiToggle(0, 0, 10, UiTheme.ROW, Component.literal("Entspricht genau der Eingabe"),
                draft.matchMode == EventSoundMatchMode.EXACT, val -> {
                    if (val) {
                        draft.matchMode = EventSoundMatchMode.EXACT;
                        if (containsMatchToggle != null) {
                            containsMatchToggle.setValue(false, false);
                        }
                    } else if (draft.matchMode == EventSoundMatchMode.EXACT && exactMatchToggle != null) {
                        exactMatchToggle.setValue(true, false);
                    }
                });
            containsMatchToggle = new UiToggle(0, 0, 10, UiTheme.ROW, Component.literal("Enthält die Eingabe"),
                draft.matchMode == EventSoundMatchMode.CONTAINS, val -> {
                    if (val) {
                        draft.matchMode = EventSoundMatchMode.CONTAINS;
                        if (exactMatchToggle != null) {
                            exactMatchToggle.setValue(false, false);
                        }
                    } else if (draft.matchMode == EventSoundMatchMode.CONTAINS && containsMatchToggle != null) {
                        containsMatchToggle.setValue(true, false);
                    }
                });
            addBodyWidget(fromPlayerToggle);
            addBodyWidget(fromServerToggle);
            addBodyWidget(exactMatchToggle);
            addBodyWidget(containsMatchToggle);
        }

        saveButton = EventSoundUi.button("Speichern", UiButton.Variant.PRIMARY, this::save,
            0, 0, 90, UiTheme.BUTTON_HEIGHT, null);
        cancelButton = EventSoundUi.button("Abbrechen", UiButton.Variant.NORMAL, this::onClose,
            0, 0, 90, UiTheme.BUTTON_HEIGHT, null);
        addRenderableWidget(saveButton);
        addRenderableWidget(cancelButton);

        folderButton = EventSoundUi.button("", UiButton.Variant.NORMAL, this::openFolder,
            0, 0, 20, 20, "Sound-Ordner öffnen");
        folderButton.visible = false;
        addWidget(folderButton);

        placeWidgets();
    }

    private void addBodyWidget(AbstractWidget widget) {
        bodyWidgets.add(widget);
        addWidget(widget);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        placeWidgets();
        placeFolderButton();

        UiPanel.drawBackdrop(context, this.width, this.height);
        String titleText = draft.kind == EventSoundKind.CUSTOM ? "Custom" : draft.listLabel();
        UiPanel.drawPanel(context, this.font, titleText, panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        if (draft.kind == EventSoundKind.SMITHING) {
            int gx = gearX();
            int gy = gearY();
            drawGear(context, gx, gy, mouseX, mouseY);
            if (EventSoundUi.inside(mouseX, mouseY, gx, gy, 14, 14)) {
                EventSoundUi.hoverTip(context, this.font, gearTip(), mouseX, mouseY);
            }
        }

        // Render footer buttons (fixed)
        super.extractRenderState(context, mouseX, mouseY, delta);

        int vx = viewportX();
        int vy = viewportY();
        int vw = viewportInnerWidth();
        int vh = viewportHeight();

        context.enableScissor(vx, vy, vx + vw, vy + vh);
        renderBodyText(context, mouseX, mouseY);
        context.disableScissor();

        bodyScroll.renderWidgets(context, mouseX, mouseY, delta, vx, vy, vw, vh, bodyWidgets);
        bodyScroll.drawScrollbar(context, contentX() + contentWidth() - UiScrollArea.scrollbarWidth(), vy, vh);

        if (draft.kind == EventSoundKind.CUSTOM && infoHovered) {
            drawInfo(context, mouseX, mouseY);
        }
        if (dropdownOpen && auswahlButton != null) {
            drawDropdown(context, mouseX, mouseY);
            drawOpenFolderButton(context, mouseX, mouseY, delta);
        }
    }

    private void renderBodyText(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        int x = viewportX();
        int vw = viewportInnerWidth();
        if (draft.kind == EventSoundKind.CUSTOM) {
            if (NEED_MESSAGE.equals(status)) {
                EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, status, vw),
                    x, bodyY(24), UiTheme.DANGER);
            }
            EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, soundLabel(), vw),
                x, bodyY(164), soundLabelColor());
            drawMaxTimeLabel(context, x, bodyY(184));
            drawDurationHint(context);
            drawVolumeBar(context);
            infoHovered = inViewport(mouseX, mouseY) && EventSoundUi.inside(mouseX, mouseY, infoX, infoY, 20, 20);
            drawInfoMark(context);
            if (!status.isEmpty() && !NEED_MESSAGE.equals(status) && stopButtonWidget != null) {
                int sx = stopButtonWidget.getX() + stopButtonWidget.getWidth() + 6;
                EventSoundUi.text(context, this.font,
                    EventSoundUi.trim(this.font, status, Math.max(20, x + vw - sx)),
                    sx, stopButtonWidget.getY() + 6, UiTheme.DANGER);
            }
            return;
        }

        EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, soundLabel(), vw),
            x, bodyY(26), soundLabelColor());
        drawMaxTimeLabel(context, x, bodyY(44));
        drawDurationHint(context);
        drawVolumeBar(context);

        if (draft.kind == EventSoundKind.BLUEPRINT) {
            int gx = blueprintGearX();
            int gy = blueprintMessageY + 3;
            EventSoundUi.drawBlueprintMessage(context, this.font, x, blueprintMessageY, Math.max(20, gx - 6 - x), draft.target, blueprintColor());
            drawGear(context, gx, gy, mouseX, mouseY);
            if (inViewport(mouseX, mouseY) && EventSoundUi.inside(mouseX, mouseY, gx, gy, 16, 16)) {
                EventSoundUi.hoverTip(context, this.font, "Bauplan ändern", mouseX, mouseY);
            }
        }

        if (!status.isEmpty() && stopButtonWidget != null) {
            int sx = stopButtonWidget.getX() + stopButtonWidget.getWidth() + 6;
            EventSoundUi.text(context, this.font,
                EventSoundUi.trim(this.font, status, Math.max(20, x + vw - sx)),
                sx, stopButtonWidget.getY() + 6, UiTheme.DANGER);
        }
    }

    private void drawVolumeBar(GuiGraphicsExtractor context) {
        EventSoundUi.text(context, this.font, "Lautstärke: " + Math.round(draft.volume * 100f) + "%",
            sliderX, sliderY - 12, UiTheme.TEXT);
        context.fill(sliderX, sliderY, sliderX + sliderWidth, sliderY + 8, UiTheme.SURFACE);
        UiPanel.drawBorder(context, sliderX, sliderY, sliderWidth, 8, UiTheme.BORDER);
        int fill = Math.round(sliderWidth * draft.volume);
        if (fill > 0) {
            context.fill(sliderX + 1, sliderY + 1, sliderX + Math.max(1, fill - 1), sliderY + 7, UiTheme.ACCENT);
        }
        int knobX = Math.max(sliderX, Math.min(sliderX + sliderWidth - 4, sliderX + fill - 2));
        context.fill(knobX, sliderY - 2, knobX + 4, sliderY + 10, UiTheme.TEXT);
    }

    private void placeWidgets() {
        int contentH = bodyContentHeight();
        int viewH = viewportHeight();
        bodyScroll.setViewHeight(viewH);
        bodyScroll.setContentHeight(contentH);
        bodyScroll.setScrollOffset(bodyScroll.getScrollOffset());

        int x = viewportX();
        int inner = viewportInnerWidth();
        int playW = Math.min(20, Math.max(1, inner / 5));
        int gap = inner > 60 ? 4 : 2;
        int rest = Math.max(0, inner - playW - gap * 2);
        int auswahlW = Math.min(70, Math.max(1, rest / 2));
        int browseW = Math.min(90, Math.max(1, rest - auswahlW));

        if (draft.kind == EventSoundKind.CUSTOM) {
            int fieldWidth = Math.max(16, inner - 26);
            if (patternBox != null) {
                patternBox.setX(x);
                patternBox.setY(bodyY(0));
                patternBox.setWidth(fieldWidth);
                patternBox.setHeight(UiTheme.BUTTON_HEIGHT);
            }
            infoX = x + fieldWidth + 6;
            infoY = bodyY(0);

            placeToggle(fromPlayerToggle, x, bodyY(38), inner);
            placeToggle(fromServerToggle, x, bodyY(62), inner);
            placeToggle(exactMatchToggle, x, bodyY(88), inner);
            placeToggle(containsMatchToggle, x, bodyY(112), inner);

            int soundRowY = bodyY(140);
            move(auswahlButton, x, soundRowY, auswahlW, UiTheme.BUTTON_HEIGHT);
            move(browseButton, x + auswahlW + gap, soundRowY, browseW, UiTheme.BUTTON_HEIGHT);
            move(playButton, x + auswahlW + gap + browseW + gap, soundRowY, playW, UiTheme.BUTTON_HEIGHT);
            placeDurationBox(x, bodyY(184), inner);
            sliderX = x;
            sliderWidth = inner;
            sliderY = bodyY(236);
            move(stopButtonWidget, x, bodyY(254), Math.min(56, inner), UiTheme.BUTTON_HEIGHT);
        } else {
            int soundRowY = bodyY(0);
            move(auswahlButton, x, soundRowY, auswahlW, UiTheme.BUTTON_HEIGHT);
            move(browseButton, x + auswahlW + gap, soundRowY, browseW, UiTheme.BUTTON_HEIGHT);
            move(playButton, x + auswahlW + gap + browseW + gap, soundRowY, playW, UiTheme.BUTTON_HEIGHT);
            placeDurationBox(x, bodyY(44), inner);
            sliderX = x;
            sliderWidth = inner;
            sliderY = bodyY(96);
            blueprintMessageY = bodyY(114);
            int stopY = draft.kind == EventSoundKind.BLUEPRINT ? bodyY(144) : bodyY(114);
            move(stopButtonWidget, x, stopY, Math.min(56, inner), UiTheme.BUTTON_HEIGHT);
        }

        bodyScroll.updateWidgetVisibility(viewportX(), viewportY(), viewportInnerWidth(), viewportHeight(), bodyWidgets);

        int footerY = footerY();
        int fullW = contentWidth();
        int saveW = Math.min(90, Math.max(1, (fullW - UiTheme.GAP) / 2));
        int cancelW = Math.min(90, Math.max(1, fullW - saveW - UiTheme.GAP));
        int footerStartX = contentX() + Math.max(0, (fullW - (saveW + UiTheme.GAP + cancelW)) / 2);
        move(saveButton, footerStartX, footerY, saveW, UiTheme.BUTTON_HEIGHT);
        move(cancelButton, footerStartX + saveW + UiTheme.GAP, footerY, cancelW, UiTheme.BUTTON_HEIGHT);
    }

    private void placeToggle(UiToggle toggle, int x, int y, int width) {
        if (toggle == null) {
            return;
        }
        toggle.setX(x);
        toggle.setY(y);
        toggle.setWidth(width);
        toggle.setHeight(UiTheme.ROW);
    }

    private void placeDurationBox(int x, int y, int inner) {
        if (durationBox == null) {
            return;
        }
        int labelWidth = this.font.width(MAX_TIME_LABEL);
        int fieldWidth = Math.max(36, Math.min(80, inner - labelWidth - 8));
        durationBox.setX(x + labelWidth + 6);
        durationBox.setY(y);
        durationBox.setWidth(fieldWidth);
        durationBox.setHeight(UiTheme.BUTTON_HEIGHT);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        placeWidgets();
        placeFolderButton();
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        double mouseX = event.x();
        double mouseY = event.y();

        if (button == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), mouseX, mouseY)) {
                onClose();
                return true;
            }
            if (folderButton != null && folderButton.visible && folderButton.isMouseOver(mouseX, mouseY)) {
                return folderButton.mouseClicked(event, doubled);
            }
            if (dropdownOpen && overDropdown(mouseX, mouseY)) {
                clickDropdown(mouseX, mouseY);
                return true;
            }
            if (draft.kind == EventSoundKind.SMITHING && EventSoundUi.inside(mouseX, mouseY, gearX(), gearY(), 14, 14)) {
                openTargetSettings();
                return true;
            }
            if (draft.kind == EventSoundKind.BLUEPRINT && inViewport(mouseX, mouseY)
                    && EventSoundUi.inside(mouseX, mouseY, blueprintGearX(), blueprintMessageY + 3, 16, 16)) {
                openTargetSettings();
                return true;
            }
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (bodyScroll.mouseClicked(mouseX, mouseY, button, trackX, viewportY(), viewportHeight())) {
                placeWidgets();
                return true;
            }
            if (inViewport(mouseX, mouseY) && EventSoundUi.inside(mouseX, mouseY, sliderX, sliderY - 4, sliderWidth, 16)) {
                draggingVolume = true;
                setVolume(mouseX);
                dropdownOpen = false;
                return true;
            }
            boolean onAuswahl = auswahlButton != null && auswahlButton.isMouseOver(mouseX, mouseY) && inViewport(mouseX, mouseY);
            boolean onFolder = folderButton != null && folderButton.visible && folderButton.isMouseOver(mouseX, mouseY);
            if (!onAuswahl && !onFolder) {
                dropdownOpen = false;
            }
        }
        if (!bodyScroll.isMouseInViewport(mouseX, mouseY, viewportX(), viewportY(), viewportInnerWidth(), viewportHeight())) {
            bodyWidgets.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (dropdownOpen && dropdownScroll.mouseDragged(event.x(), event.y(), button, dropdownFilesY(), dropdownFilesHeight())) {
            return true;
        }
        if (draggingVolume) {
            setVolume(event.x());
            return true;
        }
        if (bodyScroll.mouseDragged(event.x(), event.y(), button, viewportY(), viewportHeight())) {
            placeWidgets();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        draggingVolume = false;
        if (dropdownScroll.mouseReleased(button)) {
            return true;
        }
        if (bodyScroll.mouseReleased(button)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (dropdownOpen && overDropdown(mouseX, mouseY)) {
            int filesY = dropdownFilesY();
            int filesH = dropdownFilesHeight();
            if (dropdownScroll.mouseScrolled(mouseX, mouseY, vertical, dropdownX(), filesY, dropdownWidth(), filesH)) {
                return true;
            }
            return true;
        }
        if (bodyScroll.mouseScrolled(mouseX, mouseY, vertical, viewportX(), viewportY(), contentWidth(), viewportHeight())) {
            placeWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        browseToken++;
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(listScreen);
        }
    }

    private void save() {
        if (draft.kind == EventSoundKind.CUSTOM) {
            draft.pattern = patternBox == null || patternBox.getValue() == null ? "" : patternBox.getValue().trim();
            if (draft.pattern.isEmpty()) {
                chooseSound = false;
                status = NEED_MESSAGE;
                return;
            }
        }
        if (draft.soundFile == null || draft.soundFile.isBlank()) {
            status = "";
            chooseSound = true;
            return;
        }
        Float maxSeconds = EventSoundRule.parseMaxSeconds(durationBox == null ? "" : durationBox.getValue());
        if (maxSeconds == null) {
            status = "Ungültige Spielzeit";
            return;
        }
        draft.maxSeconds = maxSeconds;
        chooseSound = false;
        EventSoundStore.save(draft);
        onClose();
    }

    private void playDraft() {
        Float maxSeconds = EventSoundRule.parseMaxSeconds(durationBox == null ? "" : durationBox.getValue());
        EventSoundPlayer.playFile(draft.soundFile, draft.volume, maxSeconds == null ? 0f : maxSeconds);
    }

    private void browse() {
        int token = ++browseToken;
        dropdownOpen = false;
        status = "";
        chooseSound = false;
        EventSoundLibrary.pickFile(path -> {
            if (token != browseToken || this.minecraft == null || this.minecraft.gui.screen() != this) {
                return;
            }
            try {
                draft.soundFile = EventSoundLibrary.importFile(path);
                status = "";
                chooseSound = false;
            } catch (IOException exception) {
                status = exception.getMessage() == null ? "Datei konnte nicht gespeichert werden" : exception.getMessage();
            }
        }, message -> {
            if (token == browseToken) {
                status = message;
            }
        });
    }

    private void drawDropdown(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        List<String> names = EventSoundLibrary.fileNames();
        int x = dropdownX();
        int y = dropdownY();
        int width = dropdownWidth();
        int visible = dropdownVisibleCount(names.size());
        int filesH = Math.max(ROW_HEIGHT, visible * ROW_HEIGHT);
        int height = dropdownHeader() + filesH + 4;
        EventSoundUi.surfaceBox(context, x, y, width, height);
        if (names.isEmpty()) {
            EventSoundUi.text(context, this.font, "Keine Sounds gespeichert", x + 6, y + dropdownHeader() + 4, UiTheme.TEXT_MUTED);
            return;
        }
        int filesY = dropdownFilesY();
        dropdownScroll.setViewHeight(filesH);
        dropdownScroll.setContentHeight(names.size() * ROW_HEIGHT);
        dropdownScroll.setScrollOffset(dropdownScroll.getScrollOffset());
        boolean overflow = dropdownScroll.isScrollable();
        int rowWidth = overflow ? width - UiScrollArea.scrollbarWidth() - 4 : width - 4;
        context.enableScissor(x + 2, filesY, x + 2 + rowWidth, filesY + filesH);
        for (int index = 0; index < names.size(); index++) {
            int rowY = filesY + index * ROW_HEIGHT - dropdownScroll.getScrollOffset();
            if (rowY + ROW_HEIGHT <= filesY || rowY >= filesY + filesH) {
                continue;
            }
            String name = names.get(index);
            boolean hovered = EventSoundUi.inside(mouseX, mouseY, x + 2, rowY, rowWidth, ROW_HEIGHT)
                && mouseY >= filesY && mouseY < filesY + filesH;
            if (hovered || name.equals(draft.soundFile)) {
                context.fill(x + 2, rowY, x + 2 + rowWidth, rowY + ROW_HEIGHT,
                    hovered ? UiTheme.SURFACE_HOVER : UiTheme.SURFACE);
            }
            EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, name, rowWidth - 8),
                x + 6, rowY + 4, UiTheme.TEXT);
        }
        context.disableScissor();
        dropdownScroll.drawScrollbar(context, x + width - UiScrollArea.scrollbarWidth() - 2, filesY, filesH);
    }

    private boolean clickDropdown(double mouseX, double mouseY) {
        if (!overDropdown(mouseX, mouseY)) {
            dropdownOpen = false;
            return false;
        }
        List<String> names = EventSoundLibrary.fileNames();
        if (names.isEmpty()) {
            return true;
        }
        int filesY = dropdownFilesY();
        int filesH = dropdownFilesHeight();
        dropdownScroll.setViewHeight(filesH);
        dropdownScroll.setContentHeight(names.size() * ROW_HEIGHT);
        if (mouseY < filesY) {
            return true;
        }
        int trackX = dropdownX() + dropdownWidth() - UiScrollArea.scrollbarWidth() - 2;
        if (dropdownScroll.mouseClicked(mouseX, mouseY, 0, trackX, filesY, filesH)) {
            return true;
        }
        int index = (int) ((mouseY - filesY + dropdownScroll.getScrollOffset()) / ROW_HEIGHT);
        if (index >= 0 && index < names.size()) {
            draft.soundFile = names.get(index);
            dropdownOpen = false;
            status = "";
            chooseSound = false;
        }
        return true;
    }

    private boolean overDropdown(double mouseX, double mouseY) {
        if (auswahlButton == null) {
            return false;
        }
        List<String> names = EventSoundLibrary.fileNames();
        int visible = dropdownVisibleCount(names.size());
        int height = dropdownHeader() + Math.max(ROW_HEIGHT, visible * ROW_HEIGHT) + 4;
        return EventSoundUi.inside(mouseX, mouseY, dropdownX(), dropdownY(), dropdownWidth(), height);
    }

    private void setVolume(double mouseX) {
        float next = (float) ((mouseX - sliderX) / Math.max(1, sliderWidth));
        draft.volume = Math.max(0f, Math.min(1f, next));
        EventSoundPlayer.updatePlayingVolume(draft.soundFile, draft.volume);
    }

    private void openTargetSettings() {
        if (this.minecraft == null || draft.kind == null) {
            return;
        }
        if (draft.kind == EventSoundKind.SMITHING) {
            this.minecraft.gui.setScreen(new SmithingStateScreen(listScreen, this, draft));
        } else if (draft.kind == EventSoundKind.BLUEPRINT) {
            this.minecraft.gui.setScreen(new BlueprintPickScreen(listScreen, this, draft));
        }
    }

    private int panelWidth() {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
    }

    private int panelHeight() {
        int preferred = UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING + bodyContentHeight() + FOOTER_PADDING + UiTheme.GAP;
        return UiPanel.fitSize(preferred, this.height);
    }

    private int panelX() {
        return UiPanel.centeredOrigin(this.width, panelWidth());
    }

    private int panelY() {
        return UiPanel.centeredOrigin(this.height, panelHeight());
    }

    private int contentX() {
        return panelX() + UiTheme.PADDING;
    }

    private int contentWidth() {
        return Math.max(20, panelWidth() - UiTheme.PADDING * 2);
    }

    private int viewportX() {
        return contentX();
    }

    private int viewportY() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int viewportHeight() {
        return Math.max(20, footerY() - UiTheme.GAP - viewportY());
    }

    private int viewportInnerWidth() {
        return bodyScroll.isScrollable()
            ? Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
    }

    private int bodyContentHeight() {
        if (draft.kind == EventSoundKind.CUSTOM) {
            return 278;
        }
        return draft.kind == EventSoundKind.BLUEPRINT ? 168 : 138;
    }

    private int bodyY(int offset) {
        return viewportY() + offset - bodyScroll.getScrollOffset();
    }

    private boolean inViewport(double mouseX, double mouseY) {
        return bodyScroll.isMouseInViewport(mouseX, mouseY, viewportX(), viewportY(), viewportInnerWidth(), viewportHeight());
    }

    private int gearX() {
        return UiPanel.closeX(panelX(), panelWidth()) - 18;
    }

    private int gearY() {
        return panelY() + (UiPanel.TITLE_BAR_HEIGHT - 14) / 2;
    }

    private int blueprintGearX() {
        return viewportX() + viewportInnerWidth() - 16;
    }

    private String gearTip() {
        if (draft.kind == EventSoundKind.SMITHING) {
            return "Schmiedezustand ändern";
        }
        if (draft.kind == EventSoundKind.CUSTOM) {
            return "Nachricht ändern";
        }
        return "Einstellungen öffnen";
    }

    private void drawGear(GuiGraphicsExtractor context, int x, int y, int mouseX, int mouseY) {
        int size = draft.kind == EventSoundKind.BLUEPRINT ? 16 : 14;
        if (EventSoundUi.inside(mouseX, mouseY, x, y, size, size)) {
            context.fill(x - 1, y - 1, x + size + 1, y + size + 1, UiTheme.SURFACE_HOVER);
        }
        EventSoundUi.drawGear(context, x, y, size);
    }

    private void drawMaxTimeLabel(GuiGraphicsExtractor context, int x, int y) {
        EventSoundUi.text(context, this.font, MAX_TIME_LABEL, x, y + 6, UiTheme.TEXT);
    }

    private void drawDurationHint(GuiGraphicsExtractor context) {
        if (durationBox == null) {
            return;
        }
        int x = durationBox.getX();
        int maxWidth = Math.max(10, viewportX() + viewportInnerWidth() - x);
        EventSoundUi.text(context, this.font,
            EventSoundUi.trim(this.font, EMPTY_DURATION_HINT, maxWidth),
            x, durationBox.getY() + durationBox.getHeight() + 2, UiTheme.TEXT_MUTED);
    }

    private static void move(AbstractWidget widget, int x, int y, int width, int height) {
        if (widget == null) {
            return;
        }
        widget.setX(x);
        widget.setY(y);
        widget.setWidth(Math.max(1, width));
        widget.setHeight(height);
    }

    private void drawOpenFolderButton(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (folderButton == null || !folderButton.visible) {
            return;
        }
        folderButton.extractRenderState(context, mouseX, mouseY, delta);
        int x = folderButton.getX() + 4;
        int y = folderButton.getY() + 5;
        context.fill(x, y + 2, x + 12, y + 11, 0xFF6E5424);
        context.fill(x + 1, y, x + 6, y + 3, 0xFF6E5424);
        context.fill(x + 1, y + 1, x + 5, y + 3, 0xFFD7B15A);
        context.fill(x + 1, y + 3, x + 11, y + 10, 0xFFE8C56A);
        context.fill(x + 1, y + 8, x + 11, y + 10, 0xFFC4963A);
    }

    private void placeFolderButton() {
        if (folderButton == null || auswahlButton == null) {
            return;
        }
        folderButton.visible = dropdownOpen;
        folderButton.active = dropdownOpen;
        if (!dropdownOpen) {
            return;
        }
        folderButton.setX(dropdownX() + dropdownWidth() - 22);
        folderButton.setY(dropdownY() + 2);
        folderButton.setWidth(20);
        folderButton.setHeight(20);
    }

    private int dropdownX() {
        return auswahlButton == null ? contentX() : auswahlButton.getX();
    }

    private int dropdownY() {
        if (auswahlButton == null) {
            return viewportY();
        }
        List<String> names = EventSoundLibrary.fileNames();
        int visible = dropdownVisibleCount(names.size());
        int totalH = dropdownHeader() + Math.max(ROW_HEIGHT, visible * ROW_HEIGHT) + 4;
        int belowY = auswahlButton.getY() + 22;
        return Math.max(4, Math.min(belowY, this.height - totalH - 4));
    }

    private int dropdownFilesY() {
        return dropdownY() + dropdownHeader();
    }

    private int dropdownFilesHeight() {
        return Math.max(ROW_HEIGHT, dropdownVisibleCount(EventSoundLibrary.fileNames().size()) * ROW_HEIGHT);
    }

    private int dropdownWidth() {
        if (auswahlButton == null) {
            return 80;
        }
        return Math.min(220, Math.max(40, Math.min(this.width - auswahlButton.getX() - 4, panelWidth() - 16)));
    }

    private int dropdownHeader() {
        return 24;
    }

    private int dropdownVisibleCount(int nameCount) {
        if (nameCount <= 0 || auswahlButton == null) {
            return 1;
        }
        int room = Math.max(ROW_HEIGHT, this.height - dropdownHeader() - 16);
        int fit = Math.max(1, Math.min(8, room / ROW_HEIGHT));
        return Math.min(nameCount, fit);
    }

    private void openFolder() {
        try {
            EventSoundLibrary.openFolder();
        } catch (IOException exception) {
            status = "Ordner konnte nicht geöffnet werden";
        }
    }

    private String soundLabel() {
        if (draft.soundFile != null && !draft.soundFile.isBlank()) {
            float seconds = EventSoundPlayer.durationSeconds(draft.soundFile);
            if (seconds > 0f) {
                return draft.soundFile + " (" + EventSoundRule.formatMaxSeconds(seconds) + "s)";
            }
            return draft.soundFile;
        }
        return chooseSound ? CHOOSE_SOUND : "Kein Sound";
    }

    private int soundLabelColor() {
        return CHOOSE_SOUND.equals(soundLabel()) ? UiTheme.DANGER : UiTheme.TEXT_MUTED;
    }

    private void drawInfoMark(GuiGraphicsExtractor context) {
        int size = patternBox != null ? patternBox.getHeight() : UiTheme.BUTTON_HEIGHT;
        int x = infoX;
        int y = infoY;
        context.fill(x, y, x + size, y + size, infoHovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT);
        UiPanel.drawBorder(context, x, y, size, size, UiTheme.BORDER);
        int markTop = y + (size - 12) / 2;
        int markX = x + size / 2 - 1;
        context.fill(markX, markTop, markX + 2, markTop + 8, UiTheme.TEXT);
        context.fill(markX, markTop + 10, markX + 2, markTop + 12, UiTheme.TEXT);
    }

    private void drawInfo(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        int width = 0;
        for (String line : INFO_LINES) {
            String shown = line.startsWith("#") ? line.substring(1) : "• " + line;
            width = Math.max(width, this.font.width(shown));
        }
        int boxWidth = Math.min(width + 16, Math.max(80, this.width - 8));
        int boxHeight = INFO_LINES.length * 13 + 10;
        int x = Math.max(4, Math.min(mouseX + 12, this.width - boxWidth - 4));
        int y = Math.max(4, Math.min(mouseY + 12, this.height - boxHeight - 4));
        EventSoundUi.surfaceBox(context, x, y, boxWidth, boxHeight);
        for (int index = 0; index < INFO_LINES.length; index++) {
            String line = INFO_LINES[index];
            boolean header = line.startsWith("#");
            String shown = header ? line.substring(1) : "• " + line;
            EventSoundUi.text(context, this.font, EventSoundUi.trim(this.font, shown, boxWidth - 12),
                x + 6, y + 6 + index * 13, header ? UiTheme.ACCENT : UiTheme.TEXT);
        }
    }

    private int blueprintColor() {
        ItemData item = ItemCatalog.findItemByName(draft.target);
        String rarity = item == null || item.info == null ? null : item.info.rarity;
        return TooltipColors.getRarityColor(rarity);
    }
}
