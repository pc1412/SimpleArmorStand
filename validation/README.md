# Independent integration test

Tested on 2027-01-01 (KST), OpenJDK 25.0.5.1, Linux, official Paper 26.4.1 build 94-beta and an offline Java 26.4.1 client with Fabric Loader 0.20.1 and Fabric API 0.170.1+26.4.1. The client used software OpenGL and a loopback-only server, not any production server or user PC.

The production JAR in `dist/` is byte-for-byte identical to the plugin loaded by this test server. The 1.0.1 production JAR was built with scripts/build-paper.py against the actual Paper API.

See [server-test-results.txt](server-test-results.txt) for extracted assertions. Offline Mojang services/update-check warnings were expected; those services were not needed for the checks.

## Reproducing the harness (test world only)

- Start an isolated Paper 26.4.1 build 94 server once, to unpack its real libraries. Configure a fresh world, `server-ip=127.0.0.1`, `server-port=25591`. For an offline test only, restrict access to the local machine and permit the dummy player SASTest in the whitelist; never change a production server's online-mode or authentication.
- Build the server audit plugin using Java 25 and the unpacked Paper libraries + JetBrains annotations. Package `validation/server/plugin.yml` in the audit JAR root. Copy it and SimpleArmorStand into the test server plugins directory. The harness builds an arena, a real comparator/container circuit, checks all 16 signal strengths and prints `SAS_PASS SERVER_READY`.
- Compile `validation/client/ClientAudit.java` against the actual Minecraft 26.4.1 client, official Fabric Loader/API and their dependencies using JDK 25. Package `validation/client/fabric.mod.json` in the audit JAR root. Launch the isolated offline Fabric profile with the audit client and Fabric API, username `SASTest`. It sends real interaction/placement/attack packets to the test server and checks the outcomes through the server harness. Client and server harnesses must never be installed in normal play profiles.
- Successful completion is `SAS_PASS ALL_REAL_SERVER_TESTS` in the server log. The harness automatically shuts the test server down.

## Coverage and limitations

Actual native survival gameplay: dual-hand equipment, one-item consumption, recovery, replacement, rejection when stack is too large, duplicate-hand click suppression, 13 manual-pose transitions, simulated third-party cancellation, equipment locks, canceled place, mini placement from a non-op profile, native destruction and drop discrimination, and dispenser placement. Real comparator 0–15 signals and power-to-pose mapping. Both recipes, invisible/marker/invulnerable exclusions and arms-on-item-placement tested.

This is not a load benchmark, visual 1:1 comparison with Bedrock, long-duration operation test, or a test with a live Towny server. Mini interaction uses the same yaw/pose logic with a scaled threshold; direct client-packet tests used a normal stand for the manual poses and dual-hand interaction. A real client's screen rendered the test environment, but no live human mouse interaction was required.

## 1.0.1 legacy-world regression (required before upgrade)

The independent regression harness is in `regression/`. Compile `LegacyAudit.java` against the same Paper API and package its plugin.yml; never install this audit plugin in production. Use a new isolated world. Start once with **only SASRegression** installed, then install the 1.0.1 JAR and restart twice. The harness saves and shuts down in three phases, using its private stage file to resume when the operator restarts it. It checks persisted armless entities, armed minis with old 1.0.0 PDC and powered redstone, a distant unloaded chunk, command summoning, native dispenser placement, and persistence plus redstone function for a marked stand after restart. The pose assertion tolerates vanilla floating point serialization. See [legacy-test-results.txt](legacy-test-results.txt).
