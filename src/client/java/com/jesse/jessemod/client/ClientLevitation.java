package com.jesse.jessemod.client;

import com.jesse.jessemod.ability.LevitateAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.LevitationHooks;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.skill.SkillTree;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import com.jesse.jessemod.power.Hitscan;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.ClipContext;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Levitate's state machine and physics for the local player.
 * <ol>
 *   <li>Double-press jump in mid-air: RISING while the second press is held, up to 10 blocks.</li>
 *   <li>Release jump (or hit the cap): HOVER at that height for up to 10 s.</li>
 *   <li>Press jump while hovering, or run out of time: DESCEND slowly (no fall damage).</li>
 *   <li>Any time while levitating, the Ground Slam key: SLAM, a fast dive at what's under the
 *       crosshair, or straight down if that isn't below us (the server resolves the impact). While
 *       levitating, a ring shows where a slam would land ({@link #planSlam}).</li>
 *   <li>Touch the ground: done. You must land before levitating again.</li>
 * </ol>
 * Vertical speed is eased toward a per-phase target each tick, the way vanilla's
 * Levitation effect does it; gravity is zeroed by {@code LivingEntityGravityMixin}.
 */
public final class ClientLevitation {
	private ClientLevitation() {}

	private static LevitationPhase phase = LevitationPhase.NONE;
	private static double startY;
	private static double hoverY;
	private static int hoverTicks;
	/** While descending, Space toggles between slow drift (false) and a normal-speed fall (true). */
	private static boolean normalFall;
	/** Set once levitation is used; cleared on landing, so it can't be chained mid-air. */
	private static boolean mustLand;

	private static long tick;
	private static long lastJumpPress = -100;
	private static boolean jumpWasDown;

	public static LevitationPhase phase() {
		return phase;
	}

	/** True while descending at normal falling speed instead of drifting. */
	public static boolean isNormalFall() {
		return phase == LevitationPhase.DESCEND && normalFall;
	}

	/** 0..1 hover time left, for the HUD. */
	public static float hoverRemaining() {
		return switch (phase) {
			case RISING -> 1f;
			case HOVER -> 1f - hoverTicks / (float) PowerConfig.LEVITATE_HOVER_TICKS;
			default -> 0f;
		};
	}

	public static void tick(Minecraft mc, LocalPlayer player) {
		tick++;
		boolean jumpDown = mc.options.keyJump.isDown() && mc.gui.screen() == null;
		boolean jumpPressed = jumpDown && !jumpWasDown;
		jumpWasDown = jumpDown;

		boolean blocked = player.getAbilities().flying || player.getAbilities().mayfly || LevitateAbility.isSubmerged(player)
				|| player.isFallFlying() || player.isPassenger() || player.isSpectator() || !player.isAlive();
		// At a water or lava surface (head out) Levitate can start, and rising carries us out of it;
		// any other phase touching it ends there, like landing.
		boolean inLiquid = player.isInWater() || player.isInLava();
		boolean splashed = inLiquid && phase != LevitationPhase.RISING;
		if (player.onGround() || inLiquid) mustLand = false;

		boolean locked = !Unlocks.has(player, Unlock.LEVITATE);
		if (phase == LevitationPhase.SLAM && player.onGround()) {
			// Stick the landing: the dive's sideways speed would otherwise slide us ~2 blocks past the spot.
			player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
		}
		// Vines, ladders and scaffolding would cap the dive at climbing speed (and Sneak would stop it):
		// end it there instead. Off the ground, the server ends it without a blast.
		boolean caught = phase == LevitationPhase.SLAM && player.onClimbable();
		if (phase.active() && (blocked || splashed || player.onGround() || locked || caught)) {
			setPhase(LevitationPhase.NONE);
		}

		boolean slamPressed = false;
		while (ModKeyMappings.GROUND_SLAM.consumeClick()) slamPressed = true;
		if (slamPressed && phase.active() && phase != LevitationPhase.SLAM && mc.gui.screen() == null) {
			trySlam(player);
		}

		switch (phase) {
			case NONE -> {
				if (jumpPressed) {
					boolean doublePress = tick - lastJumpPress <= PowerConfig.DOUBLE_JUMP_WINDOW;
					if (doublePress && !blocked && !player.onGround() && !mustLand && Unlocks.refuseIfLocked(player, Unlock.LEVITATE)) {
						lastJumpPress = -100; // one "Locked" message per double press
					} else if (doublePress && !blocked && !player.onGround() && !mustLand) {
						startY = player.getY();
						setPhase(LevitationPhase.RISING);
						lastJumpPress = -100;
					} else {
						lastJumpPress = tick;
					}
				}
			}
			case RISING -> {
				boolean atCap = player.getY() >= startY + PowerConfig.LEVITATE_MAX_RISE - 0.05;
				if (!jumpDown || atCap) {
					hoverY = Math.min(player.getY(), startY + PowerConfig.LEVITATE_MAX_RISE);
					hoverTicks = 0;
					setPhase(LevitationPhase.HOVER);
				}
			}
			case HOVER -> {
				hoverTicks++;
				if (jumpPressed || hoverTicks >= PowerConfig.LEVITATE_HOVER_TICKS) {
					setPhase(LevitationPhase.DESCEND);
				}
			}
			case SLAM -> {}
			case DESCEND -> {
				// Space toggles slow drift <-> normal fall. Either way there's no fall damage:
				// the server keeps the DESCEND phase (and resets fall distance) until we land.
				if (jumpPressed) normalFall = !normalFall;
			}
		}

		// Gravity is ours to control in every phase except a normal-speed fall.
		LevitationHooks.localPlayerLevitating = phase.active() && !isNormalFall();
		LevitationHooks.localPlayerSlamming = phase == LevitationPhase.SLAM;
		LevitationHooks.localHoverY = phase == LevitationPhase.HOVER ? hoverY : Double.NaN;
		applyPhysics(player);
		drawSlamOutline(player);
	}

	private static void applyPhysics(LocalPlayer player) {
		if (!phase.active() || isNormalFall()) return; // normal fall: vanilla gravity does the work
		double y = player.getY();
		double target;
		double easing = PowerConfig.LEVITATE_EASING;
		switch (phase) {
			case RISING -> {
				// Slow down as we approach the cap instead of overshooting it.
				double capY = startY + PowerConfig.LEVITATE_MAX_RISE;
				target = Math.min(PowerConfig.LEVITATE_RISE_SPEED, Math.max(0.0, (capY - y) * 0.5));
			}
			case HOVER -> {
				// Hold the release height, pulling back gently after a dash or a bump. (A hit doesn't
				// move us at all: LivingEntityGravityMixin holds the height before the move, see LevitationHooks.localHoverY.)
				target = Math.max(-0.2, Math.min(0.2, (hoverY - y) * 0.3));
				easing = PowerConfig.LEVITATE_HOVER_EASING;
			}
			case SLAM -> {
				player.setDeltaMovement(slamVelocity(player));
				return;
			}
			default -> target = PowerConfig.LEVITATE_DESCEND_SPEED;
		}
		Vec3 v = player.getDeltaMovement();
		player.setDeltaMovement(v.x, v.y + (target - v.y) * easing, v.z);
	}

	/** Checks what the server will (shield, energy) so a refused slam doesn't dive for nothing. */
	private static void trySlam(LocalPlayer player) {
		if (ShieldAbility.refuseIfShielded(player)) return;
		if (!player.isCreative() && ClientPowerState.energy < PowerConfig.SLAM_COST) {
			player.playSound(SoundEvents.DISPENSER_FAIL, 0.5f, 1.8f);
			return;
		}
		activePlan = planSlam(player);
		slamStep = 0;
		setPhase(LevitationPhase.SLAM);
	}

	/**
	 * Where a slam started now would go: {@code path} is the feet position after each dive tick
	 * (empty: straight down from here), then it drops straight onto {@code landing} (null if
	 * there's no ground in reach below).
	 */
	public record SlamPlan(List<Vec3> path, Vec3 landing) {}

	/** The plan the current dive is following (also what the outline shows during it). */
	private static SlamPlan activePlan;
	/** How many of {@link #activePlan}'s steps the dive has taken; past the end it drops straight. */
	private static int slamStep;

	private static final double SLAM_ARRIVE_ABOVE = 1.0;
	/** How far below the dive's end the landing is looked for (shared: the server's dive time limit uses it too). */
	private static final double SLAM_GROUND_SEARCH = PowerConfig.SLAM_GROUND_SEARCH;
	/** Spare dive ticks past the farthest a dive can go (reach, then the ground search below it). */
	private static final int SLAM_SPARE_STEPS = 4;

	/**
	 * Plans the dive at what's under the crosshair ({@link #aimedSpot}) by simulating it tick by
	 * tick with vanilla's own collision ({@code Entity.collideBoundingBox}, which moves vertically
	 * before sideways, like the real move will). A step that would catch on an edge is taken
	 * sideways only, so the dive crosses it first; a step that can't go on at all ends the dive
	 * there, and it drops. The dive then replays exactly these steps, so the outline is where
	 * you really land.
	 */
	public static SlamPlan planSlam(LocalPlayer player) {
		Level level = player.level();
		Aim aim = aimedSpot(player);
		Dive dive = aim == null ? new Dive(List.of(), player.position(), player.getBoundingBox(), true, false)
				: dive(player, aim.target());
		// Aimed past reach, the straight line to the ground can hit terrain the aim line clears
		// (a wall, a hill's shoulder): then fly the aim line to its end and drop, as the crosshair says.
		if (!dive.arrived() && aim != null && aim.fallback() != null) dive = dive(player, aim.fallback());
		if (dive.inLiquid()) return new SlamPlan(dive.path(), dive.pos());
		Vec3 pos = dive.pos();
		AABB box = dive.box();
		List<Vec3> path = dive.path();
		// The drop: the whole body, so a slab or fence post under one edge holds us up like it will.
		Vec3 drop = Entity.collideBoundingBox(player, new Vec3(0, -SLAM_GROUND_SEARCH, 0), box, level, List.of());
		Vec3 landing = drop.y <= -SLAM_GROUND_SEARCH + 1.0E-4 ? null : pos.add(drop);
		// Water or lava on the way down ends the dive at its surface.
		BlockHitResult fluid = level.clip(new ClipContext(pos, pos.add(0, -SLAM_GROUND_SEARCH, 0),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		if (fluid.getType() != HitResult.Type.MISS && (landing == null || fluid.getLocation().y > landing.y + 1.0E-3)) {
			landing = fluid.getLocation();
		}
		return new SlamPlan(path, landing);
	}

	/** Where the dive aims, and for an aim past reach, the aim line's end to fly to if the straight dive is blocked. */
	private record Aim(Vec3 target, Vec3 fallback) {}

	/** A simulated dive: the feet after each tick, where it ended, and whether it got there (or hit water / lava). */
	private record Dive(List<Vec3> path, Vec3 pos, AABB box, boolean arrived, boolean inLiquid) {}

	private static Dive dive(LocalPlayer player, Vec3 aim) {
		Level level = player.level();
		double speed = -PowerConfig.SLAM_SPEED;
		Vec3 pos = player.position();
		AABB box = player.getBoundingBox();
		List<Vec3> path = new ArrayList<>();
		// Arrive a little above the spot and drop onto it, rather than skimming the last edge.
		Vec3 above = aim.add(0, Math.min(SLAM_ARRIVE_ABOVE, Math.max(0.0, (pos.y - aim.y) * 0.5)), 0);
		// Enough ticks for the longest dive there is (60 at the base 48-block reach, more with mastery).
		int maxSteps = (int) Math.ceil((SkillTree.slamAimRange(player) + SLAM_GROUND_SEARCH) / speed) + SLAM_SPARE_STEPS;
		for (int k = 0; k < maxSteps; k++) {
			Vec3 to = above.subtract(pos);
			if (to.lengthSqr() < 1.0E-4) return new Dive(path, pos, box, true, false);
			Vec3 want = to.lengthSqr() <= speed * speed ? to : to.normalize().scale(speed);
			Vec3 move = Entity.collideBoundingBox(player, want, box, level, List.of());
			if (move.distanceToSqr(want) > 1.0E-6) {
				Vec3 flat = new Vec3(want.x, 0, want.z);
				if (flat.lengthSqr() > 1.0E-6 && Entity.collideBoundingBox(player, flat, box, level, List.of()).distanceToSqr(flat) < 1.0E-6) {
					move = flat;
				} else {
					return new Dive(path, pos, box, false, false);
				}
			}
			pos = pos.add(move);
			box = box.move(move);
			path.add(pos);
			// Touching water or lava ends the dive (and goes off) right there.
			if (level.containsAnyLiquid(box)) return new Dive(path, pos, box, true, true);
		}
		return new Dive(path, pos, box, false, false);
	}

	/**
	 * What the dive aims at, under the crosshair: an enemy (its feet); a block's top or a liquid's
	 * surface; the top of a low step (a side face at most a block below its top, with room above);
	 * otherwise, for a side, the air just in front of it (past any vines), to drop down from.
	 * Past {@link SkillTree#slamAimRange} (Defensive Mastery's mastery raises it), while looking below the horizon, the ground under the
	 * far end of the aim line (that end itself is the fallback). A spot higher than our feet is flown to level, then dropped from. Null (straight
	 * down) only for aiming at the sky or above us.
	 */
	private static Aim aimedSpot(LocalPlayer player) {
		Level level = player.level();
		Vec3 eye = player.getEyePosition();
		Vec3 view = player.getViewVector(1f);
		Vec3 end = eye.add(view.scale(SkillTree.slamAimRange(player)));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		Vec3 reach = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
		EntityHitResult mob = ProjectileUtil.getEntityHitResult(player, eye, reach,
				player.getBoundingBox().expandTowards(reach.subtract(eye)).inflate(1.0),
				e -> Hitscan.isTargetable(player, e), eye.distanceToSqr(reach));
		Vec3 target;
		Vec3 fallback = null;
		if (mob != null) {
			target = mob.getEntity().position();
		} else if (hit.getType() == HitResult.Type.MISS) {
			if (view.y > -0.05) return null; // the sky
			// Out of reach: the ground under the aim line's far end, so the dive is one straight
			// line down to it instead of flying level to a point in mid-air and dropping from there.
			BlockHitResult below = level.clip(new ClipContext(end, end.add(0, -SLAM_GROUND_SEARCH, 0),
					ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
			target = below.getType() == HitResult.Type.MISS ? end : below.getLocation();
			fallback = end;
		} else if (hit.getDirection() == Direction.UP) {
			target = hit.getLocation();
		} else {
			target = sideTarget(player, hit);
		}
		double feet = player.getY();
		if (target.y > feet + 0.5) return null;
		return new Aim(new Vec3(target.x, Math.min(target.y, feet), target.z),
				fallback == null ? null : new Vec3(fallback.x, Math.min(fallback.y, feet), fallback.z));
	}

	/** For a hit on a block's side: its top if it's a low step with room for us, else in front of it. */
	private static Vec3 sideTarget(LocalPlayer player, BlockHitResult hit) {
		Level level = player.level();
		BlockPos pos = hit.getBlockPos();
		Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
		VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
		double top = pos.getY() + (shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y));
		if (hit.getDirection() != Direction.DOWN && top - hit.getLocation().y <= 1.0) {
			Vec3 onTop = new Vec3(hit.getLocation().x - normal.x * 0.3, top, hit.getLocation().z - normal.z * 0.3);
			if (level.noCollision(player, player.getBoundingBox().move(onTop.subtract(player.position())))) return onTop;
		}
		Vec3 front = hit.getLocation().add(normal.scale(0.35));
		// Dropping down through vines or a ladder would catch on them and end the dive mid-air.
		if (level.getBlockState(BlockPos.containing(front)).is(BlockTags.CLIMBABLE)) {
			front = hit.getLocation().add(normal.scale(1.35));
		}
		return front;
	}

	/**
	 * The dive replays its plan: each tick moves exactly to the next planned position. If something
	 * the plan couldn't know about knocked us off it (a mob, a door), it's straight down from there.
	 */
	private static Vec3 slamVelocity(LocalPlayer player) {
		double speed = -PowerConfig.SLAM_SPEED;
		List<Vec3> path = activePlan == null ? List.of() : activePlan.path();
		if (slamStep < path.size()) {
			boolean onCourse = slamStep == 0 || player.position().distanceToSqr(path.get(slamStep - 1)) < 0.25;
			if (onCourse) return path.get(slamStep++).subtract(player.position());
			slamStep = path.size();
		}
		return new Vec3(0, -speed, 0);
	}

	private static final GizmoStyle SLAM_OUTLINE = GizmoStyle.strokeAndFill(0xFFFF7A3D, 2.5f, 0x30FF7A3D);
	private static final GizmoStyle SLAM_OUTLINE_CENTRE = GizmoStyle.stroke(0xFFFFD27A, 2.0f);

	/** While levitating: the blast ring where a slam would land (or, mid-dive, where it will). */
	private static void drawSlamOutline(LocalPlayer player) {
		if (!phase.active()) return;
		SlamPlan plan = phase == LevitationPhase.SLAM ? activePlan : planSlam(player);
		if (plan == null || plan.landing() == null) return;
		Vec3 at = plan.landing().add(0, 0.05, 0);
		Gizmos.circle(at, (float) SkillTree.slamRadius(player), SLAM_OUTLINE);
		Gizmos.circle(at, 0.4f, SLAM_OUTLINE_CENTRE);
	}

	private static void setPhase(LevitationPhase next) {
		if (next == phase) return;
		phase = next;
		if (next == LevitationPhase.DESCEND) normalFall = false; // always start the descent slow
		if (next.active()) mustLand = true;
		LevitationHooks.localPlayerLevitating = next.active();
		LevitationHooks.localPlayerSlamming = next == LevitationPhase.SLAM;
		LevitationHooks.localHoverY = next == LevitationPhase.HOVER ? hoverY : Double.NaN;
		ClientPlayNetworking.send(new ModPayloads.Levitate(next.ordinal()));
	}

	public static void reset() {
		phase = LevitationPhase.NONE;
		activePlan = null;
		mustLand = false;
		LevitationHooks.localPlayerLevitating = false;
		LevitationHooks.localPlayerSlamming = false;
		LevitationHooks.localHoverY = Double.NaN;
	}
}
