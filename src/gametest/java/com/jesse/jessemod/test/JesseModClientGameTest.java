package com.jesse.jessemod.test;

import com.jesse.jessemod.ability.EvadeAbility;
import com.jesse.jessemod.ability.GroundSlamAbility;
import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.LevitateAbility;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.client.ClientAbilityController;
import com.jesse.jessemod.client.ClientFormWheel;
import com.jesse.jessemod.client.ClientLevitation;
import com.jesse.jessemod.client.ClientPowerState;
import com.jesse.jessemod.client.HudEditorScreen;
import com.jesse.jessemod.client.HudLayout;
import com.jesse.jessemod.client.HudRegressionChecks;
import com.jesse.jessemod.client.ModKeyMappings;
import com.jesse.jessemod.client.SkillTreeScreen;
import com.jesse.jessemod.client.config.JesseModConfigScreen;
import com.jesse.jessemod.config.JesseModConfig;
import com.jesse.jessemod.entity.LaunchDamage;
import com.jesse.jessemod.entity.ChargeRoundEntity;
import com.jesse.jessemod.entity.LaunchedBlockEntity;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.item.WeaponFiring;
import com.jesse.jessemod.mixin.AbstractArrowAccessor;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.registry.ModComponents;
import com.jesse.jessemod.registry.ModEntities;
import com.jesse.jessemod.soulbound.Binding;
import com.jesse.jessemod.soulbound.Soulbound;
import com.jesse.jessemod.registry.ModItems;
import com.jesse.jessemod.skill.SkillData;
import com.jesse.jessemod.skill.SkillManager;
import com.jesse.jessemod.skill.SkillNode;
import com.jesse.jessemod.skill.SkillTree;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * End-to-end check of every power, driven through the real inputs:
 * keypress / mouse -> client logic -> packet -> server logic -> world state.
 * Run with {@code ./gradlew runClientGameTest}; screenshots land in
 * build/run/clientGameTest/screenshots.
 *
 * <p>Run only some tests with {@code -Ptests=launch,shield} (the {@code jessemod.tests} system
 * property): names and groups are in {@link #tests()} and {@link #GROUPS}. Every test starts from
 * {@link #resetBetweenTests}, so any subset runs the same as it does in the full run.
 */
public class JesseModClientGameTest implements FabricClientGameTest {
	private TestServerContext server;
	private BlockPos base;

	private interface Test {
		void run(ClientGameTestContext ctx);
	}

	/** Every test, in the order the full run uses. */
	private Map<String, Test> tests() {
		Map<String, Test> tests = new LinkedHashMap<>();
		tests.put("locks", this::testLocks); // needs a fresh player: nothing unlocked yet
		tests.put("skilltree", this::testSkillTree);
		tests.put("buypoints", this::testBuySkillPoints);
		tests.put("mastery", this::testMastery);
		tests.put("masterykills", this::testMasteryKills);
		tests.put("masteryranks", this::testMasteryRanks);
		tests.put("firing", this::testFiringAndAiming);
		tests.put("formwheel", this::testFormWheel);
		tests.put("formdamage", this::testFormDamage);
		tests.put("chargecontact", this::testChargeContact);
		tests.put("headshots", this::testHeadshots);
		tests.put("weaponmastery", this::testWeaponMastery);
		tests.put("launch", this::testLaunch);
		tests.put("launchmastery", this::testLaunchMastery);
		tests.put("tridentcatch", this::testTridentCatch);
		tests.put("tntcatch", this::testTntCatch);
		tests.put("seize", this::testSeize);
		tests.put("evade", this::testEvade);
		tests.put("shield", this::testShield);
		tests.put("stasisfield", this::testStasisField);
		tests.put("evadestep", this::testEvadeStepUp);
		tests.put("levitate", this::testLevitate);
		tests.put("levitatewater", this::testLevitateFromWater);
		tests.put("slam", this::testSlamAccuracy);
		tests.put("hoverhit", this::testHoverHit);
		tests.put("slaminvuln", this::testSlamInvulnerable);
		tests.put("slammastery", this::testSlamMastery);
		tests.put("soulbound", this::testSoulbound); // late: it dies and respawns
		tests.put("hud", this::testHudScreens);
		tests.put("hudeditor", this::testHudEditor);
		tests.put("parrytransfer", this::testParryTransfer);
		return tests;
	}

	/** Shorthands for several tests at once. */
	private static final Map<String, List<String>> GROUPS = Map.of(
			"skills", List.of("locks", "skilltree", "buypoints", "mastery", "masterykills", "masteryranks"),
			"weapon", List.of("firing", "formwheel", "formdamage", "chargecontact", "headshots", "weaponmastery"),
			"abilities", List.of("launch", "launchmastery", "tridentcatch", "tntcatch", "seize", "evade", "evadestep", "shield", "stasisfield",
					"levitate", "levitatewater", "slam", "hoverhit", "slaminvuln", "slammastery", "parrytransfer"));

	/** The tests named by {@code -Ptests=...}, or all of them; unknown names fail before the world loads. */
	private Set<String> selectedTests(Set<String> known) {
		String property = System.getProperty("jessemod.tests", "").trim();
		if (property.isEmpty() || property.equalsIgnoreCase("all")) return known;
		Set<String> selected = new HashSet<>();
		for (String raw : property.split("[,\\s]+")) {
			String name = raw.trim().toLowerCase(Locale.ROOT);
			if (name.isEmpty()) continue;
			if (GROUPS.containsKey(name)) selected.addAll(GROUPS.get(name));
			else if (known.contains(name)) selected.add(name);
			else throw new AssertionError("[jessemod] unknown test '" + raw + "' in -Ptests; tests: "
					+ String.join(", ", known) + "; groups: " + String.join(", ", new TreeSet<>(GROUPS.keySet())));
		}
		return selected;
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		Map<String, Test> tests = tests();
		Set<String> selected = selectedTests(tests.keySet());
		System.out.println("[jessemod] running gametests: " + tests.keySet().stream().filter(selected::contains).toList());

		// Reset the isolated test profile even after an interrupted editor run, before any screenshots.
		ctx.runOnClient(mc -> check(new HudLayout().save(), "initialize test HUD defaults"));
		registerChargeTracker();
		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			server = world.getServer();
			// Keep the test window silent: master volume at 0%.
			ctx.runOnClient(mc -> mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
			world.getConnection().waitForChunksRender();
			setUpArena();
			ctx.waitTicks(5);

			boolean kitGiven = false;
			for (Map.Entry<String, Test> test : tests.entrySet()) {
				// The skill tests run on the player's own tree; everything after them uses the test kit.
				boolean skillTest = GROUPS.get("skills").contains(test.getKey());
				if (!skillTest && !kitGiven) {
					giveTestKit(ctx);
					kitGiven = true;
				}
				if (!selected.contains(test.getKey())) continue;
				System.out.println("[jessemod] gametest: " + test.getKey());
				resetBetweenTests(ctx);
				try {
					test.getValue().run(ctx);
				} catch (Throwable failure) {
					// Print it now: closing the world after a failure has been seen to hang, hiding it.
					System.out.println("[jessemod] gametest " + test.getKey() + " FAILED: " + failure);
					failure.printStackTrace(System.out);
					throw failure;
				}
			}
		}
	}

	/** Same starting point for every test: empty arena, full bars, Grip in hand, facing north. */
	private void resetBetweenTests(ClientGameTestContext ctx) {
		ctx.setScreen(() -> null);
		clearArena();
		refill();
		setForm(ctx, WeaponForm.GRIP);
		ctx.getInput().lookAt(180f, 0f);
		ctx.waitTicks(5); // shared fire cooldown and any leftover motion
	}

	/**
	 * The tests after the skill ones run with every ability unlocked at the levels that match the
	 * old defaults (Evade 10 blocks, Seize at 30%), without the pure stat skills.
	 */
	private void giveTestKit(ClientGameTestContext ctx) {
		server.runCommand("jessemod skills reset @a");
		server.runCommand("jessemod skills points @a set 0");
		for (String skill : List.of("weapon_forms 3", "evade 3", "shield 3", "defensive_mastery 1", "seize 3",
				"launch_projectiles 1", "launch_power 1", "launch_mastery 1")) {
			server.runCommand("jessemod skills set @a " + skill);
		}
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> Unlocks.get(player(s)).size()) == Unlock.values().length, "the test kit should unlock everything");
		check(ctx.computeOnClient(mc -> Unlocks.maxHeld(mc.player)) == PowerConfig.LAUNCH_MAX_HELD, "the client should see the full hold limit");
		check(server.computeOnServer(s -> SkillTree.maxEnergy(player(s))) == PowerConfig.MAX_ENERGY
						&& server.computeOnServer(s -> SkillTree.maxAmmo(player(s))) == PowerConfig.MAX_AMMO,
				"the test kit should leave max energy and ammo at their base values");
		clearArena();
		refill();
	}

	/** Final HUD, the Mod Menu settings screen, and the energy bar moving below a boss bar. */
	private void testHudScreens(ClientGameTestContext ctx) {
		ctx.takeScreenshot("jessemod_final_hud");

		// The Mod Menu settings screen (Cloth Config) builds and opens.
		ctx.setScreen(() -> JesseModConfigScreen.create(null));
		ctx.waitTicks(5);
		ctx.takeScreenshot("jessemod_config_screen");
		ctx.setScreen(() -> null);
		ctx.waitTicks(3);

		// With a vanilla boss bar showing, the energy bar must move below it.
		server.runCommand("bossbar add jessemod:test \"Test Boss\"");
		server.runCommand("bossbar set jessemod:test players @a");
		ctx.waitTicks(5);
		ctx.takeScreenshot("jessemod_hud_with_bossbar");
		server.runCommand("bossbar remove jessemod:test");
	}

	/** Exercise the real draft, drag, scale, save, reload, reset and discard paths in the isolated test profile. */
	private void testHudEditor(ClientGameTestContext ctx) {
		try {
			ctx.runOnClient(mc -> HudRegressionChecks.savedPositions());
			ctx.runOnClient(HudRegressionChecks::promptClearance);
			ctx.runOnClient(HudRegressionChecks::previewEnergy);
			ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
			ctx.waitForScreen(SkillTreeScreen.class);
			ctx.clickScreenButton("screen.jessemod.hud.edit");
			ctx.waitForScreen(HudEditorScreen.class);
			testEditorSelection(ctx);
			ctx.clickScreenButton("screen.jessemod.hud.all");
			ctx.waitTicks(3);
			ctx.takeScreenshot("jessemod_hud_editor");
			ctx.runOnClient(mc -> {
				HudEditorScreen editor = (HudEditorScreen) mc.gui.screen();
				double x = editor.width / 2.0;
				MouseButtonInfo left = new MouseButtonInfo(0, 0);
				MouseButtonEvent start = new MouseButtonEvent(x, 7.5, left);
				MouseButtonEvent end = new MouseButtonEvent(x, editor.height * 0.25, left);
				check(editor.mouseClicked(start, false), "energy bar should be draggable");
				editor.mouseDragged(end, 0, end.y() - start.y());
				editor.mouseReleased(end);
				editor.mouseScrolled(x, end.y(), 0, 1);
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("jessemod_hud_editor_moved");
			ctx.runOnClient(mc -> {
				HudEditorScreen editor = (HudEditorScreen) mc.gui.screen();
				double x = (editor.width - 15) / 2 + 7.5;
				double y = (editor.height - 15) / 2 + 7.5;
				// All three share their centre. A click on the upper band must select parry alone.
				MouseButtonEvent click = new MouseButtonEvent(x, y - 17, new MouseButtonInfo(0, 0));
				check(editor.mouseClicked(click, false), "parry arc should be selectable");
				editor.mouseReleased(click);
				editor.mouseScrolled(x, y, 0, -1);
			});
			ctx.clickScreenButton("screen.jessemod.hud.save");
			ctx.waitForScreen(SkillTreeScreen.class);
			ctx.runOnClient(mc -> {
				HudLayout.load();
				var energy = HudLayout.active().get(HudLayout.Part.ENERGY);
				check(HudLayout.active().get(HudLayout.Part.PARRY).percent() == 95
								&& HudLayout.active().get(HudLayout.Part.AMMO).percent() == 100
								&& HudLayout.active().get(HudLayout.Part.CHARGE).percent() == 100,
						"parry, ammo and charge should have independent hit tests and scales");
				check(energy.y() != null && near(energy.y(), 0.25f) && energy.percent() == 105,
						"drag and wheel scale should survive reload, " + energy);
				HudLayout draft = HudLayout.active().copy();
				for (HudLayout.Part part : HudLayout.Part.values()) {
					draft.set(part, new HudLayout.Placement(2f, -1f, 400));
					var box = draft.place(part, 320, 240, 100, 100, 182, 20);
					check(near(box.x() + box.width() / 2, 320) && near(box.y() - box.height() / 2, 0),
							"large " + part + " should fit the viewport");
				}
			});
			ctx.clickScreenButton("screen.jessemod.hud.edit");
			ctx.clickScreenButton("screen.jessemod.hud.reset");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitForScreen(SkillTreeScreen.class);
			check(ctx.computeOnClient(mc -> HudLayout.active().get(HudLayout.Part.ENERGY).percent()) == 105, "Esc should discard the reset");
			ctx.setScreen(() -> null);
			ctx.waitTicks(3);
			ctx.takeScreenshot("jessemod_hud_custom");
			ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
			ctx.waitForScreen(SkillTreeScreen.class);
			ctx.clickScreenButton("screen.jessemod.hud.edit");
			ctx.clickScreenButton("screen.jessemod.hud.all");
			for (var part : HudLayout.Part.values()) {
				ctx.runOnClient(mc -> {
					var editor = mc.gui.screen();
					if (part != HudLayout.Part.ENERGY) editor.charTyped(new CharacterEvent(']'));
					editor.charTyped(new CharacterEvent('-'));
				});
				ctx.waitTicks(2);
				if (part == HudLayout.Part.WHEEL || part == HudLayout.Part.GLOW) {
					ctx.takeScreenshot("jessemod_editor_" + part.name().toLowerCase(Locale.ROOT));
				}
			}
			ctx.clickScreenButton("screen.jessemod.hud.save");
			ctx.waitForScreen(SkillTreeScreen.class);
			ctx.runOnClient(mc -> {
				HudLayout.load();
				for (var part : HudLayout.Part.values()) {
					check(HudLayout.active().get(part).percent() == 95, "each HUD element should scale independently: " + part);
				}
			});
			ctx.setScreen(() -> null);
		} finally {
			// save() logs I/O failures. Do not replace the original assertion with a cleanup assertion.
			ctx.runOnClient(mc -> new HudLayout().save());
		}
	}

	// ---- Setup / helpers ------------------------------------------------------

	private static void clickWithJitter(HudEditorScreen editor, double x, double y) {
		MouseButtonInfo left = new MouseButtonInfo(0, 0);
		var down = new MouseButtonEvent(x, y, left);
		var up = new MouseButtonEvent(x + 0.75, y + 0.25, left);
		check(editor.mouseClicked(down, false), "no HUD element at " + x + ", " + y);
		editor.mouseDragged(up, 0.75, 0.25);
		editor.mouseReleased(up);
	}

	private void testEditorSelection(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> mc.gui.screen().charTyped(new CharacterEvent('['))); // energy -> full-screen glow
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			var editor = (HudEditorScreen) mc.gui.screen();
			clickWithJitter(editor, editor.width / 2.0, 7.5);
			// On QWERTZ this physical key types '+'. Only the typed character should be handled.
			editor.keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT_BRACKET, 0, 0));
			editor.charTyped(new CharacterEvent('+'));
			for (int i = 0; i < 4; i++) editor.charTyped(new CharacterEvent('[')); // energy -> wheel
		});
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			var editor = (HudEditorScreen) mc.gui.screen();
			clickWithJitter(editor, editor.width / 2.0, editor.height / 2.0 - 17);
			editor.charTyped(new CharacterEvent('-'));
			clickWithJitter(editor, editor.width / 2.0, editor.height - 29);
			editor.charTyped(new CharacterEvent('='));
		});
		ctx.clickScreenButton("screen.jessemod.hud.save");
		ctx.waitForScreen(SkillTreeScreen.class);
		ctx.runOnClient(mc -> {
			HudLayout.load();
			HudLayout layout = HudLayout.active();
			var energy = layout.get(HudLayout.Part.ENERGY);
			check(energy.x() == null && energy.y() == null && energy.percent() == 105,
					"glow must allow selecting the energy bar and jitter must not pin it: " + energy);
			check(layout.get(HudLayout.Part.PARRY).percent() == 95, "wheel centre must allow picking parry");
			check(layout.get(HudLayout.Part.DURABILITY).percent() == 105, "digits win the overlap with the shield bar");
		});
		ctx.clickScreenButton("screen.jessemod.hud.edit");
		ctx.runOnClient(mc -> {
			for (int i = 0; i < 20; i++) mc.gui.screen().charTyped(new CharacterEvent('+'));
		});
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			var editor = (HudEditorScreen) mc.gui.screen();
			int w = editor.width, h = editor.height;
			editor.resize(320, 240);
			editor.keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT, 0, 0)); // before the first new frame
			editor.resize(w, h);
		});
	}

	private void setUpArena() {
		server.runCommand("gamemode survival @a");
		server.runCommand("difficulty easy");
		server.runCommand("time set midnight");
		server.runCommand("gamerule doDaylightCycle false");
		server.runCommand("gamerule doMobSpawning false");
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
		server.runCommand("effect give @a minecraft:saturation infinite 255 true");
		base = server.computeOnServer(s -> player(s).blockPosition());
		clearArena();
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SERVICE_WEAPON)));
	}

	/** Flat stone floor, empty air above, no mobs, player back at the centre. */
	private void clearArena() {
		server.runCommand("kill @e[type=!minecraft:player]");
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone",
				base.getX() - 14, base.getY() - 1, base.getZ() - 14, base.getX() + 14, base.getY() - 1, base.getZ() + 14));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:air",
				base.getX() - 14, base.getY(), base.getZ() - 14, base.getX() + 14, base.getY() + 15, base.getZ() + 14));
		server.runOnServer(s -> player(s).teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5));
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private void refill() {
		server.runOnServer(s -> {
			PowerState st = PowerManager.get(player(s));
			st.energy = PowerConfig.MAX_ENERGY;
			st.ammo = PowerConfig.MAX_AMMO;
			st.overheated = false;
		});
	}

	private void setForm(ClientGameTestContext ctx, WeaponForm form) {
		server.runOnServer(s -> player(s).getMainHandItem().set(ModComponents.WEAPON_FORM, form));
		ctx.waitTicks(3); // let the stack change reach the client
	}

	/** A plain 20-HP, 2-armor zombie that stands still (no random gear, never a baby). */
	private void spawnZombie(Vec3 pos) {
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
			zombie.snapTo(pos.x, pos.y, pos.z, 180f, 0f);
			zombie.setNoAi(true);
			zombie.setPersistenceRequired();
			level.addFreshEntity(zombie);
		});
	}

	private List<Zombie> zombiesNear(MinecraftServer s, Vec3 around, double radius) {
		return player(s).level().getEntitiesOfClass(Zombie.class, new AABB(around, around).inflate(radius),
				z -> z.isAlive() && !(z instanceof Husk));
	}

	private Vec3 floorPos(int dx, int dz) {
		return Vec3.atBottomCenterOf(base.offset(dx, 0, dz));
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError("[jessemod] " + message);
	}

	private float ammo() {
		return server.computeOnServer(s -> PowerManager.get(player(s)).ammo);
	}

	// ---- Buying ability points with XP ------------------------------------------

	private void buySkillPoint(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.BuySkillPoint(false)));
		ctx.waitTicks(3);
	}

	private void setXpLevel(int level) {
		server.runCommand("xp set @a " + level + " levels");
		server.runCommand("xp set @a 0 points");
	}

	private int skillPoints() {
		return server.computeOnServer(s -> SkillTree.data(player(s)).points());
	}

	private int xpLevel() {
		return server.computeOnServer(s -> player(s).experienceLevel);
	}

	/** One point costs the XP of levels 0-10 (160), taken off as points: at level 30 that's under 2 levels. */
	private void testBuySkillPoints(ClientGameTestContext ctx) {
		SkillData saved = server.computeOnServer(s -> SkillTree.data(player(s)));
		server.runOnServer(s -> SkillManager.set(player(s), SkillData.EMPTY));
		check(SkillTree.XP_PER_POINT == 160, "a point should cost the 160 XP of levels 0-10, got " + SkillTree.XP_PER_POINT);

		setXpLevel(9); // 135 XP: not enough
		ctx.waitTicks(3);
		buySkillPoint(ctx);
		check(skillPoints() == 0 && xpLevel() == 9, "at level 9 a point can't be bought, points " + skillPoints() + ", level " + xpLevel());

		setXpLevel(10); // exactly 160 XP
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitTicks(5);
		ctx.takeScreenshot("jessemod_skill_tree_buy"); // Buy / Reset / Done along the bottom
		buySkillPoint(ctx);
		check(ctx.computeOnClient(mc -> mc.isPaused() && SkillTree.data(mc.player).points() == 1 && SkillTree.totalXp(mc.player) == 0),
				"the paused tree should refresh after an ability point purchase");
		ctx.setScreen(() -> null);
		ctx.waitTicks(2);
		check(skillPoints() == 1 && xpLevel() == 0, "level 10 should buy 1 point and leave level 0, points " + skillPoints() + ", level " + xpLevel());

		setXpLevel(30);
		ctx.waitTicks(3);
		int xpBefore = server.computeOnServer(s -> SkillTree.totalXp(player(s)));
		buySkillPoint(ctx);
		int xpAfter = server.computeOnServer(s -> SkillTree.totalXp(player(s)));
		check(skillPoints() == 2, "level 30 should buy a point, points " + skillPoints());
		check(Math.abs(xpBefore - xpAfter - SkillTree.XP_PER_POINT) <= 1, "a point should cost 160 XP points, cost " + (xpBefore - xpAfter));
		check(xpLevel() == 28, "160 XP at level 30 is under 2 levels (not 10): level should be 28, got " + xpLevel());

		// Enough points for the whole tree already: no more.
		server.runOnServer(s -> SkillManager.set(player(s), SkillData.EMPTY.withPoints(SkillNode.TOTAL_LEVELS)));
		setXpLevel(30);
		ctx.waitTicks(3);
		buySkillPoint(ctx);
		check(skillPoints() == SkillNode.TOTAL_LEVELS && xpLevel() == 30, "with points for the whole tree, buying should be refused");

		server.runOnServer(s -> SkillManager.set(player(s), saved));
		setXpLevel(0);
		ctx.waitTicks(3);
	}

	// ---- Soulbound Service Weapon ------------------------------------------------

	private ItemEntity droppedWeapon(MinecraftServer s) {
		List<ItemEntity> items = player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(16),
				i -> ServiceWeaponItem.isWeapon(i.getItem()));
		return items.isEmpty() ? null : items.getFirst();
	}

	private boolean holdsCurrentWeapon(MinecraftServer s) {
		ServerPlayer p = player(s);
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack stack = p.getInventory().getItem(i);
			if (ServiceWeaponItem.isWeapon(stack) && Soulbound.isCurrent(p, stack)) return true;
		}
		return false;
	}

	private int bondGeneration() {
		return server.computeOnServer(s -> Soulbound.bond(player(s)).generation());
	}

	private void testSoulbound(ClientGameTestContext ctx) {
		clearArena();
		refill();
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		ctx.waitTicks(3);

		// The weapon bound itself to whoever held it first.
		check(server.computeOnServer(s -> {
			Binding b = Soulbound.binding(player(s).getMainHandItem());
			return b != null && b.owner().equals(player(s).getUUID()) && Soulbound.isCurrent(player(s), player(s).getMainHandItem());
		}), "the held weapon should be bound to the player as their current weapon");
		int generation = bondGeneration();

		// Dropped: indestructible, and caught on its way into the void and handed back.
		ctx.getInput().pressKey(options -> options.keyDrop);
		ctx.waitTicks(5);
		check(server.computeOnServer(s -> droppedWeapon(s) != null), "Q should drop the weapon as an item");
		check(server.computeOnServer(s -> {
			ItemEntity item = droppedWeapon(s);
			item.hurtServer(player(s).level(), player(s).level().damageSources().lava(), 1000f);
			return item.isAlive() && item.isInvulnerable();
		}), "a dropped bound weapon should survive lava");
		server.runOnServer(s -> {
			ItemEntity item = droppedWeapon(s);
			item.teleportTo(item.getX(), player(s).level().getMinY() - 20, item.getZ());
		});
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> holdsCurrentWeapon(s) && droppedWeapon(s) == null),
				"a weapon falling into the void should come back to its owner");

		// Recall: lose it, press Recall, a new one appears; the old copy then dissolves.
		ItemStack lost = server.computeOnServer(s -> player(s).getMainHandItem().copy());
		server.runOnServer(s -> player(s).getInventory().clearContent());
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.RECALL);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> ServiceWeaponItem.isWeapon(player(s).getMainHandItem()) && holdsCurrentWeapon(s)),
				"Recall should put a new weapon in the empty hand");
		check(bondGeneration() == generation + 1, "Recall should make a new generation, got " + bondGeneration());
		server.runOnServer(s -> player(s).getInventory().setItem(5, lost));
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> player(s).getInventory().getItem(5).isEmpty()), "the old copy should dissolve once it's back in the inventory");
		ctx.getInput().pressKey(ModKeyMappings.RECALL);
		ctx.waitTicks(4);
		check(bondGeneration() == generation + 1, "Recall with the weapon already here should do nothing");

		// Someone else's weapon doesn't fire.
		Binding mine = server.computeOnServer(s -> Soulbound.binding(player(s).getMainHandItem()));
		server.runOnServer(s -> player(s).getMainHandItem().set(ModComponents.BINDING, new Binding(UUID.randomUUID(), "Someone", 1)));
		refill();
		ctx.waitTicks(3);
		float before = ammo();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(4);
		check(ammo() == before, "someone else's weapon must not fire, ammo " + before + " -> " + ammo());
		server.runOnServer(s -> player(s).getMainHandItem().set(ModComponents.BINDING, mine));
		ctx.waitTicks(3);

		// Death: the weapon isn't dropped, and it's back after respawning. Skill bonuses (extra
		// hearts here) must survive it too.
		server.runCommand("jessemod skills set @a core_health 3");
		ctx.waitTicks(2);
		double maxHealthBefore = server.computeOnServer(s -> (double) player(s).getMaxHealth());
		check(maxHealthBefore > 20.0, "Health 3 should give extra hearts, max health " + maxHealthBefore);
		server.runCommand("kill @a");
		ctx.waitTicks(5);
		check(server.computeOnServer(s -> droppedWeapon(s) == null), "dying must not drop the bound weapon");
		ctx.runOnClient(mc -> mc.player.respawn());
		ctx.setScreen(() -> null);
		ctx.waitTicks(20);
		check(server.computeOnServer(s -> player(s).isAlive()), "the player should have respawned");
		String state = server.computeOnServer(s -> "kept " + Soulbound.bond(player(s)).kept().size()
				+ ", generation " + Soulbound.bond(player(s)).generation() + ", main hand " + player(s).getMainHandItem());
		check(server.computeOnServer(s -> holdsCurrentWeapon(s)), "the weapon should be back after respawning (" + state + ")");
		check(bondGeneration() == generation + 1, "dying must not make a new weapon generation");
		double maxHealthAfter = server.computeOnServer(s -> (double) player(s).getMaxHealth());
		check(maxHealthAfter == maxHealthBefore, "skill hearts should survive death: max health " + maxHealthBefore + " -> " + maxHealthAfter);

		// Back to the arena for the final screenshots.
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
		server.runCommand("effect give @a minecraft:saturation infinite 255 true");
		clearArena();
		refill();
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		ctx.waitTicks(5);
	}

	// ---- Ability locks ---------------------------------------------------------

	/** A new survival player has an empty skill tree: only Grip + basic Launch. Skills open up the rest. */
	private void testLocks(ClientGameTestContext ctx) {
		ctx.getInput().lookAt(180f, 0f);
		ctx.waitTicks(2);
		check(server.computeOnServer(s -> Unlocks.get(player(s)).isEmpty()), "a new player should start with nothing unlocked");
		check(server.computeOnServer(s -> Unlocks.maxHeld(player(s))) == 1, "a new player should hold only 1 Launch object");

		ctx.getInput().pressKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(3);
		WeaponForm form = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(form == WeaponForm.GRIP, "with no forms unlocked, Switch Form should stay on Grip, got " + form);

		Vec3 before = server.computeOnServer(s -> player(s).position());
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		Vec3 after = server.computeOnServer(s -> player(s).position());
		check(Math.hypot(after.x - before.x, after.z - before.z) < 0.5, "a locked Evade must not dash");
		check(energy() >= PowerConfig.MAX_ENERGY - 0.01f, "a locked Evade must not cost energy, energy " + energy());

		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(!server.computeOnServer(s -> ShieldAbility.isShielded(player(s))), "a locked Shield must not go up");

		// Evade level 1: it syncs to the client, only Evade opens up, and the dash is 4 blocks.
		server.runCommand("jessemod skills set @a evade 1");
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> Unlocks.has(mc.player, Unlock.EVADE) && !Unlocks.has(mc.player, Unlock.SHIELD)),
				"the client should see Evade (and only Evade) unlocked");
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		Vec3 dashed = server.computeOnServer(s -> player(s).position());
		double dash = Math.hypot(dashed.x - after.x, dashed.z - after.z);
		check(dash > 3.0 && dash < 5.5, "Evade level 1 should dash ~4 blocks, moved " + dash);

		// Back to level 0 takes it away.
		server.runCommand("jessemod skills set @a evade 0");
		ctx.waitTicks(20); // evade cooldown
		refill();
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		Vec3 relocked = server.computeOnServer(s -> player(s).position());
		check(Math.hypot(relocked.x - dashed.x, relocked.z - dashed.z) < 0.5, "Evade should be locked again at level 0");

		// Arsenal: level 1 = Shatter, level 2 adds Spin. Switch Form skips the locked ones.
		server.runCommand("jessemod skills set @a weapon_forms 1");
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(3);
		form = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(form == WeaponForm.SHATTER, "Arsenal 1 should unlock Shatter (Grip -> Shatter), got " + form);
		ctx.getInput().pressKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(3);
		form = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(form == WeaponForm.GRIP, "Switch Form should skip locked forms (Shatter -> Grip), got " + form);
		server.runCommand("jessemod skills set @a weapon_forms 2");
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(3);
		form = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(form == WeaponForm.SPIN, "Arsenal 2 should unlock Spin (Grip -> Shatter -> Spin), got " + form);
		// Losing the form the weapon is in puts it back to Grip.
		server.runCommand("jessemod skills set @a weapon_forms 1");
		ctx.waitTicks(3);
		form = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(form == WeaponForm.GRIP, "losing Spin while in Spin should switch the weapon back to Grip, got " + form);
		server.runCommand("jessemod skills set @a weapon_forms 0");

		// Shield level 1: 25 durability. Losing it while it's up drops it and refunds its full cost.
		refill();
		server.runCommand("jessemod skills set @a shield 1");
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> ShieldAbility.isShielded(player(s))), "an unlocked Shield should go up");
		check(near(shieldLeft(), SkillTree.SHIELD_DURABILITY[0]), "Shield level 1 should have 25 durability, has " + shieldLeft());
		check(energy() < PowerConfig.MAX_ENERGY - PowerConfig.SHIELD_COST + 0.5f, "raising the Shield should cost energy, energy " + energy());
		server.runCommand("jessemod skills set @a shield 0");
		ctx.waitTicks(3); // well inside the energy regen delay, so a full bar can only come from the refund
		check(!server.computeOnServer(s -> ShieldAbility.isShielded(player(s))), "losing the Shield while it's up should drop it");
		check(energy() >= PowerConfig.MAX_ENERGY - 0.01f, "a Shield dropped by a lock should refund its full cost, energy " + energy());

		// A locked Levitate doesn't start on the client (it runs the physics).
		ctx.waitTicks(10);
		doublePressAndHoldJump(ctx, 15);
		check(clientPhase(ctx) == LevitationPhase.NONE, "a locked Levitate must not start, phase " + clientPhase(ctx));
		ctx.waitTicks(20); // land
		server.runCommand("jessemod skills reset @a");
		server.runCommand("jessemod skills points @a set 0");
		ctx.waitTicks(3);
	}

	// ---- Mastery ----------------------------------------------------------------

	/** Mastery: opens with the tree maxed, +1% (or +1 heart / durability) a point up to 2x level 3, XP and kills earn points. */
	private void testMastery(ClientGameTestContext ctx) {
		SkillData saved = skills();
		server.runOnServer(s -> SkillManager.set(player(s), SkillData.EMPTY));
		server.runCommand("jessemod skills mastery points @a set 5");
		ctx.waitTicks(3);
		check(skills().masteryPoints() == 5, "the command should give 5 mastery points, " + skills());
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(SkillNode.CORE_ENERGY.ordinal(), true)));
		ctx.waitTicks(3);
		check(skills().mastery(SkillNode.CORE_ENERGY) == 0 && skills().masteryPoints() == 5, "mastery should stay shut until the tree is maxed, " + skills());
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.BulkMastery(SkillNode.CORE_ENERGY.ordinal(), false)));
		ctx.waitTicks(3);
		check(skills().masterySpent() == 0 && skills().masteryPoints() == 5, "bulk must respect locked mastery");

		// Creative opens mastery even with unspent regular points and an incomplete tree.
		server.runCommand("gamemode creative @a");
		SkillData creative = skills().withLevel(SkillNode.CORE_SPEED, 3).withPoints(2);
		server.runOnServer(s -> SkillManager.set(player(s), creative));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitForScreen(SkillTreeScreen.class);
		check(ctx.computeOnClient(mc -> mc.player.isCreative() && SkillTree.data(mc.player).canUpgrade(SkillNode.CORE_HEALTH)),
				"creative test must allow a regular Vitality upgrade");
		shiftClickVitality(ctx, 0);
		check(skills().equals(creative), "Shift-click on an available ordinary level must spend neither currency");
		ctx.setScreen(() -> null);
		server.runCommand("gamemode survival @a");

		server.runCommand("jessemod skills max @a");
		ctx.waitTicks(3);
		check(skills().masteryPoints() == 5, "maxing the tree should keep mastery points, " + skills());
		ctx.runOnClient(mc -> {
			ClientPlayNetworking.send(new ModPayloads.BulkMastery(-1, false));
			ClientPlayNetworking.send(new ModPayloads.BulkMastery(SkillNode.WEAPON_FORMS.ordinal(), false)); // no mastery
			ClientPlayNetworking.send(new ModPayloads.BulkMastery(SkillNode.CORE_ENERGY.ordinal(), false));
		});
		ctx.waitTicks(3);
		check(skills().mastery(SkillNode.CORE_ENERGY) == 5 && skills().masteryPoints() == 0, "fill should stop at the available balance");
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.BulkMastery(SkillNode.CORE_ENERGY.ordinal(), true)));
		ctx.waitTicks(3);
		check(skills().masterySpent() == 0 && skills().masteryPoints() == 5, "bulk refund should conserve points");
		for (int i = 0; i < 2; i++) {
			ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(SkillNode.CORE_ENERGY.ordinal(), true)));
			ctx.waitTicks(3);
		}
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(SkillNode.SHIELD.ordinal(), true)));
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(SkillNode.CORE_HEALTH.ordinal(), true)));
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(SkillNode.EVADE.ordinal(), true)));
		ctx.waitTicks(3);
		check(skills().mastery(SkillNode.CORE_ENERGY) == 2 && skills().masteryPoints() == 0, "two mastery points should go into Reservoir, " + skills());
		check(skills().mastery(SkillNode.EVADE) == 1, "a mastery point should go into Evade, " + skills());
		check(near((float) (double) server.computeOnServer(s -> SkillTree.evadeDistance(player(s))), 11f), "Evade mastery 1 should add a block");
		// Reservoir 75% + 2% and Core Mastery 25%: 202 max energy.
		float maxEnergy = server.computeOnServer(s -> SkillTree.maxEnergy(player(s)));
		check(Math.abs(maxEnergy - 202f) < 0.01f, "Reservoir mastery 2 should give 202 max energy, got " + maxEnergy);
		check(near(server.computeOnServer(s -> SkillTree.shieldDurability(player(s))), 46f), "Shield mastery 1 should add 1 durability");
		check(near(server.computeOnServer(s -> player(s).getMaxHealth()), 20f + 2f * 11f), "Vitality mastery 1 should add a heart");
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitTicks(5);
		ctx.takeScreenshot("jessemod_skill_tree_mastery");
		ctx.clickScreenButton("screen.jessemod.hud.edit");
		ctx.waitForScreen(HudEditorScreen.class);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitForScreen(SkillTreeScreen.class);
		check(ctx.computeOnClient(mc -> mc.gui.screen().children().stream().anyMatch(child ->
				child instanceof Button button && button.getMessage().getString().equals(
						Component.translatable("screen.jessemod.skill_tree.buy_mastery", SkillTree.MASTERY_XP_PER_POINT).getString()))),
				"returning from Edit HUD should keep the mastery price on the Buy button");
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitTicks(3);

		// Caps: twice level 3 (Catch 45% -> 90%), Stasis Field stops at 95%, Light Step raises both its bonuses.
		check(SkillTree.masteryCap(SkillNode.LAUNCH_PROJECTILES) == 45 && SkillTree.masteryCap(SkillNode.CORE_HEALTH) == 10
				&& SkillTree.masteryCap(SkillNode.SHIELD) == 45 && SkillTree.masteryCap(SkillNode.EVADE) == 10, "unexpected mastery caps");
		server.runCommand("jessemod skills mastery set @a projectile_slow 100");
		server.runCommand("jessemod skills mastery set @a evade_mastery 20");
		server.runCommand("jessemod skills mastery set @a launch_projectiles 99");
		check(near(server.computeOnServer(s -> SkillTree.projectileSlow(player(s))), 0.95f), "Stasis Field should cap at 95%");
		check(near(server.computeOnServer(s -> SkillTree.evadeCost(player(s))), PowerConfig.EVADE_COST * 0.5f), "Light Step mastery 20 should make Evade 50% cheaper");
		check(near(server.computeOnServer(s -> SkillTree.evadeAmmoBack(player(s)) / SkillTree.maxAmmo(player(s))), 0.20f),
				"Light Step's ammo back should stop at twice its level 3 value (20%)");
		float catchMult = server.computeOnServer(s -> SkillTree.launchDamageMultiplier(player(s), true) - SkillTree.launchDamageMultiplier(player(s), false));
		check(Math.abs(catchMult - 0.90f) < 1.0E-4f, "maxed Catch mastery should give +90%, got +" + catchMult);
		// A skill that isn't maxed loses its mastery bonus.
		server.runCommand("jessemod skills set @a core_energy 2");
		check(near(server.computeOnServer(s -> SkillTree.maxEnergy(player(s))), 100f * (1f + 0.5f + 0.25f)), "mastery should only count on a maxed skill");
		server.runCommand("jessemod skills set @a core_energy 3");

		// The server must reject 99 XP and accept exactly 100.
		setXpLevel(0);
		server.runCommand("xp add @a 99 points");
		int before = skills().masteryPoints();
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.BuySkillPoint(true)));
		ctx.waitTicks(3);
		check(skills().masteryPoints() == before && server.computeOnServer(s -> SkillTree.totalXp(player(s))) == 99,
				"99 XP should be insufficient and retained");
		server.runCommand("xp add @a 1 points");
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.BuySkillPoint(true)));
		ctx.waitTicks(3);
		check(skills().masteryPoints() == before + 1 && server.computeOnServer(s -> SkillTree.totalXp(player(s))) == 0,
				"100 XP should buy exactly one mastery point, " + skills());

		// 15 hostile kills: one more point.
		check(SkillTree.MASTERY_KILLS_PER_POINT == 15, "one mastery point should take 15 hostile kills");
		int beforeKills = skills().masteryPoints();
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			for (int i = 0; i < SkillTree.MASTERY_KILLS_PER_POINT; i++) {
				Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
				z.setPos(p.getX() + 3, p.getY(), p.getZ());
				level.addFreshEntity(z);
				z.hurtServer(level, p.damageSources().playerAttack(p), 1000f);
			}
		});
		ctx.waitTicks(3);
		check(skills().masteryPoints() == beforeKills + 1 && skills().masteryKills() == 0,
				"15 hostile kills should earn a mastery point, " + skills());

		// Right-click takes one mastery point back out of a skill.
		int total = skills().masteryPoints() + skills().masterySpent();
		int reservoir = skills().mastery(SkillNode.CORE_ENERGY);
		int unspent = skills().masteryPoints();
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.RefundMasteryPoint(SkillNode.CORE_ENERGY.ordinal())));
		ctx.waitTicks(3);
		check(skills().mastery(SkillNode.CORE_ENERGY) == reservoir - 1 && skills().masteryPoints() == unspent + 1,
				"a refund should take one Reservoir mastery point back, " + skills());

		// On a maxed tree, Reset only gives mastery back; the levels stay.
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.ResetSkills()));
		ctx.waitTicks(3);
		check(skills().masterySpent() == 0 && skills().masteryPoints() == total, "reset should give mastery points back, " + skills());
		check(skills().isTreeMaxed() && skills().points() == 0, "reset on a maxed tree should keep every level, " + skills());
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitForScreen(SkillTreeScreen.class);
		ctx.waitTicks(3);
		shiftClickVitality(ctx, 0);
		check(skills().mastery(SkillNode.CORE_HEALTH) == 10 && skills().masteryPoints() == total - 10,
				"Shift-click must stop at Vitality's cap, " + skills());
		shiftClickVitality(ctx, 1);
		check(skills().masterySpent() == 0 && skills().masteryPoints() == total, "Shift-right-click should refund the node");
		ctx.setScreen(() -> null);
		// On a tree that isn't maxed, it resets everything.
		server.runCommand("jessemod skills mastery set @a core_energy 2");
		server.runCommand("jessemod skills set @a core_energy 2");
		ctx.waitTicks(3);
		int totalAfter = skills().masteryPoints() + skills().masterySpent();
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.ResetSkills()));
		ctx.waitTicks(3);
		check(skills().spent() == 0 && skills().masterySpent() == 0 && skills().masteryPoints() == totalAfter,
				"reset on an unfinished tree should give back every point and mastery point, " + skills());

		server.runOnServer(s -> SkillManager.set(player(s), saved));
		setXpLevel(0);
		clearArena();
		refill();
	}

	/** A hostile mob with {@code maxHealth} killed by the player (the real death path); the kill progress after, in tenths. */
	private int killHostile(float maxHealth) {
		int id = spawnTestZombie(floorPos(3, 0), maxHealth, 0.0);
		return server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = (Zombie) p.level().getEntity(id);
			check(Math.abs(z.getMaxHealth() - maxHealth) < 1.0E-3f, "the test zombie should have " + maxHealth + " max health, has " + z.getMaxHealth());
			z.hurtServer(p.level(), p.damageSources().playerAttack(p), 100000f);
			check(z.isDeadOrDying(), "the test zombie should die");
			return SkillTree.data(p).masteryKillTenths();
		});
	}

	/** {@code data} with exactly {@code tenths} kill progress (through the saved form: there's no setter on purpose). */
	private static SkillData withKillTenths(SkillData data, int tenths) {
		JsonObject json = SkillData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow().getAsJsonObject();
		json.remove("mastery_kill_tenths");
		if (tenths > 0) json.addProperty("mastery_kill_tenths", tenths);
		return SkillData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
	}

	private static SkillData decodeSkills(String json) {
		return SkillData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
	}

	/**
	 * Mastery kills scale with the victim's max health: one kill per 10 hearts, at least one (20 HP 1,
	 * 16 HP 1, 28 HP 1.4, 200 HP 10); the remainder carries over a point; full mastery drops it; old
	 * saves (whole kills) still load.
	 */
	private void testMasteryKills(ClientGameTestContext ctx) {
		SkillData saved = skills();
		server.runOnServer(s -> SkillManager.set(player(s), SkillData.maxed().withMasteryPoints(0)));
		ctx.waitTicks(3);
		check(skills().isTreeMaxed() && skills().masteryKillTenths() == 0 && skills().masteryPoints() == 0, "start: maxed tree, no progress, " + skills());

		check(killHostile(20f) == 10, "a 20 HP (10-heart) mob should count 1 kill, " + skills());
		check(killHostile(16f) == 20, "a 16 HP mob should still count 1 kill (the minimum), " + skills());
		check(killHostile(28f) == 34, "a 28 HP (14-heart) mob should count 1.4 kills, " + skills());
		check(skills().masteryKills() == 3.4 && SkillTree.formatKills(34).equals("3.4") && SkillTree.formatKills(30).equals("3"),
				"progress should read 3.4 kills, " + skills());
		check(killHostile(200f) == 134 && skills().masteryPoints() == 0, "a 200 HP (100-heart) mob should count 10 kills, " + skills());
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> SkillTree.data(mc.player).masteryKillTenths()) == 134, "the client should see the same progress");
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitForScreen(SkillTreeScreen.class);
		ctx.waitTicks(3);
		ctx.takeScreenshot("jessemod_mastery_kill_progress"); // "Next point in 1.6 kills"
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitTicks(3);

		// The old 30-kill threshold allowed saves with 15–29.9 credits. Carry those over once.
		server.runOnServer(s -> SkillManager.set(player(s), withKillTenths(SkillTree.data(player(s)), 250)));
		SkillData migrated = skills();
		check(migrated.masteryKillTenths() == 100 && migrated.masteryPoints() == 1, "25 old kills should give 1 point and leave 10");
		check(SkillData.CODEC.parse(JsonOps.INSTANCE, SkillData.CODEC.encodeStart(JsonOps.INSTANCE, migrated).getOrThrow())
				.getOrThrow().equals(migrated), "reloading should not duplicate migrated points");
		check(killHostile(300f) == 100 && skills().masteryPoints() == 2, "15 more kills should keep the 10-kill remainder, " + skills());
		check(killHostile(1000f) == 0 && skills().masteryPoints() == 6, "10 + 50 kills should give 4 points and leave 0, " + skills());

		// Room for just one more mastery point: a big kill gives that one and drops the rest; then kills stop counting.
		server.runOnServer(s -> {
			SkillData d = SkillTree.data(player(s));
			SkillManager.set(player(s), withKillTenths(d.withMasteryPoints(SkillTree.TOTAL_MASTERY - d.masterySpent() - 1), 0));
		});
		int points = skills().masteryPoints();
		check(killHostile(1000f) == 0 && skills().masteryPoints() == points + 1 && skills().masteryPointsFull(),
				"with room for one point a 50-kill mob should give just that point, " + skills());
		check(killHostile(200f) == 0 && skills().masteryPoints() == points + 1, "kills stop counting once mastery points are full, " + skills());

		// Saves: old ones stored whole kills; new ones store tenths and never write the old field.
		check(decodeSkills("{\"mastery_kills\": 7}").masteryKillTenths() == 70, "an old save's 7 kills should load as 7");
		SkillData legacy = decodeSkills("{\"mastery_kills\": 29, \"mastery\": {\"core_mastery\": 25}}");
		check(legacy.masteryPoints() == 1 && legacy.masteryKillTenths() == 140 && legacy.mastery(SkillNode.CORE_MASTERY) == 25,
				"legacy kills and invested Core points should carry over");
		check(decodeSkills("{\"mastery_kills\": 7, \"mastery_kill_tenths\": 34}").masteryKillTenths() == 34, "tenths win over the old field");
		check(decodeSkills("{}").masteryKillTenths() == 0, "no field: no progress");
		SkillData progress = withKillTenths(SkillData.maxed(), 34);
		JsonObject encoded = SkillData.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow().getAsJsonObject();
		check(!encoded.has("mastery_kills") && encoded.get("mastery_kill_tenths").getAsInt() == 34
				&& SkillData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().equals(progress), "progress should save as tenths and load back, " + encoded);

		server.runOnServer(s -> SkillManager.set(player(s), saved));
		clearArena();
		refill();
	}

	/** The tree pauses a private world but still processes purchases, attachment sync and bulk edits. */
	private void testMasteryRanks(ClientGameTestContext ctx) {
		check(SkillTree.TOTAL_MASTERY == 925, "the whole tree should hold 925 mastery points");
		SkillData saved = skills();
		SkillData halfway = SkillData.maxed().withMastery(SkillNode.CORE_MASTERY, 25)
				.withMastery(SkillNode.LAUNCH_MASTERY, 25).withMastery(SkillNode.WEAPON_ULTIMATE, 50)
				.withMasteryPoints(99);
		server.runOnServer(s -> {
			SkillManager.set(player(s), halfway);
			PowerState state = PowerManager.get(player(s));
			state.energy = 1;
			state.energyRegenDelay = 0;
		});
		setXpLevel(0);
		server.runCommand("xp add @a 100 points");
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> near(SkillTree.maxEnergy(player(s)), 212.5f)
				&& near(SkillTree.speedBonus(player(s)), 0.90f)
				&& near(SkillTree.energyRegenPerTick(player(s)), PowerConfig.ENERGY_REGEN_PER_TICK * 1.675f)),
				"25 Core points should be halfway to each maximum");
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitForScreen(SkillTreeScreen.class);
		ctx.waitTicks(4);
		check(ctx.computeOnClient(mc -> mc.isPaused()) && server.computeOnServer(MinecraftServer::isPaused),
				"the Skill Tree should pause both the client and its private world");
		long pausedAt = server.computeOnServer(s -> player(s).level().getGameTime());
		float pausedEnergy = energy();
		// Fabric's button helper translates without arguments. Include the price in the label.
		ctx.clickScreenButton(Component.translatable("screen.jessemod.skill_tree.buy_mastery", 100).getString());
		ctx.waitTicks(4);
		check(ctx.computeOnClient(mc -> SkillTree.data(mc.player).masteryPoints() == 100 && SkillTree.totalXp(mc.player) == 0),
				"the paused tree should receive both the purchased point and the updated XP balance");

		// Capture the longest tooltip with all spend and refund hints visible.
		double[] cursor = ctx.computeOnClient(mc -> {
			var screen = mc.gui.screen();
			double scale = Math.min(1.0, (screen.height - 76) / 350.0);
			double y = (screen.height + 12) / 2 + 144 * scale;
			return new double[] {mc.getWindow().getScreenWidth() / 2.0, y * mc.getWindow().getScreenHeight() / screen.height};
		});
		ctx.getInput().setCursorPos(cursor[0], cursor[1]);
		ctx.waitTicks(3);
		ctx.takeScreenshot("jessemod_weapon_mastery");
		ctx.runOnClient(mc -> {
			for (SkillNode node : List.of(SkillNode.CORE_MASTERY, SkillNode.LAUNCH_MASTERY, SkillNode.WEAPON_ULTIMATE)) {
				ClientPlayNetworking.send(new ModPayloads.BulkMastery(node.ordinal(), false));
			}
		});
		ctx.waitTicks(4);
		SkillData full = skills();
		check(full.masteryPoints() == 0 && full.mastery(SkillNode.CORE_MASTERY) == 50
						&& full.mastery(SkillNode.LAUNCH_MASTERY) == 50 && full.mastery(SkillNode.WEAPON_ULTIMATE) == 100,
				"bulk fill should reach the three new caps exactly, " + full);
		check(ctx.computeOnClient(mc -> SkillTree.data(mc.player).equals(full)
				&& near(SkillTree.maxEnergy(mc.player), 225f) && near(SkillTree.speedBonus(mc.player), 1.0f)
				&& near(SkillTree.energyRegenPerTick(mc.player), PowerConfig.ENERGY_REGEN_PER_TICK * 1.75f)),
				"50 Core points should retain the original +50% energy, +40% speed, +30% regen");
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.BulkMastery(SkillNode.WEAPON_ULTIMATE.ordinal(), true)));
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> SkillTree.data(mc.player).masteryPoints() == 100
				&& SkillTree.data(mc.player).mastery(SkillNode.WEAPON_ULTIMATE) == 0), "a paused bulk refund should sync");
		check(server.computeOnServer(s -> player(s).level().getGameTime()) == pausedAt, "the world advanced during skill edits");
		check(near(pausedEnergy, energy()), "energy regenerated during pause");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		check(ctx.computeOnClient(mc -> !mc.isPaused() && mc.gui.screen() == null)
				&& server.computeOnServer(s -> player(s).level().getGameTime()) > pausedAt, "Esc should resume the world");
		server.runOnServer(s -> SkillManager.set(player(s), saved));
	}

	// ---- Skill tree -------------------------------------------------------------

	private void shiftClickVitality(ClientGameTestContext ctx, int button) {
		ctx.runOnClient(mc -> {
			SkillTreeScreen tree = (SkillTreeScreen) mc.gui.screen();
			// Core node 4 sits 104 tree units above the centre in the height-limited test window.
			double y = (tree.height + 12) / 2 - 104 * Math.min(1.0, (tree.height - 76) / 350.0);
			MouseButtonInfo info = new MouseButtonInfo(button, GLFW.GLFW_MOD_SHIFT);
			check(tree.mouseClicked(new MouseButtonEvent(tree.width / 2, y, info), false), "Vitality should accept a click");
		});
		ctx.waitTicks(3);
	}

	private SkillData skills() {
		return server.computeOnServer(s -> SkillTree.data(player(s)));
	}

	private void spend(ClientGameTestContext ctx, SkillNode node) {
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(node.ordinal(), false)));
		ctx.waitTicks(3);
	}

	/** Points, spending rules (prerequisites, cap, reset), the screen, and the stat skills. */
	private void testSkillTree(ClientGameTestContext ctx) {
		server.runCommand("jessemod skills points @a set 5");
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> SkillTree.data(mc.player).points()) == 5, "the client should see 5 ability points");

		// The Skill Tree key opens the screen; pressing it again closes it.
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitTicks(5);
		check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof SkillTreeScreen), "the Skill Tree key should open the skill tree");
		ctx.takeScreenshot("jessemod_skill_tree");

		// Node 4 needs node 1 maxed: refused, nothing spent.
		spend(ctx, SkillNode.CORE_HEALTH);
		check(skills().level(SkillNode.CORE_HEALTH) == 0 && skills().points() == 5, "Vitality should need Swiftness maxed first");
		// Three points max out Swiftness: +60% speed, and the FOV doesn't stretch from it.
		for (int i = 0; i < 3; i++) spend(ctx, SkillNode.CORE_SPEED);
		check(skills().level(SkillNode.CORE_SPEED) == 3 && skills().points() == 2, "three points should max Swiftness, " + skills());
		check(skills().isMaxed(SkillNode.CORE_SPEED), "Swiftness should be maxed");
		double speedBonus = server.computeOnServer(s -> {
			var modifier = player(s).getAttribute(Attributes.MOVEMENT_SPEED).getModifier(SkillManager.SPEED_MODIFIER);
			return modifier == null ? 0.0 : modifier.amount();
		});
		check(Math.abs(speedBonus - 0.6) < 1.0E-4, "Swiftness 3 should add +60% movement speed, added " + speedBonus);
		ctx.waitTicks(3);
		float fov = ctx.computeOnClient(mc -> mc.player.getFieldOfViewModifier(true, 1f));
		check(Math.abs(fov - 1f) < 0.01f, "standing still, the speed skill must not widen the FOV, modifier " + fov);
		// Now Vitality is open: two levels = +6 hearts.
		spend(ctx, SkillNode.CORE_HEALTH);
		spend(ctx, SkillNode.CORE_HEALTH);
		float maxHealth = server.computeOnServer(s -> player(s).getMaxHealth());
		check(Math.abs(maxHealth - 32f) < 0.01f, "Vitality 2 should add 6 hearts (32 max health), max " + maxHealth);
		// Out of points: refused.
		spend(ctx, SkillNode.CORE_HEALTH);
		check(skills().level(SkillNode.CORE_HEALTH) == 2 && skills().points() == 0, "with no points left nothing should be spent, " + skills());
		ctx.takeScreenshot("jessemod_skill_tree_spent");
		ctx.getInput().pressKey(ModKeyMappings.SKILL_TREE);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "the Skill Tree key should close the skill tree");

		// Spent + unspent never goes over the tree's total.
		server.runCommand("jessemod skills points @a add 100");
		ctx.waitTicks(3);
		check(skills().points() == SkillNode.TOTAL_LEVELS - 5, "points should be capped at 52 minus spent, " + skills());

		// Reset: every spent point back, the bonuses gone.
		ctx.runOnClient(mc -> ClientPlayNetworking.send(new ModPayloads.ResetSkills()));
		ctx.waitTicks(3);
		check(skills().spent() == 0 && skills().points() == SkillNode.TOTAL_LEVELS, "reset should give every point back, " + skills());
		check(server.computeOnServer(s -> player(s).getMaxHealth()) == 20f, "reset should remove the extra hearts");
		check(server.computeOnServer(s -> player(s).getAttribute(Attributes.MOVEMENT_SPEED).getModifier(SkillManager.SPEED_MODIFIER)) == null,
				"reset should remove the speed bonus");

		// Reservoir 3: max energy 175. Losing it clamps energy back to the base 100.
		server.runCommand("jessemod skills set @a core_energy 3");
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> SkillTree.maxEnergy(player(s))) == 175f, "Reservoir 3 should give 175 max energy");
		server.runOnServer(s -> PowerManager.get(player(s)).energy = 175f);
		server.runCommand("jessemod skills set @a core_energy 0");
		check(energy() <= PowerConfig.MAX_ENERGY + 0.01f, "losing Reservoir should clamp energy to 100, energy " + energy());

		// Cooling 3: no overheating, so every shot needs its full cost (Grip: 12 shots instead of 13).
		check(server.computeOnServer(s -> ServiceWeaponItem.shotsPerFullAmmo(player(s), WeaponForm.GRIP)) == 13,
				"Grip should hold 13 shots while it can overheat");
		server.runCommand("jessemod skills set @a weapon_cooling 3");
		check(!server.computeOnServer(s -> SkillTree.overheats(player(s))), "Cooling 3 should remove overheating");
		check(server.computeOnServer(s -> ServiceWeaponItem.shotsPerFullAmmo(player(s), WeaponForm.GRIP)) == 12,
				"without overheating Grip should hold 12 full shots");

		// Weapon Mastery: Shatter +4 pellets, Pierce +100% damage, Charge +75% (on top of the shared Firepower bonus).
		int ultimateLevel = server.computeOnServer(s -> SkillTree.data(player(s)).level(SkillNode.WEAPON_ULTIMATE));
		server.runCommand("jessemod skills set @a weapon_ultimate 1");
		check(server.computeOnServer(s -> SkillTree.pellets(player(s), WeaponForm.SHATTER)) == WeaponForm.SHATTER.pellets + 4,
				"Weapon Mastery should give Shatter 4 more pellets");
		float pierceExtra = server.computeOnServer(s -> SkillTree.weaponDamageMultiplier(player(s), WeaponForm.PIERCE)
				- SkillTree.weaponDamageMultiplier(player(s), WeaponForm.GRIP));
		check(Math.abs(pierceExtra - 1.0f) < 1.0E-4f, "Weapon Mastery should give Pierce +100% damage, got +" + pierceExtra);
		float chargeExtra = server.computeOnServer(s -> SkillTree.weaponDamageMultiplier(player(s), WeaponForm.CHARGE)
				- SkillTree.weaponDamageMultiplier(player(s), WeaponForm.GRIP));
		check(Math.abs(chargeExtra - 0.75f) < 1.0E-4f, "Weapon Mastery should give Charge +75% damage, got +" + chargeExtra);
		// Spin: 2.25x the fire rate and +20% of base damage.
		float spinExtra = server.computeOnServer(s -> SkillTree.weaponDamageMultiplier(player(s), WeaponForm.SPIN)
				- SkillTree.weaponDamageMultiplier(player(s), WeaponForm.GRIP));
		check(near(spinExtra, 0.20f), "Weapon Mastery should give Spin +20% damage, got +" + spinExtra);
		float spinRate = server.computeOnServer(s -> SkillTree.shotsPerFire(player(s), WeaponForm.SPIN) * 20f
				/ SkillTree.fireCooldown(player(s), WeaponForm.SPIN));
		check(Math.abs(spinRate - 2.25f * 20f / WeaponForm.SPIN.cooldown) < 1.0E-4f, "Weapon Mastery should give Spin 2.25x fire rate, got " + spinRate + "/s");
		server.runCommand("jessemod skills set @a weapon_ultimate " + ultimateLevel);

		// Creative counts as a maxed tree.
		server.runCommand("gamemode creative @a");
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> SkillTree.maxEnergy(player(s))) == 200f
						&& server.computeOnServer(s -> Unlocks.has(player(s), Unlock.LEVITATE)),
				"in creative every skill should be maxed");
		server.runCommand("gamemode survival @a");
		ctx.waitTicks(3);
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
		server.runCommand("effect give @a minecraft:saturation infinite 255 true");
		refill();
	}

	// ---- Service Weapon: left-click fires, right-click aims --------------------

	private void testFiringAndAiming(ClientGameTestContext ctx) {
		ctx.getInput().lookAt(180f, 0f);
		ctx.waitTicks(2);

		// Switch form keybind: Grip -> Shatter.
		ctx.getInput().pressKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(3);
		WeaponForm form = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(form == WeaponForm.SHATTER, "switch form should go Grip -> Shatter, got " + form);

		// Left-click fires.
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(Math.abs(ammo() - (PowerConfig.MAX_AMMO - WeaponForm.SHATTER.ammoCost)) < 0.01f,
				"one left-click in Shatter should cost " + WeaponForm.SHATTER.ammoCost + " ammo, ammo is " + ammo());
		ctx.takeScreenshot("jessemod_hud_shatter_after_shot"); // 5-segment ring with one emptied

		// Right-click alone aims (uses the item) and does NOT fire.
		refill();
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(5);
		boolean aiming = ctx.computeOnClient(mc -> mc.player.isUsingItem() && ServiceWeaponItem.isWeapon(mc.player.getUseItem()));
		check(aiming, "holding right-click should aim the weapon");
		check(ammo() >= PowerConfig.MAX_AMMO - 0.01f, "aiming alone must not fire");
		ctx.takeScreenshot("jessemod_aiming");

		// Left-click while aiming still fires (vanilla would swallow this click).
		ctx.waitTicks(WeaponForm.SHATTER.cooldown);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(ammo() < PowerConfig.MAX_AMMO - 1f, "left-click while aiming should fire, ammo " + ammo());
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(2);

		// Spin: hold left-click to fire continuously.
		setForm(ctx, WeaponForm.SPIN);
		refill();
		ctx.waitTicks(WeaponForm.SHATTER.cooldown); // the cooldown is shared across forms
		ctx.getInput().holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_LEFT, 20);
		ctx.waitTicks(2);
		check(ammo() < PowerConfig.MAX_AMMO - WeaponForm.SPIN.ammoCost * 5, "holding left-click in Spin should fire repeatedly, ammo " + ammo());

		// Overheat, then regenerate.
		server.runOnServer(s -> PowerManager.get(player(s)).ammo = 1f);
		ctx.getInput().holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_LEFT, 4);
		ctx.waitTicks(2);
		check(server.computeOnServer(s -> PowerManager.get(player(s)).overheated), "running out of ammo should overheat the weapon");
		ctx.waitTicks(30);
		ctx.takeScreenshot("jessemod_hud_overheated"); // red ring refilling, OVERHEATED label
		ctx.waitTicks(PowerConfig.OVERHEAT_REGEN_DELAY + (int) (PowerConfig.MAX_AMMO / PowerConfig.OVERHEAT_REGEN_PER_TICK) + 10);
		check(!server.computeOnServer(s -> PowerManager.get(player(s)).overheated) && ammo() >= PowerConfig.MAX_AMMO,
				"ammo should regenerate to full and clear overheat");
		ctx.takeScreenshot("jessemod_hud_spin_full"); // 32 separate segments, all lit

		// With the weapon in hand, holding left-click on a block must not mine it.
		setForm(ctx, WeaponForm.GRIP);
		BlockPos dirt = base.offset(0, 0, -2);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState()));
		ctx.getInput().lookAt(dirt);
		ctx.waitTicks(2);
		ctx.getInput().holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_LEFT, 30); // bare hands break dirt in ~15 ticks
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> player(s).level().getBlockState(dirt).is(Blocks.DIRT)),
				"left-click with the weapon must shoot, not break blocks");
		refill();
	}

	/** Hold Switch Form: wheel opens, the mouse picks a form (camera stays still), release applies it. */
	private void testFormWheel(ClientGameTestContext ctx) {
		ctx.getInput().holdKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(6);
		check(ctx.computeOnClient(mc -> ClientFormWheel.isOpen()), "holding Switch Form should open the wheel");
		float yawBefore = ctx.computeOnClient(mc -> mc.player.getYRot());

		// Pierce sits at 126 degrees (clockwise from +X, screen space): down-left.
		double rad = Math.toRadians(ClientFormWheel.sectorCenterDeg(WeaponForm.PIERCE));
		// Vanilla only accumulates mouse motion while the window has focus, and the test window
		// runs unfocused, so feed the wheel the motion MouseHandlerMixin would deliver.
		ctx.runOnClient(mc -> ClientFormWheel.onMouseMoved(Math.cos(rad) * 120, Math.sin(rad) * 120));
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientFormWheel.selected()) == WeaponForm.PIERCE,
				"moving the mouse toward Pierce should select it, selected " + ctx.computeOnClient(mc -> ClientFormWheel.selected()));
		ctx.takeScreenshot("jessemod_form_wheel");
		ctx.getInput().releaseKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(4);
		WeaponForm picked = server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem()));
		check(picked == WeaponForm.PIERCE, "releasing the wheel on Pierce should switch to Pierce, got " + picked);
		float yawAfter = ctx.computeOnClient(mc -> mc.player.getYRot());
		check(Math.abs(yawAfter - yawBefore) < 0.01f, "the camera must not turn while the wheel is open");

		// Opening and releasing without moving changes nothing.
		ctx.getInput().holdKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(6);
		ctx.getInput().releaseKey(ModKeyMappings.SWITCH_FORM);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> ServiceWeaponItem.getForm(player(s).getMainHandItem())) == WeaponForm.PIERCE,
				"releasing the wheel without pointing should keep the current form");
		setForm(ctx, WeaponForm.GRIP);
	}

	// ---- Damage requirements ---------------------------------------------------

	private void testFormDamage(ClientGameTestContext ctx) {
		// Spin has the lowest damage, both per hit and per second.
		for (WeaponForm f : WeaponForm.values()) {
			if (f == WeaponForm.SPIN) continue;
			check(WeaponForm.SPIN.damage < f.damage, "Spin should hit softer than " + f);
		}
		float spinDps = WeaponForm.SPIN.damage * 20f / WeaponForm.SPIN.cooldown;
		float gripDps = WeaponForm.GRIP.damage * 20f / WeaponForm.GRIP.cooldown;
		check(spinDps < gripDps, "Spin DPS " + spinDps + " should be below Grip DPS " + gripDps);

		// Shatter one-shots a zombie at 3 m.
		clearArena();
		refill();
		Vec3 close = floorPos(0, 3);
		spawnZombie(close);
		setForm(ctx, WeaponForm.SHATTER);
		ctx.getInput().lookAt(base.offset(0, 1, 3));
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		ctx.takeScreenshot("jessemod_shot_shatter"); // embers + smoke, muzzle puff
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> zombiesNear(s, close, 1.5).isEmpty()), "Shatter at 3 m should one-shot a zombie");

		// ...but not at 10 m: even with every pellet landing, falloff leaves it under a zombie's health.
		clearArena();
		refill();
		Vec3 mid = floorPos(0, 10);
		spawnZombie(mid);
		// Chest height: the block-centre aim (1.5 up) is on the head zone's edge, and headshots would kill.
		ctx.runOnClient(mc -> mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, mid.add(0, 0.9, 0)));
		ctx.waitTicks(3 + WeaponForm.SHATTER.cooldown);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> !zombiesNear(s, mid, 1.5).isEmpty()), "Shatter at 10 m should not one-shot a zombie");

		// Pierce one-shots a zombie hiding behind a 1-block-thick wall.
		clearArena();
		refill();
		Vec3 behind = floorPos(0, 6);
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:cobblestone",
				base.getX() - 2, base.getY(), base.getZ() + 3, base.getX() + 2, base.getY() + 2, base.getZ() + 3));
		spawnZombie(behind);
		setForm(ctx, WeaponForm.PIERCE);
		ctx.getInput().lookAt(base.offset(0, 1, 6));
		ctx.waitTicks(3);
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(10);
		ctx.takeScreenshot("jessemod_hud_pierce_charging"); // 3-segment ring + inner charge arc half full
		ctx.waitTicks(WeaponForm.PIERCE.cooldown + 6 - 10);
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		ctx.takeScreenshot("jessemod_shot_pierce"); // white beam, blue soul fire at the end
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> zombiesNear(s, behind, 1.5).isEmpty()),
				"Pierce should one-shot a zombie through a 1-block wall");

		// Charge, 1 round: 3-block blast. Kills the target, spares a zombie 5 blocks away.
		clearArena();
		refill();
		Vec3 target = floorPos(0, 9);
		Vec3 outside = floorPos(5, 9);
		spawnZombie(target);
		spawnZombie(outside);
		setForm(ctx, WeaponForm.CHARGE);
		ctx.takeScreenshot("jessemod_weapon_charge_model"); // first-person Charge-form texture
		ctx.getInput().lookAt(base.offset(0, 1, 9));
		ctx.waitTicks(3);
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(12); // first round loads at 8 ticks, the second at 20
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		check(server.computeOnServer(s -> zombiesNear(s, target, 1.0).isEmpty()), "a 1-round Charge shot should kill the target");
		float outsideHealth = server.computeOnServer(s -> zombiesNear(s, outside, 1.0).getFirst().getHealth());
		check(outsideHealth == 20f, "a 1-round blast (3 blocks) should not reach a zombie 5 blocks away, its health " + outsideHealth);

		// Charge, 3 rounds: 11-block blasts reach bystanders 3 and 9 blocks away.
		clearArena();
		refill();
		Vec3 bystander = floorPos(3, 9);
		Vec3 farBystander = floorPos(-9, 9);
		spawnZombie(target);
		spawnZombie(bystander);
		spawnZombie(farBystander);
		ctx.getInput().lookAt(base.offset(0, 1, 9));
		ctx.waitTicks(3);
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT); // 40 ticks: enough for all 3 rounds
		ctx.waitTicks(24);
		ctx.takeScreenshot("jessemod_hud_charge_two_rounds"); // inner arc: 2 of 3 stages white
		ctx.waitTicks(16);
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		check(server.computeOnServer(s -> zombiesNear(s, target, 1.0).isEmpty()), "a full Charge volley should kill the target");
		float farHealth = server.computeOnServer(s -> {
			List<Zombie> left = zombiesNear(s, farBystander, 1.0);
			return left.isEmpty() ? 0f : left.getFirst().getHealth();
		});
		check(farHealth < 20f, "a 3-round volley's 11-block blast should reach a zombie 9 blocks away, its health " + farHealth);
		// Balance: Pierce holds 2 shots, Charge 3 rounds, and one full Charge volley uses the whole magazine.
		check(server.computeOnServer(s -> ServiceWeaponItem.shotsPerFullAmmo(player(s), WeaponForm.PIERCE)) == 2, "Pierce should hold 2 shots");
		check(server.computeOnServer(s -> ServiceWeaponItem.shotsPerFullAmmo(player(s), WeaponForm.CHARGE)) == 3, "Charge should hold 3 rounds");
		// Overheated = the magazine hit exactly zero (it's already refilling by now).
		check(server.computeOnServer(s -> PowerManager.get(player(s)).overheated),
				"a fully charged 3-round shot should empty the magazine (overheat), ammo " + ammo());
		float bystanderHealth = server.computeOnServer(s -> {
			List<Zombie> left = zombiesNear(s, bystander, 1.0);
			return left.isEmpty() ? 0f : left.getFirst().getHealth();
		});
		check(bystanderHealth < 20f, "the Charge blast radius should reach a mob 3 blocks away, its health " + bystanderHealth);

		// The Charge trail stays whole for the round's flight and goes when it detonates.
		clearArena();
		refill();
		server.runCommand("time set noon"); // daylight for the screenshot; the arena has no zombies to burn
		ctx.getInput().lookAt(base.offset(0, 2, 60));
		ctx.waitTicks(3);
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(12);
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30); // well past a dust particle's normal lifetime
		ctx.takeScreenshot("jessemod_charge_trail"); // the line runs back to near the gun
		server.runCommand("time set midnight");
		java.util.concurrent.atomic.AtomicReference<ChargeRoundEntity> round = new java.util.concurrent.atomic.AtomicReference<>();
		int points = ctx.computeOnClient(mc -> {
			List<ChargeRoundEntity> rounds = mc.level.getEntitiesOfClass(ChargeRoundEntity.class, mc.player.getBoundingBox().inflate(120));
			if (rounds.isEmpty()) return -1;
			round.set(rounds.getFirst());
			return rounds.getFirst().trailPoints();
		});
		check(points >= 100, "a Charge round 30 ticks into its flight should still show its whole trail, points " + points);
		ctx.waitTicks(70); // past its 80-tick life: it has detonated
		check(ctx.computeOnClient(mc -> round.get().isRemoved() && round.get().trailPoints() == 0),
				"the Charge trail should go once the round detonates");

		setForm(ctx, WeaponForm.GRIP);
		clearArena();
	}

	/** Exercise real mastery shots with Firepower to check how their damage bonuses stack. */
	private void testWeaponMastery(ClientGameTestContext ctx) {
		server.runCommand("jessemod skills set @a weapon_ultimate 1");
		server.runCommand("jessemod skills set @a weapon_damage 3");
		float gripBody = WeaponForm.GRIP.damage * 1.75f;
		for (int rank : new int[] {0, 40, 80}) {
			clearArena();
			server.runCommand("jessemod skills mastery set @a weapon_ultimate " + rank);
			int first = spawnTestZombie(floorPos(0, -6), 100f, 0);
			int next = spawnTestZombie(floorPos(4, -6), 100f, 0);
			int ally = spawnTestZombie(floorPos(2, -6), 100f, 0);
			int blocked = spawnTestZombie(floorPos(-2, -6), 100f, 0);
			server.runOnServer(s -> {
				player(s).level().getEntity(ally).setAttached(ModAttachments.SEIZED_BY, player(s).getUUID());
				PowerState state = PowerManager.get(player(s));
				state.ammo = 50;
				state.ammoRegenDelay = PowerConfig.AMMO_REGEN_DELAY;
			});
			fill(-1, 0, -7, -1, 2, -5, "minecraft:stone");
			aimAt(ctx, floorPos(0, -6).add(0, 0.9, 0));
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(5);
			float initialHit = gripBody + WeaponForm.GRIP.damage * rank / 200f;
			check(near(healthLost(first), initialHit + (rank == 80 ? gripBody : 0f))
							&& near(healthLost(next), rank > 0 ? gripBody : 0f),
					"Grip at rank " + rank + " dealt " + healthLost(first) + " to the first enemy and " + healthLost(next) + " to the next");
			check(near(healthLost(ally), 0) && near(healthLost(blocked), 0), "ricochets must respect allies and cover");
			check(near(ammo(), 50), "a Grip shot should refund its cost exactly once");
		}

		// At 250%, every shot returns once. Only some take a third hop back to the second enemy.
		clearArena();
		server.runCommand("jessemod skills mastery set @a weapon_ultimate 100");
		check(near(SkillTree.gripBounceChance(100), 2.5f), "max Grip should have a 50% chance of a third bounce");
		int original = spawnTestZombie(floorPos(0, -6), 500f, 0);
		int ricochet = spawnTestZombie(floorPos(4, -6), 500f, 0);
		aimAt(ctx, floorPos(0, -6).add(0, 0.9, 0));
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getRandom().setSeed(0L);
			WeaponFiring.onTrigger(p, true);
			for (int i = 0; i < 15 * WeaponForm.GRIP.cooldown; i++) WeaponFiring.tick(p, PowerManager.get(p));
			WeaponFiring.onTrigger(p, false);
		});
		float volley = 16 * gripBody;
		check(near(healthLost(original), 2 * volley + 16 * WeaponForm.GRIP.damage * 0.50f)
						&& healthLost(ricochet) > volley && healthLost(ricochet) < 2 * volley,
				"250% should guarantee a return with a chance of a third bounce, got " + healthLost(original) + " and " + healthLost(ricochet));

		// Four shells at 1.5 shots/s span 40 ticks, including the fractional tick between shots.
		clearArena();
		refill();
		server.runCommand("jessemod skills mastery set @a weapon_ultimate 50");
		setForm(ctx, WeaponForm.SHATTER);
		ctx.waitTicks(WeaponForm.GRIP.cooldown);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(SkillTree.pellets(p, WeaponForm.SHATTER) == 13, "half mastery should give Shatter 13 pellets");
			check(near(SkillTree.weaponDamageMultiplier(p, WeaponForm.SPIN), 2.35f)
					&& near(SkillTree.ammoCost(p, WeaponForm.SPIN), WeaponForm.SPIN.ammoCost * 5f / 24f),
					"Spin damage and cost at 50 points");
			check(near(SkillTree.weaponDamageMultiplier(p, WeaponForm.CHARGE), 2.875f), "half mastery should add 112.5% Charge damage");
			PowerState state = PowerManager.get(p);
			WeaponFiring.onTrigger(p, true);
			for (int tick = 1; tick < 40; tick++) WeaponFiring.tick(p, state);
			check(near(state.ammo, 25), "only three Shatter shells should fire by tick 39");
			WeaponFiring.tick(p, state);
			WeaponFiring.onTrigger(p, false);
			check(near(state.ammo, 0), "the fourth Shatter shell should fire on tick 40");
		});
		server.runCommand("jessemod skills mastery set @a weapon_ultimate 100");
		refill();
		ctx.waitTicks(16);
		int close = spawnTestZombie(floorPos(0, -2), 100f, 0);
		aimAt(ctx, floorPos(0, -2).add(0, 0.7, 0));
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(near(healthLost(close), 14 * WeaponForm.SHATTER.damage * 1.75f)
						&& server.computeOnServer(s -> SkillTree.fireCooldown(player(s), WeaponForm.SHATTER)) == 10,
				"max Shatter should fire 14 pellets twice a second, damage " + healthLost(close));

		clearArena();
		refill();
		setForm(ctx, WeaponForm.SPIN);
		ctx.waitTicks(8);
		int spin = spawnTestZombie(floorPos(0, -3), 100f, 0);
		aimAt(ctx, floorPos(0, -3).add(0, 0.9, 0));
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(near(healthLost(spin), 2 * WeaponForm.SPIN.damage * 2.75f)
						&& near(ammo(), PowerConfig.MAX_AMMO - 2 * WeaponForm.SPIN.ammoCost / 6),
				"two Spin bullets should use 1/6 ammo each and add +100% to Firepower, ammo " + ammo() + ", damage " + healthLost(spin));

		// One beam hits a head and an elevated body on each side of the range threshold.
		clearArena();
		refill();
		fill(-2, -1, -39, 2, -1, -15, "minecraft:stone");
		fill(-2, 0, -39, 2, 4, -15, "minecraft:air");
		fill(0, 0, -12, 0, 0, -12, "minecraft:stone");
		fill(0, 0, -36, 0, 0, -36, "minecraft:stone");
		int nearHead = spawnTestZombie(floorPos(0, -8), 500f, 0);
		int nearBody = spawnTestZombie(floorPos(0, -12).add(0, 1, 0), 500f, 0);
		int farHead = spawnTestZombie(floorPos(0, -32), 500f, 0);
		int farBody = spawnTestZombie(floorPos(0, -36).add(0, 1, 0), 500f, 0);
		setForm(ctx, WeaponForm.PIERCE);
		ctx.getInput().lookAt(180f, 0f);
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		float body = WeaponForm.PIERCE.damage * 2.75f;
		float head = WeaponForm.PIERCE.damage * (2.75f + PowerConfig.HEADSHOT_MULTIPLIER - 1f + 1.50f);
		check(near(healthLost(nearHead), head) && near(healthLost(nearBody), body)
						&& near(healthLost(farHead), 2 * head) && near(healthLost(farBody), 2 * body),
				"Pierce should double final damage only for hits at long range, got "
						+ healthLost(nearHead) + ", " + healthLost(nearBody) + ", " + healthLost(farHead) + ", " + healthLost(farBody));
		check(near(SkillTree.pierceRangeDamageMultiplier(100, 29.999), 1f)
						&& near(SkillTree.pierceRangeDamageMultiplier(100, 30), 2f),
				"Pierce distance bonus starts at 30 blocks");
		check(near(SkillTree.pierceRangeDamageMultiplier(0, 30), 1f)
						&& near(SkillTree.pierceRangeDamageMultiplier(50, 30), 1.5f),
				"Pierce distance bonus should scale with mastery");

		clearArena();
		setForm(ctx, WeaponForm.CHARGE);
		fill(-4, 0, -10, 4, 5, -10, "minecraft:stone");
		ctx.waitTicks(20);
		for (int stage = 0; stage < 3; stage++) {
			int index = stage;
			int ticks = 4 + 6 * stage;
			check(server.computeOnServer(s -> ServiceWeaponItem.chargeRounds(player(s), ticks - 1) == index
							&& ServiceWeaponItem.chargeRounds(player(s), ticks) == index + 1)
					&& ctx.computeOnClient(mc -> ServiceWeaponItem.chargeStageFill(mc.player, WeaponForm.CHARGE, index, ticks - 1) < 1f
							&& ServiceWeaponItem.chargeStageFill(mc.player, WeaponForm.CHARGE, index, ticks) == 1f),
					"both sides should load round " + (stage + 1) + " on tick " + ticks);
		}
		check(server.computeOnServer(s -> near(ChargeRoundEntity.blastCenterDamage(player(s)), PowerConfig.CHARGE_BLAST_DAMAGE * 3.25f)),
				"max Charge should add 150% blast damage");
		check(fireChargeTracked(ctx, 18).size() == 3, "max Charge should fire all three rounds after 18 ticks");
		giveTestKit(ctx);
	}

	// ---- Launch ---------------------------------------------------------------

	private void testLaunch(ClientGameTestContext ctx) {
		refill();
		BlockPos block = base.offset(0, 0, 4);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(block, Blocks.COBBLESTONE.defaultBlockState()));
		ctx.getInput().lookAt(block);
		ctx.waitTicks(4);
		BlockPos highlighted = ctx.computeOnClient(mc -> ClientAbilityController.highlightedBlock());
		check(block.equals(highlighted), "looking at cobblestone should highlight it, highlighted " + highlighted);
		check(ctx.computeOnClient(mc -> ClientAbilityController.outlineVisible()), "with the weapon in hand the outline should show");

		// Weapon not in hand (an empty hotbar slot): the target is still picked, but no outline is drawn.
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[8]);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> !ClientAbilityController.outlineVisible() && block.equals(ClientAbilityController.highlightedBlock())),
				"without the weapon in hand the outline should hide (the block is still the Launch target)");
		ctx.takeScreenshot("jessemod_launch_no_outline_without_weapon");
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		ctx.waitTicks(3);

		// Grab, then cancel: the block flies home and is placed again; energy refunded.
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> player(s).level().getBlockState(block).isAir()), "Launch should rip the block out");
		ctx.getInput().lookAt(180f, -10f); // look away so the block has to travel back
		ctx.waitTicks(5);
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(25);
		check(server.computeOnServer(s -> player(s).level().getBlockState(block).is(Blocks.COBBLESTONE)),
				"Cancel Launch should put the block back where it came from");
		check(heldCount() == 0, "nothing should be held after cancelling");
		check(server.computeOnServer(s -> PowerManager.get(player(s)).energy) >= PowerConfig.MAX_ENERGY - 1f,
				"cancelling should refund the Launch energy");

		testLaunchBodies(ctx);
		testLaunchMultiple(ctx);
		testLaunchDensity();
		testLaunchArrows(ctx);
		testLaunchFromInventory(ctx);
		clearArena();
	}

	/** The objects the player holds right now (server side). */
	private List<LaunchedBlockEntity> heldObjects(MinecraftServer s) {
		return LaunchAbility.getHeld(player(s), PowerManager.get(player(s)));
	}

	/** A pick-up-able arrow dropped at {@code pos} (it falls and lies on the floor). */
	private int spawnArrow(Vec3 pos) {
		return server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			Arrow arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
			arrow.setPos(pos.x, pos.y + 0.3, pos.z);
			arrow.pickup = AbstractArrow.Pickup.ALLOWED;
			level.addFreshEntity(arrow);
			return arrow.getId();
		});
	}

	private float zombieHealth(Vec3 at) {
		return server.computeOnServer(s -> {
			List<Zombie> z = zombiesNear(s, at, 1.0);
			return z.isEmpty() ? 0f : z.getFirst().getHealth();
		});
	}

	/** Arrows: grabbed before blocks, drop as an item on cancel, and hit the mob behind the target too. */
	private void testLaunchArrows(ClientGameTestContext ctx) {
		check(PowerConfig.LAUNCH_ARROW_DAMAGE < PowerConfig.LAUNCH_DENSE_DAMAGE
						&& PowerConfig.LAUNCH_ARROW_DAMAGE > PowerConfig.LAUNCH_BASE_DAMAGE + PowerConfig.LAUNCH_HARDNESS_DAMAGE_CAP
						&& PowerConfig.LAUNCH_ARROW_DAMAGE > PowerConfig.LAUNCH_MOB_DAMAGE,
				"arrows should hit harder than ordinary blocks and bodies, but less than dense objects");
		clearArena();
		refill();
		BlockPos block = base.offset(2, 0, 5);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(block, Blocks.COBBLESTONE.defaultBlockState()));
		int arrowId = spawnArrow(floorPos(0, 3));
		ctx.getInput().lookAt(block);
		ctx.waitTicks(15); // let the arrow land
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedProjectile() != null
						&& ClientAbilityController.highlightedProjectile().getId() == arrowId),
				"an arrow nearby should be highlighted instead of the block you look at");
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedBlock() == null),
				"the block should not be outlined while an arrow takes priority");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isProjectile()), "Launch should pick up the arrow");
		check(server.computeOnServer(s -> player(s).level().getEntity(arrowId) == null), "the real arrow should be gone once picked up");
		check(server.computeOnServer(s -> player(s).level().getBlockState(block).is(Blocks.COBBLESTONE)), "the block should be left alone");
		ctx.takeScreenshot("jessemod_launch_arrow_held");
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> !player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(6),
				i -> i.getItem().is(Items.ARROW)).isEmpty()), "a cancelled arrow should drop as an arrow item");

		// Collateral: target 8 blocks ahead, one zombie right behind it, one off to the side.
		// Launch damage skills off (catching arrows needs Projectiles 1): with the tree maxed a caught
		// arrow deals 18 x 2.25 and its 75% collateral both one-shot a 20 HP zombie, so there'd be
		// nothing left to compare. The levels are put back afterwards.
		int powerLevel = server.computeOnServer(s -> SkillTree.data(player(s)).level(SkillNode.LAUNCH_POWER));
		int projectileLevel = server.computeOnServer(s -> SkillTree.data(player(s)).level(SkillNode.LAUNCH_PROJECTILES));
		server.runCommand("jessemod skills set @a launch_power 0");
		server.runCommand("jessemod skills set @a launch_projectiles 1");
		clearArena();
		refill();
		Vec3 target = floorPos(0, 8);
		Vec3 behind = floorPos(0, 10);
		Vec3 aside = floorPos(4, 10);
		spawnZombie(target);
		spawnZombie(behind);
		spawnZombie(aside);
		spawnArrow(floorPos(0, 2));
		ctx.getInput().lookAt(base.offset(0, 1, 8));
		ctx.waitTicks(15);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(6);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isProjectile()),
				"Launch should grab the arrow even while looking at a mob");
		int frontId = server.computeOnServer(s -> zombiesNear(s, target, 1.0).getFirst().getId());
		check(ctx.computeOnClient(mc -> ClientAbilityController.glowTarget() != null && ClientAbilityController.glowTarget().getId() == frontId),
				"the zombie under the crosshair (not the one behind it) should be the throw target");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(25);
		float targetHp = zombieHealth(target);
		float behindHp = zombieHealth(behind);
		float asideHp = zombieHealth(aside);
		check(targetHp < 20f, "the launched arrow should hit its target, health " + targetHp);
		check(behindHp < 20f, "the arrow should also hit the zombie right behind the target, health " + behindHp);
		check(behindHp > targetHp, "collateral damage should be less than the direct hit: " + behindHp + " vs " + targetHp);
		check(asideHp == 20f, "a zombie off to the side should not be hit, health " + asideHp);
		server.runCommand("jessemod skills set @a launch_power " + powerLevel);
		server.runCommand("jessemod skills set @a launch_projectiles " + projectileLevel);
		clearArena();
	}

	/** Sneak + Launch takes a block from the offhand, then the hotbar right of the weapon, then left of it. */
	private void testLaunchFromInventory(ClientGameTestContext ctx) {
		clearArena();
		refill();
		// The example from the design: weapon on hotbar 3, food on 4, blocks on 2 and 5 -> hotbar 5.
		server.runOnServer(s -> {
			Inventory inv = player(s).getInventory();
			inv.clearContent();
			inv.setItem(2, new ItemStack(ModItems.SERVICE_WEAPON));
			inv.setItem(3, new ItemStack(Items.BREAD, 3));
			inv.setItem(1, new ItemStack(Items.STONE, 5));
			inv.setItem(4, new ItemStack(Items.DIRT, 5));
		});
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[2]);
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> player(s).getInventory().getSelectedSlot() == 2), "hotbar 3 should be selected");
		check(server.computeOnServer(s -> LaunchAbility.findInventoryBlockSlot(player(s)) == 4),
				"with blocks on both sides, the nearest one to the right of the weapon (hotbar 5) should be used");
		check(ctx.computeOnClient(mc -> ClientAbilityController.inventoryLaunchSlot()) == -1, "no inventory preview without sneak");
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.inventoryLaunchSlot()) == 4, "preview should predict the server's dirt slot");
		ctx.runOnClient(HudRegressionChecks::emptyInventorySlot);
		ctx.takeScreenshot("jessemod_inventory_preview");
		server.runOnServer(s -> {
			PowerState state = PowerManager.get(player(s));
			state.energy = 0;
			state.energyRegenDelay = 6;
		});
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.inventoryLaunchSlot()) == -1, "no preview without enough energy");
		refill();
		ctx.waitTicks(3);
		ctx.getInput().releaseKey(options -> options.keyShift);

		sneakLaunch(ctx);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isFromInventory()
				&& heldObjects(s).getFirst().getBlockState().is(Blocks.DIRT)), "Sneak + Launch should hold a dirt block from hotbar 5");
		check(server.computeOnServer(s -> player(s).getInventory().getItem(4).getCount() == 4), "one dirt should be used up");
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(20);
		check(heldCount() == 0, "nothing should be held after cancelling");
		check(server.computeOnServer(s -> player(s).getInventory().countItem(Items.DIRT) == 5),
				"a cancelled inventory block should come back to the inventory");

		// The offhand comes first.
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 2)));
		check(server.computeOnServer(s -> LaunchAbility.findInventoryBlockSlot(player(s)) == Inventory.SLOT_OFFHAND),
				"a block in the offhand should be used first");
		// Nothing launchable to the right (just food): the left side is used.
		server.runOnServer(s -> {
			player(s).setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			player(s).getInventory().setItem(4, ItemStack.EMPTY);
		});
		check(server.computeOnServer(s -> LaunchAbility.findInventoryBlockSlot(player(s)) == 1),
				"with no blocks to the right of the weapon, the nearest one to the left (hotbar 2) should be used");
		// Non-block items and blocks outside the hotbar are never used.
		server.runOnServer(s -> {
			Inventory inv = player(s).getInventory();
			inv.setItem(1, ItemStack.EMPTY);
			inv.setItem(5, new ItemStack(Items.STICK, 4));
			inv.setItem(20, new ItemStack(Items.STONE, 5)); // main inventory, not the hotbar
		});
		check(server.computeOnServer(s -> LaunchAbility.findInventoryBlockSlot(player(s)) == -1), "no hotbar blocks: nothing to pick");
		refill();
		sneakLaunch(ctx);
		check(heldCount() == 0, "Sneak + Launch with no hotbar blocks should fail");
		check(energy() >= PowerConfig.MAX_ENERGY - 0.01f, "a failed pick should cost no energy");

		// Dense blocks from the inventory hit hard and also hit the zombie behind the target.
		clearArena();
		refill();
		Vec3 target = floorPos(0, 8);
		Vec3 behind = floorPos(0, 10);
		spawnZombie(target);
		spawnZombie(behind);
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.OBSIDIAN, 1)));
		ctx.getInput().lookAt(base.offset(0, 1, 8));
		ctx.waitTicks(3);
		sneakLaunch(ctx);
		check(server.computeOnServer(s -> player(s).getOffhandItem().isEmpty()), "the offhand obsidian should be used up");
		ctx.waitTicks(4);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(25);
		check(zombieHealth(target) < 20f, "the obsidian should hit its target, health " + zombieHealth(target));
		check(zombieHealth(behind) < 20f, "dense blocks should also hit the zombie behind the target, health " + zombieHealth(behind));

		// Arrows: Sneak + Launch takes one from the offhand, like a block. Thrown with no glowing
		// target, it flies straight at the crosshair (here a spot up and to the right on a wall).
		clearArena();
		refill();
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone",
				base.getX() - 4, base.getY(), base.getZ() + 8, base.getX() + 4, base.getY() + 5, base.getZ() + 8));
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 3)));
		ctx.getInput().lookAt(base.offset(2, 3, 8));
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> LaunchAbility.findInventoryBlockSlot(player(s)) == Inventory.SLOT_OFFHAND),
				"Sneak + Launch should pick the offhand arrows");
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		check(ctx.computeOnClient(mc -> ClientAbilityController.inventoryLaunchSlot()) == Inventory.SLOT_OFFHAND, "preview should show offhand arrows");
		ctx.takeScreenshot("jessemod_inventory_offhand");
		ctx.getInput().releaseKey(options -> options.keyShift);
		sneakLaunch(ctx);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isProjectile()),
				"Sneak + Launch should hold an arrow from the inventory");
		check(server.computeOnServer(s -> player(s).getOffhandItem().getCount() == 2), "one arrow should be used up");
		ctx.waitTicks(4);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(1);
		double aim = server.computeOnServer(s -> {
			List<LaunchedBlockEntity> flying = player(s).level().getEntitiesOfClass(LaunchedBlockEntity.class,
					player(s).getBoundingBox().inflate(12), LaunchedBlockEntity::isProjectile);
			if (flying.isEmpty()) return -1.0;
			LaunchedBlockEntity arrow = flying.getFirst();
			Vec3 toCrosshair = LaunchAbility.crosshairPoint(player(s)).subtract(arrow.center()).normalize();
			return arrow.getDeltaMovement().normalize().dot(toCrosshair);
		});
		check(aim > 0.999, "a thrown arrow should fly straight at the crosshair (direction match " + aim + ")");

		// Put things back the way the other tests expect.
		server.runOnServer(s -> {
			player(s).getInventory().clearContent();
			player(s).getInventory().setItem(0, new ItemStack(ModItems.SERVICE_WEAPON));
		});
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		ctx.waitTicks(3);
		clearArena();
	}

	private void sneakLaunch(ClientGameTestContext ctx) {
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		ctx.getInput().releaseKey(options -> options.keyShift);
		ctx.waitTicks(2);
	}

	private int heldCount() {
		return server.computeOnServer(s -> PowerManager.get(player(s)).heldIds.size());
	}

	/** A mob at <=25% health can be picked up: it dies, its body is held; cancelling makes it vanish. */
	private void testLaunchBodies(ClientGameTestContext ctx) {
		clearArena();
		refill();
		Vec3 healthyPos = floorPos(-3, 6);
		Vec3 weakPos = floorPos(3, 6);
		spawnZombie(healthyPos);
		spawnZombie(weakPos);
		ctx.waitTicks(3);
		server.runOnServer(s -> zombiesNear(s, weakPos, 1.0).getFirst().setHealth(4f)); // 20% health

		ctx.getInput().lookAt(base.offset(-3, 1, 6));
		ctx.waitTicks(4);
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedMob() == null),
				"a full-health zombie must not be pickable");

		ctx.getInput().lookAt(base.offset(3, 1, 6));
		ctx.waitTicks(4);
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedMob() instanceof Zombie),
				"a zombie at 20% health should be highlighted for pickup");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> zombiesNear(s, weakPos, 2.0).isEmpty()), "picking up a mob kills it");
		check(heldCount() == 1, "its body should now be held, held " + heldCount());
		ctx.takeScreenshot("jessemod_launch_body");

		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(10);
		check(heldCount() == 0, "cancel should drop the body");
		check(server.computeOnServer(s -> player(s).level().getEntitiesOfClass(LaunchedBlockEntity.class,
						new AABB(base).inflate(20)).isEmpty()),
				"a cancelled body disappears");
		check(server.computeOnServer(s -> zombiesNear(s, weakPos, 2.0).isEmpty()), "a cancelled body stays dead");
	}

	/** Hold three objects (Launch, then right-click twice) and throw them all at once. */
	private void testLaunchMultiple(ClientGameTestContext ctx) {
		// --- three objects, three targets: one each ---
		clearArena();
		refill();
		BlockPos left = base.offset(-2, 0, 3);
		BlockPos right = base.offset(2, 0, 3);
		server.runOnServer(s -> {
			player(s).level().setBlockAndUpdate(left, Blocks.COBBLESTONE.defaultBlockState());
			player(s).level().setBlockAndUpdate(right, Blocks.COBBLESTONE.defaultBlockState());
		});
		Vec3 weakPos = floorPos(0, 5);
		spawnZombie(weakPos);
		ctx.waitTicks(3);
		server.runOnServer(s -> zombiesNear(s, weakPos, 1.0).getFirst().setHealth(4f));

		ctx.getInput().lookAt(left);
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(3);
		ctx.getInput().lookAt(right);
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(3);
		ctx.getInput().lookAt(base.offset(0, 1, 5));
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(4);
		check(heldCount() == 3, "Launch + two right-clicks should hold 3 objects (2 blocks + 1 body), held " + heldCount());
		check(server.computeOnServer(s -> PowerManager.get(player(s)).energy) <= PowerConfig.MAX_ENERGY - 3 * PowerConfig.LAUNCH_COST + 2f,
				"each object costs Launch energy");

		Vec3[] huskSpots = {floorPos(-2, 12), floorPos(0, 12), floorPos(2, 12)};
		for (Vec3 p : huskSpots) {
			server.runCommand(String.format("summon minecraft:husk %.1f %.1f %.1f {NoAI:1b,PersistenceRequired:1b}", p.x, p.y, p.z));
		}
		ctx.waitTicks(3);
		ctx.getInput().lookAt(base.offset(0, 1, 12));
		ctx.waitTicks(4);
		int glowing = ctx.computeOnClient(mc -> ClientAbilityController.glowTargets().size());
		check(glowing == 3, "three husks in view should all be marked as targets, got " + glowing);
		ctx.takeScreenshot("jessemod_launch_three_targets");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(25);
		for (Vec3 p : huskSpots) {
			float health = server.computeOnServer(s -> {
				List<Husk> found = player(s).level().getEntitiesOfClass(Husk.class, new AABB(p, p).inflate(1.5));
				return found.isEmpty() ? 0f : found.getFirst().getHealth();
			});
			check(health < 20f, "each husk should take one object, one at " + p + " has " + health);
		}

		// --- three objects, one target: all on it ---
		clearArena();
		refill();
		BlockPos[] blocks = {base.offset(-2, 0, 3), base.offset(0, 0, 3), base.offset(2, 0, 3)};
		server.runOnServer(s -> {
			for (BlockPos b : blocks) player(s).level().setBlockAndUpdate(b, Blocks.COBBLESTONE.defaultBlockState());
		});
		for (int i = 0; i < blocks.length; i++) {
			ctx.getInput().lookAt(blocks[i]);
			ctx.waitTicks(3);
			if (i == 0) ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
			else ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			ctx.waitTicks(3);
		}
		check(heldCount() == 3, "should hold 3 blocks, held " + heldCount());
		Vec3 lone = floorPos(0, 12);
		spawnZombie(lone);
		ctx.waitTicks(3);
		ctx.getInput().lookAt(base.offset(0, 1, 12));
		ctx.waitTicks(4);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(25);
		check(server.computeOnServer(s -> zombiesNear(s, lone, 2.0).isEmpty()),
				"three cobblestone blocks into one zombie (3 x 11 damage) should kill it");
	}

	/** Count accepted hits per object so one oversized damage event cannot satisfy a double-hit check. */
	private static final class LaunchTarget extends Zombie {
		final Map<Integer, Integer> hits = new LinkedHashMap<>();

		LaunchTarget(ServerLevel level, Vec3 pos) {
			super(level);
			setPos(pos);
			setNoAi(true);
			getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
			getAttribute(Attributes.ARMOR).setBaseValue(0);
			setHealth(200);
		}

		@Override
		public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
			boolean hurt = super.hurtServer(level, source, amount);
			if (hurt && source.getDirectEntity() instanceof LaunchedBlockEntity object) {
				hits.merge(object.getId(), 1, Integer::sum);
			}
			return hurt;
		}
	}

	private void testLaunchMastery(ClientGameTestContext ctx) {
		for (int rank : new int[] {0, 25, 50}) {
			clearArena();
			refill();
			server.runCommand("jessemod skills mastery set @a launch_mastery " + rank);
			int target = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				LaunchTarget dummy = new LaunchTarget(p.level(), floorPos(0, -10));
				p.level().addFreshEntity(dummy);
				dummy.setHealth(50 + rank);
				check(LaunchAbility.isPickableMob(p, dummy), "pickup at the exact threshold, rank " + rank);
				dummy.setHealth(51 + rank);
				check(!LaunchAbility.isPickableMob(p, dummy), "reject pickup above the threshold, rank " + rank);
				dummy.setHealth(200);
				p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 3));
				for (int i = 0; i < 3; i++) LaunchAbility.grabFromInventory(p);
				check(heldObjects(s).size() == 3, "the test should launch three objects");
				// With this seed exactly one of the first three rolls is below 50%.
				p.getRandom().setSeed(0L);
				LaunchAbility.throwAll(p, List.of(dummy.getId()));
				return dummy.getId();
			});
			ctx.waitTicks(12);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				LaunchTarget dummy = (LaunchTarget) p.level().getEntity(target);
				int hits = rank == 0 ? 3 : rank == 25 ? 4 : 6;
				float perHit = LaunchDamage.forBlock(p.level(), base, Blocks.COBBLESTONE.defaultBlockState())
						* SkillTree.launchDamageMultiplier(p, false);
				check(dummy.hits.size() == 3 && dummy.hits.values().stream().allMatch(n -> n <= 2)
							&& dummy.hits.values().stream().mapToInt(Integer::intValue).sum() == hits
							&& near(dummy.getMaxHealth() - dummy.getHealth(), hits * perHit),
						"rank " + rank + " should register " + hits + " separate hits, got " + dummy.hits + " and " + dummy.getHealth() + " HP");
			});
		}

		// At maximum mastery the client should highlight a 50%-health mob, and the server should accept it.
		clearArena();
		refill();
		int weak = spawnTestZombie(floorPos(0, -5), 20f, 0);
		server.runOnServer(s -> ((Zombie) player(s).level().getEntity(weak)).setHealth(10f));
		aimAt(ctx, floorPos(0, -5).add(0, 1, 0));
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedMob() instanceof Zombie z && z.getId() == weak),
				"50% health should be highlighted with max Launch Mastery");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(heldCount() == 1, "max mastery should pick up the highlighted mob");
		int bodyTarget = spawnTestZombie(floorPos(0, -10), 100f, 0);
		aimAt(ctx, floorPos(0, -10).add(0, 1, 0));
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(15);
		check(near(healthLost(bodyTarget), 2 * PowerConfig.LAUNCH_MOB_DAMAGE * 1.4f), "the thrown body should hit twice");

		// A projectile's pass-through and a TNT blast each use the same roll as their direct victim.
		for (var item : List.of(Items.ARROW, Items.TNT)) {
			clearArena();
			refill();
			int direct = spawnTestZombie(floorPos(0, -9), 100f, 0);
			int behind = spawnTestZombie(floorPos(0, -11), 100f, 0);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item));
				LaunchAbility.grabFromInventory(p);
				LaunchAbility.throwAll(p, List.of(direct));
			});
			ctx.waitTicks(15);
			float primary = item == Items.ARROW ? PowerConfig.LAUNCH_ARROW_DAMAGE * 1.55f : PowerConfig.CHARGE_BLAST_DAMAGE;
			float secondary = item == Items.ARROW ? primary * PowerConfig.LAUNCH_COLLATERAL_FRACTION : primary * 0.5f;
			check(near(healthLost(direct), 2 * primary) && near(healthLost(behind), 2 * secondary),
					item + " should repeat each target's own damage, got " + healthLost(direct) + " and " + healthLost(behind));
			check(launchObjectCount() == 0 && itemCount(item) == 0, "one throw should consume one " + item);
		}
		checkFloorIntact("mastered TNT");
		giveTestKit(ctx);
	}

	/** Dense blocks/mobs (tags) hit harder; obsidian can now be launched. */
	private void testLaunchDensity() {
		BlockPos spot = base.offset(5, 0, -5);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(spot, Blocks.OBSIDIAN.defaultBlockState()));
		boolean ok = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			float obsidian = LaunchDamage.forBlock(level, spot, Blocks.OBSIDIAN.defaultBlockState());
			float anvil = LaunchDamage.forBlock(level, spot, Blocks.ANVIL.defaultBlockState());
			float dirt = LaunchDamage.forBlock(level, spot, Blocks.DIRT.defaultBlockState());
			float stone = LaunchDamage.forBlock(level, spot, Blocks.STONE.defaultBlockState());
			float golem = LaunchDamage.forMob(EntityTypes.IRON_GOLEM);
			float ravager = LaunchDamage.forMob(EntityTypes.RAVAGER);
			float zombie = LaunchDamage.forMob(EntityTypes.ZOMBIE);
			return obsidian > stone && anvil > stone && stone > dirt && golem > zombie && ravager > zombie
					&& LaunchAbility.isLaunchable(level, spot, level.getBlockState(spot));
		});
		check(ok, "dense blocks/mobs (obsidian, anvil, iron golem, ravager) should out-damage normal ones, and obsidian should be launchable");
	}

	private static List<Husk> husks(MinecraftServer s, Vec3 around) {
		return player(s).level().getEntitiesOfClass(Husk.class, new AABB(around, around).inflate(3));
	}

	// ---- Seize ----------------------------------------------------------------

	private void testSeize(ClientGameTestContext ctx) {
		refill();
		Vec3 pos = floorPos(3, 5);
		server.runCommand(String.format("summon minecraft:husk %.1f %.1f %.1f {PersistenceRequired:1b}", pos.x, pos.y, pos.z));
		ctx.waitTicks(3);

		ctx.getInput().lookAt(BlockPos.containing(pos).above());
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.seizeCandidate() == null), "a full-health husk should not be seizable");

		server.runOnServer(s -> seizable(s, pos).setHealth(3f));
		ctx.getInput().lookAt(BlockPos.containing(server.computeOnServer(s -> seizable(s, pos).position())).above());
		ctx.waitTicks(4);
		check(ctx.computeOnClient(mc -> ClientAbilityController.seizeCandidate() != null),
				"a weakened husk under the crosshair should show the Seize prompt");

		ctx.getInput().pressKey(ModKeyMappings.SEIZE);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> {
			UUID owner = seizable(s, pos).getAttached(ModAttachments.SEIZED_BY);
			return player(s).getUUID().equals(owner);
		}), "Seize should bind the husk to the player");
		ctx.waitTicks(40);
		check(!server.computeOnServer(s -> seizable(s, pos).getTarget() == player(s)), "a seized husk must never target its owner");

		// Its owner can still hurt it with aimed hits, but it's never a lock-on target or caught by area damage.
		check(server.computeOnServer(s -> Hitscan.canHit(player(s), seizable(s, pos))), "your own seized mob should be hittable by your shots");
		check(!server.computeOnServer(s -> Hitscan.isTargetable(player(s), seizable(s, pos))), "your own seized mob must never be a lock-on target");
		setForm(ctx, WeaponForm.GRIP);
		server.runOnServer(s -> {
			Husk husk = seizable(s, pos);
			husk.setNoAi(true); // hold still for the shot (setNoAi keeps the seize)
			husk.setHealth(husk.getMaxHealth());
		});
		ctx.getInput().lookAt(BlockPos.containing(server.computeOnServer(s -> seizableAny(s, pos).position())).above());
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(4);
		float shot = server.computeOnServer(s -> seizableAny(s, pos).getHealth());
		check(shot < 20f, "a shot at your own seized mob should hurt it, its health " + shot);
		check(server.computeOnServer(s -> player(s).getUUID().equals(seizableAny(s, pos).getAttached(ModAttachments.SEIZED_BY))),
				"hurting your seized mob should not release it");
		check(!server.computeOnServer(s -> seizableAny(s, pos).getTarget() == player(s)), "a seized mob you shot must not turn on you");
		server.runOnServer(s -> seizableAny(s, pos).setNoAi(false));
		refill();

		// Seized mobs glow blue for the client.
		int huskId = server.computeOnServer(s -> seizable(s, pos).getId());
		check(ctx.computeOnClient(mc -> {
			var husk = mc.level.getEntity(huskId);
			return husk != null && mc.shouldEntityAppearGlowing(husk) && husk.getTeamColor() == PowerConfig.SEIZED_GLOW_COLOR;
		}), "a seized husk should glow blue on the client");
		ctx.takeScreenshot("jessemod_seized_glow");

		// Out-of-combat fade: sped up for the test (20%/s, 2 s combat timeout).
		ctx.runOnClient(mc -> {
			PowerConfig.SEIZE_DECAY_PER_SECOND = 0.2f;
			PowerConfig.SEIZE_COMBAT_TIMEOUT_TICKS = 40;
		});
		// Just got hit by a (now gone) zombie: in combat, so no fading yet.
		spawnZombie(floorPos(5, 5));
		server.runOnServer(s -> {
			Zombie attacker = zombiesNear(s, floorPos(5, 5), 1.0).getFirst();
			Husk husk = seizable(s, pos);
			husk.setHealth(husk.getMaxHealth()); // it has been fading slowly (default rate) since the seize
			husk.setLastHurtByMob(attacker);
			attacker.discard();
		});
		ctx.waitTicks(25);
		float inCombat = server.computeOnServer(s -> seizable(s, pos).getHealth());
		check(inCombat == 20f, "a seized mob in combat should not fade, its health " + inCombat);
		ctx.waitTicks(60); // timeout over, then two 1-second fade steps (4 HP each)
		float fading = server.computeOnServer(s -> seizable(s, pos).getHealth());
		check(fading < 20f, "out of combat, a seized mob should lose health, its health " + fading);
		ctx.waitTicks(120); // 20%/s: dead within 5 s
		check(server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Husk.class, new AABB(pos, pos).inflate(12),
				h -> !h.isNoAi() && h.isAlive()).isEmpty()), "a seized mob left out of combat should fade until it dies");
		ctx.runOnClient(mc -> JesseModConfig.local.apply());
		clearArena();
	}

	/** Any husk near a spot (the seized one, while it is NoAI for a shot). */
	private static Husk seizableAny(MinecraftServer s, Vec3 around) {
		return player(s).level().getEntitiesOfClass(Husk.class, new AABB(around, around).inflate(8),
				h -> h.getAttached(ModAttachments.SEIZED_BY) != null).getFirst();
	}

	/** The AI-enabled husk near a spot (the Launch test's husk is NoAI). */
	private static Husk seizable(MinecraftServer s, Vec3 around) {
		return player(s).level().getEntitiesOfClass(Husk.class, new AABB(around, around).inflate(8), h -> !h.isNoAi()).getFirst();
	}

	// ---- Evade ----------------------------------------------------------------

	private void testEvade(ClientGameTestContext ctx) {
		refill();
		ctx.getInput().lookAt(180f, 0f); // face north
		ctx.waitTicks(5);
		Vec3 before = server.computeOnServer(s -> player(s).position());
		// Held: the dash keeps going, 10 blocks in 4 ticks (2.5 blocks a tick), and stops there even if still held.
		ctx.getInput().holdKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		ctx.getInput().releaseKey(ModKeyMappings.EVADE);
		ctx.waitTicks(2);
		Vec3 after = server.computeOnServer(s -> player(s).position());
		double moved = Math.hypot(after.x - before.x, after.z - before.z);
		check(moved > 8.5 && moved < 11.5, "a held Evade with no movement keys should dash ~10 blocks forward, moved " + moved);
		check(after.z < before.z, "facing north, the dash should go north (-Z)");

		// A tap only goes the tap distance, for the same energy.
		ctx.waitTicks(20); // evade cooldown
		setEnergy(PowerConfig.MAX_ENERGY);
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		Vec3 tapped = server.computeOnServer(s -> player(s).position());
		double tap = Math.hypot(tapped.x - after.x, tapped.z - after.z);
		check(tap > 3.0 && tap < 6.0, "a tapped Evade should dash ~" + PowerConfig.EVADE_TAP_DISTANCE + " blocks, moved " + tap);
		check(near(energy(), PowerConfig.MAX_ENERGY - PowerConfig.EVADE_COST), "a tap should cost a full Evade, energy " + energy());

		// Config: changing a value and applying it takes effect; defaults stay untouched.
		ctx.runOnClient(mc -> {
			JesseModConfig cheaper = JesseModConfig.local.copy();
			cheaper.evadeCost = 10f;
			cheaper.apply();
		});
		ctx.waitTicks(20); // evade cooldown
		setEnergy(PowerConfig.MAX_ENERGY);
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		float afterCheapDash = energy();
		ctx.runOnClient(mc -> JesseModConfig.local.apply());
		check(near(afterCheapDash, PowerConfig.MAX_ENERGY - 10f), "with evadeCost = 10 in the config, a dash should cost 10, energy " + afterCheapDash);
		check(JesseModConfig.defaults().evadeCost == 20f, "config defaults must not change when values are applied");

		// Parry = Sneak + Evade: no dash; half an Evade's energy up front, the other half only when it blocks.
		ctx.waitTicks(20); // evade cooldown
		clearArena();
		refill();
		float half = PowerConfig.EVADE_COST * 0.5f;
		ctx.getInput().lookAt(180f, 0f);
		ctx.waitTicks(3);
		Vec3 b3 = server.computeOnServer(s -> player(s).position());
		parry(ctx);
		Vec3 a3 = server.computeOnServer(s -> player(s).position());
		check(Math.hypot(a3.x - b3.x, a3.z - b3.z) < 0.5, "Sneak + Evade should parry, not dash");
		check(server.computeOnServer(s -> PowerManager.get(player(s)).parryTicks > 0), "Sneak + Evade should start a parry");
		check(ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0) > 0 && !ClientPowerState.parryLanded),
				"an accepted parry should display an active window");
		check(Math.abs(energy() - (PowerConfig.MAX_ENERGY - half)) < 0.01f, "starting a parry should cost half an Evade, energy " + energy());
		spawnZombie(a3.add(0, 0, -1.5));
		int arrowId = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			Zombie zombie = zombiesNear(s, a3, 3.0).getFirst();
			boolean hurt = p.hurtServer(level, level.damageSources().mobAttack(zombie), 4f);
			check(!hurt, "a parry should block a melee hit");
			check(zombie.getDeltaMovement().horizontalDistance() > 0.1, "a parried attacker should be knocked back");
			check(zombie.getHealth() < zombie.getMaxHealth() - 2f, "a parried hit (4, before armor) should be dealt back to the attacker, its health " + zombie.getHealth());
			zombie.discard();
			Arrow arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
			arrow.setPos(p.getX(), p.getY() + 1.0, p.getZ() - 3.0);
			arrow.setDeltaMovement(0, 0, 1.5); // straight at the player from the north
			level.addFreshEntity(arrow);
			return arrow.getId();
		});
		check(Math.abs(energy() - (PowerConfig.MAX_ENERGY - 2 * half)) < 0.01f,
				"a successful parry should cost a full Evade in total, energy " + energy());
		ctx.waitTicks(2);
		ctx.takeScreenshot("jessemod_parry_blocked");
		ctx.waitTicks(2);
		double arrowVz = server.computeOnServer(s -> {
			var arrow = player(s).level().getEntity(arrowId);
			return arrow == null ? 0.0 : arrow.getDeltaMovement().z;
		});
		// Full speed: vanilla's own bounce (when a hit is merely cancelled) is only ~0.15 blocks/tick.
		check(arrowVz < -1.0, "a parried arrow should fly straight back north at full speed, its z velocity " + arrowVz);
		check(ctx.computeOnClient(mc -> ClientPowerState.parryLanded), "the first block should reach the parry indicator");
		check(server.computeOnServer(s -> player(s).level().getEntity(arrowId) instanceof Arrow arrow && arrow.getOwner() == player(s)),
				"a parried arrow should become the parrying player's, so it hurts whoever it hits back");
		check(Math.abs(energy() - (PowerConfig.MAX_ENERGY - 2 * half)) < 0.01f,
				"blocking twice in one parry should not charge again, energy " + energy());
		ctx.waitTicks(10);
		check(server.computeOnServer(s -> PowerManager.get(player(s)).parryTicks == 0), "the parry window should end");
		check(ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0)) == 0f, "the parry indicator should expire");
		server.runCommand("kill @e[type=minecraft:arrow]");

		// A parry that blocks nothing costs only the first half.
		ctx.waitTicks(10);
		refill();
		parry(ctx);
		ctx.takeScreenshot("jessemod_parry_window");
		ctx.waitTicks(PowerConfig.PARRY_WINDOW_TICKS + 2); // regen hasn't restarted yet (1.5 s delay)
		check(Math.abs(energy() - (PowerConfig.MAX_ENERGY - half)) < 0.01f, "a missed parry should cost half an Evade, energy " + energy());

		// Refused input never starts the indicator. A longer window must still end immediately on revocation.
		server.runOnServer(s -> PowerManager.get(player(s)).evadeCooldown = 10);
		parry(ctx);
		check(ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0)) == 0f, "no indicator for a refused parry");
		ctx.waitTicks(12);
		refill();
		SkillData beforeParry = skills();
		int window = PowerConfig.PARRY_WINDOW_TICKS;
		try {
			server.runOnServer(s -> PowerConfig.PARRY_WINDOW_TICKS = 30);
			parry(ctx);
			ctx.waitTicks(10);
			float remaining = ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0));
			check(remaining > 0.4f && remaining < 0.8f, "indicator should follow the configured duration, got " + remaining);
			server.runCommand("jessemod skills set @a defensive_mastery 0");
			ctx.waitTicks(3);
			check(ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0)) == 0f, "revocation should cancel the arc");
		} finally {
			server.runOnServer(s -> {
				PowerConfig.PARRY_WINDOW_TICKS = window;
				SkillManager.set(player(s), beforeParry);
			});
		}

		// Looking down without Sneak is a normal dash now.
		ctx.waitTicks(20);
		clearArena();
		refill();
		ctx.getInput().lookAt(180f, 80f);
		ctx.waitTicks(3);
		Vec3 b4 = server.computeOnServer(s -> player(s).position());
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(10);
		Vec3 a4 = server.computeOnServer(s -> player(s).position());
		check(Math.hypot(a4.x - b4.x, a4.z - b4.z) > 3.0, "Evade without Sneak should dash, even looking down");
		ctx.getInput().lookAt(180f, 0f);
		clearArena();
	}

	private void parry(ClientGameTestContext ctx) {
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(2);
		ctx.getInput().releaseKey(options -> options.keyShift);
	}

	/** Check ordinary transfers and the alive respawn triggered by leaving the End. */
	private void testParryTransfer(ClientGameTestContext ctx) {
		int previous = PowerConfig.PARRY_WINDOW_TICKS;
		server.runCommand("gamemode creative @a");
		try {
			server.runOnServer(s -> {
				PowerConfig.PARRY_WINDOW_TICKS = 200;
				PowerManager.get(player(s)).evadeCooldown = 0;
			});
			ctx.waitTicks(4);
			ctx.runOnClient(HudRegressionChecks::parryClock);
			parry(ctx);
			ctx.waitTicks(24);
			server.runCommand("execute in minecraft:the_nether run tp @a 0 160 0");
			ctx.waitFor(mc -> mc.player != null && mc.player.level().dimension() == Level.NETHER, 150);
			checkTransferredParry(ctx, false);

			// Simulate a first block on the server before the return trip.
			server.runOnServer(s -> {
				PowerState state = PowerManager.get(player(s));
				state.parryLanded = true;
				EvadeAbility.syncParry(player(s), state);
			});
			ctx.waitTicks(4);
			server.runCommand("execute in minecraft:overworld run tp @a " + base.getX() + " " + base.getY() + " " + base.getZ());
			ctx.waitFor(mc -> mc.player != null && mc.player.level().dimension() == Level.OVERWORLD, 150);
			checkTransferredParry(ctx, true);

			// Enter the End first, then start a fresh, unblocked parry and take the credits/respawn path.
			server.runOnServer(s -> PowerManager.get(player(s)).parryTicks = 0);
			server.runCommand("execute in minecraft:the_end run tp @a 0 160 0");
			ctx.waitFor(mc -> mc.player != null && mc.player.level().dimension() == Level.END, 300);
			waitForClientLoad(ctx);
			ctx.waitFor(mc -> mc.gui.screen() == null, 300);
			// Start on the server so loading-screen key suppression cannot skip the precondition.
			server.runOnServer(s -> EvadeAbility.tryEvade(player(s), 0, 0, true));
			ctx.waitTicks(40);
			check(server.computeOnServer(s -> EvadeAbility.isParrying(player(s))), "parry must be active before leaving the End");
			check(ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0)) > 0, "missing parry before credits");
			server.runOnServer(s -> player(s).showEndCredits());
			ctx.waitForScreen(WinScreen.class);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitFor(mc -> mc.player != null && mc.player.level().dimension() == Level.OVERWORLD, 300);
			checkTransferredParry(ctx, false);
		} finally {
			server.runOnServer(s -> {
				PowerConfig.PARRY_WINDOW_TICKS = previous;
				PowerState state = PowerManager.get(player(s));
				state.parryTicks = 0;
				state.parryLanded = false;
				EvadeAbility.syncParry(player(s), state);
			});
			server.runCommand("gamemode survival @a");
		}
	}

	private void waitForClientLoad(ClientGameTestContext ctx) {
		for (int i = 0; i < 300; i++) {
			if (server.computeOnServer(s -> player(s).connection.hasClientLoaded())) return;
			ctx.waitTick();
		}
		throw new AssertionError("[jessemod] timed out waiting for the destination to load");
	}

	private void checkTransferredParry(ClientGameTestContext ctx, boolean landed) {
		waitForClientLoad(ctx);
		ctx.waitTicks(2);
		float expected = server.computeOnServer(s -> PowerManager.get(player(s)).parryTicks / (float) PowerConfig.PARRY_WINDOW_TICKS);
		float shown = ctx.computeOnClient(mc -> ClientPowerState.parryFraction(mc.player, 0));
		check(expected > 0 && shown > 0 && Math.abs(expected - shown) < 0.05f,
				"parry should keep its remaining fraction after transfer, expected " + expected + " shown " + shown);
		check(ctx.computeOnClient(mc -> ClientPowerState.parryLanded) == landed, "transfer should preserve parry colour");
	}

	private float energy() {
		return server.computeOnServer(s -> PowerManager.get(player(s)).energy);
	}

	// ---- Headshots --------------------------------------------------------------

	/** Point the client's view at a world position (TestInput only aims at blocks or angles). */
	private void aimAt(ClientGameTestContext ctx, Vec3 target) {
		float[] angles = ctx.computeOnClient(mc -> {
			Vec3 d = target.subtract(mc.player.getEyePosition());
			float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
			float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
			return new float[] {yaw, pitch};
		});
		ctx.getInput().lookAt(angles[0], angles[1]);
		ctx.waitTicks(2);
	}

	/** Hitscan shots at head height deal the headshot bonus; shots at the body don't. */
	private void testHeadshots(ClientGameTestContext ctx) {
		clearArena();
		refill();
		setForm(ctx, WeaponForm.GRIP);
		Vec3 at = floorPos(0, -6);
		spawnZombie(at);
		ctx.waitTicks(2);

		// Detection: a ray at eye level is a headshot, one at the waist isn't (Charge is never hitscan).
		boolean[] flags = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			Zombie z = zombiesNear(s, at, 1.0).getFirst();
			Vec3 eye = p.getEyePosition();
			Hitscan.Result head = Hitscan.trace(p.level(), p, eye, new Vec3(z.getX(), z.getEyeY(), z.getZ()).subtract(eye).normalize(), 20, 1, 0);
			Hitscan.Result body = Hitscan.trace(p.level(), p, eye, new Vec3(z.getX(), z.getY() + 0.8, z.getZ()).subtract(eye).normalize(), 20, 1, 0);
			return new boolean[] {!head.hits().isEmpty() && head.hits().getFirst().headshot(),
					!body.hits().isEmpty() && !body.hits().getFirst().headshot()};
		});
		check(flags[0], "a shot at the zombie's eyes should count as a headshot");
		check(flags[1], "a shot at the zombie's waist should not count as a headshot");

		// End to end: a real Grip shot at the head hurts ~1.5x more than one at the body.
		double eyeY = server.computeOnServer(s -> zombiesNear(s, at, 1.0).getFirst().getEyeY());
		aimAt(ctx, new Vec3(at.x, eyeY, at.z));
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(6);
		float headLoss = 20f - zombieHealth(at);
		server.runOnServer(s -> zombiesNear(s, at, 1.0).getFirst().setHealth(20f));
		aimAt(ctx, new Vec3(at.x, at.y + 0.8, at.z));
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(6);
		float bodyLoss = 20f - zombieHealth(at);
		check(bodyLoss > 0f, "the body shot should hit, lost " + bodyLoss);
		check(headLoss > bodyLoss * 1.3f, "a headshot should deal more (x" + PowerConfig.HEADSHOT_MULTIPLIER + "): head " + headLoss + " vs body " + bodyLoss);
		ctx.getInput().lookAt(180f, 0f);
		clearArena();
		refill();
	}

	// ---- Shield ---------------------------------------------------------------

	private float shieldLeft() {
		return server.computeOnServer(s -> ShieldAbility.durability(player(s)));
	}

	private void checkShieldPlacement(ClientGameTestContext ctx) {
		server.runCommand("xp add @a 10 levels");
		try {
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> {
				HudLayout layout = HudLayout.active();
				HudRegressionChecks.vanillaBars(mc, false, false);
				layout.set(HudLayout.Part.DURABILITY, new HudLayout.Placement(0.25f, 0.2f, 100));
				HudRegressionChecks.vanillaBars(mc, false, true);
				layout.set(HudLayout.Part.SHIELD, new HudLayout.Placement(0.3f, 0.25f, 100));
				HudRegressionChecks.vanillaBars(mc, true, true);
				layout.set(HudLayout.Part.DURABILITY, new HudLayout.Placement(null, null, 100));
				HudRegressionChecks.vanillaBars(mc, true, true);
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("jessemod_moved_shield_with_xp");
		} finally {
			server.runCommand("xp add @a -10 levels");
			ctx.runOnClient(mc -> HudLayout.load());
		}
	}

	/** Durability a fresh shield gets from the player's Shield skill. */
	private float shieldMax() {
		return server.computeOnServer(s -> SkillTree.shieldDurability(player(s)));
	}

	private float clientShieldLeft(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> ShieldAbility.durability(mc.player));
	}

	private static boolean near(float a, float b) {
		return Math.abs(a - b) < 0.01f;
	}

	/** Set energy and hold its regeneration, so energy checks are exact. */
	private void setEnergy(float energy) {
		server.runOnServer(s -> {
			PowerState st = PowerManager.get(player(s));
			st.energy = energy;
			st.energyRegenDelay = 400;
		});
	}

	private boolean serverUsingItem() {
		return server.computeOnServer(s -> player(s).isUsingItem());
	}

	/**
	 * Shield: absorbs hits (with vanilla's hurt cooldown), shows on the XP bar, blocks item use and
	 * the weapon, refunds the durability left when lowered, and breaks without letting damage through.
	 */
	private void testShield(ClientGameTestContext ctx) {
		clearArena();
		refill();
		setForm(ctx, WeaponForm.GRIP); // fires on press, so a blocked shot is easy to see
		ctx.getInput().lookAt(180f, 0f);
		// Real damage for this test: without Resistance, any damage that got through would show on health.
		server.runCommand("effect clear @a minecraft:resistance");
		server.runOnServer(s -> {
			player(s).setHealth(player(s).getMaxHealth());
			player(s).invulnerableTime = 0;
		});
		setEnergy(PowerConfig.MAX_ENERGY);
		ctx.waitTicks(2);

		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		float max = shieldMax();
		check(near(max, SkillTree.SHIELD_DURABILITY[2]), "Shield level 3 should have 45 durability, has " + max);
		check(near(shieldLeft(), max), "the Shield key should raise a full shield, durability " + shieldLeft());
		check(near(energy(), PowerConfig.MAX_ENERGY - PowerConfig.SHIELD_COST), "raising the shield should cost " + PowerConfig.SHIELD_COST + " energy, energy " + energy());
		check(near(clientShieldLeft(ctx), max), "the client should see the shield, saw " + clientShieldLeft(ctx));

		// Hits land on the shield, not the player, and vanilla's hurt cooldown still applies.
		float[] hits = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			float hp = p.getHealth();
			boolean hurt = p.hurtServer(level, level.damageSources().generic(), 5f);
			float first = ShieldAbility.durability(p);
			p.hurtServer(level, level.damageSources().generic(), 3f); // weaker, inside the cooldown: ignored
			float weak = ShieldAbility.durability(p);
			p.hurtServer(level, level.damageSources().generic(), 8f); // stronger: only the extra 3 counts
			float strong = ShieldAbility.durability(p);
			return new float[] {hurt ? 1f : 0f, hp - p.getHealth(), first, weak, strong};
		});
		check(hits[0] == 0f && hits[1] == 0f, "a hit on the shield should not hurt the player (lost " + hits[1] + " health)");
		check(near(hits[2], max - 5f), "a 5-damage hit should leave " + (max - 5f) + " durability, left " + hits[2]);
		check(near(hits[3], max - 5f), "a weaker hit inside the hurt cooldown should be ignored, left " + hits[3]);
		check(near(hits[4], max - 8f), "a stronger hit inside the cooldown should only take the difference, left " + hits[4]);
		ctx.waitTicks(3);
		check(near(clientShieldLeft(ctx), max - 8f), "the client should see the durability drop, saw " + clientShieldLeft(ctx));
		ctx.takeScreenshot("jessemod_shield_hud"); // durability on the XP bar, in place of the level
		checkShieldPlacement(ctx);
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		ctx.waitTicks(3);
		ctx.takeScreenshot("jessemod_shield_bubble");
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		ctx.waitTicks(2);

		// No item use: right-click neither aims the weapon nor throws the offhand snowballs.
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SNOWBALL, 4)));
		ctx.waitTicks(2);
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(8);
		check(!serverUsingItem(), "right-click under the shield should not aim the weapon");
		check(ctx.computeOnClient(mc -> !mc.player.isUsingItem()), "the client should not be using an item under the shield either");
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(2);
		check(server.computeOnServer(s -> player(s).getOffhandItem().getCount() == 4), "right-click under the shield should not throw a snowball");
		// ...and the weapon doesn't fire.
		server.runOnServer(s -> PowerManager.get(player(s)).ammo = PowerConfig.MAX_AMMO);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(ammo() >= PowerConfig.MAX_AMMO - 0.01f, "the weapon should not fire under the shield, ammo " + ammo());

		// No Launch, Seize or melee either: a launchable block, and a weakened (seizable) zombie right in front.
		BlockPos rock = base.offset(2, 0, -3);
		Vec3 zombieAt = floorPos(0, -2);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(rock, Blocks.COBBLESTONE.defaultBlockState()));
		spawnZombie(zombieAt);
		server.runOnServer(s -> zombiesNear(s, zombieAt, 1.0).getFirst().setHealth(4f));
		ctx.getInput().lookAt(rock);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedBlock() == null), "nothing should be outlined for Launch under the shield");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(heldCount() == 0, "Launch should pick nothing up under the shield");
		check(server.computeOnServer(s -> player(s).level().getBlockState(rock).is(Blocks.COBBLESTONE)), "the block should stay put");
		ctx.getInput().lookAt(base.offset(0, 1, -2));
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.seizeCandidate() == null), "no Seize prompt under the shield");
		ctx.getInput().pressKey(ModKeyMappings.SEIZE);
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> zombiesNear(s, zombieAt, 1.0).getFirst().getAttached(ModAttachments.SEIZED_BY) == null),
				"Seize should do nothing under the shield");
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[1]); // empty hand
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(near(zombieHealth(zombieAt), 4f), "a punch under the shield should do nothing, zombie health " + zombieHealth(zombieAt));
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		ctx.waitTicks(3);

		// Lowering it refunds the share of the cost the durability left is worth: 30 * 37/45.
		setEnergy(50f);
		float left = shieldLeft();
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(shieldLeft() == 0f, "pressing Shield again should lower it");
		float refunded = 50f + PowerConfig.SHIELD_COST * left / max;
		check(near(energy(), refunded), "lowering the shield should refund to " + refunded + ", energy " + energy());
		check(clientShieldLeft(ctx) == 0f, "the client should see the shield gone");
		// Items work again.
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(5);
		check(serverUsingItem(), "with the shield down, right-click should aim again");
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(2);
		// ...Seize is offered again, and punches land.
		ctx.getInput().lookAt(base.offset(0, 1, -2));
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> ClientAbilityController.seizeCandidate() != null), "with the shield down, the weakened zombie should be seizable again");
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[1]);
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(zombieHealth(zombieAt) < 4f, "with the shield down, a punch should land, zombie health " + zombieHealth(zombieAt));
		ctx.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		ctx.waitTicks(3);

		// Objects you already hold stay up under the shield, but are only thrown once it drops.
		clearArena();
		setEnergy(PowerConfig.MAX_ENERGY);
		BlockPos held = base.offset(0, 0, -3);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(held, Blocks.COBBLESTONE.defaultBlockState()));
		ctx.getInput().lookAt(held);
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(heldCount() == 1, "Launch should grab the block before the shield goes up");
		spawnZombie(floorPos(0, -8));
		ctx.getInput().lookAt(base.offset(0, 1, -8));
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> !ClientAbilityController.glowTargets().isEmpty()), "the zombie ahead should glow as a throw target");
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(shieldLeft() > 0f, "the shield should go up while holding a block");
		check(ctx.computeOnClient(mc -> ClientAbilityController.glowTargets().isEmpty()), "no throw targets glow under the shield");
		ctx.takeScreenshot("jessemod_shield_holding_block"); // the "lower your shield to launch" prompt
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(heldCount() == 1, "the held block should stay up, not be thrown, under the shield");
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(heldCount() == 0, "with the shield down, Launch should throw the held block");
		ctx.waitTicks(20);
		check(zombieHealth(floorPos(0, -8)) < 20f, "the thrown block should hit the zombie it was aimed at");
		clearArena();

		// A hit bigger than what's left breaks it, and none of the hit carries over. No refund.
		setEnergy(PowerConfig.MAX_ENERGY);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(near(shieldLeft(), max), "the shield should be back up");
		float[] brk = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			p.invulnerableTime = 0;
			p.hurtServer(level, level.damageSources().generic(), max - 2f);
			float two = ShieldAbility.durability(p);
			p.invulnerableTime = 0;
			float hp = p.getHealth();
			p.hurtServer(level, level.damageSources().generic(), 5f);
			float broken = ShieldAbility.durability(p);
			float lost = hp - p.getHealth();
			p.invulnerableTime = 0;
			p.hurtServer(level, level.damageSources().generic(), 2f);
			float lostAfter = hp - p.getHealth();
			return new float[] {two, broken, lost, lostAfter, PowerManager.get(p).energy};
		});
		check(near(brk[0], 2f), "the shield should be down to 2, is " + brk[0]);
		check(brk[1] == 0f, "a 5-damage hit on 2 durability should break the shield");
		check(brk[2] == 0f, "none of the breaking hit should reach the player, lost " + brk[2]);
		check(near(brk[3], 2f), "with the shield broken, hits land again, lost " + brk[3]);
		check(near(brk[4], PowerConfig.MAX_ENERGY - PowerConfig.SHIELD_COST), "a broken shield refunds nothing, energy " + brk[4]);
		ctx.waitTicks(3);
		check(clientShieldLeft(ctx) == 0f, "the client should see the broken shield gone");

		// Not enough energy: nothing happens.
		setEnergy(PowerConfig.SHIELD_COST - 5f);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(shieldLeft() == 0f, "the shield needs " + PowerConfig.SHIELD_COST + " energy");
		check(near(energy(), PowerConfig.SHIELD_COST - 5f), "a failed shield costs nothing, energy " + energy());

		// Sneak + Shield: a light shield, 20% of the durability for the full cost, no restrictions, no refund.
		clearArena();
		setEnergy(PowerConfig.MAX_ENERGY);
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		ctx.getInput().releaseKey(options -> options.keyShift);
		ctx.waitTicks(2);
		float lightMax = server.computeOnServer(s -> ShieldAbility.maxDurability(player(s)));
		check(near(lightMax, SkillTree.SHIELD_DURABILITY[2] * ShieldAbility.LIGHT_FRACTION), "a light shield should have 20% durability (9), has " + lightMax);
		check(server.computeOnServer(s -> ShieldAbility.isLight(player(s)) && !ShieldAbility.restricts(player(s))), "Sneak + Shield should raise a light shield");
		check(near(energy(), PowerConfig.MAX_ENERGY - PowerConfig.SHIELD_COST), "a light shield should cost the full " + PowerConfig.SHIELD_COST + " energy, energy " + energy());
		float lightHp = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			p.invulnerableTime = 0;
			float hp = p.getHealth();
			p.hurtServer(p.level(), p.level().damageSources().generic(), 4f);
			return hp - p.getHealth();
		});
		check(lightHp == 0f && near(shieldLeft(), lightMax - 4f), "a light shield should still soak hits, lost " + lightHp + ", left " + shieldLeft());
		// The weapon fires and items work under it.
		server.runOnServer(s -> PowerManager.get(player(s)).ammo = PowerConfig.MAX_AMMO);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		check(ammo() < PowerConfig.MAX_AMMO - 0.01f, "the weapon should fire under a light shield, ammo " + ammo());
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(5);
		check(serverUsingItem(), "right-click should aim under a light shield");
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(2);
		// Sneak + Shield again refills it, for the full cost again.
		setEnergy(PowerConfig.MAX_ENERGY);
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		ctx.getInput().releaseKey(options -> options.keyShift);
		ctx.waitTicks(2);
		check(near(shieldLeft(), lightMax) && server.computeOnServer(s -> ShieldAbility.isLight(player(s))),
				"Sneak + Shield should refill the light shield, left " + shieldLeft());
		check(near(energy(), PowerConfig.MAX_ENERGY - PowerConfig.SHIELD_COST), "a refill should cost the full " + PowerConfig.SHIELD_COST + " energy, energy " + energy());
		// Already full: nothing spent.
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		ctx.getInput().releaseKey(options -> options.keyShift);
		ctx.waitTicks(2);
		check(near(shieldLeft(), lightMax) && near(energy(), PowerConfig.MAX_ENERGY - PowerConfig.SHIELD_COST),
				"refilling a full light shield should do nothing, energy " + energy());
		// Lowering it gives nothing back.
		setEnergy(50f);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		check(shieldLeft() == 0f, "pressing Shield again should lower the light shield");
		check(near(energy(), 50f), "lowering a light shield should refund nothing, energy " + energy());

		// Back to how the other tests expect things.
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
		server.runOnServer(s -> {
			player(s).setHealth(player(s).getMaxHealth());
			player(s).setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			PowerManager.get(player(s)).energyRegenDelay = 0;
		});
		refill();
		ctx.waitTicks(2);
	}

	// ---- Levitate -------------------------------------------------------------

	private LevitationPhase clientPhase(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> ClientLevitation.phase());
	}

	private double heightAboveFloor() {
		return server.computeOnServer(s -> player(s).getY()) - base.getY();
	}

	private void doublePressAndHoldJump(ClientGameTestContext ctx, int holdTicks) {
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2); // a real tap spans ticks
		ctx.waitTicks(3);
		ctx.getInput().holdKeyFor(options -> options.keyJump, holdTicks);
	}

	// ---- Evade step-up, Levitate from water, Ground Slam accuracy ----------------

	private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
		server.runCommand(String.format("fill %d %d %d %d %d %d %s", base.getX() + x1, base.getY() + y1, base.getZ() + z1,
				base.getX() + x2, base.getY() + y2, base.getZ() + z2, block));
	}

	/** A dash steps onto anything less than a block above the feet, mid-air too; a full block from the ground still stops it. */
	private void testEvadeStepUp(ClientGameTestContext ctx) {
		ctx.getInput().lookAt(180f, 0f); // north: -Z
		// Soul sand is 14/16 tall: above vanilla's 0.6 step, below a block.
		fill(-1, 0, -10, 1, 0, -2, "minecraft:soul_sand");
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(15);
		Vec3 onSand = server.computeOnServer(s -> player(s).position());
		check(onSand.z < base.getZ() - 2.5 && Math.abs(onSand.y - (base.getY() + 0.875)) < 0.05,
				"a dash into a 7/8-block ledge should step onto it, ended at " + onSand);

		// A full block from the ground: it's a wall, the dash stops at it.
		clearArena();
		refill();
		fill(-1, 0, -10, 1, 0, -2, "minecraft:stone");
		ctx.waitTicks(20); // evade cooldown
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(15);
		Vec3 atWall = server.computeOnServer(s -> player(s).position());
		check(atWall.z > base.getZ() - 2.0 && Math.abs(atWall.y - base.getY()) < 0.05,
				"a dash from the ground into a full block should stop at it, ended at " + atWall);

		// The same block hit in mid-air just under its top (feet ~0.9 above the floor): onto it, not down the edge.
		refill();
		ctx.waitTicks(20);
		server.runOnServer(s -> {
			player(s).teleportTo(base.getX() + 0.5, base.getY() + 0.9, base.getZ() + 0.5);
			player(s).setDeltaMovement(Vec3.ZERO);
		});
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(15);
		Vec3 onLedge = server.computeOnServer(s -> player(s).position());
		check(onLedge.z < base.getZ() - 2.5 && Math.abs(onLedge.y - (base.getY() + 1)) < 0.05,
				"a mid-air dash into a ledge just under its top should step onto it, ended at " + onLedge);
		check(server.computeOnServer(s -> EvadeAbility.stepUp(player(s), new Vec3(0, 0, -2.5))) == 0.0,
				"nothing in the way: no step");

		// A one-block-thick wall hit the same way: over it, not stopped (the rise is its top, not the floor behind it).
		clearArena();
		refill();
		fill(-1, 0, -2, 1, 0, -2, "minecraft:stone");
		ctx.waitTicks(20);
		server.runOnServer(s -> {
			player(s).teleportTo(base.getX() + 0.5, base.getY() + 0.9, base.getZ() + 0.5);
			player(s).setDeltaMovement(Vec3.ZERO);
		});
		ctx.getInput().pressKey(ModKeyMappings.EVADE);
		ctx.waitTicks(15);
		Vec3 overWall = server.computeOnServer(s -> player(s).position());
		check(overWall.z < base.getZ() - 2.5, "a mid-air dash into a thin wall just under its top should go over it, ended at " + overWall);
	}

	/** At a water surface (head out), Levitate starts and rises out of it; deep under, it doesn't. */
	private void testLevitateFromWater(ClientGameTestContext ctx) {
		fill(-2, -3, 3, 2, -1, 9, "minecraft:water");
		ctx.waitTicks(3);
		server.runOnServer(s -> player(s).teleportTo(base.getX() + 0.5, base.getY() - 1.5, base.getZ() + 6.5));
		// Swim up to the surface and stay there.
		ctx.waitTicks(30); // sink to the bottom first
		ctx.getInput().holdKeyFor(options -> options.keyJump, 30);
		ctx.waitTicks(3); // let go of jump for a moment, or the double press below has no first press
		ctx.waitFor(mc -> mc.player.isInWater(), 20); // holding jump bobs us just out of it now and then
		check(ctx.computeOnClient(mc -> mc.player.isInWater() && !LevitateAbility.isSubmerged(mc.player)),
				"the player should be floating at the surface, head out");
		doublePressAndHoldJump(ctx, 25);
		LevitationPhase phase = clientPhase(ctx);
		check(phase == LevitationPhase.RISING || phase == LevitationPhase.HOVER, "Levitate should start from the water surface, phase " + phase);
		check(heightAboveFloor() > 3.0, "Levitate should rise out of the water, height " + heightAboveFloor());
		check(server.computeOnServer(s -> PowerManager.get(player(s)).levitation).active(), "the server should accept a levitation from the surface");
		// Coming back down into the water ends it, like landing.
		ctx.waitTicks(3);
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2);
		ctx.waitFor(mc -> mc.player.isInWater(), 200);
		ctx.waitTicks(3);
		check(clientPhase(ctx) == LevitationPhase.NONE, "touching water should end the levitation, phase " + clientPhase(ctx));

		// Deep under water: no levitating.
		server.runOnServer(s -> player(s).teleportTo(base.getX() + 0.5, base.getY() - 3.0, base.getZ() + 6.5));
		ctx.waitTicks(5);
		check(ctx.computeOnClient(mc -> LevitateAbility.isSubmerged(mc.player)), "the player should be under water");
		doublePressAndHoldJump(ctx, 6);
		check(clientPhase(ctx) == LevitationPhase.NONE, "Levitate must not start deep under water, phase " + clientPhase(ctx));
		fill(-2, -3, 3, 2, -1, 9, "minecraft:stone");
	}

	/** Server-side: where the last slam went off. */
	private Vec3 lastSlamAt() {
		return server.computeOnServer(s -> PowerManager.get(player(s)).lastSlamAt);
	}

	/**
	 * Aimed past reach: one straight line down to the ground under the aim, not level flight and a
	 * drop; the blast goes off on the ring even with a movement key held. Then the blast's sphere:
	 * a mob on a ledge above is hit, one under the floor isn't.
	 */
	private void testSlamAccuracy(ClientGameTestContext ctx) {
		// A long runway south (+Z): out past the 48-block aim reach.
		fill(-3, -1, 15, 3, -1, 62, "minecraft:stone");
		fill(-3, 0, 15, 3, 15, 62, "minecraft:air");
		server.runCommand("effect clear @a minecraft:resistance");
		ctx.getInput().lookAt(0f, 0f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		ctx.getInput().lookAt(0f, 9f); // shallow: the aim line misses within 48 blocks
		ctx.waitTicks(3);
		double[] plan = ctx.computeOnClient(mc -> {
			ClientLevitation.SlamPlan p = ClientLevitation.planSlam(mc.player);
			Vec3 start = mc.player.position();
			Vec3 last = p.path().isEmpty() ? start : p.path().getLast();
			Vec3 line = last.subtract(start);
			double worst = 0;
			for (Vec3 q : p.path()) {
				double t = Math.max(0, Math.min(1, q.subtract(start).dot(line) / line.lengthSqr()));
				worst = Math.max(worst, q.distanceTo(start.add(line.scale(t))));
			}
			Vec3 landing = p.landing();
			return new double[] {worst, landing == null ? Double.NaN : last.y - landing.y,
					landing == null ? Double.NaN : landing.x, landing == null ? Double.NaN : landing.y, landing == null ? Double.NaN : landing.z};
		});
		check(!Double.isNaN(plan[1]), "a far slam should find the ground under the aim");
		check(plan[0] < 0.05, "a far slam's dive should be one straight line, strays " + plan[0]);
		check(plan[1] < 1.1, "a far slam should dive all the way down, not fly level and drop " + plan[1] + " blocks");
		check(plan[4] > base.getZ() + 35, "a far slam should land far down the aim, at z " + plan[4]);
		Vec3 ring = new Vec3(plan[2], plan[3], plan[4]);
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		// Hold a movement key the whole dive: it must not push the slam off its line.
		ctx.getInput().holdKey(options -> options.keyLeft);
		ctx.waitFor(mc -> mc.player.onGround(), 80);
		ctx.getInput().releaseKey(options -> options.keyLeft);
		ctx.waitTicks(5);
		Vec3 blast = lastSlamAt();
		check(blast != null && blast.distanceTo(ring) < 0.3, "the slam should go off on its ring " + ring + ", went off at " + blast);
		float health = server.computeOnServer(s -> player(s).getHealth());
		check(health >= 20f, "a far slam must not cause fall damage, health " + health);

		// The sphere: straight down onto a roof (top at +4); a zombie on a 2-high pillar on the roof
		// 2.5 blocks off is hit, one under the roof isn't (it's in reach, but not through the roof).
		clearArena();
		refill();
		server.runOnServer(s -> PowerManager.get(player(s)).lastSlamAt = null);
		ctx.getInput().lookAt(0f, 90f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		fill(-5, 3, -5, 5, 3, 5, "minecraft:stone");
		fill(3, 4, 0, 3, 5, 0, "minecraft:stone");
		Vec3 upZombie = new Vec3(base.getX() + 3.5, base.getY() + 6, base.getZ() + 0.5);
		Vec3 downZombie = new Vec3(base.getX() - 2.0, base.getY(), base.getZ() + 0.5);
		spawnZombie(upZombie);
		spawnZombie(downZombie);
		ctx.waitTicks(5);
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitFor(mc -> mc.player.onGround(), 60);
		ctx.waitTicks(5);
		Vec3 roofBlast = lastSlamAt();
		check(roofBlast != null && Math.abs(roofBlast.y - (base.getY() + 4)) < 0.05, "the slam should go off on the roof, at " + roofBlast);
		float up = server.computeOnServer(s -> zombiesNear(s, upZombie, 1.5).stream().map(Zombie::getHealth).findFirst().orElse(-1f));
		float down = server.computeOnServer(s -> zombiesNear(s, downZombie, 1.5).stream().map(Zombie::getHealth).findFirst().orElse(-1f));
		check(up >= 0f && up < 20f, "the slam's sphere should reach a zombie on a pillar 2 blocks up, health " + up);
		check(down >= 20f, "the slam must not hit through the roof, zombie under it has health " + down);
		clearArena();
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
	}

	private void testLevitate(ClientGameTestContext ctx) {
		clearArena();
		refill();
		// Real fall damage is on for this part, to prove levitation prevents it.
		server.runCommand("effect clear @a minecraft:resistance");
		ctx.waitTicks(10);
		float health = server.computeOnServer(s -> player(s).getHealth());

		// 1) Double-press and keep holding: rise, but never past 10 blocks above the start.
		doublePressAndHoldJump(ctx, 80);
		double capped = heightAboveFloor();
		check(clientPhase(ctx) == LevitationPhase.HOVER, "reaching the cap should switch to hovering, phase " + clientPhase(ctx));
		check(capped > 9.0 && capped < PowerConfig.LEVITATE_MAX_RISE + 1.6,
				"holding jump should rise up to ~10 blocks and stop, height " + capped);
		check(server.computeOnServer(s -> PowerManager.get(player(s)).levitation) != LevitationPhase.NONE,
				"the server should know we're levitating");
		ctx.takeScreenshot("jessemod_levitating");

		// 2) Hover holds its height, and Evade works mid-air without ending it.
		ctx.waitTicks(40);
		check(Math.abs(heightAboveFloor() - capped) < 0.4, "hover should hold height");
		Vec3 before = server.computeOnServer(s -> player(s).position());
		ctx.getInput().holdKey(ModKeyMappings.EVADE);
		ctx.waitTicks(8);
		ctx.getInput().releaseKey(ModKeyMappings.EVADE);
		ctx.waitTicks(2);
		Vec3 after = server.computeOnServer(s -> player(s).position());
		check(Math.hypot(after.x - before.x, after.z - before.z) > 8.5, "a held Evade should dash ~10 blocks while levitating");
		check(clientPhase(ctx) == LevitationPhase.HOVER, "Evade should not end the hover");

		// 3) The hover timer runs out (it started when the cap was reached, while jump was still held):
		//    we start to drift down slowly.
		int waited = ctx.waitFor(mc -> ClientLevitation.phase() == LevitationPhase.DESCEND, PowerConfig.LEVITATE_HOVER_TICKS + 40);
		check(clientPhase(ctx) == LevitationPhase.DESCEND, "hover should end after 10 s, phase " + clientPhase(ctx));
		double h1 = heightAboveFloor();
		ctx.waitTicks(10);
		double slowDrop = h1 - heightAboveFloor();
		check(slowDrop > 1.0 && slowDrop < 3.0, "descent should start as a slow drift (~6 blocks/s), dropped " + slowDrop + " in 10 ticks");

		// Space while descending toggles a normal (faster) fall...
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2);
		ctx.waitTicks(1);
		check(ctx.computeOnClient(mc -> ClientLevitation.isNormalFall()), "Space while descending should switch to a normal fall");
		double h2 = heightAboveFloor();
		ctx.waitTicks(6);
		double fastDrop = h2 - heightAboveFloor();
		check(fastDrop > slowDrop * 0.6 + 0.5, "a normal fall should be faster than the slow drift, dropped " + fastDrop + " in 6 ticks");
		// ...and back to slow.
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2);
		ctx.waitTicks(1);
		check(!ctx.computeOnClient(mc -> ClientLevitation.isNormalFall()), "Space again should switch back to a slow fall");
		check(clientPhase(ctx) == LevitationPhase.DESCEND, "toggling the fall speed must not restart levitation (no infinite flight)");
		// Finish in a normal fall: landing from it must still do no damage (checked below).
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2);
		ctx.waitTicks(1);

		// 4) Land with no fall damage and no energy spent.
		ctx.waitFor(mc -> mc.player.onGround(), 400);
		ctx.waitTicks(5);
		check(clientPhase(ctx) == LevitationPhase.NONE, "landing should end levitation");
		check(server.computeOnServer(s -> player(s).getHealth()) >= health, "a levitation descent must not cause fall damage");
		check(server.computeOnServer(s -> PowerManager.get(player(s)).energy) >= PowerConfig.MAX_ENERGY - 0.01f,
				"levitation should not use energy");

		// 5) Early drop: rise a little, release to hover, press jump to come down now.
		doublePressAndHoldJump(ctx, 12);
		ctx.waitTicks(2);
		check(clientPhase(ctx) == LevitationPhase.HOVER, "releasing jump should hover, phase " + clientPhase(ctx));
		double hoverHeight = heightAboveFloor();
		check(hoverHeight > 2.0, "a short hold should still lift us, height " + hoverHeight);
		ctx.waitTicks(10);
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2);
		ctx.waitTicks(2);
		check(clientPhase(ctx) == LevitationPhase.DESCEND, "pressing jump while hovering should drop early");
		ctx.waitFor(mc -> mc.player.onGround(), 400);
		ctx.waitTicks(5);
		check(server.computeOnServer(s -> player(s).getHealth()) >= health, "dropping early must not cause fall damage");

		// 6) Ground Slam looking straight down: dive, hit a zombie near the landing spot (not one far off).
		clearArena();
		refill();
		ctx.getInput().lookAt(0f, 90f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		Vec3 over = server.computeOnServer(s -> player(s).position());
		Vec3 nearZombie = new Vec3(over.x + 2.5, base.getY(), over.z);
		Vec3 farZombie = new Vec3(over.x - 7.5, base.getY(), over.z);
		spawnZombie(nearZombie);
		spawnZombie(farZombie);
		ctx.waitTicks(5);
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitTicks(2);
		check(clientPhase(ctx) == LevitationPhase.SLAM, "the Ground Slam key while levitating should dive, phase " + clientPhase(ctx));
		int diveTicks = ctx.waitFor(mc -> mc.player.onGround(), 60);
		check(diveTicks < 15, "a slam should reach the ground from ~10 blocks fast, took " + diveTicks + " ticks");
		ctx.waitTicks(5);
		check(clientPhase(ctx) == LevitationPhase.NONE, "landing should end the slam");
		check(server.computeOnServer(s -> PowerManager.get(player(s)).levitation) == LevitationPhase.NONE, "the server should end the slam too");
		float nearHealth = server.computeOnServer(s -> zombiesNear(s, nearZombie, 2.0).stream().map(Zombie::getHealth).findFirst().orElse(0f));
		float slamDamage = server.computeOnServer(s -> GroundSlamAbility.centerDamage(player(s)));
		check(Math.abs(slamDamage - PowerConfig.CHARGE_BLAST_DAMAGE * server.computeOnServer(s -> SkillTree.weaponDamageMultiplier(player(s), WeaponForm.CHARGE))) < 1.0E-4f,
				"a slam should deal a Charge round's blast damage, got " + slamDamage);
		check(nearHealth < 12f, "a slam should hit a zombie 2.5 blocks away hard, health " + nearHealth);
		float farHealth = server.computeOnServer(s -> zombiesNear(s, farZombie, 2.0).stream().map(Zombie::getHealth).findFirst().orElse(0f));
		check(farHealth >= 20f, "a zombie 7.5 blocks away is outside the slam, health " + farHealth);
		check(server.computeOnServer(s -> player(s).getHealth()) >= health, "a slam landing must not cause fall damage");
		check(server.computeOnServer(s -> PowerManager.get(player(s)).energy) <= PowerConfig.MAX_ENERGY - PowerConfig.SLAM_COST + 1f,
				"a slam should cost " + PowerConfig.SLAM_COST + " energy");
		ctx.takeScreenshot("jessemod_ground_slam");

		// 7) Aimed: the slam dives at the ground under the crosshair, here 8 blocks ahead.
		clearArena();
		refill();
		ctx.getInput().lookAt(0f, 0f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		Vec3 aimed = floorPos(0, 8);
		spawnZombie(floorPos(1, 8));
		ctx.getInput().lookAt(base.offset(0, -1, 8)); // the floor block's centre: its top face is aimed.y
		ctx.waitTicks(3);
		Vec3 planned = ctx.computeOnClient(mc -> ClientLevitation.planSlam(mc.player).landing());
		check(planned != null && Math.abs(planned.y - aimed.y) < 0.01 && Math.hypot(planned.x - aimed.x, planned.z - aimed.z) < 1.0,
				"the slam outline should be on the aimed floor, at " + planned);
		ctx.takeScreenshot("jessemod_slam_outline"); // orange blast ring on the floor ahead
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitFor(mc -> mc.player.onGround(), 60);
		ctx.waitTicks(5);
		Vec3 landed = server.computeOnServer(s -> player(s).position());
		check(Math.hypot(landed.x - aimed.x, landed.z - aimed.z) < 1.5,
				"an aimed slam should land where the crosshair was, " + aimed + ", landed at " + landed);
		float aimedHealth = server.computeOnServer(s -> zombiesNear(s, floorPos(1, 8), 2.0).stream().map(Zombie::getHealth).findFirst().orElse(0f));
		check(aimedHealth < 14f, "an aimed slam should hit the zombie next to the spot, health " + aimedHealth);
		check(server.computeOnServer(s -> player(s).getHealth()) >= health, "an aimed slam must not cause fall damage");

		// 8) Aimed at a platform's top close to its near edge: land on it, not beside it at the bottom.
		clearArena();
		refill();
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone",
				base.getX() - 1, base.getY(), base.getZ() + 7, base.getX() + 1, base.getY() + 2, base.getZ() + 9));
		ctx.getInput().lookAt(0f, 0f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		ctx.getInput().lookAt(base.offset(0, 2, 7)); // top face is hit just past the near edge (z = 7)
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitFor(mc -> mc.player.onGround(), 60);
		ctx.waitTicks(5);
		Vec3 onLedge = server.computeOnServer(s -> player(s).position());
		check(Math.abs(onLedge.y - (base.getY() + 3)) < 0.1 && onLedge.z > base.getZ() + 6.7,
				"a slam aimed at a platform's edge should land on top of it, landed at " + onLedge);
		check(server.computeOnServer(s -> player(s).getHealth()) >= health, "a ledge slam must not cause fall damage");

		// 9) Aimed at the side of a wall: land at its foot in front of it (where the outline says).
		clearArena();
		refill();
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone",
				base.getX() - 2, base.getY(), base.getZ() + 8, base.getX() + 2, base.getY() + 4, base.getZ() + 8));
		ctx.getInput().lookAt(0f, 0f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		ctx.getInput().lookAt(base.offset(0, 2, 8)); // passes over the wall's top, hits its near face
		ctx.waitTicks(3);
		Vec3 wallPlan = ctx.computeOnClient(mc -> ClientLevitation.planSlam(mc.player).landing());
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitFor(mc -> mc.player.onGround(), 60);
		ctx.waitTicks(5);
		Vec3 atWall = server.computeOnServer(s -> player(s).position());
		check(Math.abs(atWall.y - base.getY()) < 0.1 && atWall.z > base.getZ() + 6.5 && atWall.z < base.getZ() + 8,
				"a slam aimed at a wall's face should land at its foot in front of it, landed at " + atWall);
		check(wallPlan != null && Math.hypot(wallPlan.x - atWall.x, wallPlan.z - atWall.z) < 0.6 && Math.abs(wallPlan.y - atWall.y) < 0.1,
				"the outline (" + wallPlan + ") should show where the slam lands (" + atWall + ")");

		// 10) Aimed at the front face of a 1-block step: land on top of the step, not at its foot.
		clearArena();
		refill();
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone",
				base.getX() - 2, base.getY(), base.getZ() + 8, base.getX() + 2, base.getY(), base.getZ() + 10));
		ctx.getInput().lookAt(0f, 0f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		Vec3 stepFace = new Vec3(base.getX() + 0.5, base.getY() + 0.5, base.getZ() + 7.99);
		ctx.runOnClient(mc -> mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, stepFace));
		ctx.waitTicks(3);
		Vec3 stepPlan = ctx.computeOnClient(mc -> ClientLevitation.planSlam(mc.player).landing());
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitFor(mc -> mc.player.onGround(), 60);
		ctx.waitTicks(5);
		Vec3 onStep = server.computeOnServer(s -> player(s).position());
		check(Math.abs(onStep.y - (base.getY() + 1)) < 0.1 && onStep.z > base.getZ() + 7.7 && onStep.z < base.getZ() + 9.5,
				"a slam aimed at a low step's front should land on top of it, landed at " + onStep);
		check(stepPlan != null && stepPlan.distanceTo(onStep) < 0.6, "the outline (" + stepPlan + ") should show where the slam lands (" + onStep + ")");
		clearArena();

		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
	}

	// ---- Charge rounds: first contact, no ricochet (BUG-25) -----------------------

	/** Server samples of every Charge round, one per server tick: {position, velocity}. */
	private static final Map<Integer, List<Vec3[]>> chargeTracks = new ConcurrentHashMap<>();
	/** Where each Charge round was when it was removed (the start of its detonation tick). */
	private static final Map<Integer, Vec3[]> chargeRemovals = new ConcurrentHashMap<>();
	private static volatile boolean trackCharge;

	private static void registerChargeTracker() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (!trackCharge) return;
			for (ServerLevel level : s.getAllLevels()) {
				for (ChargeRoundEntity round : level.getEntities(ModEntities.CHARGE_ROUND, e -> !e.isRemoved())) {
					chargeTracks.computeIfAbsent(round.getId(), id -> Collections.synchronizedList(new ArrayList<>()))
							.add(new Vec3[] {round.position(), round.getDeltaMovement()});
				}
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (trackCharge && entity instanceof ChargeRoundEntity round) {
				chargeRemovals.put(round.getId(), new Vec3[] {round.position(), round.getDeltaMovement()});
			}
		});
	}

	/**
	 * Hold the trigger for {@code holdTicks} (12: one round, 24: two, 40: three), release, and
	 * record every round until all are gone. Returns the rounds' ids.
	 */
	private Set<Integer> fireChargeTracked(ClientGameTestContext ctx, int holdTicks) {
		refill();
		chargeTracks.clear();
		chargeRemovals.clear();
		trackCharge = true;
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(holdTicks);
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30); // a round reaching 10 blocks takes ~7 ticks
		trackCharge = false;
		Set<Integer> ids = new HashSet<>(chargeTracks.keySet());
		ids.addAll(chargeRemovals.keySet());
		check(server.computeOnServer(s -> player(s).level().getEntities(ModEntities.CHARGE_ROUND, e -> true).isEmpty()),
				"every Charge round should have detonated");
		ctx.waitTicks(20); // fire cooldown before the next shot
		return ids;
	}

	/**
	 * Checks one round's flight north (-Z) at a surface facing south at {@code faceZ}: it always
	 * flew north, never moved back, never got past the surface, and its last position was within a
	 * tick's move of it (the contact, where it went off, lies between that position and the next).
	 */
	private void checkRoundStoppedAt(int id, double faceZ, String what) {
		List<Vec3[]> samples = chargeTracks.getOrDefault(id, List.of());
		Vec3[] removal = chargeRemovals.get(id);
		check(removal != null, what + ": round " + id + " should have been removed (detonated)");
		List<Vec3[]> path = new ArrayList<>(samples);
		path.add(removal);
		for (int i = 0; i < path.size(); i++) {
			Vec3 pos = path.get(i)[0];
			Vec3 vel = path.get(i)[1];
			check(vel.z < -1.0, what + ": round " + id + " should keep flying north, velocity " + vel + " at tick " + i);
			check(pos.z >= faceZ, what + ": round " + id + " got past the surface at z " + faceZ + ": " + pos);
			if (i > 0) {
				double moved = path.get(i - 1)[0].z - pos.z;
				// The removal record repeats the last sample (same tick's start position).
				check(moved > 1.0 || (i == path.size() - 1 && Math.abs(moved) < 1.0E-9),
						what + ": round " + id + " should only move north, moved " + moved + " at tick " + i);
			}
		}
		double gap = removal[0].z - faceZ;
		check(gap <= 1.5 + 0.2, what + ": round " + id + " should detonate on first contact, it went off " + gap
				+ " blocks (more than a tick's move) short of the surface");
	}

	/** Charge rounds detonate on first contact with a wall or a non-living object, at any range and round count. */
	private void testChargeContact(ClientGameTestContext ctx) {
		setForm(ctx, WeaponForm.CHARGE);
		// Walls at 3, 5 and 8 blocks: first contact after ~1, 3 and 5 ticks (the reported bounce was ~3).
		for (int d : new int[] {3, 5, 8}) {
			clearArena();
			fill(-3, 0, -d, 3, 3, -d, "minecraft:stone");
			double faceZ = base.getZ() - d + 1;
			ctx.getInput().lookAt(base.offset(0, 1, -d));
			ctx.waitTicks(3);
			Set<Integer> ids = fireChargeTracked(ctx, 12);
			check(ids.size() == 1, "a 1-round shot should fire 1 round, fired " + ids.size());
			for (int id : ids) checkRoundStoppedAt(id, faceZ, "1 round at a wall " + d + " blocks away");
		}
		// 2 and 3 rounds at the 5-block wall: their blasts (7 / 11 blocks) must not throw each other back.
		for (int[] shot : new int[][] {{24, 2}, {40, 3}}) {
			clearArena();
			fill(-3, 0, -5, 3, 3, -5, "minecraft:stone");
			ctx.getInput().lookAt(base.offset(0, 1, -5));
			ctx.waitTicks(3);
			Set<Integer> ids = fireChargeTracked(ctx, shot[0]);
			check(ids.size() == shot[1], "a " + shot[1] + "-round shot should fire " + shot[1] + " rounds, fired " + ids.size());
			for (int id : ids) checkRoundStoppedAt(id, base.getZ() - 4, shot[1] + " rounds at a wall 5 blocks away");
		}

		// Non-living objects stop it too: an armor stand and a boat, 6 blocks out, open field behind them.
		for (String kind : List.of("armor stand", "boat")) {
			clearArena();
			Vec3 at = floorPos(0, -6);
			int objectId = server.computeOnServer(s -> {
				ServerLevel level = player(s).level();
				Entity object = kind.equals("boat") ? EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND)
						: EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
				object.snapTo(at.x, at.y, at.z, 0f, 0f);
				level.addFreshEntity(object);
				return object.getId();
			});
			ctx.waitTicks(3);
			AABB box = server.computeOnServer(s -> player(s).level().getEntity(objectId).getBoundingBox());
			ctx.runOnClient(mc -> mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, box.getCenter()));
			ctx.waitTicks(3);
			Set<Integer> ids = fireChargeTracked(ctx, 12);
			check(ids.size() == 1, "a 1-round shot should fire 1 round, fired " + ids.size());
			// The round's box (0.15 out from its centre) touches the object's south side.
			for (int id : ids) checkRoundStoppedAt(id, box.maxZ + 0.15 - 1.0E-3, "1 round at " + kind);
			if (kind.equals("armor stand")) {
				check(server.computeOnServer(s -> player(s).level().getEntity(objectId) == null),
						"the Charge blast should break the armor stand it hit");
			}
		}

		// A blast never pushes a round (vanilla's explosion knockback used to send it back at full speed).
		Vec3 after = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			Vec3 at = new Vec3(base.getX() + 0.5, base.getY() + 6, base.getZ() - 6.5);
			ChargeRoundEntity round = ChargeRoundEntity.create(level, p, at, new Vec3(1, 0, 0), null, 1f, 1f, 1f);
			level.addFreshEntity(round);
			level.explode(null, at.x - 1.0, at.y, at.z, 3f, Level.ExplosionInteraction.NONE);
			Vec3 v = round.getDeltaMovement();
			round.discard();
			return v;
		});
		check(after.distanceTo(new Vec3(1.5, 0, 0)) < 1.0E-6, "an explosion must not push a Charge round, velocity " + after);
		setForm(ctx, WeaponForm.GRIP);
		clearArena();
	}

	// ---- Catch: tridents and lit TNT -------------------------------------------

	/** Every trident copy anywhere near: flying, lying, caught, or in the player's inventory. */
	private int tridentCopies(MinecraftServer s) {
		ServerPlayer p = player(s);
		ServerLevel level = p.level();
		AABB area = p.getBoundingBox().inflate(96);
		int n = level.getEntitiesOfClass(ThrownTrident.class, area, e -> e.isAlive()).size();
		n += level.getEntitiesOfClass(ItemEntity.class, area, i -> i.isAlive() && i.getItem().is(Items.TRIDENT))
				.stream().mapToInt(i -> i.getItem().getCount()).sum();
		n += level.getEntitiesOfClass(LaunchedBlockEntity.class, area, e -> e.isAlive() && e.isTrident()).size();
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			if (p.getInventory().getItem(i).is(Items.TRIDENT)) n += p.getInventory().getItem(i).getCount();
		}
		return n;
	}

	/** A named, worn trident with one enchantment, thrown by nobody, dropped 3 blocks north; returns its id. */
	private int spawnTrident(ResourceKey<Enchantment> enchantment, int level, String name) {
		return server.computeOnServer(s -> {
			ServerLevel world = player(s).level();
			ItemStack stack = new ItemStack(Items.TRIDENT);
			stack.enchant(world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment), level);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
			stack.setDamageValue(5);
			Vec3 at = floorPos(0, -3);
			ThrownTrident trident = new ThrownTrident(world, at.x, at.y + 0.3, at.z, stack);
			trident.pickup = AbstractArrow.Pickup.ALLOWED;
			world.addFreshEntity(trident);
			return trident.getId();
		});
	}

	/** Is {@code stack} the test trident: same name, wear and enchantment level? */
	private static boolean isTestTrident(MinecraftServer s, ItemStack stack, ResourceKey<Enchantment> enchantment, int level, String name) {
		var holder = player(s).level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment);
		return stack.is(Items.TRIDENT) && name.equals(stack.getHoverName().getString()) && stack.getDamageValue() == 5
				&& EnchantmentHelper.getItemEnchantmentLevel(holder, stack) == level;
	}

	private int testTridentsIn(MinecraftServer s, double radius, ResourceKey<Enchantment> enchantment, int level, String name) {
		ServerPlayer p = player(s);
		int n = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(radius),
				i -> i.isAlive() && isTestTrident(s, i.getItem(), enchantment, level, name)).size();
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (isTestTrident(s, inv.getItem(i), enchantment, level, name)) n += inv.getItem(i).getCount();
		}
		return n;
	}

	private void catchTrident(ClientGameTestContext ctx, int tridentId) {
		ctx.getInput().lookAt(base.offset(0, 0, -3));
		ctx.waitTicks(15); // let it land
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedProjectile() != null
				&& ClientAbilityController.highlightedProjectile().getId() == tridentId), "a trident nearby should be highlighted for Catch");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isTrident()), "Launch should catch the trident");
		check(server.computeOnServer(s -> player(s).level().getEntity(tridentId) == null), "the real trident should be gone once caught");
		check(server.computeOnServer(this::tridentCopies) == 1, "catching must not copy the trident");
	}

	/** Catch a trident and throw it back: one copy throughout, the item (name, wear, enchantments) kept; Loyalty comes home. */
	private void testTridentCatch(ClientGameTestContext ctx) {
		check(server.computeOnServer(this::tridentCopies) == 0, "no tridents before the test");

		// 1) Impaling II: catch, throw at a zombie, it drops where it hit as the same item.
		int tridentId = spawnTrident(Enchantments.IMPALING, 2, "Test Trident");
		catchTrident(ctx, tridentId);
		check(server.computeOnServer(s -> heldObjects(s).getFirst().isFoil()), "an enchanted trident should keep its glint while held");
		ctx.takeScreenshot("jessemod_launch_trident_held");
		Vec3 target = floorPos(0, -8);
		spawnZombie(target);
		ctx.getInput().lookAt(base.offset(0, 1, -8));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(25);
		check(zombieHealth(target) < 20f, "the thrown trident should hit the zombie, health " + zombieHealth(target));
		check(server.computeOnServer(s -> player(s).level().getEntities(ModEntities.LAUNCHED_BLOCK, e -> true).isEmpty()),
				"nothing should be left in flight");
		check(server.computeOnServer(this::tridentCopies) == 1, "throwing must neither lose nor copy the trident, copies "
				+ server.computeOnServer(this::tridentCopies));
		check(server.computeOnServer(s -> testTridentsIn(s, 32, Enchantments.IMPALING, 2, "Test Trident")) == 1,
				"the trident should drop where it hit as the same item (name, wear, Impaling II)");

		// 2) Cancel drops it as the same item.
		clearArena();
		refill();
		tridentId = spawnTrident(Enchantments.IMPALING, 2, "Cancelled Trident");
		catchTrident(ctx, tridentId);
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(this::tridentCopies) == 1, "cancelling must neither lose nor copy the trident");
		check(server.computeOnServer(s -> testTridentsIn(s, 8, Enchantments.IMPALING, 2, "Cancelled Trident")) == 1,
				"a cancelled trident should drop as the same item");

		// 3) Loyalty III thrown back: it flies home into the thrower's inventory.
		clearArena();
		refill();
		tridentId = spawnTrident(Enchantments.LOYALTY, 3, "Loyal Trident");
		catchTrident(ctx, tridentId);
		spawnZombie(target);
		ctx.getInput().lookAt(base.offset(0, 1, -8));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		boolean home = false;
		for (int t = 0; t < 120 && !home; t += 5) {
			ctx.waitTicks(5);
			home = server.computeOnServer(s -> {
				Inventory inv = player(s).getInventory();
				for (int i = 0; i < inv.getContainerSize(); i++) {
					if (isTestTrident(s, inv.getItem(i), Enchantments.LOYALTY, 3, "Loyal Trident")) return true;
				}
				return false;
			});
		}
		check(zombieHealth(target) < 20f, "the Loyalty trident should hit the zombie too");
		check(home, "a thrown-back Loyalty trident should return to the thrower's inventory");
		check(server.computeOnServer(this::tridentCopies) == 1, "the Loyalty return must neither lose nor copy the trident, copies "
				+ server.computeOnServer(this::tridentCopies));
		server.runOnServer(s -> player(s).getInventory().clearOrCountMatchingItems(st -> st.is(Items.TRIDENT), -1, player(s).inventoryMenu.getCraftSlots()));
		clearArena();
	}

	private int spawnLitTnt(Vec3 at, int fuse) {
		return server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, null);
			tnt.setDeltaMovement(Vec3.ZERO);
			tnt.setFuse(fuse);
			level.addFreshEntity(tnt);
			return tnt.getId();
		});
	}

	private int litTntCount() {
		return server.computeOnServer(s -> player(s).level().getEntities(EntityTypes.TNT, e -> true).size());
	}

	/**
	 * Lit TNT: caught, its fuse stops (held past it, nothing happens); cancelled, it's unlit TNT again. Thrown
	 * TNT (caught lit, an unlit world block, or from the inventory) goes off with one Charge round's blast and
	 * breaks no blocks; cancelled unlit TNT comes back (placed, or to the inventory) without exploding.
	 */
	private void testTntCatch(ClientGameTestContext ctx) {
		Vec3 spot = floorPos(0, -4);
		int tntId = spawnLitTnt(spot, 40);
		ctx.getInput().lookAt(base.offset(0, 0, -4));
		ctx.waitTicks(2);
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedProjectile() != null
				&& ClientAbilityController.highlightedProjectile().getId() == tntId), "lit TNT should be highlighted for Catch");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isTnt()), "Launch should catch lit TNT");
		check(litTntCount() == 0, "the lit TNT should be gone once caught");
		ctx.takeScreenshot("jessemod_launch_tnt_held");
		// Well past its 40-tick fuse: still held, nothing went off.
		ctx.waitTicks(80);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isTnt()),
				"caught TNT should still be held past its old fuse");
		check(litTntCount() == 0, "no lit TNT should reappear");
		check(server.computeOnServer(s -> player(s).level().getBlockState(base.offset(0, -1, -4)).is(Blocks.STONE)
						&& player(s).level().getBlockState(base.offset(0, -1, 0)).is(Blocks.STONE)),
				"held TNT must not explode (the floor is intact)");

		// Cancel: back where it was, unlit, no explosion.
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(30);
		BlockPos origin = base.offset(0, 0, -4);
		check(server.computeOnServer(s -> player(s).level().getBlockState(origin).is(Blocks.TNT)),
				"Cancel Launch should put the TNT back as an unlit TNT block");
		check(litTntCount() == 0 && heldCount() == 0
						&& server.computeOnServer(s -> player(s).level().getEntities(ModEntities.LAUNCHED_BLOCK, e -> true).isEmpty()),
				"cancelled TNT must not be lit or still flying");
		check(server.computeOnServer(s -> player(s).level().getBlockState(origin.below()).is(Blocks.STONE)), "cancelled TNT must not explode");
		check(server.computeOnServer(s -> PowerManager.get(player(s)).energy) >= PowerConfig.MAX_ENERGY - 1f, "cancelling should refund the energy");

		// Thrown with R: one Charge round's blast at the target, and no block is broken.
		clearArena();
		refill();
		int secondId = spawnLitTnt(spot, 40);
		Vec3 target = floorPos(0, -10);
		Vec3 bystander = floorPos(-2, -10);
		int targetId = spawnTestZombie(target, 100f, 0.0);
		int bystanderId = spawnTestZombie(bystander, 100f, 0.0);
		BlockPos beside = base.offset(1, 0, -10);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(beside, Blocks.COBBLESTONE.defaultBlockState()));
		ctx.getInput().lookAt(base.offset(0, 0, -4));
		ctx.waitTicks(2);
		check(ctx.computeOnClient(mc -> ClientAbilityController.highlightedProjectile() != null
				&& ClientAbilityController.highlightedProjectile().getId() == secondId), "the second lit TNT should be highlighted");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isTnt()), "Launch should catch the second TNT");
		ctx.getInput().lookAt(base.offset(0, 1, -10));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(20);
		checkTntBlast(targetId, bystanderId, "thrown lit TNT");
		check(server.computeOnServer(s -> player(s).level().getBlockState(beside).is(Blocks.COBBLESTONE)), "thrown TNT must not break blocks");
		checkFloorIntact("thrown lit TNT");
		check(litTntCount() == 0 && launchObjectCount() == 0, "nothing should be left after the explosion");

		// An unlit TNT block from the world: thrown, it explodes too (here killing a plain zombie), breaking nothing.
		clearArena();
		refill();
		BlockPos tntBlock = base.offset(0, 0, -4);
		server.runOnServer(s -> {
			player(s).level().setBlockAndUpdate(tntBlock, Blocks.TNT.defaultBlockState());
			player(s).level().setBlockAndUpdate(beside, Blocks.COBBLESTONE.defaultBlockState());
		});
		spawnZombie(target);
		ctx.getInput().lookAt(tntBlock);
		ctx.waitTicks(4);
		check(tntBlock.equals(ctx.computeOnClient(mc -> ClientAbilityController.highlightedBlock())), "an unlit TNT block should be a Launch target");
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().explodesOnImpact()
				&& !heldObjects(s).getFirst().isTnt() && player(s).level().getBlockState(tntBlock).isAir()), "Launch should pick up the TNT block (unlit)");
		check(litTntCount() == 0, "picking up a TNT block must not light it");
		ctx.getInput().lookAt(base.offset(0, 1, -10));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(20);
		check(server.computeOnServer(s -> zombiesNear(s, target, 2.0).isEmpty()), "a thrown TNT block should explode on the zombie and kill it");
		check(server.computeOnServer(s -> player(s).level().getBlockState(beside).is(Blocks.COBBLESTONE)), "a thrown TNT block must not break blocks");
		checkFloorIntact("thrown TNT block");
		check(litTntCount() == 0 && launchObjectCount() == 0 && itemCount(Items.TNT) == 0
						&& server.computeOnServer(s -> !player(s).level().getBlockState(tntBlock).is(Blocks.TNT)),
				"a thrown TNT block is used up: no TNT block, item, lit TNT or Launch object left");

		// Cancel on an unlit world TNT: back in place, nothing explodes.
		clearArena();
		refill();
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(tntBlock, Blocks.TNT.defaultBlockState()));
		ctx.getInput().lookAt(tntBlock);
		ctx.waitTicks(4);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(4);
		check(heldCount() == 1, "Launch should pick up the TNT block to cancel");
		ctx.getInput().lookAt(180f, -10f); // look away so it has to fly back
		ctx.waitTicks(5);
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(30);
		check(server.computeOnServer(s -> player(s).level().getBlockState(tntBlock).is(Blocks.TNT)), "Cancel Launch should put the TNT block back");
		check(litTntCount() == 0 && heldCount() == 0 && launchObjectCount() == 0, "a cancelled TNT block must not be lit or still flying");
		checkFloorIntact("cancelled TNT block");

		// TNT from the inventory (Sneak + Launch): thrown, it explodes; cancelled, it comes back.
		clearArena();
		refill();
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TNT, 2)));
		int invTargetId = spawnTestZombie(target, 100f, 0.0);
		int invBystanderId = spawnTestZombie(bystander, 100f, 0.0);
		server.runOnServer(s -> player(s).level().setBlockAndUpdate(beside, Blocks.COBBLESTONE.defaultBlockState()));
		ctx.getInput().lookAt(base.offset(0, 1, -10));
		ctx.waitTicks(3);
		sneakLaunch(ctx);
		check(server.computeOnServer(s -> heldObjects(s).size() == 1 && heldObjects(s).getFirst().isFromInventory()
				&& heldObjects(s).getFirst().getBlockState().is(Blocks.TNT)), "Sneak + Launch should hold a TNT from the offhand");
		check(server.computeOnServer(s -> player(s).getOffhandItem().getCount() == 1), "one TNT should be used up");
		ctx.waitTicks(4);
		ctx.getInput().pressKey(ModKeyMappings.LAUNCH);
		ctx.waitTicks(20);
		checkTntBlast(invTargetId, invBystanderId, "thrown inventory TNT");
		check(server.computeOnServer(s -> player(s).level().getBlockState(beside).is(Blocks.COBBLESTONE)), "a thrown inventory TNT must not break blocks");
		checkFloorIntact("thrown inventory TNT");
		check(litTntCount() == 0 && launchObjectCount() == 0 && itemCount(Items.TNT) == 0
						&& server.computeOnServer(s -> player(s).getInventory().countItem(Items.TNT) == 1),
				"a thrown inventory TNT is used up (one left, nothing dropped)");
		refill();
		sneakLaunch(ctx);
		check(server.computeOnServer(s -> PowerManager.get(player(s)).heldIds.size() == 1 && player(s).getOffhandItem().isEmpty()), "Sneak + Launch should take the last TNT");
		ctx.getInput().pressKey(ModKeyMappings.CANCEL_LAUNCH);
		ctx.waitTicks(20);
		check(heldCount() == 0 && litTntCount() == 0 && launchObjectCount() == 0, "a cancelled inventory TNT must not be lit or still flying");
		check(server.computeOnServer(s -> player(s).getInventory().countItem(Items.TNT) == 1), "a cancelled inventory TNT should come back to the inventory");
		server.runOnServer(s -> player(s).getInventory().clearOrCountMatchingItems(st -> st.is(Items.TNT), -1, player(s).inventoryMenu.getCraftSlots()));
		clearArena();
	}

	/** A still zombie with {@code maxHealth} (full) and {@code armor}; its id. */
	private int spawnTestZombie(Vec3 pos, float maxHealth, double armor) {
		return server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
			zombie.snapTo(pos.x, pos.y, pos.z, 180f, 0f);
			zombie.setNoAi(true);
			zombie.setPersistenceRequired();
			zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHealth);
			zombie.getAttribute(Attributes.ARMOR).setBaseValue(armor);
			zombie.setHealth(maxHealth);
			level.addFreshEntity(zombie);
			return zombie.getId();
		});
	}

	/** Health lost by the (unarmored, 100 HP) zombie {@code id}; 100 if it's gone. */
	private float healthLost(int id) {
		return server.computeOnServer(s -> player(s).level().getEntity(id) instanceof Zombie z && z.isAlive() ? z.getMaxHealth() - z.getHealth() : 100f);
	}

	/**
	 * A thrown TNT hit {@code targetId} with one Charge round's blast: the full centre damage on the target
	 * (the blast is at its body centre) and the Charge falloff on {@code bystanderId}, 2 blocks to the side.
	 */
	private void checkTntBlast(int targetId, int bystanderId, String what) {
		float[] expected = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			float centre = ChargeRoundEntity.blastCenterDamage(p);
			float radius = ChargeRoundEntity.singleRoundBlastRadius(p);
			check(Math.abs(centre - PowerConfig.CHARGE_BLAST_DAMAGE * SkillTree.weaponDamageMultiplier(p, WeaponForm.CHARGE)) < 1.0E-4f,
					"TNT centre damage should be one Charge round's, " + centre);
			check(Math.abs(radius - PowerConfig.CHARGE_BLAST_RADIUS[0] * SkillTree.chargeBlastRadiusMultiplier(p)) < 1.0E-4f,
					"TNT blast radius should be one Charge round's, " + radius);
			Entity t = p.level().getEntity(targetId), b = p.level().getEntity(bystanderId);
			if (t == null || b == null) return new float[] {centre, -1f};
			double d = t.getBoundingBox().getCenter().distanceTo(b.getBoundingBox().getCenter());
			return new float[] {centre, (float) (centre * (1.0 - 0.75 * Math.min(1.0, d / radius)))};
		});
		float onTarget = healthLost(targetId), onBystander = healthLost(bystanderId);
		check(Math.abs(onTarget - expected[0]) < 0.05f, what + ": the target should take one Charge round's centre damage "
				+ expected[0] + ", took " + onTarget);
		check(expected[1] > 0f && Math.abs(onBystander - expected[1]) < 0.3f, what + ": a zombie 2 blocks off should take the Charge falloff "
				+ expected[1] + ", took " + onBystander);
	}

	private void checkFloorIntact(String what) {
		check(server.computeOnServer(s -> {
			for (int x = -4; x <= 4; x++) {
				for (int z = -14; z <= 0; z++) {
					if (!player(s).level().getBlockState(base.offset(x, -1, z)).is(Blocks.STONE)) return false;
				}
			}
			return true;
		}), what + " must not break the floor");
	}

	private int launchObjectCount() {
		return server.computeOnServer(s -> player(s).level().getEntities(ModEntities.LAUNCHED_BLOCK, e -> true).size());
	}

	private int itemCount(net.minecraft.world.item.Item item) {
		return server.computeOnServer(s -> player(s).level().getEntitiesOfClass(ItemEntity.class,
				player(s).getBoundingBox().inflate(32), e -> e.getItem().is(item)).size());
	}

	// ---- Stasis Field: a 10-block sphere --------------------------------------------

	private int spawnFlyingArrow(Vec3 at, Vec3 velocity, boolean ownedByPlayer) {
		return server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			Arrow arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
			arrow.setPos(at.x, at.y, at.z);
			arrow.setNoGravity(true);
			arrow.setDeltaMovement(velocity);
			arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
			if (ownedByPlayer) arrow.setOwner(player(s));
			level.addFreshEntity(arrow);
			return arrow.getId();
		});
	}

	/** An arrow fired by a still skeleton the player has seized (an ally), flying with {@code velocity}. */
	private int spawnAllyArrow(Vec3 at, Vec3 velocity) {
		return server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = p.level();
			Skeleton skeleton = EntityTypes.SKELETON.create(level, EntitySpawnReason.COMMAND);
			skeleton.snapTo(p.getX() + 2, p.getY(), p.getZ() + 6, 0f, 0f);
			skeleton.setNoAi(true);
			skeleton.setPersistenceRequired();
			skeleton.setAttached(ModAttachments.SEIZED_BY, p.getUUID());
			level.addFreshEntity(skeleton);
			check(SeizeAbility.isAllyOf(skeleton, p), "the skeleton should count as the player's ally");
			Arrow arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
			arrow.setPos(at.x, at.y, at.z);
			arrow.setNoGravity(true);
			arrow.setDeltaMovement(velocity);
			arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
			arrow.setOwner(skeleton);
			level.addFreshEntity(arrow);
			return arrow.getId();
		});
	}

	/** {speed, base damage} of an arrow, or null if it's gone. */
	private double[] arrowState(int id) {
		return server.computeOnServer(s -> player(s).level().getEntity(id) instanceof AbstractArrow arrow
				? new double[] {arrow.getDeltaMovement().length(), ((AbstractArrowAccessor) arrow).jessemod$getBaseDamage()} : null);
	}

	private static String speedOf(double[] state) {
		return state == null ? "gone" : String.valueOf(state[0]);
	}

	/** Projectiles inside 10 blocks slow whichever way they fly; one just outside doesn't; the player's own never. */
	private void testStasisField(ClientGameTestContext ctx) {
		server.runCommand("jessemod skills set @a projectile_slow 3");
		ctx.waitTicks(3);
		float slow = server.computeOnServer(s -> SkillTree.projectileSlow(player(s)));
		check(slow > 0.5f, "Stasis Field 3 should be on, slow " + slow);
		double keep = 1.0 - slow;
		Vec3 c = server.computeOnServer(s -> player(s).getBoundingBox().getCenter());
		int inside = spawnFlyingArrow(c.add(-14.5, 0, -9.5), new Vec3(3, 0, 0), false); // passes 9.5 blocks off
		int outside = spawnFlyingArrow(c.add(-14.5, 0, 10.5), new Vec3(3, 0, 0), false); // passes 10.5 blocks off
		int away = spawnFlyingArrow(c.add(3, 0, -3), new Vec3(0, 0, -3), false); // inside, flying away
		int own = spawnFlyingArrow(c.add(-3, 0, -3), new Vec3(0, 0, -3), true); // the player's own
		int aimed = spawnFlyingArrow(c.add(9, 0, 0), new Vec3(-3, 0, 0), false); // at the middle of the body
		int ally = spawnAllyArrow(c.add(3, 0, 3), new Vec3(0, 0, 3)); // shot by the player's seized mob
		ctx.waitTicks(2);
		double[] aimedState = arrowState(aimed);
		check(aimedState != null && aimedState[0] < 3.0 * keep + 0.05, "an arrow flying at the player should slow, speed " + speedOf(aimedState));
		check(Math.abs(aimedState[1] - 2.0 / keep) < 0.01, "an arrow flying at the player should keep its damage, base " + aimedState[1]);
		ctx.waitTicks(10);
		double[] in = arrowState(inside), out = arrowState(outside), aw = arrowState(away), mine = arrowState(own);
		check(in != null && in[0] < 3.0 * keep + 0.05, "a sideways arrow passing 9.5 blocks off should slow, speed " + speedOf(in));
		check(in[1] == 2.0, "a passing arrow keeps its base damage (it hits softer), base " + in[1]);
		check(out != null && out[0] > 2.5 && out[1] == 2.0, "an arrow passing 10.5 blocks off should not slow, speed " + speedOf(out));
		check(aw != null && aw[0] < 3.0 * keep + 0.05 && aw[1] == 2.0, "an arrow flying away inside the field should slow, speed " + speedOf(aw));
		check(mine != null && mine[0] > 2.5, "the player's own arrow must not slow, speed " + speedOf(mine));
		double[] allied = arrowState(ally);
		check(allied != null && allied[0] > 2.5 && allied[1] == 2.0, "an arrow shot by the player's seized mob must not slow, speed " + speedOf(allied));
		server.runCommand("kill @e[type=minecraft:arrow]");
		server.runCommand("kill @e[type=minecraft:skeleton]");
		server.runCommand("jessemod skills set @a projectile_slow 0");
		ctx.waitTicks(3);
	}

	// ---- Levitate: hits while hovering, slam immunity, slam mastery -----------------

	/** A still zombie floating next to the player, to hit them with (a mob attack's knockback included). */
	private int spawnAttacker(MinecraftServer s, double dx) {
		ServerPlayer p = player(s);
		ServerLevel level = p.level();
		Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
		zombie.snapTo(p.getX() + dx, p.getY(), p.getZ(), 0f, 0f);
		zombie.setNoAi(true);
		zombie.setNoGravity(true);
		zombie.setPersistenceRequired();
		level.addFreshEntity(zombie);
		return zombie.getId();
	}

	/** One mob hit on the player from {@code attackerId}, past the hurt cooldown; whether it went through. */
	private boolean hitPlayer(MinecraftServer s, int attackerId, float amount) {
		ServerPlayer p = player(s);
		p.invulnerableTime = 0;
		Zombie attacker = (Zombie) p.level().getEntity(attackerId);
		return p.hurtServer(p.level(), p.level().damageSources().mobAttack(attacker), amount);
	}

	/** BUG-26: a hit while hovering pushes sideways but doesn't bob the height (server or client). */
	private void testHoverHit(ClientGameTestContext ctx) {
		server.runCommand("effect clear @a minecraft:resistance");
		ctx.waitTicks(3);
		doublePressAndHoldJump(ctx, 12);
		ctx.waitTicks(30); // let the hover settle
		check(clientPhase(ctx) == LevitationPhase.HOVER && server.computeOnServer(s -> PowerManager.get(player(s)).levitation) == LevitationPhase.HOVER,
				"releasing jump should hover, phase " + clientPhase(ctx));
		double y0 = server.computeOnServer(s -> player(s).getY());
		double cy0 = ctx.computeOnClient(mc -> mc.player.getY());
		check(Math.abs(y0 - cy0) < 1.0E-3, "server and client should agree on the hover height: " + y0 + " / " + cy0);
		Vec3 start = server.computeOnServer(s -> player(s).position());
		// Health is read right away: the saturation effect heals it back within ticks.
		float lost = server.computeOnServer(s -> {
			float before = player(s).getHealth();
			return hitPlayer(s, spawnAttacker(s, 1.0), 2f) ? before - player(s).getHealth() : 0f;
		});
		check(lost > 0f, "the hit should land and do damage");
		double worst = 0;
		for (int i = 0; i < 20; i++) {
			ctx.waitTicks(1);
			double sy = server.computeOnServer(s -> player(s).getY());
			double cy = ctx.computeOnClient(mc -> mc.player.getY());
			worst = Math.max(worst, Math.max(Math.abs(sy - y0), Math.abs(cy - cy0)));
		}
		check(worst < 0.01, "a hit while hovering must not change the height, moved up to " + worst);
		Vec3 end = server.computeOnServer(s -> player(s).position());
		double pushed = Math.hypot(end.x - start.x, end.z - start.z);
		check(pushed > 0.2, "the hit's sideways knockback should still push, moved " + pushed);
		check(clientPhase(ctx) == LevitationPhase.HOVER, "a hit should not end the hover");
		// Back down.
		ctx.getInput().holdKeyFor(options -> options.keyJump, 2);
		ctx.waitFor(mc -> mc.player.onGround(), 400);
		ctx.waitTicks(5);
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
		server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
		clearArena();
	}

	/**
	 * BUG-27: through the dive, at touchdown and for a moment after, enemy hits do nothing (and a
	 * raised light shield doesn't pay for them); then hits land again.
	 */
	private void testSlamInvulnerable(ClientGameTestContext ctx) {
		server.runCommand("effect clear @a minecraft:resistance");
		// A light shield (Sneak + Shield) is allowed in a slam; it must not soak the hits the slam ignores.
		ctx.getInput().holdKey(options -> options.keyShift);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(ModKeyMappings.SHIELD);
		ctx.waitTicks(3);
		ctx.getInput().releaseKey(options -> options.keyShift);
		ctx.waitTicks(2);
		check(server.computeOnServer(s -> ShieldAbility.isLight(player(s))), "Sneak + Shield should raise a light shield");
		refill();
		ctx.getInput().lookAt(0f, 90f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		int attacker = server.computeOnServer(s -> spawnAttacker(s, 7.0)); // outside the blast
		server.runOnServer(s -> PowerManager.get(player(s)).lastSlamAt = null);
		float health = server.computeOnServer(s -> player(s).getHealth());
		float shield = shieldLeft();
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		int inDive = 0, afterLanding = 0;
		for (int t = 0; t < 60 && afterLanding < 8; t++) {
			// {phase, hit made, hit went through}
			int[] r = server.computeOnServer(s -> {
				PowerState st = PowerManager.get(player(s));
				boolean slam = st.levitation == LevitationPhase.SLAM;
				boolean justLanded = st.levitation == LevitationPhase.NONE && st.lastSlamAt != null;
				if (!slam && !justLanded) return new int[] {st.levitation.ordinal(), 0, 0};
				return new int[] {st.levitation.ordinal(), 1, hitPlayer(s, attacker, 4f) ? 1 : 0};
			});
			if (r[1] == 1) {
				check(r[2] == 0, "a hit during or just after a Ground Slam must not land (tick " + t + ", phase "
						+ LevitationPhase.values()[r[0]] + ")");
				if (r[0] == LevitationPhase.SLAM.ordinal()) inDive++;
				else afterLanding++;
			}
			ctx.waitTicks(1);
		}
		check(inDive >= 1, "the test should hit the player during the dive, hits " + inDive);
		check(afterLanding >= 8, "the test should hit the player from touchdown on, hits " + afterLanding);
		check(server.computeOnServer(s -> PowerManager.get(player(s)).lastSlamAt) != null, "the slam should have gone off");
		check(server.computeOnServer(s -> player(s).getHealth()) == health, "slam immunity: no health lost");
		check(near(shieldLeft(), shield), "slam immunity: the light shield must not pay for ignored hits, " + shield + " -> " + shieldLeft());
		// Once the immunity is over, hits land again (here on the light shield).
		ctx.waitTicks(PowerConfig.SLAM_INVULNERABLE_TICKS);
		server.runOnServer(s -> hitPlayer(s, attacker, 4f));
		check(shieldLeft() < shield, "a hit should land again once the slam's immunity is over (on the light shield), shield " + shieldLeft());
		ctx.getInput().pressKey(ModKeyMappings.SHIELD); // lower it
		ctx.waitTicks(3);
		check(shieldLeft() == 0f, "Shield should lower the light shield");
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
		server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
		clearArena();
	}

	private boolean slamNumbers(MinecraftServer s, double reach, double radius) {
		return Math.abs(SkillTree.slamAimRange(player(s)) - reach) < 1.0E-9 && Math.abs(SkillTree.slamRadius(player(s)) - radius) < 1.0E-9;
	}

	/** Defensive Mastery's mastery: +2% Ground Slam reach and radius a point, up to 50 (96 blocks, radius 8). */
	private void testSlamMastery(ClientGameTestContext ctx) {
		check(SkillTree.masteryCap(SkillNode.DEFENSIVE_MASTERY) == 50, "Defensive Mastery should take 50 mastery points");
		server.runCommand("jessemod skills max @a");
		server.runCommand("jessemod skills mastery set @a defensive_mastery 0");
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> slamNumbers(s, 48, 4)), "no mastery: base reach and radius");
		server.runCommand("jessemod skills mastery set @a defensive_mastery 1");
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> slamNumbers(s, 48.96, 4.08)), "1 point: +2%, 48.96 blocks, radius 4.08");
		server.runCommand("jessemod skills mastery set @a defensive_mastery 25");
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> slamNumbers(s, 72, 6)), "25 points: 72 blocks, radius 6");
		server.runCommand("jessemod skills mastery set @a defensive_mastery 60");
		ctx.waitTicks(3);
		check(server.computeOnServer(s -> SkillTree.data(player(s)).mastery(SkillNode.DEFENSIVE_MASTERY)) == 50, "mastery should stop at 50 points");
		check(server.computeOnServer(s -> slamNumbers(s, 96, 8)), "50 points: 96 blocks, radius 8");
		check(ctx.computeOnClient(mc -> Math.abs(SkillTree.slamAimRange(mc.player) - 96) < 1.0E-9 && Math.abs(SkillTree.slamRadius(mc.player) - 8) < 1.0E-9),
				"the client (ring and dive plan) should see the same reach and radius");

		// The radius: a zombie 6.5 blocks from a straight-down slam is out of reach at 4, hit at 8.
		for (int points : new int[] {0, 50}) {
			server.runCommand("jessemod skills mastery set @a defensive_mastery " + points);
			clearArena();
			refill();
			ctx.getInput().lookAt(0f, 90f);
			ctx.waitTicks(5);
			doublePressAndHoldJump(ctx, 80);
			Vec3 over = server.computeOnServer(s -> player(s).position());
			Vec3 zombieAt = new Vec3(over.x + 6.5, base.getY(), over.z);
			spawnZombie(zombieAt);
			ctx.waitTicks(5);
			if (points == 50) ctx.takeScreenshot("jessemod_slam_mastery_ring"); // radius-8 ring under the player
			ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
			ctx.waitFor(mc -> mc.player.onGround(), 60);
			ctx.waitTicks(5);
			float hp = server.computeOnServer(s -> zombiesNear(s, zombieAt, 2.0).stream().map(Zombie::getHealth).findFirst().orElse(0f));
			if (points == 0) check(hp >= 20f, "without mastery a zombie 6.5 blocks off is outside the slam, health " + hp);
			else check(hp < 20f, "with 50 mastery points (radius 8) a zombie 6.5 blocks off should be hit, health " + hp);
		}

		// The reach: aimed at ground 70 blocks out, the plan stops short without mastery and gets there with it.
		clearArena();
		refill();
		fill(-3, -1, 15, 3, -1, 80, "minecraft:stone");
		fill(-3, 0, 15, 3, 15, 80, "minecraft:air");
		ctx.getInput().lookAt(0f, 0f);
		ctx.waitTicks(5);
		doublePressAndHoldJump(ctx, 80);
		Vec3 far = new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 70.5);
		ctx.runOnClient(mc -> mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, far));
		server.runCommand("jessemod skills mastery set @a defensive_mastery 0");
		ctx.waitTicks(3);
		Vec3 shortPlan = ctx.computeOnClient(mc -> ClientLevitation.planSlam(mc.player).landing());
		check(shortPlan != null && shortPlan.z > base.getZ() + 40 && shortPlan.z < base.getZ() + 50,
				"without mastery a slam aimed 70 blocks out should stop at the 48-block reach, plan " + shortPlan);
		server.runCommand("jessemod skills mastery set @a defensive_mastery 50");
		ctx.waitTicks(3);
		Vec3 longPlan = ctx.computeOnClient(mc -> ClientLevitation.planSlam(mc.player).landing());
		check(longPlan != null && Math.abs(longPlan.z - far.z) < 1.0 && Math.abs(longPlan.y - far.y) < 0.01,
				"with 50 mastery points a slam aimed 70 blocks out should land there, plan " + longPlan);
		server.runOnServer(s -> PowerManager.get(player(s)).lastSlamAt = null);
		ctx.getInput().pressKey(ModKeyMappings.GROUND_SLAM);
		ctx.waitFor(mc -> mc.player.onGround(), 100);
		ctx.waitTicks(5);
		Vec3 blast = lastSlamAt();
		check(blast != null && blast.distanceTo(longPlan) < 0.5, "the mastered slam should go off on its ring " + longPlan + ", went off at " + blast);

		// Back to the test kit (it resets the tree, mastery included).
		giveTestKit(ctx);
		clearArena();
	}
}
