# Take Control

A Control-inspired combat mod for Minecraft **26.2** (Fabric): a shape-shifting
Service Weapon with regenerating ammo, plus five abilities that run on a
regenerating energy bar.

*Fan-made and inspired by Remedy Entertainment's* Control*; not affiliated with
or endorsed by Remedy.*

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
| Launch | `R` | Pick up a nearby **projectile** first (arrow, trident, fireball, lit TNT... with Catch), then a weakened mob (up to 25% health when you unlock Launch Mastery, 50% at max), then a block. Holding the Service Weapon in either hand shows the pickup outline. Launch also works without the weapon. Press again to throw everything at the **glowing** mob(s), or straight ahead if none. Projectiles fly to the crosshair with no drop. |
| Launch from inventory | Sneak + `R` | (Needs Heavy Launch.) Take one block (or, with Catch, one arrow: normal, tipped or spectral) from your **offhand**, or else from the **hotbar**: the nearest one to the right of the Service Weapon, or if there's none, the nearest to its left. Food, tools and other items are never taken, nor anything outside the hotbar. Works while holding objects too |
| Add to Launch | Right-click (while holding) | Pick up another outlined projectile / weakened mob / block, up to 3 objects (needs Launch Mastery); Sneak + right-click takes one from the inventory instead. (Right-click only does this while you're holding something; otherwise it aims as normal) |
| Cancel Launch | `V` | World blocks fly back and are placed where they came from (or just above, if that spot is now taken). Inventory blocks fly back into your inventory. Arrows and tridents drop as their item (if they could have been picked up); lit TNT flies back and is placed as **unlit** TNT (never explodes); other projectiles vanish. Bodies vanish: the mob is already dead. Energy is refunded |
| Seize | `G` | Take control of the weakened enemy under the crosshair (a `[G] Seize …` prompt appears when it's possible) |
| Evade | `Left Alt` | Dash 2.5 blocks a tick toward the held movement keys. **Tap** for a short 4-block dash; **hold** and it keeps going until you let go, up to 4 / 7 / 10 blocks (Evade skill level; 10 blocks takes a fifth of a second; +1 block per mastery point). Same energy however far you go. With no movement keys held it goes forward (walls stop it early). Anything less than a block above your feet in the way (a slab, soul sand, a ledge you hit just under its top in mid-air) is **stepped onto** instead of stopping you, so a dash at a ledge doesn't drop you down its edge. Works on the ground, mid-air, while levitating and while holding Launch objects. **Sneak + Evade parries instead** (needs Defensive Mastery): no dash, and for 0.4 s every hit from a mob or player is blocked and **dealt back to the attacker** (melee attackers also get knocked back) and projectiles fly back the way they came. A parry costs half an Evade, plus the other half only if it actually blocks something. Same cooldown as a dash |
| Shield | `H` | Raise a bubble that absorbs **all** damage from every direction (only `/kill` and the void get through) until its durability (25 / 35 / 45 by Shield skill level) runs out. A hit bigger than what's left breaks it, but none of that hit reaches you. Press again to lower it: you get back the share of the 30 energy that the durability left is worth (e.g. half left = 15 back); a broken shield refunds nothing. It's a purely defensive stance: while it's up you **can't use items** (eat, drink, aim or fire the weapon, place blocks, throw things...), **Launch, Seize or melee**, but you can still move, mine, open doors and chests, levitate and evade. Launch objects you were already holding stay up and can be thrown once the shield drops (or put back with Cancel Launch). **Sneak + Shield raises a light shield** instead: same 30 energy, only 20% of the durability (9 at Shield 3), but **none of the restrictions** (fire, use items, Launch, Seize and melee as normal) and **no refund** when you lower it. **Sneak + Shield again** while a light shield is up **refills** it to full for another 30 energy (nothing happens if it's already full); plain Shield lowers it |
| Levitate | Double-press `Space` | (Needs Defensive Mastery.) In mid-air (or floating at the surface of water or lava, head out), press jump a second time and **keep holding** to rise (up to 10 blocks, 10 blocks/s). Release to hover at that height (up to 10 s); getting hit while hovering knocks you sideways but never up or down. Press jump while hovering to come down early. Afterwards you drift down (6 blocks/s); **press Space while descending** to switch between the slow drift and a normal-speed fall. No fall damage either way. Free; you must land (or touch water or lava) before using it again. Coming down into water or lava ends it there |
| Ground Slam | `C` | (Needs Defensive Mastery.) While levitating (rising, hovering or descending), dive at what's under the crosshair: an enemy, the ground or water, or the top of a low step (aim at a taller wall or hillside and you land at its foot; aim further than 48 blocks (up to 96 with Defensive Mastery's mastery) and you dive in one straight line to the ground under that far point of your aim; aim at the sky and you go straight down). While levitating, an **orange ring shows where a slam would land** and how far its blast reaches; if terrain is in the way, the dive stops there and drops, and the ring shows that spot. Movement keys do nothing during the dive. Getting caught on vines or ladders ends the dive with no blast; passing through water or lava ends it there (with the blast, and the ring shows it). Landing hits every enemy within 4 blocks (up to 8 with mastery; a sphere: above and below too, but not through floors or walls) for the same damage as one Charge round's blast (24 at the centre, a quarter at the edge; Weapon Damage and Weapon Mastery raise it like they raise Charge), and knocks them away. Costs 20 energy. You **take no damage at all** during the dive and for half a second after it ends (landed or not), so a hit timed to the touchdown does nothing (nor does it wear down a raised shield or spend a parry); only `/kill` and the void get through. Seized allies are spared |
| Skill Tree | `K` | Pauses a private single-player world while you buy, spend or refund points. LAN and multiplayer worlds keep running. Choose **Edit HUD** to arrange the overlays. `K` or `Esc` closes the tree |
| Recall Service Weapon | `B` | If your weapon isn't in your inventory (left in a chest, lost, dropped somewhere), a new one appears in your hand (or inventory) in its last form, and the lost one dissolves wherever it is. Does nothing if you already have it |

The Service Weapon's look changes with its form (pistol, shotgun, SMG, rail gun, grenade launcher).
It is in the **Combat** creative tab, or craftable:

```
I I I      I = Iron Ingot
R D        R = Block of Redstone
I          D = Diamond
```

**Soulbound.** The weapon binds to the first player who holds it ("Soulbound to …" in its tooltip):

- **Death:** you keep it. It's back in your inventory when you respawn.
- **Dropped:** it never despawns and can't be destroyed (lava, fire, explosions, cactus). Only you
  can pick it up, and if it falls into the void it comes back to you.
- **Other players** can carry it but can't fire it or change its form.
- **One per player:** only your newest weapon is real. Binding a new one (crafting another, or
  Recall) makes any older copy dissolve as soon as it's in your inventory, or lying in the world
  while you're online. So Recall can't duplicate it.

## Skill tree

Press **`K`** to open it. Four branches surround the centre, clockwise from the top: **Core**,
**Defensive**, **Weapon** and **Offensive**. Every branch has the same five skills in the same shape:

```
        5
        |
   2    4    3
   |    |    |
   +--- 1 ---+
        |
     centre
```

Skill 1 needs nothing; 2, 3 and 4 need skill 1 at max level; 5 needs skill 4 at max level (so 1 and
4, but not 2 or 3). One **ability point** buys one level: 13 points per branch, 52 for the whole tree.
Click a skill to spend a point (it pulses when you can); hover it to see every level. **Reset tree**
(click it twice) gives every spent point back.

**Getting points:** the **Buy point** button trades **160 XP** for one ability point. That's the XP
it takes to go from level 0 to level 10, and it comes off your XP bar as points, not as 10 levels.
At level 10 a point takes you to level 0, but at level 30 it only takes you to level 28, because
higher levels hold more XP. You can't buy more points than the whole tree needs (52, spent and
unspent together).

