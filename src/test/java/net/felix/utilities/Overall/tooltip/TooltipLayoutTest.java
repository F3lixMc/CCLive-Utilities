package net.felix.utilities.Overall.tooltip;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.felix.utilities.Overall.tooltip.TooltipLayout.*;
import org.junit.jupiter.api.Test;

class TooltipLayoutTest {

	/** '>' is a spacer of 32 pixels. */
	private static Line line(String... parts) {
		List<Run> runs = new ArrayList<>();
		for (int i = 0; i < parts.length; i++) {
			runs.add(new Run(parts[i], 0x100 + i, null));
		}
		return TooltipLayout.align(runs, c -> c == '>', c -> 32);
	}

	private static <T> T only(List<Block> blocks, Class<T> type) {
		List<T> found = blocks.stream().filter(type::isInstance).map(type::cast).toList();
		assertEquals(1, found.size(), type.getSimpleName());
		return found.getFirst();
	}

	private static final GearTemplate GEAR = new GearTemplate();
	private static final ViewerTemplate VIEWER = new ViewerTemplate();

	private static boolean isGear(List<Line> lines) {
		return VIEWER.matches(lines) || GEAR.matches(lines);
	}

	private static List<Block> gear(List<Line> lines) {
		return VIEWER.matches(lines) ? VIEWER.build(lines) : GEAR.build(lines);
	}

	@Test
	void firstMatchingTemplateWins() {
		TooltipTemplate custom = new TooltipTemplate() {
			@Override
			public boolean matches(List<Line> lines) {
				return lines.getFirst().plain().startsWith("Eigen");
			}

			@Override
			public List<Block> build(List<Line> lines) {
				return List.of(new Badges(List.of(new Tag("Eigen", 0))));
			}
		};
		List<TooltipTemplate> templates = List.of(custom, GEAR);
		assertInstanceOf(Badges.class, TooltipTemplate.Registry.build(templates, List.of(line("Eigenes"))).getFirst());
		assertInstanceOf(Header.class, TooltipTemplate.Registry.build(templates, List.of(line("A - [Bauplan]"))).getFirst());
		assertInstanceOf(TextBlock.class, TooltipTemplate.Registry.build(templates, List.of(line("Stein"))).getFirst());
		TooltipTemplate broken = new TooltipTemplate() {
			@Override
			public boolean matches(List<Line> lines) {
				throw new IllegalStateException("test");
			}

			@Override
			public List<Block> build(List<Line> lines) {
				return List.of();
			}
		};
		assertInstanceOf(TextBlock.class, TooltipTemplate.Registry.build(List.of(broken), List.of(line("Stein"))).getFirst());
		List<Line> noText = new java.util.ArrayList<>();
		noText.add(null);
		assertInstanceOf(Other.class, TooltipTemplate.Registry.build(templates, noText).getFirst());
	}

	@Test
	void blueprint() {
		List<Line> lines = List.of(
				line(">", "Lichtschildstampfer ", "- ", "[Bauplan]", ">", " [e97]"),
				line("Schuhe", ">>", "Platte"), line(),
				line(">", "[", "Eigenschaften", "]", ">"), line("Rüstung 143"), line(),
				line(">", "Statistik", ">"),
				line("⦁ [", "Attribute", "]"), line("⦁ [", "Fähigkeiten", "]"), line("⦁ [", "Fähigkeiten", "]"),
				line(">>㖬"), line(),
				line("Enthält: ", "Aspekt des Kaktusmeister"), line("(Shift für mehr Info)"),
				line("Benötigt:"),
				line("34,076,993,884 / 9,960,822 Coins"), line("17,872nd / 918,038me Kaktus"),
				line("15 / 6 Elder Herz", " (Ebene 97)"), line(),
				line("An Pinnwand anheften mit Hotkey: P"),
				line("[", "Linksklick", "] ", "Herstellen"),
				line("[", "Shift+Linksklick", "]: ", "10x Herstellen"));
		assertTrue(isGear(lines));
		List<Block> blocks = gear(lines);

		Header header = only(blocks, Header.class);
		assertEquals("Lichtschildstampfer", TooltipLayout.text(header.name()));
		assertEquals(List.of("Bauplan", "e97"), header.tags().stream().map(Tag::text).toList());
		assertEquals(List.of("Schuhe", "Platte"), header.subtitle());
		assertEquals("㖬", TooltipLayout.text(header.rarity()));
		assertEquals(3, only(blocks, Badges.class).tags().size());
		assertEquals(0x101, only(blocks, Badges.class).tags().getFirst().color());
		assertEquals(new Value("Rüstung", "143", 0x100), only(blocks, Values.class).values().getFirst());
		assertTrue(only(blocks, Aspect.class).shiftHint());
		List<Cost> costs = only(blocks, Costs.class).costs();
		assertEquals(3, costs.size());
		assertEquals(new Cost("Elder Herz", "15", "6", 0x100, "Ebene 97", 0x101), costs.get(2));
		assertEquals("918,038me", costs.get(1).required());
		assertEquals(3, only(blocks, Hints.class).lines().size());
		assertTrue(blocks.stream().noneMatch(TextBlock.class::isInstance));
	}

