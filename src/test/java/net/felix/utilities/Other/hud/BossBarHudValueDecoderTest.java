package net.felix.utilities.Other.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

class BossBarHudValueDecoderTest {

    @Test
    void readsFactoryBarWithResearchCountdown() {
        var stats = BossBarHudValueDecoder.parseHudStats(
                List.of(), List.of("8,846DM", "11,287B", "8,628MB", "07:47"));
        assertEquals("8,846DM", stats.soulsDisplay);
        assertEquals("11,287B", stats.coinsDisplay);
        assertEquals("8,628MB", stats.cactusDisplay);
    }

    @Test
    void readsFloorBar() {
        var stats = BossBarHudValueDecoder.parseHudStats(
                List.of("1,5K", "2M", "12", "3B"), List.of());
        assertEquals("1,5K", stats.soulsDisplay);
        assertEquals("12", stats.floorDisplay);
        assertEquals("3B", stats.cactusDisplay);
    }

    @Test
    void readsFarmWorldBarDespiteCountdownsInFactoryFont() {
        var stats = BossBarHudValueDecoder.parseHudStats(
                List.of("11.535DS", "63.307B", "9", "12.163NJ"), List.of("31:56:30", "05:24:55"));
        assertEquals("11.535DS", stats.soulsDisplay);
        assertEquals("63.307B", stats.coinsDisplay);
        assertEquals("12.163NJ", stats.cactusDisplay);
    }

    @Test
    void barWithoutCoinsHasNoStats() {
        for (List<String> values : List.of(List.<String>of(), List.of("31:56:30"), List.of("320,149"),
                List.of("320,149", "07:47"))) {
            var stats = BossBarHudValueDecoder.parseHudStats(List.of(), values);
            assertNull(stats.souls);
            assertNull(stats.cactus);
            assertFalse(stats.hasCoins());
        }
    }

    @Test
    void countdownIsNoAmount() {
        assertFalse(BossBarHudValueDecoder.parseValue("07:47").isValid());
    }
}
