package com.jesse.jessemod.power;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * The shapes the Service Weapon can take. Every form draws from the same
 * regenerating ammo pool, but spends it differently.
 *
 * TODO (later): weapon mods (per-form upgrades such as damage, spread, ammo cost).
 */
public enum WeaponForm implements StringRepresentable {
	// Damage notes (a zombie has 20 HP and 2 armor, so a one-shot needs ~20.4+):
	//  - Shatter: 8 x 4 = 32 when every pellet lands (all do at ~3 m), falling off past 4 m to 20% at 16 m
//    (no zombie one-shot at 10 m). 1 shell/s, 4 per magazine: strong burst, modest sustain.
	//  - Spin: lowest per hit AND per second (1.5 x 10 shots/s = 15 DPS; Grip is 30).
	//  - Pierce: 24 through enemies and up to 3 blocks of cover, no falloff. 2 shots per full magazine.
	//  - Charge: 10 direct + a blast per round (3 / 7 / 11-block radius for a 1 / 2 / 3-round shot). 3 rounds per magazine, so one fully
	//    charged shot (3 rounds) uses the whole magazine.
	// Ammo cost and damage are the defaults; players can change them in the config (Mod Menu).
	//       id         mode               ammo       dmg   cooldown range spread pellets color
	GRIP   ("grip",    FireMode.SEMI,      8f,        6.0f,  4,      48,   0.010, 1,      0xFFFFB347),
	SHATTER("shatter", FireMode.SEMI,      25f,       4.0f,  20,     16,   0.080, 8,      0xFFFF7A3D),
	SPIN   ("spin",    FireMode.AUTO,      3.2f,      1.5f,  2,      40,   0.035, 1,      0xFFFFD966),
	PIERCE ("pierce",  FireMode.CHARGED,   50f,       24f,   18,     96,   0.0,   1,      0xFF8FE3FF),
	CHARGE ("charge",  FireMode.CHARGED,   100f / 3f, 10f,   8,      64,   0.0,   1,      0xFFFF5533);

	public static final Codec<WeaponForm> CODEC = StringRepresentable.fromEnum(WeaponForm::values);
	public static final StreamCodec<ByteBuf, WeaponForm> STREAM_CODEC =
			ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], WeaponForm::ordinal);

	public enum FireMode {
		/** One shot per click (holding right-click repeats at the item cooldown). */
		SEMI,
		/** Fires continuously while right-click is held. */
		AUTO,
		/** Hold to charge, release to fire. {@link #cooldown} is the charge time. */
		CHARGED
	}

	private final String id;
	public final FireMode mode;
	/** Ammo spent per shot (per round for Charge). Set from the config (see JesseModConfig). */
	public float ammoCost;
	/** Damage per pellet / per hit. Set from the config (see JesseModConfig). */
	public float damage;
	public final float defaultAmmoCost;
	public final float defaultDamage;
	/** SEMI/AUTO: ticks between shots. CHARGED: ticks of charge needed. */
	public final int cooldown;
	public final double range;
	/** Random cone half-width, roughly in radians. */
	public final double spread;
	public final int pellets;
	/** ARGB colour used for HUD text. */
	public final int color;

	WeaponForm(String id, FireMode mode, float ammoCost, float damage, int cooldown, double range, double spread, int pellets, int color) {
		this.id = id;
		this.mode = mode;
		this.ammoCost = ammoCost;
		this.damage = damage;
		this.defaultAmmoCost = ammoCost;
		this.defaultDamage = damage;
		this.cooldown = cooldown;
		this.range = range;
		this.spread = spread;
		this.pellets = pellets;
		this.color = color;
	}

	public WeaponForm next() {
		return values()[(ordinal() + 1) % values().length];
	}

	public WeaponForm previous() {
		return values()[(ordinal() + values().length - 1) % values().length];
	}

	public Component displayName() {
		return Component.translatable("weapon_form.jessemod." + id);
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
