# Contributing to MineFantasy II

## Report a problem

Include the mod version, Minecraft and Forge versions, Java version, relevant mods, configuration changes and steps to reproduce. Describe expected and actual results. For automation, include the side, slots and item counts. Attach the relevant log or crash report after removing personal information. For a regression, mention the last version that worked.

## Build locally

Use a **JDK 25** to run Gradle and a **Java 8 JDK** for Minecraft and the bytecode target. Gradle can provision missing toolchains. Use the checked-in wrapper. The first run downloads Forge, mappings, tools and mod dependencies.

```sh
./gradlew --version
./gradlew setupCIWorkspace
./gradlew build gameTestClasses
```

In PowerShell use `./gradlew.bat`. The installable file is `build/libs/MineFantasyII-<version>.jar`. Launch a development client with `./gradlew runClient`. Development files live under `run/`.

## Testing

Read the [Minecraft EULA](https://aka.ms/MinecraftEULA) before running a server. If you accept it, create `run/eula.txt` containing `eula=true`.

**Each CI-mode run recreates `run/horizonqa/`.** Keep valuable worlds outside that directory.

```sh
./gradlew spotlessCheck
./gradlew compileJava gameTestClasses
./gradlew runServer -PgameTests
```

For a quick check, append `-PgameTestSelection=minefantasy2:AmmoLoadingTest` to the server command. The latest result is in `build/horizonqa/horizonqa-result.json`. Check the report for failures, timeouts and skipped integrations. A server that exits before producing a fresh report fails the task.

To run just the balance tests and export standard equipment, use `./gradlew runServer -PgameTests -PexportBalance`.
This selects `minefantasy2:BalanceTest` and publishes all six CSVs together in a new `build/balance/run-<uuid>`
directory on success. Gradle prints the directory path. Failed runs may leave a `.pending-*` directory.
Normal test runs skip the export.
All use semicolons and decimal commas. Each row of `standard.csv` pairs a new weapon with a full suit of the same metal.
Attack is the attribute bonus. Absorption is the sum of Forge armour fractions for a hit of 20, while the magic
multiplier is the fraction remaining after elemental resistance. Compare runs with the same mods and settings.

`materials.csv` lists registered materials. For metals, ingots, heat profiles and matching bar sources
are counts of Ore Dictionary entries. Hammer and pick levels come from matching anvil recipes with
a supplied bar and oak. Sword requirements are checked for a novice with a steel hammer and anvil.
Weak tiers incur penalties. An unknown research key passes the check. Matching recipes does not
prove that the player can obtain the ingredients or reach working heat in survival.

`density.csv` repeats the four stamina scenarios for Void, Titanium, Mithril, Mithium and Ender at
15 temporary densities. Filter by scenario, wood, weapon and suit before comparing rows. Density
applies to the varied material only. Speed delta is the raw armour modifier in percentage points.
Full hits and refill ticks are estimates from capacity, hit cost, idle delay and regeneration.
Bonus per stamina uses the attack attribute, before target defences.

In `stamina.csv`, filter `bare` or `fixed_armour` (Steel plate) to compare weapons, `fixed_weapon` (Steel sword
with OakWood) to compare suits, or `matched` to reproduce the standard combinations. Hold weapon type and wood
constant when comparing metals. `hit_current` is the in-game cost on level ground with an empty offhand.
For each weapon type and suit, the reference is the same weapon made of Steel with OakWood. The ratio of
held-item decay modifiers gives the relative weight including the haft. The export checks `hit_current`
against `hit_linear`, the measured reference cost multiplied by this ratio once.
Jump, sprint and idle regeneration are measured in-game. Regeneration excludes the wait after attacking.

`modes.csv` repeats each loadout in four modes. `current` measures live costs. `weight` uses the linear check
above. `decay` projects the unnormalized C for hits, standing jumps and sprint. Players now use 0.5 times C.
`both` combines the projections. Climbing, regeneration and the post-hit delay stay as measured.
Full hits and jumps count fully affordable actions without recovery. Sprint seconds assume uninterrupted drain.
Refill ticks estimate the delay plus whole regeneration ticks to replace one hit from full stamina.
Blank durations or counts indicate zero drain or unavailable regeneration.

Filter `control` for a Void sword with OakWood in Steel plate. With difficulty scaling off, vary Decay Modifier,
Weight Modifier and Bulk Regen Modifier one at a time for a novice, Fitness, and Fitness with Armour Pro.
`climb_mod` is the climbing pick's cost multiplier. The test restores server settings after the sweep.
Weight Modifier scales the mass penalty above 10 kg. Armour Pro halves that penalty, including when climbing.

`difficulty.csv` measures a novice with a Steel sword, OakWood haft and Steel plate on each difficulty with
scaling enabled. `player_decay` excludes equipment and should match both `half_c` and `scaled_linear`.
Normal costs 0.25 times Decay Modifier before perks and equipment. Peaceful, Easy and Hard use 50%, 75%
and 125% of Normal respectively. With scaling disabled, all difficulties use Normal.

The default development server includes NEI, Waila, Backhand, Battlegear, Thaumcraft, Baubles, CraftTweaker and Horizon-QA. EnviroMine, Serene Seasons and Et Futurum are compile-only by default. To run the Et Futurum registration test separately, use

```sh
./gradlew runServer -PgameTests -PtestEtFuturum -PgameTestSelection=minefantasy2:EtFuturumInstalledTest
```

To reproduce all CI server checks, use Bash and Python 3 from the repository root.

```sh
bash .github/scripts/test-server.sh
```

The script saves each report under `build/ci-reports/`, runs the installed Et Futurum check and temporarily flips recipe settings for `PerSourceTest`. It restores the three configuration files on exit. Start with default recipe settings. The script fails if a configuration file stays unchanged.

For changes to rendering, input or GUI behaviour, also test the affected action in a client. For inventory fixes, add a game test that exercises the actual action and covers both a valid operation and the failure. Check retries, cancellation and chunk reloads when they affect the outcome.

## Where to make changes

Paths below are relative to [the main package](src/main/java/minefantasy/mf2).

| Area | Starting point |
| --- | --- |
| Recipes | `api/crafting/MFRecipes` registers recipe types. `api/recipe/CraftPlan` checks inputs and outputs. |
| Stations | `block/tileentity/TileEntityStation` handles inventory changes. `TileEntityAssemblyBench` shares progress and payment for bomb and crossbow assembly. `GridProject` tracks work tied to the crafting grid. |
| Transfers | `container/ContainerMF` handles clicks. `api/helpers/SafeStacks`, `Drops` and `block/tileentity/StationReturns` handle stacks and returns. |
| Networking | `network/packet/PacketHandlerMF` and the individual handlers. Validate the server's current state before changing it. |
| Optional mods | `integration/`. Keep optional classes out of paths that run without the mod. |
| Regression tests | [Game tests](src/gameTest/java/minefantasy/mf2) mirror the main packages. |

The server owns inventory, skill and world changes. Check permissions at every affected coordinate and honor canceled Forge events. Save persistent changes even when the client already shows them. Keep recipe IDs stable. For an intentional ID change, review the diff of the snapshot produced by `./gradlew runServer -PgameTests -PupdateRecipeIds`.

## Submit a change

Keep each commit focused and use a short imperative subject. Run `./gradlew spotlessApply` if needed and review the diff for unrelated formatting. Include the commands you ran, outcomes, remaining skips and any save or configuration migration in the pull request. See [the release guide](RELEASING.md) for dependency updates.
