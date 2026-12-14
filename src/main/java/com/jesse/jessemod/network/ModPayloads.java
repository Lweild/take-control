package com.jesse.jessemod.network;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.power.WeaponForm;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Every packet the mod sends. Client -> server packets only carry *intent*
 * (which key was pressed, what the client was aiming at); the server re-checks
 * range, energy, ammo and line-of-sight before doing anything.
 */
public final class ModPayloads {
	private ModPayloads() {}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String name) {
		return new CustomPacketPayload.Type<>(JesseMod.id(name));
	}

	/** Cycle the held Service Weapon to its next (or previous) form. */
	public record SwitchForm(boolean backwards) implements CustomPacketPayload {
		public static final Type<SwitchForm> TYPE = payloadType("switch_form");
		public static final StreamCodec<RegistryFriendlyByteBuf, SwitchForm> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, SwitchForm::backwards, SwitchForm::new);

		@Override
		public Type<SwitchForm> type() {
			return TYPE;
		}
	}

	/** Form wheel: switch the held Service Weapon straight to this form (WeaponForm ordinal). */
	public record SelectForm(int form) implements CustomPacketPayload {
		public static final Type<SelectForm> TYPE = payloadType("select_form");
		public static final StreamCodec<RegistryFriendlyByteBuf, SelectForm> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, SelectForm::form, SelectForm::new);

		@Override
		public Type<SelectForm> type() {
			return TYPE;
		}
	}

	/**
	 * Pick up one more Launch object: the weakened mob {@code mobId} if >= 0,
	 * otherwise the block at {@code pos}. (Launch key when empty-handed, right-click after.)
	 */
	public record LaunchGrab(BlockPos pos, int entityId) implements CustomPacketPayload {
		public static final Type<LaunchGrab> TYPE = payloadType("launch_grab");
		public static final StreamCodec<RegistryFriendlyByteBuf, LaunchGrab> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, LaunchGrab::pos,
				ByteBufCodecs.VAR_INT, LaunchGrab::entityId,
				LaunchGrab::new);

		@Override
		public Type<LaunchGrab> type() {
			return TYPE;
		}
	}

	/**
	 * Launch key while holding: throw everything at once. Objects are dealt out to
	 * {@code targetIds} in order (one target gets everything; three targets get one each).
	 * Empty = straight ahead.
	 */
	public record LaunchThrow(List<Integer> targetIds) implements CustomPacketPayload {
		public static final Type<LaunchThrow> TYPE = payloadType("launch_throw");
		public static final StreamCodec<RegistryFriendlyByteBuf, LaunchThrow> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(8)), LaunchThrow::targetIds,
				LaunchThrow::new);

		@Override
		public Type<LaunchThrow> type() {
			return TYPE;
		}
	}

	/** Seize key: try to take control of the given (weakened) mob. */
	public record Seize(int entityId) implements CustomPacketPayload {
		public static final Type<Seize> TYPE = payloadType("seize");
		public static final StreamCodec<RegistryFriendlyByteBuf, Seize> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, Seize::entityId, Seize::new);

		@Override
		public Type<Seize> type() {
			return TYPE;
		}
	}

	/** Evade key: dash along this horizontal world-space direction, or parry if Sneak was held. */
	public record Evade(float dirX, float dirZ, boolean parry) implements CustomPacketPayload {
		public static final Type<Evade> TYPE = payloadType("evade");
		public static final StreamCodec<RegistryFriendlyByteBuf, Evade> CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, Evade::dirX,
				ByteBufCodecs.FLOAT, Evade::dirZ,
				ByteBufCodecs.BOOL, Evade::parry,
				Evade::new);

		@Override
		public Type<Evade> type() {
			return TYPE;
		}
	}

	/** The client's levitation state machine changed phase (see {@code LevitationPhase}). */
	public record Levitate(int phase) implements CustomPacketPayload {
		public static final Type<Levitate> TYPE = payloadType("levitate");
		public static final StreamCodec<RegistryFriendlyByteBuf, Levitate> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, Levitate::phase, Levitate::new);

		@Override
		public Type<Levitate> type() {
			return TYPE;
		}
	}

	/** Left mouse button pressed / released while holding the Service Weapon. */
	public record Trigger(boolean down) implements CustomPacketPayload {
		public static final Type<Trigger> TYPE = payloadType("trigger");
		public static final StreamCodec<RegistryFriendlyByteBuf, Trigger> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, Trigger::down, Trigger::new);

		@Override
		public Type<Trigger> type() {
			return TYPE;
		}
	}

	/** Sneak + Launch: take a block from the offhand / hotbar. */
	public record LaunchFromInventory() implements CustomPacketPayload {
		public static final Type<LaunchFromInventory> TYPE = payloadType("launch_from_inventory");
		public static final StreamCodec<RegistryFriendlyByteBuf, LaunchFromInventory> CODEC = StreamCodec.unit(new LaunchFromInventory());

		@Override
		public Type<LaunchFromInventory> type() {
			return TYPE;
		}
	}

	/** Evade key released: the dash stops growing (a dash keeps going while the key is held). */
	public record EvadeRelease() implements CustomPacketPayload {
		public static final Type<EvadeRelease> TYPE = payloadType("evade_release");
		public static final StreamCodec<RegistryFriendlyByteBuf, EvadeRelease> CODEC = StreamCodec.unit(new EvadeRelease());

		@Override
		public Type<EvadeRelease> type() {
			return TYPE;
		}
	}

	/** Recall key: bring the soulbound weapon back if it isn't in the inventory. */
	public record Recall() implements CustomPacketPayload {
		public static final Type<Recall> TYPE = payloadType("recall");
		public static final StreamCodec<RegistryFriendlyByteBuf, Recall> CODEC = StreamCodec.unit(new Recall());

		@Override
		public Type<Recall> type() {
			return TYPE;
		}
	}

	/** Shield key: raise the shield (with Sneak held, the light one: 20% durability, no restrictions), or lower it if it's up. */
	public record Shield(boolean light) implements CustomPacketPayload {
		public static final Type<Shield> TYPE = payloadType("shield");
		public static final StreamCodec<RegistryFriendlyByteBuf, Shield> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, Shield::light, Shield::new);

		@Override
		public Type<Shield> type() {
			return TYPE;
		}
	}

	/** Cancel Launch key: send the held block back to where it came from. */
	public record CancelLaunch() implements CustomPacketPayload {
		public static final Type<CancelLaunch> TYPE = payloadType("cancel_launch");
		public static final StreamCodec<RegistryFriendlyByteBuf, CancelLaunch> CODEC = StreamCodec.unit(new CancelLaunch());

		@Override
		public Type<CancelLaunch> type() {
			return TYPE;
		}
	}

	/** Skill tree screen: spend one ability point (or, with {@code mastery}, one mastery point) on this node (SkillNode ordinal). */
	public record SpendSkillPoint(int node, boolean mastery) implements CustomPacketPayload {
		public static final Type<SpendSkillPoint> TYPE = payloadType("spend_skill_point");
		public static final StreamCodec<RegistryFriendlyByteBuf, SpendSkillPoint> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, SpendSkillPoint::node,
				ByteBufCodecs.BOOL, SpendSkillPoint::mastery,
				SpendSkillPoint::new);

		@Override
		public Type<SpendSkillPoint> type() {
			return TYPE;
		}
	}

	/** Skill tree screen, right-click: take one mastery point back out of this node (SkillNode ordinal). */
	public record RefundMasteryPoint(int node) implements CustomPacketPayload {
		public static final Type<RefundMasteryPoint> TYPE = payloadType("refund_mastery_point");
		public static final StreamCodec<RegistryFriendlyByteBuf, RefundMasteryPoint> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, RefundMasteryPoint::node, RefundMasteryPoint::new);

		@Override
		public Type<RefundMasteryPoint> type() {
			return TYPE;
		}
	}

	/** Shift-click requests a fill or refund. Only the server decides how many points to move. */
	public record BulkMastery(int node, boolean refund) implements CustomPacketPayload {
		public static final Type<BulkMastery> TYPE = payloadType("bulk_mastery");
		public static final StreamCodec<RegistryFriendlyByteBuf, BulkMastery> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, BulkMastery::node,
				ByteBufCodecs.BOOL, BulkMastery::refund,
				BulkMastery::new);

		@Override
		public Type<BulkMastery> type() {
			return TYPE;
		}
	}

	/** Skill tree screen's Buy button: trade XP for one ability point (or, with {@code mastery}, one mastery point). */
	public record BuySkillPoint(boolean mastery) implements CustomPacketPayload {
		public static final Type<BuySkillPoint> TYPE = payloadType("buy_skill_point");
		public static final StreamCodec<RegistryFriendlyByteBuf, BuySkillPoint> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, BuySkillPoint::mastery, BuySkillPoint::new);

		@Override
		public Type<BuySkillPoint> type() {
			return TYPE;
		}
	}

	/** Skill tree screen's Reset button: every spent point back. */
	public record ResetSkills() implements CustomPacketPayload {
		public static final Type<ResetSkills> TYPE = payloadType("reset_skills");
		public static final StreamCodec<RegistryFriendlyByteBuf, ResetSkills> CODEC = StreamCodec.unit(new ResetSkills());

		@Override
		public Type<ResetSkills> type() {
			return TYPE;
		}
	}

	/** Server -> client on join: the server's tunable values (JesseModConfig JSON), so HUD and prediction match. */
	public record ConfigSync(String json) implements CustomPacketPayload {
		public static final Type<ConfigSync> TYPE = payloadType("config_sync");
		public static final StreamCodec<RegistryFriendlyByteBuf, ConfigSync> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(65536), ConfigSync::json, ConfigSync::new);

		@Override
		public Type<ConfigSync> type() {
			return TYPE;
		}
	}

	/**
	 * Server -> client: a hitscan shot, for the client to draw (one per shot instead of a particle
	 * packet per trail point). {@code ends} has one entry per pellet; see {@code WeaponFiring.shotLook}.
	 */
	public record Shot(WeaponForm form, Vec3 muzzle, List<Vec3> ends) implements CustomPacketPayload {
		public static final Type<Shot> TYPE = payloadType("shot");
		public static final StreamCodec<RegistryFriendlyByteBuf, Shot> CODEC = StreamCodec.composite(
				WeaponForm.STREAM_CODEC, Shot::form,
				Vec3.STREAM_CODEC, Shot::muzzle,
				Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(64)), Shot::ends,
				Shot::new);

		@Override
		public Type<Shot> type() {
			return TYPE;
		}
	}

	/** Owner only, on parry start, first block, early cancellation or transfer to a new level. */
	public record ParryWindow(int remaining, boolean landed) implements CustomPacketPayload {
		public static final Type<ParryWindow> TYPE = payloadType("parry_window");
		public static final StreamCodec<RegistryFriendlyByteBuf, ParryWindow> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, ParryWindow::remaining,
				ByteBufCodecs.BOOL, ParryWindow::landed,
				ParryWindow::new);

		@Override
		public Type<ParryWindow> type() {
			return TYPE;
		}
	}

	/** Server -> client: the numbers the HUD needs. */
	public record PowerSync(float ammo, float energy, boolean overheated, int heldCount)
			implements CustomPacketPayload {
		public static final Type<PowerSync> TYPE = payloadType("power_sync");
		public static final StreamCodec<RegistryFriendlyByteBuf, PowerSync> CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, PowerSync::ammo,
				ByteBufCodecs.FLOAT, PowerSync::energy,
				ByteBufCodecs.BOOL, PowerSync::overheated,
				ByteBufCodecs.VAR_INT, PowerSync::heldCount,
				PowerSync::new);

		@Override
		public Type<PowerSync> type() {
			return TYPE;
		}
	}
}
