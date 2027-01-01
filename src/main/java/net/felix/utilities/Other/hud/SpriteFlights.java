package net.felix.utilities.Other.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Animated sprites that drop in the world, bounce and then fly into the HUD. */
public final class SpriteFlights {

	/** What flies and where to. A new kind is one more implementation. */
	public interface Item {

		/** Color of the glow and the trail. */
		int color();

		/** Color the sprite is multiplied with. */
		int tint();

		Sprite sprite();

		/** Target on the screen. */
		Vector2f target(GuiGraphicsExtractor context);

		/** More striking, with rays around it. */
		default boolean precious() {
			return false;
		}

		/** Text below the sprite, null if there is none. */
		default String label() {
			return null;
		}

		default void arrived(long now) {
		}
	}

	/** Row of square frames in a texture, all rows have the same number of frames. */
	public record Sprite(Identifier texture, int cell, int frames, int rows, int row, int frameMs) {

		void draw(GuiGraphicsExtractor context, Vector2f place, float size, float age, int color) {
			Matrix3x2fStack pose = context.pose();
			pose.pushMatrix();
			pose.translate(place.x, place.y);
			pose.scale(size / cell, size / cell);
			context.blit(RenderPipelines.GUI_TEXTURED, texture, -cell / 2, -cell / 2, (int) (age / frameMs) % frames * cell, row * cell,
					cell, cell, frames * cell, rows * cell, color);
			pose.popMatrix();
		}
	}

	private record Flight(Vec3 from, Vec3 velocity, long start, float bend, int seed, Item item) {
	}

	private record Arrival(Vector2f place, int color, long time) {
	}

	/** Lies on the ground until then. */
	private static final float DROP_MS = 420;
	private static final float FLIGHT_MS = 620;
	private static final float ARRIVAL_MS = 260;
	private static final int EDGE_MARGIN = 24;
	private static final int TRAIL = 9;
	private static final float TRAIL_STEP = 0.02f;
	private static final float SIZE_IN_HUD = 10;
	private static final float PRECIOUS_SIZE = 1.2f;

	private final int maxFlights;
	private final List<Flight> flights = new ArrayList<>();
	private final List<Arrival> arrivals = new ArrayList<>();

	public SpriteFlights(int maxFlights) {
		this.maxFlights = maxFlights;
	}

	public void clear() {
		flights.clear();
		arrivals.clear();
	}

	public void add(Vec3 place, Item item, long start) {
		if (flights.size() < maxFlights) {
			Vec3 velocity = new Vec3(Math.random() * 2 - 1, 2 + Math.random(), Math.random() * 2 - 1);
			flights.add(new Flight(place.add(0, 0.4, 0), velocity, start, (float) (Math.random() - 0.5) * 0.5f,
					(int) (Math.random() * 400), item));
		}
	}

	/** Also has to run without a HUD, so that nothing piles up. */
	public void expire(long now) {
		flights.removeIf(flight -> now - flight.start > DROP_MS + FLIGHT_MS + ARRIVAL_MS);
		arrivals.removeIf(arrival -> now - arrival.time > ARRIVAL_MS);
	}

	public void render(GuiGraphicsExtractor context, HudGeometry.Projector projector, long now) {
		HudMesh mesh = new HudMesh();
		// The sprites lie on top of all glows.
		List<Runnable> sprites = new ArrayList<>();
		for (int i = flights.size() - 1; i >= 0; i--) {
			Flight flight = flights.get(i);
			float age = now - flight.start;
			if (age >= DROP_MS + FLIGHT_MS) {
				flights.remove(i);
				flight.item.arrived(now);
				arrivals.add(new Arrival(flight.item.target(context), flight.item.color(), now));
			} else if (age >= 0) {
				sprites.add(draw(context, mesh, flight, projector, age));
			}
		}
		for (Arrival arrival : arrivals) {
			drawArrival(mesh, arrival, (now - arrival.time) / ARRIVAL_MS);
		}
		mesh.submit(context);
		sprites.forEach(Runnable::run);
	}

	/** Draws the glow. @return draws the sprite */
	private static Runnable draw(GuiGraphicsExtractor context, HudMesh mesh, Flight flight, HudGeometry.Projector projector, float age) {
		Item item = flight.item;
		Vec3 world = onGround(flight, Math.min(age, DROP_MS));
		Vector2f origin = projector.projectToEdge(world, EDGE_MARGIN);
		Vector2f target = item.target(context);
		float travel = Math.max(0, (age - DROP_MS) / FLIGHT_MS);
		Vector2f place = position(flight, origin, target, travel);
		float near = Mth.clamp(projector.pixelsPerBlock(world) * 0.34f, 5, 16);
		float size = Mth.lerp(travel, near, SIZE_IN_HUD) * Math.min(1, 0.3f + age / 120) * (item.precious() ? PRECIOUS_SIZE : 1);
		int color = item.color();
		Vector2f last = place;
		for (int i = 1; i <= TRAIL && travel > 0; i++) {
			float share = 1 - i / (TRAIL + 1f);
			Vector2f next = position(flight, origin, target, Math.max(0, travel - i * TRAIL_STEP));
			mesh.glowLine(last, next, size * 0.35f * share, size * 0.3f * share, HudGeometry.alpha(color, 0.5f * share),
					HudGeometry.alpha(color, 0.5f * share * share));
			last = next;
		}
		mesh.glow(place, size * 0.95f, HudGeometry.alpha(color, 0.35f));
		if (item.precious()) {
			mesh.rays(place, 6, size * (1.1f + 0.15f * (float) Math.sin(age / 90)), size * 0.16f, age / 900,
					HudGeometry.alpha(color, 0.45f), HudGeometry.alpha(color, 0));
		}
		return () -> {
			item.sprite().draw(context, place, size, age + flight.seed, HudGeometry.alpha(item.tint(), 1));
			float alpha = Math.min(1, (1 - travel) * 4);
			if (item.label() != null && alpha > 0.05f) {
				HudGeometry.text(context, item.label(), place.x, place.y + size / 2 + 5, 0.7f, HudGeometry.alpha(color, alpha));
			}
		};
	}

	private static void drawArrival(HudMesh mesh, Arrival arrival, float t) {
		float grow = HudGeometry.easeOut(t);
		int color = HudGeometry.alpha(arrival.color, Math.max(0, 0.6f * (1 - t)));
		mesh.glow(arrival.place, 5 + 9 * grow, color);
		mesh.rays(arrival.place, 7, 4 + 11 * grow, 1.5f, t, color, HudGeometry.alpha(arrival.color, 0));
	}

	/** Falls to the ground and bounces once. */
	private static Vec3 onGround(Flight flight, float age) {
		Vec3 place = WorldBrush.fall(flight.from, flight.velocity, age);
		double ground = flight.from.y - 0.25;
		double depth = ground - place.y;
		return depth <= 0 ? place : new Vec3(place.x, ground + Math.max(0, Math.sin(Math.min(Math.PI, depth * 3)) * 0.18), place.z);
	}

	/** Starts slowly and ends fast. */
	private static Vector2f position(Flight flight, Vector2f origin, Vector2f target, float travel) {
		return HudGeometry.curve(origin, target, flight.bend, travel * travel);
	}
}
