package com.jesse.jessemod.client;

import com.jesse.jessemod.client.HudLayout.Box;
import com.jesse.jessemod.client.HudLayout.Part;
import com.jesse.jessemod.client.HudLayout.Placement;
import com.jesse.jessemod.network.ModPayloads;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;

/** Inspect the real HUD geometry without changing the user's window or GUI scale. */
public final class HudRegressionChecks {
	private HudRegressionChecks() {}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError("[jessemod] " + message);
	}

	public static void savedPositions() {
		var path = FabricLoader.getInstance().getConfigDir().resolve("jessemod-hud.json");
		try {
			Files.writeString(path, """
					{"OLD_ONE": {}, "OLD_TWO": {}, "ENERGY": {"x": 0.5, "y": 0.25, "percent": 105}}
					""");
		} catch (IOException e) {
			throw new AssertionError("Could not write legacy test layout", e);
		}
		HudLayout.load();
		HudLayout layout = HudLayout.active().copy();
		Box legacy = layout.place(Part.ENERGY, 640, 360, 320, 8, 320, 7);
		check(legacy.y() == 90 && legacy.scale() == 1.05f, "unknown keys must not reset legacy placements");

		// Centre horizontally, 26.5 GUI pixels from the bottom, just above the hotbar.
		layout.set(Part.SHIELD, new Placement(0.5f, 213.5f / 240, 100, 320, 240));
		check(layout.save(), "replace existing layout");
		HudLayout.load();
		Box moved = HudLayout.active().place(Part.SHIELD, 640, 360, 0, 0, 182, 5);
		check(moved.x() == 320 && Math.abs(moved.y() - 333.5f) < 0.01f, "bottom offset must survive reload and resize");
		layout.set(Part.ENERGY, new Placement(0.5f, 355f / 480, 100, 854, 480, HudLayout.energyWidth(854), 7));
		var shorter = layout.place(Part.ENERGY, 480, 270, 0, 0, HudLayout.energyWidth(480), 7);
		check(Math.abs(shorter.y() - 355 * 270f / 480) < 0.01f, "interior position must stay proportional");
		int oldWidth = HudLayout.energyWidth(427);
		for (boolean right : new boolean[] {false, true}) {
			float centre = right ? 427 - oldWidth / 2f : oldWidth / 2f;
			for (int recorded : new int[] {0, oldWidth}) {
				layout.set(Part.ENERGY, new Placement(centre / 427, 0.5f, 100, 427, 240, recorded, 7));
				check(layout.save(), "save wide element");
				HudLayout.load();
				var wider = HudLayout.active().place(Part.ENERGY, 854, 480, 0, 0, HudLayout.energyWidth(854), 7);
				float margin = right ? 854 - wider.left() - wider.width() : wider.left();
				check(Math.abs(margin) < 0.01f, "wide element drifted from edge by " + margin);
			}
		}
		check(new HudLayout().save(), "reset profile after legacy layout test");
	}

	private static HudLayout render(Minecraft mc, Part editing, int parryScale) {
		HudLayout layout = new HudLayout();
		layout.set(Part.LAUNCH, new Placement(null, null, 150)); // force the two-line stack above the ring
		layout.set(Part.PARRY, new Placement(null, null, parryScale));
		return render(mc, editing, layout);
	}

	private static HudLayout render(Minecraft mc, Part editing, HudLayout layout) {
		return render(mc, editing, layout, 240);
	}

	private static HudLayout render(Minecraft mc, Part editing, HudLayout layout, int height) {
		var g = new GuiGraphicsExtractor(mc, new GuiRenderState(), 0, 0) {
			@Override public int guiWidth() { return 320; }
			@Override public int guiHeight() { return height; }
		};
		PowerHud.draw(g, layout, editing, 0);
		return layout;
	}

	public static void promptClearance(Minecraft mc) {
		boolean overheated = ClientPowerState.overheated;
		int held = ClientPowerState.heldCount;
		try {
			ClientPowerState.overheated = true;
			ClientPowerState.heldCount = 2;
			ClientPowerState.clearParry();
			var normal = render(mc, null, 100).bounds;
			var warning = render(mc, Part.OVERHEAT, 100).bounds;
			check(normal.get(Part.OVERHEAT).equals(warning.get(Part.OVERHEAT)), "normal warning should match editor");
			ClientPowerState.applyParry(new ModPayloads.ParryWindow(8, false));
			var offset = new HudLayout();
			offset.set(Part.AMMO, new Placement(205f / 320, 0.5f, 100));
			var small = render(mc, null, offset, 180).bounds;
			Box warningBox = small.get(Part.OVERHEAT);
			Box prompts = small.get(Part.LAUNCH);
			check(warningBox.left() > 160 && warningBox.left() < prompts.left() + prompts.width(),
					"test must overlap horizontally without crossing the centre line");
			check(prompts.bottom() < warningBox.top(), "off-centre label should displace the automatic stack");
			var graphics = new GuiGraphicsExtractor(mc, new GuiRenderState(), 0, 0);
			for (int height : new int[] {180, 240, 361}) {
				var sample = render(mc, Part.INVENTORY, new HudLayout(), height).bounds;
				var game = render(mc, null, new HudLayout(), height).bounds;
				for (Box box : java.util.List.of(sample.get(Part.INVENTORY), sample.get(Part.SEIZE),
						game.get(Part.LAUNCH), game.get(Part.OVERHEAT))) {
					box.pushText(graphics);
					check(graphics.pose().m21() == Math.round(box.top()) && graphics.pose().m20() == Math.round(box.x()),
							"fractional text translation " + box);
					graphics.pose().popMatrix();
				}
			}
			for (int scale : new int[] {100, 200}) {
				var live = render(mc, null, scale).bounds;
				var preview = render(mc, Part.PARRY, scale).bounds;
				for (var boxes : java.util.List.of(live, preview)) {
					var launch = boxes.get(Part.LAUNCH);
					var label = boxes.get(Part.OVERHEAT);
					var arc = boxes.get(Part.PARRY);
					check(launch.bottom() <= label.top() && label.bottom() <= arc.top(),
							"prompt / overheat / parry overlap at " + scale + "%: " + boxes);
				}
				check(preview.get(Part.SEIZE).bottom() <= preview.get(Part.OVERHEAT).top(), "last preview line overlaps warning");
				check(preview.get(Part.LAUNCH).top() >= preview.get(Part.LEVITATION).bottom(), "automatic stack must clear the timer");
			}
			HudLayout moved = new HudLayout();
			moved.set(Part.ENERGY, new Placement(0.5f, 0.25f, 105, 320, 240));
			var boxes = render(mc, Part.ENERGY, moved).bounds;
			check(boxes.get(Part.SEIZE).bottom() < boxes.get(Part.ENERGY).top(), "automatic stack must move away from a custom energy bar");
		} finally {
			ClientPowerState.clearParry();
			ClientPowerState.overheated = overheated;
			ClientPowerState.heldCount = held;
		}
	}

	/** Confirm the preview fill and colour are independent of the current energy balance. */
	public static void previewEnergy(Minecraft mc) {
		float previous = ClientPowerState.energy;
		try {
			for (float energy : new float[] {0, 100}) {
				ClientPowerState.energy = energy;
				var g = new GuiGraphicsExtractor(mc, new GuiRenderState(), 0, 0) {
					int energyColor;
					@Override public void fill(int x, int y, int endX, int endY, int color) {
						if (x == 0 && y == 0 && endY == 5 && endX == Math.round((HudLayout.energyWidth(guiWidth()) - 2) * 0.75f)) {
							energyColor = color;
						}
						super.fill(x, y, endX, endY, color);
					}
				};
				PowerHud.draw(g, new HudLayout(), Part.ENERGY, 0);
				check(g.energyColor == 0xFF7FE7FF, "sample energy should be bright at real energy " + energy);
			}
		} finally {
			ClientPowerState.energy = previous;
		}
	}

	/** Call the actual wrappers with vanilla stand-ins and check each slot independently. */
	public static void vanillaBars(Minecraft mc, boolean bar, boolean level) {
		var g = new GuiGraphicsExtractor(mc, new GuiRenderState(), 0, 0);
		boolean[] drawn = new boolean[2];
		ShieldClient.wrapInfoBar((graphics, delta) -> drawn[0] = true).extractRenderState(g, DeltaTracker.ZERO);
		ShieldClient.wrapExperienceLevel((graphics, delta) -> drawn[1] = true).extractRenderState(g, DeltaTracker.ZERO);
		check(drawn[0] == bar && drawn[1] == level, "unexpected vanilla bar/level visibility: " + drawn[0] + "/" + drawn[1]);
	}

	/** Simulate client ticks without advancing the local player, as during destination loading. */
	public static void parryClock(Minecraft mc) {
		try {
			ClientPowerState.clearParry();
			ClientPowerState.applyParry(new ModPayloads.ParryWindow(150, false));
			ClientPowerState.applyParry(new ModPayloads.ParryWindow(150, false));
			ClientPowerState.tickParry(true);
			check(ClientPowerState.parryFraction(mc.player, 0) == 0.75f, "duplicate sync or pause changed the fraction");
			for (int i = 0; i < 30; i++) ClientPowerState.tickParry(false);
			check(ClientPowerState.parryFraction(mc.player, 0) == 0.6f, "loading stalled the parry clock");
			for (int i = 0; i < 120; i++) ClientPowerState.tickParry(false);
			check(ClientPowerState.parryFraction(mc.player, 0) == 0, "window must expire during loading");
		} finally {
			ClientPowerState.clearParry();
		}
	}

	/** A packet can empty the selected slot between two frames without another targeting tick. */
	public static void emptyInventorySlot(Minecraft mc) {
		int slot = ClientAbilityController.inventoryLaunchSlot();
		var inventory = mc.player.getInventory();
		ItemStack stack = inventory.getItem(slot);
		try {
			check(render(mc, null, 100).bounds.containsKey(Part.INVENTORY), "eligible stack should render");
			inventory.setItem(slot, ItemStack.EMPTY);
			check(!render(mc, null, 100).bounds.containsKey(Part.INVENTORY), "empty slot must not render a preview");
		} finally {
			inventory.setItem(slot, stack);
		}
	}
}
