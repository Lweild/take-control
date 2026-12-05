package com.jesse.jessemod.soulbound;

import com.jesse.jessemod.power.WeaponForm;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Stored on the player (the {@code jessemod:weapon_bond} attachment, saved and kept on death):
 * <ul>
 *   <li>{@code generation}: bumped each time a weapon is bound to them (crafted, picked up
 *       unbound, or recalled). Only a stack with this generation is their real weapon.</li>
 *   <li>{@code lastForm}: the form their weapon was last in, so a recalled weapon comes back in it.</li>
 *   <li>{@code kept}: bound weapons set aside at death, handed back on respawn.</li>
 * </ul>
 * Immutable: change it with the {@code with...} methods and set the attachment again.
 */
public record WeaponBond(int generation, WeaponForm lastForm, List<ItemStack> kept) {
	public static final WeaponBond NONE = new WeaponBond(0, WeaponForm.GRIP, List.of());

	public static final Codec<WeaponBond> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("generation", 0).forGetter(WeaponBond::generation),
			WeaponForm.CODEC.optionalFieldOf("last_form", WeaponForm.GRIP).forGetter(WeaponBond::lastForm),
			ItemStack.CODEC.listOf().optionalFieldOf("kept", List.of()).forGetter(WeaponBond::kept)
	).apply(i, WeaponBond::new));

	public WeaponBond {
		kept = List.copyOf(kept);
	}

	public WeaponBond withGeneration(int generation) {
		return new WeaponBond(generation, lastForm, kept);
	}

	public WeaponBond withLastForm(WeaponForm form) {
		return new WeaponBond(generation, form, kept);
	}

	public WeaponBond withKept(List<ItemStack> stacks) {
		return new WeaponBond(generation, lastForm, stacks);
	}
}
