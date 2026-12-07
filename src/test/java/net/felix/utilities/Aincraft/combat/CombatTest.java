package net.felix.utilities.Aincraft.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class CombatTest {

	private final KillLedger ledger = new KillLedger();
	private long now = 100_000;
	private long total;

	private void start(long total) {
		this.total = total;
		ledger.counter(total, now);
	}

	/** One moment of the game. */
	private void moment(int kills, int rare, int victims, boolean sacrifice, int gain) {
		now += 1000;
		if (kills > 0) {
			ledger.killed(kills, false, now);
		}
		if (rare > 0) {
			ledger.killed(rare, true, now);
		}
		if (sacrifice) {
			ledger.sacrificed(victims, now);
		}
		total += gain;
		ledger.counter(total, now + 50);
		ledger.update(now + KillLedger.SETTLE_MS);
		ledger.update(now + 500);
	}

	private void kills(int count, int gainPerKill) {
		for (int i = 0; i < count; i++) {
			moment(1, 0, 0, false, gainPerKill);
		}
	}

	@Test
	void parsesTexts() {
		assertEquals(12986, KillLedger.parseCounter("㏡ 12986 / 150"));
		assertEquals(12986, KillLedger.parseCounter("㏡ 12.986 / 1,500"));
		assertEquals(-1, KillLedger.parseCounter("10. Unknown Player - 300 Kills"));
		assertEquals(2, KillLedger.parseBonus("↪ +2 Bonuskills (Tier 2)"));
		assertEquals(3, KillLedger.parseBonus("Bonus Kills +3"));
		assertEquals(0, KillLedger.parseBonus("➥ +3 Materialien (Tier 3)"));
		assertEquals(0, KillLedger.parseBonus("↪ +20% XP (Tier 1)"));
		assertEquals(0, KillLedger.parseBonus("Kills: 269"));
	}

	@Test
	void parsesMobNames() {
		assertEquals(new MobBars.Label("Baby Hase", 1, 19), MobBars.Label.parse("Baby Hase |||||19|||||"));
		assertEquals(new MobBars.Label("Baby Hase", 3, 14), MobBars.Label.parse("Baby Hase [3] |||||14|||||"));
		MobBars.Label rare = MobBars.Label.parse("§b§lSeltener Mob |||||194|||||");
		assertTrue(rare.rare());
		assertEquals(194, rare.health());
		MobBars.Label stack = MobBars.Label.parse("§b§lSuper-Stack-Mob [50] |||||19|||||");
		assertTrue(stack.superStack());
		assertEquals(50, stack.stack());
		assertNull(MobBars.Label.parse("Händler"));
		assertNull(MobBars.Label.parse("113926"));
	}

	@Test
	void counterIsVisibleFromTheStart() {
		assertTrue(ledger.counting());
		assertEquals(0, ledger.kills());
	}

	@Test
	void parsesMaterials() {
		Component text = Component.literal("4x").append(" ").append(Component.literal("Hasenfuß").withColor(0x1EFF00))
				.append(Component.literal(" [22757]").withColor(0x1EFF00));
		assertEquals(new MobLoot.Material("Hasenfuß", 4, 0x1EFF00), MobLoot.Material.parse(text));
		assertNull(MobLoot.Material.parse(Component.literal("§c149/149 ❤ §f| §e85/85 ❁ §f| §6100/100 ✺")));
	}

	@Test
	void recordedSacrifices() {
		start(12940);
		moment(1, 0, 44, true, 45);
		assertTrue(ledger.counting());
		assertEquals(0, ledger.kills());
		kills(29, 1);
		assertEquals(29, ledger.kills());
		moment(1, 0, 48, true, 49);
		assertEquals(0, ledger.kills());
	}

	@Test
	void recordedSacrificesWithMultiHitAndRareMobs() {
		start(14472);
		kills(1, 6);
		moment(1, 0, 30, true, 36);
		assertEquals(0, ledger.kills());
		moment(0, 1, 0, false, 67);
		assertEquals(0, ledger.kills());
		moment(5, 1, 46, true, 131);
		assertEquals(0, ledger.kills());
		kills(2, 6);
		moment(3, 0, 32, true, 50);
		assertEquals(0, ledger.kills());
		moment(4, 0, 0, false, 24);
		assertEquals(24, ledger.kills());
	}

	@Test
	void surplusCountsForTheNextSacrifice() {
		start(0);
		moment(1, 0, 10, true, 11);
		kills(29, 1);
		moment(1, 0, 0, true, 4);
		assertEquals(3, ledger.kills());
	}

	@Test
	void bonusEventDoesNotCount() {
		start(0);
		moment(1, 0, 10, true, 11);
		ledger.bonus(2);
		kills(4, 8);
		assertEquals(24, ledger.kills());
	}

	@Test
	void sacrificeWithoutDeathsIsRecognized() {
		start(29);
		moment(1, 0, 0, true, 1);
		assertTrue(ledger.counting());
		assertEquals(0, ledger.kills());
	}

	@Test
	void sacrificeOfAnotherPlayerDoesNotReset() {
		start(100);
		kills(2, 1);
		moment(0, 0, 20, true, 0);
		assertEquals(2, ledger.kills());
	}

	@Test
	void hidesAfterSeveralMissedSacrifices() {
		start(100);
		moment(1, 0, 1, true, 2);
		assertTrue(ledger.counting());
		kills(120, 1);
		assertFalse(ledger.counting());
		moment(1, 0, 5, true, 6);
		assertTrue(ledger.counting());
	}

	@Test
	void multiKills() {
		ledger.killed(2, false, now);
		ledger.killed(1, false, now + 100);
		assertEquals(3, ledger.multiKill());
		ledger.killed(1, false, now + 101 + KillLedger.MULTI_KILL_GAP_MS);
		assertEquals(1, ledger.multiKill());
	}

	@Test
	void ignoresKillsOfOtherPlayersInMultiKills() {
		start(100);
		kills(1, 1);
		ledger.killed(4, false, now + 5000);
		assertEquals(0, ledger.multiKill());
	}

	/** Like the server: from pole to pole, 6 circles with 11 points. */
	private static List<Vec3> sphere(Vec3 center, double radius) {
		List<Vec3> points = new ArrayList<>();
		for (int circle = 0; circle <= 5; circle++) {
			double polar = Math.PI * circle / 5;
			for (int i = 0; i <= 10; i++) {
				double angle = Math.PI * 2 * i / 10;
				points.add(center.add(Math.sin(polar) * Math.cos(angle) * radius, Math.cos(polar) * radius,
						Math.sin(polar) * Math.sin(angle) * radius));
			}
		}
		return points;
	}

	@Test
	void growingFlameSpheresAreOneBlast() {
		FlameSpheres spheres = new FlameSpheres();
		Vec3 center = new Vec3(-2.18, 66.38, -4.36);
		List<FlameSpheres.Blast> blasts = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			now += 50;
			sphere(center, 1 + 0.75 * i).forEach(point -> spheres.add(point, now));
			blasts.addAll(spheres.finish(now));
		}
		assertEquals(1, blasts.size());
		assertEquals(3.25, blasts.getFirst().radius(), 0.01);
		assertTrue(blasts.getFirst().center().distanceTo(center) < 0.01);
	}

	/** Recorded at a super stack: the particles of both explosions are mixed up. */
	@Test
	void everyExplosionOfAStackIsItsOwnBlast() {
		FlameSpheres spheres = new FlameSpheres();
		Vec3 center = new Vec3(-2.49, 66.93, -7.35);
		List<FlameSpheres.Blast> blasts = new ArrayList<>();
		for (int tick = 0; tick < 6; tick++) {
			now += 50;
			List<Vec3> points = new ArrayList<>();
			if (tick < 4) {
				points.addAll(sphere(center, 1 + 0.75 * tick));
			}
			if (tick >= 2) {
				points.addAll(sphere(center.add(0, -0.03, 0), 1 + 0.75 * (tick - 2)));
			}
			Collections.shuffle(points, new Random(tick));
			points.forEach(point -> spheres.add(point, now));
			blasts.addAll(spheres.finish(now));
		}
		assertEquals(2, blasts.size());
		blasts.forEach(blast -> assertEquals(3.25, blast.radius(), 0.02));
	}

	@Test
	void cascadeBecomesOneLinePerJump() {
		List<Vec3> corners = List.of(new Vec3(-7.6, 66.82, -1.48), new Vec3(-4.8, 66.88, 0.74),
				new Vec3(-5.74, 66.88, -2.42), new Vec3(-11.5, 66.88, -1.5), new Vec3(-9.8, 66.88, -2.3));
		List<Vec3> points = new ArrayList<>();
		for (int i = 1; i < corners.size(); i++) {
			Vec3 from = corners.get(i - 1);
			int steps = (int) (from.distanceTo(corners.get(i)) * 10) + 1;
			for (int s = 0; s <= steps; s++) {
				points.add(from.lerp(corners.get(i), s / (double) steps));
			}
		}
		List<Vec3[]> lines = ChainPath.lines(points);
		assertEquals(corners.size() - 1, lines.size());
		for (int i = 0; i < lines.size(); i++) {
			assertTrue(lines.get(i)[1].distanceTo(corners.get(i + 1)) < 0.15, "line " + i);
		}
	}

	@Test
	void looks() {
		assertEquals(0, CombatDisplay.tier(3));
		assertEquals(1, CombatDisplay.tier(8));
		assertEquals(4, CombatDisplay.tier(500));
	}

	/** The compiler does not check the targets of a mixin, a missing one crashes the game at the start. */
	@Test
	void packetMethodsExist() throws ClassNotFoundException {
		Class<?> listener = Class.forName("net.minecraft.client.multiplayer.ClientPacketListener", false,
				getClass().getClassLoader());
		for (String method : List.of("handleAddEntity", "handleExplosion", "handleParticleEvent", "handleEntityEvent",
				"handleSetEntityData", "handleDamageEvent")) {
			assertTrue(Arrays.stream(listener.getDeclaredMethods())
					.anyMatch(m -> m.getName().equals(method) && m.getParameterCount() == 1), method);
		}
		assertTrue(Arrays.stream(Class.forName("net.minecraft.client.particle.ParticleEngine", false, getClass().getClassLoader())
				.getDeclaredMethods()).anyMatch(m -> m.getName().equals("add") && m.getParameterCount() == 1), "add");
		Class<?> living = Class.forName("net.minecraft.world.entity.LivingEntity", false, getClass().getClassLoader());
		for (String method : List.of("isPickable", "isPushable")) {
			assertTrue(Arrays.stream(living.getDeclaredMethods()).anyMatch(m -> m.getName().equals(method)), method);
		}
	}
}
