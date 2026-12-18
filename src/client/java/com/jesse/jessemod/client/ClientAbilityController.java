package com.jesse.jessemod.client;

import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.skill.SkillTree;
import com.jesse.jessemod.power.Targeting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Everything the client does each tick: read ability keybinds, pick what to
 * highlight or glow, and drive the weapon trigger and levitation (player
 * movement is client-authoritative in Minecraft).
 */
public final class ClientAbilityController {
	private ClientAbilityController() {}

	private static final GizmoStyle LAUNCH_HIGHLIGHT = GizmoStyle.strokeAndFill(0xFF8FE8FF, 2.5f, 0x308FE8FF);

	private static BlockPos highlightedBlock;
	/** Is the Launch outline being drawn this tick? Only with the Service Weapon in hand. */
	private static boolean outlineVisible;
	private static LivingEntity highlightedMob;
	private static Entity highlightedProjectile;
	private static int inventorySlot = -1;
	private static boolean inventoryMode;
	private static List<LivingEntity> glowTargets = List.of();
	private static LivingEntity seizeCandidate;
	private static boolean seizeReady;
	private static int pendingAddClicks;
	/** A dash was sent and its key hasn't been let go yet (the server keeps the dash going until we say so). */
	private static boolean evadeHeld;

	/** The block Launch would grab right now (outlined in the world), or null. */
	public static BlockPos highlightedBlock() {
		return highlightedBlock;
	}

	/** The weakened mob Launch would pick up right now (outlined), or null. Takes priority over blocks. */
	public static LivingEntity highlightedMob() {
		return highlightedMob;
	}

	/** The projectile Launch would grab right now (outlined), or null. Wins over mobs and blocks. */
	public static Entity highlightedProjectile() {
		return highlightedProjectile;
	}

	/** Mobs the held objects will be thrown at, primary first. They glow. */
	public static List<LivingEntity> glowTargets() {
		return glowTargets;
	}

	public static LivingEntity glowTarget() {
		return glowTargets.isEmpty() ? null : glowTargets.getFirst();
	}

	public static boolean isGlowTarget(Object entity) {
		return entity != null && glowTargets.contains(entity);
	}

	/** Outline colour for an entity, or -1 for no glow. A Launch target wins over the seized colour. */
	public static int glowColor(Entity entity) {
		// Called for every entity, every frame (two mixins): only mobs can glow, so skip the rest early.
		if (!(entity instanceof LivingEntity)) return -1;
		if (isGlowTarget(entity)) return LAUNCH_TARGET_GLOW;
		if (SeizeAbility.getSeizer(entity) != null) return PowerConfig.SEIZED_GLOW_COLOR;
		return -1;
	}

	private static final int LAUNCH_TARGET_GLOW = 0xFF6633;

	/** Right-clicks captured while holding Launch objects (they add another object instead of using items). */
	public static void onAddObjectClicks(int clicks) {
		pendingAddClicks += clicks;
	}

	public static LivingEntity seizeCandidate() {
		return seizeReady ? seizeCandidate : null;
	}

	/** Slot the server would pick on Sneak + Launch, or -1 when unavailable. */
	public static int inventoryLaunchSlot() {
		return inventorySlot;
	}

	/** While adding from inventory the Launch key cannot throw, even if no slot qualifies. */
	static boolean inventoryMode() {
		return inventoryMode;
	}

