package net.felix.utilities.Farmworld.farmzone.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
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

	@Test
	void observerReceivesReasonsForHeldDroppedAndPassedSounds() {
		List<String> events = new ArrayList<>();
		filter.observer((state, reason, now) -> {
			assertFalse(reason.isBlank());
			events.add(state);
		});
		filter.hold(() -> played++, 0);
		filter.update(ModuleSoundFilter.HOLD_MS);
		filter.hold(() -> played++, 500);
		filter.chain(520);
		filter.hold(() -> played++, 600);
		assertEquals(List.of("held", "passed", "held", "dropped (claimed)", "dropped"), events);
	}
}
