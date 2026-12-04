package com.jesse.jessemod.client;

import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.LevitationHooks;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Levitate's state machine and physics for the local player.
 * <ol>
 *   <li>Double-press jump in mid-air: RISING while the second press is held, up to 10 blocks.</li>
 *   <li>Release jump (or hit the cap): HOVER at that height for up to 10 s.</li>
 *   <li>Press jump while hovering, or run out of time: DESCEND slowly (no fall damage).</li>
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

		boolean blocked = player.getAbilities().flying || player.getAbilities().mayfly || player.isInWater()
				|| player.isFallFlying() || player.isPassenger() || player.isSpectator() || !player.isAlive();
		if (player.onGround()) mustLand = false;

		boolean locked = !Unlocks.has(player, Unlock.LEVITATE);
		if (phase.active() && (blocked || player.onGround() || locked)) {
			setPhase(LevitationPhase.NONE);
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
			case DESCEND -> {
				// Space toggles slow drift <-> normal fall. Either way there's no fall damage:
				// the server keeps the DESCEND phase (and resets fall distance) until we land.
				if (jumpPressed) normalFall = !normalFall;
			}
		}

		// Gravity is ours to control in every phase except a normal-speed fall.
		LevitationHooks.localPlayerLevitating = phase.active() && !isNormalFall();
		applyPhysics(player);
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
				// Hold the release height, pulling back gently after a dash or a bump.
				target = Math.max(-0.2, Math.min(0.2, (hoverY - y) * 0.3));
				easing = PowerConfig.LEVITATE_HOVER_EASING;
			}
			default -> target = PowerConfig.LEVITATE_DESCEND_SPEED;
		}
		Vec3 v = player.getDeltaMovement();
		player.setDeltaMovement(v.x, v.y + (target - v.y) * easing, v.z);
	}

	private static void setPhase(LevitationPhase next) {
		if (next == phase) return;
		phase = next;
		if (next == LevitationPhase.DESCEND) normalFall = false; // always start the descent slow
		if (next.active()) mustLand = true;
		LevitationHooks.localPlayerLevitating = next.active();
		ClientPlayNetworking.send(new ModPayloads.Levitate(next.ordinal()));
	}

	public static void reset() {
		phase = LevitationPhase.NONE;
		mustLand = false;
		LevitationHooks.localPlayerLevitating = false;
	}
}
