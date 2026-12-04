# Jesse Mod

A Fabric mod for Minecraft **26.2** that adds paranatural combat powers: a
shape-shifting sidearm with regenerating ammo, plus five abilities that run on
a regenerating energy bar.

## Controls

All keys can be rebound under **Options → Controls → Key Binds → Jesse Powers**.
Defaults are bound by *physical key position* (US QWERTY reference), so on other layouts they
show up under different letters. For example, on Dvorak, Launch is `P` and Seize is `I`. The on-screen
prompts always show your real key.

| Action | Default | What it does |
|---|---|---|
| Fire Service Weapon | Left-click | Grip/Shatter: shoot per click (hold to repeat) · Spin: hold to fire · Pierce/Charge: hold to charge, release to fire. Never mines or punches while the weapon is in your main hand |
| Aim | Right-click (hold) | Zoom in and tighten the spread (60% less); slower movement, no sprint. You can fire while aiming |
| Switch Weapon Form | `Z` | **Hold** to open the form wheel: move the mouse toward a form (the camera stays still) and release to switch to it; release without pointing to cancel. **Tap** to cycle Grip → Shatter → Spin → Pierce → Charge (Sneak + tap to go backwards). Works with the weapon in either hand; you can't fire while the wheel is open |
| Launch | `R` | Empty-handed: pick up the **outlined** object: a nearby **arrow** first, else the body of a mob at ≤25% health, else a block. While holding: throw everything at the **glowing** mob(s), or straight ahead if none |
| Launch from inventory | Sneak + `R` | Take one block from your **offhand**, or else from the **hotbar**: the nearest block to the right of the Service Weapon, or if there's none, the nearest to its left. Food, tools and other items are never taken, nor blocks outside the hotbar. Works while holding objects too (up to 3) |
| Add to Launch | Right-click (while holding) | Pick up another outlined arrow / weakened mob / block, up to 3 objects; Sneak + right-click takes one from the inventory instead. (Right-click only does this while you're holding something; otherwise it aims as normal) |
| Cancel Launch | `V` | World blocks fly back and are placed where they came from (or just above, if that spot is now taken). Inventory blocks fly back into your inventory. Arrows drop as an arrow item (if they could have been picked up). Bodies vanish: the mob is already dead. Energy is refunded |
| Seize | `G` | Take control of the weakened enemy under the crosshair (a `[G] Seize …` prompt appears when it's possible) |
| Evade | `Left Alt` | Dash 10 blocks toward the held movement keys, or forward if none (walls stop it early). Works on the ground, mid-air, while levitating and while holding Launch objects. **Sneak + Evade parries instead:** no dash, and for 0.4 s every hit from a mob or player is blocked (melee attackers get knocked back) and projectiles fly back the way they came. A parry costs half an Evade, plus the other half only if it actually blocks something. Same cooldown as a dash |
| Shield | `H` | Raise a bubble that absorbs **all** damage from every direction (only `/kill` and the void get through) until its 40 durability runs out. A hit bigger than what's left breaks it, but none of that hit reaches you. Press again to lower it: you get back the share of the 30 energy that the durability left is worth (e.g. 20/40 left = 15 back); a broken shield refunds nothing. It's a purely defensive stance: while it's up you **can't use items** (eat, drink, aim or fire the weapon, place blocks, throw things...), **Launch, Seize or melee**, but you can still move, mine, open doors and chests, levitate and evade. Launch objects you were already holding stay up and can be thrown once the shield drops (or put back with Cancel Launch) |
| Levitate | Double-press `Space` | In mid-air, press jump a second time and **keep holding** to rise (up to 10 blocks). Release to hover at that height (up to 10 s). Press jump while hovering to come down early. Afterwards you drift down slowly; **press Space while descending** to switch between the slow drift and a normal-speed fall. No fall damage either way. Free; you must land before using it again |

The Service Weapon's look changes with its form (pistol, shotgun, SMG, rail gun, grenade launcher).
It is in the **Combat** creative tab, or craftable:

```
I I I      I = Iron Ingot
R D        R = Block of Redstone
I          D = Diamond
```

## Unlocks

Powers are **locked** until unlocked. A new player starts with only the **Grip** form and
**basic Launch** (blocks from the world, one at a time). Everything else has to be unlocked:
the Shatter / Spin / Pierce / Charge forms, Evade, Parry, Seize, Shield, Levitate, and the Launch
extras (catch arrows, grab bodies, launch from inventory, hold 2, hold 3). Using something locked
shows **"Locked: …"** on the action bar. Creative mode has everything. Unlocks are saved with the
player and kept on death.

Until the skill tree exists, unlocks are given by an operator command:

```
/jessemod skills list <player>
/jessemod skills unlock <players> <unlock|all>
/jessemod skills lock <players> <unlock|all>
```

Unlock ids: `form_shatter`, `form_spin`, `form_pierce`, `form_charge`, `launch_arrows`,
`launch_bodies`, `launch_inventory`, `launch_hold_2`, `launch_hold_3`, `evade`, `parry`, `seize`,
`shield`, `levitate`. **Existing worlds:** run `/jessemod skills unlock @a all` to give players
back everything they had before locks existed.

What you see follows your locks: the form wheel greys out locked forms (tapping Switch Form skips
them), the Launch outline skips arrows and bodies you can't grab, the `[G] Seize` prompt only shows
once Seize is unlocked, and a double jump doesn't levitate until Levitate is.

Locking something while it's in use (only possible through the command) makes it stop, with a
refund: the Shield drops (full energy back), held Launch objects fly home (energy back), the weapon
switches to Grip, a dash or parry ends (energy back), seized allies nearby vanish (energy back), and
levitation ends.

## How it works

**Ammo (Service Weapon)**: one shared pool of 100. Each form spends it differently
(Grip 8, Shatter 22, Spin 3.2/shot, Pierce 50, Charge 33.3/round). It refills on its own
about a second after you stop firing. Emptying it **overheats** the weapon: you can't
fire again until it refills to full.

**HUD**:
- **Ammo** is a segmented half-ring hugging the bottom of the crosshair, with one segment per
  shot a full magazine gives in the current form (Grip 13, Shatter 5, Spin 32, Pierce 2,
  Charge 3). Lit segments are exactly the shots you can fire right now; the next segment fills
  dimly as ammo regenerates. While overheated the ring refills in red and "OVERHEATED" shows
  above the crosshair.
- **Charge-up** (Pierce / Charge) is a thin arc just outside the ring, one stage per Charge round.
  A stage turns white only when releasing would really fire it (enough ammo, not overheated,
  previous shot's recovery over).
- **Energy** is a notched bar across the top-centre half of the screen, like a boss bar; it moves
  below any vanilla boss bars. Levitation time left is shown just under it.
- **Shield**: while it's up, the XP bar becomes a blue shield bar and the XP level number shows the
  durability left (both come back when the shield drops). In first person the screen edges glow
  blue; in third person, and for everyone else, you're inside a glowing hex bubble. Hits flash
  the bubble and the bar; under a quarter left the bar pulses and the bubble flickers.

**Energy (abilities)**: 100, refills about 1.5 s after the last use. Launch 30 (refunded
if you cancel), Seize 40, Evade 20 (a parry: 10, plus 10 more if it blocks a hit), Shield 30 (partly
refunded if you lower it yourself). Levitate is free.

| Form | Damage | Behaviour |
|---|---|---|
| Grip | 6 | Accurate semi-auto hitscan (~30 dmg/s held) |
| Shatter | 8 × 4 | Close-range pellet blast, summed per target. One-shots a zombie at ~3 m; falls off past 5 m |
| Spin | 1.5 | Full-auto while held. Lowest damage per hit and per second (~15 dmg/s) |
| Pierce | 24 | Charge ~1 s. 2 shots per full magazine. One-shots a zombie, passes through enemies and up to 3 blocks of cover, no falloff |
| Charge | 10 + blast | Each ~0.6 s of charge loads a homing explosive round (max 3). 3 rounds per magazine, so one fully charged shot uses all your ammo. The blast grows with the charge: **3 / 7 / 11-block radius** when you fire 1 / 2 / 3 rounds (every round of a full shot blasts 11 blocks). Blast damage 24 at the centre, down to 6 at the edge, less through cover. Never breaks blocks or hurts you, your allies or dropped loot |

**Headshots**: Grip, Shatter, Spin and Pierce deal **1.5× damage** when the shot lands at head
height (from a little below the eyes to the top of the hitbox). Shatter counts it per pellet, so
only the pellets that hit the head get the bonus. You hear a "ding" and see sparks at the head.
Charge rounds explode, so they never headshot.

**Launch**: launchable blocks are solid, breakable, non-container blocks (obsidian yes;
bedrock, chests and doors no). The same rule applies to blocks taken from your inventory. If the
crosshair isn't on one, the nearest exposed block near where you look is picked.

- **Arrows:** any arrow (stuck in the ground or still flying, but not tridents) within 30° of the
  crosshair or 4 blocks of you is grabbed before mobs and blocks. Arrows deal 18.
- **Collateral:** arrows and dense objects keep going through their target: mobs up to 4 blocks
  behind it, along the flight line, take 75% of the hit. Walls stop them.
- **From the inventory** (Sneak + Launch): the block is used up when thrown. In creative nothing
  is used up.

- **Mobs:** any mob at ≤25% health (except the Wither and Ender Dragon) can be picked up.
  Picking it up **kills it** (normal loot and XP, credited to you) and you hold its limp body.
  It behaves like a block from then on; cancelling makes it vanish.
- **Damage:** ordinary blocks 9 to 15 (harder blocks hit harder), ordinary bodies 12, arrows 18,
  and **dense** objects 24 with extra knockback. Dense means anything in the `jessemod:dense_launchables`
  tag: obsidian, anvils, iron/gold/netherite blocks, ancient debris... and ravagers,
  endermen, iron golems, wardens, hoglins, zoglins. Edit
  `data/jessemod/tags/{block,entity_type}/dense_launchables.json` (or use a data pack) to change the lists.
- **Multiple objects:** hold up to 3 (each costs 30 energy). On throw, every aimed-at mob
  glows. One target takes everything; with several targets the objects are paired
  left-to-right on screen (3 targets = one each, 2 targets = 2 + 1), so their paths don't cross.

**Seize**: works on goal-driven hostile mobs (zombies, skeletons, spiders...) at ≤30% health.
Bosses, wardens and brain-driven mobs (piglins, hoglins, breezes) resist. Seized mobs heal,
**glow blue**, follow you, attack hostile mobs and whatever hurts you or you hit, and never target you.
Up to 3 at once. They stay loyal across world reloads.

The control doesn't last: **out of combat** (no target, and nothing hit or was hit for 5 s) a seized mob
fades, losing 2.5% of its max health per second, so it dies after about 40 s of calm. Fighting pauses the fade.

**Shield**: each hit takes its full damage off the durability, before armour and enchantments, and
the usual half-second hurt cooldown still applies (standing in lava drains it at 8 per second, not
every tick). A parry blocks a hit first, so parrying under the shield costs it nothing.

## Settings

Most numbers can be changed in-game: **Mods → Jesse Mod → Config** (needs
[Mod Menu](https://github.com/TerraformersMC/ModMenu) and Cloth Config). This covers per-form
ammo cost and damage, the headshot multiplier, Charge blast radius and damage, regen speeds, aiming, ability costs and damage,
Launch / Seize limits, arrow and collateral damage, the seized-mob fade rate,
Evade distance, parry window, Shield cost and durability, and Levitate height / hover time / fall speed. Every field has a tooltip and a
Reset button. Values are saved to `config/jessemod.json`, which you can also edit by hand
(dedicated servers read it too).

- In singleplayer, saved changes apply immediately.
- On a multiplayer server, the **server's** settings are used while you're connected (they're sent
  to you on join, so the HUD matches); your own file is used again after you disconnect.

Code defaults live in `power/PowerConfig.java` and `power/WeaponForm.java`.

## Planned for later

- [ ] **Weapon mods**: per-form upgrades (damage, spread, ammo cost...). See `WeaponForm`.
- [ ] **Personal mods**: equippable perks for the player (more health, energy, faster regen, ability tweaks).
- [ ] **Skill tree**: spend points earned in play to unlock and upgrade abilities and stats (design in progress).
  The lock layer is done (see Unlocks); costs, prerequisites, point sources and the screen are not.- [ ] **Ground slam**: slam down from levitation. See `LevitateAbility`.

## Development

Requires JDK 25 (`~/.jdks/temurin-25.0.5.1` works).

```
./gradlew build               # mod jar -> build/libs/jessemod-1.0.0.jar
./gradlew runClient           # play in a dev client
./gradlew runClientGameTest   # automated in-game test of every power (src/gametest)
```

### Code map

| Package | Contents |
|---|---|
| `power` | `PowerConfig` (tuning), `PowerState`/`PowerManager` (ammo, energy, tick, sync), `WeaponForm`, `Hitscan`, `Targeting` |
| `item` | `ServiceWeaponItem`: firing for every form, form switching |
| `ability` | `LaunchAbility`, `SeizeAbility`, `EvadeAbility`, `LevitateAbility`, `ShieldAbility` (server side) |
| `entity` | `LaunchedBlockEntity`, `ChargeRoundEntity`, `ai/SeizedGoals` |
| `network` | Payloads: keybind intents client→server, power sync server→client |
| `mixin` | Goal-selector access, seized-mob loyalty, levitation gravity/air control, anti-fly-kick, no item use under the shield |
| `client` | Keybinds, `ClientAbilityController` (targeting, highlights, Launch input), `ClientWeaponController` (trigger), `ClientLevitation` (levitation phases + physics), `PowerHud` (ammo ring, energy bar, prompts), Launch object renderer, `ClientFormWheel` (hold-to-pick form wheel), `ShieldClient` (shield bar, edge glow) + shield bubble renderer, input/mouse/glow/FOV/boss-bar mixins |

The server checks every action itself: the client only sends what was pressed and
what it was aiming at, and the server re-checks range, energy, ammo and line of sight.
