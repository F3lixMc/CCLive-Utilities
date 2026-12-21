package net.felix.Community.staff;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.felix.Community.leaderboards.http.HttpClient;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiSearchField;
import net.felix.utilities.Overall.ui.UiTheme;
import net.felix.utilities.Overall.ui.UiToggle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class StaffActionScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 320;
    private static final int PANEL_PREFERRED_HEIGHT = 276;
    private static final int FIELD_HEIGHT = 20;
    private static final int ROW_STEP = 24;
    private static final int BODY_CONTENT_HEIGHT = 180;

    private final long capturedEpoch;
    private final String capturedToken;
    private final String prefilledPlayer;
    private final String prefilledMessageId;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final UiScrollArea bodyScroll = new UiScrollArea();
    private final List<AbstractWidget> bodyWidgets = new ArrayList<>();

    private UiSearchField messageId;
    private UiSearchField playerName;
    private UiSearchField duration;
    private UiSearchField reason;
    private UiButton deleteButton;
    private UiButton muteButton;
    private UiButton banButton;
    private UiButton unmuteButton;
    private UiButton unbanButton;
    private UiButton clearButton;
    private UiToggle permanentToggle;
    private UiButton closeButton;
    private boolean confirmPermanent;
    private String status = "Etappe-3-Test. Kein Rechtsklick-Menü.";

    public StaffActionScreen() {
        this(null, null);
    }

    public StaffActionScreen(String player, Long messageId) {
        super(Component.literal("CCLive Moderation"));
        this.capturedEpoch = StaffClientAccess.epoch();
        this.capturedToken = StaffClientAccess.token();
        this.prefilledPlayer = player == null ? "" : player;
        this.prefilledMessageId = messageText(messageId);
        if (!this.prefilledPlayer.isEmpty()) {
            status = "Spieler und Nachrichten-ID aus der Chatzeile. Grund und Dauer bleiben Pflicht.";
        }
    }

    public static void open() {
        open(null, null);
    }

    public static void open(String player, Long messageId) {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(() -> client.gui.setScreen(new StaffActionScreen(player, messageId)));
        }
    }

    @Override
    protected void init() {
        super.init();
        String prevMsgId = messageId != null ? messageId.getValue() : prefilledMessageId;
        String prevPlayer = playerName != null ? playerName.getValue() : prefilledPlayer;
        String prevDuration = duration != null ? duration.getValue() : "";
        String prevReason = reason != null ? reason.getValue() : "";

        clearWidgets();
        bodyWidgets.clear();

        messageId = field("Nachrichten-ID", prevMsgId);
        playerName = field("Spieler", prevPlayer);
        duration = field("Dauer z. B. 5m, 2h, 14d, permanent", prevDuration);
        reason = field("Begründung", prevReason);

        deleteButton = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT, Component.literal("Löschen"),
            UiButton.Variant.DANGER, () -> post("/moderation/actions/message/delete", deleteBody()));
        muteButton = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT, Component.literal("Mute"),
            UiButton.Variant.PRIMARY, () -> post("/moderation/actions/mute", sanctionBody()));
        banButton = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT, Component.literal("Bann"),
            UiButton.Variant.DANGER, () -> post("/moderation/actions/ban", sanctionBody()));
        unmuteButton = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT, Component.literal("Entmuten"),
            UiButton.Variant.NORMAL, () -> post("/moderation/actions/unmute", liftBody()));
        unbanButton = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT, Component.literal("Entbannen"),
            UiButton.Variant.NORMAL, () -> post("/moderation/actions/unban", liftBody()));

        permanentToggle = new UiToggle(0, 0, 10, UiTheme.ROW, Component.literal(permanentLabel()), confirmPermanent, val -> {
            confirmPermanent = val;
            if (permanentToggle != null) {
                permanentToggle.setMessage(Component.literal(permanentLabel()));
            }
        });
        clearButton = new UiButton(0, 0, 10, UiTheme.BUTTON_HEIGHT, Component.literal("Leeren"),
            UiButton.Variant.NORMAL, this::clearInputs);

        addBodyWidget(deleteButton);
        addBodyWidget(muteButton);
        addBodyWidget(banButton);
        addBodyWidget(unmuteButton);
        addBodyWidget(unbanButton);
        addBodyWidget(permanentToggle);
        addBodyWidget(clearButton);

        closeButton = new UiButton(0, 0, 100, UiTheme.BUTTON_HEIGHT, Component.literal("Schließen"),
            UiButton.Variant.NORMAL, this::onClose);
        addRenderableWidget(closeButton);

        layoutWidgets();
    }

    private void addBodyWidget(AbstractWidget widget) {
        bodyWidgets.add(widget);
        addWidget(widget);
    }

    private void layoutWidgets() {
        int viewH = listHeight();
        bodyScroll.setViewHeight(viewH);
        bodyScroll.setContentHeight(BODY_CONTENT_HEIGHT);
        bodyScroll.setScrollOffset(bodyScroll.getScrollOffset());

        int x = contentX();
        int bodyW = bodyWidth();
        int scroll = bodyScroll.getScrollOffset();
        int top = listTop() - scroll;

        setBounds(messageId, x, top, bodyW, FIELD_HEIGHT);
        setBounds(playerName, x, top + ROW_STEP, bodyW, FIELD_HEIGHT);
        setBounds(duration, x, top + ROW_STEP * 2, bodyW, FIELD_HEIGHT);
        setBounds(reason, x, top + ROW_STEP * 3, bodyW, FIELD_HEIGHT);

        int col3W = Math.max(20, (bodyW - UiTheme.GAP * 2) / 3);
        int col3LastW = Math.max(20, bodyW - (col3W + UiTheme.GAP) * 2);
        int row1Y = top + ROW_STEP * 4 + 4;
        setBounds(deleteButton, x, row1Y, col3W, UiTheme.BUTTON_HEIGHT);
        setBounds(muteButton, x + col3W + UiTheme.GAP, row1Y, col3W, UiTheme.BUTTON_HEIGHT);
        setBounds(banButton, x + (col3W + UiTheme.GAP) * 2, row1Y, col3LastW, UiTheme.BUTTON_HEIGHT);

        int col2W = Math.max(20, (bodyW - UiTheme.GAP) / 2);
        int col2LastW = Math.max(20, bodyW - col2W - UiTheme.GAP);
        int row2Y = row1Y + ROW_STEP;
        setBounds(unmuteButton, x, row2Y, col2W, UiTheme.BUTTON_HEIGHT);
        setBounds(unbanButton, x + col2W + UiTheme.GAP, row2Y, col2LastW, UiTheme.BUTTON_HEIGHT);

        int row3Y = row2Y + ROW_STEP;
        setBounds(permanentToggle, x, row3Y, col2W, UiTheme.ROW);
        setBounds(clearButton, x + col2W + UiTheme.GAP, row3Y + 1, col2LastW, UiTheme.BUTTON_HEIGHT);

        bodyScroll.updateWidgetVisibility(x, listTop(), bodyW, viewH, bodyWidgets);

        int closeW = Math.min(100, contentWidth());
        int closeX = panelX() + (panelWidth() - closeW) / 2;
        setBounds(closeButton, closeX, footerY(), closeW, UiTheme.BUTTON_HEIGHT);
    }

    private static void setBounds(AbstractWidget widget, int x, int y, int w, int h) {
        if (widget == null) {
            return;
        }
        widget.setX(x);
        widget.setY(y);
        widget.setWidth(w);
        widget.setHeight(h);
    }

    private String permanentLabel() {
        return confirmPermanent ? "Permanent: an" : "Permanent: aus";
    }

    private void clearInputs() {
        if (messageId != null) messageId.setValue("");
        if (playerName != null) playerName.setValue("");
        if (duration != null) duration.setValue("");
        if (reason != null) reason.setValue("");
        confirmPermanent = false;
        if (permanentToggle != null) {
            permanentToggle.setValue(false, false);
            permanentToggle.setMessage(Component.literal(permanentLabel()));
        }
    }

    private UiSearchField field(String hint, String value) {
        UiSearchField box = new UiSearchField(this.font, 0, 0, 280, FIELD_HEIGHT, Component.literal(hint));
        box.setPlaceholder(hint);
        box.setMaxLength(400);
        if (value != null && !value.isEmpty()) {
            box.setValue(value);
        }
        addBodyWidget(box);
        return box;
    }

    private JsonObject deleteBody() {
        return deleteRequest(messageId.getValue(), reason.getValue());
    }

    static String messageText(Long messageId) {
        return messageId != null && messageId > 0L ? Long.toString(messageId) : "";
    }

    static JsonObject deleteRequest(String messageIdText, String reason) {
        JsonObject body = new JsonObject();
        try {
            body.addProperty("messageId", Integer.parseInt(messageIdText == null ? "" : messageIdText.trim()));
        } catch (Exception e) {
            body.addProperty("messageId", 0);
        }
        body.addProperty("reason", reason == null ? "" : reason);
        return body;
    }

    String prefilledPlayer() {
        return prefilledPlayer;
    }

    String prefilledMessageId() {
        return prefilledMessageId;
    }

    private JsonObject sanctionBody() {
        JsonObject body = liftBody();
        String value = duration.getValue().trim();
        body.addProperty("duration", value);
        body.addProperty("confirm", confirmPermanent);
        String message = messageId.getValue() == null ? "" : messageId.getValue().trim();
        if (!message.isEmpty()) {
            try {
                body.addProperty("messageId", Integer.parseInt(message));
            } catch (NumberFormatException ignored) {
                body.addProperty("messageId", -1);
            }
        }
        return body;
    }

    private JsonObject liftBody() {
        JsonObject body = new JsonObject();
        body.addProperty("player", playerName.getValue().trim());
        body.addProperty("reason", reason.getValue());
        return body;
    }

    private void post(String path, JsonObject body) {
        status = "Sende …";
        HttpClient http = StaffClientAccess.http();
        String token = capturedToken;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                if (http == null || token == null) {
                    setStatus("Keine gültige Mod-Verbindung.");
                    return;
                }
                HttpClient.JsonResponse response = http.postResultWithToken(path, body, token);
                Minecraft client = Minecraft.getInstance();
                if (client == null) return;
                client.execute(() -> apply(response));
            } catch (Exception e) {
                setStatus("Server nicht erreichbar.");
            }
        });
    }

    private void apply(HttpClient.JsonResponse response) {
        if (closed.get() || !StaffClientAccess.isCurrent(capturedEpoch, capturedToken)) return;
        if (response.status() == 401 || response.status() == 403) {
            StaffClientAccess.invalidate();
            status = StaffClientAccess.publicError(response, "Keine Berechtigung.");
            return;
        }
        if (response.status() != 200) {
            status = StaffClientAccess.publicError(response, "Aktion fehlgeschlagen.");
            return;
        }
        clearInputs();
        StaffNameSuggestions.invalidateSanctions();
        if (StaffClientAccess.sanctionStoredWithoutLiveUpdate(response.body())) {
            status = StaffClientAccess.sanctionStoredWarning(response.body());
            return;
        }
        status = "Aktion übernommen.";
    }

    private void setStatus(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        client.execute(() -> {
            if (!closed.get()) status = text;
        });
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        int button = KeyBindingUtility.legacyMouseButton(event.button());
        if (button == 0) {
            if (UiPanel.isCloseHovered(panelX(), panelY(), panelWidth(), event.x(), event.y())) {
                onClose();
                return true;
            }
            int trackX = contentX() + contentWidth() - UiScrollArea.scrollbarWidth();
            if (bodyScroll.mouseClicked(event.x(), event.y(), button, trackX, listTop(), listHeight())) {
                layoutWidgets();
                return true;
            }
        }
        if (!bodyScroll.isMouseInViewport(event.x(), event.y(), contentX(), listTop(), bodyWidth(), listHeight())) {
            bodyWidgets.forEach(widget -> widget.active = false);
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (bodyScroll.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            layoutWidgets();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (bodyScroll.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (bodyScroll.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listHeight())) {
            layoutWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        closed.set(true);
        super.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        String trimmedStatus = trimStatus(status, contentWidth());
        context.text(this.font, trimmedStatus, contentX(), statusY(), 0xFFD0C080, false);

        layoutWidgets();
        super.extractRenderState(context, mouseX, mouseY, delta);
        bodyScroll.renderWidgets(context, mouseX, mouseY, delta, contentX(), listTop(), bodyWidth(), listHeight(), bodyWidgets);
        bodyScroll.drawScrollbar(context, contentX() + contentWidth() - UiScrollArea.scrollbarWidth(), listTop(), listHeight());
    }

    private String trimStatus(String value, int maxWidth) {
        if (value == null || maxWidth <= 0) {
            return "";
        }
        if (this.font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        return this.font.plainSubstrByWidth(value, Math.max(0, maxWidth - this.font.width(ellipsis))) + ellipsis;
    }

    private int panelWidth() {
        return UiPanel.fitSize(PANEL_PREFERRED_WIDTH, this.width);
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

    private int contentX() {
        return panelX() + UiTheme.PADDING;
    }

    private int contentWidth() {
        return Math.max(20, panelWidth() - UiTheme.PADDING * 2);
    }

    private int bodyWidth() {
        return bodyScroll.isScrollable()
            ? Math.max(20, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP)
            : contentWidth();
    }

    private int statusY() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int listTop() {
        return statusY() + this.font.lineHeight + UiTheme.GAP + 2;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int listHeight() {
        return Math.max(0, footerY() - UiTheme.GAP - listTop());
    }
}
