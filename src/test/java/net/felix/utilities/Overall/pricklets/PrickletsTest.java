package net.felix.utilities.Overall.pricklets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.felix.utilities.Other.hud.RateDisplayUnit;
import net.felix.utilities.Overall.pricklets.Pricklets.Drop;
import net.felix.utilities.Overall.pricklets.Pricklets.Element;
import net.felix.utilities.Overall.pricklets.Pricklets.Elements;
import net.felix.utilities.Overall.pricklets.Pricklets.Kind;
import net.felix.utilities.Overall.pricklets.Pricklets.Rarity;
import net.felix.utilities.Overall.tooltip.TooltipLayout;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Block;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Line;
import net.felix.utilities.Overall.tooltip.TooltipLayout.Run;
import org.junit.jupiter.api.Test;

class PrickletsTest {

	@Test
	void chatReaderReadsPrickletAndThorn() {
		Pricklets.ChatReader reader = new Pricklets.ChatReader();
		assertNull(reader.feed("[Legend] Du hast folgendes Pricklet erhalten:", 0xFFFFFF, 0));
		assertEquals(new Drop(Kind.PRICKLET, "Net", Rarity.UNCOMMON), reader.feed("Net", 0x1EFF00, 10));
		assertEquals(new Drop(Kind.THORN, "Dornenname", Rarity.RARE), reader.feed("+ Dornenname", 0x0070DD, 20));
		// An unrelated message ends the drop
		assertNull(reader.feed("[Legend] Daten erfolgreich geladen!", (Integer) null, 30));
		assertNull(reader.feed("+ Später", 0xFFFFFF, 40));
	}

	@Test
	void chatReaderReadsOneLineMessage() {
		Pricklets.ChatReader reader = new Pricklets.ChatReader();
		Map<String, Integer> colors = Map.of("Carry", 0xA335EE);
		assertEquals(new Drop(Kind.PRICKLET, "Carry", Rarity.EPIC),
				reader.feed("[Legend] Du hast ein Carry Pricklet erhalten.", colors::get, 0));
		assertEquals(new Drop(Kind.THORN, "Dorn", Rarity.COMMON), reader.feed("+ Dorn", (Integer) null, 10));
		assertEquals(new Drop(Kind.PRICKLET, "Brew", Rarity.COMMON),
				reader.feed("§7[§602:14§7] §f[§6Legend§f] §aDu hast ein Brew §aPricklet erhalten.", part -> null, 20));
	}

	@Test
	void nameColorComesFromItsOwnSegment() {
		List<Map.Entry<String, Integer>> parts = List.of(Map.entry("Legend", 0xFFAA00),
				Map.entry("Du hast ein", 0x55FF55), Map.entry("Carry", 0xFF8000), Map.entry("Pricklet erhalten.", 0x55FF55));
		assertEquals(0xFF8000, PrickletTracker.colorOf(parts, "Carry"));
		assertEquals(0xAAAAAA, PrickletTracker.colorOf(List.of(Map.entry("+ Dorn", 0xAAAAAA)), "Dorn"));
		assertNull(PrickletTracker.colorOf(List.of(Map.entry("Legend", 0xFFAA00)), "Brew"));
	}

	@Test
	void chatReaderIgnoresNamesTooLate() {
		Pricklets.ChatReader reader = new Pricklets.ChatReader();
		reader.feed("[Legend] Du hast folgendes Pricklet erhalten:", (Integer) null, 0);
		assertNull(reader.feed("Yield", 0xFFFFFF, Pricklets.ChatReader.MAX_GAP_MS + 1));
	}

	@Test
	void rarityFollowsTheNameColor() {
		assertEquals(Rarity.COMMON, Pricklets.rarityOf(null));
		assertEquals(Rarity.COMMON, Pricklets.rarityOf(0xFFFFFF));
		assertEquals(Rarity.UNCOMMON, Pricklets.rarityOf(0x55FF55));
		assertEquals(Rarity.RARE, Pricklets.rarityOf(0x5555FF));
		assertEquals(Rarity.EPIC, Pricklets.rarityOf(0xA335EE));
		assertEquals(Rarity.LEGENDARY, Pricklets.rarityOf(0xFF8000));
		assertEquals(Rarity.LEGENDARY, Pricklets.rarityOf(0xFF7F05));
		assertEquals(Rarity.ETERNAL, Pricklets.rarityOf(0xE6CC80));
		// Eternal has no slot in the drop counters
		assertEquals(Rarity.LEGENDARY, Pricklets.dropRarityOf(0xE6CC80));
	}

