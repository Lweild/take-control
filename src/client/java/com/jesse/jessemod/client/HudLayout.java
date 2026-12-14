package com.jesse.jessemod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.jesse.jessemod.JesseMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Locale;

/** Local display preferences. Never included in the server's gameplay config. */
public final class HudLayout {
	public enum Part {
		ENERGY, LEVITATION, AMMO, CHARGE, OVERHEAT, PARRY, LAUNCH, INVENTORY, SEIZE, WHEEL, SHIELD, DURABILITY, GLOW;

		Component label() {
			return Component.translatable("screen.jessemod.hud." + name().toLowerCase(Locale.ROOT));
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("jessemod-hud.json");
	private static HudLayout active = new HudLayout();

	/**
	 * Null coordinates keep automatic placement. Keep the original fractional x/y format, plus
	 * the GUI and widget sizes when moved so a wide or rescaled widget can stay flush to an edge.
	 * Older layouts without a reference size retain their fractional positions until moved.
	 */
	public record Placement(Float x, Float y, int percent, int referenceWidth, int referenceHeight,
							float boxWidth, float boxHeight) {
		public Placement(Float x, Float y, int percent) {
			this(x, y, percent, 0, 0);
		}

		public Placement(Float x, Float y, int percent, int referenceWidth, int referenceHeight) {
			this(x, y, percent, referenceWidth, referenceHeight, 0, 0);
		}

		public Placement {
			if (x == null || y == null || !Float.isFinite(x) || !Float.isFinite(y)) {
				x = y = null;
				referenceWidth = referenceHeight = 0;
				boxWidth = boxHeight = 0;
			} else {
				x = Math.clamp(x, 0f, 1f);
				y = Math.clamp(y, 0f, 1f);
				if (!Float.isFinite(boxWidth) || boxWidth < 0 || boxWidth > referenceWidth) boxWidth = 0;
				if (!Float.isFinite(boxHeight) || boxHeight < 0 || boxHeight > referenceHeight) boxHeight = 0;
			}
			percent = percent == 0 ? 100 : Math.clamp(percent, 50, 200);
		}

		Placement withScale(int scale) {
			return new Placement(x, y, scale, referenceWidth, referenceHeight, boxWidth, boxHeight);
		}

		boolean automatic() {
			return x == null;
		}

		/** Preserve the outer margin near an edge. Interior positions scale with the viewport. */
		private static float resolve(Float fraction, int reference, float oldExtent, int size, float extent, float automatic) {
			if (fraction == null) return automatic;
			if (reference <= 0) return fraction * size;
			float centreDistance = Math.abs(fraction - 0.5f) * reference;
			float margin = Math.max(0, (reference - oldExtent) / 2 - centreDistance);
			if (centreDistance <= margin) return fraction * size;
			float inset = margin + extent / 2;
			return fraction < 0.5f ? inset : size - inset;
		}
	}

	private static final Placement DEFAULT = new Placement(null, null, 100);
	private final EnumMap<Part, Placement> settings = new EnumMap<>(Part.class);
	// Editor hit testing uses the exact same transformed bounds as rendering.
	final EnumMap<Part, Box> bounds = new EnumMap<>(Part.class);

	public static HudLayout active() {
		return active;
	}

	public HudLayout copy() {
		HudLayout copy = new HudLayout();
		copy.settings.putAll(settings);
		return copy;
	}

	public Placement get(Part part) {
		return settings.getOrDefault(part, DEFAULT);
	}

	public void set(Part part, Placement value) {
		// The first-person glow already spans the entire viewport at 100%.
		if (part == Part.GLOW && value.percent > 100) value = value.withScale(100);
		if (DEFAULT.equals(value)) settings.remove(part);
		else settings.put(part, value);
	}

	void reset(Part part) {
		settings.remove(part);
	}

	public static void load() {
		active = new HudLayout();
		if (!Files.exists(FILE)) return;
		try {
			JsonObject saved = GSON.fromJson(Files.readString(FILE), JsonObject.class);
			if (saved == null) return;
			// Read known names independently. Unknown or malformed entries cannot reset other widgets.
			for (Part part : Part.values()) {
				if (!saved.has(part.name())) continue;
				try {
					Placement placement = GSON.fromJson(saved.get(part.name()), Placement.class);
					if (placement != null) active.set(part, placement);
				} catch (JsonParseException e) {
					JesseMod.LOGGER.warn("Ignoring invalid HUD placement for {}", part, e);
				}
			}
		} catch (IOException | JsonParseException e) {
			JesseMod.LOGGER.warn("Couldn't read HUD layout {}, using defaults", FILE, e);
		}
	}

	/** Commit only on Save. Esc and screen replacement discard the editor's draft. */
	public boolean save() {
		try {
			Files.createDirectories(FILE.getParent());
			Path temp = Files.createTempFile(FILE.getParent(), "jessemod-hud-", ".tmp");
			try {
				Files.writeString(temp, GSON.toJson(settings));
				try {
					Files.move(temp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING);
				}
			} finally {
				Files.deleteIfExists(temp);
			}
			active = copy();
			return true;
		} catch (IOException e) {
			JesseMod.LOGGER.warn("Couldn't save HUD layout {}", FILE, e);
			return false;
		}
	}

	/** Actual centre and dimensions in scaled GUI pixels. */
	public record Box(float x, float y, float width, float height, float scale) {
		float left() { return x - width / 2; }
		float top() { return y - height / 2; }
		float bottom() { return y + height / 2; }

		boolean contains(double mx, double my) {
			return Math.abs(mx - x) <= width / 2 + 2 && Math.abs(my - y) <= height / 2 + 2;
		}

		void push(GuiGraphicsExtractor g) {
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().scale(scale);
		}

		/** Snap the final translation too, since subtracting a scaled half-height can reintroduce fractions. */
		void pushText(GuiGraphicsExtractor g) {
			g.pose().pushMatrix();
			g.pose().translate(Math.round(x), Math.round(top()));
			g.pose().scale(scale);
		}
	}

	float scale(Part part) {
		return get(part).percent / 100f;
	}

	static int energyWidth(int w) {
		return w - 2 * (w / 4) + 2; // including the 1 px border
	}

	/** Fit to a resized viewport without overwriting the preferred size or location. */
	public Box place(Part part, int w, int h, float defaultX, float defaultY, float width, float height) {
		return place(part, w, h, defaultX, defaultY, width, height, scale(part));
	}

	/** An automatic prompt may need less than its requested scale to fit between the other bars. */
	Box prompt(Part part, int w, int h, float top, float width, float height, float fit) {
		float scale = scale(part) * (get(part).automatic() ? fit : 1);
		return place(part, w, h, w / 2, top + height * scale / 2, width, height, scale);
	}

	private Box place(Part part, int w, int h, float defaultX, float defaultY, float width, float height, float requestedScale) {
		Placement setting = get(part);
		float scale = Math.min(requestedScale, Math.min(w / width, h / height));
		float bw = Math.min(w, width * scale);
		float bh = Math.min(h, height * scale);
		float oldWidth = setting.boxWidth, oldHeight = setting.boxHeight;
		// Earlier saves have a reference viewport but no widget dimensions.
		if (oldWidth == 0 && setting.referenceWidth > 0) {
			oldWidth = switch (part) {
				case ENERGY -> Math.min(setting.referenceWidth, energyWidth(setting.referenceWidth) * scale(part));
				case GLOW -> setting.referenceWidth * scale(part);
				default -> Math.min(setting.referenceWidth, width * scale(part));
			};
		}
		if (oldHeight == 0) oldHeight = part == Part.GLOW ? setting.referenceHeight * scale(part) : bh;
		float x = Placement.resolve(setting.x, setting.referenceWidth, oldWidth, w, bw, defaultX);
		float y = Placement.resolve(setting.y, setting.referenceHeight, oldHeight, h, bh, defaultY);
		if (part == Part.OVERHEAT || part == Part.LAUNCH || part == Part.INVENTORY || part == Part.SEIZE) {
			x = Math.round(x);
			y = Math.round(y - bh / 2) + bh / 2;
		}
		Box box = new Box(Math.clamp(x, bw / 2, w - bw / 2), Math.clamp(y, bh / 2, h - bh / 2), bw, bh, scale);
		bounds.put(part, box);
		return box;
	}
}
