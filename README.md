# Ballpark Weights

An addon for Create Aeronautics and Sable (NeoForge 1.21.1). Blocks from other mods usually have no weight set, so Sable
treats a cushion and a steel block as equally heavy. Ballpark Weights estimates the missing ones.

- An estimate comes from what the block seems to be made of (its sound and the tool that mines it), how much of the
  block space it fills, and whether it is hollow like a machine. It is rounded to the steps Sable itself uses:
  0.25, 0.5, 1, 2 or 4.
- A weight set by Sable, by the block's own mod or by a data pack is never changed.
- Blocks from Minecraft, Create and Create Aeronautics are left alone, because the authors of Sable looked after those.
- Install it on the server, or in your own game for single player.

Commands for operators:

- `/ballpark inspect`: weight of the block you look at, where that weight comes from, and the weights of a few
  well-known blocks to compare it with.
- `/ballpark report`: how many blocks of each mod were estimated.
- `/ballpark export`: writes all estimates as a data pack to the folder `ballpark-export`, to correct by hand.

`config/ballpark_weights.properties` lists mods and blocks to leave alone. Restart after changing it.

## Building

Needs Java 21.

- Everything: `./gradlew build` (on Windows: `gradlew.bat build`)
- One version: `./gradlew :neoforge-1.21.1:build`
- Finished files: `<version>/build/libs/`
