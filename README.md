# FeralMod for Phonkware 2.0.0

Separate Fabric addon for Phonkware 0.1.1 / Minecraft 1.21.11, Java 21.
The original Meteor project is separate from this repository.

- [Download FeralMod](https://github.com/JynxxMynxx/feralmod-phonkware/releases)
- [Required Phonkware 0.1.1](https://github.com/axziom3/Phonkware/releases/tag/v0.1.1)

## Installation

Install Fabric Loader 0.18.4+, Fabric API 0.141.1+1.21.11, the updated
Phonkware 0.1.1 release JAR, and
`build/release/feralmod-phonkware-2.0.0.jar`. Remove older FeralMod copies.
Do not install source JARs or Meteor alongside this port. Phonkware supplies Baritone;
do not add a second Baritone copy.

Six modules appear under Feralmod: Shulker Eview, Advanced Spawn Proofer,
Unfocused Input Guard, Smart Autolog, Smart Inv, and Packet Logger.
Packet Logger defaults on; a saved disabled value wins. Other modules default off.
FeralMod's former Limiter is removed. All addon automation uses Phonkware's shared budget.
Meteor profiles are not automatically imported; configure the new modules in Phonkware.

## Smart Inv

Lock any hotbar slots with `lock-slot-1` through `lock-slot-9`. Scroll past either
end of the hotbar to cycle unlocked slots through distinct item types from the 27
main-inventory slots. Locked contents remain in place and remain selectable. Types
already in the hotbar and duplicate inventory types do not add extra cycle entries.
Partial pages change only the needed slots. Reverse scrolling restores previous pages
and inventory permutations. Vanilla selected-slot wrapping is preserved.

Swaps are real, paced vanilla SWAP clicks, with packet admission and a shared swap
lease. Active pages cooperate with HotbarProtection. Slot claims prevent Replenish,
HotbarEnforcer, inventory sorting and kit cleanup from undoing active work where those
modules use the shared claim contract. Higher-priority inventory work, manual edits,
server corrections, item changes and world transitions invalidate cycle history.
Locks constrain Smart Inv; they do not prohibit emergency offhand/combat modules from
using items. The module remains experimental pending the runtime matrix in VALIDATION.md.

Swaps wait for idle movement and no sprint/sneak/use/attack, captured focus, no screen,
an empty cursor and a survival inventory. Debug reports are opt-in and bounded.

## Spawnproofing

Select inclusive support-block corners, stock hotbar/offhand materials, then enable.
Cover uses bottom slabs, carpet or floor buttons. Lighting uses supported floor lights
and measured block light (default minimum 8); daylight does not substitute for block light.
Manual mode prints nearby eligible surfaces without movement. Pathfinding uses Phonkware's
Baritone and preserves safe placement holds, bounded recovery and server confirmation.
Navigation breaking/building are enabled by default and may alter terrain outside the region.
Terrain settings restore on shutdown unless subsequently edited. Test on a disposable world.
Fluids/waterlogged cells are excluded; liquid safety is not a path-wide no-swimming guarantee.
No inventory restocking, underwater mode or exact optimal light packing is provided.

## Other modules

- Shulker Eview groups by item type plus exact applied/stored enchantments; quantities
  aggregate. Shift-scroll pages the summary. Only client-supplied contents are visible.
- Packet Logger records local tick samples and observable inbound player updates to
  `generated/feralmod/packet-logger/`. Reports include UUIDs and coordinates. Logging is
  bounded per encounter and does not record chat or arbitrary payloads.
- Unfocused Input Guard clears physical gameplay input on focus loss and requires a
  consumed recapture click. Baritone forced inputs are deliberately preserved.
- Smart Autolog disarms after joining/player replacement until a fresh health update
  agrees with live health and recovery remains stable. Incoming damage is an estimate;
  this port's damage model differs from Meteor and does not provide bed prediction.

## Build

Build the sibling Phonkware project first, copy its `build/libs/Phonkware.jar` to
this project's `libs/Phonkware.jar`, then run `./gradlew.bat clean build` here.
Alternatively download `Phonkware.jar` from the linked v0.1.1 release into `libs/`.
Phonkware is currently a private repository: its release requires authorized access.
Hosted builds require a repository secret named `PHONKWARE_READ_TOKEN` with read-only
contents access to `axziom3/Phonkware`. Without it, CI reports the build as skipped;
it does not claim verification. No account credentials are included in this repository.
On Windows, `./build-release.ps1 -PhonkwarePath 'C:\path\to\Phonkware'` performs
the sequential host/dependency/addon build. The default is a sibling `Phonkware` checkout.
For the development startup check, it also extracts Phonkware's nested runtime libraries
into `libs/runtime`; then run `./gradlew.bat -I verification/smoke.gradle runClient`.
The addon compiles with Yarn against Loom's remapped Phonkware dependency; both runtime
JARs use Fabric intermediary names. Meteor/Orbit are neither required nor bundled.
Tests and `verifyReleaseJar` run during build. See VALIDATION.md for executed checks and
remaining gameplay checks. Source-structure tests are maintained separately from runtime evidence.

## Licensing

The original FeralMod project supplied no license grant. This conversion does not invent
one. Phonkware and its bundled third-party components retain their existing notices.
