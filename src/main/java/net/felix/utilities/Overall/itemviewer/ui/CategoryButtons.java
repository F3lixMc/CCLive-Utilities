package net.felix.utilities.Overall.itemviewer.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.ui.UiPanel;
import net.felix.utilities.Overall.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static net.felix.utilities.Overall.itemviewer.data.ItemCatalog.allItems;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.activeCategoryOverlay;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseX;
import static net.felix.utilities.Overall.itemviewer.ui.ViewerState.lastMouseY;

/**
 * Kategorie-Buttons mit zugehoerigen Such-Tags.
 */
public final class CategoryButtons {

    private CategoryButtons() {
    }

    static final int BUTTON_HEIGHT = UiTheme.BUTTON_HEIGHT;
    static final int BUTTON_GAP = UiTheme.GAP;
    static final int BUTTON_PADDING_X = 12;
    private static final int MAX_TAGS_PER_COLUMN = 10;
    private static final int TAG_COLUMN_SPACING = 8;

    public record ButtonRect(int x, int y, int width, int height) {
    }

    public record TagPopupLayout(int x, int y, int width, int height, List<Integer> columnWidths, int lineHeight) {
    }

    // Kategorie-Buttons im Hilfe-Overlay
    static final List<CategoryButton> CATEGORY_BUTTON_DEFS = Arrays.asList(
            new CategoryButton("Baupläne", List.of("bauplan")),
            new CategoryButton("Angel-Komponenten", List.of("komponente")),
            new CategoryButton("Fisch-Reusen", List.of("fischreuse")),
            new CategoryButton("Module", List.of("modul")),
            new CategoryButton("Modul-Taschen", List.of("modultasche")),
            new CategoryButton("Machtkristall", List.of("machtkristall")),
            new CategoryButton("MK-Slots", List.of("slot")),
            new CategoryButton("Fähigkeiten", List.of("ability")),
            new CategoryButton("Karten Slots", List.of("card")),
            new CategoryButton("Lizenzen", List.of("lizenz"))
    );

    /** Reine Layout-Berechnung für umgebrochene Kategorie-Buttons mit einheitlicher Höhe. */
    public static List<ButtonRect> layoutCategoryButtons(List<Integer> labelWidths, int startX, int startY, int availableWidth) {
        List<ButtonRect> rects = new ArrayList<>(labelWidths.size());
        int safeWidth = Math.max(20, availableWidth);
        int cursorX = startX;
        int currentY = startY;
        int rowEnd = startX + safeWidth;

        for (int labelW : labelWidths) {
            int btnW = Math.min(safeWidth, labelW + BUTTON_PADDING_X);
            if (cursorX > startX && cursorX + btnW > rowEnd) {
                cursorX = startX;
                currentY += BUTTON_HEIGHT + BUTTON_GAP;
            }
            rects.add(new ButtonRect(cursorX, currentY, btnW, BUTTON_HEIGHT));
            cursorX += btnW + BUTTON_GAP;
        }
        return rects;
    }

    public static int computeCategoryButtonsHeight(List<Integer> labelWidths, int availableWidth) {
        if (labelWidths.isEmpty()) {
            return 0;
        }
        List<ButtonRect> rects = layoutCategoryButtons(labelWidths, 0, 0, availableWidth);
        ButtonRect last = rects.get(rects.size() - 1);
        return last.y() + last.height();
    }

    /** Reine Layout-Berechnung für das Tag-Popup einer Kategorie. */
    public static TagPopupLayout computeTagPopupLayout(
            int anchorX, int anchorY, int anchorW, int anchorH,
            List<Integer> tagWidths, int fontLineHeight,
            int boxX, int boxY, int boxW, int boxH,
            int screenW, int screenH) {
        int lineHeight = fontLineHeight + 3;
        int numTags = tagWidths.size();
        int numColumns = (numTags + MAX_TAGS_PER_COLUMN - 1) / MAX_TAGS_PER_COLUMN;
        int numRows = Math.min(MAX_TAGS_PER_COLUMN, numTags);
        int overlayHeight = numRows * lineHeight + 8;

        List<Integer> columnWidths = new ArrayList<>(numColumns);
        int overlayWidth = 0;
        for (int col = 0; col < numColumns; col++) {
            int colW = 0;
            int startIdx = col * MAX_TAGS_PER_COLUMN;
            int endIdx = Math.min(startIdx + MAX_TAGS_PER_COLUMN, numTags);
            for (int i = startIdx; i < endIdx; i++) {
                colW = Math.max(colW, tagWidths.get(i));
            }
            colW += 12;
            columnWidths.add(colW);
            overlayWidth += colW;
            if (col < numColumns - 1) {
                overlayWidth += TAG_COLUMN_SPACING;
            }
        }

        int ox = anchorX;
        int oy = anchorY + anchorH + 4;
        int maxBottom = Math.min(screenH - 4, boxY + boxH - 4);
        if (oy + overlayHeight > maxBottom) {
            oy = anchorY - overlayHeight - 4;
        }
        if (oy < 4) {
            oy = Math.max(4, maxBottom - overlayHeight);
        }
        int maxRight = Math.min(screenW - 4, boxX + boxW - 4);
        if (ox + overlayWidth > maxRight) {
            ox = Math.max(4, maxRight - overlayWidth);
        }
        return new TagPopupLayout(ox, oy, overlayWidth, overlayHeight, columnWidths, lineHeight);
    }

