# Take Control · Manual test plan

**Fabulously Optimized (1) · Minecraft 26.2 · Take Control 1.0.0**

Allow **15–20 minutes** for the seven core checks, plus launch time. If you only have five minutes after setup, start with **01, 02 and 03**.

## Setup

1. **Protect your settings.** Use a duplicate of the profile if you want to keep your layout untouched. HUD settings apply to every world in that profile. If using the original, back up `config/jessemod-hud.json` while the game is closed if it exists.
2. **Launch from Modrinth.** Keep your usual mods enabled. Start windowed at GUI scale **3**, with shaders off and sound on. Confirm **Take Control** appears in the Mods list.
3. **Create a disposable singleplayer world.** Choose Superflat, Survival, Peaceful and cheats on. Stay in a clear area. The commands below change your character’s progression.
4. **Run each command separately in chat.** Use a fresh character so mastery starts at zero spent.

```text
/jessemod skills max @s
/jessemod skills mastery points @s set 12
/xp add @s 10 levels
/xp add @s 8 points
/give @s jessemod:service_weapon 1
/give @s minecraft:dirt 4
/give @s minecraft:cobblestone 1
```

5. **Arrange your inventory.** Select slot 3. Leave all other hotbar slots empty and wait for full energy.

| Offhand | Slot 3 | Slot 4 | Slot 5 |
|---|---|---|---|
| Cobblestone ×1 | Service Weapon | Empty | Dirt ×4 |

6. **Check your bindings.** These are the saved profile values. If you changed them, use the keys shown in Controls. Start with the default HUD. In a duplicate profile you can use **K → Edit HUD → Reset all → Save**.

| Action | Your controls |
|---|---|
| Skill tree and HUD editor | `K` → Edit HUD |
| Inventory Launch / Cancel | `Left Shift + R` / `V` |
| Parry / Shield | `Left Shift + Mouse 4` / `Mouse 5` |
| Form wheel | Hold `X` |
| Screenshot / Fullscreen | `F2` / `F11` |

## Core checks

### 01 · Inventory preview

**Try** Hold Left Shift. Tap R once, keep holding Shift and watch the preview. Release Shift, press V and wait for the block to return.

**Pass** The preview changes from **Cobblestone ×1 · Offhand** to **Dirt ×4 · Slot 5**. No blank icon or ×0 flashes. After cancel you have one cobblestone and four dirt in total. The returned block may go into your inventory.

### 02 · Parry timing and sound

**Try** Wait for full energy. Hold Left Shift and tap Mouse 4 twice quickly. Repeat once with an empty slot selected. Watch the upper arc and listen for the activation cue.

**Pass** One mint arc shrinks for about **1 second** on this profile. The second tap does not restart it. You stay in place, hear one activation and can see the arc even empty-handed. Gold requires a successful block.

### 03 · Mastery with your actual mouse

**Try** Press K. Hover **Vitality** in the top Core branch. Shift-left-click once, then right-click once, then Shift-right-click once. Pause after each click.

**Pass** The tooltip is legible. Each click causes exactly one change. Your XP and the 52 regular skill levels stay unchanged.

| After | Vitality mastery | Unspent mastery |
|---|---|---|
| Start | 0 | 12 |
| Shift-left-click | 10 | 2 |
| Right-click | 9 | 3 |
| Shift-right-click | 0 | 12 |

### 04 · HUD selection and cancel

**Try** Choose **Edit HUD → Reset all**. Click Energy with a slight hand wobble, then scroll one notch up. Select Shield glow with the arrow buttons, then click Energy again. Drag Energy clearly downward. Press Esc and reopen Edit HUD.

**Pass** Energy shows **Auto position** at 105% after scrolling. You can select it through the glow. Dragging changes it to **Custom position**. Esc discards the entire draft, including Reset all.

### 05 · Screen size and competing overlays

