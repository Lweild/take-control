# Take Control · Gameplay test plan

Minecraft 26.2 · 15 December 2026 · **All cases await testing**

Start with **BUG-25 through BUG-27** on the installed build. Keep the same world setup and repeat
on the candidate build. For the four feature requests, record **Unavailable** if the installed
build lacks the feature. Judge the candidate against the acceptance criteria below.

## Prepare one repeatable world

1. Use a disposable Superflat world in Survival with cheats on. Choose Easy for damage checks.
   Clear a flat lane at least 110 blocks long. Keep the TNT test away from the other fixtures.
2. Use a fresh character with default tuning. Run these commands individually, then save a copy
   of the world for each build. Start with zero mastery spent and 21 points available so you
   can test the 20-point cap.

   ```text
   /jessemod skills max @s
   /jessemod skills mastery points @s set 21
   /give @s jessemod:service_weapon 1
   ```

3. Check Controls for Launch (`R`), Cancel Launch (`V`), Ground Slam (`C`), the form wheel and
   the skill tree. Resolve any Zoomify conflict with `C` for the run. Restore bindings afterward.
4. Start each trial with full energy and ammo, no active shield or parry, and no recent damage.
   Record the build, tuning changes and whether you used singleplayer or a server. Capture short
   clips with coordinates and health visible. Use a second player for controlled hits and throws
   where available. Mark missing evidence **Blocked**.

## Reproduce the reported bugs

### BUG-25 · Charge bounces on contact

**Try.** Face a wide, flat wall squarely with no nearby mobs. Mark positions 3, 4.5 and 6 blocks
from its face. At 4.5 blocks, fire 10 single-round shots and 10 full three-round volleys.
Repeat at the other marks, then try a shallow angle, a block edge and a stationary mob.
Allow the trails to clear between attempts.

**Pass.** Each round that touches a solid surface or valid target detonates once at first contact.
No round rebounds, passes through the contact point or leaves a returning trail. Record visual
reversals separately from a blast appearing in the wrong place.

**Why these marks matter.** For a straight shot, 4.5 blocks from the wall targets about three
flight ticks with the current muzzle offset and speed. Record **flight tick** and **rounds loaded**
separately. A clip alone may leave the exact tick unknown.

### BUG-26 · Damage moves the player vertically during Levitate

**Try.** Double-press Jump, hold briefly and release to hover. Record two seconds without a hit
to establish a stable Y. Repeat at the same height and take a horizontal hit from a second player
or an arrow from a dispenser. Release all movement keys. Capture Y immediately before the hit,
the highest and lowest Y over the next second, and health. Get three confirmed hits in separate
hovers. Then move sideways during a fourth hover and repeat.

**Pass.** Health drops and hover continues at the original Y throughout the hit. Even a brief
vertical bounce that corrects itself fails. Horizontal displacement alone is outside this bug.
Confirm Jump still starts descent and the hover timer still expires normally.

### BUG-27 · Ground Slam landing protection

**Try.** Have a second player land a normal hit while you stand on a marked tile. Verify health
loss, then wait for damage immunity to expire. Hover above the tile, aim down and press `C`.
Have the helper time the same hit to the landing. Repeat with a projectile. Record contact,
the shockwave and health together. Take another ordinary hit after returning to normal play.

**Pass.** A confirmed hit at touchdown causes no health loss. The slam still produces one blast,
spends energy once and deals no fall damage. Ordinary hits can damage the player again afterward.
A missed swing, attacker knocked out of reach or uncertain timing is **inconclusive**. Use the
server check below to resolve it. No extra duration after touchdown is assumed.

## Verify the requested features

### F1 · Catch a thrown trident

Have a helper throw a plain trident past you. With the Service Weapon selected, track the outline
and press `R` while it is airborne. Hold for a moment, aim at a target and press `R` again.
Repeat with `V` instead. Count tridents in both inventories and the world before and after.

**Pass.** One incoming trident becomes one held object. The original stops moving independently.
Relaunch produces one outgoing trident and one impact on the intended target. Cancel clears the
held slot without an attack or duplication. Record where the trident goes after cancel.

### F2 · Catch, launch or extinguish primed TNT

In a clear area of the test world, use `/summon minecraft:tnt ~3 ~ ~` once without catching it.
Time the fuse. Use a fresh summon for each row. After a successful catch, keep holding for at
least twice the observed fuse duration with the game running.

| Trial | Action | Pass condition |
|---|---|---|
| Launch | Catch with `R`, wait, aim at a distant marked spot and press `R` again | No blast on pickup or while held. Exactly one blast follows launch. Record its location and timing. |
| Put back | Catch, wait, press `V` and watch for another full fuse duration | One unlit TNT block returns. No active fuse, delayed explosion or duplicate remains. |
| Late catch | Catch near the end of the fuse and cancel | Once the catch succeeds, the original fuse cannot detonate the held or returned TNT. |

