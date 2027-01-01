# Independent integration test

Tested on 2027-01-01 (KST), OpenJDK 25.0.5.1, Linux, official Paper 26.4.1 build 94-beta and an offline Java 26.4.1 client with Fabric Loader 0.20.1 and Fabric API 0.170.1+26.4.1. The client used software OpenGL and a loopback-only server, not any production server or user PC.

The production JAR in `dist/` is byte-for-byte identical to the plugin loaded by this test server. The production JARs were built with scripts/build-paper.py against the actual Paper API; 1.0.3 also compiles against the installed WorldGuard and WorldEdit API jars.

See [server-test-results.txt](server-test-results.txt) for extracted assertions. Offline Mojang services/update-check warnings were expected; those services were not needed for the checks.

## Reproducing the harness (test world only)

- Start an isolated Paper 26.4.1 build 94 server once, to unpack its real libraries. Configure a fresh world, `server-ip=127.0.0.1`, `server-port=25591`. For an offline test only, restrict access to the local machine and permit the dummy player SASTest in the whitelist; never change a production server's online-mode or authentication.
- Build the server audit plugin using Java 25 and the unpacked Paper libraries + JetBrains annotations. Package `validation/server/plugin.yml` in the audit JAR root. Copy it and SimpleArmorStand into the test server plugins directory. The harness builds an arena, a real comparator/container circuit, checks all 16 signal strengths and prints `SAS_PASS SERVER_READY`.
- Compile `validation/client/ClientAudit.java` against the actual Minecraft 26.4.1 client, official Fabric Loader/API and their dependencies using JDK 25. Package `validation/client/fabric.mod.json` in the audit JAR root. Launch the isolated offline Fabric profile with the audit client and Fabric API, username `SASTest`. It sends real interaction/placement/attack packets to the test server and checks the outcomes through the server harness. Client and server harnesses must never be installed in normal play profiles.
- Successful completion is `SAS_PASS ALL_REAL_SERVER_TESTS` in the server log. The harness automatically shuts the test server down.

## Coverage and limitations

Actual native survival gameplay: dual-hand equipment, one-item consumption, recovery, replacement, rejection when stack is too large, duplicate-hand click suppression, 13 manual-pose transitions, simulated third-party cancellation, equipment locks, canceled place, mini placement from a non-op profile, native destruction and drop discrimination, and dispenser placement. Real comparator 0–15 signals and power-to-pose mapping, all six final joint angles at each nonzero signal, and observed intermediate transition frames. The final angles also match after a falling edge and after 13 manual interactions. Both recipes, invisible/marker/invulnerable exclusions and arms-on-item-placement tested.

This is not a load benchmark, visual 1:1 comparison with Bedrock, long-duration operation test, or a test with a live Towny server. Mini interaction uses the same yaw/pose logic with a scaled threshold; direct client-packet tests used a normal stand for the manual poses and dual-hand interaction. A real client's screen rendered the test environment, but no live human mouse interaction was required.

## 1.0.1 legacy-world regression (required before upgrade)

The independent regression harness is in `regression/`. Compile `LegacyAudit.java` against the same Paper API and package its plugin.yml; never install this audit plugin in production. Use a new isolated world. Start once with **only SASRegression** installed, then install the 1.0.1 JAR and restart twice. The harness saves and shuts down in three phases, using its private stage file to resume when the operator restarts it. It checks persisted armless entities, armed minis with old 1.0.0 PDC and powered redstone, a distant unloaded chunk, command summoning, native dispenser placement, and persistence plus redstone function for a marked stand after restart. The pose assertion tolerates vanilla floating point serialization. See [legacy-test-results.txt](legacy-test-results.txt).

## 1.0.2 pose and upgrade regression

`pose/PoseMathAudit.java` checks every bundled preset, all 16 power values, Euler shortest-axis wrap, interpolation endpoints, invalid values, and a valid custom angle. Compile it in the plugin package alongside the production classes using the actual Paper API and run it with the path to the bundled poses.yml. See [pose-test-results.txt](pose-test-results.txt).

