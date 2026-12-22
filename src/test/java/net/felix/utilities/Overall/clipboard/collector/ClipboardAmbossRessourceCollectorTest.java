package net.felix.utilities.Overall.clipboard.collector;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class ClipboardAmbossRessourceCollectorTest {

    @Test
    void readsAmountWithColon() {
        assertEquals(OptionalLong.of(1278688), ClipboardAmbossRessourceCollector.parseResourceAmount("Anzahl: 1278688"));
        assertEquals(OptionalLong.of(1278688), ClipboardAmbossRessourceCollector.parseResourceAmount("§6Anzahl:§r §f1.278.688"));
    }

    @Test
    void readsAmountWithoutColon() {
        assertEquals(OptionalLong.of(10000), ClipboardAmbossRessourceCollector.parseResourceAmount("Anzahl 10000"));
        assertEquals(OptionalLong.of(1000), ClipboardAmbossRessourceCollector.parseResourceAmount("Anzahl 1,000"));
    }

    @Test
    void ignoresOtherLines() {
        assertEquals(OptionalLong.empty(), ClipboardAmbossRessourceCollector.parseResourceAmount(""));
        assertEquals(OptionalLong.empty(), ClipboardAmbossRessourceCollector.parseResourceAmount("[Linksklick] Für Details klicken"));
    }
}
