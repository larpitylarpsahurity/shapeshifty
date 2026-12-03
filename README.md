# Shapeshifter (Fabric 1.21.11)

Kill a mob to unlock its form, then turn into it with a transformation animation, pick a variant, and use its abilities.

## Build

Needs JDK 21 and Gradle 8.14+ (or add a wrapper with `gradle wrapper`).

    gradle build

The jar ends up in `build/libs/shapeshifter-1.0.0.jar`. Put it in `mods/` together with Fabric API.

**Check `gradle.properties` first.** Loom 1.14 and loader 0.18.1 are confirmed for 1.21.11. The
`fabric_api_version` line is the one most likely to need a bump: open https://fabricmc.net/develop,
pick 1.21.11 and copy the Fabric API version it shows. 1.21.11 is the last version with Yarn
mappings, which this project uses.

## Playing

| Key | Action |
|-----|--------|
| M | Open the morph menu (pick mob, style, baby, Transform / Human form) |
| R | Use the active ability of your current form (8 second cooldown) |

* Kill any mob in survival to unlock it. Creative mode can use every form.
* Commands: `/shapeshift morph <mob> [style] [baby]`, `/shapeshift human`, `/shapeshift unlockall` (creative only).
* Dying returns you to human form; unlocked forms are kept.

## Animation

Old form spins and shrinks (40% of the 24 ticks), a spiral of sparks closes in and a smoke burst
covers the swap, then the new form grows in with an elastic overshoot while the spin unwinds.
Turning back to human plays the shrink plus particles (the player model itself cannot be scaled).

## Variants

Sheep (16 colours), rabbit, axolotl, llama / trader llama, parrot, slime and magma cube (3 sizes),
pufferfish (puff state), snow golem (pumpkin), and a baby toggle for every mob that has a baby form.
To add more, add one line to the static block in `Variants.java`.

## Abilities

Passive effects, flight and wall climbing live in `Abilities.java` (tables keyed by mob id).
Examples: flight for bat / allay / bee / parrot / phantom / vex / ghast / blaze, water breathing and
dolphin's grace for aquatic mobs, fire resistance for nether mobs, jump boost for rabbit / frog / goat,
wall climbing for spiders. Active (R): creeper explosion, enderman teleport, fire burst, ground slam,
ink cloud, venom, dash, heal. Every other mob uses "Surge" (speed + jump boost).

## Known limits

* Mobs do not get new attacks (no arrows, fireballs or spit yet), only the abilities above.
* Hostile mobs still attack you in mob form.
* Big mobs are scaled down to fit a 1.4 x 2.5 block hitbox.
