package net.felix.utilities.Farmworld.farmzone.hud;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.felix.CCLiveUtilitiesConfig;
import net.felix.utilities.Farmworld.collections.tracker.CollectionTracker;
import net.felix.utilities.Farmworld.farmzone.FarmzoneScoreboard;
import net.felix.utilities.Other.hud.BlockBounds;
import net.felix.utilities.Other.hud.HudGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Farm zone HUD: connects the mined blocks and the action bar with the resource bar, the flying blocks and the
 * effect of the modules. Everything runs on the client thread.
 */
public final class FarmzoneHud {

	private static final Logger LOGGER = LoggerFactory.getLogger("CCLiveUtilities/FarmzoneHud");
	private static final int MAX_DELAYED_BLOCKS = 24;
	private static final int MAX_RECENT_BOUNDS = 256;
	private static final long MAX_FRAME_MS = 250L;

	private static final MinedBlockDetector<BlockKey> DETECTOR =
			new MinedBlockDetector<>(BlockKey.of(Blocks.AIR.defaultBlockState()));

	/**
	 * Block plus its growth stage. Mined bamboo stays bamboo and only drops from age 1 to age 0, so the block alone
	 * would look unchanged.
	 */
	record BlockKey(Block block, int age) {
		static BlockKey of(BlockState state) {
			for (Property<?> property : state.getProperties()) {
				if (property instanceof IntegerProperty integer && "age".equals(property.getName())) {
					return new BlockKey(state.getBlock(), state.getValue(integer));
				}
			}
			return new BlockKey(state.getBlock(), -1);
		}
	}
	private static final YieldLedger<BlockFlightAnimation.Flight> LEDGER = new YieldLedger<>();
	private static final BlockFlightAnimation FLIGHTS = new BlockFlightAnimation();
	private static final MultiBreakEffect MULTI_BREAK = new MultiBreakEffect();
	private static final ResourceBar BAR = new ResourceBar();
	private static final ComboCounter COMBO = new ComboCounter();
	private static final ModuleSoundFilter SOUND_FILTER = new ModuleSoundFilter();
	/** Remembers mined block bounds by cell so chain steps connect origin bounds to target bounds. */
	private static final Map<MinedBlockDetector.Cell, BlockBounds> RECENT_BOUNDS = new LinkedHashMap<>() {
		@Override
		protected boolean removeEldestEntry(Map.Entry<MinedBlockDetector.Cell, BlockBounds> eldest) {
			return size() > MAX_RECENT_BOUNDS;
		}
	};

	private static String zone;
	private static FarmResource resource;
	private static ItemStack icon = ItemStack.EMPTY;
	/** Null until the first action bar message of the zone names the resource. */
	private static String resourceName;
	private static long lastFrame;
	private static boolean failureLogged;
	private static boolean replayingSound;

	private FarmzoneHud() {
	}

