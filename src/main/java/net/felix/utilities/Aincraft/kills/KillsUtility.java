package net.felix.utilities.Aincraft.kills;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Other.hud.SessionRateUtility;
import net.felix.utilities.Other.keybinding.KeyBindingUtility;
import net.felix.utilities.Other.keybinding.KeyCategories;
import net.felix.utilities.Town.equipment.EquipmentDisplayUtility;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

public class KillsUtility {
	
	private static boolean isInitialized = false;
	private static boolean isTrackingKills = false;
	private static boolean showOverlays = true;
	
	// Hotkey variables
	private static KeyMapping toggleKeyMapping;
	private static KeyMapping resetKeyMapping;
	
	// Bossbar tracking variables
	private static int initialKills = -1; // Kills when entering the floor
	private static int currentKills = 0; // Current kills from bossbar
	private static int newKills = 0; // New kills (current - initial)
	private static String currentDimension = null;
	private static boolean firstBossBarUpdate = true; // Track first bossbar update
	
	// Time tracking for KPM calculation
	private static long sessionStartTime = 0;
	private static double currentKPM = 0.0;
	private static long lastKpmUpdateTime = 0;
	private static int lastKpmKillCount = 0;
	
	// Next level tracking
	/** Nächste Ebene ist freigeschaltet. */
	private static final int NEXT_LEVEL_FREE = -1;
	/** "[Nächste Ebene]" / Kills nicht im Tab-Widget gefunden. */
	private static final int NEXT_LEVEL_NOT_FOUND = -2;
	private static int killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
	private static long lastTabListCheck = 0; // Cache for tab list checks (every 1 second)
	
	// Chinese character mapping for numbers - loaded from ZeichenUtility
	private static Map<Character, Integer> CHINESE_NUMBERS = null;
	
	private static Map<Character, Integer> getChineseNumbers() {
		if (CHINESE_NUMBERS == null) {
			CHINESE_NUMBERS = ZeichenUtility.getAincraftBottomFontNumbers();
		}
		return CHINESE_NUMBERS;
	}

	/** Cache zurücksetzen nach Resourcepack-Reload (ZeichenUtility). */
	public static void invalidateNumberCache() {
		CHINESE_NUMBERS = null;
	}
	
	// Rendering constants
	private static final int MIN_OVERLAY_WIDTH = 65;
	private static final int MIN_OVERLAY_HEIGHT = 60;
	private static final int LINE_HEIGHT = 12;
	private static final int PADDING = 5;
	
	// Cache für Floor-Status
	private static Boolean cachedIsOnFloor = null;
	
	public static void initialize() {
		if (isInitialized) {
			return;
		}
		
		try {
			// Register hotkeys
			registerHotkeys();
			
			// Client-seitige Events registrieren
			ClientTickEvents.END_CLIENT_TICK.register(KillsUtility::onClientTick);
			// Registriere HUD-Rendering
			HudElementRegistry.addLast(
					Identifier.fromNamespaceAndPath("cclive-utilities", "kills"),
					KillsUtility::onHudRender);
			
			isInitialized = true;
		} catch (Exception e) {
			// Silent error handling
		}
	}
	
