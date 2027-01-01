package net.felix.utilities.Overall.itemviewer.ui;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiScrollArea;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static net.felix.utilities.Overall.itemviewer.ui.CategoryButtons.CATEGORY_BUTTON_DEFS;
import static net.felix.utilities.Overall.itemviewer.ui.CategoryButtons.buildPopupLayout;
import static net.felix.utilities.Overall.itemviewer.ui.CategoryButtons.computeCategoryButtons;
import static net.felix.utilities.Overall.itemviewer.ui.CategoryButtons.computeCategoryButtonsHeight;
import static net.felix.utilities.Overall.itemviewer.ui.CategoryButtons.renderActiveTagPopup;
import static net.felix.utilities.Overall.itemviewer.ui.CategoryButtons.renderCategoryButtons;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.activeCategoryOverlay;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.helpScreenHovered;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.helpScreenOpen;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.helpScreenScrollOffset;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseY;

/**
 * Hilfe-Overlay des Item Viewers (Anzeige, Klicks, Schliessen).
 */
public final class HelpOverlay {

    private static final int PREFERRED_WIDTH = 420;
    private static final int PREFERRED_MAX_HEIGHT = 460;
    private static final int CARD_PADDING = UiTheme.PADDING;
    private static final int CARD_GAP = UiTheme.GAP;
    private static final int HEADER_BOTTOM_GAP = 4;

    private static final UiScrollArea SCROLL_AREA = new UiScrollArea();

    private record HelpSection(String title, String[] lines) {
    }

    private record TextCardLayout(String title, List<String> wrappedLines, int y, int height) {
    }

    public record HelpPanelFrame(
            int boxX, int boxY, int boxWidth, int boxHeight,
            int viewX, int viewY, int contentWidth, int viewHeight,
            int trackX, boolean scrollable, int totalContentHeight) {
    }

    private record ResolvedHelpLayout(
            HelpPanelFrame frame,
            List<TextCardLayout> textCards,
            int categoryCardY,
            int categoryCardHeight,
            int categoryButtonsStartX,
            int categoryButtonsStartY,
            int categoryButtonsWidth) {
    }

    private static final HelpSection[] HELP_SECTIONS = {
        new HelpSection("Grundlegende Suche:", new String[] {
            "• Suche nach Item-Namen"
        }),
        new HelpSection("Erweiterte Suche:", new String[] {
            "• #Tag - Tags (z.B. #Schuhe exakt, #Schuh als Vorschau mit Teiltreffern)",
            "• @Stat>Wert - Stats (z.B. @Schaden>=100, @Rüstung<50)",
            "• @Ebene>Wert - Ebenen (z.B. @Ebene>=50, @Ebene<30, >e5, e4)",
            "• Operatoren: >, <, =, >=, <=",
            "• +Modifier - Suche nach Modifiern (z.B. +Andere, +Andere:2)",
            "• Kosten:Anzahl - Suche nach Kosten (z.B. amboss:0, material:<50, ressource:>100)",
            "• material:Anzahl / material:Name - Ebenen-Material (z.B. material:51, material:Spinnfaden, material:<50). Operatoren: >, <, =, >=, <=",
            "• Gültige Kategorien: material, ressource, ofen, amboss",
            "• @Aspekt Name - Suche nach Aspekten (z.B. @Aspekt der Flamme)"
        }),
        new HelpSection("Sortierung:", new String[] {
            "• Standard - Sortiert nach Tags",
            "• Name A-Z - Alphabetisch nach Namen",
            "• Ebene Ebene 1-100 - Sortiert nach Ebene"
        }),
        new HelpSection("Navigation:", new String[] {
            "• Nutze die Pfeile unten für Seitenwechsel oder Scrollen",
            "• ESC schließt das Hilfe-Overlay"
        })
    };

    private HelpOverlay() {
    }

    /** Reine Layout-Berechnung für das Hilfe-Panel mit optionaler Scrollbar. */
    public static HelpPanelFrame computePanelFrame(
            int screenWidth, int screenHeight,
            int contentHeightNoScroll, int contentHeightWithScroll) {
        int boxWidth = UiPanel.fitSize(PREFERRED_WIDTH, screenWidth);
        int maxBoxHeight = UiPanel.fitSize(PREFERRED_MAX_HEIGHT, screenHeight);
        int chromeHeight = UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING * 2;
        int maxViewHeight = Math.max(0, maxBoxHeight - chromeHeight);

        boolean scrollable = contentHeightNoScroll > maxViewHeight;
        int totalContentHeight = scrollable ? contentHeightWithScroll : contentHeightNoScroll;
        int boxHeight = scrollable
                ? maxBoxHeight
                : Math.min(maxBoxHeight, chromeHeight + totalContentHeight);

        int boxX = UiPanel.centeredOrigin(screenWidth, boxWidth);
        int boxY = UiPanel.centeredOrigin(screenHeight, boxHeight);
        int viewX = boxX + UiTheme.PADDING;
        int viewY = boxY + UiPanel.TITLE_BAR_HEIGHT + UiTheme.PADDING;
        int viewHeight = Math.max(0, boxY + boxHeight - UiTheme.PADDING - viewY);
        int scrollbarReserve = scrollable ? UiScrollArea.scrollbarWidth() + UiTheme.GAP : 0;
        int contentWidth = Math.max(40, boxWidth - UiTheme.PADDING * 2 - scrollbarReserve);
        int trackX = boxX + boxWidth - UiTheme.PADDING - UiScrollArea.scrollbarWidth();

        return new HelpPanelFrame(
                boxX, boxY, boxWidth, boxHeight,
                viewX, viewY, contentWidth, viewHeight,
                trackX, scrollable, totalContentHeight);
    }

