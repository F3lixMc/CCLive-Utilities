package net.felix.utilities.Aincraft.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.felix.utilities.Other.hud.CoinHud;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.SpriteFlights;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

/** Coins and materials that drop from a mob and fly to the place where the server shows them. */
final class MobLoot {

	/** Material of an action bar text ({@code 4x Hasenfuß [22757]}). */
	record Material(String name, int count, int color) implements SpriteFlights.Item {
		private static final Pattern TEXT = Pattern.compile("(?:\\+(\\d{1,6})|(\\d{1,6})x)\\s*([^\\[]+?)\\s*\\[[\\d.,]+]");
		/** Glyphs of the server font. */
		private static final Pattern GLYPHS = Pattern.compile("[\\u3400-\\u4DBF]");

		/** Null if the text is something else. */
		static Material parse(Component text) {
			Matcher matcher = TEXT.matcher(
					GLYPHS.matcher(ChatFormatting.stripFormatting(text.getString())).replaceAll("").strip());
			if (!matcher.matches()) {
				return null;
			}
			String name = matcher.group(3);
			int color = text.toFlatList().stream()
					.filter(part -> part.getString().contains(name) && part.getStyle().getColor() != null)
					.mapToInt(part -> part.getStyle().getColor().getValue()).findFirst().orElse(WHITE);
			return new Material(name, Integer.parseInt(matcher.group(1) != null ? matcher.group(1) : matcher.group(2)), color);
		}

		@Override
		public int tint() {
			return color;
		}

		@Override
		public SpriteFlights.Sprite sprite() {
			return CRYSTAL_SPRITE;
		}

		@Override
		public Vector2f target(GuiGraphicsExtractor context) {
			return new Vector2f(context.guiWidth() / 2f, context.guiHeight() - ACTION_BAR_FROM_BOTTOM);
		}

		@Override
		public boolean precious() {
			return color != WHITE;
		}

		/** The text of the most common material would only cover the view. */
		@Override
		public String label() {
			return precious() ? "+" + count + " " + name : null;
		}
	}

	private record Coin(CoinHud hud) implements SpriteFlights.Item {

		@Override
		public int color() {
			return CoinHud.COLOR;
		}

		@Override
		public int tint() {
			return WHITE;
		}

		@Override
		public SpriteFlights.Sprite sprite() {
			return COIN_SPRITE;
		}

		@Override
		public Vector2f target(GuiGraphicsExtractor context) {
			return hud.target(context);
		}

		@Override
		public void arrived(long now) {
			hud.hit(now);
		}
	}

	/** Place of a death, it is not known yet whether the player killed. */
	private record Death(Vec3 place, long time) {
	}

	private static final int WHITE = 0xFFFFFF;
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("cclive-utilities", "textures/gui/loot.png");
	private static final SpriteFlights.Sprite COIN_SPRITE = new SpriteFlights.Sprite(TEXTURE, 32, 8, 2, 0, 45);
	private static final SpriteFlights.Sprite CRYSTAL_SPRITE = new SpriteFlights.Sprite(TEXTURE, 32, 8, 2, 1, 60);
	private static final int ACTION_BAR_FROM_BOTTOM = 66;
	private static final int MAX_FLIGHTS = 70;
	private static final int MAX_MATERIALS = 8;
	/** The HUD rounds, so the real amount is unknown. */
	private static final int COINS_PER_KILL = 2;
	private static final long COIN_GAP_MS = 40;
	private static final long PATIENCE_MS = 400;

	private final CoinHud hud = new CoinHud();
	private final SpriteFlights flights = new SpriteFlights(MAX_FLIGHTS);
	private final List<Death> deaths = new ArrayList<>();
	private final List<Material> materials = new ArrayList<>();

	CoinHud hud() {
		return hud;
	}

	void clear() {
		hud.clear();
		flights.clear();
		deaths.clear();
		materials.clear();
	}

	void died(Vec3 place, long now) {
		deaths.add(new Death(place, now));
	}

	void onActionBar(Component text) {
		Material material = materials.size() < MAX_MATERIALS ? Material.parse(text) : null;
		if (material != null) {
			materials.add(material);
		}
	}

	/**
	 * Coins need an own kill, materials are only sent to the player who killed.
	 *
	 * @param player place for materials without a visible death
	 * @param ownKill whether the player killed around a time
	 */
	void tick(Vec3 player, LongPredicate ownKill, boolean coins, long now) {
		for (int i = 0; i < materials.size(); i++) {
			flights.add(deaths.isEmpty() ? player : deaths.get(deaths.size() - 1 - i % deaths.size()).place, materials.get(i), now);
		}
		materials.clear();
		deaths.removeIf(death -> {
			boolean own = ownKill.test(death.time);
			if (own && coins) {
				dropCoins(death.place, now);
			}
			return own || now - death.time > PATIENCE_MS;
		});
		flights.expire(now);
	}

	private void dropCoins(Vec3 place, long now) {
		for (int i = 0; i < COINS_PER_KILL && hud.known(); i++) {
			flights.add(place, new Coin(hud), now + i * COIN_GAP_MS);
		}
	}

	void render(GuiGraphicsExtractor context, HudGeometry.Projector projector, long now) {
		hud.render(context, now);
		flights.render(context, projector, now);
	}
}
