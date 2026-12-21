package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.List;
import java.util.Locale;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Farmworld.farmzone.hud.MinedBlockDetector.Cell;
import net.felix.utilities.Farmworld.farmzone.hud.MinedBlockDetector.Mined;
import net.minecraft.core.registries.BuiltInRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Optional log of the farm zone detector and sound decisions. */
final class FarmzoneDebugTracker {

	private static final Logger LOGGER = LoggerFactory.getLogger("CCLiveUtilities/FarmzoneDebug");
	private static Cell lastAttackCell;
	private static FarmzoneHud.BlockKey lastAttackBlock;

	private FarmzoneDebugTracker() {
	}

	static void reset() {
		lastAttackCell = null;
		lastAttackBlock = null;
	}

	static void attacked(Cell cell, FarmzoneHud.BlockKey block) {
		if (!enabled()) {
			return;
		}
		if (cell.equals(lastAttackCell) && block.equals(lastAttackBlock)) {
			return;
		}
		lastAttackCell = cell;
		lastAttackBlock = block;
		LOGGER.info("[FarmzoneDebug] attack {} at ({},{},{})", id(block), cell.x(), cell.y(), cell.z());
	}

	static void decided(Cell cell, FarmzoneHud.BlockKey before, FarmzoneHud.BlockKey after, String decision,
			List<Mined<FarmzoneHud.BlockKey>> mined,
			long msSinceAttack, int distanceSquared) {
		if (!enabled()) {
			return;
		}
		String since = formatMs(msSinceAttack);
		String dist = distanceSquared < 0 ? "none" : String.format(Locale.ROOT, "%.1f", Math.sqrt(distanceSquared));
		if (mined.isEmpty()) {
			LOGGER.info("[FarmzoneDebug] block ({},{},{}) {} -> {} (msSinceAttack={}, dist={}): {}",
					cell.x(), cell.y(), cell.z(), id(before), id(after), since, dist, decision);
			return;
		}
		StringBuilder chain = new StringBuilder();
		for (Mined<FarmzoneHud.BlockKey> block : mined) {
			if (!chain.isEmpty()) {
				chain.append(", ");
			}
			chain.append('#').append(block.chainIndex()).append(' ').append(id(block.block()))
					.append(" at (").append(block.cell().x()).append(',').append(block.cell().y()).append(',')
					.append(block.cell().z()).append(") from (").append(block.origin().x()).append(',')
					.append(block.origin().y()).append(',').append(block.origin().z()).append(')');
		}
		LOGGER.info("[FarmzoneDebug] block ({},{},{}) {} -> {} (msSinceAttack={}, dist={}): {} [{}]",
				cell.x(), cell.y(), cell.z(), id(before), id(after), since, dist, decision, chain);
	}

	static void sound(String state, String reason, long msSinceAttack) {
		if (!enabled()) {
			return;
		}
		LOGGER.info("[FarmzoneDebug] sound {} ({}, msSinceAttack={})", state, reason, formatMs(msSinceAttack));
	}

	static void soundBypassed(long msSinceAttack) {
		if (!enabled()) {
			return;
		}
		LOGGER.info("[FarmzoneDebug] sound passed immediately (detector inactive, msSinceAttack={} - would drop if chain recognized)",
				formatMs(msSinceAttack));
	}

	private static boolean enabled() {
		return CCLiveUtilitiesConfig.HANDLER.instance().farmzoneDebugTracker;
	}

	private static String formatMs(long ms) {
		return ms < 0 ? "none" : ms + "ms";
	}

	private static String id(FarmzoneHud.BlockKey key) {
		String id = BuiltInRegistries.BLOCK.getKey(key.block()).toString();
		return key.age() < 0 ? id : id + "[age=" + key.age() + "]";
	}
}