    public static int computeTextCardHeight(int lineCount, int fontLineHeight) {
        int lineStep = fontLineHeight + 3;
        int headerHeight = fontLineHeight + HEADER_BOTTOM_GAP;
        int linesHeight = lineCount > 0 ? lineCount * lineStep - 3 : 0;
        return CARD_PADDING + headerHeight + linesHeight + CARD_PADDING;
    }

    public static int computeCategoryCardHeight(int buttonsHeight, int fontLineHeight) {
        int headerHeight = fontLineHeight + HEADER_BOTTOM_GAP;
        return CARD_PADDING + headerHeight + buttonsHeight + CARD_PADDING;
    }

    /**
     * Rendert das Hilfe-Overlay (wird von den Mixins aufgerufen, damit es über allem liegt)
     */
    public static void renderHelpOverlay(GuiGraphicsExtractor context) {
        if (helpScreenOpen) {
            Minecraft client = Minecraft.getInstance();
            if (client != null) {
                drawHelpScreen(context, client);
            }
        }
    }

    /**
     * Behandelt ESC-Taste zum Schließen des Hilfe-Overlays
     * @return true wenn ESC behandelt wurde (Overlay war offen und wurde geschlossen)
     */
    public static boolean handleHelpOverlayEscape() {
        if (helpScreenOpen) {
            closeHelpOverlay();
            return true;
        }
        return false;
    }

    /**
     * Schließt das Hilfe-Overlay (wird aufgerufen, wenn das Inventar geschlossen wird)
     */
    public static void closeHelpOverlay() {
        helpScreenOpen = false;
        activeCategoryOverlay = null;
        helpScreenScrollOffset = 0;
        SCROLL_AREA.setScrollOffset(0);
        SCROLL_AREA.mouseReleased(0);
    }

    /**
     * Prüft ob das Hilfe-Overlay geöffnet ist
     */
    public static boolean isHelpOverlayOpen() {
        return helpScreenOpen;
    }