**Catch lock check for F1 and F2.** Run `/jessemod skills set @s launch_projectiles 0` and repeat
both pickup attempts. Neither object should be caught. A normal block selected behind it does
not count as a catch. Restore with `/jessemod skills set @s launch_projectiles 3` and confirm a
normal arrow can still be caught and thrown.

### F3 · Offensive Mastery increases Ground Slam range and radius

Spend points through the skill tree. Each point adds **5% of both base values**. Use the same
takeoff mark, hover height and aim direction for every row.

| Spent | Unspent | Bonus | Aim range (blocks) | Blast radius (blocks) |
|---:|---:|---:|---:|---:|
| 0 | 21 | 0% | 48 | 4 |
| 1 | 20 | 5% | 50.4 | 4.2 |
| 10 | 11 | 50% | 72 | 6 |
| 19 | 2 | 95% | 93.6 | 7.8 |
| 20 | 1 | 100% | 96 | 8 |
| Attempt 21 | 1 | 100% | 96 | 8 |

- **Distance.** Aim slightly below the horizon at ground beyond the cap. Compare the orange
  ring, landing and blast centre. Range is measured along the aim line, so the horizontal
  distance can be shorter. As a practical check, aim at a tile 65 blocks ahead from a low
  hover. At zero points the ring falls short. At 10 and 20 points the slam reaches the tile.
- **Radius.** Slam straight down onto a marked tile with stationary exposed targets on opposite
  sides, one half a block inside and one half a block outside the expected radius. Only the
  inside target takes damage. Repeat with a solid wall shielding the inside target.
- **Persistence.** Reopen the tree and rejoin at 20 points. Check the cap and both bonuses.
  Refund one point, then refund the rest. Verify the 19 and 0 rows, including the preview.
  Bulk spending from zero must leave one point. Regular skill levels must stay unchanged.

### F4 · Stasis Field covers a 10-block sphere

Use fresh arrows from a dispenser for each trial. Compare the same paths at
`/jessemod skills set @s projectile_slow 0` and then `/jessemod skills set @s projectile_slow 3`.
Keep mastery at zero. For side passes, mark the closest approach to the middle of the player.

| Path | Expected at level 3 |
|---|---|
| Incoming from outside the field | Slows on entering the sphere |
| Sideways pass 9 blocks away, including behind the player | Slows even though it would miss |
| Starts 5 blocks away and travels away from the player | Slows while inside |
| Entire path stays 11 blocks away | No slowdown |
| Player’s own shot or a seized ally’s shot | No slowdown |

**Pass.** Eligible shots lose 60% of speed once. Remaining inside the field does not compound
the effect. Check that arrows still deal their normal damage. Use the precision checks below
for the exact boundary and speed ratios.

## Precision checks for a future Fabric test run

These are proposed assertions. Existing tests alone cannot establish every result above.
Use independent fixtures and set skill levels explicitly in each case.

| Case | Evidence to collect |
|---|---|
| BUG-25 | Force first contact on flight ticks 2, 3 and 4. Correlate each server round ID, contact position, single detonation and removal with the client trail. |
| BUG-26 | Sample client and server Y each tick from before damage through 20 ticks after. Compare against an undamaged hover and log the largest excursion. |
| BUG-27 | On separate runs, apply non-fall damage on the server landing tick before and after impact resolution. Verify contact and health, using a grounded control with no prior immunity. Log adjacent ticks to characterize the window. |
| F1–F2 | Verify held, launched and returned object counts. Repeat while holding across logout, dimension change and server shutdown. Check for duplicates, orphaned entities and delayed blasts. |
| F3 | Assert values in every row, compare the actual blast with the preview using the existing `slam` tolerance of less than 0.3 blocks, and check targets just inside and outside each radius. |
| F4 | Test closest distances 9.99, 10.00 and 10.01 blocks, including a crossing between ticks. Only the first two qualify. Compare velocity against an identical unmodified shot. Levels 1, 2 and 3 retain 80%, 60% and 40% respectively. |

## Run record

Record a result for every trial. Include failures per attempt, the first unexpected tick or
coordinate when known, and a clip or log reference. Keep unresolved timing checks open.

| Case | Installed build ______ | Candidate build ______ | Observations / evidence |
|---|---|---|---|
| BUG-25 · Charge | Not run | Not run | |
| BUG-26 · Hover | Not run | Not run | |
| BUG-27 · Landing | Not run | Not run | |
| F1 · Trident | Not run | Not run | |
| F2 · TNT | Not run | Not run | |
| F3 · Mastery | Not run | Not run | |
| F4 · Stasis | Not run | Not run | |
