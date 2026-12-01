package net.felix.utilities.Overall.clipboard.cost;

import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Inventare mit Schmied-Kosten-Tooltips (AKTUELL / BENÖTIGT NAME) für Clipboard-Material/Ressourcen-Sync.
 */
public final class ClipboardCostInventoryUtility {

    private static final Pattern FORMATTING =
            Pattern.compile("§#[0-9A-Fa-f]{6}|§[0-9a-fk-or]|[\\u3400-\\u4DBF]");
    private static final Pattern TITLE_FORMATTING = Pattern.compile("§[0-9a-fk-or]|[\\u3400-\\u4DBF]");

    /**
     * Skips scans of a menu whose items are unchanged. Parsing all tooltips in every tick causes visible stutter.
     * A rescan after a second picks up changes outside the menu, e.g. new clipboard entries.
     */
    public static final class ScanGuard {
        private static final int RESCAN_TICKS = 20;
        private String lastTitle;
        private List<Object> lastContent = List.of();
        private int ticks;

        public boolean shouldScan(String title, List<Slot> slots, int minIndex, int maxIndex) {
            List<Object> content = new ArrayList<>();
            for (int i = minIndex; i <= maxIndex; i++) {
                ItemStack stack = slots.get(i).getItem();
                // Copies of a stack share their components, so this also works with replaced stacks
                content.add(stack.get(DataComponents.CUSTOM_NAME));
                content.add(stack.get(DataComponents.LORE));
            }
            return shouldScan(title, content);
        }

        boolean shouldScan(String title, List<Object> content) {
            if (++ticks < RESCAN_TICKS && title.equals(lastTitle) && sameInstances(content, lastContent)) {
                return false;
            }
            ticks = 0;
            lastTitle = title;
            lastContent = content;
            return true;
        }

        private static boolean sameInstances(List<Object> first, List<Object> second) {
            if (first.size() != second.size()) {
                return false;
            }
            for (int i = 0; i < first.size(); i++) {
                if (first.get(i) != second.get(i)) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Removes color codes and pixel spacers. */
    public static String stripFormatting(String text) {
        return text == null ? "" : FORMATTING.matcher(text).replaceAll("").trim();
    }

    private ClipboardCostInventoryUtility() {
    }

    public static boolean usesSchmiedCostTooltipFormat(AbstractContainerScreen<?> handledScreen) {
        if (handledScreen == null) {
            return false;
        }
        Component titleText = handledScreen.getTitle();
        return usesSchmiedCostTooltipFormat(titleText != null ? titleText.getString() : "");
    }

    public static boolean usesSchmiedCostTooltipFormat(String title) {
        if (title == null || title.isEmpty()) {
            return false;
        }
        String cleanTitle = cleanTitle(title);
        if (cleanTitle.contains("Baupläne [Waffen]")
                || cleanTitle.contains("Baupläne [Rüstung]")
                || cleanTitle.contains("Baupläne [Werkzeuge]")
                || cleanTitle.contains("Favorisierte [Waffenbaupläne]")
                || cleanTitle.contains("Favorisierte [Rüstungsbaupläne]")
                || cleanTitle.contains("Favorisierte [Werkzeugbaupläne]")
                || cleanTitle.contains("CACTUS_CLICKER.blueprints.favorites.title.tools")
                || cleanTitle.contains("Bauplan [Shop]")
                || cleanTitle.contains("Module [Upgraden]")
                || cleanTitle.contains("Module [Herstellen]")
                || cleanTitle.contains("[Ingenieur]")) {
            return true;
        }
        return ZeichenUtility.containsFriendsRequestAcceptDeny(title)
                || ZeichenUtility.containsConfirmationUiBackground(title);
    }

    private static String cleanTitle(String title) {
        return TITLE_FORMATTING.matcher(title).replaceAll("");
    }
}
