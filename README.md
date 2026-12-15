# Housy

Install **housy-1.0.0.jar** on both client and server with Minecraft 1.21.1, Java 21 and NeoForge 21.1.268. Only the host needs the house files. In single player and LAN, the host is the integrated server.

## Buy a home

Craft a House Catalogue with this grid or use `/give @s housy:house_catalogue`.

| Left | Center | Right |
| --- | --- | --- |
| Gold ingot | Book | Gold ingot |
| Emerald block | Compass | Emerald block |
| Gold ingot | Cartography table | Gold ingot |

Right-click in air to browse. Scroll the list, click a row to inspect it, then drag the model to spin it. **Deposit** moves all carried emeralds and emerald blocks, including those inside shulker boxes, to a personal bank. Withdraw up to one stack per click. Saved balances survive death.

Choose **Position house**. Keep holding the catalogue. The gold cube marks the template origin. Arrow keys move west/east/north/south, Page Up/Down change height, R rotates and M mirrors. Rebind in Controls → Housy. Enter or Shift + Use confirms. Esc or X cancels. The server spends bank funds first, then checks inventory and shulker boxes in slot order. Breaking a block returns change in emeralds. Any change that cannot fit is credited to the bank.

The entire box must be clear of solid blocks, fluids, block entities and living entities. Choose flat open ground and step outside the outline. The origin must be within 48 blocks by default. Housy checks world bounds, loaded chunks and vanilla interaction protection. Check third-party claim compatibility before using on a public server. Building is immediate and has no undo.

| Starter | Tier | W × H × L | Blocks | Emeralds |
| --- | --- | --- | ---: | ---: |
| Pine Lodge | Small | 9 × 13 × 9 | 237 | 500 |
| Birch Hall | Medium | 15 × 18 × 17 | 1,090 | 3,800 |
| Cherry Villa | Large | 25 × 23 × 25 | 3,343 | 17,000 |
| Grand Oak Mansion | Mansion | 41 × 28 × 43 | 10,856 | 88,000 |

## Add houses

1. Export a gzip-compressed Java Edition structure block NBT using 1.21.1 block states. Place it in `config/housy/structures/`, for example `grand_oak_mansion.nbt`. Use only trusted files. Block entity contents are placed, entities are ignored, and the first palette is used. Limit each axis to 256 and the bounding volume to 500,000 cells.
2. Optionally put a PNG of the same name beside it (up to 800,000 bytes) for a static preview.
3. Run `/housy reload` as an operator (level 2). Connected clients receive the new list. Check server logs for rejected files. External entries shadow bundled files with the same relative path. Remove the external file and reload to restore a bundled one.

Optional `config/housy/overrides.json` uses filenames without extensions, including relative folders with forward slashes. Each field is optional. The Y offset changes the starting preview height.

```json
{
  "grand_oak_mansion": { "name": "Oak Court", "price": 95000, "yOffset": 1 }
}
```

Edit `config/housy-server.toml` (or the world's serverconfig override) and restart or reload after config changes. Defaults use
`basePrice × ((count + footprintWeight × W × L + volumeWeight × W × H × L) / 340)^exponent`,
with base 500, weights 1 and 0.02, exponent 1.4. Air variants and structure void contribute nothing to count. Rounding steps are 50, 100, 500 and 1,000. Tier thresholds are 2,500, 10,000 and 40,000. The final price determines the tier.

## Development

Use JDK 21. Run `./gradlew build` for the JAR, `./gradlew runGameTestServer` for the server tests, and `./gradlew runClient` for the development client. Run the tests with default config and no overrides.
