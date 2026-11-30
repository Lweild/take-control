package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.power.WeaponForm;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.UseEffects;

public final class ModItems {
	private ModItems() {}

	private static final ResourceKey<Item> SERVICE_WEAPON_KEY = ResourceKey.create(Registries.ITEM, JesseMod.id("service_weapon"));

	public static final Item SERVICE_WEAPON = Registry.register(BuiltInRegistries.ITEM, SERVICE_WEAPON_KEY,
			new ServiceWeaponItem(new Item.Properties()
					.setId(SERVICE_WEAPON_KEY)
					.stacksTo(1)
					.component(ModComponents.WEAPON_FORM, WeaponForm.GRIP)
					// Right-click aims: no sprinting and a bit slower, like aiming down sights.
					.component(DataComponents.USE_EFFECTS, new UseEffects(false, false, 0.7f))));

	private static final ResourceKey<CreativeModeTab> COMBAT_TAB =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("combat"));

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(COMBAT_TAB).register(output -> output.accept(SERVICE_WEAPON));
	}
}
