package com.jesse.jessemod.item;

import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.entity.ChargeRoundEntity;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.Targeting;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.soulbound.Soulbound;
import com.jesse.jessemod.skill.SkillTree;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Server side of the trigger (left mouse button). The client only reports
 * press/release; this decides what each form does with it:
 * <ul>
 *   <li>Grip / Shatter: fire on press, keep firing at the form's rate while held</li>
 *   <li>Spin: fire every couple of ticks while held</li>
 *   <li>Pierce / Charge: charge while held, fire on release</li>
 * </ul>
 * Aiming (right-click, i.e. "using" the item) tightens the spread.
 * <p>
 * Weapon skills change the numbers (damage, ammo, overheating) and, with the ultimate, some
 * behaviour: Grip refunds hits and can ricochet, Shatter fires extra pellets, Spin fires more
 * shots at reduced cost, Pierce fires on click, and Charge rounds have bigger blasts
 * (see {@link SkillTree}).
 */
public final class WeaponFiring {
	private WeaponFiring() {}

	public static void onTrigger(ServerPlayer player, boolean down) {
		PowerState state = PowerManager.get(player);
		ItemStack stack = player.getMainHandItem();
		if (!(stack.getItem() instanceof ServiceWeaponItem) || ShieldAbility.restricts(player)) {
			state.triggerHeld = false;
			return;
		}
		WeaponForm form = ServiceWeaponItem.getForm(stack);
		ServerLevel level = player.level();

		if (down) {
			if (state.triggerHeld) return;
			// Soulbound: someone else's weapon doesn't fire for you.
			if (Soulbound.refuseIfNotOwner(player, stack)) return;
			// A stack can be in a form this player hasn't unlocked (given by someone else, /give...).
			if (Unlocks.refuseIfLocked(player, Unlock.forForm(form))) return;
			state.triggerHeld = true;
			state.triggerTicks = 0;
			state.triggerForm = form;
			switch (SkillTree.fireMode(player, form)) {
				case SEMI -> tryFireSemi(level, player, state, stack, form);
				case AUTO -> tryFireAuto(level, player, state, form);
				case CHARGED -> playAt(player, SoundEvents.BEACON_AMBIENT, 0.5f, 1.6f);
			}
		} else if (state.triggerHeld) {
			state.triggerHeld = false;
			if (SkillTree.fireMode(player, form) == WeaponForm.FireMode.CHARGED && form == state.triggerForm) {
				releaseCharged(level, player, state, stack, form, state.triggerTicks);
			}
		}
	}

	public static void tick(ServerPlayer player, PowerState state) {
		if (state.fireCooldown > 0) state.fireCooldown--;
		if (!state.triggerHeld) return;

		ItemStack stack = player.getMainHandItem();
		if (!(stack.getItem() instanceof ServiceWeaponItem) || ServiceWeaponItem.getForm(stack) != state.triggerForm
				|| !player.isAlive() || ShieldAbility.restricts(player)) {
			state.triggerHeld = false; // swapped item / form / died / shield up: drop the shot
			return;
		}
		WeaponForm form = state.triggerForm;
		ServerLevel level = player.level();
		WeaponForm.FireMode mode = SkillTree.fireMode(player, form);
		// Charged forms only start building charge once the previous shot's recovery is over,
		// so a charge the HUD shows (which mirrors this rule) is never silently dropped.
		if (mode != WeaponForm.FireMode.CHARGED || state.fireCooldown == 0) {
			state.triggerTicks++;
		}

		switch (mode) {
			case SEMI -> tryFireSemi(level, player, state, stack, form);
			case AUTO -> tryFireAuto(level, player, state, form);
			case CHARGED -> chargeFeedback(player, form, state.triggerTicks);
		}
	}

	// ---- Per-mode handling ----------------------------------------------------

	private static void tryFireSemi(ServerLevel level, ServerPlayer player, PowerState state, ItemStack stack, WeaponForm form) {
		if (state.fireCooldown > 0) return;
		float cost = SkillTree.ammoCost(player, form);
		boolean wasOverheated = state.overheated;
		if (!PowerManager.trySpendAmmo(player, state, cost)) {
			state.fireCooldown = SkillTree.fireCooldown(player, form);
			return;
		}
		boolean hit = fireHitscan(level, player, form);
		if (hit && form == WeaponForm.GRIP && SkillTree.hasUltimate(player) && !player.isCreative()) {
			// Grip's ultimate: a shot that hits costs nothing.
			PowerManager.refundAmmo(player, state, cost);
			if (!wasOverheated) state.overheated = false; // this shot emptied it, but it came right back
		}
		if (form == WeaponForm.SHATTER) {
			double next = SkillTree.shatterFireInterval(player) + state.shatterCooldownRemainder;
			state.fireCooldown = (int) Math.round(next);
			state.shatterCooldownRemainder = next - state.fireCooldown;
		} else {
			state.fireCooldown = SkillTree.fireCooldown(player, form);
		}
	}

