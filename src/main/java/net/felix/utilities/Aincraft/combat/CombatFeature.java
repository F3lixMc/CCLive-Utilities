package net.felix.utilities.Aincraft.combat;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.DragOverlay.keybind.ModHotkeyGate;
import net.felix.utilities.Farmworld.farmzone.FarmzoneScoreboard;
import net.felix.utilities.Other.glyphs.ZeichenUtility;
import net.felix.utilities.Other.hud.DamageNumbers;
import net.felix.utilities.Other.hud.EffectSounds;
import net.felix.utilities.Other.hud.HudGeometry;
import net.felix.utilities.Other.hud.WorldEffect;
import net.felix.utilities.Other.keybinding.KeyCategories;
import net.felix.utilities.Overall.moblexicon.OpferungMkDamageData;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Recognizes what happens in a fight on a floor and passes it on to the parts that show it. Everything runs on the client
 * thread. The packet methods return true if the mod shows something else instead and the game must not handle the packet.
 */
public final class CombatFeature {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/combat");
	private static final byte EVENT_DEATH = 3;
	private static final byte EVENT_POOF = 60;
	private static final int DATA_NAME = 2;
	private static final int DATA_HEALTH = 9;
	private static final int DATA_DISPLAY_TEXT = 23;
	private static final int MAX_EFFECTS = 90;
	private static final int MIN_WOUNDED = 3;
	private static final int BONUS_INTERVAL = 20;
	private static final long HIT_PRIORITY_MS = 120;

	private static final KillLedger LEDGER = new KillLedger();
	private static final WorldEffect.Stage STAGE = new WorldEffect.Stage(MAX_EFFECTS);
	private static final EffectSounds SOUNDS =
			new EffectSounds(() -> config().combatSoundsEnabled ? config().combatVolume / 100.0 : 0);
	private static final List<AspectEffects.Aspect> ASPECTS = AspectEffects.create(CombatFeature::show, SOUNDS);
	private static final MobBars BARS = new MobBars();
	private static final DamageNumbers NUMBERS = new DamageNumbers();
	private static final MobLoot LOOT = new MobLoot();
	/** Mobs with a damage event in this tick. */
	private static final Set<Integer> HURT = new HashSet<>();
	/** How many other mobs lost this much health in this tick. */
	private static final Map<Long, Integer> WOUNDED = new HashMap<>();
	private static final Set<Integer> SACRIFICED = new HashSet<>();
	private static final Set<String> FAILED = new HashSet<>();
	private static CombatDisplay.HitKind hitKind = CombatDisplay.HitKind.NORMAL;
	private static long hitAt;
	private static int ticks;
	private static ClientLevel level;
	private static boolean onFloor;
	private static boolean wasEnabled = true;
	private static int victimsThisTick;
	private static KeyMapping effectsKey;

	private CombatFeature() {
	}