	@Test
	void equipment() {
		List<Line> lines = List.of(
				line(">", "[+30] ", "Lichtschildstampfer ", "[", "Sternengeschmiedet", "]"),
				line("Schuhe"), line("Platte"), line("Rüstung 437.2"), line(),
				line("Erfahrung ", "[", "█████████████████", "▒▒▒", "] ", "90%"),
				line("[", "Item Score", "] ", "141"), line(),
				line(">", "Statistik"), line(),
				line("+", "138.8% Amboss Geschwindigkeit"), line("+", "403.13% Bergbauertrag Chance"), line(),
				line("⭐ [Kaktusmeister Aspekt]", " (Shift für Info)"),
				line("  Deine Angriffe haben eine Chance von ", "3.04%"), line("  zu generieren."), line(),
				line(">㖬"), line(),
				line("[Linksklick] Ausrüstung auswählen"), line("minecraft:diamond_boots"));
		assertTrue(isGear(lines));
		List<Block> blocks = gear(lines);

		Header header = only(blocks, Header.class);
		assertEquals("Lichtschildstampfer", TooltipLayout.text(header.name()));
		assertEquals(List.of("+30", "Sternengeschmiedet"), header.tags().stream().map(Tag::text).toList());
		assertEquals(List.of("Schuhe", "Platte"), header.subtitle());
		assertEquals(2, only(blocks, Values.class).values().size());
		Progress progress = only(blocks, Progress.class);
		assertEquals(0.9f, progress.fraction(), 0.001f);
		assertEquals("Erfahrung", TooltipLayout.text(progress.label()));
		Stat stat = only(blocks, Stats.class).stats().getFirst();
		assertEquals("+138.8%", stat.value());
		assertEquals("Amboss Geschwindigkeit", stat.name());
		Aspect aspect = only(blocks, Aspect.class);
		assertEquals("Kaktusmeister Aspekt", TooltipLayout.text(aspect.title()));
		assertTrue(aspect.shiftHint());
		assertEquals(2, aspect.text().size());
		assertEquals(1, only(blocks, TextBlock.class).line().runs().size());
	}

	@Test
	void mouseButtonsBecomeIcons() {
		List<Inline> inlines = TooltipLayout.inlines(line("[", "Shift+Rechtsklick", "] ", "Bauplan anpinnen").runs());
		assertEquals(new Mouse(1, true), inlines.getFirst());
		assertEquals("Bauplan anpinnen", TooltipLayout.text(((Text) inlines.get(1)).runs()));
		assertEquals(new Mouse(0, false), TooltipLayout.inlines(line("[Linksklick]: Öffnen").runs()).getFirst());
		assertEquals(new Mouse(0, false), TooltipLayout.inlines(line("Linksklick: Nach Kit Suchen").runs()).getFirst());
		assertEquals(new Mouse(1, false), TooltipLayout.inlines(line("Rechtsklick", " ", "zum vorherigen Filter.").runs()).getFirst());
		assertEquals(3, TooltipLayout.inlines(line("Mit Shift+Linksklick öffnen").runs()).size());
		List<Inline> shiftClick = TooltipLayout.inlines(line("[", "Shift-Klick", "] ", "Alles entfernen").runs());
		assertEquals(new Mouse(0, true), shiftClick.getFirst());
		assertEquals("Alles entfernen", TooltipLayout.text(((Text) shiftClick.get(1)).runs()));
		assertEquals(1, TooltipLayout.inlines(line("Linksklicken").runs()).size());
		assertEquals(new Key("I"), TooltipLayout.inlines(line("(Hotkey: I)").runs()).getFirst());
	}

	@Test
	void genericCollapsesBlankLines() {
		List<Block> blocks = TooltipTemplate.Generic.INSTANCE.build(List.of(line("Titel"), line(), line(), line("A"), line(), line(), line("B"), line()));
		assertEquals(4, blocks.size());
		assertInstanceOf(Gap.class, blocks.get(2));
		assertFalse(isGear(List.of(line("Titel"), line("[Item Score] 5"))));
	}

	@Test
	void filterEntries() {
		List<Block> blocks = TooltipTemplate.Generic.INSTANCE.build(List.of(line("[", "Modifier Gruppe", "]"), line(),
				line("→ Alle"), line("• ", "⦁ [", "Attribute", "]"), line("• ", "⦁ [", "Schaden", "]"), line(),
				line("Rechtsklick", " ", "zum vorherigen Filter.")));
		assertEquals("Modifier Gruppe", ((TextBlock) blocks.getFirst()).line().plain());
		assertEquals(List.of(new Option("Alle", -1, true, false), new Option("Attribute", 0x102, false, true),
				new Option("Schaden", 0x102, false, true)), only(blocks, Options.class).options());

		blocks = TooltipTemplate.Generic.INSTANCE.build(List.of(line("Seltenheit"), line("• Alle"), line("→ [Legendär]")));
		assertEquals(new Option("Legendär", 0xFF8000, true, false), only(blocks, Options.class).options().get(1));
		blocks = TooltipTemplate.Generic.INSTANCE.build(List.of(line("Titel"), line("• Erstens"), line("• Zweitens")));
		assertTrue(blocks.stream().noneMatch(Options.class::isInstance));
	}

