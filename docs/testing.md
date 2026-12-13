# Build and testing

## Building the server JAR

Use JDK 25. The wrapper uses Gradle 9.7.1 and Fabric Loom 1.18.4. It resolves Minecraft 26.2, Fabric Loader 0.19.5 and Fabric API 0.161.0+26.2.

| Platform | Release build | Server tests | Client tests |
| --- | --- | --- | --- |
| Linux or macOS | `./gradlew build` | `./gradlew runGametest` | `./gradlew runClientTest` |
| Windows | `build.cmd` | `build.cmd runGametest` | `build.cmd runClientTest` |

The Windows helper detects a sibling `tools/jdk-25*` folder or uses your configured Java. If the executable bit was lost while unpacking the ZIP, run `sh gradlew build` on Unix.

Upload the server JAR in `dist/` as the release. The server does not need any test code, images or optional test mods. The JAR includes Fabric API Base, Command API v2 and Lifecycle Events v1. The full Fabric API is also supported.

## Reproducing the checks

All tests create disposable worlds below `build/`. Keep live server data outside this folder.

- `runGametest` starts a dedicated GameTest server. The tests join server players through embedded network connections, run the Brigadier command, and inspect the packets. They also round-trip display metadata through the game's network codec. The report is written to `build/gametest/results.xml`.
- `runGametest -Pcompat` uses `build/compat/`. Place additional server mods in `build/compat/mods/`. The development runtime already supplies Fabric API. The VexBot test spawns and removes a bot called `IncidentBot` when VexBot is installed. EasyAuth tests set the authentication flag on the test accounts. They do not register real accounts.
- `runClientTest` opens the game and captures the incident at several distances and heights under `build/client-test/screenshots/`. It checks creation and removal of client displays, reconstructs the coordinates of the rendered geometry during a Creative flight test and records three actual arrivals from the same command. The golden blocks and survey lines in two screenshots are fixtures in the disposable test world. A separate Survival sequence places the player on a stone platform at Y=180, invokes the command, checks that the player arrives above Y=670 and waits for the fatal landing.
- `runClientTest -Pshaders` uses `build/shader-test/`. Put compatible Iris and Sodium JARs in its `mods/` directory and the shader pack in `shaderpacks/`. Select the pack in `config/iris.properties`. Check the Iris log for the selected pack. Screenshots use the same camera positions as the default run.

## Release checks for 1.1.0

Six mod tests and the Minecraft control test ran on Fabric Loader 0.19.5 and Fabric API 0.161.0+26.2. The compatibility run also loaded BlueMap 5.29, EasyAuth 3.4.4, Invisible Incognito 1.0.0, Lithium 0.25.3, Polymer 0.17.3, ServerCore 1.5.19, VexBot 3.1.0 and VexBot BlueMap Fix 1.0.0. Release JAR class files were checked against the tested classes. The command, destination selection, player filter, incident and storage classes are byte-for-byte identical to version 1.0.0. The modpack, world, user data and shader files are excluded from this source archive.

| Test | Coverage |
| --- | --- |
| Arguments | Time units, overflow, invalid durations, reversed coordinates, fixed axes and random bounds |
| Repeated command | One player, 24 completed strikes with `1000 -1000 1000 -1000`, random coordinates inside both limits, height at impact plus 500 |
| Command and beam | Permission levels, silent packets, underground hits through stone, invisibility, a mounted player, unchanged boat and pig, outside and above players, final circle boundary, cleanup |
| State and damage | Mid-event save and reload through NBT, a single hit per UUID, normal Survival damage |
| Network | Vanilla packet serialization, long countdown cadence, leaving and re-entering visual range |
| Bot compatibility | A real VexBot 3.1.0 instance inside the column remains in place |

For both radius 1 and radius 50 the flight test approaches the orb, moves away during expansion, then returns. The center stays at (0.5, 400, 35.5). The test computes world coordinates from the actual client display positions and transformation matrices. At each sampled location it checks all 288 core face centers. During the strike it also checks all 160 wall section centers against the expected radial distance with a tolerance of 0.001 blocks. The graphical wall is a 32-sided approximation to the exact circular hit test.

The shader comparison used Iris 1.11.4, Sodium 0.9.2 and Complementary Unbound r5.10.1. The default renderer and the shader run both passed the Survival sequence. The gallery uses 16 chunks for the orb, storm and beam. The Y=400 comparison includes both 16 and 24 chunks. The flight test runs at 5 chunks to force changes in loaded terrain. The shader hid the high sky effect at 16 chunks and showed it at 24 in this scene. Other shaders, third-party entity culling and custom font packs can change the graphics.

The compatibility test exercises the incident mechanics in a fresh world. It does not validate third-party online services. BlueMap's map assets were not installed. EasyAuth logged missing account updates for synthetic players. Neither the authentication database nor the map renderer is needed for the incident.

## Rendering and cost

The server reserves display IDs and sends vanilla metadata to viewers in the same dimension. It does not add the displays to the entity tracker or force-load the orb chunk. All dimensions are in world blocks. If a display's host chunk is about to leave view, one bundle replaces the displays and offsets the mesh by the opposite amount. No visual entity follows the camera and the client never receives entity teleport packets for the orb.

Two rotating layers form the sky. The solid orb has 12 latitude bands and 24 meridians. Each of the three rings has an inner wall, an outer wall and two faces. The beam has a rim, a descending cap and 32 sides. Each side has five sections to limit fog interpolation. Its lowest four sections use normal depth testing. The high sky can use the vanilla see-through flag for observers with an open sky. This can make it visible over distant hills. Shaders can still impose their own fog or cloud cover. A viewer is eligible within a horizontal distance of `max(512, 2 × radius + 192)` blocks.

In the 5-hour countdown test at radius 30, a stationary viewer received about 280 kB of initial display data and 28 kB over the following 10 seconds. These are payload sizes before compression, excluding protocol overhead. Moving observers, active strikes and overlapping events can require more updates. The measurement covers one viewer. Multiplayer load was not benchmarked.
