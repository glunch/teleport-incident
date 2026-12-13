# Glunch’s Teleportation Incident

**Minecraft Java 26.2 · Fabric · Server-side**  
[Русская инструкция](README.ru.md) · [Test and build notes](docs/testing.md)

An administrator calls a ringed red orb into the sky. As the timer runs down, a red and green vortex spreads behind it. A blue column drops from the orb, reaches underground and expands in a circle. Every player it reaches is scattered to a random point in a chosen rectangle, 500 blocks above their position at the moment of contact.

![The beam reaching the ground with Complementary Unbound](docs/images/unbound-beam.png)

## Install

Put `glunch-teleportation-incident-1.1.0+26.2.jar` in the server’s `mods/` folder and restart the server. Use Java 25 and Fabric Loader 0.19.3 or newer for Minecraft 26.2. The required Fabric API modules are bundled. An existing Fabric API installation can stay in place.

When upgrading from 1.0.0, replace the old JAR. Existing countdowns and coordinate order are preserved. Version 1.1.0 adds a three-dimensional orb with three solid rings and anchors the column to the strike coordinates during flight.

Players can connect without this mod or a resource pack. The mod sends only vanilla display packets. It registers no client content and makes no changes to the world’s sky, weather or terrain.

## Run an incident

The server console and administrators with Minecraft permission level 3 or 4 can run the command. The center belongs to the dimension the command runs in.

```text
/tpincident <x> <y> <z> <delay> <radius> <x1> <x2> <z1> <z2>
/tpincident -100 400 -50 5h 20 100 200 -100 -200
```

This example places an orb at **−100, 400, −50**. Five real hours later the column expands to a radius of 20 blocks. Each player lands in the air at a random X between 100 and 200 and Z between −200 and −100. A player hit at Y=64 appears at Y=564. A miner at Y=−40 appears at Y=460.

| Argument | Meaning |
| --- | --- |
| `x y z` | Exact orb center. Relative coordinates such as `~ 400 ~` work. |
| `delay` | A whole number followed by `s`, `m`, `h` or `d`. Use `0s` for an immediate strike. |
| `radius` | Positive radius in blocks. The vortex grows to approximately twice this radius. |
| `x1 x2 z1 z2` | Two X limits, then two Z limits. Reversed limits and commas are accepted. Equal endpoints fix that axis. |

For a square extending from −1000 to 1000 along both axes, use `1000 -1000 1000 -1000`. The sequence `1000 1000 -1000 -1000` gives one fixed point at X=1000, Z=−1000.

**Fall damage is enabled.** A normal Survival player can die on impact. Choose the destination rectangle inside your world border. Water, elytra, creative flight and other vanilla mechanics still work.

## What happens

- The strike descends over 8 game ticks, then expands for 60 ticks. At 20 TPS this takes roughly 3.4 seconds. The effects disappear after the final radius check.
- Only connected players at or below the orb in the same dimension are affected. Walls and roofs offer no protection. The edge counts. Operators and invisible players are included.
- Each incident can move a given UUID only once. Mounts and passengers stay behind. The incident does not move mobs or dropped items, break blocks or place a physical orb.
- Timers and hits are saved per dimension. Server downtime counts toward the deadline. If the deadline passes offline, the strike starts on the next world tick. A strike already in progress resumes from its saved tick.
- The mod logs the coordinates and delay in the server console. It sends no event announcements, command confirmations, titles, sounds or action bar messages. Minecraft’s syntax errors and ordinary death messages still follow the server’s settings.

## In-game comparison

Open [the interactive comparison](docs/compare.html) in a local browser after downloading this repository. Drag the divider to compare the two renderers.

These screenshots show the same viewpoints with the default renderer and Complementary Unbound r5.10.1. Open either image for full size.

| Default | Complementary Unbound |
| --- | --- |
| ![Orb](docs/images/default-orb.png) | ![Orb](docs/images/unbound-orb.png) |
| ![Orb from the side](docs/images/default-profile.png) | ![Orb from the side](docs/images/unbound-profile.png) |
| ![Orb from above](docs/images/default-overhead.png) | ![Orb from above](docs/images/unbound-overhead.png) |
| ![Storm](docs/images/default-storm.png) | ![Storm](docs/images/unbound-storm.png) |
| ![Beam](docs/images/default-beam.png) | ![Beam](docs/images/unbound-beam.png) |
| ![Orb at Y=400](docs/images/default-high.png) | ![Orb at Y=400](docs/images/unbound-high.png) |

Server-side displays approximate the sky effect. Shader lighting, fog, fonts, rendering distance and client-side entity culling can change the appearance. High-altitude effects can sometimes be visible over distant terrain because they use Minecraft’s unfogged display mode. The beam and hit calculation use the same world coordinates.

In our test, Complementary Unbound hid an orb at Y=400 at a view distance of 16 chunks. It was visible at 24 chunks from the same location at Y=126, 100 blocks horizontally from the center. Use a lower orb for short render distances. The mod never changes client settings.

## Build

Use JDK 25. Run `./gradlew build` on Linux or macOS, or `build.cmd` on Windows. The server JAR is copied to `dist/`. Tests and screenshots are excluded from the release JAR.
