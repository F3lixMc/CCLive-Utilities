package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ModuleSoundFilterTest {

	private final ModuleSoundFilter filter = new ModuleSoundFilter();
	private int played;

	@Test
	void soundBeforeTheModuleIsDropped() {
		filter.hold(() -> played++, 0);
		filter.chain(50);
		filter.update(1000);
		assertEquals(0, played);
	}

	@Test
	void soundAfterTheModuleIsDropped() {
		filter.chain(0);
		filter.hold(() -> played++, ModuleSoundFilter.AFTER_MS - 1);
		filter.update(1000);
		assertEquals(0, played);
	}

	@Test
	void otherSoundIsPlayedOnceAndLate() {
		filter.hold(() -> played++, 0);
		filter.update(ModuleSoundFilter.HOLD_MS - 1);
		assertEquals(0, played);
		filter.update(ModuleSoundFilter.HOLD_MS);
		filter.update(1000);
		assertEquals(1, played);
	}
}