	public static void onEndTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null) {
			highlightedBlock = null;
			highlightedMob = null;
			highlightedProjectile = null;
			inventorySlot = -1;
			inventoryMode = false;
			glowTargets = List.of();
			seizeCandidate = null;
			pendingAddClicks = 0;
			evadeHeld = false;
			return;
		}
		// Client ticks continue in pause screens. Keep ability timers in step with the paused world.
		if (mc.isPaused()) return;
		updateTargets(mc, player, level);
		handleKeys(mc, player);
		ClientFormWheel.tick(mc, player);
		ClientWeaponController.tick(mc, player);
		ClientLevitation.tick(mc, player);

		// END_CLIENT_TICK runs inside vanilla's per-tick gizmo collection, so this
		// outline is drawn every frame until the next tick replaces it. It only shows with the
		// Service Weapon in hand (either hand); Launch itself still works without it.
		outlineVisible = ServiceWeaponItem.isWeapon(player.getMainHandItem()) || ServiceWeaponItem.isWeapon(player.getOffhandItem());
		if (outlineVisible) {
			if (highlightedProjectile != null) {
				Gizmos.cuboid(highlightedProjectile.getBoundingBox().inflate(0.1), LAUNCH_HIGHLIGHT);
			} else if (highlightedMob != null) {
				Gizmos.cuboid(highlightedMob.getBoundingBox().inflate(0.05), LAUNCH_HIGHLIGHT);
			} else if (highlightedBlock != null) {
				Gizmos.cuboid(highlightedBlock, 0.02f, LAUNCH_HIGHLIGHT);
			}
		}
	}

	public static boolean outlineVisible() {
		return outlineVisible;
	}

	// ---- Targeting ------------------------------------------------------------

	private static void updateTargets(Minecraft mc, LocalPlayer player, ClientLevel level) {
		int held = ClientPowerState.heldCount;
		boolean canAffordLaunch = player.isCreative() || ClientPowerState.energy >= SkillTree.launchCost(player);
		// Sneak turns Launch into "take a block from the hotbar", so nothing in the world is outlined.
		// Under the shield there's nothing to grab, throw at or seize.
		boolean shielded = ShieldAbility.restricts(player);
		boolean room = held < Unlocks.maxHeld(player) && !player.isSpectator() && !shielded && player.isAlive();
		boolean sneaking = mc.options.keyShift.isDown();
		// Check hotbar item eligibility once per tick, only when a pickup is possible.
		inventoryMode = room && sneaking && mc.gui.screen() == null && Unlocks.has(player, Unlock.LAUNCH_INVENTORY);
		inventorySlot = inventoryMode && canAffordLaunch ? LaunchAbility.findInventoryBlockSlot(player) : -1;
		boolean canGrabMore = room && !sneaking && canAffordLaunch;

		// Priority: a projectile in flight, then a weakened mob in front of you, then blocks.
		highlightedProjectile = canGrabMore ? LaunchAbility.findProjectile(player) : null;
		LivingEntity mob = null;
		if (canGrabMore && highlightedProjectile == null) {
			// Crosshair on any part of its hitbox first; a small cone as a forgiving fallback.
			LivingEntity aimed = Targeting.findUnderCrosshair(player, PowerConfig.LAUNCH_GRAB_RANGE);
			if (aimed == null) aimed = Targeting.findTarget(player, PowerConfig.LAUNCH_GRAB_RANGE, 5.0);
			if (aimed != null && LaunchAbility.isPickableMob(player, aimed)) mob = aimed;
		}
		highlightedMob = mob;
		highlightedBlock = canGrabMore && mob == null && highlightedProjectile == null ? findLaunchableBlock(player, level) : null;

		glowTargets = held > 0 && !shielded
				? Targeting.findTargets(player, PowerConfig.LAUNCH_TARGET_RANGE, PowerConfig.LAUNCH_TARGET_CONE_DEG,
						PowerConfig.LAUNCH_MULTI_TARGET_CONE_DEG, held)
				: List.of();

		// No prompt for a power you don't have or can't use; skip the search (a cone + raycasts) too.
		LivingEntity candidate = null;
		if (!shielded && Unlocks.has(player, Unlock.SEIZE)) {
			if (mc.crosshairPickEntity instanceof LivingEntity picked && SeizeAbility.isSeizableType(picked)) {
				candidate = picked;
			} else {
				LivingEntity aimed = Targeting.findTarget(player, PowerConfig.SEIZE_RANGE, 6.0);
				if (aimed != null && SeizeAbility.isSeizableType(aimed)) candidate = aimed;
			}
			if (candidate != null && candidate.distanceTo(player) > PowerConfig.SEIZE_RANGE) candidate = null;
		}
		seizeCandidate = candidate;
		seizeReady = candidate instanceof Mob seizable && SeizeAbility.isWeakEnough(player, seizable);
	}

	/**
	 * The block Launch would grab: the one under the crosshair if it's launchable,
	 * otherwise the nearest exposed launchable block around where you're looking
	 * (or around your feet when looking at the sky).
	 */
	private static BlockPos findLaunchableBlock(LocalPlayer player, ClientLevel level) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1f).scale(PowerConfig.LAUNCH_GRAB_RANGE));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

		BlockPos searchCenter;
		if (hit.getType() == HitResult.Type.BLOCK) {
			BlockPos pos = hit.getBlockPos();
			if (LaunchAbility.isLaunchable(level, pos, level.getBlockState(pos))) {
				return pos;
			}
			searchCenter = pos;
		} else {
			searchCenter = player.blockPosition().below();
		}

		BlockPos underFeet = player.blockPosition().below();
		double rangeSqr = PowerConfig.LAUNCH_GRAB_RANGE * PowerConfig.LAUNCH_GRAB_RANGE;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		// Nearest first, so the first match is the answer (the block-state tests read up to 7 block states each).
		for (BlockPos offset : SEARCH_OFFSETS) {
			p.setWithOffset(searchCenter, offset);
			if (p.equals(underFeet)) continue;
			double dx = p.getX() + 0.5 - eye.x;
			double dy = p.getY() + 0.5 - eye.y;
			double dz = p.getZ() + 0.5 - eye.z;
			if (dx * dx + dy * dy + dz * dz > rangeSqr) continue;
			if (LaunchAbility.isLaunchable(level, p, level.getBlockState(p)) && LaunchAbility.isExposed(level, p)) return p.immutable();
		}
		return null;
	}

	/**
	 * Every offset of the block search cube, nearest to its centre first. Equally near ones keep the
	 * cube's own iteration order, so the block picked is the one a full scan keeping the first
	 * nearest match would pick.
	 */
	private static final BlockPos[] SEARCH_OFFSETS = searchOffsets(PowerConfig.LAUNCH_SEARCH_RADIUS);

	private static BlockPos[] searchOffsets(int r) {
		List<BlockPos> offsets = new ArrayList<>();
		for (BlockPos offset : BlockPos.betweenClosed(-r, -r, -r, r, r, r)) offsets.add(offset.immutable());
		offsets.sort(Comparator.comparingInt(o -> o.getX() * o.getX() + o.getY() * o.getY() + o.getZ() * o.getZ()));
		return offsets.toArray(new BlockPos[0]);
	}

	// ---- Keys -----------------------------------------------------------------

	private static void sendGrab() {
		if (highlightedProjectile != null) {
			ClientPlayNetworking.send(new ModPayloads.LaunchGrab(BlockPos.ZERO, highlightedProjectile.getId()));
		} else if (highlightedMob != null) {
			ClientPlayNetworking.send(new ModPayloads.LaunchGrab(BlockPos.ZERO, highlightedMob.getId()));
		} else if (highlightedBlock != null) {
			ClientPlayNetworking.send(new ModPayloads.LaunchGrab(highlightedBlock, -1));
		}
	}

	private static void handleKeys(Minecraft mc, LocalPlayer player) {
		// Switch Form (tap = cycle, hold = wheel) is handled by ClientFormWheel.

		while (ModKeyMappings.SKILL_TREE.consumeClick()) {
			if (mc.gui.screen() == null) mc.gui.setScreen(new SkillTreeScreen());
		}

		boolean sneaking = mc.options.keyShift.isDown();
		int held = ClientPowerState.heldCount;
		boolean roomForMore = held < Unlocks.maxHeld(player);
		while (ModKeyMappings.LAUNCH.consumeClick()) {
			if (ShieldAbility.refuseIfShielded(player)) continue;
			if (sneaking && !ClientPowerState.isHoldingBlock() && Unlocks.refuseIfLocked(player, Unlock.LAUNCH_INVENTORY)) continue;
			if (sneaking && roomForMore && Unlocks.has(player, Unlock.LAUNCH_INVENTORY)) {
				// Sneak + Launch: take a block from the offhand / hotbar (the server picks the slot).
				ClientPlayNetworking.send(new ModPayloads.LaunchFromInventory());
			} else if (ClientPowerState.isHoldingBlock()) {
				ClientPlayNetworking.send(new ModPayloads.LaunchThrow(glowTargets.stream().map(LivingEntity::getId).toList()));
			} else {
				sendGrab();
			}
		}

		// Right-click while holding something: add another object (max 3); with Sneak, from the hotbar.
		if (pendingAddClicks > 0) {
			if (ClientPowerState.isHoldingBlock() && !roomForMore && held < PowerConfig.LAUNCH_MAX_HELD) {
				// Full only because holding 3 is locked: say so instead of ignoring the click.
				Unlocks.refuseIfLocked(player, Unlock.LAUNCH_HOLD_3);
			} else if (ClientPowerState.isHoldingBlock() && roomForMore && !ShieldAbility.refuseIfShielded(player)) {
				if (sneaking) {
					if (!Unlocks.refuseIfLocked(player, Unlock.LAUNCH_INVENTORY)) {
						ClientPlayNetworking.send(new ModPayloads.LaunchFromInventory());
					}
				} else {
					sendGrab();
				}
			}
			pendingAddClicks = 0;
		}

		while (ModKeyMappings.CANCEL_LAUNCH.consumeClick()) {
			if (ClientPowerState.isHoldingBlock()) {
				ClientPlayNetworking.send(new ModPayloads.CancelLaunch());
			}
		}

		while (ModKeyMappings.SEIZE.consumeClick()) {
			if (Unlocks.refuseIfLocked(player, Unlock.SEIZE) || ShieldAbility.refuseIfShielded(player)) continue;
			Entity target = seizeCandidate;
			if (target != null) {
				ClientPlayNetworking.send(new ModPayloads.Seize(target.getId()));
			}
		}

		while (ModKeyMappings.RECALL.consumeClick()) {
			ClientPlayNetworking.send(new ModPayloads.Recall());
		}

		while (ModKeyMappings.SHIELD.consumeClick()) {
			// Lowering always works; raising needs the unlock (the server checks too). Sneak = the light shield
			// (or, with a light shield up, a refill).
			if (!ShieldAbility.isShielded(player) && Unlocks.refuseIfLocked(player, Unlock.SHIELD)) continue;
			ClientPlayNetworking.send(new ModPayloads.Shield(mc.options.keyShift.isDown())); // the key, like the parry: the sneak flag lags
		}

		// Let go of Evade: the dash stops growing (checked before new presses, so a tap is press then release).
		if (evadeHeld && !ModKeyMappings.EVADE.isDown()) {
			evadeHeld = false;
			ClientPlayNetworking.send(new ModPayloads.EvadeRelease());
		}
		while (ModKeyMappings.EVADE.consumeClick()) {
			Vec3 dir = movementDirection(player);
			// Sneak + Evade = parry (read here: the server's sneak flag can lag a tick behind the key).
			boolean parry = mc.options.keyShift.isDown();
			if (Unlocks.refuseIfLocked(player, parry ? Unlock.PARRY : Unlock.EVADE)) continue;
			ClientPlayNetworking.send(new ModPayloads.Evade((float) dir.x, (float) dir.z, parry));
			if (!parry) evadeHeld = true;
		}
	}

	/**
	 * World-space direction of the held movement keys, using the same rotation
	 * vanilla applies to WASD input. Zero if no key is held (server then dashes forward).
	 */
	private static Vec3 movementDirection(LocalPlayer player) {
		Vec2 move = player.input.getMoveVector(); // x = strafe (left +), y = forward
		if (move.lengthSquared() < 1.0E-4f) return Vec3.ZERO;
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		float sin = Mth.sin(yawRad);
		float cos = Mth.cos(yawRad);
		return new Vec3(move.x * cos - move.y * sin, 0, move.y * cos + move.x * sin).normalize();
	}
}