    static List<CategoryButton> computeCategoryButtons(Font tr, int startX, int startY, int availableWidth) {
        List<Integer> widths = new ArrayList<>(CATEGORY_BUTTON_DEFS.size());
        for (CategoryButton def : CATEGORY_BUTTON_DEFS) {
            widths.add(tr.width(def.name));
        }
        List<ButtonRect> rects = layoutCategoryButtons(widths, startX, startY, availableWidth);
        List<CategoryButton> buttons = new ArrayList<>(CATEGORY_BUTTON_DEFS.size());
        for (int i = 0; i < CATEGORY_BUTTON_DEFS.size(); i++) {
            CategoryButton def = CATEGORY_BUTTON_DEFS.get(i);
            ButtonRect rect = rects.get(i);
            CategoryButton btn = new CategoryButton(def.name, getAllTagsForCategory(def.name));
            btn.x = rect.x();
            btn.y = rect.y();
            btn.width = rect.width();
            btn.height = rect.height();
            buttons.add(btn);
        }
        return buttons;
    }

    /**
     * Rendert die Kategorie-Buttons innerhalb des scrollbaren Bereichs und synchronisiert das aktive Popup.
     */
    static void renderCategoryButtons(GuiGraphicsExtractor context, Font tr,
                                      int startX, int buttonY, int availableWidth,
                                      int viewX, int viewY, int viewWidth, int viewHeight) {
        List<CategoryButton> buttons = computeCategoryButtons(tr, startX, buttonY, availableWidth);
        boolean pointerInView = lastMouseX >= viewX && lastMouseX < viewX + viewWidth
                && lastMouseY >= viewY && lastMouseY < viewY + viewHeight;

        for (CategoryButton btn : buttons) {
            boolean isActive = activeCategoryOverlay != null && activeCategoryOverlay.name.equals(btn.name);
            if (isActive) {
                activeCategoryOverlay.x = btn.x;
                activeCategoryOverlay.y = btn.y;
                activeCategoryOverlay.width = btn.width;
                activeCategoryOverlay.height = btn.height;
            }
            boolean isHovered = pointerInView
                    && lastMouseX >= btn.x && lastMouseX < btn.x + btn.width
                    && lastMouseY >= btn.y && lastMouseY < btn.y + btn.height;
            int bg = isActive
                    ? (isHovered ? UiTheme.ACCENT_HOVER : UiTheme.ACCENT)
                    : (isHovered ? UiTheme.SURFACE_HOVER : UiTheme.PANEL);
            int border = isActive ? UiTheme.ACCENT : UiTheme.BORDER;
            context.fill(btn.x, btn.y, btn.x + btn.width, btn.y + btn.height, bg);
            UiPanel.drawBorder(context, btn.x, btn.y, btn.width, btn.height, border);

            int textW = tr.width(btn.name);
            int textX = btn.x + (btn.width - textW) / 2;
            int textY = btn.y + (btn.height - tr.lineHeight) / 2;
            context.text(tr, Component.literal(btn.name), textX, textY, UiTheme.TEXT, false);
        }
    }

    /** Rendert das Tag-Popup der aktiven Kategorie außerhalb der Scissor-Box. */
    static void renderActiveTagPopup(GuiGraphicsExtractor context, Font tr,
                                     int boxX, int boxY, int boxWidth, int boxHeight,
                                     int screenWidth, int screenHeight) {
        CategoryButton overlay = activeCategoryOverlay;
        if (overlay == null || overlay.tags == null || overlay.tags.isEmpty()) {
            return;
        }
        TagPopupLayout layout = buildPopupLayout(tr, overlay, boxX, boxY, boxWidth, boxHeight, screenWidth, screenHeight);
        int ox = layout.x();
        int oy = layout.y();
        int overlayWidth = layout.width();
        int overlayHeight = layout.height();

        context.fill(ox, oy, ox + overlayWidth, oy + overlayHeight, UiTheme.PANEL);
        UiPanel.drawBorder(context, ox, oy, overlayWidth, overlayHeight, UiTheme.ACCENT);

        int numColumns = layout.columnWidths().size();
        int currentX = ox;
        for (int col = 0; col < numColumns - 1; col++) {
            currentX += layout.columnWidths().get(col);
            int dividerX = currentX + TAG_COLUMN_SPACING / 2;
            context.fill(dividerX, oy + 1, dividerX + 1, oy + overlayHeight - 1, UiTheme.BORDER);
            currentX += TAG_COLUMN_SPACING;
        }

        int numTags = overlay.tags.size();
        for (int col = 0; col < numColumns; col++) {
            int columnX = ox;
            for (int i = 0; i < col; i++) {
                columnX += layout.columnWidths().get(i) + TAG_COLUMN_SPACING;
            }
            int ty = oy + 4;
            int startIdx = col * MAX_TAGS_PER_COLUMN;
            int endIdx = Math.min(startIdx + MAX_TAGS_PER_COLUMN, numTags);
            for (int i = startIdx; i < endIdx; i++) {
                context.text(tr, Component.literal(overlay.tags.get(i)), columnX + 6, ty, UiTheme.TEXT, false);
                ty += layout.lineHeight();
            }
        }
    }

