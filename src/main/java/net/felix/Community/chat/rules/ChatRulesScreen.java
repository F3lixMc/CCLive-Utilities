package net.felix.Community.chat.rules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.felix.Community.chat.ignore.ChatIgnoreList;
import net.felix.Community.leaderboards.LeaderboardManager;
import net.felix.Community.leaderboards.http.HttpClient;
import net.felix.Community.leaderboards.sync.SeasonChangeGate;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Overall.ui.UiButton;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class ChatRulesScreen extends Screen {
    private static final String TITLE = "CCLive Chatregeln";
    private static final int PANEL_PREFERRED_WIDTH = 460;
    private static final int PANEL_PREFERRED_HEIGHT = 340;
    private static final int LINE_HEIGHT = 12;
    private static final String[] RULES = {
        "Keine harten Beleidigungen, Diskriminierung, Mobbing oder anzüglichen Bemerkungen gegenüber anderen Spielern. Wenn du das nicht akzeptieren kannst, beleidige dich selbst oder nutz unseren Chat nicht. ;D",
        "Kein unnötiger Spam. Geh anderen Spielern nicht absichtlich auf den Sack.",
        "Keine sexuell expliziten, pornografischen oder sonstigen jugendgefährdenden Inhalte.",
        "Bestimmte Ausdrücke werden vom Chatfilter automatisch blockiert.",
        "Links sind nur zu freigegebenen Domains erlaubt."
    };

    private final boolean accepting;
    private Screen returnTo;
    private final List<String> domains = new ArrayList<>();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final UiScrollArea scrollArea = new UiScrollArea();
    private UiButton actionButton;
    private String notice = "Lade Chatregeln …";
    private String status = "";
    private boolean rulesLoaded;
    private boolean rulesFailed;

    public ChatRulesScreen() {
        this(false);
    }

    private ChatRulesScreen(boolean accepting) {
        super(Component.literal(TITLE));
        this.accepting = accepting;
    }

    public static void open() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.execute(() -> client.gui.setScreen(new ChatRulesScreen()));
        }
    }

    public static ChatRulesScreen forAcceptance() {
        return forAcceptance(null);
    }

    public static ChatRulesScreen forAcceptance(Screen returnTo) {
        ChatRulesScreen screen = new ChatRulesScreen(true);
        screen.returnTo = returnTo;
        return screen;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        int btnW = Math.min(120, contentWidth());
        int btnX = panelX() + (panelWidth() - btnW) / 2;
        actionButton = new UiButton(btnX, footerY(), btnW, UiTheme.BUTTON_HEIGHT,
            Component.literal(actionLabel()), actionVariant(), this::onAction);
        addRenderableWidget(actionButton);
        refresh();
    }

    @Override
    public void onClose() {
        closed.set(true);
        if (returnTo != null && this.minecraft != null) {
            this.minecraft.gui.setScreen(returnTo);
            return;
        }
        super.onClose();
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
            if (scrollArea.mouseClicked(event.x(), event.y(), button, trackX, listTop(), listHeight())) {
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (scrollArea.mouseDragged(event.x(), event.y(), KeyBindingUtility.legacyMouseButton(event.button()), listTop(), listHeight())) {
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (scrollArea.mouseReleased(KeyBindingUtility.legacyMouseButton(event.button()))) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (scrollArea.mouseScrolled(mouseX, mouseY, vertical, contentX(), listTop(), contentWidth(), listHeight())) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private boolean stillOpen() {
        if (closed.get()) return false;
        Minecraft client = Minecraft.getInstance();
        return client != null && client.gui.screen() == this;
    }

    private String actionLabel() {
        if (!accepting) return "Schließen";
        return rulesFailed ? "Erneut laden" : "Akzeptieren";
    }

    private UiButton.Variant actionVariant() {
        return accepting && !rulesFailed ? UiButton.Variant.PRIMARY : UiButton.Variant.NORMAL;
    }

    private void syncAction() {
        if (actionButton != null) {
            actionButton.setMessage(Component.literal(actionLabel()));
            actionButton.setVariant(actionVariant());
        }
    }

    private void onAction() {
        if (!accepting) {
            onClose();
            return;
        }
        if (rulesFailed || !rulesLoaded) {
            if (rulesFailed) refresh();
            return;
        }
        String accountId = ChatIgnoreList.localAccountId();
        Integer seasonId = SeasonChangeGate.confirmedSeasonId();
        ChatRulesAcceptance store = ChatRulesAcceptance.shared();
        if (!store.accept(accountId, seasonId, true)) {
            status = seasonId == null
                ? "Die aktuelle Season ist noch nicht bestätigt."
                : "Die Bestätigung konnte nicht gespeichert werden.";
            return;
        }
        String draft = store.draft() == null ? "" : store.draft();
        store.clearDraft();
        if (returnTo != null) {
            onClose();
            return;
        }
        onClose();
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        client.execute(() -> {
            if (client.gui != null && client.gui.hud != null && client.gui.hud.getChat() != null) {
                client.gui.hud.getChat().saveAsDraft(draft);
            }
            client.gui.setScreen(new ChatScreen(draft, true));
        });
    }

    private void refresh() {
        rulesLoaded = false;
        status = "";
        LeaderboardManager manager = LeaderboardManager.getInstance();
        HttpClient http = manager == null ? null : manager.getHttpClient();
        String token = manager == null ? null : manager.getPlayerToken();
        if (http == null || token == null || token.isBlank()) {
            fail("Keine Verbindung zum CCLive-Server.");
            return;
        }
        notice = "Lade Chatregeln …";
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                HttpClient.JsonResponse response = http.getResultWithToken("/chat/rules", token);
                Minecraft client = Minecraft.getInstance();
                if (client == null) return;
                client.execute(() -> apply(response));
            } catch (Exception e) {
                Minecraft client = Minecraft.getInstance();
                if (client == null) return;
                client.execute(() -> {
                    if (!stillOpen()) return;
                    fail("Regeln konnten nicht geladen werden.");
                });
            }
        });
    }

    private void fail(String message) {
        rulesLoaded = false;
        rulesFailed = true;
        notice = message;
        domains.clear();
        syncAction();
    }

    private void apply(HttpClient.JsonResponse response) {
        if (!stillOpen()) return;
        domains.clear();
        if (response.status() != 200 || response.body() == null) {
            fail("Regeln konnten nicht geladen werden.");
            return;
        }
        JsonArray rows = response.body().has("domains") && response.body().get("domains").isJsonArray()
            ? response.body().getAsJsonArray("domains") : new JsonArray();
        for (JsonElement element : rows) {
            if (element.isJsonPrimitive()) domains.add(element.getAsString());
        }
        rulesLoaded = true;
        rulesFailed = false;
        notice = "";
        scrollArea.setScrollOffset(0);
        syncAction();
    }

    private void wrap(List<String> lines, String text, int maxWidth) {
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (this.font.width(next) > maxWidth && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
    }

    private List<String> bodyLines(int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (!notice.isEmpty()) {
            wrap(lines, notice, maxWidth);
            return lines;
        }
        for (int i = 0; i < RULES.length; i++) {
            wrap(lines, RULES[i], maxWidth);
            if (i < RULES.length - 1) lines.add("");
        }
        lines.add("");
        lines.add("Freigegebene Domains");
        if (domains.isEmpty()) {
            lines.add("Keine Domain freigegeben.");
        } else {
            for (String domain : domains) wrap(lines, domain, maxWidth);
        }
        if (!status.isEmpty()) {
            lines.add("");
            wrap(lines, status, maxWidth);
        }
        return lines;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        UiPanel.drawBackdrop(context, this.width, this.height);
        UiPanel.drawPanel(context, this.font, TITLE, panelX(), panelY(), panelWidth(), panelHeight(), mouseX, mouseY);

        int x = contentX();
        int viewTop = listTop();
        int viewHeight = listHeight();
        int viewBottom = viewTop + viewHeight;
        int textWidth = Math.max(40, contentWidth() - UiScrollArea.scrollbarWidth() - UiTheme.GAP);
        List<String> lines = bodyLines(textWidth);
        scrollArea.setViewHeight(viewHeight);
        scrollArea.setContentHeight(lines.size() * LINE_HEIGHT);
        scrollArea.setScrollOffset(scrollArea.getScrollOffset());

        context.enableScissor(x, viewTop, x + textWidth, viewBottom);
        int lineY = viewTop - scrollArea.getScrollOffset();
        boolean headingNext = false;
        for (String line : lines) {
            if (line.equals("Freigegebene Domains")) headingNext = true;
            int bottom = lineY + LINE_HEIGHT;
            if (bottom > viewTop && lineY < viewBottom) {
                int color = headingNext ? UiTheme.ACCENT : UiTheme.TEXT;
                context.text(this.font, line, x, lineY, color, false);
            }
            headingNext = false;
            lineY += LINE_HEIGHT;
        }
        context.disableScissor();

        scrollArea.drawScrollbar(context, x + contentWidth() - UiScrollArea.scrollbarWidth(), viewTop, viewHeight);
        super.extractRenderState(context, mouseX, mouseY, delta);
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
        return Math.max(40, panelWidth() - UiTheme.PADDING * 2);
    }

    private int listTop() {
        return panelY() + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
    }

    private int footerY() {
        return panelY() + panelHeight() - UiTheme.PADDING - UiTheme.BUTTON_HEIGHT;
    }

    private int listHeight() {
        return Math.max(0, footerY() - UiTheme.GAP - listTop());
    }
}