    /** Verarbeitet Mausrad-Scrollen, solange das Hilfe-Overlay geöffnet ist. */
    public static boolean handleHelpOverlayScroll(double mouseX, double mouseY, double vertical) {
        if (!helpScreenOpen) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return true;
        }
        ResolvedHelpLayout layout = resolveLayout(client);
        HelpPanelFrame frame = layout.frame();
        SCROLL_AREA.setViewHeight(frame.viewHeight());
        SCROLL_AREA.setContentHeight(frame.totalContentHeight());
        SCROLL_AREA.mouseScrolled(mouseX, mouseY, vertical,
                frame.boxX(), frame.boxY(), frame.boxWidth(), frame.boxHeight());
        helpScreenScrollOffset = SCROLL_AREA.getScrollOffset();
        return true;
    }

    /**
     * Behandelt Klicks auf das Hilfe-Overlay (wird vom Mixin aufgerufen, damit es vor anderen Klicks geprüft wird)
     */
    public static boolean handleHelpOverlayClick(double mouseX, double mouseY, int button) {
        if (!helpScreenOpen || button != 0) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }

        ResolvedHelpLayout layout = resolveLayout(client);
        HelpPanelFrame frame = layout.frame();
        SCROLL_AREA.setViewHeight(frame.viewHeight());
        SCROLL_AREA.setContentHeight(frame.totalContentHeight());

        if (UiPanel.isCloseHovered(frame.boxX(), frame.boxY(), frame.boxWidth(), mouseX, mouseY)) {
            closeHelpOverlay();
            return true;
        }

        if (isClickInsideTagOverlay(client, frame, mouseX, mouseY)) {
            return true;
        }

        if (frame.scrollable() && SCROLL_AREA.mouseClicked(mouseX, mouseY, 0,
                frame.trackX(), frame.viewY(), frame.viewHeight())) {
            helpScreenScrollOffset = SCROLL_AREA.getScrollOffset();
            return true;
        }

        if (isInside(mouseX, mouseY, frame.viewX(), frame.viewY(), frame.contentWidth(), frame.viewHeight())) {
            int scroll = SCROLL_AREA.getScrollOffset();
            List<CategoryButton> buttons = computeCategoryButtons(
                    client.font,
                    layout.categoryButtonsStartX(),
                    layout.categoryButtonsStartY() - scroll,
                    layout.categoryButtonsWidth());
            for (CategoryButton btn : buttons) {
                if (isInside(mouseX, mouseY, btn.x, btn.y, btn.width, btn.height)) {
                    if (activeCategoryOverlay != null && activeCategoryOverlay.name.equals(btn.name)) {
                        activeCategoryOverlay = null;
                    } else {
                        activeCategoryOverlay = btn;
                    }
                    return true;
                }
            }
        }

        if (activeCategoryOverlay != null) {
            activeCategoryOverlay = null;
            return true;
        }

        if (!isInside(mouseX, mouseY, frame.boxX(), frame.boxY(), frame.boxWidth(), frame.boxHeight())) {
            closeHelpOverlay();
            return true;
        }

        return true;
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static ResolvedHelpLayout resolveLayout(Minecraft client) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        Font font = client.font;

        int boxWidth = UiPanel.fitSize(PREFERRED_WIDTH, screenWidth);
        int widthNoScroll = Math.max(40, boxWidth - UiTheme.PADDING * 2);
        int widthWithScroll = Math.max(40, widthNoScroll - UiScrollArea.scrollbarWidth() - UiTheme.GAP);

        int heightNoScroll = measureContentHeight(font, widthNoScroll);
        int heightWithScroll = measureContentHeight(font, widthWithScroll);
        HelpPanelFrame frame = computePanelFrame(screenWidth, screenHeight, heightNoScroll, heightWithScroll);

        int innerWidth = Math.max(20, frame.contentWidth() - CARD_PADDING * 2);
        List<TextCardLayout> textCards = new ArrayList<>(HELP_SECTIONS.length);
        int cursorY = frame.viewY();
        for (HelpSection section : HELP_SECTIONS) {
            List<String> wrapped = wrapLines(font, section.lines(), innerWidth);
            int cardHeight = computeTextCardHeight(wrapped.size(), font.lineHeight);
            textCards.add(new TextCardLayout(section.title(), wrapped, cursorY, cardHeight));
            cursorY += cardHeight + CARD_GAP;
        }

        int buttonsHeight = computeCategoryButtonsHeight(measureCategoryLabelWidths(font), innerWidth);
        int categoryCardY = cursorY;
        int categoryCardHeight = computeCategoryCardHeight(buttonsHeight, font.lineHeight);
        int buttonsStartX = frame.viewX() + CARD_PADDING;
        int buttonsStartY = categoryCardY + CARD_PADDING + font.lineHeight + HEADER_BOTTOM_GAP;

        return new ResolvedHelpLayout(
                frame, textCards, categoryCardY, categoryCardHeight,
                buttonsStartX, buttonsStartY, innerWidth);
    }

    private static int measureContentHeight(Font font, int contentWidth) {
        int innerWidth = Math.max(20, contentWidth - CARD_PADDING * 2);
        int total = 0;
        for (HelpSection section : HELP_SECTIONS) {
            List<String> wrapped = wrapLines(font, section.lines(), innerWidth);
            total += computeTextCardHeight(wrapped.size(), font.lineHeight) + CARD_GAP;
        }
        int buttonsHeight = computeCategoryButtonsHeight(measureCategoryLabelWidths(font), innerWidth);
        total += computeCategoryCardHeight(buttonsHeight, font.lineHeight);
        return total;
    }

    private static List<Integer> measureCategoryLabelWidths(Font font) {
        List<Integer> widths = new ArrayList<>(CATEGORY_BUTTON_DEFS.size());
        for (CategoryButton def : CATEGORY_BUTTON_DEFS) {
            widths.add(font.width(def.name));
        }
        return widths;
    }

    /** Prüft, ob der Klick im geöffneten Tag-Overlay einer Kategorie liegt (verhindert dann andere Aktionen). */
    private static boolean isClickInsideTagOverlay(Minecraft client, HelpPanelFrame frame, double mouseX, double mouseY) {
        CategoryButton overlay = activeCategoryOverlay;
        if (overlay == null || overlay.tags == null || overlay.tags.isEmpty()) {
            return false;
        }
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        CategoryButtons.TagPopupLayout popup = buildPopupLayout(
                client.font, overlay,
                frame.boxX(), frame.boxY(), frame.boxWidth(), frame.boxHeight(),
                screenWidth, screenHeight);
        return isInside(mouseX, mouseY, popup.x(), popup.y(), popup.width(), popup.height());
    }

    /**
     * Zeichnet das Hilfe-Overlay für den Item Viewer
     */
    public static void drawHelpScreen(GuiGraphicsExtractor context, Minecraft client) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();

        ResolvedHelpLayout layout = resolveLayout(client);
        HelpPanelFrame frame = layout.frame();
        SCROLL_AREA.setViewHeight(frame.viewHeight());
        SCROLL_AREA.setContentHeight(frame.totalContentHeight());
        if (frame.scrollable() && client.mouseHandler.isLeftPressed()) {
            SCROLL_AREA.mouseDragged(lastMouseX, lastMouseY, 0, frame.viewY(), frame.viewHeight());
        } else {
            SCROLL_AREA.mouseReleased(0);
        }
        int scroll = SCROLL_AREA.getScrollOffset();
        helpScreenScrollOffset = scroll;

        UiPanel.drawBackdrop(context, screenWidth, screenHeight);
        UiPanel.drawPanel(context, client.font, "Item Viewer Hilfe",
                frame.boxX(), frame.boxY(), frame.boxWidth(), frame.boxHeight(),
                lastMouseX, lastMouseY);

        helpScreenHovered = isInside(lastMouseX, lastMouseY, frame.boxX(), frame.boxY(), frame.boxWidth(), frame.boxHeight());

        context.enableScissor(
                frame.viewX(), frame.viewY(),
                frame.viewX() + frame.contentWidth(), frame.viewY() + frame.viewHeight());

        int lineStep = client.font.lineHeight + 3;
        int headerStep = client.font.lineHeight + HEADER_BOTTOM_GAP;
        for (TextCardLayout card : layout.textCards()) {
            int cardY = card.y() - scroll;
            if (cardY + card.height() <= frame.viewY() || cardY >= frame.viewY() + frame.viewHeight()) {
                continue;
            }
            drawSectionCard(context, client.font, frame.viewX(), cardY, frame.contentWidth(), card.height(), card.title());
            int lineY = cardY + CARD_PADDING + headerStep;
            int lineX = frame.viewX() + CARD_PADDING;
            for (String line : card.wrappedLines()) {
                if (!line.isEmpty()) {
                    context.text(client.font, line, lineX, lineY, UiTheme.TEXT, false);
                }
                lineY += lineStep;
            }
        }

        int categoryCardY = layout.categoryCardY() - scroll;
        if (categoryCardY + layout.categoryCardHeight() > frame.viewY()
                && categoryCardY < frame.viewY() + frame.viewHeight()) {
            drawSectionCard(context, client.font,
                    frame.viewX(), categoryCardY, frame.contentWidth(), layout.categoryCardHeight(),
                    "Kategorien mit Tags");
            renderCategoryButtons(
                    context, client.font,
                    layout.categoryButtonsStartX(),
                    layout.categoryButtonsStartY() - scroll,
                    layout.categoryButtonsWidth(),
                    frame.viewX(), frame.viewY(), frame.contentWidth(), frame.viewHeight());
        }

        context.disableScissor();

        if (frame.scrollable()) {
            SCROLL_AREA.drawScrollbar(context, frame.trackX(), frame.viewY(), frame.viewHeight());
        }

        renderActiveTagPopup(
                context, client.font,
                frame.boxX(), frame.boxY(), frame.boxWidth(), frame.boxHeight(),
                screenWidth, screenHeight);
    }

    private static void drawSectionCard(GuiGraphicsExtractor context, Font font,
                                        int x, int y, int width, int height, String title) {
        context.fill(x, y, x + width, y + height, UiTheme.SURFACE);
        UiPanel.drawBorder(context, x, y, width, height, UiTheme.BORDER);
        context.text(font, title, x + CARD_PADDING, y + CARD_PADDING, UiTheme.ACCENT, false);
    }

    /** Bricht zu lange Zeilen an Wortgrenzen um; leere Zeilen und kurze Zeilen bleiben unverändert. */
    private static List<String> wrapLines(Font font, String[] lines, int maxTextWidth) {
        List<String> wrapped = new ArrayList<>();
        for (String line : lines) {
            if (font.width(line) <= maxTextWidth || line.isEmpty()) {
                wrapped.add(line);
                continue;
            }
            String currentLine = "";
            for (String word : line.split(" ")) {
                String testLine = currentLine.isEmpty() ? word : currentLine + " " + word;
                if (font.width(testLine) > maxTextWidth) {
                    if (!currentLine.isEmpty()) {
                        wrapped.add(currentLine);
                        currentLine = word;
                    } else {
                        wrapped.add(word);
                    }
                } else {
                    currentLine = testLine;
                }
            }
            if (!currentLine.isEmpty()) {
                wrapped.add(currentLine);
            }
        }
        return wrapped;
    }
}