	@Test
	void itemIsRecognizedFromItsLore() {
		List<String> lore = List.of("", "Erfahrung: [██████████] 170/170", "Energie: [░░░░░░░░░░] 6/90",
				"Zugewiesen an: Seelenernter", "Status: Arbeitet", "Element: Transport");
		assertTrue(Pricklets.isPricklet(lore));
		assertEquals(new Elements(Element.TRANSPORTING, null, false), Pricklets.elementsOf(lore));
		assertFalse(Pricklets.isPricklet(List.of("Menge: 694")));
		assertEquals("Carry", Pricklets.baseName("Carry [Lv. 2] "));
		assertEquals(Element.MINING, Pricklets.KNOWN.get("Echo").element());
		assertEquals("Fabrik", Pricklets.findPlace("Yield"));
		assertEquals("Fabrik", Pricklets.findPlace("Reaper"));
		assertEquals("Sonstige", Pricklets.findPlace("Unbekannt"));
	}

	@Test
	void bredPrickletHasTwoElements() {
		List<String> lore = List.of("", "Erfahrung: [██████████] 300/300", "Energie: [█████░░░░░] 378/700",
				"Elemente: Bergbau (Rohes Eisenerz)-Transport", "Fusionspunkte: 2");
		assertTrue(Pricklets.isPricklet(lore));
		assertEquals(new Elements(Element.MINING, Element.TRANSPORTING, true), Pricklets.elementsOf(lore));
		assertEquals(new Elements(Element.TRANSPORTING, Element.LOGGING, true),
				Pricklets.elementsOf(List.of("Elemente: Transport-Holzfällen (Kaktus-Holz)")));
	}

	@Test
	void shopPrickletIsRecognizedWithoutExperience() {
		List<String> lore = List.of("", "Max. Energie: 2,000 - 2,500", "Element: Recycling", "", "Attribute:");
		assertTrue(Pricklets.isPricklet(lore));
		assertEquals(Element.RECYCLING, Pricklets.elementsOf(lore).main());
		assertTrue(Pricklets.isPricklet(List.of("", "Energie: ∞", "Element: Transport", "", "Attribute:")));
		assertFalse(Pricklets.isPricklet(List.of("Max. Energie: 2,000 - 2,500")));
	}

	@Test
	void parentsOfBredPrickletStandSideBySide() {
		List<Line> lines = Stream.of("Rust-Carry", "", "Energie: 1/2", "", "Haupt-Elternteil: Rust", "Attribute:", "",
				"Passiv:", "", "Sekundärer Elternteil: Carry", "Attribute:", "", "Dornen:", " • Dorn", "",
				"[Linksklick] Füttern").map(PrickletsTest::line).toList();
		List<Block> blocks = new PrickletDisplay.Template().build(lines);
		int index = 0;
		while (!(blocks.get(index) instanceof PrickletDisplay.Parents)) {
			index++;
		}
		PrickletDisplay.Parents parents = (PrickletDisplay.Parents) blocks.get(index);
		assertEquals(List.of("Haupt-Elternteil: Rust", "Attribute:", "", "Passiv:"),
				parents.main().stream().map(Line::plain).toList());
		assertEquals(List.of("Sekundärer Elternteil: Carry", "Attribute:"),
				parents.secondary().stream().map(Line::plain).toList());
		assertEquals("Dornen:", ((PrickletDisplay.Wrapped) blocks.get(index + 1)).line().plain());
	}

	private static Line line(String text) {
		return new Line(List.of(new Run(text, TooltipLayout.WHITE, null)), List.of(), false);
	}

	@Test
	void countsAddUpOverAreas() {
		Map<String, int[]> areas = new java.util.TreeMap<>(Map.of(
				"Aincraft", new int[] {3, 0, 0, 0, 0}, "Farmzone", new int[] {4, 1, 0, 0, 0}));
		int[] sum = Pricklets.sum(areas.values());
		assertEquals(8, Pricklets.total(sum));
		assertEquals(7, sum[0]);
		assertEquals(1, sum[1]);
	}

	@Test
	void trackerTotalShowsRateInChosenUnit() {
		assertEquals("Pricklets gesamt: 6 (12/h)",
				PrickletTracker.totalLine("Pricklets", 6, 30 * 60_000L, RateDisplayUnit.PER_HOUR));
		assertEquals("Dornen gesamt: 0 (0,0/min)",
				PrickletTracker.totalLine("Dornen", 0, 0L, RateDisplayUnit.PER_MINUTE));
		// Right after the first find the time counts as one minute, no 3600/h spike
		assertEquals("Pricklets gesamt: 1 (60/h)",
				PrickletTracker.totalLine("Pricklets", 1, 2_000L, RateDisplayUnit.PER_HOUR));
	}
}
