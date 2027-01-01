package net.felix.Community.staff;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.felix.Community.leaderboards.http.HttpClient;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class StaffModeratorListScreen extends Screen {
    private static final int PANEL_PREFERRED_WIDTH = 360;
    private static final int PANEL_PREFERRED_HEIGHT = 280;
    private static final int LINE_HEIGHT = 14;

    private final List<String> lines = new ArrayList<>();
    private final long capturedEpoch;
    private final String capturedToken;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final UiScrollArea listScroll = new UiScrollArea();
    private String status = "Lade Moderatoren …";

    public StaffModeratorListScreen() {
        super(Component.literal("Moderatoren"));
        this.capturedEpoch = StaffClientAccess.epoch();
        this.capturedToken = StaffClientAccess.token();
    }

    public static void open() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(() -> client.gui.setScreen(new StaffModeratorListScreen()));
        }
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        int closeW = Math.min(100, contentWidth());
        int closeX = panelX() + (panelWidth() - closeW) / 2;
        addRenderableWidget(new UiButton(closeX, footerY(), closeW, UiTheme.BUTTON_HEIGHT,
            Component.literal("Schließen"), UiButton.Variant.NORMAL, this::onClose));
        refresh();
    }

    @Override
    public void onClose() {
        closed.set(true);
        super.onClose();
    }

    private boolean stillOpen() {
        if (closed.get()) return false;
        if (!StaffClientAccess.isCurrent(capturedEpoch, capturedToken)) return false;
        Minecraft client = Minecraft.getInstance();
        return client != null && client.gui.screen() == this;
    }

    private void refresh() {
        HttpClient http = StaffClientAccess.http();
        String token = capturedToken;
        if (http == null || token == null || token.isBlank()) {
            status = "Keine gültige Mod-Verbindung.";
            return;
        }
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                HttpClient.JsonResponse response = http.getResultWithToken("/moderation/staff/moderators", token);
                Minecraft client = Minecraft.getInstance();
                if (client == null) return;
                client.execute(() -> apply(response));
            } catch (Exception e) {
                Minecraft client = Minecraft.getInstance();
                if (client == null) return;
                client.execute(() -> {
                    if (!stillOpen()) return;
                    status = "Liste konnte nicht geladen werden.";
                    lines.clear();
                });
            }
        });
    }

    private void apply(HttpClient.JsonResponse response) {
        if (!stillOpen()) return;
        if (response.status() == 401 || response.status() == 403) {
            StaffClientAccess.invalidate();
            status = StaffClientAccess.publicError(response, "Keine Berechtigung.");
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.gui.screen() == this) {
                client.gui.setScreen(null);
            }
            return;
        }
        if (response.status() != 200 || response.body() == null) {
            status = StaffClientAccess.publicError(response, "Liste konnte nicht geladen werden.");
            return;
        }
        lines.clear();
        JsonArray rows = response.body().getAsJsonArray("moderators");
        int online = response.body().has("online") ? response.body().get("online").getAsInt() : 0;
        int offline = response.body().has("offline") ? response.body().get("offline").getAsInt() : 0;
        status = "Moderatoren · online " + online + " · offline " + offline;
        if (rows != null) {
            for (JsonElement element : rows) {
                if (!element.isJsonObject()) continue;
                JsonObject row = element.getAsJsonObject();
                String name = row.has("player") ? row.get("player").getAsString() : "?";
                boolean isOnline = row.has("online") && row.get("online").getAsBoolean();
                lines.add(name + "  " + (isOnline ? "online" : "offline"));
            }
        }
        if (lines.isEmpty()) {
            lines.add("Keine Moderatoren eingetragen.");
        }
        listScroll.setScrollOffset(0);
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
            if (listScroll.mouseClicked(event.x(), event.y(), button, trackX, listTop(), listHeight())) {
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (listScroll.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (listScroll.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (listScroll.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listHeight())) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, this.title.getString(), panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        int x = contentX();
        int w = contentWidth();
        context.text(this.font, trimText(this.status, w), x, statusY(), 0xFFD0C080, false);

        int top = listTop();
        int viewH = listHeight();
        int bottom = top + viewH;
        int rowW = Math.max(20, w - UiScrollArea.scrollbarWidth() - UiTheme.GAP);
        listScroll.setViewHeight(viewH);
        listScroll.setContentHeight(lines.size() * LINE_HEIGHT);
        listScroll.setScrollOffset(listScroll.getScrollOffset());

        context.enableScissor(x, top, x + rowW, bottom);
        for (int i = 0; i < lines.size(); i++) {
            int lineY = top + i * LINE_HEIGHT - listScroll.getScrollOffset();
            if (lineY + LINE_HEIGHT <= top || lineY >= bottom) {
                continue;
            }
            context.text(this.font, trimText(lines.get(i), rowW), x, lineY + 2, UiTheme.TEXT, false);
        }
        context.disableScissor();

        listScroll.drawScrollbar(context, x + w - UiScrollArea.scrollbarWidth(), top, viewH);
        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    private String trimText(String value, int maxWidth) {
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
