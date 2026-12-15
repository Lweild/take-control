package com.jesse.jessemod.ability;

import com.jesse.jessemod.entity.ai.SeizedGoals;
import com.jesse.jessemod.mixin.MobAccessor;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Seize: take control of a weakened enemy. It heals, stops attacking you and
 * your other allies, follows you, and attacks hostile mobs and whatever hurts
 * you or what you hit. Out of combat it slowly fades and finally dies.
 * <p>
 * The owner is stored in a persistent attachment on the mob, so a seized mob
 * stays loyal across world reloads; its AI is rebuilt whenever it loads.
 */
public final class SeizeAbility {
	private SeizeAbility() {}

	/** Seized mobs currently loaded (dying ones too, until removed): for the ambient particles, the ally count and dismissing. */
	private static final Set<Mob> LOADED_SEIZED = Collections.newSetFromMap(new WeakHashMap<>());

	private static final DustParticleOptions SEIZED_DUST = new DustParticleOptions(0x5FA8FF, 1.0f);

	// ---- Queries --------------------------------------------------------------

	public static UUID getSeizer(Entity entity) {
		return entity.getAttached(ModAttachments.SEIZED_BY);
	}

	/** True if {@code entity} is a mob seized by {@code owner}. */
	public static boolean isAllyOf(Entity entity, Entity owner) {
		if (owner == null) return false;
		UUID seizer = getSeizer(entity);
		return seizer != null && seizer.equals(owner.getUUID());
	}

	/** True if both are on the same seized "team" (same owner, or one is the other's owner). */
	public static boolean areFriendly(Entity a, Entity b) {
		UUID ownerA = getSeizer(a);
		UUID ownerB = getSeizer(b);
		if (ownerA != null && (ownerA.equals(b.getUUID()) || ownerA.equals(ownerB))) return true;
		return ownerB != null && ownerB.equals(a.getUUID());
	}

	/** Mobs that can be seized at all (ignoring health). Shared with the client HUD hint. */
	public static boolean isSeizableType(Entity entity) {
		if (!(entity instanceof Mob mob) || !(entity instanceof Enemy)) return false;
		if (mob instanceof WitherBoss || mob instanceof EnderDragon || mob instanceof Warden || mob instanceof ElderGuardian) {
			return false;
		}
		return mob.isAlive() && getSeizer(mob) == null;
	}

	/**
	 * Is this mob hurt badly enough for {@code player} to seize it? Called by the server when the
	 * key is pressed AND by the client every tick to decide whether to show the "[key] Seize"
	 * prompt, so it may only read data the client also has (health, max health, the player's skills).
	 */
	public static boolean isWeakEnough(Player player, Mob mob) {
		// At or below 10 / 20 / 30% of max by Seize level (e.g. 6 HP for a 20-HP zombie at level 3).
		return mob.getHealth() <= mob.getMaxHealth() * SkillTree.seizeHealthFraction(player);
	}

	// ---- Seizing --------------------------------------------------------------

