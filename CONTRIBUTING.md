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
