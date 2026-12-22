## Forge 1.20.1 backport

Gave the rotating catalogue preview dedicated lighting so previously rendered items no longer change the shading.

Install `build/libs/housy-forge-1.20.1-1.9.0.jar` on both client and server. Use Minecraft Java 1.20.1, Forge 47.4.10 and Java 17. Use a separate profile and a fresh 1.20.1 world. Back up existing worlds first. Opening a newer Minecraft save in 1.20.1 can cause permanent data loss.

This branch targets Forge only. The NeoForge 1.21.1 release stays on its original branch. Use the same game, loader and mod versions across players.

Imports can only use blocks present in 1.20.1 and installed mods. Preview imported homes and review missing blocks before purchase. Emerald savings, pending builds and favorites use Forge player data.

Ported the catalogue, home imports, building preview, placement review and undo. Savings and favorites persist through Forge player data.

Forge 47.4.10 verification passed all 23 server GameTests, including placement of all 40 homes. Checked the catalogue at GUI scales 2 and 3 with all three mods installed. Rule changes apply immediately and save together after ten ticks or at shutdown.
