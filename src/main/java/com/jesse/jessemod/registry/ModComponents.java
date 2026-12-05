package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.soulbound.Binding;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModComponents {
	private ModComponents() {}

	/**
	 * Which form the Service Weapon stack is currently in. Stored on the stack so
	 * both client and server know it (the client needs it to decide whether a
	 * right-click starts "using" the item for Spin/Pierce/Charge).
	 */
	public static final DataComponentType<WeaponForm> WEAPON_FORM = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			JesseMod.id("weapon_form"),
			new DataComponentType.Builder<WeaponForm>()
					.persistent(WeaponForm.CODEC)
					.networkSynchronized(WeaponForm.STREAM_CODEC)
					.build());

	/**
	 * Who a Service Weapon is soulbound to (absent = not bound yet; it binds to the first player
	 * who holds it). Synced so the client can show the owner and refuse a weapon that isn't yours.
	 */
	public static final DataComponentType<Binding> BINDING = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			JesseMod.id("binding"),
			new DataComponentType.Builder<Binding>()
					.persistent(Binding.CODEC)
					.networkSynchronized(Binding.STREAM_CODEC)
					.build());

	public static void init() {}
}
