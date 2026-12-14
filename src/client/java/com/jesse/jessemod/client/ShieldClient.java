package com.jesse.jessemod.client;

import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.client.HudLayout.Box;
import com.jesse.jessemod.client.HudLayout.Part;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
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
		if (player != null && player.isUsingItem() && ShieldAbility.restricts(player)) player.stopUsingItem();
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

	private record Meter(Box bar, Box number, String text) {}

	/** Resolve each layer from the current layout, independent of HUD extraction order. */
	private static Meter meter(GuiGraphicsExtractor g, HudLayout layout, int durability) {
		int w = g.guiWidth(), h = g.guiHeight();
		Font font = Minecraft.getInstance().font;
		String text = Integer.toString(durability);
		Box bar = layout.place(Part.SHIELD, w, h, w / 2, h - 24 - BAR_HEIGHT * layout.scale(Part.SHIELD) / 2, BAR_WIDTH, BAR_HEIGHT);
		Box number = layout.place(Part.DURABILITY, w, h, bar.x(), bar.top() - 2 * layout.scale(Part.DURABILITY),
				font.width(text) + 2, font.lineHeight + 2);
		return new Meter(bar, number, text);
	}

	private static Meter visibleMeter(GuiGraphicsExtractor g) {
		if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen editor) {
			return meter(g, editor.previewLayout(), 34);
		}
		float left = shownDurability();
		return left > 0 ? meter(g, HudLayout.active(), Mth.ceil(left)) : null;
	}

	private static boolean overlaps(Box box, int x, int y, int width, int height) {
		return box.left() < x + width && box.left() + box.width() > x && box.top() < y + height && box.bottom() > y;
	}

	/** Keep XP, jump or locator information when the shield no longer occupies its slot. */
	public static HudElement wrapInfoBar(HudElement vanilla) {
		return (g, delta) -> {
			Meter meter = visibleMeter(g);
			if (meter == null || !overlaps(meter.bar, (g.guiWidth() - BAR_WIDTH) / 2,
					g.guiHeight() - 24 - BAR_HEIGHT, BAR_WIDTH, BAR_HEIGHT)) {
				vanilla.extractRenderState(g, delta);
			}
			if (meter != null && !(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen)) {
				renderShieldBar(g, delta, meter);
			}
		};
	}

	/** The number can move independently from the bar. Match vanilla's outlined text bounds. */
	public static HudElement wrapExperienceLevel(HudElement vanilla) {
		return (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			Meter meter = visibleMeter(g);
			if (meter != null && mc.player != null) {
				int width = mc.font.width(Component.translatable("gui.experience.level", mc.player.experienceLevel));
				if (overlaps(meter.number, (g.guiWidth() - width) / 2 - 1, g.guiHeight() - 24 - mc.font.lineHeight - 3,
						width + 2, mc.font.lineHeight + 2)) return;
			}
			vanilla.extractRenderState(g, delta);
		};
	}

	private static void renderShieldBar(GuiGraphicsExtractor g, DeltaTracker delta, Meter meter) {
		Minecraft mc = Minecraft.getInstance();
		float partial = delta.getGameTimeDeltaPartialTick(true);
		float frac = ShieldAbility.fraction(mc.player);
		float flash = flash(mc.player, partial);
		// Under a quarter left the bar pulses, so a nearly broken shield is hard to miss.
		float pulse = frac < 0.25f ? 0.5f + 0.5f * Mth.sin((mc.player.tickCount + partial) * 0.6f) : 0f;
		drawShield(g, meter, frac, flash, pulse);
	}

	static void previewShield(GuiGraphicsExtractor g, HudLayout layout) {
		drawShield(g, meter(g, layout, 34), 0.75f, 0, 0);
	}

	private static void drawShield(GuiGraphicsExtractor g, Meter meter, float frac, float flash, float pulse) {
		meter.bar.push(g);
		g.pose().translate(-BAR_WIDTH / 2f, -BAR_HEIGHT / 2f);
		g.fill(0, 0, BAR_WIDTH, BAR_HEIGHT, 0xFF000000);
		g.fill(1, 1, BAR_WIDTH - 1, BAR_HEIGHT - 1, COLOR_TRACK);
		int inner = BAR_WIDTH - 2;
		int filled = Math.round(inner * frac);
		if (filled > 0) {
			g.fillGradient(1, 1, 1 + filled, BAR_HEIGHT - 1,
					mix(COLOR_TOP, 0xFFFFFFFF, Math.max(flash, pulse * 0.4f)),
					mix(COLOR_BOTTOM, 0xFFFFFFFF, flash * 0.6f));
		}
		// A notch every 10%, like the energy bar.
		for (int k = 1; k < 10; k++) {
			int nx = 1 + inner * k / 10;
			g.fill(nx, 1, nx + 1, BAR_HEIGHT - 1, COLOR_NOTCH);
		}
		g.pose().popMatrix();
		meter.number.push(g);
		drawNumber(g, Minecraft.getInstance().font, meter.text, mix(COLOR_NUMBER, 0xFFFFFFFF, flash));
		g.pose().popMatrix();
	}

	/** The durability number, outlined exactly like vanilla's XP level. */
	private static void drawNumber(GuiGraphicsExtractor g, Font font, String text, int color) {
		int x = -font.width(text) / 2;
		int y = -font.lineHeight / 2;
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
		if (left <= 0f || mc.gui.screen() instanceof HudEditorScreen || !mc.options.getCameraType().isFirstPerson()) return;
		float frac = ShieldAbility.fraction(mc.player);
		float flash = flash(mc.player, delta.getGameTimeDeltaPartialTick(true));
		int alpha = Math.round(255 * Mth.clamp(0.14f + 0.12f * frac + 0.35f * flash, 0f, 1f));
		drawGlow(g, HudLayout.active(), alpha);
	}

	static void drawGlow(GuiGraphicsExtractor g, HudLayout layout, int alpha) {
		int edge = (alpha << 24) | EDGE_RGB;
		int clear = EDGE_RGB; // same colour, zero alpha, so the fade doesn't go grey
		int w = g.guiWidth();
		int h = g.guiHeight();
		int e = Math.max(10, h / 10);
		Box glow = layout.place(Part.GLOW, w, h, w / 2f, h / 2f, w, h);
		glow.push(g);
		g.pose().translate(-w / 2f, -h / 2f);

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