	private static void registerHotkeys() {
		// Register toggle hotkey
		toggleKeyMapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.cclive-utilities.kills-toggle",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_K, // Default to K key
			KeyCategories.of("cclive-utilities", "kills")
		));
		
		// Register reset hotkey
		resetKeyMapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.cclive-utilities.kills-reset",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_R, // Default to R key
			KeyCategories.of("cclive-utilities", "kills")
		));
	}

	private static void onClientTick(Minecraft client) {
		// Handle hotkeys first
		handleHotkeys();
		
		// Check Tab key for overlay visibility
		checkTabKey();
		
		// Prüfe Konfiguration
		if (!CCLiveUtilitiesConfig.isModRuntimeEnabled() ||
			!CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityEnabled ||
			!CCLiveUtilitiesConfig.HANDLER.instance().showKillsUtility) {
			return;
		}
		
		if (client.player == null || client.level == null) {
			isTrackingKills = false;
			return;
		}

		// Check for dimension changes and reset if necessary
		checkDimensionChange(client);

		// Check if we're on a floor and should track kills
		boolean shouldTrack = isOnFloor();
		if (shouldTrack != isTrackingKills) {
			isTrackingKills = shouldTrack;
			if (shouldTrack) {
				// Just entered a floor, reset everything
				initialKills = -1;
				currentKills = 0;
				newKills = 0;
				firstBossBarUpdate = true; // Reset first update flag
				sessionStartTime = System.currentTimeMillis();
				lastKpmUpdateTime = 0;
				lastKpmKillCount = 0;
				currentKPM = 0.0;
				// Reset cache when entering floor
				cachedIsOnFloor = null;
				// Reset next level tracking
				killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
				lastTabListCheck = 0; // Force immediate check
			}
		}

		// Read kills from bossbar
		if (isTrackingKills) {
			readKillsFromBossbar(client);
		}

		// Always update KPM calculation (even when not tracking kills)
		updateKPM();
		
		// Update kills until next level from tab list (only when tracking kills)
		if (isTrackingKills) {
			try {
				updateKillsUntilNextLevel(client);
			} catch (Exception e) {
				// Silent error handling
			}
		}
	}
	
	private static void checkTabKey() {
		// Check if player list key is pressed (respects custom key bindings)
		if (KeyBindingUtility.isPlayerListKeyPressed()) {
			showOverlays = false; // Hide overlays when player list key is pressed
		} else {
			showOverlays = true; // Show overlays when player list key is released
		}
	}
	
	public static net.minecraft.client.KeyMapping toggleKey() {
		return toggleKeyMapping;
	}

	public static net.minecraft.client.KeyMapping resetKey() {
		return resetKeyMapping;
	}

	private static void handleHotkeys() {
		if (net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture.blocksModHotkeys()) {
			net.felix.utilities.DragOverlay.keybind.ModHotkeyGate.discard(toggleKeyMapping);
			net.felix.utilities.DragOverlay.keybind.ModHotkeyGate.discard(resetKeyMapping);
			return;
		}
		// Handle toggle hotkey
		if (toggleKeyMapping != null && toggleKeyMapping.consumeClick()) {
			boolean newValue = !(CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityEnabled
					&& CCLiveUtilitiesConfig.HANDLER.instance().showKillsUtility);
			CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityEnabled = newValue;
			CCLiveUtilitiesConfig.HANDLER.instance().showKillsUtility = newValue;
			CCLiveUtilitiesConfig.HANDLER.save();
		}
		
		// Handle reset hotkey
		if (resetKeyMapping != null && resetKeyMapping.consumeClick()) {
			reset();
		}
	}
	
	private static void checkDimensionChange(Minecraft client) {
		try {
			if (client.level != null && client.player != null) {
				String newDimension = client.level.dimension().identifier().toString();
				
				if (currentDimension != null && !currentDimension.equals(newDimension)) {
					reset();
				}
				
				// Wenn sich die Dimension geändert hat, den Floor-Cache zurücksetzen
				if (currentDimension == null || !currentDimension.equals(newDimension)) {
					cachedIsOnFloor = null;
				}
				
				currentDimension = newDimension;
			}
		} catch (Exception e) {
			// Silent error handling
		}
	}
	
	private static void reset() {
		initialKills = -1;
		currentKills = 0;
		newKills = 0;
		firstBossBarUpdate = true;
		currentKPM = 0.0;
		sessionStartTime = System.currentTimeMillis(); // Reset timer to current time
		lastKpmUpdateTime = 0;
		lastKpmKillCount = 0;
		currentDimension = null; // Reset dimension tracking
		// Reset cache when resetting
		cachedIsOnFloor = null;
		// Reset next level tracking
		killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
		lastTabListCheck = 0;
	}
	
	private static void readKillsFromBossbar(Minecraft client) {
		try {
			// Bossbar reading is now handled by BossBarMixin
			// This method is kept for potential fallback or future use
			
			// Initialize tracking if needed
			if (isTrackingKills && initialKills == -1) {
				initialKills = 0;
				currentKills = 0;
				newKills = 0;
			}
			
		} catch (Exception e) {
			// Silent error handling
		}
	}
	
	private static int decodeChineseNumber(String text) {
		try {
			StringBuilder numberStr = new StringBuilder();
			Map<Character, Integer> numbers = getChineseNumbers();
			
			for (char c : text.toCharArray()) {
				Integer digit = numbers.get(c);
				if (digit != null) {
					numberStr.append(digit);
				}
			}
			
			if (numberStr.length() > 0) {
				return Integer.parseInt(numberStr.toString());
			}
		} catch (Exception e) {
			// Silent error handling
		}
		
		return -1; // Invalid or no number found
	}
	
	private static void updateKPM() {
		long now = System.currentTimeMillis();
		boolean killsChanged = newKills != lastKpmKillCount;
		if (!SessionRateUtility.shouldRecalculate(lastKpmUpdateTime, killsChanged)) {
			return;
		}

		lastKpmUpdateTime = now;
		lastKpmKillCount = newKills;

		if (sessionStartTime != 0 && newKills != 0) {
			long sessionDuration = now - sessionStartTime;
			if (sessionDuration > 0) {
				double minutesElapsed = (double) sessionDuration / 60000.0;
				currentKPM = (double) newKills / minutesElapsed;
			}
		} else {
			currentKPM = 0.0;
		}
	}
	
	/**
	 * Reads the kills needed until next level from the tab list.
	 * Searches for "[Nächste Ebene]" and reads the number from the line below.
	 */
	private static void updateKillsUntilNextLevel(Minecraft client) {
		try {
			// Check if player is in a floor dimension
			if (!isInFloorDimension(client)) {
				killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
				return;
			}
			
			// Only check every 1 second to avoid performance issues
			long currentTime = System.currentTimeMillis();
			long timeSinceLastCheck = currentTime - lastTabListCheck;
			
			if (timeSinceLastCheck < 1000) {
				return;
			}
			lastTabListCheck = currentTime;
			
			if (client == null || client.getConnection() == null) {
				killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
				return;
			}
			
			var playerList = client.getConnection().getOnlinePlayers();
			if (playerList == null) {
				killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
				return;
			}
			
			// Convert to list to iterate with index
			java.util.List<net.minecraft.client.multiplayer.PlayerInfo> entries = 
				new java.util.ArrayList<>(playerList);
			
			// Helper method to remove Minecraft formatting codes (§ codes)
			java.util.function.Function<String, String> removeFormatting = (text) -> {
				if (text == null) return "";
				// Remove all § codes (formatting codes)
				return text.replaceAll("§[0-9a-fk-or]", "").trim();
			};
			
			// Helper method to get text from an entry
			java.util.function.Function<Integer, String> getEntryText = (entryIndex) -> {
				if (entryIndex < 0 || entryIndex >= entries.size()) {
					return null;
				}
				var entry = entries.get(entryIndex);
				if (entry == null) {
					return null;
				}
				
				net.minecraft.network.chat.Component displayName = entry.getTabListDisplayName();
				if (displayName != null) {
					return displayName.getString();
				} else if (entry.getProfile() != null) {
					return entry.getProfile().name();
				}
				return null;
			};
			
			// Search for "[Nächste Ebene]" first, then check if the entry below contains "ZAHL Kills"
			java.util.regex.Pattern killsPattern = java.util.regex.Pattern.compile(
				"([\\d,.]+)\\s*[Kk]ills?", 
				java.util.regex.Pattern.CASE_INSENSITIVE
			);
			
			for (int i = 0; i < entries.size(); i++) {
				var entry = entries.get(i);
				if (entry == null) {
					continue;
				}
				
				// Get text from entry
				String entryText = getEntryText.apply(i);
				if (entryText == null) {
					continue;
				}
				
				String cleanEntryText = removeFormatting.apply(entryText);
				
				// Check if this entry contains "[Nächste Ebene]"
				if (!cleanEntryText.contains("[Nächste Ebene]")) {
					continue; // Not "[Nächste Ebene]"
				}
				
				// Found "[Nächste Ebene]"! Search through indices below for Kills or "freigeschaltet"
				// Limit search to next 10 entries to avoid going too far
				for (int checkIndex = i + 1; checkIndex < Math.min(i + 11, entries.size()); checkIndex++) {
					String checkText = getEntryText.apply(checkIndex);
					if (checkText == null) {
						continue;
					}
					
					String cleanCheckText = removeFormatting.apply(checkText);
					if (cleanCheckText == null || cleanCheckText.trim().isEmpty()) {
						continue;
					}
					
					// Check if the next level is already unlocked ("freigeschaltet")
					String lowerCheckText = cleanCheckText.toLowerCase();
					if (lowerCheckText.contains("freigeschaltet") || 
					    lowerCheckText.contains("nächste ebene freigeschaltet")) {
						// Next level is already unlocked
						killsUntilNextLevel = NEXT_LEVEL_FREE;
						return; // Stop searching
					}
					
					// Try to find Kills in this line
					java.util.regex.Matcher matcher = killsPattern.matcher(cleanCheckText);
					if (matcher.find()) {
						// Found potential Kills! Check if the entry above contains "[Nächster Meilenstein]"
						if (checkIndex > 0) {
							String aboveText = getEntryText.apply(checkIndex - 1);
							if (aboveText != null) {
								String cleanAboveText = removeFormatting.apply(aboveText);
								
								if (cleanAboveText != null && cleanAboveText.contains("[Nächster Meilenstein]")) {
									// These are milestone kills, not next level kills - continue searching
									continue;
								}
							}
						}
						
						// These are the correct Kills for next level!
						try {
							String numberStr = matcher.group(1).replaceAll("[,.\\s]", "");
							int parsedKills = Integer.parseInt(numberStr);
							killsUntilNextLevel = parsedKills;
							return; // Successfully found and parsed
						} catch (NumberFormatException e) {
							// Continue searching
						}
					}
				}
				
				// If we found "[Nächste Ebene]" but couldn't find valid kills below, set to -1
				killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
				return;
			}
			
			// Not found in tab widget
			killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
		} catch (Exception e) {
			// Silent error handling
			killsUntilNextLevel = NEXT_LEVEL_NOT_FOUND;
		}
	}
	
	/**
	 * Check if the player is currently in a floor dimension
	 */
	private static boolean isInFloorDimension(Minecraft client) {
		if (client == null || client.level == null) {
			return false;
		}
		
		try {
			String dimensionId = client.level.dimension().identifier().toString().toLowerCase();
			// Check if dimension contains "floor" (e.g., "minecraft:floor_1", "minecraft:floor_2", etc.)
			return dimensionId.contains("floor");
		} catch (Exception e) {
			return false;
		}
	}
	
	/**
	 * Calculates the time until next level based on current KPM and kills needed.
	 * @return Time in minutes, or -1 if calculation is not possible
	 */
	private static double calculateTimeUntilNextLevel() {
		if (killsUntilNextLevel < 0 || currentKPM <= 0) {
			return -1;
		}
		
		double time = (double)killsUntilNextLevel / currentKPM;
		return time;
	}

	/**
	 * Text für die Zeile „Nächste Ebene“ (Frei / nicht im Tab / Zeitangabe).
	 */
	private static String formatNextLevelText() {
		if (killsUntilNextLevel == NEXT_LEVEL_FREE) {
			return "Nächste Ebene: Frei";
		}
		if (killsUntilNextLevel == NEXT_LEVEL_NOT_FOUND) {
			return "Nächste Ebene: Nicht im Tab Widget";
		}

		double timeUntilNextLevel = calculateTimeUntilNextLevel();
		if (timeUntilNextLevel < 0 || killsUntilNextLevel < 0) {
			// Kills bekannt, aber noch keine sinnvolle Zeit (z.B. KPM = 0)
			return "Nächste Ebene: -";
		}

		long totalMinutes = (long) timeUntilNextLevel;
		long hours = totalMinutes / 60;
		long minutes = totalMinutes % 60;

		if (hours > 0) {
			if (minutes > 0) {
				return String.format("Nächste Ebene: %dh %dmin", hours, minutes);
			}
			return String.format("Nächste Ebene: %dh", hours);
		}
		if (minutes > 0) {
			return String.format("Nächste Ebene: %dmin", minutes);
		}
		return "Nächste Ebene: <1min";
	}
	
	public static void contributeLayout(Minecraft client) {
		if (client == null) {
			return;
		}
		onHudRender(null, client.getDeltaTracker());
	}

	public static void onHudRender(GuiGraphicsExtractor context, DeltaTracker tickCounter) {
		// Prüfe Konfiguration
		if (!CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return;
		}
		if (!CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityEnabled) {
			return;
		}
		if (!CCLiveUtilitiesConfig.HANDLER.instance().showKillsUtility) {
			return;
		}
		
		if (!isTrackingKills) {
			return;
		}
		if (!net.felix.utilities.Other.hud.HudOverlayVisibility.shouldRenderWorldHudOverlays()) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null) {
			return;
		}
		
		// Hide overlay if F1 menu (debug screen) is open
		if (client.gui.hud.isHidden()) {
			return;
		}

		// Render nur wenn Overlays sichtbar sind und keine Equipment-Overlays aktiv sind
		if (showOverlays && !EquipmentDisplayUtility.isEquipmentOverlayActive()) {
			renderKillsDisplay(context, client);
		}
	}
	
	private static void renderKillsDisplay(GuiGraphicsExtractor context, Minecraft client) {
		if (client.getWindow() == null) {
			return;
		}
		
		int screenWidth = client.getWindow().getGuiScaledWidth();
		
		// Position aus der Konfiguration
		int xOffset = CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityX;
		int yOffset = CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityY;
		
		// Prepare text content
		String title = killsRateUnit().withBase("Kills");
		String kpmText = formatKillsPerUnitLine();
		String newKillsText = String.format("Kills: %d", newKills);
		
		// Calculate session time text
		String timeText = "";
		if (sessionStartTime > 0 || isTrackingKills) {
			long sessionDuration = sessionStartTime > 0 ? System.currentTimeMillis() - sessionStartTime : 0;
			long minutes = sessionDuration / 60000;
			long seconds = (sessionDuration % 60000) / 1000;
			timeText = String.format("Zeit: %02d:%02d", minutes, seconds);
		}
		
		// Calculate time until next level - only show if enabled in config
		String nextLevelText = "";
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowNextLevel) {
			nextLevelText = formatNextLevelText();
		}
		
		// Calculate required kills text - only show if enabled in config
		String requiredKillsText = "";
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowRequiredKills) {
			requiredKillsText = "Benötigte Kills: -";
			if (killsUntilNextLevel >= 0) {
				requiredKillsText = String.format("Benötigte Kills: %d", killsUntilNextLevel);
			}
		}
		
		// Calculate dynamic overlay size based on text content
		int titleWidth = client.font.width(title);
		int kpmWidth = client.font.width(kpmText);
		int newKillsWidth = client.font.width(newKillsText);
		int timeWidth = timeText.isEmpty() ? 0 : client.font.width(timeText);
		int nextLevelWidth = nextLevelText.isEmpty() ? 0 : client.font.width(nextLevelText);
		int requiredKillsWidth = requiredKillsText.isEmpty() ? 0 : client.font.width(requiredKillsText);
		
		// Find the widest text
		int maxTextWidth = Math.max(Math.max(titleWidth, kpmWidth), 
			Math.max(Math.max(Math.max(newKillsWidth, timeWidth), nextLevelWidth), requiredKillsWidth));
		
		// Calculate overlay dimensions with padding
		int overlayWidth = Math.max(MIN_OVERLAY_WIDTH, maxTextWidth + (PADDING * 2));
		
		// Calculate height based on actual Y positions of text
		// Title: PADDING (5)
		// KPM: PADDING + 15 (20)
		// Kills: 20 + LINE_HEIGHT (32)
		// Zeit: 32 + LINE_HEIGHT (44) if shown
		// Nächste Ebene: 44 + LINE_HEIGHT (56) or 32 + LINE_HEIGHT (44) if Zeit not shown
		// Benötigte Kills: 56 + LINE_HEIGHT (68) or 44 + LINE_HEIGHT (56) if Zeit not shown
		// Final Y position of last text: 68 (with Zeit) or 56 (without Zeit)
		// Height = last Y position + actual text height + bottom padding (same as top padding)
		int lastTextY = PADDING + 15; // Start with KPM position
		lastTextY += LINE_HEIGHT; // Kills line
		if (!timeText.isEmpty()) {
			lastTextY += LINE_HEIGHT; // Zeit line
		}
		if (!nextLevelText.isEmpty()) {
			lastTextY += LINE_HEIGHT; // Nächste Ebene line (only if enabled)
		}
		if (!requiredKillsText.isEmpty()) {
			lastTextY += LINE_HEIGHT; // Benötigte Kills line (only if enabled)
		}
		int textHeight = client.font.lineHeight; // Use actual text height
		int overlayHeight = Math.max(MIN_OVERLAY_HEIGHT, lastTextY + textHeight + PADDING); // Last text Y position + text height + bottom padding (same as top)
		
		// Determine if overlay is on left or right side of screen
		// Base position calculation (assuming default width)
		int baseX = screenWidth - MIN_OVERLAY_WIDTH - xOffset;
		boolean isOnLeftSide = baseX < screenWidth / 2;
		
		// Calculate X position based on side
		// If on left side: expand to the right (keep left edge fixed)
		// If on right side: expand to the left (keep right edge fixed)
		int xPosition;
		if (isOnLeftSide) {
			// Keep left edge fixed, expand to the right
			// Calculate left edge position from offset
			// xOffset is distance from right edge with default width
			int leftEdgeX = screenWidth - MIN_OVERLAY_WIDTH - xOffset;
			xPosition = leftEdgeX;
		} else {
			// Keep right edge fixed, expand to the left
			// Right edge stays at: screenWidth - xOffset
			xPosition = screenWidth - overlayWidth - xOffset;
		}
		
		int yPosition = yOffset;
		
		// Skaliere basierend auf der Config
		float scale = CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityScale;
		if (scale <= 0) scale = 1.0f; // Sicherheitscheck
		net.felix.utilities.DragOverlay.dock.model.OverlayDockRect killsDock = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.placeLive(
				net.felix.utilities.DragOverlay.dock.model.OverlayDockIds.KILLS,
				xPosition, yPosition, Math.round(overlayWidth * scale), Math.round(overlayHeight * scale));
		if (net.felix.utilities.DragOverlay.dock.OverlayDockLayout.isMeasuring()) {
			return;
		}
		xPosition = killsDock.x();
		yPosition = killsDock.y();
		scale = net.felix.utilities.DragOverlay.dock.OverlayDockLayout.effectiveScale(
				net.felix.utilities.DragOverlay.dock.model.OverlayDockIds.KILLS, scale);
		
		// Übersetze zur Position und skaliere von dort aus
		Matrix3x2fStack matrices = context.pose();
		matrices.pushMatrix();
		matrices.translate(xPosition, yPosition);
		matrices.scale(scale, scale);
		
		// Draw semi-transparent background only if enabled (skaliert)
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowBackground) {
			context.fill(0, 0, overlayWidth, overlayHeight, 0x80000000);
		}
		
		// Draw title (skaliert)
		int titleColor = CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityHeaderColor.getRGB();
		context.text(
			client.font,
			title,
			PADDING,
			PADDING,
			titleColor,
			true
		);
		
		// Draw KPM (skaliert)
		int currentY = PADDING + 15;
		int textColor = CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityTextColor.getRGB();
		context.text(
			client.font,
			kpmText,
			PADDING,
			currentY,
			textColor,
			true
		);
		
		currentY += LINE_HEIGHT;
		
		// Draw new kills (skaliert)
		context.text(
			client.font,
			newKillsText,
			PADDING,
			currentY,
			textColor,
			true
		);
		
		// Draw session time if available (skaliert)
		if (!timeText.isEmpty()) {
			currentY += LINE_HEIGHT;
			context.text(
				client.font,
				timeText,
				PADDING,
				currentY,
				textColor,
			true
			);
		}
		
		// Draw time until next level (only if enabled in config)
		if (!nextLevelText.isEmpty()) {
			currentY += LINE_HEIGHT;
			context.text(
				client.font,
				nextLevelText,
				PADDING,
				currentY,
				textColor,
				true
			);
		}
		
		// Draw required kills (only if enabled in config)
		if (!requiredKillsText.isEmpty()) {
			currentY += LINE_HEIGHT;
			context.text(
				client.font,
				requiredKillsText,
				PADDING,
				currentY,
				textColor,
				true
			);
		}
		
		// Matrix-Transformationen wiederherstellen
		matrices.popMatrix();
	}
	
	private static boolean isOnFloor() {
		// Verwende den gecachten Wert, falls verfügbar
		if (cachedIsOnFloor != null) {
			return cachedIsOnFloor;
		}
		
		// Nur berechnen, wenn der Cache leer ist (beim ersten Aufruf)
		try {
			var client = Minecraft.getInstance();
			if (client != null && client.level != null) {
				String dimensionId = client.level.dimension().identifier().toString().toLowerCase();
				boolean isFloor = dimensionId.contains("floor");
				cachedIsOnFloor = isFloor; // Cache den Wert
				return isFloor;
			}
		} catch (Exception e) {
			// Silent error handling
		}
		return false;
	}
	
	/**
	 * Get current KPM
	 */
	public static double getCurrentKPM() {
		return currentKPM;
	}
	
	/**
	 * Get new kills (kills made since entering the floor)
	 */
	public static int getNewKills() {
		return newKills;
	}
	
	/**
	 * Get total kills from bossbar
	 */
	public static int getTotalKills() {
		return currentKills;
	}
	
	/**
	 * Check if we have any kill data
	 */
	public static boolean hasKills() {
		return newKills > 0 || currentKills > 0;
	}

	public static long getSessionStartTime() {
		return sessionStartTime;
	}

	public static int getKillsUntilNextLevel() {
		return killsUntilNextLevel;
	}

	public static boolean isTrackingKills() {
		return isTrackingKills;
	}
	
	/**
	 * Get current overlay width based on actual text content
	 */
	public static int getCurrentOverlayWidth(Minecraft client) {
		if (client == null || client.font == null) {
			return MIN_OVERLAY_WIDTH;
		}
		
		// Prepare text content (same as in renderKillsDisplay)
		String title = killsRateUnit().withBase("Kills");
		String kpmText = formatKillsPerUnitLine();
		String newKillsText = String.format("Kills: %d", newKills);
		
		// Calculate session time text
		String timeText = "";
		if (sessionStartTime > 0 || isTrackingKills) {
			long sessionDuration = sessionStartTime > 0 ? System.currentTimeMillis() - sessionStartTime : 0;
			long minutes = sessionDuration / 60000;
			long seconds = (sessionDuration % 60000) / 1000;
			timeText = String.format("Zeit: %02d:%02d", minutes, seconds);
		}
		
		// Calculate time until next level - only show if enabled in config
		String nextLevelText = "";
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowNextLevel) {
			nextLevelText = formatNextLevelText();
		}
		
		// Calculate required kills text - only show if enabled in config
		String requiredKillsText = "";
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowRequiredKills) {
			requiredKillsText = "Benötigte Kills: -";
			if (killsUntilNextLevel >= 0) {
				requiredKillsText = String.format("Benötigte Kills: %d", killsUntilNextLevel);
			}
		}
		
		// Calculate widths
		int titleWidth = client.font.width(title);
		int kpmWidth = client.font.width(kpmText);
		int newKillsWidth = client.font.width(newKillsText);
		int timeWidth = timeText.isEmpty() ? 0 : client.font.width(timeText);
		int nextLevelWidth = nextLevelText.isEmpty() ? 0 : client.font.width(nextLevelText);
		int requiredKillsWidth = requiredKillsText.isEmpty() ? 0 : client.font.width(requiredKillsText);
		
		// Find the widest text
		int maxTextWidth = Math.max(Math.max(titleWidth, kpmWidth), 
			Math.max(Math.max(Math.max(newKillsWidth, timeWidth), nextLevelWidth), requiredKillsWidth));
		
		// Calculate overlay width with padding
		return Math.max(MIN_OVERLAY_WIDTH, maxTextWidth + (PADDING * 2));
	}
	
	/**
	 * Get current overlay height based on actual content
	 * This matches the calculation in renderKillsDisplay exactly
	 * 
	 * Y positions in renderKillsDisplay:
	 * - Title: PADDING (5)
	 * - KPM: PADDING + 15 (20)
	 * - Kills: 20 + LINE_HEIGHT (32)
	 * - Zeit: 32 + LINE_HEIGHT (44) if shown
	 * - Nächste Ebene: only if enabled in config
	 * - Benötigte Kills: only if enabled in config
	 */
	public static int getCurrentOverlayHeight() {
		// Calculate height based on actual Y positions (same as renderKillsDisplay)
		int lastTextY = PADDING + 15; // Start with KPM position
		lastTextY += LINE_HEIGHT; // Kills line
		
		// Zeit line (only added if timeText is not empty, same logic as renderKillsDisplay)
		if (sessionStartTime > 0 || isTrackingKills) {
			lastTextY += LINE_HEIGHT;
		}
		
		// Nächste Ebene line (only if enabled in config, same as renderKillsDisplay)
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowNextLevel) {
			lastTextY += LINE_HEIGHT;
		}
		
		// Benötigte Kills line (only if enabled in config, same as renderKillsDisplay)
		if (CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityShowRequiredKills) {
			lastTextY += LINE_HEIGHT;
		}
		
		// Get actual text height from client
		Minecraft client = Minecraft.getInstance();
		int textHeight = (client != null && client.font != null) ? client.font.lineHeight : 9;
		
		// Height = last text Y position + actual text height + bottom padding (same as top padding)
		return Math.max(MIN_OVERLAY_HEIGHT, lastTextY + textHeight + PADDING);
	}
	
	/**
	 * Process bossbar kills from mixin
	 * This method is called by BossBarMixin when a bossbar with kill information is found
	 */
	public static void processBossBarKills(String bossBarName) {
		try {
			if (!isTrackingKills) {
				return;
			}
			
			int kills = decodeChineseNumber(bossBarName);
			
			if (kills >= 0) {
				if (firstBossBarUpdate) {
					initialKills = kills;
					currentKills = kills;
					newKills = 0;
					firstBossBarUpdate = false;
				} else if (kills > currentKills) {
					currentKills = kills;
					newKills = currentKills - initialKills;
				} else if (kills < currentKills) {
					initialKills = kills;
					currentKills = kills;
					newKills = 0;
				} else {
					currentKills = kills;
					newKills = currentKills - initialKills;
				}
			}
		} catch (Exception e) {
			// Silent error handling
		}
	}

	private static String formatKillsPerUnitLine() {
		RateDisplayUnit unit = killsRateUnit();
		return unit.formatAbbrevLine("KPM", String.format("%.1f", unit.fromPerMinute(currentKPM)));
	}

	private static RateDisplayUnit killsRateUnit() {
		return RateDisplayUnit.orDefault(CCLiveUtilitiesConfig.HANDLER.instance().killsUtilityRateUnit);
	}
}