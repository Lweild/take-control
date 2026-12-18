# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

**Take Control**: a Control-inspired combat mod (Fabric; the mod id, packages and asset namespace stay `jessemod` so saves keep working) for **Minecraft 26.2**: a
shape-shifting Service Weapon (Grip / Shatter / Spin / Pierce / Charge) on regenerating ammo,
and Launch / Seize / Evade / Levitate / Shield on regenerating energy, unlocked and upgraded
through a skill tree. Player-facing controls and numbers
live in `README.md`; keep them in sync with behaviour changes.

## Commands

Gradle needs **JDK 25** (the system `java` is 24). Prefix every Gradle call:

```bash
export JAVA_HOME="$HOME/.jdks/temurin-25.0.5.1"
./gradlew build               # jar -> build/libs/take-control-1.0.0.jar, then auto-runs deployMod
./gradlew deployMod           # copy the jar into the Modrinth profile only
./gradlew runClient           # dev client
./gradlew runClientGameTest   # automated in-game test (opens a real game window, ~1-2 min)
./gradlew runClientGameTest -Ptests=launch,shield   # only those tests (see Tests below)
```

- **Deploy:** `build` is finalized by `deployMod`, which copies the jar (`take-control-<version>.jar`, from `rootProject.name`) to `deploy_mods_dir` in
  `gradle.properties` (the user's Modrinth "Fabulously Optimized (1)" profile, also MC 26.2 /
  Fabric API 0.161). If Minecraft from that profile is running, the jar may be locked and the copy fails.
- **Tests:** there are no unit tests. `src/gametest/java/.../JesseModClientGameTest.java` is a single
  Fabric *client gametest* (configured by `fabricApi.configureTests` in `build.gradle`, mod id
  `jessemod-gametest`). It drives the real game through keybinds/mouse (`TestInput`) and asserts on
  server state. Run only the relevant tests with `-Ptests=` (comma-separated, any order; the full run is
  ~2 min, one test ~40 s): `./gradlew runClientGameTest -Ptests=launch,shield`. Names: `locks`, `skilltree`,
  `buypoints`, `mastery`, `masterykills`, `masteryranks`, `firing`, `formwheel`, `formdamage`, `chargecontact`, `headshots`, `weaponmastery`, `launch`, `launchmastery`,
  `tridentcatch`, `tntcatch`, `seize`, `evade`, `evadestep`, `shield`, `stasisfield`, `levitate`, `levitatewater`,
  `slam`, `hoverhit`, `slaminvuln`, `slammastery`, `soulbound`, `hud`, `hudeditor`, `parrytransfer`.
  Groups are `skills`, `weapon` and `abilities`. Each test starts from
  `resetBetweenTests` (cleared arena, full bars, Grip, facing north) and the non-skill tests get `giveTestKit`
  first, so a test must not rely on what an earlier one left behind (a test that changes the tree, like
  `slammastery`, calls `giveTestKit` again at its end). New tests go in `tests()`. `chargecontact` follows every
  Charge round server-side through `END_SERVER_TICK` / `ENTITY_UNLOAD` hooks the test registers itself.
  On failure, the `[jessemod] gametest <name> FAILED:` line is printed before the world closes (closing after
  a failure was seen to hang); read it and `build/run/clientGameTest/crash-reports/`; screenshots
  land in `build/run/clientGameTest/screenshots/` (view them to check HUD/visuals).
- Run long Gradle commands with stdin redirected (`< /dev/null`) so nothing can hang waiting for input.
- **Cloud sessions** (Linux container): JDK 25 is at `/usr/lib/jvm/java-25-openjdk-amd64`, `./gradlew` may lack
  the exec bit (run `bash ./gradlew`), and `deploy_mods_dir` is a Windows path, so compile with
  `compileJava compileClientJava compileGametestJava --no-configuration-cache` instead of `build`.
  Don't run the gametest there unless asked (it needs a display).

## Working with the 26.2 API

