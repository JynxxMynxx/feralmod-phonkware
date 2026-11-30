# 2.0.0 — Phonkware conversion

- Separate addon JAR using Phonkware addon API v1; original Meteor tree preserved.
- Six native Phonkware modules grouped in Feralmod; Meteor and Orbit dependencies removed.
- Removed FeralMod Limiter and use Phonkware's shared automation packet budget.
- Smart Inv uses shared slot claims and swap leases, updates accepted hotbar layout,
  respects native reserved slots, and preserves reversible boundary-scroll paging.
- Spawnproof placement uses Phonkware rotation arbitration and a sent-rotation callback,
  with bounded expiry/cancellation and one outstanding placement request.
- Settings load before activation; material/entity lists use validated registry IDs.
- Enchantment summary renders independently beside existing Phonkware tooltips.
- Unsupported automation and logging stop in PingBypass viewer mode.
- Smart Autolog uses a documented conservative Phonkware-based damage model; bed prediction
  is not included. Gameplay/anticheat equivalence is not claimed.
- Added build/release verification, paging tests and a client startup smoke harness.

# Host changes (Phonkware 0.1.1)

- Versioned addon registration before commands/configuration, duplicate checks and Feralmod category.
- Addon inventory slot-claim contract, accepted hotbar page updates and Replenish claim checks.
- Explicit descriptors on overloaded inventory/shader/particle/model-render mixin targets
  discovered during cross-mapping launch verification.
- Pinned Baritone and included its Nether Pathfinder runtime dependency in the host JAR.