	public static void initialize() {
		// Instantly mined blocks never show up as the target of a tick.
		ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> attacked(level, pos, state));
		// Fast clicks or server-driven breaks can finish before AFTER or END_CLIENT_TICK runs.
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			if (level.isClientSide() && zone != null) {
				attacked(level, pos, level.getBlockState(pos));
			}
			return InteractionResult.PASS;
		});
		DETECTOR.listener(FarmzoneDebugTracker::decided);
		SOUND_FILTER.observer((state, reason, now) -> FarmzoneDebugTracker.sound(state, reason,
				DETECTOR.msSinceLastAttack(now)));
	}

	public static void onClientTick(Minecraft client) {
		guarded(() -> {
			updateZone(client);
			long now = System.currentTimeMillis();
			DETECTOR.isActive(now);
			SOUND_FILTER.update(now);
			FLIGHTS.update(now, flight -> {
				LEDGER.arrived(flight);
				BAR.hit(now);
			});
			updateMultiBreak(now);
			// Also assigns the yields while the HUD is hidden.
			LEDGER.roll(now, 0);
			if (zone != null && client.options.keyAttack.isDown()
					&& client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
				attacked(client.level, hit.getBlockPos(), client.level.getBlockState(hit.getBlockPos()));
			}
		});
	}

	/**
	 * Sound of the server. The modules play the sound of an experience orb, which the sound of the mod replaces.
	 *
	 * @param replay plays the sound again if it did not belong to a module
	 * @return true if the sound must not be played now
	 */
	public static boolean interceptSound(SoundEvent sound, Runnable replay) {
		long now = System.currentTimeMillis();
		if (replayingSound || !sound.location().equals(SoundEvents.EXPERIENCE_ORB_PICKUP.location())
				|| !config().farmzoneMultiBreakEffectEnabled || !config().farmzoneMultiBreakSoundEnabled
				|| zone == null || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return false;
		}
		if (!DETECTOR.isActive(now)) {
			FarmzoneDebugTracker.soundBypassed(DETECTOR.msSinceLastAttack(now));
			return false;
		}
		SOUND_FILTER.hold(() -> {
			replayingSound = true;
			try {
				replay.run();
			} finally {
				replayingSound = false;
			}
		}, now);
		// Held sounds are replayed later, dropped sounds belong to a module and stay silent.
		return true;
	}

	/** Block change of the server, called before it is applied to the level. */
	public static void onServerBlockChange(ClientLevel level, BlockPos pos, BlockState after) {
		if (zone == null || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return;
		}
		long now = System.currentTimeMillis();
		guarded(() -> {
			for (MinedBlockDetector.Mined<BlockKey> mined : DETECTOR.changed(
					cell(pos), BlockKey.of(level.getBlockState(pos)), BlockKey.of(after), now)) {
				animate(level, mined, now);
			}
		});
	}

	/** @param front front number of the message ({@code +20}), 0 if it has none */
	public static void onResource(String name, long front, long total) {
		guarded(() -> {
			if (zone == null) {
				return;
			}
			if (resourceName != null && !resourceName.equals(name)) {
				LEDGER.reset(-1);
			}
			resourceName = name;
			long now = System.currentTimeMillis();
			DETECTOR.gained(now);
			LEDGER.gained(front, total, now);
		});
	}

	/** Title of a boss bar, the server HUD is drawn with it. */
	public static void onBossBar(String title) {
		if (zone != null) {
			guarded(() -> BAR.alignTo(title, Minecraft.getInstance().font));
		}
	}

	public static void onHudRender(GuiGraphicsExtractor context, Minecraft client) {
		if (zone == null || !CCLiveUtilitiesConfig.isModRuntimeEnabled()) {
			return;
		}
		guarded(() -> {
			long now = System.currentTimeMillis();
			long value = LEDGER.roll(now, Math.max(0, Math.min(MAX_FRAME_MS, now - lastFrame)));
			lastFrame = now;
			updateMultiBreak(now);
			HudGeometry.Projector projector = new HudGeometry.Projector(client);
			// One failing part must not hide the others.
			guarded(() -> MULTI_BREAK.render(context, projector, config().farmzoneShockwavesEnabled,
					multiBreakStrength(), now));
			if (config().farmzoneResourceBarEnabled) {
				guarded(() -> BAR.render(context, value, icon, style(),
						config().farmzoneComboEnabled ? COMBO : null, now));
			}
			FLIGHTS.render(context, client, projector, BAR.target(), style().color,
					config().farmzoneBlockYieldEnabled ? LEDGER : null, now);
		});
	}

	private static void animate(BlockGetter level, MinedBlockDetector.Mined<BlockKey> mined, long now) {
		COMBO.add(now);
		// The module plays its orb sound for the mined block too, also when it breaks no further block.
		SOUND_FILTER.chain(now);
		BlockBounds bounds = bounds(level, mined.cell(), mined.block());
		RECENT_BOUNDS.put(mined.cell(), bounds);
		long start = now + Math.min(mined.chainIndex(), MAX_DELAYED_BLOCKS) * MultiBreakEffect.STEP_MS;
		if (config().farmzoneBlockFlightEnabled) {
			ItemStack stack = new ItemStack(mined.block().block());
			BlockFlightAnimation.Flight flight = FLIGHTS.add(bounds.center(), stack.isEmpty() ? icon : stack, start);
			if (flight != null) {
				LEDGER.started(flight, now);
			}
		}
		if (config().farmzoneMultiBreakEffectEnabled && mined.chainIndex() > 0) {
			BlockBounds origin = RECENT_BOUNDS.getOrDefault(mined.origin(),
					bounds(level, mined.origin(), mined.block()));
			MULTI_BREAK.add(origin, bounds, style(), mined.chainIndex(), start);
		}
	}

	private static void updateMultiBreak(long now) {
		MULTI_BREAK.update(now, config().farmzoneMultiBreakSoundEnabled, config().farmzoneShockwavesEnabled);
	}

	private static void updateZone(Minecraft client) {
		String current = FarmzoneScoreboard.isInFarmzone(client) ? CollectionTracker.getDetectedFarmzoneName() : null;
		if (Objects.equals(current, zone)) {
			return;
		}
		zone = current;
		resource = current == null ? null : FarmResource.ofZone(current);
		icon = resource != null ? resource.icon() : new ItemStack(Items.CHEST);
		resourceName = null;
		DETECTOR.reset();
		FLIGHTS.clear();
		MULTI_BREAK.clear();
		BAR.reset();
		COMBO.reset();
		SOUND_FILTER.reset();
		RECENT_BOUNDS.clear();
		FarmzoneDebugTracker.reset();
		LEDGER.reset(resource != null ? resource.knownTotal() : -1);
	}

	private static void attacked(BlockGetter level, BlockPos pos, BlockState state) {
		if (zone != null) {
			long now = System.currentTimeMillis();
			FarmzoneDebugTracker.attacked(cell(pos), BlockKey.of(state));
			for (MinedBlockDetector.Mined<BlockKey> mined : DETECTOR.attacked(cell(pos), BlockKey.of(state), now)) {
				animate(level, mined, now);
			}
		}
	}

	private static float multiBreakStrength() {
		return config().farmzoneMultiBreakStrength / 100f;
	}

	private static MultiBreakEffect.Style style() {
		return resource != null ? resource.style() : MultiBreakEffect.Style.ORE;
	}

	private static MinedBlockDetector.Cell cell(BlockPos pos) {
		return new MinedBlockDetector.Cell(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Rebuilds the mined block state from {@code key} so predicted air in the level never hides the real shape. */
	private static BlockState rebuildState(BlockKey key) {
		BlockState state = key.block().defaultBlockState();
		if (key.age() >= 0) {
			for (Property<?> property : state.getProperties()) {
				if (property instanceof IntegerProperty integer && "age".equals(property.getName())
						&& integer.getPossibleValues().contains(key.age())) {
					return state.setValue(integer, key.age());
				}
			}
		}
		return state;
	}

	private static BlockBounds bounds(BlockGetter level, MinedBlockDetector.Cell cell, BlockKey key) {
		if (key == null || key.block() == null) {
			return BlockBounds.fullCell(cell.x(), cell.y(), cell.z());
		}
		BlockState state = rebuildState(key);
		BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
		BlockGetter getter = level != null ? level : EmptyBlockGetter.INSTANCE;
		// The collision shape matches the visible stalk of bamboo (3 px); its outline shape is much wider.
		VoxelShape shape = state.getCollisionShape(getter, pos);
		if (shape.isEmpty()) {
			shape = state.getShape(getter, pos);
		}
		if (shape.isEmpty()) {
			return BlockBounds.fullCell(cell.x(), cell.y(), cell.z());
		}
		return BlockBounds.fromShapeBounds(cell.x(), cell.y(), cell.z(), shape.bounds());
	}

	private static CCLiveUtilitiesConfig config() {
		return CCLiveUtilitiesConfig.HANDLER.instance();
	}

	/** An error in the animation must not disturb block updates, the action bar or the HUD. */
	private static void guarded(Runnable action) {
		try {
			action.run();
		} catch (Exception e) {
			if (!failureLogged) {
				failureLogged = true;
				LOGGER.error("Farm zone HUD failed", e);
			}
		}
	}
}
