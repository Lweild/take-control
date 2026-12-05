package com.jesse.jessemod.entity;

import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.registry.ModDamageTypes;
import com.jesse.jessemod.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Charge-form round: a slow, lightly homing grenade that explodes on contact.
 * The explosion never breaks blocks and never hurts its shooter or their allies.
 */
public class ChargeRoundEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_OWNER =
			SynchedEntityData.defineId(ChargeRoundEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET =
			SynchedEntityData.defineId(ChargeRoundEntity.class, EntityDataSerializers.INT);
	/** Blocks per tick; synced so the client's homing matches the server's (Charge's ultimate makes it 6x faster). */
	private static final EntityDataAccessor<Float> DATA_SPEED =
			SynchedEntityData.defineId(ChargeRoundEntity.class, EntityDataSerializers.FLOAT);

	private static final float BASE_SPEED = 1.5f;
	private static final double HOMING = 0.12;
	/** Lifetime at the base speed; faster rounds live shorter, so the range stays the same. */
	private static final int MAX_LIFE = 80;

	private float directDamage = 10f;
	/** Blast damage at the centre (falls off to a quarter at the edge). */
	private float blastDamage = PowerConfig.CHARGE_BLAST_DAMAGE;
	/** Blast radius in blocks (depends on how many rounds the shot fired). */
	private float blastRadius = 3f;
	private int life;

	public ChargeRoundEntity(EntityType<? extends ChargeRoundEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/** {@code speedMultiplier}: how many times faster than normal it flies (1 normally). */
	public static ChargeRoundEntity create(Level level, Player owner, Vec3 pos, Vec3 dir, LivingEntity target,
										   float damage, float blastDamage, float blastRadius, float speedMultiplier) {
		ChargeRoundEntity e = new ChargeRoundEntity(ModEntities.CHARGE_ROUND, level);
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_TARGET, target == null ? -1 : target.getId());
		e.entityData.set(DATA_SPEED, BASE_SPEED * speedMultiplier);
		e.directDamage = damage;
		e.blastDamage = blastDamage;
		e.blastRadius = blastRadius;
		e.setPos(pos);
		e.setDeltaMovement(dir.normalize().scale(BASE_SPEED * speedMultiplier));
		return e;
	}

	private double speed() {
		return entityData.get(DATA_SPEED);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_OWNER, -1);
		builder.define(DATA_TARGET, -1);
		builder.define(DATA_SPEED, BASE_SPEED);
	}

	@Override
	public void tick() {
		super.tick();
		life++;
		Level level = level();
		Entity owner = level.getEntity(entityData.get(DATA_OWNER));
		Vec3 vel = getDeltaMovement();

		Entity target = level.getEntity(entityData.get(DATA_TARGET));
		if (target != null && target.isAlive() && life > 2) {
			Vec3 desired = target.getBoundingBox().getCenter().subtract(position()).normalize().scale(speed());
			vel = vel.add(desired.subtract(vel).scale(HOMING)).normalize().scale(speed());
		}

		Vec3 start = position();
		Vec3 end = start.add(vel);

		if (level instanceof ServerLevel serverLevel) {
			BlockHitResult blockHit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
			Vec3 hitEnd = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
			EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(this, start, hitEnd,
					getBoundingBox().expandTowards(vel).inflate(1.0),
					e -> owner != null && Hitscan.canHit(owner, e), start.distanceToSqr(hitEnd) + 1.0);
			if (entityHit != null) {
				Entity victim = entityHit.getEntity();
				if (owner instanceof Player player) {
					victim.invulnerableTime = 0;
					victim.hurtServer(serverLevel, ModDamageTypes.weapon(serverLevel, player), directDamage);
					// Otherwise the hit's immunity frames swallow most of the blast landing this same tick.
					victim.invulnerableTime = 0;
				}
				explode(serverLevel, entityHit.getLocation(), owner);
				return;
			}
			if (blockHit.getType() != HitResult.Type.MISS || life > MAX_LIFE * BASE_SPEED / speed()) {
				explode(serverLevel, hitEnd, owner);
				return;
			}
		} else {
			level.addParticle(ParticleTypes.FLAME, start.x, start.y, start.z, 0, 0, 0);
			level.addParticle(ParticleTypes.SMOKE, start.x, start.y, start.z, 0, 0.01, 0);
		}

		setDeltaMovement(vel);
		setPos(end);
	}

	private void explode(ServerLevel level, Vec3 at, Entity owner) {
		DamageSource source = level.damageSources().explosion(this, owner);
		// Vanilla reaches entities within 2 x power, so power = radius / 2. Damage is ours (see below).
		level.explode(this, source, new SparingCalculator(owner, blastDamage), at.x, at.y, at.z, blastRadius / 2f, false, Level.ExplosionInteraction.NONE);
		if (blastRadius > 4f) {
			// Vanilla shows one puff whatever the size; scatter more so a big blast looks big.
			level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, (int) (blastRadius * 2),
					blastRadius * 0.3, blastRadius * 0.15, blastRadius * 0.3, 0.0);
		}
		discard();
	}

	/**
	 * Explosion rules: no block damage; the shooter, their seized allies and dropped items/XP
	 * (loot from the first round's kills) are unharmed; damage falls off linearly from
	 * {@code centerDamage} ({@link PowerConfig#CHARGE_BLAST_DAMAGE} with the shooter's weapon
	 * skills) at the centre to a quarter of it at the edge.
	 */
	private static final class SparingCalculator extends ExplosionDamageCalculator {
		private final Entity owner;
		private final float centerDamage;

		SparingCalculator(Entity owner, float centerDamage) {
			this.owner = owner;
			this.centerDamage = centerDamage;
		}

		@Override
		public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
			if (owner != null && (entity == owner || SeizeAbility.isAllyOf(entity, owner))) {
				return false;
			}
			if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) return false;
			return super.shouldDamageEntity(explosion, entity);
		}

		@Override
		public float getEntityDamageAmount(Explosion explosion, Entity entity, float seenPercent) {
			double reach = explosion.radius() * 2.0;
			double f = Math.min(1.0, entity.getBoundingBox().getCenter().distanceTo(explosion.center()) / reach);
			return (float) (centerDamage * seenPercent * (1.0 - 0.75 * f));
		}

		@Override
		public float getKnockbackMultiplier(Entity entity) {
			return owner != null && entity == owner ? 0f : super.getKnockbackMultiplier(entity);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