    static TagPopupLayout buildPopupLayout(Font tr, CategoryButton overlay,
                                         int boxX, int boxY, int boxWidth, int boxHeight,
                                         int screenWidth, int screenHeight) {
        List<Integer> widths = new ArrayList<>(overlay.tags.size());
        for (String tag : overlay.tags) {
            widths.add(tr.width(tag));
        }
        return computeTagPopupLayout(
                overlay.x, overlay.y, overlay.width, overlay.height,
                widths, tr.lineHeight,
                boxX, boxY, boxWidth, boxHeight,
                screenWidth, screenHeight);
    }

    /**
     * Sammelt alle Tags für eine Kategorie aus den Items
     */
    private static java.util.List<String> getAllTagsForCategory(String categoryName) {
        java.util.Set<String> tagSet = new java.util.HashSet<>();
        
        // Mappe Kategorie-Name zu category-Feld
        String categoryKey = null;
        switch (categoryName) {
            case "Baupläne":
                categoryKey = "blueprints";
                break;
            case "Angel-Komponenten":
                categoryKey = "fishing_components";
                break;
            case "Fisch-Reusen":
                categoryKey = "fish_traps";
                break;
            case "Module":
                categoryKey = "modules";
                break;
            case "Modul-Taschen":
                categoryKey = "module_bags";
                break;
            case "Machtkristall":
                categoryKey = "power_crystals";
                break;
            case "MK-Slots":
                categoryKey = "power_crystal_slots";
                break;
            case "Fähigkeiten":
                categoryKey = "abilities";
                break;
            case "Karten Slots":
                categoryKey = "card_slots";
                break;
            case "Lizenzen":
                categoryKey = "licence";
                break;
        }
        
        if (categoryKey != null) {
            // Sammle alle Tags aus Items dieser Kategorie
            for (ItemData item : allItems) {
                if (item.category != null && item.category.equals(categoryKey)) {
                    if (item.tags != null) {
                        for (String tag : item.tags) {
                            if (tag != null && !tag.isEmpty()) {
                                tagSet.add(tag);
                            }
                        }
                    }
                    // Sammle auch Tags aus info.type, info.piece, info.rarity
                    if (item.info != null) {
                        if (item.info.type != null && !item.info.type.isEmpty()) {
                            tagSet.add(item.info.type.toLowerCase());
                        }
                        if (item.info.piece != null && !item.info.piece.isEmpty()) {
                            tagSet.add(item.info.piece.toLowerCase());
                        }
                        if (item.info.rarity != null && !item.info.rarity.isEmpty()) {
                            tagSet.add(item.info.rarity.toLowerCase());
                        }
                    }
                }
            }
        } else {
            // Debug: Kategorie nicht gefunden
            System.out.println("[ItemViewer] Kategorie '" + categoryName + "' nicht in switch-case gefunden!");
        }
        
        // Sortiere Tags (Karten-Slots: #1, #2, … numerisch)
        java.util.List<String> sortedTags = new java.util.ArrayList<>(tagSet);
        if ("card_slots".equals(categoryKey)) {
            sortedTags.sort((a, b) -> {
                Integer numA = parseHashTagNumber(a);
                Integer numB = parseHashTagNumber(b);
                if (numA != null && numB != null) {
                    int cmp = Integer.compare(numA, numB);
                    if (cmp != 0) {
                        return cmp;
                    }
                }
                return String.CASE_INSENSITIVE_ORDER.compare(a, b);
            });
        } else {
            sortedTags.sort(String.CASE_INSENSITIVE_ORDER);
        }
        return sortedTags;
    }

    private static Integer parseHashTagNumber(String tag) {
        if (tag == null || !tag.startsWith("#") || tag.length() < 2) {
            return null;
        }
        try {
            return Integer.parseInt(tag.substring(1).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
