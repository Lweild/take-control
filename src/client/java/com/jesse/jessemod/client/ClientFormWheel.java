package com.jesse.jessemod.client;

import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.WeaponForm;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Weapon form wheel on the Switch Form key.
 * <ul>
 *   <li><b>Tap</b>: cycle to the next form (Sneak + tap: previous), as before.</li>
 *   <li><b>Hold</b>: a radial wheel opens; moving the mouse points at a form (the camera
 *       doesn't turn meanwhile, see {@code MouseHandlerMixin}); <b>release</b> to switch to it.
 *       Releasing without pointing anywhere changes nothing.</li>
 * </ul>
 * Forms sit clockwise from the top: Grip, Shatter, Spin, Pierce, Charge. Locked forms are
 * drawn greyed out; releasing on one shows "Locked: ..." and keeps the current form.
 */
public final class ClientFormWheel {
	private ClientFormWheel() {}

	/** Ticks the key must be held before the wheel opens (shorter = a tap). */
	private static final int OPEN_DELAY_TICKS = 4;
	/** Virtual cursor: raw mouse movement is scaled by this, and clamped to the wheel. */
	private static final double CURSOR_SCALE = 0.5;
	private static final double CURSOR_MAX = 60;
	/** The cursor must leave this dead zone before anything is selected. */
	private static final double DEADZONE = 12;

	private static boolean keyHeld;
	private static int heldTicks;
	private static boolean open;
	private static double cursorX;
	private static double cursorY;
	private static WeaponForm selected;

	public static boolean isOpen() {
		return open;
	}

	/** The form currently pointed at, or null while still in the dead zone. */
	public static WeaponForm selected() {
		return selected;
	}

	public static double cursorX() {
		return cursorX;
	}

	public static double cursorY() {
		return cursorY;
	}

	/** Angle (degrees, screen space: 0 = right, 90 = down) at the centre of a form's sector. */
	public static float sectorCenterDeg(WeaponForm form) {
		return -90f + form.ordinal() * (360f / WeaponForm.values().length);
	}

	public static void tick(Minecraft mc, LocalPlayer player) {
		boolean hasWeapon = ServiceWeaponItem.isWeapon(player.getMainHandItem()) || ServiceWeaponItem.isWeapon(player.getOffhandItem());
		boolean down = ModKeyMappings.SWITCH_FORM.isDown() && mc.gui.screen() == null && hasWeapon && player.isAlive();
		int clicks = 0;
		while (ModKeyMappings.SWITCH_FORM.consumeClick()) clicks++;

		if (down) {
			if (!keyHeld) {
				keyHeld = true;
				heldTicks = 0;
				cursorX = cursorY = 0;
				selected = null;
			}
			if (++heldTicks >= OPEN_DELAY_TICKS) open = true;
		} else if (keyHeld) {
			keyHeld = false;
			if (open) {
				open = false;
				if (selected != null && !Unlocks.refuseIfLocked(player, Unlock.forForm(selected))) {
					ClientPlayNetworking.send(new ModPayloads.SelectForm(selected.ordinal()));
				}
			} else {
				ClientPlayNetworking.send(new ModPayloads.SwitchForm(player.isShiftKeyDown()));
			}
		} else if (clicks > 0 && hasWeapon && mc.gui.screen() == null) {
			// A tap shorter than one tick: never seen as "down", but the click was counted.
			ClientPlayNetworking.send(new ModPayloads.SwitchForm(player.isShiftKeyDown()));
		} else if (clicks > 0) {
			// No weapon: let the server explain.
			ClientPlayNetworking.send(new ModPayloads.SwitchForm(false));
		}
	}

	/** Mouse movement while the wheel is open (instead of turning the camera). */
	public static void onMouseMoved(double dx, double dy) {
		cursorX += dx * CURSOR_SCALE;
		cursorY += dy * CURSOR_SCALE;
		double length = Math.sqrt(cursorX * cursorX + cursorY * cursorY);
		if (length > CURSOR_MAX) {
			cursorX *= CURSOR_MAX / length;
			cursorY *= CURSOR_MAX / length;
			length = CURSOR_MAX;
		}
		if (length >= DEADZONE) {
			// Keep the last choice inside the dead zone so a small wobble back doesn't clear it.
			selected = formAt(Math.toDegrees(Math.atan2(cursorY, cursorX)));
		}
	}

	private static WeaponForm formAt(double angleDeg) {
		WeaponForm[] forms = WeaponForm.values();
		double sector = 360.0 / forms.length;
		int index = (int) Math.round(Mth.wrapDegrees(angleDeg + 90.0) / sector);
		return forms[Math.floorMod(index, forms.length)];
	}

	public static void reset() {
		keyHeld = false;
		open = false;
		selected = null;
		cursorX = cursorY = 0;
	}
}