**Try** In Edit HUD, reset all. Drag the energy bar flush against the right edge about a quarter of the way down. Save. Switch between windowed and fullscreen, then try GUI scales 2 and 3. Look at a block while holding Shift. Hold X with slot 3 selected and move the mouse around the wheel.

**Pass** The energy bar stays against the right edge. The wheel follows the pointer without turning the camera. You can read the inventory text and distinguish the arcs with Jade and the minimap visible. Record any overlay collision and which mods were on screen.

### 06 · Shield and XP

**Try** Return to windowed mode and GUI scale 3. Without sneaking, press Mouse 5. Check the area above the hotbar, then lower the shield. In Edit HUD move **Shield bar** to the upper left with room above for the number. Leave Durability automatic. Save and raise the shield again.

**Pass** At first the shield replaces the XP bar. After the move you see the blue bar and **45** durability at full strength, plus the green XP bar and level **10** above the hotbar. Lowering the shield leaves XP visible.

### 07 · Restart and persistence

**Try** Lower the shield and press F2. Exit Minecraft completely. Relaunch the same Modrinth profile and reopen the test world. Repeat the shield check and inspect Vitality.

**Pass** The saved energy and shield positions match the screenshot at the same window size. Vitality has zero mastery and 12 points remain available. No duplicate HUD, stuck arc or lost settings.

## Optional checks

### 08 · Real parry feedback

**Try** In the test world only, switch to Easy. Allow one hostile mob to approach. Raise a full shield and parry just before contact. Check the shield value immediately before and after a confirmed block. Return to Peaceful.

**Pass** A successful parry turns the arc gold and plays the block cue without draining the shield for that hit. If you cannot confirm contact within the window, mark this blocked and retry later.

### 09 · Crowded screen and keyboard

**Try** At the largest usable GUI scale, open Edit HUD. Move Ammo ring a little right of center. Select Parry to preview the combined warning and prompts. Try typing `[`, `]`, `+` and `-` on your usual keyboard layout. Press Esc when done.

**Pass** Prompts clear the overheat label and upper arc. Text remains readable. Each bracket changes selection once and each scale key changes the size by 5 percentage points away from the limits.

### 10 · Pack compatibility

**Try** Check Controls for shared bindings. This profile assigns C to both Ground Slam and Zoomify, and G to Seize and Quick Actions. Try the actions in their normal contexts. If an unexpected action also fires, temporarily rebind one and repeat. Restore the original binding.

**Pass** Each input triggers only the intended action. A shared binding alone is not a failure. Record whether rebinding resolved the symptom. If you normally use shaders or a controller, repeat 02 and 05 with that setup.

### 11 · Multiplayer and latency

**Try** With access to a private test server running the same build, compare with a second player using a different HUD layout. Move one bar, save, reconnect and compare. Try inventory Launch and cancel with one block. Use the server’s configured parry duration.

**Pass** Each client retains its own layout. Once the server responds, inventory totals agree and the arc expires without restarting. Record ping and any persistent mismatch. Mark blocked if no server or second player is available.

## Finish and report

- **Record** Pass, Fail or Blocked per case. Leave unattempted checks as Not run. Complete the core run only when 01–07 pass. Record optional failures separately.
- **Capture** F2 for layout issues or a short clip for timing, audio and flicker. Include the test ID, expected and actual result, GUI scale, resolution, input device, and how often it happens. Check the profile’s `logs/latest.log` for errors before relaunching.
- **Restore** your original GUI scale, window mode and any bindings you changed. If using your original profile, restore your backed-up HUD file with Minecraft closed. If you started with defaults, use **Reset all → Save** to return to them.

## What automation already covers

The 20 Fabric client tests check gameplay state in a development client, including mastery balances, slot selection, HUD geometry, saved layouts and parry transfers. They capture screenshots and mute game audio. A person can judge readability, timing, sound and control feel. The full mod pack, a cold application restart and a real network session are additional environments this suite does not exercise.

Profile checked 14 December 2026. Deployed JAR SHA-256 starts with `4B67A1BEF1D296FC`. Manual results start unrecorded.
