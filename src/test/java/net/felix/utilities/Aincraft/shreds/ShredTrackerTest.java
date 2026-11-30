package net.felix.utilities.Aincraft.shreds;

import java.util.List;
import net.felix.utilities.Overall.itemviewer.data.BlueprintShopData;
import net.felix.utilities.Overall.itemviewer.data.CostItem;
import net.felix.utilities.Overall.itemviewer.data.ItemData;
import net.felix.utilities.Overall.itemviewer.data.LocationData;
import net.felix.utilities.Overall.itemviewer.data.PriceData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ShredTrackerTest {

	@Test
	void readsBlueprintDrops() {
		assertEquals(new ShredTracker.Drop("Drachenzahn", 1),
				ShredTracker.drop("[Legend] Du erhältst Drachenzahn - [Bauplan]"));
		assertEquals(new ShredTracker.Drop("Drachenzahn", 1),
				ShredTracker.drop("§a+ 1x Drachenzahn §f- §3[Bauplan]"));
		assertEquals(new ShredTracker.Drop("Drachenzahn", 3), ShredTracker.drop("+ 3x Drachenzahn - [Bauplan]"));
	}

	@Test
	void ignoresOtherMessages() {
		assertNull(ShredTracker.drop("[Legend] Du erhältst 186 Pergamentfetzen."));
		assertNull(ShredTracker.drop("Spieler >> [Legend] Du erhältst Drachenzahn - [Bauplan]"));
		assertNull(ShredTracker.drop("+ 0x Drachenzahn - [Bauplan]"));
	}

	@Test
	void returnsAThirdOfTheShopPrice() {
		assertEquals(74, ShredTracker.dismantleValue("222"));
		assertEquals(411, ShredTracker.dismantleValue("1.233"));
		assertEquals(0, ShredTracker.dismantleValue("5k"));
		assertEquals(0, ShredTracker.dismantleValue(null));
	}

	@Test
	void sameNameUsesTheCurrentFloor() {
		List<ItemData> items = List.of(item("Einfacher Lederhelm", "171", "Ebene 56"),
				item("Einfacher Lederhelm", "108", "Ebene 38"));
		assertEquals(36, ShredTracker.shredsFor(items, "Einfacher Lederhelm", 38));
		assertEquals(57, ShredTracker.shredsFor(items, "Einfacher Lederhelm", 56));
		assertEquals(57, ShredTracker.shredsFor(items, "Einfacher Lederhelm", 1));
		assertEquals(0, ShredTracker.shredsFor(items, "Unbekannt", 38));
	}

	@Test
	void readsReceivedShreds() {
		assertEquals(6019, ShredTracker.received("[Legend] Du erhältst 6,019 Pergamentfetzen."));
		assertEquals(673, ShredTracker.received("§7[§622:11§7] §r[Legend] Du erhältst 673 Pergamentfetzen."));
		assertEquals(0, ShredTracker.received("Spieler >> [Legend] Du erhältst 673 Pergamentfetzen."));
		assertEquals(0, ShredTracker.received("[Legend] Du erhältst Drachenzahn - [Bauplan]"));
	}

	@Test
	void floorAndRate() {
		assertEquals(38, ShredTracker.floorNumber("floor_38_2"));
		assertEquals(-1, ShredTracker.floorNumber("overworld"));
		assertEquals(50.0, ShredTracker.perMinute(100, 120_000L), 1e-9);
		assertEquals(0.0, ShredTracker.perMinute(100, 0L));
	}

	private static ItemData item(String name, String price, String floor) {
		ItemData item = new ItemData();
		item.name = name;
		LocationData location = new LocationData();
		location.floor = floor;
		item.foundAt = List.of(location);
		item.blueprint_shop = new BlueprintShopData();
		item.blueprint_shop.price = new PriceData();
		item.blueprint_shop.price.paper_shreds = new CostItem();
		item.blueprint_shop.price.paper_shreds.amount = price;
		return item;
	}
}
