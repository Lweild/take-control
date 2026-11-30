package com.jesse.jessemod.entity.ai;

import com.jesse.jessemod.ability.SeizeAbility;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.UUID;

/** AI goals given to a seized mob. Its own attack goals (melee, bow...) are kept and reused. */
public final class SeizedGoals {
	private SeizedGoals() {}

	public static void install(Mob mob, UUID ownerId, GoalSelector goals, GoalSelector targets) {
		goals.addGoal(1, new FollowOwner(mob, ownerId));

		targets.addGoal(1, new DefendOwner(mob, ownerId));
		targets.addGoal(2, new AssistOwner(mob, ownerId));
		if (mob instanceof PathfinderMob pathfinder) {
			targets.addGoal(3, new HurtByTargetGoal(pathfinder));
		}
		targets.addGoal(4, new NearestAttackableTargetGoal<>(mob, Mob.class, 10, true, false,
				(target, level) -> target instanceof Enemy && !SeizeAbility.areFriendly(mob, target)));
	}

	static Player owner(Mob mob, UUID ownerId) {
		Player player = mob.level().getPlayerByUUID(ownerId);
		return player != null && player.isAlive() && !player.isSpectator() ? player : null;
	}

	/** Stay near the owner when there's nothing to fight; teleport if left far behind. */
	public static final class FollowOwner extends Goal {
		private static final double START_DIST = 6.0;
		private static final double STOP_DIST = 3.0;
		private static final double TELEPORT_DIST = 24.0;

		private final Mob mob;
		private final UUID ownerId;
		private Player owner;
		private int recalcDelay;

		public FollowOwner(Mob mob, UUID ownerId) {
			this.mob = mob;
			this.ownerId = ownerId;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (mob.getTarget() != null) return false;
			owner = owner(mob, ownerId);
			return owner != null && owner.level() == mob.level() && mob.distanceToSqr(owner) > START_DIST * START_DIST;
		}

		@Override
		public boolean canContinueToUse() {
			return owner != null && owner.isAlive() && mob.getTarget() == null
					&& owner.level() == mob.level() && mob.distanceToSqr(owner) > STOP_DIST * STOP_DIST;
		}

		@Override
		public void start() {
			recalcDelay = 0;
		}

		@Override
		public void stop() {
			owner = null;
			mob.getNavigation().stop();
		}

		@Override
		public void tick() {
			mob.getLookControl().setLookAt(owner, 10f, mob.getMaxHeadXRot());
			if (--recalcDelay > 0) return;
			recalcDelay = adjustedTickDelay(10);
			if (mob.distanceToSqr(owner) > TELEPORT_DIST * TELEPORT_DIST) {
				for (int i = 0; i < 10; i++) {
					double x = owner.getX() + mob.getRandom().nextInt(7) - 3;
					double z = owner.getZ() + mob.getRandom().nextInt(7) - 3;
					if (mob.randomTeleport(x, owner.getY(), z, false)) {
						mob.getNavigation().stop();
						return;
					}
				}
			}
			mob.getNavigation().moveTo(owner, 1.2);
		}
	}

	/** Attack whatever just hurt the owner. */
	static final class DefendOwner extends TargetGoal {
		private final UUID ownerId;
		private LivingEntity attacker;
		private int lastTimestamp;

		DefendOwner(Mob mob, UUID ownerId) {
			super(mob, false);
			this.ownerId = ownerId;
			setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player owner = owner(mob, ownerId);
			if (owner == null) return false;
			attacker = owner.getLastHurtByMob();
			int timestamp = owner.getLastHurtByMobTimestamp();
			return timestamp != lastTimestamp && attacker != null && attacker != mob
					&& !SeizeAbility.areFriendly(mob, attacker) && canAttack(attacker, TargetingConditions.DEFAULT);
		}

		@Override
		public void start() {
			mob.setTarget(attacker);
			Player owner = owner(mob, ownerId);
			if (owner != null) lastTimestamp = owner.getLastHurtByMobTimestamp();
			super.start();
		}
	}

	/** Attack whatever the owner just hit. */
	static final class AssistOwner extends TargetGoal {
		private final UUID ownerId;
		private LivingEntity victim;
		private int lastTimestamp;

		AssistOwner(Mob mob, UUID ownerId) {
			super(mob, false);
			this.ownerId = ownerId;
			setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player owner = owner(mob, ownerId);
			if (owner == null) return false;
			victim = owner.getLastHurtMob();
			int timestamp = owner.getLastHurtMobTimestamp();
			return timestamp != lastTimestamp && victim != null && victim != mob
					&& !SeizeAbility.areFriendly(mob, victim) && canAttack(victim, TargetingConditions.DEFAULT);
		}

		@Override
		public void start() {
			mob.setTarget(victim);
			Player owner = owner(mob, ownerId);
			if (owner != null) lastTimestamp = owner.getLastHurtMobTimestamp();
			super.start();
		}
	}
}
