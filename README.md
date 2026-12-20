# MineFantasy II Unofficial

[![Build](https://github.com/Sirse/MineFantasyII-Cont/actions/workflows/gradle.yml/badge.svg)](https://github.com/Sirse/MineFantasyII-Cont/actions/workflows/gradle.yml)
[![Release](https://img.shields.io/github/v/release/Sirse/MineFantasyII-Cont)](https://github.com/Sirse/MineFantasyII-Cont/releases)
[![Discord](https://img.shields.io/discord/641763021672284170?label=Discord)](https://discord.gg/HKxJyjm9Un)

MineFantasy II brings medieval crafting, metallurgy, archery and character progression to Minecraft 1.7.10. Heat metal in a forge, work it on an anvil and assemble weapons from individual parts. The Research Book explains progression and unlocks.

This community continuation of the mod by Anonymous Productions focuses on compatibility, stability and performance.

## Install

1. Back up your world and configuration before upgrading. Use Minecraft **1.7.10** with Forge **10.13.4.1614** and **Java 8**.
2. Install [UniMixins for 1.7.10](https://github.com/LegacyModdingMC/UniMixins/releases). The development build uses 0.3.2. Check whether your pack already supplies it.
3. Download **`MineFantasyII-<version>.jar`** from [Releases](https://github.com/Sirse/MineFantasyII-Cont/releases). Put the mod and UniMixins in the instance's `mods/` directory on the client and dedicated server. Remove older copies of MineFantasy II.
4. Launch once to generate `config/MineFantasyII/`. Keep gameplay settings consistent across the pack. Start with `Crafting.cfg`, `Hardcore.cfg` and `Integration.cfg` when troubleshooting recipe differences.

The `-dev`, `-sources` and `-javadoc` archives are for developers. For releases with `SHA256SUMS`, compare the hash beside your filename with `sha256sum <file>` or PowerShell's `Get-FileHash <file>`.

## Optional integrations

| Mods | What they add |
| --- | --- |
| Not Enough Items, Waila | Recipe lookup and block information |
| CraftTweaker | Scripted recipe changes |
| Backhand, Battlegear2 for Backhand | Offhand weapons and combat support |
| Thaumcraft and Baubles | Thaumcraft compatibility |
| Et Futurum Requiem | Registration of compatible items and blocks |
| EnviroMine Continuation, Serene Seasons | Climate inputs for temperature calculations |

Check each optional mod's own dependencies. [The version catalog](gradle/libs.versions.toml) lists the versions used for development. [Testing instructions](CONTRIBUTING.md#testing) describe which integrations run on the test server.

## Project

- [Build, test and contribute](CONTRIBUTING.md) · [Releases](https://github.com/Sirse/MineFantasyII-Cont/releases) · [Release guide](RELEASING.md)
- [Report an issue](https://github.com/Sirse/MineFantasyII-Cont/issues) · [Discord](https://discord.gg/HKxJyjm9Un) · [Original forum thread](https://minecraftforum.net/forums/mapping-and-modding-java-edition/minecraft-mods/wip-mods/2467203-minefantasy2-alpha)
- [GNU General Public License v3](LICENSE)
