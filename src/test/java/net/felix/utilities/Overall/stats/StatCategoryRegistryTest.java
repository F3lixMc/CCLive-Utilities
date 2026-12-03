package net.felix.utilities.Overall.stats;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatCategoryRegistryTest {

	@Test
	void isolatesFailingProviderAndNullProviderIntoErrorCards() {
		StatCategoryRegistry registry = new StatCategoryRegistry();
		registry.register("ok1", "Erste", StatIcon.SMITH, () -> new StatCategory(
				"ok1", "Erste", StatIcon.SMITH,
				List.of(new StatCategory.Section("Sektion", List.of(
						StatEntry.of(StatIcon.SMITH, "Crafts", () -> "42", "Gesamt"))))));
		registry.register("broken", "Kaputt", StatIcon.SWORD, () -> {
			throw new IllegalStateException("Boom");
		});
		registry.register("null_cat", "Leer", StatIcon.CHEST, () -> null);
		registry.register("ok2", "Zweite", StatIcon.COINS, () -> new StatCategory(
				"ok2", "Zweite", StatIcon.COINS,
				List.of(new StatCategory.Section("Coins", List.of(
						StatEntry.of(StatIcon.COINS, "Coins", () -> "100"))))));

		List<StatCategory> built = registry.buildAll();
		assertEquals(4, built.size());
		assertEquals("ok1", built.get(0).id());
		assertEquals("broken", built.get(1).id());
		assertEquals("null_cat", built.get(2).id());
		assertEquals("ok2", built.get(3).id());

		StatEntry.Resolved okEntry = built.get(0).sections().get(0).entries().get(0).resolve();
		assertFalse(okEntry.error());
		assertEquals("42", okEntry.value());

		StatEntry.Resolved brokenEntry = built.get(1).sections().get(0).entries().get(0).resolve();
		assertTrue(brokenEntry.error());
		assertEquals("Fehler", brokenEntry.value());
		assertTrue(brokenEntry.subLine().contains("IllegalStateException"));
		assertTrue(brokenEntry.subLine().contains("Boom"));

		StatEntry.Resolved nullEntry = built.get(2).sections().get(0).entries().get(0).resolve();
		assertTrue(nullEntry.error());
		assertEquals("Fehler", nullEntry.value());
	}

	@Test
	void isolatesFailingStatEntrySupplierDuringResolve() {
		StatEntry failing = StatEntry.of(StatIcon.COINS, "Fehlerhafter Wert", () -> {
			throw new ArithmeticException("div by zero");
		}, () -> "Sitzung");

		StatEntry.Resolved resolved = failing.resolve();
		assertTrue(resolved.error());
		assertEquals(StatIcon.WARNING, resolved.icon());
		assertEquals("Fehler", resolved.value());
		assertTrue(resolved.subLine().contains("ArithmeticException"));
	}

	@Test
	void rejectsBlankCategoryId() {
		StatCategoryRegistry registry = new StatCategoryRegistry();
		assertThrows(IllegalArgumentException.class,
				() -> registry.register("  ", "Test", StatIcon.OVERVIEW, () -> null));
	}

	@Test
	void defaultRegistryBuildsAllCategoriesWithoutThrowingInHeadlessTests() {
		List<StatCategory> categories = StatCategoryRegistry.defaults().buildAll();
		assertTrue(categories.size() >= 6);
		List<StatisticsLayout.ResolvedCategory> resolved = StatisticsLayout.resolveAll(categories);
		assertEquals(categories.size(), resolved.size());
		for (StatisticsLayout.ResolvedCategory category : resolved) {
			assertFalse(category.sections().isEmpty(), "Expected sections for " + category.id());
			for (StatisticsLayout.ResolvedSection section : category.sections()) {
				for (StatEntry.Resolved entry : section.entries()) {
					assertFalse(entry.error(), "Unexpected error card in " + category.id() + ": " + entry);
				}
			}
		}
	}
}