	private static void tryFireAuto(ServerLevel level, ServerPlayer player, PowerState state, WeaponForm form) {
		if (state.fireCooldown > 0) return;
		state.fireCooldown = SkillTree.fireCooldown(player, form);
		state.shotCredit += SkillTree.shotsPerFire(player, form);
		int shots = (int) state.shotCredit;
		state.shotCredit -= shots;
		for (int i = 0; i < shots; i++) {
			if (!PowerManager.trySpendAmmo(player, state, SkillTree.ammoCost(player, form))) break;
			fireHitscan(level, player, form);
		}
	}

	private static void chargeFeedback(ServerPlayer player, WeaponForm form, int ticks) {
		if (form == WeaponForm.PIERCE && ticks == form.cooldown) {
			playAt(player, SoundEvents.BEACON_POWER_SELECT, 0.6f, 1.9f);
		} else if (form == WeaponForm.CHARGE) {
			int rounds = ServiceWeaponItem.chargeRounds(player, ticks);
			if (rounds > 0 && ServiceWeaponItem.chargeRoundTicks(player, rounds) == ticks) {
				playAt(player, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.4f, 1.2f + 0.25f * rounds);
			}
		}
	}

	private static void releaseCharged(ServerLevel level, ServerPlayer player, PowerState state, ItemStack stack,
									   WeaponForm form, int ticks) {
		if (state.fireCooldown > 0) return;
		// Press/release packets aren't phase-locked to server ticks, so the server can count one
		// tick fewer than the client's HUD did; give that one tick back.
		int effective = ticks + ServiceWeaponItem.CHARGE_TOLERANCE_TICKS;
		float cost = SkillTree.ammoCost(player, form);
		if (form == WeaponForm.PIERCE) {
			if (effective >= form.cooldown && PowerManager.trySpendAmmo(player, state, cost)) {
				fireHitscan(level, player, form);
				state.fireCooldown = ServiceWeaponItem.recoveryTicks(form);
			}
		} else if (form == WeaponForm.CHARGE) {
			int fired = 0;
			int rounds = ServiceWeaponItem.chargeRounds(player, effective);
			for (int i = 0; i < rounds; i++) {
				if (!PowerManager.trySpendAmmo(player, state, cost)) break;
				fired++;
			}
			if (fired > 0) {
				fireCharge(level, player, form, fired);
				state.fireCooldown = ServiceWeaponItem.recoveryTicks(form);
			}
		}
	}

	// ---- Shots ----------------------------------------------------------------

	private static boolean isAiming(Player player) {
		return player.isUsingItem() && player.getUseItem().getItem() instanceof ServiceWeaponItem;
	}

	/** Fires one shot of a hitscan form; true if it hit something. */
	private static boolean fireHitscan(ServerLevel level, ServerPlayer player, WeaponForm form) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		Vec3 muzzle = Hitscan.muzzle(player);
		boolean pierce = form == WeaponForm.PIERCE;
		double spread = SkillTree.spread(player, form) * (isAiming(player) ? PowerConfig.AIM_SPREAD_MULTIPLIER : 1.0);
		int masteryRank = SkillTree.weaponMasteryRank(player);
		float damageMultiplier = SkillTree.weaponDamageMultiplier(player, form);
		float directHitMultiplier = damageMultiplier;
		if (form == WeaponForm.GRIP) directHitMultiplier += SkillTree.gripInitialHitDamageBonus(masteryRank);

