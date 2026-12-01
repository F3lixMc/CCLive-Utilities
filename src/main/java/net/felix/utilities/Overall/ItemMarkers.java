package net.felix.utilities.Overall;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Town.schmied.SchmiedTrackerUtility;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Marks items in certain inventories: equipped items in the collections, items with full experience in the
 * equipment selection. Drawn as corner brackets and badges on top of the items, so it stays apart from the slot
 * decorations, which use the slot surface, the border and the item outline.
 */
public final class ItemMarkers {

	enum Marker {
		EQUIPPED, UPGRADE
	}

	private static final Pattern FORMAT_CODE = Pattern.compile("§.");
	/** The bar is required, so statistics like "+85.5% Angel Erfahrung" do not match. */
	private static final Pattern EXPERIENCE =
			Pattern.compile("^\\s*Erfahrung\\s*\\[[^\\]]*]\\s*(\\d{1,3}(?:[.,]\\d+)?)\\s*%");

	/** Weak keys compare by identity. Lore components are immutable, so parsing once per instance is enough. */
	private static final Cache<ItemLore, Boolean> FULL_EXPERIENCE = CacheBuilder.newBuilder().weakKeys().build();

	// Badge pixels: # outline, L light, G base, D dark.
	private static final String[] CHESTPLATE = {
			" ### ### ",
			"#LG###GD#",
			"#LGGGGGD#",
			"##LGGGD##",
			" #LGGGD# ",
			" #LGGGD# ",
			" #LGGGD# ",
			" #GGDDD# ",
			"  #####  ",
	};
	private static final String[] ARROW = {
			"    #    ",
			"   #L#   ",
			"  #LGD#  ",
			" #LGGGD# ",
			"#LGGGGGD#",
			"###LGD###",
			"  #LGD#  ",
			"  #LGD#  ",
			"  #####  ",
	};
	private static final int[] GREEN = {0xFF062B10, 0xFFA8FFB8, 0xFF3BE065, 0xFF1FA045};
	private static final int[] GOLD = {0xFF3A2100, 0xFFFFF3A6, 0xFFFFC72E, 0xFFDB8A10};
	private static final int BRACKET_LENGTH = 5;

	private ItemMarkers() {
	}

	/** Called after all slots of the container are drawn. The pose is at the container's origin. */
	public static void draw(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen) {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		if (!config.markEquippedItems && !config.markFullExperienceItems || !ServerConnectionGate.areFeaturesAllowed()) {
			return;
		}
		Marker marker = markerFor(SchmiedTrackerUtility.cleanInventoryTitle(screen.getTitle().getString()));
		if (marker == null || !(marker == Marker.EQUIPPED ? config.markEquippedItems : config.markFullExperienceItems)) {
			return;
		}
		for (Slot slot : screen.getMenu().slots) {
			if (!slot.isActive() || slot.container instanceof Inventory || slot.getItem().isEmpty()) {
				continue;
			}
			if (marker == Marker.EQUIPPED) {
				if (isEquipped(slot.getItem())) {
					drawBrackets(graphics, slot.x - 1, slot.y - 1);
					drawBadge(graphics, CHESTPLATE, GREEN, slot.x + 9, slot.y - 2);
				}
			} else if (hasFullExperience(slot.getItem())) {
				double bob = Math.sin(Util.getMillis() / 1000.0 * 4);
				graphics.pose().pushMatrix();
				graphics.pose().translate(0, (float) bob);
				drawBadge(graphics, ARROW, GOLD, slot.x + 8, slot.y + 8);
				graphics.pose().popMatrix();
			}
		}
	}

	/** Marker used in the inventory with this cleaned title, or null. */
	static Marker markerFor(String title) {
		if (title.contains("Waffen Sammlung") || title.contains("Rüstungs Sammlung") || title.contains("Werkzeug Sammlung")) {
			return Marker.EQUIPPED;
		}
		return title.contains("Ausrüstung [Auswählen]") ? Marker.UPGRADE : null;
	}

	/** Only a real or forced enchantment counts, not items that glint by themselves like the nether star. */
	private static boolean isEquipped(ItemStack stack) {
		return stack.isEnchanted() || Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
	}

	private static boolean hasFullExperience(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return false;
		}
		Boolean cached = FULL_EXPERIENCE.getIfPresent(lore);
		if (cached == null) {
			cached = false;
			for (Component line : lore.lines()) {
				if (isFullExperience(line.getString())) {
					cached = true;
					break;
				}
			}
			FULL_EXPERIENCE.put(lore, cached);
		}
		return cached;
	}

	static boolean isFullExperience(String line) {
		Matcher matcher = EXPERIENCE.matcher(FORMAT_CODE.matcher(line).replaceAll(""));
		return matcher.find() && Double.parseDouble(matcher.group(1).replace(',', '.')) >= 100;
	}

	/** Brackets on the 18x18 slot border. The top right corner belongs to the badge. */
	private static void drawBrackets(GuiGraphicsExtractor graphics, int x, int y) {
		int color = GREEN[2];
		int end = 18;
		int from = end - BRACKET_LENGTH;
		graphics.fill(x, y, x + BRACKET_LENGTH, y + 1, color);
		graphics.fill(x, y + 1, x + 1, y + BRACKET_LENGTH, color);
		graphics.fill(x, y + end - 1, x + BRACKET_LENGTH, y + end, color);
		graphics.fill(x, y + from, x + 1, y + end - 1, color);
		graphics.fill(x + from, y + end - 1, x + end, y + end, color);
		graphics.fill(x + end - 1, y + from, x + end, y + end - 1, color);
	}

	private static void drawBadge(GuiGraphicsExtractor graphics, String[] rows, int[] palette, int x, int y) {
		for (int row = 0; row < rows.length; row++) {
			String pixels = rows[row];
			int column = 0;
			while (column < pixels.length()) {
				int end = column + 1;
				while (end < pixels.length() && pixels.charAt(end) == pixels.charAt(column)) {
					end++;
				}
				int index = "#LGD".indexOf(pixels.charAt(column));
				if (index >= 0) {
					graphics.fill(x + column, y + row, x + end, y + row + 1, palette[index]);
				}
				column = end;
			}
		}
	}
}
