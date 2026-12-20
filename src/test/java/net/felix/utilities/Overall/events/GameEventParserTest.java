package net.felix.utilities.Overall.events;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import net.felix.utilities.Overall.events.GameEvent.Active;
import net.felix.utilities.Overall.events.GameEvent.Type;
import net.felix.utilities.Overall.events.GameEvent.Upcoming;
import net.felix.utilities.Overall.events.GameEvent.World;
import net.felix.utilities.Overall.events.GameEventParser.MenuEntry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameEventParserTest {

	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

	private static long at(int hour, int minute) {
		return LocalDateTime.of(2026, 12, 20, hour, minute).atZone(ZONE).toInstant().toEpochMilli();
	}

	@Test
	void parsesGermanStartBroadcastWithChatPrefix() {
		Active a = GameEventParser.parseStart(
				"[00:00] Aincraft Tier 2 Event! Münzen von Monstern um 50% erhöht (bis 01:00)", at(0, 0), ZONE).orElseThrow();
		assertEquals(Type.COIN, a.type());
		assertEquals(2, a.tier());
		assertEquals(50, a.value());
		assertEquals(at(1, 0), a.endsAt());
	}

	@Test
	void parsesEveryRealStartMessage() {
		assertEquals(Type.PORTAL, start("Aincraft Tier 2 Event! Monster geben 2 Bonus-Kill(s) auf das Portal (bis 17:00)").type());
		assertEquals(Type.XP, start("Aincraft Tier 1 Event! XP-Rate von Monstern um 20% erhöht (bis 15:00)").type());
		assertEquals(Type.MATERIAL, start("Aincraft Tier 1 Event! Monster geben 1 zusätzliche(s) Material(ien) (bis 15:00)").type());
		assertEquals(Type.FARM_XP, start("Farmzone Tier 2 Event! Holzfäller- und Bergbau-XP um 50% erhöht (bis 17:00)").type());
		assertEquals(Type.FERTILE_SOIL, start("Farmzone Tier 1 Event! Dein Ertragsmultiplikator ist um 15% erhöht (bis 16:00)").type());
		assertEquals(Type.MULTI_COLLECTION, start("Farmzone Tier 1 Event! Abgebaute Blöcke geben +1 Collection (bis 15:00)").type());
		assertEquals(Type.LUCK, start("Aincraft Tier 1 Event! Bad luck protection reduced by 50 kills (until 02:00)").type());
		assertEquals(Type.FERTILE_SOIL, start("Farmzone Tier 2 Event! Your yield multiplier is increased by 40% (until 01:00)").type());
		assertEquals(Type.GOLD_DIGGER, start("Farmzone Tier 3 Event! Abgebaute Blöcke geben 5 Münzen (mal Biom-Multiplikator) (bis 15:00)").type());
		assertEquals(Type.FARM_COMBO, start("Farmzone Tier 1 Event! Abgebaute Blöcke geben +2 Kombopunkte (bis 15:00)").type());
		assertEquals(Type.COMBO, start("Aincraft Tier 1 Event! Monster geben 3 Kombo-Truhen-Punkte (bis 15:00)").type());
	}

	@Test
	void lateStartMessageKeepsTheSameEndHour() {
		Active a = GameEventParser.parseStart(
				"Aincraft Tier 1 Event! XP-Rate von Monstern um 20% erhöht (bis 15:00)", at(14, 2), ZONE).orElseThrow();
		assertEquals(at(15, 0), a.endsAt());
	}

	@Test
	void parsesVotesWithWorldAndStackSuffix() {
		GameEventParser.Voted v = GameEventParser.parseVoted(
				"[23:30] [Legend] Münz-Event (T2) wurde gewählt und startet mit der nächsten Event-Phase in Aincrad! [x5]").orElseThrow();
		assertEquals(Type.COIN, v.type());
		assertEquals(2, v.tier());
		assertEquals(Type.MULTI_COLLECTION, GameEventParser.parseVoted(
				"[Legend] Mehrfachcollection (T3) wurde gewählt und startet mit der nächsten Event-Phase in Farmzone!").orElseThrow().type());
		assertEquals(Type.FARM_XP, GameEventParser.parseVoted(
				"[Legend] XP (T1) wurde gewählt und startet mit der nächsten Event-Phase in Farmzone!").orElseThrow().type());
		assertFalse(GameEventParser.parseVoted(
				"[Legend] Mister_Matthi hat 5 Stimme(n) für Portal-Event (T2, Aincrad) abgegeben. 5/5 Stimmen erreicht.").isPresent());
	}

	@Test
	void sidebarLineEndsAtNextFullHourAndSplitsSharedLabelByWorld() {
		Active coin = GameEventParser.parseSidebar("+50% Coin (Tier 2)", World.FARMZONE, at(14, 20), ZONE).orElseThrow();
		assertEquals(Type.COIN, coin.type());
		assertEquals(at(15, 0), coin.endsAt());
		assertEquals(Type.FARM_XP, GameEventParser.parseSidebar("+50% XP (Tier 2)", World.FARMZONE, at(14, 20), ZONE).orElseThrow().type());
		assertEquals(Type.XP, GameEventParser.parseSidebar("+20% XP (Tier 1)", World.AINCRAFT, at(14, 20), ZONE).orElseThrow().type());
		Active luck = GameEventParser.parseSidebar("-50 Badluck (Tier 1)", World.AINCRAFT, at(14, 20), ZONE).orElseThrow();
		assertEquals(50, luck.value());
	}

	@Test
	void parsesVoteMenuQueueEntries() {
		MenuEntry e = GameEventParser.parseQueueEntry("1. Münz-Event (T2) - ca. 14:00 Uhr", at(13, 10), ZONE).orElseThrow();
		assertEquals(Type.COIN, e.type());
		assertEquals(at(14, 0), e.startsAt());
		MenuEntry en = GameEventParser.parseQueueEntry("2. Coin Event (T3) - approx. 3:00 PM", at(13, 10), ZONE).orElseThrow();
		assertEquals(at(15, 0), en.startsAt());
	}

	@Test
	void scheduleQueuesVotesHourByHourAndConsumesThemOnStart() {
		GameEventSchedule s = new GameEventSchedule();
		s.onVoted(Type.PORTAL, 2, at(23, 21));
		s.onVoted(Type.COIN, 2, at(23, 30));
		List<Upcoming> up = s.upcoming(World.AINCRAFT, at(23, 40), ZONE);
		assertEquals(2, up.size());
		assertEquals(at(23, 0) + 3_600_000L, up.get(0).startsAt());
		assertEquals(at(23, 0) + 7_200_000L, up.get(1).startsAt());

		long midnight = at(23, 0) + 3_600_000L;
		s.onStarted(new Active(Type.PORTAL, 2, 2, midnight + 3_600_000L));
		assertEquals(Type.PORTAL, s.current(World.AINCRAFT, midnight).type());
		assertEquals(List.of(Type.COIN), s.upcoming(World.AINCRAFT, midnight, ZONE).stream().map(Upcoming::type).toList());
		assertNull(s.current(World.AINCRAFT, midnight + 3_600_000L));
	}

	@Test
	void sidebarNeverOverridesAKnownEventAndMenuReplacesQueue() {
		GameEventSchedule s = new GameEventSchedule();
		s.onStarted(new Active(Type.FARM_XP, 2, 50, at(15, 0)));
		s.onSeen(new Active(Type.FERTILE_SOIL, 1, 15, at(15, 0)), at(14, 30));
		assertEquals(Type.FARM_XP, s.current(World.FARMZONE, at(14, 30)).type());

		s.onVoted(Type.XP, 1, at(14, 0));
		s.onMenuQueue(List.of(new MenuEntry(Type.COIN, 3, at(16, 0))), at(14, 30));
		List<Upcoming> up = s.upcoming(World.AINCRAFT, at(14, 30), ZONE);
		assertEquals(1, up.size());
		assertTrue(up.get(0).exact());
		assertEquals(at(16, 0), up.get(0).startsAt());
	}

	@Test
	void travelMenuItemGivesWorldTypeAndExactEnd() {
		long now = at(18, 58);
		Active farm = GameEventParser.parseMenuItem("[Farmzone]", List.of(
				"Transport zur Farmzone", "", "Aktuelles Event (01:54):", "+100% XP (Tier 3)", "", "[Linksklick] Farmzone"), now)
				.orElseThrow();
		assertEquals(Type.FARM_XP, farm.type());
		assertEquals(3, farm.tier());
		assertEquals(now + 114_000L, farm.endsAt());

		Active ain = GameEventParser.parseMenuItem("[Aincraft]", List.of(
				"Transport nach Aincraft", "", "Aktuelles Event (1:01:54):", "-50 Badluck (Tier 1)"), now).orElseThrow();
		assertEquals(Type.LUCK, ain.type());
		assertEquals(now + 3_714_000L, ain.endsAt());

		assertFalse(GameEventParser.parseMenuItem("[Aincraft]", List.of("Aktuelles Event (01:54):", "+40% Fruchtiger Boden (Tier 2)"), now).isPresent());
		assertFalse(GameEventParser.parseMenuItem("[Bauplan]", List.of("Aktuelles Event (01:54):", "+50% Coin (Tier 2)"), now).isPresent());
	}

	private static Active start(String text) {
		return GameEventParser.parseStart(text, at(14, 0), ZONE).orElseThrow();
	}
}
