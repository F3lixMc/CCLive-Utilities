package net.felix.utilities.Factory.mklevel;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;

/** Reads from a crystal's lore in "Machtkristalle Verbessern" whether it can be upgraded. */
public final class MkUpgradeCosts {

    private static final Pattern PROGRESS = Pattern.compile(
            "(?i)^.*?(\\d[\\d.,]*)\\s*/\\s*(\\d[\\d.,]*)\\s+XP\\s*\\[[^\\]]+\\]\\s*$");
    private static final Pattern COINS = Pattern.compile(
            "(?i).*Coins\\s*:\\s*\\(\\s*(\\d[\\d.,]*)\\s*/\\s*(\\d[\\d.,]*)\\s*\\).*");
    private static final Pattern ESSENCE = Pattern.compile(
            "(?i).*\\[Essenz\\].*?:\\s*\\(\\s*(\\d[\\d.,]*)\\s*/\\s*(\\d[\\d.,]*)\\s*\\).*");
    private static final Pattern XP_COST = Pattern.compile(
            "(?i).*\\bXP\\s*:\\s*\\(\\s*(\\d[\\d.,]*)\\s*/\\s*(\\d[\\d.,]*)\\s*\\).*");

    private MkUpgradeCosts() {
    }

    /**
     * Erfüllt, wenn jede vorhandene Zielmenge erreicht ist:
     * XP-Fortschritt, Coins, jede Essenz und die XP-Kosten. Aktuell zählt ab dem Ziel.
     */
    public static boolean costsFulfilled(List<Component> tooltip) {
        if (tooltip == null || tooltip.isEmpty()) {
            return false;
        }
        boolean progress = false;
        boolean coins = false;
        boolean essence = false;
        boolean xpCost = false;
        for (Component line : tooltip) {
            String text = clean(line == null ? null : line.getString());
            if (text.isEmpty()) {
                continue;
            }
            if (met(PROGRESS, text)) {
                progress = true;
                continue;
            }
            if (COINS.matcher(text).matches() || lookingAt(COINS, text)) {
                if (!met(COINS, text)) {
                    return false;
                }
                coins = true;
                continue;
            }
            if (lookingAt(ESSENCE, text)) {
                if (!met(ESSENCE, text)) {
                    return false;
                }
                essence = true;
                continue;
            }
            if (lookingAt(XP_COST, text)) {
                if (!met(XP_COST, text)) {
                    return false;
                }
                xpCost = true;
            }
        }
        return progress && coins && essence && xpCost;
    }

    private static boolean lookingAt(Pattern pattern, String text) {
        return pattern.matcher(text).find();
    }

    private static boolean met(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            return false;
        }
        long current = amount(matcher.group(1));
        long target = amount(matcher.group(2));
        return current >= 0L && target >= 0L && current >= target;
    }

    private static long amount(String text) {
        String digits = text == null ? "" : text.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return -1L;
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static String clean(String line) {
        if (line == null) {
            return "";
        }
        return line.replaceAll("§[0-9a-fk-or]", "")
                .replaceAll("[\\u3400-\\u4DBF]", "")
                .trim();
    }
}