	/** Registers the optional toggle key; must run before the game options exist. */
	public static void initialize() {
		if (effectsKey != null) {
			return;
		}
		effectsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.cclive-utilities.combat-effects",
				InputConstants.Type.KEYBOARD,
				InputConstants.UNKNOWN.getValue(),
				KeyCategories.of("cclive-utilities", "overall")));
	}

	public static boolean onSpawn(ClientboundAddEntityPacket packet) {
		return anyAspect(aspect -> aspect.onSpawn(packet, now()));
	}

	public static boolean onExplosion(ClientboundExplodePacket packet) {
		return anyAspect(aspect -> aspect.onExplosion(packet, now()));
	}

	public static boolean onParticles(ClientboundLevelParticlesPacket packet) {
		return anyAspect(aspect -> aspect.onParticles(packet, now()));
	}

	private static boolean anyAspect(Predicate<AspectEffects.Aspect> action) {
		for (AspectEffects.Aspect aspect : ASPECTS) {
			if (handle(aspect.getClass().getSimpleName(), () -> aspect.enabled() && action.test(aspect))) {
				return true;
			}
		}
		return false;
	}

	public static boolean onEntityEvent(ClientboundEntityEventPacket packet) {
		return handle("entity event", () -> {
			Entity entity = packet.getEntity(level);
			if (!isMob(entity)) {
				return false;
			}
			LivingEntity mob = (LivingEntity) entity;
			if (packet.getEventId() == EVENT_DEATH) {
				NUMBERS.hit(mob, config().combatDamageNumbersMerged, now());
				killed(mob, 1);
			}
			// The soul of a sacrificed mob leaves higher up.
			return packet.getEventId() == EVENT_POOF && SACRIFICED.remove(entity.getId());
		});
	}

	public static void onDamage(ClientboundDamageEventPacket packet) {
		run("damage", () -> {
			Entity entity = level.getEntity(packet.entityId());
			if (isMob(entity)) {
				HURT.add(entity.getId());
				NUMBERS.hit((LivingEntity) entity, config().combatDamageNumbersMerged, now());
			}
		});
	}

	public static void onEntityData(ClientboundSetEntityDataPacket packet) {
		run("entity data", () -> {
			Entity entity = level.getEntity(packet.id());
			for (SynchedEntityData.DataValue<?> item : packet.packedItems()) {
				if (entity instanceof Display.TextDisplay) {
					if (item.id() == DATA_DISPLAY_TEXT && item.value() instanceof Component text) {
						countKills(text.getString());
					}
				} else if (entity instanceof ArmorStand stand) {
					standNamed(stand, item);
				} else if (isMob(entity)) {
					mobChanged((LivingEntity) entity, item);
				}
			}
		});
	}

	public static void onActionBar(Component text) {
		run("action bar", () -> {
			if (config().combatMaterialsEnabled) {
				LOOT.onActionBar(text);
			}
		});
	}

	/**
	 * Title of a boss bar, called in every frame.
	 *
	 * @param index number of the bar from the top, starts at 1
	 */
	public static void onBossBar(String title, int index) {
		run("boss bar", () -> LOOT.hud().alignTo(title, index, ZeichenUtility.getAincraftHudBackground(),
				ZeichenUtility::getAincraftFontFirstLine, Minecraft.getInstance().font));
	}

	/** Whether the mod shows the name of this entity in another way. */
	public static boolean replacesName(Entity entity) {
		if (!onFloor || !config().combatEffectsEnabled || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return false;
		}
		if (entity instanceof ArmorStand) {
			return config().combatDamageNumbersEnabled && entity.hasCustomName()
					&& DamageNumbers.parse(entity.getCustomName().getString()) >= 0;
		}
		return config().combatMobBarsEnabled && BARS.has(entity);
	}

	/** Particles that are neither drawn nor used by the mod. Those of the aspects never get this far. */
	public static boolean hidesParticles() {
		return onFloor && config().combatEffectsEnabled && config().combatHideParticles
				&& CCLiveUtilitiesConfig.isModRuntimeEnabled();
	}

	private static void standNamed(ArmorStand stand, SynchedEntityData.DataValue<?> item) {
		Component name = nameOf(item);
		long damage = name == null ? -1 : DamageNumbers.parse(name.getString());
		if (damage >= 0) {
			boolean crit = DamageNumbers.isCrit(name);
			if (config().combatDamageNumbersEnabled) {
				NUMBERS.add(damage, crit, stand.position());
			}
			markHit(crit ? CombatDisplay.HitKind.CRIT : CombatDisplay.HitKind.NORMAL);
		}
	}

	private static Component nameOf(SynchedEntityData.DataValue<?> item) {
		return item.id() == DATA_NAME && item.value() instanceof Optional<?> name
				&& name.orElse(null) instanceof Component text ? text : null;
	}

	/** A weaker mark does not replace a stronger one of the same moment. */
	private static void markHit(CombatDisplay.HitKind kind) {
		if (kind.compareTo(hitKind) >= 0 || now() - hitAt > HIT_PRIORITY_MS) {
			hitKind = kind;
			hitAt = now();
		}
	}

	private static MobBars.Label label(LivingEntity mob) {
		return mob.hasCustomName() ? MobBars.Label.parse(mob.getCustomName().getString()) : null;
	}

	private static void killed(LivingEntity mob, int mobs) {
		MobBars.Label label = label(mob);
		LEDGER.killed(mobs, label != null && label.rare(), now());
		LOOT.died(mob.position(), now());
		markHit(CombatDisplay.HitKind.KILL);
	}

	private static void countKills(String text) {
		long total = KillLedger.parseCounter(text);
		if (total >= 0) {
			LEDGER.counter(total, now());
		}
	}

	/** Called before the change is applied to the mob. */
	private static void mobChanged(LivingEntity mob, SynchedEntityData.DataValue<?> item) {
		// A normal death sends its event first, which already sets the health to 0.
		if (mob.isDeadOrDying()) {
			return;
		}
		Component name = nameOf(item);
		if (name != null) {
			renamed(mob, label(mob), MobBars.Label.parse(name.getString()));
		}
		if (item.id() == DATA_HEALTH && item.value() instanceof Float health && health <= 0) {
			sacrificed(mob);
		}
	}

	private static void renamed(LivingEntity mob, MobBars.Label before, MobBars.Label after) {
		if (before == null || after == null) {
			return;
		}
		// A smaller stack means that some of its mobs died.
		if (before.stack() > after.stack()) {
			killed(mob, before.stack() - after.stack());
		} else if (after.health() > 0 && !HURT.contains(mob.getId())
				&& OpferungMkDamageData.isDamage(before.health() - after.health())) {
			WOUNDED.merge(before.health() - after.health(), 1, Integer::sum);
		}
	}

	private static void sacrificed(LivingEntity mob) {
		MobBars.Label label = label(mob);
		victimsThisTick += label == null ? 1 : label.stack();
		LOOT.died(mob.position(), now());
		if (config().combatSacrificeEnabled) {
			SACRIFICED.add(mob.getId());
			if (config().combatSacrificeMobs) {
				SacrificeVictims.add(level, mob);
			}
			show(new CombatEffects.SoulTrail(mob.position(), now()));
		}
	}

	public static void onClientTick(Minecraft client) {
		handleEffectsKey(client);
		if (client.level != level) {
			level = client.level;
			onFloor = level != null && level.dimension().identifier().getPath().startsWith("floor_");
			reset();
		}
		boolean enabled = config().combatEffectsEnabled;
		if (!enabled) {
			if (wasEnabled) {
				wasEnabled = false;
				reset();
			}
			return;
		}
		wasEnabled = true;
		for (AspectEffects.Aspect aspect : ASPECTS) {
			run(aspect.getClass().getSimpleName(), () -> aspect.tick(now()));
		}
		run("sacrifice", () -> finishSacrifice(client));
		run("victims", () -> SacrificeVictims.tick(level,
				place -> show(new CombatEffects.SoulBurst(place.add(0, 0.4, 0), now()))));
		run("effects", () -> STAGE.expire(now()));
		run("mobs", () -> {
			List<LivingEntity> mobs = mobs();
			BARS.tick(client, mobs, now());
			NUMBERS.tick(mobs, config().combatDamageNumbersMerged, now());
		});
		run("loot", () -> LOOT.tick(client.player.position(), LEDGER::gainedAround, config().combatCoinsEnabled, now()));
		run("kills", () -> {
			readBonus(client);
			LEDGER.update(now());
		});
	}

	private static void handleEffectsKey(Minecraft client) {
		if (effectsKey == null) {
			return;
		}
		if (!CCLiveUtilitiesConfig.isModRuntimeEnabled() || ModHotkeyGate.blocks()) {
			ModHotkeyGate.discard(effectsKey);
		} else if (effectsKey.consumeClick()) {
			CCLiveUtilitiesConfig config = config();
			config.combatEffectsEnabled = !config.combatEffectsEnabled;
			CCLiveUtilitiesConfig.HANDLER.save();
			if (!config.combatEffectsEnabled) {
				wasEnabled = false;
				reset();
			}
			client.gui.hud.setOverlayMessage(Component.literal(
					"Kampf-Animationen: " + (config.combatEffectsEnabled ? "an" : "aus")), false);
		}
	}

	/** A sacrifice that does not kill hurts many mobs equally, without a number and without a damage event. */
	private static void finishSacrifice(Minecraft client) {
		boolean wounded = WOUNDED.values().stream().anyMatch(mobs -> mobs >= MIN_WOUNDED);
		WOUNDED.clear();
		HURT.clear();
		if (victimsThisTick == 0 && !wounded) {
			return;
		}
		LEDGER.sacrificed(victimsThisTick, now());
		float volume = victimsThisTick > 0 ? 1 : 0.5f;
		victimsThisTick = 0;
		if (config().combatSacrificeEnabled) {
			show(new CombatEffects.SoulWave(client.player.position(), now()));
			SOUNDS.play(SoundEvents.SOUL_ESCAPE.value(), 0.8f, volume);
			SOUNDS.play(SoundEvents.BEACON_POWER_SELECT, 1.6f, 0.4f * volume);
			SOUNDS.play(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.6f, 0.7f * volume);
		}
	}

	private static void readBonus(Minecraft client) {
		if (++ticks % BONUS_INTERVAL == 0) {
			LEDGER.bonus(FarmzoneScoreboard.readCleanSidebarLines(client).stream()
					.mapToInt(KillLedger::parseBonus).max().orElse(0));
		}
	}

	private static List<LivingEntity> mobs() {
		List<LivingEntity> mobs = new ArrayList<>();
		for (Entity entity : level.entitiesForRendering()) {
			if (isMob(entity) && !SacrificeVictims.isCopy(entity)) {
				mobs.add((LivingEntity) entity);
			}
		}
		return mobs;
	}

	public static void onHudRender(GuiGraphicsExtractor context, Minecraft client) {
		run("HUD", () -> {
			HudGeometry.Projector projector = new HudGeometry.Projector(client);
			if (config().combatMobBarsEnabled) {
				run("bars", () -> BARS.render(context, client, projector, strength(), now()));
			}
			STAGE.mesh(projector, strength(), now()).submit(context);
			if (config().combatDamageNumbersEnabled) {
				run("numbers", () -> NUMBERS.render(context, projector, config().combatDamageNumbersShort, strength(), now()));
			}
			run("loot HUD", () -> LOOT.render(context, projector, now()));
			run("crosshair", () -> renderCrosshair(context));
		});
	}

	private static void renderCrosshair(GuiGraphicsExtractor context) {
		if (config().combatHitMarkerEnabled) {
			CombatDisplay.hitMarker(context, hitKind, now() - hitAt);
		}
		if (config().combatSacrificeCounterEnabled && LEDGER.counting()) {
			CombatDisplay.counter(context, LEDGER.kills(), now());
		}
		if (config().combatMultiKillEnabled) {
			CombatDisplay.multiKill(context, LEDGER.multiKill(), LEDGER.sinceMultiKill(now()));
		}
	}

	private static void reset() {
		ASPECTS.forEach(AspectEffects.Aspect::clear);
		LEDGER.reset();
		STAGE.clear();
		BARS.clear();
		NUMBERS.clear();
		LOOT.clear();
		WOUNDED.clear();
		HURT.clear();
		SACRIFICED.clear();
		SacrificeVictims.clear(level);
		hitAt = 0;
		victimsThisTick = 0;
	}

	private static boolean isMob(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof Player) && !(entity instanceof ArmorStand);
	}

	private static void show(WorldEffect effect) {
		STAGE.add(effect, strength());
	}

	private static float strength() {
		return config().combatEffectStrength / 100f;
	}

	private static long now() {
		return System.currentTimeMillis();
	}

	private static CCLiveUtilitiesConfig config() {
		return CCLiveUtilitiesConfig.HANDLER.instance();
	}

	private static void run(String part, Runnable action) {
		handle(part, () -> {
			action.run();
			return false;
		});
	}

	/** An error in one part must disturb neither the game nor the other parts. */
	private static boolean handle(String part, BooleanSupplier action) {
		Minecraft client = Minecraft.getInstance();
		// The network thread hands the packet over to the client thread, which calls again.
		if (!client.isSameThread() || !onFloor || client.level != level || client.player == null
				|| !config().combatEffectsEnabled || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return false;
		}
		try {
			return action.getAsBoolean();
		} catch (RuntimeException e) {
			if (FAILED.add(part)) {
				LOGGER.error("Combat part \"{}\" failed", part, e);
			}
			return false;
		}
	}
}
