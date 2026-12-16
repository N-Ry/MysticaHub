---
paths:
  - "backend/src/**/minecraft_server/**"
  - "backend/src/**/world_change/**"
  - "backend/src/**/world_override/**"
---

# World data handling

A world cannot be rebuilt once lost. Make sure the original data remains even if processing fails midway.

- Route processing that reads or writes worlds through `WorldTaskRunner`, so it does not overlap other processing or start/stop.
  - Long-running: `start`. The API returns 202, and the result is reported through `lastResult`.
  - Quick: `runExclusively`.
- Copy while the server is running inside `whileSavingPaused`. Rewrite a world inside `whileStopped`.
- When adding a `WorldOperation`, also check the frontend display.
- Finish writing files under a temporary name, then move them to the official name. On failure, delete the temporary file.
- Before overwriting or restoring, keep the data needed to revert.
- Before writing, check free space with `WorldTaskRunner.requireSpace`.
- Get world locations from `WorldLocator`. Do not write paths directly.
- World data formats change between Minecraft versions. Do not mix them without confirming the version.
