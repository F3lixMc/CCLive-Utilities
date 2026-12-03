package net.felix.utilities.Overall.smithingaura;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SmithingAuraTest {

	@Test
	void readsStateFromLore() {
		assertEquals(ItemSmithingState.FROST, ItemSmithingState.fromLines(List.of("Schwert", "§b[Frostgeschmiedet]")));
		assertEquals(ItemSmithingState.DEMON, ItemSmithingState.fromLines(List.of("Zustand: [Dämonengeschmiedet] ⭐")));
		assertEquals(ItemSmithingState.STAR, ItemSmithingState.fromLines(List.of("[Sterngeschmiedet]")));
		assertEquals(ItemSmithingState.STAR, ItemSmithingState.fromLines(List.of("[Sternengeschmiedet]")));
	}

	@Test
	void ignoresOtherTagsAndLists() {
		assertNull(ItemSmithingState.fromLines(List.of("[Bauplan]", "Frostgeschmiedet")));
		assertNull(ItemSmithingState.fromLines(List.of("[Frostgeschmiedet]", "[Lavageschmiedet]")));
		assertNull(ItemSmithingState.fromLines(List.of()));
	}

	/** Wrong winding would be culled, and effects beyond the reach would leave the bounds of the GUI element. */
	@Test
	void trianglesAreCounterclockwiseAndInReach() {
		for (ItemSmithingState state : ItemSmithingState.values()) {
			int[] count = {0};
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> {
				count[0]++;
				assertTrue((x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1) <= 0.001f);
				for (float value : new float[] {x1, y1, x2, y2, x3, y3}) {
					// 14 is the reach used for the bounds in SmithingAura.
					assertTrue(Math.abs(value) <= 14, state + " reaches " + value);
				}
			};
			for (int i = 0; i < 400; i++) {
				AuraPainter painter = new AuraPainter(sink, state, 0x3366FF, true, i * 0.037f, i % 50, 0, 0);
				painter.slotPlate();
				painter.auraBack(1);
				painter.auraFront(1);
			}
			assertTrue(count[0] > 0);
		}
	}

	/** Dragon, lava and titan keep only the plain slot plate: no claws, crust spikes or rivet plates. */
	@Test
	void dragonLavaTitanSlotHasNoSpikyDecorations() {
		for (ItemSmithingState state : new ItemSmithingState[] {ItemSmithingState.DRAGON, ItemSmithingState.LAVA,
				ItemSmithingState.TITAN}) {
			int[] count = {0};
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> count[0]++;
			new AuraPainter(sink, state, 0x3366FF, false, 1.3f, 5, 0, 0).slotPlate();
			// Two triangles for the plate plus two for each of the four edges.
			assertEquals(10, count[0], state + " still has extra slot decoration");
		}
	}

	@Test
	void zeroIntensityDrawsNothing() {
		for (ItemSmithingState state : ItemSmithingState.values()) {
			int[] count = {0};
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> count[0]++;
			for (int i = 0; i < 60; i++) {
				AuraPainter painter = new AuraPainter(sink, state, 0x3366FF, true, i * 0.037f, i % 50, 0, 0, 0, 0);
				painter.slotPlate();
				painter.auraBack(1);
				painter.auraShimmer(1);
				painter.auraFront(1);
			}
			assertEquals(0, count[0], state + " still draws at 0 %");
		}
	}

	@Test
	void thirtyPercentIsClearlySubtlerButVisible() {
		for (ItemSmithingState state : ItemSmithingState.values()) {
			int full = maxAlpha(state, 1);
			int low = maxAlpha(state, 0.3f);
			assertTrue(full > 0, state + " draws nothing at full intensity");
			assertTrue(low > 0, state + " draws nothing at 30 %");
			assertTrue(low <= Math.round(full * 0.45f), state + " is not subtler at 30 %: " + low + " vs " + full);
		}
	}

	@Test
	void clipKeepsFullyInsideTriangleUnchanged() {
		float[] xs = new float[7];
		float[] ys = new float[7];
		int[] colors = new int[7];
		int count = AuraPainter.clipTriangle(xs, ys, colors, 9,
				0, 0, 0xFFFF0000, 5, 0, 0xFF00FF00, 0, 5, 0xFF0000FF);
		assertEquals(3, count);
		assertVertex(xs, ys, colors, 0, 0, 0, 0xFFFF0000);
		assertVertex(xs, ys, colors, 1, 5, 0, 0xFF00FF00);
		assertVertex(xs, ys, colors, 2, 0, 5, 0xFF0000FF);
	}

	@Test
	void clipDropsTriangleOutsideTheSlot() {
		float[] xs = new float[7];
		float[] ys = new float[7];
		int[] colors = new int[7];
		int count = AuraPainter.clipTriangle(xs, ys, colors, 9,
				20, 20, 0xFFFF0000, 25, 20, 0xFF00FF00, 20, 25, 0xFF0000FF);
		assertEquals(0, count);
	}

	@Test
	void clipCutsHalfOutsideTriangleAndInterpolatesColors() {
		float[] xs = new float[7];
		float[] ys = new float[7];
		int[] colors = new int[7];
		// Base 20, height 8, cut at x = 9. Expected area 80 - 9.6.
		int count = AuraPainter.clipTriangle(xs, ys, colors, 9,
				-5, 0, 0xFFFF0000, 15, 0, 0xFF00FF00, 0, 8, 0xFF0000FF);
		assertEquals(4, count);
		assertEquals(70.4, area(xs, ys, count), 0.001);
		// 70 % from the red corner towards the green corner.
		assertVertex(xs, ys, colors, findVertex(xs, ys, count, 9, 0), 9, 0, 0xFF4DB300);
		// 40 % from the green corner towards the blue corner.
		assertVertex(xs, ys, colors, findVertex(xs, ys, count, 9, 3.2f), 9, 3.2f, 0xFF009966);
	}

	private static double area(float[] xs, float[] ys, int count) {
		double sum = 0;
		for (int i = 0; i < count; i++) {
			int next = (i + 1) % count;
			sum += xs[i] * ys[next] - ys[i] * xs[next];
		}
		return Math.abs(sum) / 2;
	}

	private static int findVertex(float[] xs, float[] ys, int count, float x, float y) {
		for (int i = 0; i < count; i++) {
			if (Math.abs(xs[i] - x) < 0.001f && Math.abs(ys[i] - y) < 0.001f) {
				return i;
			}
		}
		throw new AssertionError("no vertex at " + x + ", " + y);
	}

	private static void assertVertex(float[] xs, float[] ys, int[] colors, int index, float x, float y, int color) {
		assertEquals(x, xs[index], 0.001f);
		assertEquals(y, ys[index], 0.001f);
		assertEquals(color, colors[index]);
	}

	/** The shimmer (sparkles and Titan's sheen) must not spill out of the 18x18 slot. */
	@Test
	void shimmerStaysInsideSlot() {
		for (ItemSmithingState state : ItemSmithingState.values()) {
			AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> {
				for (float value : new float[] {x1, y1, x2, y2, x3, y3}) {
					assertTrue(Math.abs(value) <= 9.001f, state + " shimmer reaches " + value);
				}
			};
			for (int i = 0; i < 300; i++) {
				new AuraPainter(sink, state, 0x3366FF, true, i * 0.037f, i % 50, 0, 0).auraShimmer(1);
			}
		}
	}

	private static int maxAlpha(ItemSmithingState state, float intensity) {
		int[] max = {0};
		AuraPainter.Sink sink = (x1, y1, c1, x2, y2, c2, x3, y3, c3) -> {
			max[0] = Math.max(max[0], Math.max(c1 >>> 24, Math.max(c2 >>> 24, c3 >>> 24)));
		};
		for (int i = 0; i < 80; i++) {
			AuraPainter painter = new AuraPainter(sink, state, 0x3366FF, true, i * 0.037f, i % 50, 0, 0,
					intensity, intensity);
			painter.slotPlate();
			painter.auraBack(1);
			painter.auraShimmer(1);
			painter.auraFront(1);
		}
		return max[0];
	}
}