	public static void trySeize(ServerPlayer player, int entityId) {
		if (Unlocks.refuseIfLocked(player, Unlock.SEIZE) || ShieldAbility.refuseIfShielded(player)) return;
		ServerLevel level = player.level();
		Entity entity = level.getEntity(entityId);
		if (!(entity instanceof Mob mob) || !isSeizableType(mob)) return;
		if (mob.distanceTo(player) > PowerConfig.SEIZE_RANGE || !player.hasLineOfSight(mob)) return;

		if (!isWeakEnough(player, mob)) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.seize_too_strong").withStyle(ChatFormatting.RED));
			return;
		}
		// Brain-driven mobs (piglins, hoglins, breezes...) don't use goal-based targeting,
		// so swapping their target goals wouldn't change sides. Leave them out.
		if (((MobAccessor) mob).jessemod$getTargetSelector().getAvailableGoals().isEmpty()) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.seize_resists").withStyle(ChatFormatting.RED));
			return;
		}
		if (countAllies(player, player.getBoundingBox().inflate(96)) >= PowerConfig.SEIZE_MAX_ALLIES) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.seize_limit", PowerConfig.SEIZE_MAX_ALLIES).withStyle(ChatFormatting.RED));
			return;
		}
		PowerState state = PowerManager.get(player);
		if (!PowerManager.trySpendEnergy(player, state, PowerConfig.SEIZE_COST)) return;

		mob.setAttached(ModAttachments.SEIZED_BY, player.getUUID());
		mob.setHealth(mob.getMaxHealth());
		mob.setTarget(null);
		mob.setPersistenceRequired();
		applySeizedAi(mob, player.getUUID());
		LOADED_SEIZED.add(mob);

		level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(),
				40, 0.4, mob.getBbHeight() * 0.4, 0.4, 0.05);
		level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 0.6f, 1.6f);
		player.sendOverlayMessage(Component.translatable("message.jessemod.seized", mob.getDisplayName()).withStyle(ChatFormatting.AQUA));
	}

	/**
	 * {@code player}'s seized mobs in their level whose box touches {@code area}, dying ones included
	 * (what an entity search of the area finds), counted from the loaded set instead of searching.
	 */
	private static int countAllies(ServerPlayer player, AABB area) {
		int count = 0;
		for (Mob mob : LOADED_SEIZED) {
			if (!mob.isRemoved() && mob.level() == player.level() && mob.getBoundingBox().intersects(area) && isAllyOf(mob, player)) {
				count++;
			}
		}
		return count;
	}

	/** Replace the mob's targeting with "fight for the owner" goals. */
	public static void applySeizedAi(Mob mob, UUID owner) {
		MobAccessor access = (MobAccessor) mob;
		access.jessemod$getTargetSelector().removeAllGoals(goal -> true);
		access.jessemod$getGoalSelector().removeAllGoals(goal -> goal instanceof SeizedGoals.FollowOwner);
		SeizedGoals.install(mob, owner, access.jessemod$getGoalSelector(), access.jessemod$getTargetSelector());
	}

	// ---- Lifecycle hooks (wired in JesseMod) -----------------------------------

	public static void onEntityLoad(Entity entity) {
		if (entity instanceof Mob mob) {
			UUID owner = getSeizer(mob);
			if (owner != null) {
				applySeizedAi(mob, owner);
				LOADED_SEIZED.add(mob);
			}
		}
	}

	/**
	 * Makes every loaded ally of {@code player} vanish in a puff (no loot: it was already beaten),
	 * e.g. when Seize gets locked. Returns how many went. Allies in unloaded chunks are left alone.
	 */
	public static int dismissAllies(ServerPlayer player) {
		int count = 0;
		for (Mob mob : LOADED_SEIZED.toArray(new Mob[0])) {
			if (mob.isRemoved() || !mob.isAlive() || !isAllyOf(mob, player) || !(mob.level() instanceof ServerLevel level)) continue;
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(),
					30, 0.4, mob.getBbHeight() * 0.4, 0.4, 0.05);
			mob.discard();
			LOADED_SEIZED.remove(mob);
			count++;
		}
		return count;
	}

	public static void onEntityUnload(Entity entity) {
		if (entity instanceof Mob mob) LOADED_SEIZED.remove(mob);
	}

	/**
	 * Per level tick: faint motes around seized mobs (every 8 ticks), and once a second
	 * the out-of-combat decay. (They also glow blue, client-side: see the client glow mixins.)
	 */
	public static void tickVisuals(ServerLevel level) {
		boolean motes = level.getGameTime() % 8 == 0;
		boolean decay = level.getGameTime() % 20 == 0;
		if (!motes && !decay) return;
		for (Mob mob : LOADED_SEIZED.toArray(new Mob[0])) {
			if (mob.isRemoved()) {
				LOADED_SEIZED.remove(mob);
				continue;
			}
			// A dying mob stays listed until it's removed (the ally count includes it), but has no motes or decay.
			if (!mob.isAlive()) continue;
			if (mob.level() != level) continue;
			if (motes) {
				level.sendParticles(SEIZED_DUST, mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, mob.getZ(),
						2, mob.getBbWidth() * 0.4, mob.getBbHeight() * 0.3, mob.getBbWidth() * 0.4, 0.0);
			}
			if (decay && !isInCombat(mob)) {
				decay(level, mob);
			}
		}
	}

	/**
	 * In combat = it has a living target, or it hit something / got hit within the timeout.
	 * The timestamps are vanilla's (set by melee hits, arrows hitting, and any living attacker),
	 * counted in the mob's own {@code tickCount}.
	 */
	public static boolean isInCombat(Mob mob) {
		if (mob.getTarget() != null && mob.getTarget().isAlive()) return true;
		int since = Math.min(mob.tickCount - mob.getLastHurtMobTimestamp(), mob.tickCount - mob.getLastHurtByMobTimestamp());
		return since < PowerConfig.SEIZE_COMBAT_TIMEOUT_TICKS;
	}

	/**
	 * One second of fading: drain health directly (no hurt flash/sound, and it doesn't count
	 * as being "hit", so it can't keep the mob in combat). The final step kills it normally.
	 */
	private static void decay(ServerLevel level, Mob mob) {
		float loss = mob.getMaxHealth() * PowerConfig.SEIZE_DECAY_PER_SECOND;
		if (loss <= 0f) return;
		if (mob.getHealth() - loss <= 0f) {
			mob.kill(level);
			return;
		}
		mob.setHealth(mob.getHealth() - loss);
		level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + mob.getBbHeight() * 0.8, mob.getZ(),
				3, mob.getBbWidth() * 0.3, mob.getBbHeight() * 0.2, mob.getBbWidth() * 0.3, 0.01);
	}
}