A new player starts with an empty tree: only the **Grip** form and **basic Launch** (blocks from the
world, one at a time). Pressing the key of something you haven't unlocked does nothing (no message),
and the HUD follows the tree: the form wheel greys out locked forms (tapping Switch Form skips them),
the Launch outline skips projectiles and bodies you can't grab, the `[G] Seize` prompt only shows once
Seize is unlocked, and a double jump doesn't levitate until Levitate is. **Creative mode counts as a
fully maxed tree.** The tree is saved with the player and kept on death.

| Branch | # | Skill | Per level |
|---|---|---|---|
| Core | 1 | Swiftness | +20 / 40 / 60% movement speed (it doesn't stretch the field of view) |
| | 2 | Reservoir | +25 / 50 / 75% max energy |
| | 3 | Flow | +15 / 30 / 45% energy regen |
| | 4 | Vitality | +3 / 6 / 10 hearts |
| | 5 | Core Mastery | Killing a hostile mob restores a shank of food; +25% max energy, +20% speed, +15% energy regen |
| Defensive | 1 | Evade | Unlocks Evade: a dash of up to 4 / 7 / 10 blocks with the key held (a tap goes 4) |
| | 2 | Light Step | Evade and parry cost 10 / 20 / 30% less energy; each one gives back 3 / 6 / 10% of your max ammo (it doesn't end an overheat) |
| | 3 | Stasis Field | Projectiles that come within 10 blocks of you (incoming, passing by or flying away) slow down by 20 / 40 / 60%. Your own and your allies' shots are spared. Arrows flying at you keep their full damage; ones only passing by hit softer |
| | 4 | Shield | Unlocks the Shield: 25 / 35 / 45 durability |
| | 5 | Defensive Mastery | Unlocks Levitate (with Ground Slam) and Parry |
| Weapon | 1 | Arsenal | Level 1 unlocks Shatter, level 2 Spin, level 3 Pierce and Charge |
| | 2 | Extended Magazine | +20 / 40 / 60% max ammo |
| | 3 | Firepower | +25 / 50 / 75% weapon damage for every form, including Charge's blast |
| | 4 | Cooling | +15 / 30 / 45% ammo regen. Level 3 removes overheating: an empty magazine no longer locks the weapon, and you can fire whenever you have the ammo for a full shot |
| | 5 | Weapon Mastery | **Grip:** a shot that hits gives its ammo back. **Shatter:** +4 pellets (12) and 1.5× the spread. **Spin:** 2.25× the fire rate (22.5 shots/s), +20% damage and a quarter of the ammo per shot. **Pierce:** fires on click once per second with +100% damage. **Charge:** 2× the blast radius, +75% damage |
| Offensive | 1 | Seize | Unlocks Seize on enemies at or below 10 / 20 / 30% health |
| | 2 | Efficient Launch | Launch costs 10 / 20 / 30% less energy |
| | 3 | Catch | Launch catches projectiles (arrows, tridents, fireballs, wind charges, shulker bullets...) and lit TNT; thrown back, projectiles hit 15 / 30 / 45% harder. Caught fireballs never explode; caught TNT explodes only when thrown (one Charge round's blast, no block damage) |
| | 4 | Heavy Launch | +40 / 60 / 80% Launch damage (collateral hits too); level 1 unlocks launching from the inventory |
| | 5 | Launch Mastery | Hold up to 3 objects, and pick up weakened mobs |

Firepower, Weapon Mastery and headshot damage bonuses all add together as percentages of the
configured base damage. For example, +75% Firepower and +100% Spin damage deal 275% of base damage.
Pierce's long-range multiplier applies after those bonuses. The
`data/jessemod/tags/entity_type/launchable_projectiles.json` tag lists what Catch can grab.
It excludes ender pearls and uses `minecraft:tnt` for lit TNT.

### Mastery

Once **every skill is maxed** (52 points spent, or creative mode), one mastery point costs
**100 XP** or **15 hostile kill credits**. A hostile kill gives one credit per 10 hearts of max
health, with a minimum of one. A zombie or spider gives 1, a 14-heart mob gives 1.4 and a Wither
gives 15. Your own seized mobs are excluded. Extra credits carry over, including progress saved
under the previous 30-credit threshold. The header shows how many credits you still need.

Click a skill to spend a mastery point. Most percentage bonuses increase by one percentage point
per point spent. The gold bar under each skill shows progress toward its cap. Core Mastery gains
0.5 percentage points of energy, 0.4 of speed and 0.3 of regen per point, reaching all three caps together.
Existing saves keep their invested points. A previously maxed Core Mastery starts at 25/50.

| Skill | Before mastery points | Mastery max (points) |
|---|---|---|
| Swiftness | +60% speed | +120% (60) |
| Reservoir | +75% max energy | +150% (75) |
| Flow | +45% energy regen | +90% (45) |
| Vitality | +10 hearts | +20 hearts (10) |
| Core Mastery | +25% energy, +20% speed, +15% regen | +50%, +40%, +30% (50) |
| Evade | 10-block dash | 20 blocks (10; +1 block a point) |
| Light Step | 30% cheaper Evade, 10% ammo back | 60%, 20% (30; the ammo back stops at 20%) |
| Stasis Field | 60% slower projectiles | 95% (35; capped there so projectiles never freeze) |
| Shield | 45 durability | 90 (45) |
| Defensive Mastery | Ground Slam: 48-block reach, 4-block blast | 96 blocks, 8 blocks (50; +2% of each a point) |
| Extended Magazine | +60% max ammo | +120% (60) |
| Firepower | +75% weapon damage | +150% (75) |
| Cooling | +45% ammo regen | +90% (45) |
| Weapon Mastery | All five form upgrades | All five forms at full power (100 shared points, details below) |
| Seize | ≤30% health | ≤60% (30) |
| Efficient Launch | 30% cheaper | 60% (30) |
| Catch | +45% projectile damage | +90% (45) |
| Heavy Launch | +80% Launch damage | +160% (80) |
| Launch Mastery | Pick up mobs at ≤25% health, one hit per object | ≤50% health, two hits per object (50) |

**Weapon Mastery** upgrades all five forms together. These values start when you unlock the skill.

| Form | 0 points | 100 points | How it works |
|---|---|---|---|
| Grip | +0% initial hit damage, 0% bounce | +50% initial hit damage, 250% bounce | Each 100% guarantees one bounce if a visible enemy is within 10 blocks. At 250%, two bounces are guaranteed and the third has a 50% chance. Bounces can return to the original enemy and use regular body-shot damage. A hit refunds the shot once. |
| Shatter | +4 pellets, 1 shell/s | +6 pellets, 2 shells/s | 12 pellets at unlock, 13 at 50 points and 14 at 100. Fire rate rises 1% per point. |
| Spin | +20% damage, ¼ ammo | +100% damage, ⅙ ammo | Keeps its 2.25× fire rate. The ammo fraction applies per bullet. |
| Pierce | Normal headshot bonus, 1× at long range | +150% damage on headshots, 2× damage at 30+ blocks | At 30 blocks or farther, the multiplier doubles the final damage for both body shots and headshots at full mastery. Distance is measured separately for each enemy hit. |
| Charge | Normal loading speed, +75% damage | 2× loading speed, +150% damage | The three rounds load at 8/20/32 ticks, falling to 4/10/16 ticks. Damage applies to both the direct hit and the blast. |

A mastery bonus only counts while its skill is maxed. **Right-click** a skill to take one mastery
point back out of it. **Shift-click** fills that skill with as many unspent mastery points as it
can take. **Shift-right-click** refunds all mastery on that skill. Hover over the skill to see
the amount. These shortcuts leave regular skill levels and XP purchases unchanged.
When a regular level is available, Shift-click does nothing, including in creative.
Once the tree is maxed the Reset button becomes **Reset mastery**: it gives
every spent mastery point back and leaves the tree's levels alone. (On a tree that isn't maxed,
**Reset tree** gives back every spent point and every spent mastery point, kept for when the tree is
maxed again.)

### Commands

Operators can also hand points out (op level 2):

```
/jessemod skills list <player>
/jessemod skills points <players> add|set <amount>
/jessemod skills set <players> <skill> <level>    # ignores prerequisites, spends no points
/jessemod skills max <players>                    # every skill at max level (mastery kept)
/jessemod skills reset <players>                  # every spent point back, mastery points too
/jessemod skills mastery points <players> add|set <amount>
/jessemod skills mastery set <players> <skill> <level>   # clamped to the skill's mastery max
```

Spent and unspent points together cap at 52 ability points and 925 mastery points. Skill ids: `core_speed`, `core_energy`,
`core_energy_regen`, `core_health`, `core_mastery`, `evade`, `evade_mastery`, `projectile_slow`,
`shield`, `defensive_mastery`, `weapon_forms`, `weapon_ammo`, `weapon_damage`, `weapon_cooling`,
`weapon_ultimate`, `seize`, `launch_efficiency`, `launch_projectiles`, `launch_power`,
`launch_mastery`. Unlocks from before the skill tree are not carried over: players start with an empty tree.

Losing a skill while it's in use (a reset, or the `set` command) makes the power stop, with a refund:
the Shield drops (full energy back), held Launch objects fly home (energy back), the weapon switches
to Grip, a dash or parry ends (energy back), seized allies nearby vanish (energy back), and
levitation ends. A smaller ammo or energy pool clamps what you have.

## How it works

**Ammo (Service Weapon)**: one shared pool of 100 (more with Extended Magazine). Each form spends it
differently (Grip 8, Shatter 25, Spin 3.2/shot, Pierce 50, Charge 33.3/round). It refills on its own
about a second after you stop firing. Emptying it **overheats** the weapon: you can't
fire again until it refills to full (Cooling 3 removes this).

**HUD**:
- **Ammo** is a segmented half-ring hugging the bottom of the crosshair, with one segment per
  shot a full magazine gives in the current form (Grip 13, Shatter 4, Spin 32, Pierce 2,
  Charge 3 with the base magazine). Lit segments are exactly the shots you can fire right now; the
  next segment fills dimly as ammo regenerates. While overheated the ring refills in red and
  "OVERHEATED" shows above the crosshair. With more than 48 shots per magazine (Spin with its
  mastery) the ring becomes one continuous gauge.
- **Charge-up** (Pierce / Charge) is a thin arc just outside the ring, one stage per Charge round.
  A stage turns white only when releasing would really fire it (enough ammo, not overheated,
  previous shot's recovery over).
- **Energy** is a bar across the top-centre half of the screen, like a boss bar, with a notch every
  10 energy (a bigger pool just has more notches); it moves below any vanilla boss bars. Levitation time left is shown just under it.
- **Shield**: by default the blue shield bar and remaining durability take the place of the XP
  bar and level. Move the shield bar clear of the hotbar to keep the vanilla bar visible.
  The durability number follows the shield bar until moved separately. Moving it clear of the
  XP level lets you see both numbers. In first person the screen edges glow
  blue; in third person, and for everyone else, you're inside a glowing hex bubble. Hits flash
  the bubble and the bar; under a quarter left the bar pulses and the bubble flickers.
- **Inventory Launch preview** appears while holding Sneak if you can grab another item.
  It shows the Launch key, item icon, name, stack count, and offhand or hotbar slot.
  Each grab uses one item in survival. The server checks the slot again on pickup.
- **Parry** shows a shrinking mint arc above the crosshair when the server accepts
  Sneak + Evade, even empty-handed. The arc turns gold on the first block and disappears
  when the window ends. Its duration follows the server setting. Changing dimensions
  keeps the remaining time and colour of an active parry. The window counts down during
  dimension loading and pauses when the game is paused.

### Edit HUD

Press **`K` → Edit HUD** in a world. The editor uses sample values for active and inactive
abilities. The Grip ring shows your current ammo. Select Overheat to preview the normal
warning, or Parry to see the arc and warning together. The preview adapts to the selected
element, including the form wheel and shield glow.
You can move and resize energy, levitation, ammo, charge, overheat, parry, Launch prompts,
inventory preview, Seize, the form wheel, the shield bar, its durability number, and the
first-person shield glow separately. The glow covers the screen at 100%, so shrink it before moving it.

| Control | Action |
|---|---|
| Click / drag | Click to select. Drag at least two GUI pixels to move an element |
| `<` / `>` buttons or `[` / `]` keys | Cycle through elements, including overlapping arcs and the form wheel |
| Arrow keys | Move one GUI pixel, or ten with Shift |
| Scroll or type `-` / `+` | Resize in 5% steps from 50% to 200% (glow up to 100%). `=` also increases size |
| Reset / Reset all | Restore the selected element or the entire layout to defaults |
| Save / Esc | Apply the layout or discard unsaved changes |

The help panel shows **Auto position** or **Custom position** for the selection.
Selecting or scaling an automatic element keeps it automatic. When the window or GUI scale
changes, a moved element near a screen edge keeps its outer margin in GUI pixels. Interior
positions scale proportionally. The horizontal and vertical positions adjust independently.
Legacy layouts without a saved window size stay proportional until you move a widget.
Automatic prompts use the full width of the text and icons to avoid nearby indicators above
the crosshair. They shrink to fit tight gaps without changing your saved scale. Reset restores
automatic placement and size, including boss-bar avoidance for energy.
The layout lives in `config/jessemod-hud.json` on your client and works without Mod Menu or Cloth Config.
Server settings do not overwrite it.

### Combat mechanics

**Energy (abilities)**: 100 (more with Reservoir and Core Mastery), refills about 1.5 s after the
last use. Launch 30 (refunded if you cancel), Seize 40, Evade 20 (a parry: 10, plus 10 more if it
blocks a hit), Shield 30 (partly refunded if you lower it yourself). Levitate is free. Efficient
Launch and Light Step lower their costs.

| Form | Damage | Behaviour |
|---|---|---|
| Grip | 6 | Accurate semi-auto hitscan (~30 dmg/s held) |
| Shatter | 8 × 4 | Close-range pellet blast, summed per target. One shell a second. One-shots a zombie at ~3 m; falls off past 4 m to 20% at its 16-block range (no one-shot at 10 m) |
| Spin | 1.5 | Full-auto while held. Lowest damage per hit and per second (~15 dmg/s) |
| Pierce | 24 | Charge ~1 s. 2 shots per full magazine. One-shots a zombie, passes through enemies and up to 3 blocks of cover, no falloff |
| Charge | 10 + blast | Each ~0.6 s of charge loads a homing explosive round (max 3). 3 rounds per magazine, so one fully charged shot uses all your ammo. The blast grows with the charge: **3 / 7 / 11-block radius** when you fire 1 / 2 / 3 rounds (every round of a full shot blasts 11 blocks). Blast damage 24 at the centre, down to 6 at the edge, less through cover. A round detonates on the first thing it touches: a solid block, a mob or player, or an object like an armor stand, boat, minecart or another player's Launch object (it flies through your own). It never ricochets, and blasts don't push other rounds. Never breaks blocks or hurts you, your allies or dropped loot |

**Headshots**: Grip, Shatter, Spin and Pierce add **50% of base damage** by default when the shot
lands at head height (from a little below the eyes to the top of the hitbox). Shatter counts it per pellet, so
only the pellets that hit the head get the bonus. You hear a "ding" and see sparks at the head.
Charge rounds explode, so they never headshot.

**Shot visuals**: each form looks different. Grip leaves electric sparks, Shatter a spray of embers
(and a puff at the muzzle), Spin a thin gold tracer, Pierce a white beam that ends in blue soul fire.
Charge rounds draw a thick fiery line that stays visible all the way from the gun until the round
detonates.

**Launch**: launchable blocks are solid, breakable, non-container blocks (obsidian yes;
bedrock, chests and doors no). The same rule applies to blocks taken from your inventory. If the
crosshair isn't on one, the nearest exposed block near where you look is picked.

- **Projectiles** (with Catch): any projectile in the `launchable_projectiles` tag (an arrow stuck in
  the ground, or anything still flying) within 30° of the crosshair or 4 blocks of you is grabbed
  before mobs and blocks. They deal 18 (+15 / 30 / 45% from Catch); fireballs don't explode.
  A **trident** (thrown or stuck, also a Loyalty one flying home) is the same: it hits for 18 and then drops as
  that exact trident item where it hit (enchantments, durability and name kept); a **Loyalty** trident flies back
  to you instead, like after a normal throw. Catching it ends its Loyalty return to its old thrower, so it never
  comes back twice; a Drowned's or creative-thrown trident has no item to drop. A throw that would fly out of the
  area the game is simulating around players ends there (the trident drops, TNT goes off).
- **Lit TNT** (with Catch, same reach as projectiles): its fuse **stops** the moment you catch it, so you can hold
  it as long as you like. Launch throws it like a projectile and it **explodes where it hits**. Cancel Launch
  extinguishes it: it flies back to where you caught it and is placed as unlit TNT (or a spot above, never next to
  redstone power; if there's no room it drops as a TNT item). Dying, logging out or changing dimension while holding
  it does the same.
- **Unlit TNT** (a TNT block picked out of the world, or Sneak + Launch with TNT in the offhand / hotbar) also
  explodes where a throw ends instead of shattering, and also aims at the crosshair. Cancelled, it comes back like
  any block (placed back, or back into your inventory) and never explodes.
- **TNT blast** (lit or unlit, whenever a thrown TNT's flight ends: a hit, a wall, out of range): the same as **one
  Charge round's** blast, 24 damage at the centre falling to a quarter at the edge of a 3-block radius (6 with the
  Charge ultimate), scaled by your Charge damage bonuses. It **never breaks blocks or starts fires**, whatever the
  gamerules say, and spares you and your seized mobs. It replaces the impact hit (no Launch damage, no collateral).
- **Collateral:** projectiles and dense objects keep going through their target: mobs up to 4 blocks
  behind it, along the flight line, take 75% of the hit. Walls stop them.
- **From the inventory** (Sneak + Launch): the block or arrow is used up when thrown (cancelling gives it
  back). In creative nothing is used up. Arrows count as projectiles (18 damage, collateral, Catch bonus).
- **Aim:** with a glowing mob, everything homes in on it. With none, projectiles fly in a straight line
  to the point under the crosshair (no gravity, no drop); blocks and bodies go straight ahead.

- **Mobs** (with Launch Mastery) can be picked up at 25% health or less by default. Each mastery point
  raises that threshold by 0.5 percentage points, reaching 50% at 50 points. The Wither and Ender Dragon are immune.
  Picking up a mob **kills it**, awards you the normal loot and XP, and lets you throw its body.
  Cancelling makes the body vanish.
- **Damage:** ordinary blocks 9 to 15 (harder blocks hit harder), ordinary bodies 12, projectiles 18,
  and **dense** objects 24 with extra knockback. Dense means anything in the `jessemod:dense_launchables`
  tag: obsidian, anvils, iron/gold/netherite blocks, ancient debris... and ravagers,
  endermen, iron golems, wardens, hoglins, zoglins. Edit
  `data/jessemod/tags/{block,entity_type}/dense_launchables.json` (or use a data pack) to change the lists.
- **Multiple objects** (with Launch Mastery): hold up to 3 (each costs 30 energy). On throw, every aimed-at mob
  glows. One target takes everything; with several targets the objects are paired
  left-to-right on screen (3 targets = one each, 2 targets = 2 + 1), so their paths don't cross.
- **Double hits** gain 2% chance per Launch Mastery point. Each object rolls independently when thrown.
  At 25 points, three objects hitting one enemy make three separate 50% rolls. At 50 points, all three
  hit twice for six full hits. A successful roll also repeats that object's collateral or TNT blast
  damage, with a single explosion and a single item consumed.

**Seize**: works on goal-driven hostile mobs (zombies, skeletons, spiders...) at ≤10 / 20 / 30% health
(Seize skill level).
Bosses, wardens and brain-driven mobs (piglins, hoglins, breezes) resist. Seized mobs heal,
**glow blue**, follow you, attack hostile mobs and whatever hurts you or you hit, and never target you.
You can still hurt your own seized mobs with aimed hits (shots, a Charge round's direct hit, thrown objects,
melee); they don't turn on you, and they're never a lock-on target. Area damage (Charge blasts, Ground Slam,
Launch's pass-through hits) still spares them.
Up to 3 at once. They stay loyal across world reloads.

The control doesn't last: **out of combat** (no target, and nothing hit or was hit for 5 s) a seized mob
fades, losing 2.5% of its max health per second, so it dies after about 40 s of calm. Fighting pauses the fade.

**Shield**: each hit takes its full damage off the durability, before armour and enchantments, and
the usual half-second hurt cooldown still applies (standing in lava drains it at 8 per second, not
every tick). A parry blocks a hit first, so parrying under the shield costs it nothing.

## Settings

Most numbers can be changed in-game: **Mods → Take Control → Config** (needs
[Mod Menu](https://github.com/TerraformersMC/ModMenu) and Cloth Config). This covers per-form
ammo cost and damage, the headshot multiplier, Charge blast radius and damage, regen speeds, aiming, ability costs and damage,
Launch / Seize limits, projectile and collateral damage, the seized-mob fade rate,
the parry window, Shield cost, and Levitate height / hover time / fall speed. Evade distance, Shield
durability and the Seize health threshold come from the skill tree instead. Every field has a tooltip and a
Reset button. Values are saved to `config/jessemod.json`, which you can also edit by hand
(dedicated servers read it too).

- In singleplayer, saved changes apply immediately.
- On a multiplayer server, the **server's** settings are used while you're connected (they're sent
  to you on join, so the HUD matches); your own file is used again after you disconnect.

Code defaults live in `power/PowerConfig.java` and `power/WeaponForm.java`.

## Development

Requires JDK 25 (`~/.jdks/temurin-25.0.5.1` works).

```
./gradlew build               # mod jar -> build/libs/take-control-1.0.0.jar
./gradlew runClient           # play in a dev client
./gradlew runClientGameTest   # automated in-game test of every power (src/gametest)
```

### Code map

| Package | Contents |
|---|---|
| `power` | `PowerConfig` (tuning), `PowerState`/`PowerManager` (ammo, energy, tick, sync), `WeaponForm`, `Hitscan`, `Targeting` |
| `item` | `ServiceWeaponItem` (form switching, shot counts), `WeaponFiring` (firing for every form) |
| `skill` | `SkillNode` / `SkillBranch` (the tree), `SkillData` (a player's levels + points), `SkillTree` (every number, per-player queries), `SkillManager` (spending, reset, attribute bonuses) |
| `command` | `/jessemod skills` |
| `ability` | `LaunchAbility`, `SeizeAbility`, `EvadeAbility`, `LevitateAbility`, `GroundSlamAbility`, `ShieldAbility`, `ProjectileSlow` (server side) |
| `entity` | `LaunchedBlockEntity`, `ChargeRoundEntity`, `ai/SeizedGoals` |
| `network` | Payloads: keybind and mastery requests client→server, power sync and parry timing server→client |
| `mixin` | Goal-selector access, seized-mob loyalty, levitation gravity/air control, anti-fly-kick, no item use under the shield |
| `client` | Keybinds, `ClientAbilityController` (targeting, highlights, Launch input), `ClientWeaponController` (trigger), `ClientLevitation` (levitation phases + physics), `PowerHud` (rings, bars, prompts), `HudLayout` and `HudEditorScreen` (local HUD customization), Launch object renderer, `ClientFormWheel` (hold-to-pick form wheel), `ShieldClient` (shield bar, edge glow) + shield bubble renderer, `SkillTreeScreen`, input/mouse/glow/FOV/boss-bar mixins |

The server checks every action itself: the client only sends what was pressed and
what it was aiming at, and the server re-checks range, energy, ammo and line of sight.
