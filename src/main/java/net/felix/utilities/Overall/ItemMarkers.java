package net.felix.utilities.Overall;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Factory.mklevel.MkUpgradeCosts;
import net.felix.utilities.Other.server.ServerConnectionGate;
import net.felix.utilities.Town.schmied.SchmiedTrackerUtility;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Marks items in certain inventories: equipped items in the collections and the off hand menu, items with
 * full experience in the equipment selection and the upgrade menu, upgradable power crystals. Drawn as corner brackets and badges on top of the items, so it stays apart from the slot
 * decorations, which use the slot surface, the border and the item outline.
 */
public final class ItemMarkers {

	enum Marker {
		EQUIPPED, EXPERIENCE, CRYSTAL
	}

	private static final Pattern FORMAT_CODE = Pattern.compile("§.");
	/** The bar is required, so statistics like "+85.5% Angel Erfahrung" do not match. */
	private static final Pattern EXPERIENCE =
			Pattern.compile("^\\s*Erfahrung\\s*\\[[^\\]]*]\\s*(\\d{1,3}(?:[.,]\\d+)?)\\s*%");

	/** Weak keys compare by identity. Lore components are immutable, so parsing once per instance is enough. */
	private static final Cache<ItemLore, Boolean> FULL_EXPERIENCE = CacheBuilder.newBuilder().weakKeys().build();
	private static final Cache<ItemLore, Boolean> CRYSTAL_COSTS = CacheBuilder.newBuilder().weakKeys().build();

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
	private static final int BRACKET_LENGTH = 7;
	private static final int BRACKET_WIDTH = 2;
	private static final int BRIGHT_GREEN = 0xFF2BFF5E;
	private static final int[] WHITE = {-1, -1, -1, -1};

	private ItemMarkers() {
	}

	/** Called after all slots of the container are drawn. The pose is at the container's origin. */
	public static void draw(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen) {
		CCLiveUtilitiesConfig config = CCLiveUtilitiesConfig.HANDLER.instance();
		if (!ServerConnectionGate.areFeaturesAllowed()
				|| !config.markEquippedItems && !config.markFullExperienceItems && !config.markUpgradableCrystals) {
			return;
		}
		Marker marker = markerFor(SchmiedTrackerUtility.cleanInventoryTitle(screen.getTitle().getString()));
		boolean enabled = switch (marker) {
			case EQUIPPED -> config.markEquippedItems;
			case EXPERIENCE -> config.markFullExperienceItems;
			case CRYSTAL -> config.markUpgradableCrystals;
			case null -> false;
		};
		if (!enabled) {
			return;
		}
		for (Slot slot : screen.getMenu().slots) {
			if (!slot.isActive() || slot.container instanceof Inventory || slot.getItem().isEmpty()) {
				continue;
			}
			if (marker == Marker.EQUIPPED) {
				if (isEquipped(slot.getItem())) {
					drawBrackets(graphics, slot.x + 8, slot.y + 8);
					drawEquippedBadge(graphics, slot.x + 9, slot.y - 3);
				}
			} else if (marker == Marker.CRYSTAL ? isUpgradable(slot.getItem()) : hasFullExperience(slot.getItem())) {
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
		if (title.contains("Waffen Sammlung") || title.contains("Rüstungs Sammlung") || title.contains("Werkzeug Sammlung")
				|| title.contains("[Nebenhand]")) {
			return Marker.EQUIPPED;
		}
		if (title.contains("Machtkristalle Verbessern")) {
			return Marker.CRYSTAL;
		}
		return title.contains("Ausrüstung [Auswählen]") || title.contains("Aufwerten") ? Marker.EXPERIENCE : null;
	}

	/** Only a real or forced enchantment counts, not items that glint by themselves like the nether star. */
	private static boolean isEquipped(ItemStack stack) {
		return stack.isEnchanted() || Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
	}

	private static boolean hasFullExperience(ItemStack stack) {
		return testLore(stack, FULL_EXPERIENCE,
				lines -> lines.stream().anyMatch(line -> isFullExperience(line.getString())));
	}

	private static boolean isUpgradable(ItemStack stack) {
		return testLore(stack, CRYSTAL_COSTS, MkUpgradeCosts::costsFulfilled);
	}

	private static boolean testLore(ItemStack stack, Cache<ItemLore, Boolean> cache, Predicate<List<Component>> test) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return false;
		}
		Boolean result = cache.getIfPresent(lore);
		if (result == null) {
			result = test.test(lore.lines());
			cache.put(lore, result);
		}
		return result;
	}

	static boolean isFullExperience(String line) {
		Matcher matcher = EXPERIENCE.matcher(FORMAT_CODE.matcher(line).replaceAll(""));
		return matcher.find() && Double.parseDouble(matcher.group(1).replace(',', '.')) >= 100;
	}

	/**
	 * Pulsing brackets around the slot, outlined in black so they stand out from every slot decoration, also from a
	 * green one. The top right corner belongs to the badge.
	 */
	private static void drawBrackets(GuiGraphicsExtractor graphics, int centerX, int centerY) {
		float pulse = 0.5f + 0.5f * (float) Math.sin(Util.getMillis() / 1000.0 * 5);
		int color = ARGB.srgbLerp(pulse * 0.6f, BRIGHT_GREEN, 0xFFFFFFFF);
		for (int corner = 0; corner < 3; corner++) {
			int dirX = corner == 2 ? 1 : -1;
			int dirY = corner == 0 ? -1 : 1;
			graphics.pose().pushMatrix();
			graphics.pose().translate(centerX + dirX * pulse, centerY + dirY * pulse);
			drawCorner(graphics, dirX, dirY, 1, 0xFF000000);
			drawCorner(graphics, dirX, dirY, 0, color);
			graphics.pose().popMatrix();
		}
	}

	private static void drawCorner(GuiGraphicsExtractor graphics, int dirX, int dirY, int grow, int color) {
		int outer = 9 + grow;
		int width = 9 - BRACKET_WIDTH - grow;
		int length = 9 - BRACKET_LENGTH - grow;
		fillMirrored(graphics, dirX, dirY, length, width, outer, outer, color);
		fillMirrored(graphics, dirX, dirY, width, length, outer, outer, color);
	}

	private static void fillMirrored(GuiGraphicsExtractor graphics, int dirX, int dirY, int x1, int y1, int x2, int y2, int color) {
		graphics.fill(Math.min(x1 * dirX, x2 * dirX), Math.min(y1 * dirY, y2 * dirY),
				Math.max(x1 * dirX, x2 * dirX), Math.max(y1 * dirY, y2 * dirY), color);
	}

	/** Chestplate with a white rim. */
	private static void drawEquippedBadge(GuiGraphicsExtractor graphics, int x, int y) {
		drawBadge(graphics, CHESTPLATE, WHITE, x - 1, y);
		drawBadge(graphics, CHESTPLATE, WHITE, x + 1, y);
		drawBadge(graphics, CHESTPLATE, WHITE, x, y - 1);
		drawBadge(graphics, CHESTPLATE, WHITE, x, y + 1);
		drawBadge(graphics, CHESTPLATE, GREEN, x, y);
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
