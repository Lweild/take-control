package com.jesse.jessemod.entity;

import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.registry.ModDamageTypes;
import com.jesse.jessemod.registry.ModEntities;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Charge-form round: a slow, lightly homing grenade that explodes on contact. It has no model;
 * the client draws a thick glowing trail of particles instead.
 * The explosion never breaks blocks and never hurts its shooter or their allies.
 */
public class ChargeRoundEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_OWNER =
			SynchedEntityData.defineId(ChargeRoundEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET =
			SynchedEntityData.defineId(ChargeRoundEntity.class, EntityDataSerializers.INT);

	/** Blocks per tick. */
	private static final double SPEED = 1.5;
	private static final double HOMING = 0.12;
	private static final int MAX_LIFE = 80;
	/** Half the round's width: contact is the first touch of its 0.3 box, not of its centre line. */
	private static final double RADIUS = 0.15;

	/** The round has no model (NoopRenderer): it's drawn entirely by this trail. */
	private static final DustParticleOptions CORE = new DustParticleOptions(0xFF5533, 1.8f);
	private static final DustParticleOptions GLOW = new DustParticleOptions(0xFFC040, 1.0f);
	/** A thinner core for the stretch near the shooter, where full-size dust fills the view. */
	private static final DustParticleOptions CORE_NEAR = new DustParticleOptions(0xFF5533, 0.6f);
	/** Points per 1.5 blocks of path (one tick's move), so the line has no gaps. */
	private static final int TRAIL_STEPS = 5;
	private static final double TRAIL_SPACING = SPEED / TRAIL_STEPS;
	/** A jump longer than this (a teleport) isn't bridged with trail. */
	private static final double MAX_GAP = 12.0;
	/** Long enough that the core line never fades in flight; it's removed when the round is. */
	private static final int TRAIL_LIFETIME = MAX_LIFE + 40;
	/** Within 2 blocks of the shooter's eyes trail points fade normally; out to 6 they're kept but thin. */
	private static final double FADE_DISTANCE_SQR = 2.0 * 2.0;
	private static final double THIN_DISTANCE_SQR = 6.0 * 6.0;

	/** Client: removers for this round's core trail, so the whole line stays until it detonates. */
	private final List<Runnable> trail = new ArrayList<>();
	/** Client: where the trail drawn so far ends. Server position updates can move the round past it. */
	private Vec3 trailEnd;
	private int trailCount;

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

	public static ChargeRoundEntity create(Level level, Player owner, Vec3 pos, Vec3 dir, LivingEntity target,
										   float damage, float blastDamage, float blastRadius) {
		ChargeRoundEntity e = new ChargeRoundEntity(ModEntities.CHARGE_ROUND, level);
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_TARGET, target == null ? -1 : target.getId());
		e.directDamage = damage;
		e.blastDamage = blastDamage;
		e.blastRadius = blastRadius;
		e.setPos(pos);
		e.setDeltaMovement(dir.normalize().scale(SPEED));
		return e;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_OWNER, -1);
		builder.define(DATA_TARGET, -1);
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
			Vec3 toTarget = target.getBoundingBox().getCenter().subtract(position());
			// Only steer toward a target still ahead: one it has passed (or grazed without touching)
			// would swing the round round in a loop that reads as a ricochet.
			if (toTarget.dot(vel) > 0) {
				Vec3 desired = toTarget.normalize().scale(SPEED);
				vel = vel.add(desired.subtract(vel).scale(HOMING)).normalize().scale(SPEED);
			}
		}

		Vec3 start = position();
		Vec3 end = start.add(vel);
		setDeltaMovement(vel);
		Contact contact = findContact(level, owner, start, end);

		if (level instanceof ServerLevel serverLevel) {
			if (contact != null) {
				Entity victim = contact.entity();
				if (victim != null && owner instanceof Player player && Hitscan.canHit(player, victim)) {
					victim.invulnerableTime = 0;
					victim.hurtServer(serverLevel, ModDamageTypes.weapon(serverLevel, player), directDamage);
					// Otherwise the hit's immunity frames swallow most of the blast landing this same tick.
					victim.invulnerableTime = 0;
				}
				explode(serverLevel, contact.point(), owner);
				return;
			}
			if (life > MAX_LIFE) {
				explode(serverLevel, end, owner);
				return;
			}
		} else if (contact != null) {
			// Client: stop at the surface and wait for the server's detonation to remove the round.
			// Predicting past it would draw the trail into the wall/mob, and the next server position
			// (a tick behind) would pull it back out: a visible bounce.
			setPos(contact.point());
			return;
		}

		setPos(end);
	}

	/**
	 * First thing the round touches moving {@code start} to {@code end}: a collidable block or an
	 * entity it {@linkplain #collidesWith collides with}, whichever comes first. The round's own width
	 * counts, and a box the round already starts inside is a contact at {@code start} (vanilla's clip
	 * misses those, letting the round fly on through). The entity is {@code null} for a block.
	 * Shared by both sides, so the client stops the round exactly where the server detonates it.
	 */
	private Contact findContact(Level level, Entity owner, Vec3 start, Vec3 end) {
		BlockHitResult blockHit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
		Vec3 reach = hitBlock ? blockHit.getLocation() : end;
		Entity best = null;
		Vec3 bestPoint = null;
		double bestDist = Double.MAX_VALUE;
		if (owner != null) {
			for (Entity e : level.getEntities(this, new AABB(start, reach).inflate(RADIUS + 1.0), e -> collidesWith(owner, e))) {
				AABB box = e.getBoundingBox().inflate(RADIUS + e.getPickRadius());
				Vec3 point = box.contains(start) ? start : box.clip(start, reach).orElse(null);
				if (point == null) continue;
				double dist = start.distanceToSqr(point);
				if (dist < bestDist) {
					best = e;
					bestPoint = point;
					bestDist = dist;
				}
			}
		}
		if (best != null) return new Contact(best, bestPoint);
		return hitBlock ? new Contact(null, reach) : null;
	}

	/**
	 * Does the round stop at {@code e}? Everything an aimed shot can hit ({@link Hitscan#canHit}:
	 * mobs, players you may harm, your own seized mobs, armor stands, boats, minecarts, item frames...),
	 * plus other players' Launch objects, which take no damage but are solid. Never the shooter, the
	 * shooter's own Launch objects (they float right in front of the muzzle) or other Charge rounds.
	 */
	private static boolean collidesWith(Entity owner, Entity e) {
		if (e instanceof LaunchedBlockEntity launched) {
			return launched.isAlive() && launched.getOwnerId() != owner.getId();
		}
		return Hitscan.canHit(owner, e);
	}

	/** Where the round touched something; {@code entity} is {@code null} for a block. */
	private record Contact(Entity entity, Vec3 point) {
	}

	/** Explosions (its own siblings' included) must not push the round: it would fly back at full speed. */
	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	/** Nothing pushes the round off its line; only its homing steers it. */
	@Override
	public void push(double x, double y, double z) {
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	/**
	 * Client, once per client tick (from {@code END_CLIENT_TICK}, not the entity's own tick):
	 * a dense glowing line from where the last call's line ended to where the round is now,
	 * plus a smoke tail and the odd spark. Driven from outside because performance mods (Entity
	 * Culling's tick culling) stop ticking an entity they think can't be seen, and this one has
	 * no model; its position still arrives from the server every tick, so the line keeps up.
	 */
	public void clientTrailTick() {
		Level level = level();
		Entity owner = level.getEntity(entityData.get(DATA_OWNER));
		Vec3 now = position();
		Vec3 from = trailEnd != null && trailEnd.distanceTo(now) <= MAX_GAP ? trailEnd : now;
		Vec3 path = now.subtract(from);
		int steps = (int) Math.ceil(path.length() / TRAIL_SPACING);
		for (int i = 0; i < steps; i++) {
			Vec3 p = from.add(path.scale(i / (double) steps));
			addTrailPoint(level, p, owner, trailCount++ % 2 == 0);
			level.addParticle(ParticleTypes.FLAME, true, true, p.x + jitter(0.06), p.y + jitter(0.06), p.z + jitter(0.06),
					jitter(0.01), jitter(0.01), jitter(0.01));
		}
		trailEnd = now;
		level.addParticle(GLOW, true, true, now.x, now.y, now.z, 0, 0, 0);
		level.addParticle(ParticleTypes.LARGE_SMOKE, now.x, now.y, now.z, 0, 0.01, 0);
		if (trailCount % 4 < 2) {
			level.addParticle(ParticleTypes.ELECTRIC_SPARK, true, true, now.x, now.y, now.z, jitter(0.2), jitter(0.2), jitter(0.2));
		}
	}

	/**
	 * A core-trail point that lives until the round goes, with a glowing flame on every other one
	 * so the line still shows at night (dust is lit by the world). Near the shooter the line is
	 * thin and flameless (full-size, it fills the first-person view with big squares), and the
	 * first couple of blocks fade normally.
	 */
	private void addTrailPoint(Level level, Vec3 p, Entity owner, boolean flame) {
		TrailParticles.Spawner spawner = TrailParticles.spawner;
		double distSqr = owner == null ? Double.MAX_VALUE : owner.getEyePosition().distanceToSqr(p);
		if (spawner == null || distSqr <= FADE_DISTANCE_SQR) {
			level.addParticle(CORE_NEAR, true, true, p.x, p.y, p.z, 0, 0, 0);
			return;
		}
		if (distSqr <= THIN_DISTANCE_SQR) {
			keepParticle(spawner, CORE_NEAR, p);
			return;
		}
		keepParticle(spawner, CORE, p);
		if (flame) keepParticle(spawner, ParticleTypes.FLAME, p);
	}

	private void keepParticle(TrailParticles.Spawner spawner, net.minecraft.core.particles.ParticleOptions particle, Vec3 p) {
		Runnable remover = spawner.spawn(particle, p.x, p.y, p.z, TRAIL_LIFETIME);
		if (remover != null) trail.add(remover);
	}

	/** Client: the round has detonated (or left view), so the trail it drew goes with it. */
	@Override
	public void onClientRemoval() {
		super.onClientRemoval();
		trail.forEach(Runnable::run);
		trail.clear();
	}

	/** Client: how many core-trail points are alive right now (for the gametest). */
	public int trailPoints() {
		return trail.size();
	}

	private double jitter(double size) {
		return (random.nextDouble() - 0.5) * 2.0 * size;
	}

	private void explode(ServerLevel level, Vec3 at, Entity owner) {
		// The client's trail ends where it last saw the round; close the gap to the blast point.
		Vec3 from = position();
		Vec3 gap = at.subtract(from);
		for (int i = 0; i <= TRAIL_STEPS; i++) {
			Vec3 p = from.add(gap.scale(i / (double) TRAIL_STEPS));
			level.sendParticles(CORE, true, true, p.x, p.y, p.z, 1, 0, 0, 0, 0);
		}
		blast(level, this, owner, at, blastDamage, blastRadius);
		// A burst of fire filling the blast, so its size reads at a glance.
		level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, (int) (blastRadius * 8),
				blastRadius * 0.35, blastRadius * 0.2, blastRadius * 0.35, 0.08);
		level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, (int) (blastRadius * 2),
				blastRadius * 0.25, 0.2, blastRadius * 0.25, 0.0);
		if (blastRadius > 4f) {
			// Vanilla shows one puff whatever the size; scatter more so a big blast looks big.
			level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, (int) (blastRadius * 2),
					blastRadius * 0.3, blastRadius * 0.15, blastRadius * 0.3, 0.0);
		}
		discard();
	}

	/**
	 * A Charge blast at {@code at}, without the round's own fire burst: no block damage and no fire
	 * (whatever the gamerules say), the {@link SparingCalculator} rules (spares {@code owner}, their
	 * seized mobs, dropped items and XP; {@code centerDamage} at the centre falling off to a quarter at
	 * {@code radius}). Vanilla's small explosion puff and sound. Shared with thrown TNT
	 * ({@link LaunchedBlockEntity}), which goes off like one Charge round.
	 */
	public static void blast(ServerLevel level, Entity source, Entity owner, Vec3 at, float centerDamage, float radius) {
		blast(level, source, owner, at, centerDamage, radius, false);
	}

	static void blast(ServerLevel level, Entity source, Entity owner, Vec3 at, float centerDamage, float radius,
					  boolean doubleHit) {
		DamageSource damageSource = level.damageSources().explosion(source, owner);
		SparingCalculator calculator = new SparingCalculator(owner, centerDamage, doubleHit);
		// Vanilla reaches entities within 2 x power, so power = radius / 2. Damage is ours (see below).
		level.explode(source, damageSource, calculator, at.x, at.y, at.z, radius / 2f,
				false, Level.ExplosionInteraction.NONE);
		calculator.applySecondHits(level, damageSource);
	}

	/**
	 * Centre damage of one Charge round's blast fired by {@code owner}: {@link PowerConfig#CHARGE_BLAST_DAMAGE}
	 * with everything that scales Charge damage (as in {@code WeaponFiring.fireCharge}); the bare config value
	 * without an owner.
	 */
	public static float blastCenterDamage(Player owner) {
		return owner == null ? PowerConfig.CHARGE_BLAST_DAMAGE
				: PowerConfig.CHARGE_BLAST_DAMAGE * SkillTree.weaponDamageMultiplier(owner, WeaponForm.CHARGE);
	}

	/**
	 * Blast radius of a one-round Charge shot by {@code owner}: {@code CHARGE_BLAST_RADIUS[0]}, doubled by
	 * the Charge ultimate like every Charge round's (as in {@code WeaponFiring.fireCharge}).
	 */
	public static float singleRoundBlastRadius(Player owner) {
		float radius = PowerConfig.CHARGE_BLAST_RADIUS[0];
		return owner == null ? radius : radius * SkillTree.chargeBlastRadiusMultiplier(owner);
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
		/** Only thrown TNT can roll a second hit. Cache the damage vanilla used for each blast victim. */
		private final List<BlastHit> secondHits;

		SparingCalculator(Entity owner, float centerDamage, boolean doubleHit) {
			this.owner = owner;
			this.centerDamage = centerDamage;
			this.secondHits = doubleHit ? new ArrayList<>() : null;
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
			float amount = (float) (centerDamage * seenPercent * (1.0 - 0.75 * f));
			if (secondHits != null && amount > 0f && entity.isAlive()) {
				// ServerExplosion calls this after its target checks, directly before the first hurtServer.
				entity.invulnerableTime = 0;
				secondHits.add(new BlastHit(entity, amount));
			}
			return amount;
		}

		void applySecondHits(ServerLevel level, DamageSource source) {
			if (secondHits == null) return;
			for (BlastHit hit : secondHits) {
				if (hit.target().isAlive()) {
					LaunchDamage.hitIgnoringCooldown(level, hit.target(), source, hit.amount());
				}
			}
		}

		@Override
		public float getKnockbackMultiplier(Entity entity) {
			return owner != null && entity == owner ? 0f : super.getKnockbackMultiplier(entity);
		}
	}

	private record BlastHit(Entity target, float amount) {}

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