	@Test
	void dyedCosmetic() {
		List<Block> blocks = gear(List.of(line("Himmlischer Brustharnisch"), line("Color: #FFFFFF"),
				line("Brust"), line("Platte"), line("Rüstung 218.79"), line(), line("[Item Score] 116"), line("Statistik")));
		assertEquals(List.of("Brust", "Platte"), only(blocks, Header.class).subtitle());
		assertInstanceOf(TextBlock.class, blocks.getLast());
	}

	@Test
	void wrapJoinsLines() {
		List<Line> lines = List.of(line("Angriffe mit dem Schwert"), line("verursachen ", "8.46%"), line("mehr Schaden."));
		List<Line> wrapped = TooltipLayout.wrap(lines, 38, runs -> TooltipLayout.text(runs).length());
		assertEquals(List.of("Angriffe mit dem Schwert verursachen", "8.46% mehr Schaden."),
				wrapped.stream().map(Line::plain).toList());
		assertEquals(0x101, wrapped.get(1).runs().getFirst().color());
		assertEquals(3, TooltipLayout.wrap(lines, 1, runs -> TooltipLayout.text(runs).length() > 24 ? 2 : 0).size());
		assertTrue(TooltipLayout.wrap(List.of(), 10, List::size).isEmpty());
	}

	@Test
	void itemViewer() {
		List<Line> lines = List.of(line("Lichtschildstampfer"), line("minecraft:diamond_boots"), line(),
				line("Platte - Schuhe"), line("Rüstung 143"), line(), line("[", "ItemScore", "] ", "120"),
				line("[", "Titangeschmiedet", "] möglich"), line("Ebene 97"), line(),
				line("Aspekt: ", "Aspekt des Kaktusmeister"), line("(Shift für mehr Info)"), line(),
				line("⦁", " [", "Attribute", "]"), line(), line("Status:", " ", "[Gefunden]"), line(),
				line("Kosten:", "     3x Herstellbar"), line("15 / 6 Elder Herz", " (Ebene 97)"), line(),
				line("Bauplan-Shop:"), line("42,237 Coins"), line(), line("Zu Favoriten hinzufügen:"),
				line("Mit Rechtsklick zu Favoriten hinzufügen"), line("An Pinnwand anheften mit Hotkey: P"));
		assertTrue(isGear(lines));
		List<Block> blocks = gear(lines);
		Header header = only(blocks, Header.class);
		assertEquals(List.of("Schuhe", "Platte"), header.subtitle());
		assertEquals(List.of("Titangeschmiedet", "e97"), header.tags().stream().map(Tag::text).toList());
		assertEquals(List.of("Rüstung", "ItemScore", "Status", "Herstellbar"),
				only(blocks, Values.class).values().stream().map(Value::label).toList());
		assertTrue(only(blocks, Aspect.class).shiftHint());
		List<Costs> costs = blocks.stream().filter(Costs.class::isInstance).map(Costs.class::cast).toList();
		assertEquals(2, costs.size());
		assertEquals(new Cost("Coins", "", "42,237", 0x100, "", 0xFFFFFF), costs.get(1).costs().getFirst());
		assertEquals(2, only(blocks, Hints.class).lines().size());
		assertEquals(2, blocks.stream().filter(TextBlock.class::isInstance).count());
	}

	@Test
	void shopFilterIsNoGear() {
		assertFalse(isGear(List.of(line("[", "Bauplan", "]"), line("→ Alle"), line("• Waffe"))));
	}

	@Test
	void progressWithoutPercentCountsFilledCells() {
		assertEquals(0.5f, TooltipLayout.progress(line("■■■■■", "■■■■■")).fraction(), 0.001f);
	}

	@Test
	void icons() {
		assertTrue(TooltipIcons.floor(97).endsWith("/elder_guardian.png"));
		assertTrue(TooltipIcons.floor(54).endsWith("/small_slimes.png"));
		assertTrue(TooltipIcons.floor(100).endsWith("/warden.png"));
		assertNull(TooltipIcons.floor(101));
		assertEquals("ancient_debris", TooltipIcons.cost("Antiker Schutt"));
		assertTrue(TooltipIcons.stat("Amboss Geschwindigkeit").endsWith("_anvilspeed.png"));
		assertTrue(TooltipIcons.stat("Holzertrag Chance").endsWith("_lumberjackyieldchance.png"));
		assertNull(TooltipIcons.stat("Item Score"));
		assertEquals(TooltipIcons.OWN + 4, TooltipIcons.stat("Angriffsgeschwindigkeit"));
	}
}
