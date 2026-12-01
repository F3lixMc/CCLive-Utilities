package net.felix.utilities.Aincraft.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.utilities.Other.hud.HealthBar;
import net.felix.utilities.Other.hud.HudGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

/** Health bars above the mobs, instead of their names. */
final class MobBars {

	/** Content of a mob name: {@code Baby Hase [3] |||||19|||||}. */
	record Label(String name, int stack, long health) {
		private static final Pattern TEXT = Pattern.compile("(.+?)\\s+(?:\\[(\\d{1,8})] )?\\|+([\\d.,]{1,18})\\|+|"
				+ "(.+?)\\s+(?:\\[(\\d{1,8})] )?\\|*([\\d.,]{1,18})\\|+");
		private static final Pattern CODES = Pattern.compile("§.");

		/** Null if the text is not the name of a mob. */
		static Label parse(String text) {
			Matcher matcher = TEXT.matcher(CODES.matcher(text).replaceAll("").strip());
			if (!matcher.matches()) {
				return null;
			}
			int group = matcher.group(1) != null ? 1 : 4;
			String digits = matcher.group(group + 2).replaceAll("[.,]", "");
			if (digits.isEmpty()) {
				return null;
			}
			String stack = matcher.group(group + 1);
			return new Label(matcher.group(group).strip(), stack == null ? 1 : Integer.parseInt(stack), Long.parseLong(digits));
		}

		boolean rare() {
			return name.equals("Seltener Mob");
		}

		boolean superStack() {
			return name.equals("Super-Stack-Mob");
		}
	}

	private static final class Bar {
		private Component source;
		private Label label;
		private final HealthBar health = new HealthBar();
		private boolean inSight = true;
	}

	private static final double MAX_DISTANCE = 64;
	private static final double TEXT_DISTANCE = 40;
	private static final int MAX_BARS = 100;
	/** Keeps far bars readable. */
	private static final float MIN_SCALE = 0.4f;
	private static final float MAX_SCALE = 1.4f;
	private static final int SIGHT_INTERVAL = 4;
	private static final float BLOCKS_WIDE = 1.15f;
	private static final int RARE_COLOR = 0xFFC83D;
	private static final int SUPER_STACK_COLOR = 0x4FE3FF;

	private final Map<Integer, Bar> bars = new HashMap<>();
	private int ticks;

	void clear() {
		bars.clear();
	}

	boolean has(Entity mob) {
		return bars.containsKey(mob.getId());
	}

	/** Reads names and health of the mobs. */
	void tick(Minecraft client, Iterable<LivingEntity> mobs, long now) {
		ticks++;
		Map<Integer, Bar> seen = new HashMap<>();
		for (LivingEntity mob : mobs) {
			Component name = mob.getCustomName();
			if (name == null) {
				continue;
			}
			Bar bar = bars.computeIfAbsent(mob.getId(), id -> new Bar());
			if (bar.source != name) {
				bar.source = name;
				bar.label = Label.parse(name.getString());
			}
			if (bar.label == null) {
				continue;
			}
			seen.put(mob.getId(), bar);
			bar.health.update(Mth.clamp(mob.getHealth() / mob.getMaxHealth(), 0, 1), now);
			if ((ticks + mob.getId()) % SIGHT_INTERVAL == 0 && mob.distanceTo(client.player) <= MAX_DISTANCE) {
				bar.inSight = client.player.hasLineOfSight(mob);
			}
		}
		bars.clear();
		bars.putAll(seen);
	}

	void render(GuiGraphicsExtractor context, Minecraft client, HudGeometry.Projector projector, float strength, long now) {
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 eye = client.player.getEyePosition(partial);
		List<LivingEntity> shown = new ArrayList<>();
		for (Map.Entry<Integer, Bar> entry : bars.entrySet()) {
			if (entry.getValue().inSight && client.level.getEntity(entry.getKey()) instanceof LivingEntity mob
					&& !mob.isDeadOrDying() && !mob.isInvisible() && mob.distanceToSqr(eye) < MAX_DISTANCE * MAX_DISTANCE) {
				shown.add(mob);
			}
		}
		shown.sort(Comparator.comparingDouble(mob -> mob.distanceToSqr(eye)));
		// The nearest bar is drawn last, on top of the others.
		for (int i = Math.min(shown.size(), Math.max(8, Math.round(MAX_BARS * strength))) - 1; i >= 0; i--) {
			LivingEntity mob = shown.get(i);
			Vec3 place = mob.getPosition(partial).add(0, mob.getBbHeight() + 0.35, 0);
			Vector2f point = projector.project(place);
			if (point != null) {
				draw(context, bars.get(mob.getId()), point, projector.pixelsPerBlock(place) * BLOCKS_WIDE / HealthBar.WIDTH,
						place.distanceToSqr(eye) < TEXT_DISTANCE * TEXT_DISTANCE, now);
			}
		}
	}

	private static void draw(GuiGraphicsExtractor context, Bar bar, Vector2f point, float scale, boolean withText, long now) {
		Label label = bar.label;
		int accent = label.rare() ? RARE_COLOR : label.superStack() ? SUPER_STACK_COLOR : 0;
		float size = Mth.clamp(scale, MIN_SCALE, MAX_SCALE);
		bar.health.draw(context, point, size, accent, now);
		if (withText) {
			if (label.stack() > 1) {
				HudGeometry.text(context, "x" + label.stack(), point.x, point.y - 19 * size, 1.1f * size,
						HudGeometry.alpha(stackColor(label.stack()), 1));
			}
			HudGeometry.text(context, label.name(), point.x, point.y - 9 * size, 0.8f * size,
					HudGeometry.alpha(accent != 0 ? accent : 0xFFFFFF, 1));
			HudGeometry.text(context, Long.toString(label.health()), point.x, point.y + 0.3f * size, 0.65f * size, 0xFFFFFFFF);
		}
	}

	/** From aqua over gold to pink, the larger the stack the more striking. */
	static int stackColor(int stack) {
		return stack >= 25 ? 0xFF5FC0 : stack >= 10 ? 0xFF9A2E : stack >= 5 ? 0xFFD83D : 0x55FFFF;
	}
}
