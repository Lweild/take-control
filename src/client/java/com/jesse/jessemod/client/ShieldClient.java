package com.jesse.jessemod.client;

import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.power.PowerConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3x2fStack;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Client side of the Shield: the HUD (durability on the XP bar, the number where the XP level
 * goes, a soft blue glow around the screen edge in first person) and the per-player animation
 * timers the bubble renderer reads (pop-in when raised, a flash on every absorbed hit).
 * The durability itself comes from the synced {@code SHIELD} attachment on each player.
 */
public final class ShieldClient {
	private ShieldClient() {}

	/** Vanilla's contextual (XP) bar: 182 x 5, 24 px above the bottom plus a 5 px margin. */
	private static final int BAR_WIDTH = 182;
	private static final int BAR_HEIGHT = 5;
	/** Client ticks a hit flash lasts, and how long a raised bubble takes to grow to full size. */
	private static final int FLASH_TICKS = 6;
	private static final int GROW_TICKS = 4;

	private static final int COLOR_TRACK = 0xFF0E2233;
	private static final int COLOR_TOP = 0xFFA8E6FF;
	private static final int COLOR_BOTTOM = 0xFF3D8BFF;
	private static final int COLOR_NOTCH = 0x70000000;
	private static final int COLOR_NUMBER = 0xFF8FD8FF;
	private static final int EDGE_RGB = 0x3D9BFF;

	private static final class Track {
		float last;
		int flash;
		int age;
	}

	private static final Map<Integer, Track> TRACKS = new HashMap<>();

