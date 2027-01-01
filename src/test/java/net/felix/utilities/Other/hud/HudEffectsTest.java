package net.felix.utilities.Other.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HudEffectsTest {

	@Test
	void findsCoinsInTheHud() {
		Map<Character, String> glyphs = new HashMap<>();
		for (char c = '㚐'; c <= '㚞'; c++) {
			glyphs.put(c, "0");
		}
		glyphs.put('㙰', "A");
		glyphs.put('㙴', "E");
		glyphs.put('㚁', "B");
		glyphs.put('㙫', "F");
		String souls = "㔉㔆㙫㓾㙫㓾㔄㔘㔆㔂㚑㓾㚐㓾㚞㓾㚘㓾㚓㓾㚐㓾㙰㓾㙴㓾㔆㔂㔘㔚㔘㔖";
		String coins = "㔙㔔㔆㚗㓾㚞㓾㚙㓾㚐㓾㚒㓾㚁㓾㔆㔙㔔㔙㔘㔕";
		int[] range = CoinHud.secondNumber(souls + coins + "㔕㔀㚔㓾㔀㔕㔆㔁", glyphs);
		assertEquals("㚗㓾㚞㓾㚙㓾㚐㓾㚒㓾㚁", (souls + coins).substring(range[0], range[1]));
		assertNull(CoinHud.secondNumber(souls, glyphs));
	}

	@Test
	void damageNumbersAndColors() {
		assertEquals(123, DamageNumbers.parse("123"));
		assertEquals(-1, DamageNumbers.parse("Händler"));
		assertEquals(0xE8352C, HealthBar.color(0));
		assertEquals(0x4CC83F, HealthBar.color(1));
		assertEquals("680", DamageNumbers.format(680, true));
		assertEquals("16746761", DamageNumbers.format(16746761, false));
		assertTrue(DamageNumbers.format(16746761, true).length() < 8, DamageNumbers.format(16746761, true));
		assertEquals(0x804020, HudGeometry.mix(0, 0xFF8040, 0.5f));
	}

	@Test
	void effectStrengthScalesTheNumberOfPieces() {
		assertEquals(1, WorldBrush.scaled(0, 0f));
		assertEquals(1, WorldBrush.scaled(12, 0f));
		assertEquals(3, WorldBrush.scaled(12, 0.25f));
		assertEquals(24, WorldBrush.scaled(12, 2f));
	}

	@Test
	void effectsEndByTimeOrByHand() {
		WorldEffect effect = new WorldEffect(1000, 500, 0, 0) {
			@Override
			protected void draw(WorldBrush brush, float age, float strength) {
				throw new AssertionError("not drawn in this test");
			}
		};
		assertFalse(effect.over(1499));
		assertTrue(effect.over(1500));
		effect.end();
		assertTrue(effect.over(1000));
	}
}