		// Sum pellet damage per entity so a Shatter blast lands as one big hit. Headshots count per
		// pellet: only the pellets that hit the head get the bonus.
		Map<Entity, Float> damage = new HashMap<>();
		Map<Entity, Vec3> headshots = new HashMap<>();
		Hitscan.EntityHit gripHit = null;
		int pellets = SkillTree.pellets(player, form);
		List<Vec3> ends = new ArrayList<>(pellets);
		for (int i = 0; i < pellets; i++) {
			Vec3 dir = Hitscan.spread(look, spread, player.getRandom());
			// Pierce: passes through up to 8 entities and 3 blocks of cover.
			Hitscan.Result result = Hitscan.trace(level, player, eye, dir, form.range, pierce ? 8 : 1, pierce ? 3 : 0);
			for (Hitscan.EntityHit hit : result.hits()) {
				float hitMultiplier = directHitMultiplier;
				if (hit.headshot()) hitMultiplier += SkillTree.headshotDamageBonus(form, masteryRank);
				float rangeMultiplier = rangeDamageMultiplier(form, masteryRank, hit.distance());
				damage.merge(hit.entity(), form.damage * hitMultiplier * rangeMultiplier, Float::sum);
				if (hit.headshot()) headshots.putIfAbsent(hit.entity(), hit.point());
				if (form == WeaponForm.GRIP && hit.entity() instanceof LivingEntity) gripHit = hit;
			}
			ends.add(result.end());
		}
		sendShot(level, form, muzzle, ends);
		if (form == WeaponForm.SHATTER) {
			// One muzzle blast per shell, not per pellet.
			level.sendParticles(ParticleTypes.POOF, muzzle.x, muzzle.y, muzzle.z, 4, 0.05, 0.05, 0.05, 0.03);
		}
		double knockback = switch (form) {
			case SHATTER -> 0.15;
			case PIERCE -> 0.5;
			default -> 0.03;
		};
		damage.forEach((target, amount) -> Hitscan.damage(level, player, target, amount, look, knockback));
		if (!headshots.isEmpty()) headshotFeedback(level, player, headshots.values());
		if (gripHit != null) ricochetGrip(level, player, gripHit, form.damage * damageMultiplier, knockback);

