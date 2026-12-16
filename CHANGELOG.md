# Changelog

## 2.2.0 - (unreleased)

- Optional Sable integration requires Sable 2.0.4 or newer

### NeoForge

- [Sable] Fixed casting immediately canceling when standing on a stationary sublevel
- Updated network protocol from v1 to v2

### Fabric

- Added Sable support. Hearthstones linked to Sable sublevels must be relinked.
- Cross-dimensional casts now check the destination before teleporting and cancels if it is unavailable
- Casting now stops if the player dies or changes dimensions
- Servers now disconnect clients that are missing a compatible network protocol

## 2.2.0-beta.1 - 2026-10-08

### NeoForge

- Added Sable support. Hearthstones linked to Sable sublevels must be relinked.
- Cross-dimensional casts now check the destination before teleporting and cancels if it is unavailable
- Casting now stops if the player dies or changes dimensions
- Bumped minimum NeoForge version from 21.1.226 to 21.1.228

## 2.1.0 - 2026-04-19

- Rewrote the mod (again) for NeoForge and Fabric on Minecraft 1.21.1
- Updated the Hearthstone recipe to use common item tags

### Fabric

- Added Mod Menu as an optional dependency to use the in-game config menu

## 2.0.0 - 2026-04-17

- Rewrote the mod for Minecraft 1.20.1
- Added linking to charged respawn anchors
- Added casting animations
- Added Forge config menu
- Added config options to disable respawn anchor linking or consume a charge when teleporting to an anchor
- Added config options to disable cross-dimensional travel or blacklist dimensions
