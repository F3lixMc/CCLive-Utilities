package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.util.NumberFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Mined blocks that fly from their place in the world into the resource bar. */
final class BlockFlightAnimation {

	private static final long FLIGHT_MS = 750L;
	/** Share of the flight in which the block pops out of its place. */
	private static final float POP = 0.22f;
	private static final int POP_HEIGHT = 8;
	/** How far outside the screen blocks start that are out of view. */
	private static final int EDGE_MARGIN = 24;
	private static final int MAX_FLIGHTS = 64;
	private static final int TRAIL = 6;
	private static final int ITEM_SIZE = 16;
	private static final int YIELD_COLOR = 0xFFE97F;

	static final class Flight {
		private final Vec3 world;
		private final ItemStack stack;
		private final long start;
		private final float bend;
		/** Start point on the screen, follows the view. */
		private Vector2f origin;

		private Flight(Vec3 world, ItemStack stack, long start, float bend) {
			this.world = world;
			this.stack = stack;
			this.start = start;
			this.bend = bend;
		}
	}

	private final List<Flight> flights = new ArrayList<>();

	/** @return the new flight, null if too many blocks are flying */
	Flight add(Vec3 world, ItemStack stack, long start) {
		if (flights.size() >= MAX_FLIGHTS) {
			return null;
		}
		Flight flight = new Flight(world, stack, start, (float) (Math.random() - 0.5) * 0.7f);
		flights.add(flight);
		return flight;
	}

	void clear() {
		flights.clear();
	}

	/** Reports arrived blocks. Runs every tick even if nothing is drawn, so the counter never gets stuck. */
	void update(long now, Consumer<Flight> onArrival) {
		for (Iterator<Flight> iterator = flights.iterator(); iterator.hasNext();) {
			Flight flight = iterator.next();
			if (now - flight.start >= FLIGHT_MS) {
				iterator.remove();
				onArrival.accept(flight);
			}
		}
	}

	/** @param ledger source of the yield labels, null to hide them */
	void render(GuiGraphicsExtractor context, Minecraft client, HudGeometry.Projector projector, Vector2f target, int color,
			YieldLedger<Flight> ledger, long now) {
		for (Flight flight : flights) {
			if (now < flight.start) {
				continue;
			}
			flight.origin = projector.projectToEdge(flight.world, EDGE_MARGIN);
			float progress = Math.min(1, (now - flight.start) / (float) FLIGHT_MS);
			Vector2f position = position(flight, target, progress);
			drawTrail(context, flight, target, color, progress);
			drawBlock(context, flight, position, progress);
			if (ledger != null) {
				drawYield(context, client, position, progress, ledger.amount(flight));
			}
		}
	}

	/** Position on a curved path that starts slowly and ends fast. */
	private static Vector2f position(Flight flight, Vector2f target, float progress) {
		float rise = (float) Math.sin(Math.min(1, progress / POP) * Math.PI / 2);
		float travel = Math.max(0, (progress - POP) / (1 - POP));
		float t = travel * travel;
		Vector2f start = new Vector2f(flight.origin).sub(0, rise * POP_HEIGHT);
		Vector2f path = new Vector2f(target).sub(start);
		Vector2f control = new Vector2f(start).lerp(target, 0.4f).add(-path.y * flight.bend, path.x * flight.bend);
		return new Vector2f(start).lerp(control, t).lerp(new Vector2f(control).lerp(target, t), t);
	}

	private static void drawTrail(GuiGraphicsExtractor context, Flight flight, Vector2f target, int color, float progress) {
		for (int i = TRAIL; i > 0; i--) {
			float earlier = progress - i * 0.025f;
			if (earlier > POP) {
				Vector2f position = position(flight, target, earlier);
				float strength = 1 - i / (TRAIL + 1f);
				HudGeometry.rectangle(context, position.x, position.y, 6 * strength, 6 * strength, earlier * 9,
						HudGeometry.alpha(color, 0.5f * strength));
			}
		}
	}

	private static void drawBlock(GuiGraphicsExtractor context, Flight flight, Vector2f position, float progress) {
		float scale = progress < POP
				? 0.6f + 0.8f * (float) Math.sin(progress / POP * Math.PI / 2)
				: 1.4f - 0.8f * (progress - POP) / (1 - POP);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(position.x, position.y);
		pose.rotate((float) Math.sin(progress * Math.PI * 2) * 0.5f);
		pose.scale(scale, scale);
		context.fakeItem(flight.stack, -ITEM_SIZE / 2, -ITEM_SIZE / 2);
		pose.popMatrix();
	}

	private static void drawYield(GuiGraphicsExtractor context, Minecraft client, Vector2f position,
			float progress, long amount) {
		// Fades out shortly before the arrival so it does not cover the counter.
		float alpha = Math.min(1, (1 - progress) * 5);
		if (amount <= 0 || alpha < 0.05f) {
			return;
		}
		String label = "+" + NumberFormatting.formatNumberWithSeparator(amount);
		Matrix3x2fStack pose = context.pose();
		pose.pushMatrix();
		pose.translate(position.x - client.font.width(label) / 2f, position.y + 9);
		context.text(client.font, label, 0, 0, HudGeometry.alpha(YIELD_COLOR, alpha), true);
		pose.popMatrix();
	}
}