	// ---- Timers ----------------------------------------------------------------

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			TRACKS.clear();
			return;
		}
		Set<Integer> shielded = new HashSet<>();
		for (AbstractClientPlayer p : level.players()) {
			float now = ShieldAbility.durability(p);
			if (now <= 0f) continue;
			shielded.add(p.getId());
			Track t = TRACKS.get(p.getId());
			if (t == null) {
				t = new Track();
				t.last = now;
				TRACKS.put(p.getId(), t);
			} else {
				t.age++;
				if (t.flash > 0) t.flash--;
				if (now < t.last - 1.0E-3f) t.flash = FLASH_TICKS;
				t.last = now;
			}
		}
		TRACKS.keySet().retainAll(shielded);

		// The server stops item use when the shield goes up; match it so nothing keeps animating here.
		LocalPlayer player = mc.player;
		if (player != null && player.isUsingItem() && ShieldAbility.isShielded(player)) player.stopUsingItem();
	}

	/** 0..1: how bright this player's bubble flashes from the last absorbed hit. */
	public static float flash(Player player, float partialTick) {
		Track t = TRACKS.get(player.getId());
		if (t == null || t.flash <= 0) return 0f;
		return Mth.clamp((t.flash - partialTick) / FLASH_TICKS, 0f, 1f);
	}

	/** 0..1: how far a just-raised bubble has grown. */
	public static float grow(Player player, float partialTick) {
		Track t = TRACKS.get(player.getId());
		return t == null ? 0f : Mth.clamp((t.age + partialTick) / GROW_TICKS, 0f, 1f);
	}

	public static void reset() {
		TRACKS.clear();
	}

	// ---- HUD -------------------------------------------------------------------

	/** The local player's durability as the HUD should show it (0 = draw vanilla). */
	private static float shownDurability() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null || !p.isAlive() || p.isSpectator() ? 0f : ShieldAbility.durability(p);
	}

	/** INFO_BAR: the shield bar replaces whichever bar vanilla would show (XP, jump, locator). */
	public static HudElement wrapInfoBar(HudElement vanilla) {
		return (g, delta) -> {
			if (!renderShieldBar(g, delta)) vanilla.extractRenderState(g, delta);
		};
	}

	/**
	 * EXPERIENCE_LEVEL: hidden while the shield is up (the durability number takes its place).
	 * Vanilla only calls this at level 1+, so the number itself is drawn with the bar.
	 */
	public static HudElement wrapExperienceLevel(HudElement vanilla) {
		return (g, delta) -> {
			if (shownDurability() <= 0f) vanilla.extractRenderState(g, delta);
		};
	}

	private static boolean renderShieldBar(GuiGraphicsExtractor g, DeltaTracker delta) {
		float left = shownDurability();
		if (left <= 0f) return false;
		Minecraft mc = Minecraft.getInstance();
		float partial = delta.getGameTimeDeltaPartialTick(true);
		int x = (g.guiWidth() - BAR_WIDTH) / 2;
		int y = g.guiHeight() - 24 - BAR_HEIGHT;
		float frac = PowerConfig.SHIELD_DURABILITY > 0f ? Mth.clamp(left / PowerConfig.SHIELD_DURABILITY, 0f, 1f) : 0f;
		float flash = flash(mc.player, partial);
		// Under a quarter left the bar pulses, so a nearly broken shield is hard to miss.
		float pulse = frac < 0.25f ? 0.5f + 0.5f * Mth.sin((mc.player.tickCount + partial) * 0.6f) : 0f;

		g.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFF000000);
		g.fill(x + 1, y + 1, x + BAR_WIDTH - 1, y + BAR_HEIGHT - 1, COLOR_TRACK);
		int inner = BAR_WIDTH - 2;
		int filled = Math.round(inner * frac);
		if (filled > 0) {
			g.fillGradient(x + 1, y + 1, x + 1 + filled, y + BAR_HEIGHT - 1,
					mix(COLOR_TOP, 0xFFFFFFFF, Math.max(flash, pulse * 0.4f)),
					mix(COLOR_BOTTOM, 0xFFFFFFFF, flash * 0.6f));
		}
		// A notch every 10%, like the energy bar.
		for (int k = 1; k < 10; k++) {
			int nx = x + 1 + inner * k / 10;
			g.fill(nx, y + 1, nx + 1, y + BAR_HEIGHT - 1, COLOR_NOTCH);
		}
		drawNumber(g, mc.font, Integer.toString(Mth.ceil(left)), mix(COLOR_NUMBER, 0xFFFFFFFF, flash));
		return true;
	}

	/** The durability number, outlined exactly like vanilla's XP level. */
	private static void drawNumber(GuiGraphicsExtractor g, Font font, String text, int color) {
		int x = (g.guiWidth() - font.width(text)) / 2;
		int y = g.guiHeight() - 24 - font.lineHeight - 2;
		g.text(font, text, x + 1, y, 0xFF000000, false);
		g.text(font, text, x - 1, y, 0xFF000000, false);
		g.text(font, text, x, y + 1, 0xFF000000, false);
		g.text(font, text, x, y - 1, 0xFF000000, false);
		g.text(font, text, x, y, color, false);
	}

	/** First person only (in third person you see the bubble itself): a soft glow on all four edges. */
	public static void renderEdgeGlow(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		float left = shownDurability();
		if (left <= 0f || !mc.options.getCameraType().isFirstPerson()) return;
		float frac = PowerConfig.SHIELD_DURABILITY > 0f ? Mth.clamp(left / PowerConfig.SHIELD_DURABILITY, 0f, 1f) : 0f;
		float flash = flash(mc.player, delta.getGameTimeDeltaPartialTick(true));
		int alpha = Math.round(255 * Mth.clamp(0.14f + 0.12f * frac + 0.35f * flash, 0f, 1f));
		int edge = (alpha << 24) | EDGE_RGB;
		int clear = EDGE_RGB; // same colour, zero alpha, so the fade doesn't go grey
		int w = g.guiWidth();
		int h = g.guiHeight();
		int e = Math.max(10, h / 10);

		g.fillGradient(0, 0, w, e, edge, clear);
		g.fillGradient(0, h - e, w, h, clear, edge);
		// fillGradient only fades top-to-bottom: rotate a quarter turn for the sides.
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(e, 0);
		pose.rotate(Mth.PI / 2f);
		g.fillGradient(0, 0, h, e, clear, edge);
		pose.popMatrix();
		pose.pushMatrix();
		pose.translate(w - e, h);
		pose.rotate(-Mth.PI / 2f);
		g.fillGradient(0, 0, h, e, clear, edge);
		pose.popMatrix();
	}

	/** {@code amount} of {@code to} over {@code from}, per channel (alpha included). */
	private static int mix(int from, int to, float amount) {
		float a = Mth.clamp(amount, 0f, 1f);
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int c0 = (from >>> shift) & 0xFF;
			int c1 = (to >>> shift) & 0xFF;
			out |= Math.round(c0 + (c1 - c0) * a) << shift;
		}
		return out;
	}
}
