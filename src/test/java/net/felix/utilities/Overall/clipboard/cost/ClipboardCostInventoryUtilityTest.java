package net.felix.utilities.Overall.clipboard.cost;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipboardCostInventoryUtilityTest {

	@Test
	void scansOnlyChangedMenus() {
		ClipboardCostInventoryUtility.ScanGuard guard = new ClipboardCostInventoryUtility.ScanGuard();
		Object lore = new Object();
		assertTrue(guard.shouldScan("A", List.of(lore)));
		assertFalse(guard.shouldScan("A", List.of(lore)));
		assertTrue(guard.shouldScan("B", List.of(lore)));
		assertTrue(guard.shouldScan("B", List.of(new Object())));
	}

	@Test
	void rescansAfterASecond() {
		ClipboardCostInventoryUtility.ScanGuard guard = new ClipboardCostInventoryUtility.ScanGuard();
		List<Object> content = List.of(new Object());
		assertTrue(guard.shouldScan("A", content));
		for (int i = 0; i < 19; i++) {
			assertFalse(guard.shouldScan("A", content));
		}
		assertTrue(guard.shouldScan("A", content));
	}

	@Test
	void stripsFormatting() {
		assertEquals("15 / 6 Elder Herz",
				ClipboardCostInventoryUtility.stripFormatting("§#FF0000㔙15 / 6§a Elder Herz㔚 "));
		assertEquals("", ClipboardCostInventoryUtility.stripFormatting(null));
	}
}