		switch (form) {
			case GRIP -> playAt(player, SoundEvents.CROSSBOW_SHOOT, 0.8f, 1.6f + player.getRandom().nextFloat() * 0.15f);
			case SHATTER -> {
				playAt(player, SoundEvents.FIREWORK_ROCKET_BLAST, 1.0f, 0.6f);
				playAt(player, SoundEvents.CROSSBOW_SHOOT, 0.9f, 0.8f);
			}
			case SPIN -> playAt(player, SoundEvents.CROSSBOW_SHOOT, 0.45f, 1.9f + player.getRandom().nextFloat() * 0.1f);
			case PIERCE -> playAt(player, SoundEvents.WARDEN_SONIC_BOOM, 0.35f, 2.0f);
			default -> {}
		}
		return !damage.isEmpty();
	}

	private static void ricochetGrip(ServerLevel level, ServerPlayer player, Hitscan.EntityHit hit, float damage, double knockback) {
		Entity previous = hit.entity();
		Vec3 from = hit.point();
		float chance = SkillTree.gripBounceChance(SkillTree.weaponMasteryRank(player));
		for (; chance > 0f; chance -= 1f) {
			if (chance < 1f && player.getRandom().nextFloat() >= chance) break;
			LivingEntity target = Hitscan.nearestRicochetTarget(level, player, previous, from, SkillTree.GRIP_BOUNCE_RANGE);
			if (target == null) break;
			Vec3 to = target.getBoundingBox().getCenter();
			Hitscan.damage(level, player, target, damage, to.subtract(from), knockback);
			sendShot(level, WeaponForm.GRIP, from, List.of(to));
			previous = target;
			from = to;
		}
	}

	/**
	 * How a hitscan shot looks: a {@code trail} particle every {@code step} blocks from the muzzle,
	 * then {@code impactCount} {@code impact} particles where it ends. One look per form, so you can
	 * tell them apart at a glance: Grip electric sparks, Shatter embers with smoke, Spin a thin
	 * gold tracer, Pierce a white beam ending in blue soul fire. (Charge rounds draw their own trail.)
	 */
	public record ShotLook(ParticleOptions trail, double step, ParticleOptions impact, int impactCount, double impactSpeed) {}

	private static final ShotLook GRIP_LOOK = new ShotLook(ParticleTypes.ELECTRIC_SPARK, 1.4, ParticleTypes.CRIT, 2, 0.1);
	private static final ShotLook SHATTER_LOOK = new ShotLook(ParticleTypes.SMALL_FLAME, 1.8, ParticleTypes.SMOKE, 2, 0.02);
	/** Spin's tracer: small dust in the form's gold. */
	private static final ShotLook SPIN_LOOK = new ShotLook(
			new DustParticleOptions(WeaponForm.SPIN.color & 0xFFFFFF, 0.6f), 1.0, ParticleTypes.WAX_ON, 2, 0.5);
	private static final ShotLook PIERCE_LOOK = new ShotLook(ParticleTypes.END_ROD, 0.5, ParticleTypes.SOUL_FIRE_FLAME, 6, 0.04);

	/** The look of {@code form}'s shots, or null for Charge (its rounds draw themselves). Both sides. */
	public static ShotLook shotLook(WeaponForm form) {
		return switch (form) {
			case GRIP -> GRIP_LOOK;
			case SHATTER -> SHATTER_LOOK;
			case SPIN -> SPIN_LOOK;
			case PIERCE -> PIERCE_LOOK;
			default -> null;
		};
	}

	/** Particles are only sent to players this close to them (vanilla's range for non-forced particles). */
	private static final double SHOT_VIEW_DISTANCE = 32.0;

	/**
	 * One {@link ModPayloads.Shot} per shot (all of a Shatter shell's pellets together) to each player
	 * near its path; their client draws the trail and impact. Sending the particles from here instead
	 * costs a packet per trail point per player: about 40 for one Spin round, 190 for a Pierce beam.
	 */
	private static void sendShot(ServerLevel level, WeaponForm form, Vec3 muzzle, List<Vec3> ends) {
		if (shotLook(form) == null || ends.isEmpty()) return;
		ModPayloads.Shot shot = new ModPayloads.Shot(form, muzzle, List.copyOf(ends));
		double rangeSqr = SHOT_VIEW_DISTANCE * SHOT_VIEW_DISTANCE;
		for (ServerPlayer viewer : level.players()) {
			if (!ServerPlayNetworking.canSend(viewer, ModPayloads.Shot.TYPE)) continue;
			for (Vec3 end : ends) {
				if (Hitscan.distanceSqrToSegment(viewer.position(), muzzle, end) <= rangeSqr) {
					ServerPlayNetworking.send(viewer, shot);
					break;
				}
			}
		}
	}

	/** A burst of sparks on each head hit, and vanilla's arrow "ding" for the shooter only. */
	private static void headshotFeedback(ServerLevel level, ServerPlayer player, java.util.Collection<Vec3> points) {
		for (Vec3 p : points) {
			level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 10, 0.1, 0.1, 0.1, 0.35);
		}
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND, 0f));
	}

	/** Pierce gains damage at long range and Shatter loses damage past its full damage range. */
	private static float rangeDamageMultiplier(WeaponForm form, int masteryRank, double distance) {
		if (form == WeaponForm.PIERCE) return SkillTree.pierceRangeDamageMultiplier(masteryRank, distance);
		if (form != WeaponForm.SHATTER || distance <= PowerConfig.SHATTER_FULL_DAMAGE_RANGE) return 1f;
		double t = (distance - PowerConfig.SHATTER_FULL_DAMAGE_RANGE) / (form.range - PowerConfig.SHATTER_FULL_DAMAGE_RANGE);
		return (float) Math.max(PowerConfig.SHATTER_MIN_FALLOFF, 1.0 - t * (1.0 - PowerConfig.SHATTER_MIN_FALLOFF));
	}

	private static void fireCharge(ServerLevel level, ServerPlayer player, WeaponForm form, int rounds) {
		LivingEntity target = Targeting.findTarget(player, form.range, isAiming(player) ? 8.0 : 15.0);
		Vec3 look = player.getViewVector(1f);
		Vec3 muzzle = Hitscan.muzzle(player);
		float radius = PowerConfig.CHARGE_BLAST_RADIUS[Math.min(rounds, PowerConfig.CHARGE_BLAST_RADIUS.length) - 1]
				* SkillTree.chargeBlastRadiusMultiplier(player);
		float damageMultiplier = SkillTree.weaponDamageMultiplier(player, form);
		for (int i = 0; i < rounds; i++) {
			// Fan multiple rounds out slightly; homing pulls them back together.
			double offset = (i - (rounds - 1) / 2.0) * 0.12;
			Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(offset);
			Vec3 dir = look.add(side).add(0, 0.04 * i, 0).normalize();
			level.addFreshEntity(ChargeRoundEntity.create(level, player, muzzle, dir, target,
					form.damage * damageMultiplier, PowerConfig.CHARGE_BLAST_DAMAGE * damageMultiplier, radius));
		}
		playAt(player, SoundEvents.BLAZE_SHOOT, 0.8f, 1.2f);
	}

	private static void playAt(Player player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
