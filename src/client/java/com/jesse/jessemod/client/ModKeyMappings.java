package com.jesse.jessemod.client;

import com.jesse.jessemod.JesseMod;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** All keybinds live under one "Jesse Powers" category in Controls; every one is rebindable. */
public final class ModKeyMappings {
	private ModKeyMappings() {}

	public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(JesseMod.id("powers"));

	/** Cycle Service Weapon form (hold Sneak to cycle backwards). */
	public static final KeyMapping SWITCH_FORM = register("switch_form", GLFW.GLFW_KEY_Z);
	/** Grab the highlighted block; press again to throw it at the glowing target. */
	public static final KeyMapping LAUNCH = register("launch", GLFW.GLFW_KEY_R);
	/** Drop the held block back where it came from (energy refunded). */
	public static final KeyMapping CANCEL_LAUNCH = register("cancel_launch", GLFW.GLFW_KEY_V);
	/** Take control of the weakened enemy under the crosshair. */
	public static final KeyMapping SEIZE = register("seize", GLFW.GLFW_KEY_G);
	/** Dash toward the held movement direction (forward if none). */
	public static final KeyMapping EVADE = register("evade", GLFW.GLFW_KEY_LEFT_ALT);
	/** Raise a damage-absorbing shield; press again to lower it (refund for the durability left). */
	public static final KeyMapping SHIELD = register("shield", GLFW.GLFW_KEY_H);
	/** Open the skill tree (spend ability points). */
	public static final KeyMapping SKILL_TREE = register("skill_tree", GLFW.GLFW_KEY_K);
	/** Bring the soulbound weapon back if it isn't in your inventory. */
	public static final KeyMapping RECALL = register("recall_weapon", GLFW.GLFW_KEY_B);
	// Firing is left-click and aiming is right-click (with the weapon in the main hand).
	/** While levitating: dive straight down and hit everything around the landing spot. */
	public static final KeyMapping GROUND_SLAM = register("ground_slam", GLFW.GLFW_KEY_C);
	// Levitate has no key of its own: double-press Jump in mid-air.

	private static KeyMapping register(String name, int defaultKey) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.jessemod." + name, defaultKey, CATEGORY));
	}

	public static void init() {}
}