26.2 is **unobfuscated**: code uses Mojang names directly (no Yarn, no remapping), and many names
differ from older versions or from memory. Verify signatures with `javap` against the jars in
`~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-{common,clientonly}-deobf/26.2/`
and the Fabric API jars under `~/.gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/`.
Gotchas already hit:

- `Identifier` (not ResourceLocation); entity type constants are in `EntityTypes`, not `EntityType`.
- HUD: `HudElementRegistry` + `GuiGraphicsExtractor` (`fill`, `text`, colours need full ARGB alpha).
  There is no `options.hideGui`; the current screen is `mc.gui.screen()`.
- Rendering is extract-then-submit (`EntityRenderer.extractRenderState` / `submit(..., SubmitNodeCollector, CameraRenderState)`).
  World highlights use vanilla **Gizmos**: `Gizmos.cuboid(...)` called from `END_CLIENT_TICK` lands in
  the per-tick gizmo collection and is drawn every frame.
- Entities never added to a level have no id; set one (`setId`) before handing them to vanilla renderers.
- Vanilla item cooldowns also block *using* the item, which is why weapon fire rate uses `PowerState.fireCooldown` instead.
- Entity renderers register via vanilla `EntityRenderers.register` (Fabric's `EntityRendererRegistry` is deprecated).

## Architecture

Source sets are split (`splitEnvironmentSourceSets`): `src/main` (common/server), `src/client`, `src/gametest`.

**Authority split (the key idea).** Minecraft's client owns local player movement, so:
- Clients send intent packets through `network/ModPayloads`, including Trigger, SwitchForm,
  LaunchGrab/LaunchThrow/CancelLaunch, Seize, Evade, Levitate phase and BulkMastery.
  The server re-validates eligibility and costs, including range, energy, ammo and line of sight,
  and handles damage, world changes and skill transactions.
- The server sends `PowerSync` (ammo, energy, overheated, held count) on change, `Shot` per hitscan shot
  and `ConfigSync` on join. Owner-only `ParryWindow` carries remaining ticks and whether a block landed.
  Send it on start, first block, cancellation and active transfers. The level-change hook handles
  cross-level respawns, including End exits. The client counts unpaused client ticks independently
  of the local player so chunk loading cannot stall the arc.
- **HUD layout.** The skill tree opens `HudEditorScreen`. It edits a draft of `HudLayout` and saves to
  `config/jessemod-hud.json` on this client only. Keep it out of `ConfigSync`. The preview shares the live
  renderers and placement rules. Null positions are automatic. Moved widgets use their saved GUI and
  box dimensions to preserve the outer margin near edges and scale proportionally in the interior.
  Old fractional positions remain readable. Measure the entire automatic prompt stack for clearance.
  Shield and durability suppress only the vanilla bar and level slots they still occupy.
- **Evade:** server sets player velocity each tick with `hurtMarked = true` (sends it to the client). A tap covers
  `PowerConfig.EVADE_TAP_DISTANCE`; while the key is held the server tops the dash up a step a tick (`EvadeAbility.extendDash`,
  out of `PowerState.dashExtra`) up to `SkillTree.evadeDistance`, until the client's `EvadeRelease` packet. Cost is flat. A dash tick blocked by a ledge less than
  `PowerConfig.EVADE_STEP_UP` above the feet gets an upward velocity component (`EvadeAbility.stepUp`, server collision; the client
  moves Y before X/Z, so it lands on top), mid-air too, where vanilla's 0.6 step doesn't apply. The server's position lags,
  so a sent step is repeated only until the server sees the client move (`PowerState.dashStepFrom` / `dashStepY`), never re-stepped
  before it sees the client up there.
  With Sneak held (the client sends the flag in the `Evade` packet) it is a parry instead: `PowerState.parryTicks` window,
  hits cancelled via Fabric `ServerLivingEntityEvents.ALLOW_DAMAGE` and dealt back to the attacker as thorns damage
  (thorns passes a parry, so two parrying players can't loop), projectiles bounced via vanilla's `Entity.deflection`
  hook (`EntityDeflectionMixin`) and made the parrier's (`ProjectileDeflectMixin`: vanilla resets the owner after deflecting). Half the cost up front, the other half once on the first block (`parryLanded`).
- **Shield:** durability lives only in the client-synced `ModAttachments.SHIELD` attachment (`ShieldAbility.Charge`:
  left + the max it was raised with; absent = down), so the server checks, every client's bubble and the owner's HUD
  read one value (`ShieldAbility.durability` / `fraction`, both sides).
  Hits are absorbed in `ALLOW_DAMAGE`, registered *after* Levitate's and the parry; cancelling skips vanilla's hurt cooldown, so
  `ShieldAbility.allowDamage` re-implements it (`invulnerableTime` / `lastHurt` via `LivingEntityAccessor`).
  Sneak + Shield raises a *light* shield (`Charge.light`, `LIGHT_FRACTION` of the durability, full cost, no refund on lowering;
  Sneak + Shield on a light shield refills it for the full cost: `ShieldAbility.refillLight`)
  that restricts nothing: restriction checks use `ShieldAbility.restricts`, damage soaking uses `isShielded`.
  A full shield is a defensive stance: `ShieldAbility.refuseIfShielded` (both sides; shows "Lower your shield first") gates
  item use (common mixins `ItemStackShieldMixin`; `BlockStateUseItemMixin` turns block+item into an empty-hand
  interaction so doors still open), Launch grab/throw, Seize, and melee (Fabric `AttackEntityCallback`). The weapon
  trigger checks `restricts` on both sides. Already-held Launch objects stay held; Cancel Launch still works.
  Client: `ShieldClient` swaps Fabric's `INFO_BAR` / `EXPERIENCE_LEVEL` HUD elements; `render/ShieldBubbleRenderer`
  gathers bubbles in `LevelRenderEvents.END_EXTRACTION` and submits custom geometry in `COLLECT_SUBMITS` with
  vanilla `RenderTypes.eyes` (emissive, translucent, no depth write; back faces culled, so quads are CCW from outside).
- **Levitate:** the phase machine (NONE→RISING→HOVER→DESCEND) runs client-side in `ClientLevitation`, which
  applies the physics; the server mirrors the phase only to cancel fall damage and the anti-fly kick
  (`ServerGamePacketListenerImplAccessor`). Gravity is zeroed through `LevitationHooks` + `LivingEntityGravityMixin`. It can start at a water/lava surface:
  both sides gate on the shared `LevitateAbility.isSubmerged` (liquid reaching more than 0.6 above the head), not `isInWater`;
  on the client, touching liquid ends every phase but RISING. A hit must not bob the hover: the knockback velocity
  packet lands before the move and `ClientLevitation` only runs at END_CLIENT_TICK, so `LivingEntityGravityMixin`
  (HEAD of `LivingEntity.travel`) sets Y speed to hold `LevitationHooks.localHoverY` for the first 2 moves of `hurtTime` (sideways stays;
  only 2, so a later Evade step-up still lifts: the server re-sends one the client didn't take).
  Ground Slam is a fifth phase, SLAM (key `C`, any active phase): the client plans the dive with `ClientLevitation.planSlam` (crosshair target; the dive simulated tick by tick with
  `Entity.collideBoundingBox`, which resolves Y before X/Z like the real move, then a whole-body drop) and replays that
  exact path; the same plan draws the landing ring gizmo while levitating, so the ring is the real landing. Air control is zeroed
  during the dive (`LevitationHooks.localPlayerSlamming` in `PlayerFlyingSpeedMixin`): a key nudge could catch a ledge's lip.
  Past `SkillTree.slamAimRange` (`SLAM_AIM_RANGE` + Defensive Mastery's mastery; the radius is `slamRadius`, ring and blast) the target is the ground under the aim line's end (one straight dive; if that line is blocked,
  the old fly-to-the-end-then-drop path), and the plan ends at the first liquid. The server checks unlock/shield/energy
  when the phase arrives (`GroundSlamAbility.start`) and resolves the blast on landing, from either the client's NONE
  packet or its own `onGround` check, whichever comes first (`GroundSlamAbility.finish`: no blast unless really landed, judged by `isStandingOnSomething`, a server collision check (the server's own tick fallback needs that *and* `onGround`, as the
  probe alone fires while the dive skims just over a ledge):
  the server's `onGround` flag was seen reading true mid-air on a long dive, which set the blast off short of the ring).
  The blast is a sphere (sideways from the feet, vertically to the nearest part of the body) and skips what
  `ServerExplosion.getSeenPercent` can't see; `PowerState.lastSlamAt` records where it went off for the gametest.
  Fall damage while levitating, or 10 ticks after, is cancelled in `ALLOW_DAMAGE` (`LevitateAbility.allowDamage`), since a
  fast dive's move packets can land before the once-a-tick fall-distance reset. An accepted slam also cancels *all*
  damage but `BYPASSES_INVULNERABILITY` there for the whole SLAM phase plus `PowerConfig.SLAM_INVULNERABLE_TICKS`
  after (`PowerState.slamEndTick`, set in `LevitateAbility.end`, which every way out of a dive goes through).
  The SLAM share is capped at `GroundSlamAbility.maxDiveTicks` (longest legit dive: reach + `SLAM_GROUND_SEARCH`, then a
  drop to the world's bottom, + `SLAM_LAG_TICKS`; `PowerState.slamDeadlineTick`); past it the server ends SLAM with no blast or
  grace, so a client can't stay immune by never landing. `LevitateAbility::allowDamage` is registered first in `ALLOW_DAMAGE`,
  so a parry or shield never pays for a hit it cancels.
- **Weapon:** left-click is a trigger (`ClientWeaponController` → `Trigger` packet → `item/WeaponFiring` on the server);
  right-click is aim (the item's `use`). `client/mixin/MinecraftAttackMixin` grabs attack clicks at the head of
  `handleKeybinds` (vanilla discards them while an item is in use) and blocks mining/melee; while Launch objects
  are held it also turns right-click into "add object".

**Soulbound weapon.** `soulbound/Soulbound` holds all of it. The stack carries a synced `jessemod:binding`
component (`Binding`: owner UUID, name, generation); the player carries `ModAttachments.WEAPON_BOND`
(`WeaponBond`: generation, last form, weapons kept through death; persistent, `copyOnDeath`, server only).
Unbound stacks bind in `ServiceWeaponItem.inventoryTick`, and every binding bumps the generation, so only the
newest stack is real: older ones dissolve in the owner's inventory tick or, as item entities, in
`Soulbound.tick` while the owner is online. That's what makes Recall (`B`, `Recall` payload) dupe-proof.
Death: `PlayerDropEquipmentMixin` (HEAD of `Player.dropEquipment`) moves the current weapon into the bond
unless `KEEP_INVENTORY`; `Soulbound.tick` gives it back once the player is alive (done from
`AFTER_RESPAWN` it never came back, as the gametest showed). Dropped: `ENTITY_LOAD` makes the item entity
unlimited-lifetime, invulnerable (item entities only take damage through `isInvulnerableToBase`) and
owner-only pickup (`setTarget`); `Soulbound.tick` catches it 8 blocks under the world before vanilla's void
removal. Non-owners: `Soulbound.refuseIfNotOwner` in `WeaponFiring.onTrigger`, form switching, and
`ClientWeaponController`.

**Shot particles:** hitscan forms pick their trail/impact in `WeaponFiring.shotLook` (one look per form). The server
sends one `Shot` payload per shot (all pellets) plus one per Grip bounce to players within 32 blocks of each path and `client/ShotEffects`
spawns the particles; never `sendParticles` per trail point (a packet per point per player: ~900/s for Spin).
Charge rounds detonate on first contact (`ChargeRoundEntity.findContact`, run on both sides: the client stops the round at the
surface instead of predicting through it): collidable blocks, `Hitscan.canHit` entities and other players' Launch objects,
with the round's width and a start already inside a box counted. They `ignoreExplosion` and ignore `push`/fluids (a sibling
round's blast knocked the next one back at full speed, a ricochet), and homing only steers toward a target still ahead.
Charge rounds draw their own trail client-side; the core line is spawned through `entity/TrailParticles` (a hook the
client sets, giving long-lived particles with a remover) so it never fades in flight, and
`ChargeRoundEntity.onClientRemoval` removes it when the round detonates. The trail is drawn from an
`END_CLIENT_TICK` hook (`ChargeRoundEntity.clientTrailTick`, over the rounds `JesseModClient` tracks with
`ClientEntityEvents`, not a scan of every entity), not the entity's own tick: the user's pack runs Entity
Culling with `tickCulling`, which stops ticking the model-less round ~24 blocks out (the dev client doesn't have it).
Each call draws from where the last line ended (`trailEnd`) to the round's server-synced position, so jumps leave no gaps.

**Service Weapon look:** `assets/jessemod/items/service_weapon.json` is a `minecraft:select` on the
`jessemod:weapon_form` component (case names = `WeaponForm` serialized ids), one model + 16x16 texture per form
(`service_weapon_<form>`); `models/item/service_weapon.json` holds the shared hand transforms.

**State.** Per-player server state is `power/PowerState` in a non-persistent data attachment
(`ModAttachments.POWER_STATE`), ticked by `PowerManager.tickServer`, which calls each ability's `tick`.
Seized mobs carry a persistent, client-synced `SEIZED_BY` UUID attachment; their AI is rebuilt on entity load.
Out of combat (vanilla `lastHurtMob`/`lastHurtByMob` timestamps + target) they fade to death (`SeizeAbility.tickVisuals`).
Owners can hurt their own seized mobs with aimed hits (`Hitscan.canHit` allows it), but `Hitscan.isTargetable`
(lock-on, Launch collateral), Charge blasts and Ground Slam spare them.
Client glow (Launch targets orange, seized mobs blue) goes through `ClientAbilityController.glowColor`.
The Launch pick-up outline (`Gizmos.cuboid` in `ClientAbilityController.tick`) is drawn only with the Service
Weapon in either hand (`outlineVisible`); targeting still runs without it, so Launch works empty-handed.

**Launch objects.** `entity/LaunchedBlockEntity` has a synced *kind*: world block, mob body (synced entity-type id;
the mob is killed on pickup), caught projectile (same id field, drawn by the projectile's own renderer; which ones is the
`jessemod:launchable_projectiles` entity tag), inventory block, or caught lit TNT (`KIND_TNT`: the PrimedTnt is removed,
so no fuse; the TNT block state for placing back on cancel, `EntityTypes.TNT` in the id field so a dummy PrimedTnt with a
pinned fuse draws it blinking; `placeBack` skips powered spots and drops an item if there's no room, never explodes).
`explodesOnImpact` (lit TNT, or a world/inventory block whose state is TNT): a thrown one explodes wherever its flight ends
(`hitEntity` / `impact`, no impact damage or collateral; a direct victim's immunity frames are cleared first, like a Charge round's) with one Charge round's blast via the shared `ChargeRoundEntity.blast`
(`ExplosionInteraction.NONE`, no blocks or fire whatever the gamerules; `blastCenterDamage`, `singleRoundBlastRadius` incl. the
Charge ultimate's 2x); held/cancelled TNT goes home like any block. Launch objects `ignoreExplosion` (a sibling's blast would deflect them). The server-only `returnStack` is what cancel gives
back (arrow / trident pickup item, the exact stack, only if `pickup == ALLOWED` / the consumed block item). A thrown
trident drops its `returnStack` in `shatter` (a Loyalty one becomes a real, already-returning `ThrownTrident` owned by the thrower:
`returnLoyalTrident`); `settleAll` also settles a trident still in flight (into the inventory). Because the type is `noSave`, a
flight (or a return home) whose next step leaves the entity-ticking range ends right there (`isPositionEntityTicking`), so it
never freezes in a chunk that later unloads with the item inside. Projectiles and dense objects hit mobs behind their target
(`hitCollateral`, mobs only). Damage goes through `impactDamage(owner)` so Launch skills apply. Sneak + Launch picks the offhand/hotbar slot via `LaunchAbility.findInventoryBlockSlot`; with Catch it also takes
arrows (`isLaunchableArrow`), which become a projectile-kind object (`LaunchedBlockEntity.createArrowFromInventory`).
A projectile thrown with no glowing target aims at `LaunchAbility.crosshairPoint` (hitscan, 128 blocks); flight has no gravity.
The entity type is `noSave`, so anything it carries must be settled synchronously when its owner leaves:
`LaunchAbility.settleAll` runs from `PlayerListMixin` (logout, before vanilla saves the player), `SERVER_STOPPING` and
`AFTER_PLAYER_CHANGE_LEVEL`. Modes HELD / LAUNCHED / RETURNING; it runs the same movement
code on client and server for lag-free following, and only the server resolves hits. Up to 3 are held (ids in
`PowerState.heldIds`, one hold slot each); throws pair objects to targets left-to-right on screen.
`LaunchAbility.throwAll` rolls Launch Mastery independently per object. The server carries the result on
that object for its direct and collateral hits. For TNT, the blast calculator records damage per target
and repeats those hits after a single explosion.
`client/render/LaunchedBlockRenderer` draws blocks via `FallingBlockRenderer` and bodies via a client-only dummy of the
mob drawn by its own vanilla renderer. Damage density comes from the data tags
`data/jessemod/tags/{block,entity_type}/dense_launchables.json` (`entity/LaunchDamage`).

**Skill tree.** `skill/SkillNode` (20 nodes: 4 `SkillBranch`es x 5, each node's parent is fixed: 2/3/4 -> 1, 5 -> 4)
and `skill/SkillData` (immutable levels + unspent points, capped so spent + unspent <= 52) live in
`ModAttachments.SKILLS` (persistent, `copyOnDeath`, synced to the owner only; absent = empty tree), so both sides
read the same tree. **Every number** is in `skill/SkillTree` (hardcoded arrays, not config) together with the
per-player queries (`maxEnergy`, `evadeCost`, `weaponDamageMultiplier`, `fireMode`...); creative counts as maxed
(`SkillTree.level`). Bonuses are additive and multiply the remaining `PowerConfig` bases. `skill/SkillManager` is
the server side: `set` (the only way to change a tree: tears down lost powers via `Unlocks.onRevoked`, clamps
ammo/energy/shield to the new maxima), `tryUpgrade`/`reset` (from the `SpendSkillPoint`/`ResetSkills` payloads of
`client/SkillTreeScreen`), the speed/health attribute modifiers (reconciled every tick; the FOV mixin divides the
speed one back out) and the Core mastery food-on-kill. `power/Unlock` maps each unlock to a node + level and
`power/Unlocks.has` just compares levels. Server entry points early-return with `Unlocks.refuseIfLocked`
(silent on purpose: a locked key just does nothing); Launch checks sit inside the shared `findProjectile` / `isPickableMob` and `Unlocks.maxHeld`, so the
client outline agrees. Lowering the Shield and Cancel Launch are never locked. The client checks the same `Unlocks`
before sending (`ClientAbilityController`, `ClientFormWheel`, `ClientWeaponController`, `ClientLevitation`, which must
gate itself since it runs the physics). `/jessemod skills` (`command/SkillsCommand`, op level 2) gives points, sets
levels, maxes and resets; ask before adding another source of points. The gametest
starts with the skill tests (`testLocks`, `testSkillTree`, ...) on the player's own tree; then `giveTestKit` `set`s a kit
that unlocks every ability at levels matching the old defaults (no stat skills), so the later tests keep base numbers.
**Mastery** opens once the tree is maxed or the player is in creative (`SkillTree.masteryOpen`).
`SkillData` holds per-node mastery levels, unspent mastery points and kill progress. `SkillTree.masteryCap(node)`
limits most percentage bonuses to twice the level 3 value. Vitality, Shield and Evade gain one heart,
one durability or one block per point respectively. Stasis Field caps at 95%. Defensive Mastery takes
50 points of +2% Ground Slam reach and radius.
Core and Launch Mastery each take 50 points. Weapon Mastery takes 100 shared across all forms.
The shared `SkillTree` queries apply mastery only while each node is maxed. Creative uses its actual investment.
`SkillManager.buyMasteryPoint` costs 100 XP and `onDeath` awards a point per 15 hostile kill credits.
`SkillTree.masteryKillTenths` divides max health by 20 with a minimum of one credit and stores tenths
in `mastery_kill_tenths`. Old saves can also supply whole `mastery_kills`. Loading converts progress at or above the threshold
through `SkillData.addMasteryKills`. The skill tree uses vanilla single-player pause. `SkillManager.spendXp`
sends the XP update during pause because the integrated server skips the usual player tick.
The `SpendSkillPoint` / `BuySkillPoint` payloads carry a `mastery` flag; reset refunds mastery into points,
but on a maxed tree the screen's reset (`SkillManager.reset`) refunds only mastery (`SkillData.resetMastery`; the
command still resets everything). Right-click on a node sends `RefundMasteryPoint` (`SkillManager.refundMastery`).
Shift-click and Shift-right-click send the serverbound `BulkMastery` fill/refund request. The server checks the
node and balance and applies one change through `SkillManager.set`. Never fall through to regular spending on Shift.
Points can be bought with XP: `SkillManager.buyPoint` (`BuySkillPoint` payload, the screen's Buy button)
takes `SkillTree.XP_PER_POINT` (160, the XP of levels 0-10) off with `giveExperiencePoints(-n)`, so it costs
points, not levels. `SkillTree.totalXp` derives the player's XP from level + bar (vanilla's `totalExperience`
drifts after `/xp set ... levels`).

**Shared logic** used by both the client highlight/prompts and the server checks lives in common code so they
can't disagree: `LaunchAbility.isLaunchable` / `isPickableMob` / `isPickableProjectile`, `SeizeAbility.isSeizableType` /
`isWeakEnough`, `power/Targeting`, `power/Hitscan.canHit`, and every `SkillTree` query (the HUD ammo ring, energy bar
and charge arcs use the same per-player maxima, costs and fire modes as the server).

**Tuning / config:** defaults are in `power/PowerConfig.java` and the `power/WeaponForm` enum; skill tree numbers
are in `skill/SkillTree` and are not configurable (Evade distance, Shield durability and the Seize threshold moved
there from the config). Player-tunable
values are the *non-final* `PowerConfig` fields plus `WeaponForm.ammoCost/damage`; `config/JesseModConfig` loads
`config/jessemod.json` at init and `apply()`s into them (clamping ranges). The server sends its config to each
joining client (`ConfigSync`), the client restores its own on disconnect. The settings screen is
`client/config/JesseModConfigScreen` (Cloth Config) behind the `modmenu` entrypoint; both mods are optional
(`recommends`). When adding a tunable value: make the `PowerConfig` field non-final, add a field + `apply()` line +
screen entry + lang keys (`config.jessemod.<key>` and `.tooltip`). `JesseModConfig.defaults()` comes from a snapshot
taken at class load, so never derive defaults from live `PowerConfig` values.
Deferred features are marked `TODO (later)` in code and listed in `README.md`.
