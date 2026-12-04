# TerraForge

Literal planetary terraforming for **Minecraft 1.12.2**, built on
[Galacticraft 4](https://www.curseforge.com/minecraft/mc-mods/galacticraft-legacy) and
[Extra-Planets](https://www.curseforge.com/minecraft/mc-mods/extraplanets).

Galacticraft gives every world a fixed atmosphere: the Moon is airless, Mars is thin, Venus is
lethal, and nothing you build there ever changes that. TerraForge makes those properties
**persistent, per-planet state you can move**. Raise the pressure, warm the surface, restart the
core, and the consequences follow the chain all the way to the point where a player can take the
helmet off and breathe.

## Status

In development, milestone by milestone. See
[`Docs/REQUISITI-TERRAFORMING-MOD.md`](Docs/REQUISITI-TERRAFORMING-MOD.md) for the full
specification (Italian) and the roadmap.

| Milestone | What it adds | State |
|---|---|---|
| M0 | Workspace, dependencies, mod skeleton | done |
| M1 | Persistent per-planet state, phases, debug commands, celestial map panel | done |
| M2 | Dynamic breathability driven by the simulated atmosphere | next |

### What works today

- A `PlanetState` per celestial body — gases, temperature, magnetosphere, core activity, water and
  vegetation coverage — stored in that dimension's own save data and reread intact across restarts.
- Seven terraforming phases (F0 sterile → F6 self-sustaining), re-evaluated every simulation tick,
  with regression allowed until the planet passes the point of no return.
- `/terraforge <info|list|load|set|gas|phase|reset|reload|sync>` for testing in creative, at
  permission level 2.
- A read-only panel in Galacticraft's celestial map showing the selected planet's state.

## Configuration

| File | Holds |
|---|---|
| `config/terraforge/general.cfg` | simulation cadence, breathability and phase thresholds |
| `config/terraforge/planets.json` | starting parameters per celestial body — add bodies without recompiling |

## Building

Requires **JDK 25** for the Gradle daemon (the toolchain still targets Java 8 bytecode):

```bash
JAVA_HOME=/path/to/jdk-25 ./gradlew build
```

The jar lands in `build/libs/`. `runClient` / `runObfClient` and `runServer` / `runObfServer`
launch a development game with Galacticraft, Extra-Planets and the mod already installed; support
mods for those runs are declared as `runtimeOnly` in
[`gradle/scripts/dependencies.gradle`](gradle/scripts/dependencies.gradle), because the run
directory's `mods` folder is rebuilt from scratch on every launch.

## Dependencies

| Mod | Version |
|---|---|
| Forge | 14.23.5.2847 or newer |
| Galacticraft Legacy | 4.0.7 |
| Extra-Planets | 1.12.2-0.8.0 |
| MJRLegendsLib | 1.12.2-1.2.1 |

## Licence

BSD 3-Clause — see [`LICENSE`](LICENSE).

The workspace started from [CleanroomMC/ForgeDevEnv](https://github.com/CleanroomMC/TemplateDevEnv),
whose MIT notice is kept in [`LICENSE-TemplateDevEnv`](LICENSE-TemplateDevEnv). It runs on
**Gradle 9.7.0** + [RetroFuturaGradle](https://github.com/GTNewHorizons/RetroFuturaGradle) 2.0.3.