The saved-world regression ran phase 0 without SimpleArmorStand, phase 1 with the unchanged v1.0.1 production JAR, and phase 2 with v1.0.2. It checks that the previous managed custom pose survives an ordinary restart, that explicit saved pending transitions resume for managed entities, and that even an unmanaged stand carrying a pending marker is not adopted. The stored pending fixture deliberately simulates an interrupted transition rather than forcing a live chunk unload at an exact tick.

These tests verify state and Java client interaction, not pixel-for-pixel Bedrock rendering. No official Bedrock pose angles or animation assets are included.

## 1.0.3 optional WorldGuard integration

The same production 1.0.3 jar passed the normal independent Java client and 16-signal sweep without WorldGuard installed. It passed the saved-world regression with a 1.0.2 → 1.0.3 upgrade. The pose audit adds per-pose/global radians and invalid-unit / out-of-range tests.

A separate server/client pair used official WorldGuard 7.0.22 and WorldEdit 7.4.7-beta-01 on Paper 26.4.1 build 94. Compile `worldguard/WorldGuardAudit.java` with the actual Paper, WorldGuard and WorldEdit jars and package its plugin.yml. Compile `worldguard/WGClientAudit.java` with the actual Fabric/Minecraft dependencies and package its fabric.mod.json. Run the server with this plugin and the audit plugin on isolated loopback port 25593, whitelist the dummy SASTest player and start the audit client. Do not use these audit plugins on a production server. See [worldguard-test-results.txt](worldguard-test-results.txt).
- Real non-op client clicks from outside the protected region toward an explicitly managed fixture inside it.
- Guest denied, member and owner allowed, custom deny and native interact deny respected.
- Overlapping deny at equal priority and higher priority allow, custom allow cannot bypass normal build protection.
- Denied hand item transfer preserves the stack; allowed transfer moves exactly one item.
- Parent/group/bypass evaluation is delegated to WorldGuard's native query/session APIs; those individual variants were not separately exercised by this harness.

Official release versions: https://modrinth.com/plugin/worldguard/version/7.0.22 and https://modrinth.com/plugin/worldedit/version/7.4.7-beta-01 (runtime test). No WorldGuard/WorldEdit implementation is bundled in the production JAR.

## 1.1.0 jumbo and upgrade regression

The test build was compiled against the actual Paper 26.4.1 build 94-beta and WorldGuard 7.0.22 / WorldEdit 7.4.7-beta-01 APIs. The original offline client and test plugins were extended, and the tested production JAR is identical across the separate runs.

- [Server/client tests](v1.1.0-server-tests.txt): all four size recipes, physical comparator 0–15, previous normal/mini placement and equipment behaviors, 13-pose cycling, obstruction of the expanded footprint, real jumbo scale and center, both hands, native redstone and manual poses, and single body drop plus both equipment drops.
- [WorldGuard tests](v1.1.0-worldguard-tests.txt): original flag and protection tests, protected opposite corner cancels placement without item loss, member can place jumbo, custom region deny/allow applies to its pose.
- [Saved-world upgrade tests](v1.1.0-legacy-tests.txt): seed without plugin, install 1.0.3, upgrade to 1.1.0. Existing legacy, distant, armed and unmanaged pending fixtures are not adopted or modified; managed poses and redstone survive restart.
- [Pose math](v1.1.0-pose-tests.txt): complete presets, all signal indices, angular interpolation and custom degree/radian validation.

The jumbo placement test uses a clear 2×2 footprint with four supporting blocks and four blocks of height. It checks an actual vanilla item-use packet, a non-op player and native death drops. The deliberate choice to reject jumbo dispenser placement has not been exercised as a separate client test. Towny protection on the expanded footprint, performance under very large numbers of stands, and all possible non-vanilla block shapes are not covered.

- [Jumbo persisted-world / analogue sweep](v1.1.0-jumbo-restart-tests.txt): after an orderly shutdown of the WorldGuard native-client test, replace only the test audit plugin with `jumbo-restart/JumboRestartAudit.java` (compiled against Paper and packaged with its plugin.yml). The same placed jumbo survives with its size, managed marker, position and manually chosen pose. All four foot-corner circuits read 15 then 0. The real comparator sweep detects all sixteen strengths, and the simultaneous comparison (8 and 15, then removing the 15 source) confirms maximum selection. Do not install the audit plugin in production.
