package com.jesse.jessemod.power;

/**
 * Server-side, per-player mutable state for the weapon and abilities.
 * Lives in a (non-persistent) data attachment on the player, so it resets on
 * death/relog: ammo and energy refill, levitation ends, nothing is held.
 */
public final class PowerState {
	public float ammo;
	public boolean overheated;
	public int ammoRegenDelay;

	public float energy;
	public int energyRegenDelay;

	/** Mirrors the client's levitation phase (the client runs the state machine). */
	public LevitationPhase levitation = LevitationPhase.NONE;
	public int groundedTicks;
	/** {@code tickCount} when levitation last ended: fall damage stays off for a moment after. */
	public int levitationEndTick = -1000;
	/** {@code tickCount} when the last Ground Slam dive ended (landed or not): no damage at all for a moment after. */
	public int slamEndTick = -1000;
	/** {@code tickCount} past which the current dive can't legitimately still be going (see {@code GroundSlamAbility.maxDiveTicks}). */
	public int slamDeadlineTick = -1000;
	/** Where the last Ground Slam went off (null before the first); the gametest checks it against the ring. */
	public net.minecraft.world.phys.Vec3 lastSlamAt;
	/** Where the server saw the player when the dash's last step-up was sent (null: none pending), and the feet height it aims for. */
	public net.minecraft.world.phys.Vec3 dashStepFrom;
	public double dashStepY;

	/** Left mouse button (trigger) state, sent by the client. */
	public boolean triggerHeld;
	public int triggerTicks;
	/** Form the trigger was pulled in; switching forms mid-hold cancels the shot. */
	public WeaponForm triggerForm = WeaponForm.GRIP;
	/** Ticks until the weapon may fire again (own timer, so it never blocks right-click aiming). */
	public int fireCooldown;
	/** Fractional shots carried between AUTO volleys (for a fire rate that isn't whole shots per cycle). */
	public float shotCredit;

	/** Entity ids of the Launch objects currently held (at most {@link PowerConfig#LAUNCH_MAX_HELD}). */
	public final java.util.List<Integer> heldIds = new java.util.ArrayList<>();

	public int evadeCooldown;
	/** Ticks left in the parry window (Sneak + Evade). */
	public int parryTicks;
	/** This parry already blocked something (its second half of energy is paid once). */
	public boolean parryLanded;
	/** Blocks of dash still to travel; > 0 while dashing. */
	public double dashRemaining;
	/** Blocks the dash may still grow by while the key is held (up to the player's Evade distance). */
	public double dashExtra;
	/** The Evade key is still down (until the client's {@code EvadeRelease}): the dash keeps going. */
	public boolean dashHeld;
	/** The dash just finished: send one "stop" velocity so it ends crisply. */
	public boolean dashStopPending;
	public double dashX;
	public double dashZ;

	/** Starts full: {@code ammo} and {@code energy} are the player's maximums (see SkillTree). */
	public PowerState(float ammo, float energy) {
		this.ammo = ammo;
		this.energy = energy;
	}

	/** Throttles the "click" sound when trying to fire an overheated weapon. */
	public int dryFireCooldown;

	// Last values sent to the client, so we only sync on change.
	int lastSentAmmo = Integer.MIN_VALUE;
	int lastSentEnergy = Integer.MIN_VALUE;
	boolean lastSentOverheated;
	int lastSentHeldCount = Integer.MIN_VALUE;

	void markSynced(int ammoQ, int energyQ) {
		lastSentAmmo = ammoQ;
		lastSentEnergy = energyQ;
		lastSentOverheated = overheated;
		lastSentHeldCount = heldIds.size();
	}

	boolean needsSync(int ammoQ, int energyQ) {
		return ammoQ != lastSentAmmo || energyQ != lastSentEnergy
				|| overheated != lastSentOverheated || heldIds.size() != lastSentHeldCount;
	}

	/** Force the next tick to resend everything (e.g. after respawn). */
	public void invalidateSync() {
		lastSentAmmo = Integer.MIN_VALUE;
	}
}
