# Phonkware conversion validation

## Executed during conversion

- Phonkware compilation and existing packet-window/inventory-accounting checks passed.
- Final `clean build --no-daemon` passed: **70 tests, zero failures/errors**, remapped
  release archive verification and release-folder staging. This includes pure policy,
  randomized hotbar permutation, added paging and source-structure integration checks.
- Client smoke **passed** on Minecraft 1.21.11 / Fabric Loader 0.18.4 / Java 21.0.11,
  with updated Phonkware 0.1.1 and no Meteor. It asserted six addon modules, one Limiter,
  player/interaction/Baritone class loading, a Smart Inv lock profile round trip and
  spawnproof material/settings serialization. The client then stopped normally.
- Startup testing exposed host mixin overload ambiguities and a missing packaged Nether
  Pathfinder dependency; fixes are included in this update.
- Smoke log: `verification/smoke-run/logs/latest.log`, marker at 17:19:05 on 2026-11-30.
- Remaining nonfatal dev-launch warning: class lookup for Mojang's LocalPlayer under
  Yarn. Its source has not been isolated. It did not prevent the tested startup; visual
  and worker-mode behavior is not certified. Offline Realms authorization warnings are expected.
- No multiplayer gameplay, inventory conflict matrix or OS focus interaction is claimed.

The smoke harness is a separate source set excluded from release JARs. Its success marker
is `FERALMOD_ADDON_SMOKE_PASSED`; merely seeing registration is not full smoke success.

## Release SHA-256

- `build/release/feralmod-phonkware-2.0.0.jar`:
  `5EB6AEFC9D3584B3621C489193D01ED49B69C9B592B864DD7D5EE06F1A5DD01D`
- `../Phonkware-1.21.11/build/libs/Phonkware.jar`:
  `A19354860BA9FCA462B210318FD09225D300CEEA895C5FD2FBE10EA1EB076DC9`

The startup smoke uses Loom-remapped development inputs, not a production launcher.
Production JARs were remapped and archive-verified; multiplayer behavior remains untested.

Required interactive checks (not established by compilation):

- Launch with only updated Phonkware, Fabric API and this addon; six modules and one Limiter.
- Save/reload settings, including disabled Packet Logger and ordered materials. Automation
  must load settings before enabling. Invalid registry lists must report an error.
- Smart Inv: arbitrary locked slots, both scroll boundaries, partial pages, reverse
  restoration, duplicate types, component-aware mode, high-resolution wheel and normal
  selection. Repeat with HotbarProtection, HotbarEnforcer, Replenish, InventoryTweaks,
  KitInventoryCleaner, Mainhand, Offhand, AutoEat and flight chest swapping.
- Manual edits, consumption, correction, screen change, disconnect and competing owners
  must abort pending swaps without blind retries or duplication. Budget exhaustion must wait.
- Shulker preview/summary with Tooltips on/off, chest/player/ender-chest screens, GUI scales,
  books/count settings and Shift-scroll.
- Focus loss/recapture, Escape, GUI input, background Baritone and disabling while unfocused.
- Smart Autolog fresh-health recovery, low-health reconnect, prediction, totem pops, friends,
  entity limits, dimension/player replacement and AutoReconnect suppression.
- Spawnproof manual Cover/Lighting then automatic navigation: partial floors, fluids,
  rejection, delayed block updates, competing rotations, hotbar/offhand, supply exhaustion,
  route recovery, breaking/bridging/pillaring and terrain override restoration.
- Disable while rotation is queued; no stale placement may execute. Confirm only server
  observations count as coverage, and unresolved/unvisited areas prevent success.
- Packet Logger export, disconnect/world change, entity ID reuse, storage/write failures.
- ViaFabricPlus accounting and translated packet expansion. No universal server compatibility claim.
- PingBypass viewer transitions must stop unsupported addon automation and logging;
  no duplicate worker execution.
