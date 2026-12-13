# Glunch’s Teleportation Incident

Schedule a magical disaster on your Fabric server. A dark red 3D orb with luminous rings grows overhead, a crimson and green vortex spreads across the sky, and a pillar of blue light sweeps across the ground.

Anyone caught in the beam appears at a random location in your target area, **500 blocks above their height at contact**. The beam reaches deep caves and passes through roofs. Each player is moved once. Animals, vehicles, items and terrain stay where they are.

**Minecraft Java 26.2 · Server-side Fabric · Java 25**

Install the JAR on the server. Players can join without this mod or a resource pack. The required Fabric API modules are included.

## Start an incident

Server console or permission level 3 and above.

```text
/tpincident <x> <y> <z> <delay> <radius> <x1> <x2> <z1> <z2>
/tpincident -100 400 -50 5h 20 100 200 -100 -200
```

The example starts a five-hour countdown. The orb appears at −100, 400, −50. The beam expands to a radius of 20. Each player gets an independent destination between X=100 and 200 and Z=−200 and −100.

- Use `s`, `m`, `h` or `d` for seconds, minutes, hours or days.
- Enter the two X limits first, then the two Z limits. Use `1000 -1000 1000 -1000` for a square centered on the world origin.
- The orb and beam stay anchored to the same location as you fly around them.
- The sky effect grows to around twice the impact radius.
- Timers persist across restarts, and multiple incidents can coexist.
- Only the console receives confirmation. Players see the event unfold without chat announcements.
- Vanilla fall damage applies. A fall onto solid ground can be fatal.

The effects use vanilla displays. They have been tested with the default renderer and Complementary Unbound r5.10.1. Shaders can change brightness, fog and transparency.
