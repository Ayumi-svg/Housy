# Housy

By **Pumpkyy** · [All Rights Reserved](LICENSE). The catalogue uses Pumpkyy’s Bento UI kit.

Remove any older Housy JAR first. Install **housy-1.5.0.jar** on both client and server with Minecraft 1.21.1, Java 21 and NeoForge 21.1.268. Only the host needs the house files. In single player and LAN, the host is the integrated server.

## Try a home in Creative

Search for **House Catalogue** in Creative or look in Tools & Utilities. Every Creative player can build without paying, including on multiplayer servers. Prices remain visible for comparison. The server checks game mode again on confirmation. Clearance, distance and world protection rules still apply.

## Buy a home

Craft a House Catalogue with this grid or use `/give @s housy:house_catalogue`.

| Left | Center | Right |
| --- | --- | --- |
| Gold ingot | Book | Gold ingot |
| Emerald block | Compass | Emerald block |
| Gold ingot | Cartography table | Gold ingot |

Right-click in air to browse. Scroll the list, click a row to inspect it, then drag the model to spin and tilt it. Scroll over the model to zoom. Right-click it to restore the starting view and automatic rotation. **Bank → Deposit all** moves all carried emeralds and emerald blocks, including those inside shulker boxes, to a personal bank. Withdraw up to one stack per click. Saved balances survive death.

Choose **Position house**. Keep holding the catalogue. The side panels show your current bindings. The translucent blueprint shows occupied blocks. Doors glow gold and the ground arrow marks the template’s local north edge. The arrow is a reference, so check the door if the original builder used another front. The gold cube marks the template origin.

| Control | Placement action |
| --- | --- |
| Left / Right | Move left / right relative to the camera |
| Up / Down | Move away / toward you along the nearest compass axis |
| Page Up / Page Down | Raise / lower by one block |
| R / M | Rotate 90° / mirror around the footprint center |
| Home | Recenter in front of you and reset orientation |
| Enter / Shift + Use | Confirm and build |
| Esc / X | Cancel without paying |

Tap for one step or hold a movement key for repeat. The preview uses block-sized cells, so shapes like stairs appear simplified. The catalogue caches textured geometry for the selected model and uses the blueprint for models over 20,000 blocks. The placement preview reuses a GPU mesh, skips internal faces and groups cells for very large models.

 Rebind in Controls → Housy. Enter or Shift + Use confirms. Esc or X cancels. The server spends bank funds first, then checks inventory and shulker boxes in slot order. Breaking a block returns change in emeralds. Any change that cannot fit is credited to the bank.

**Red areas mark house blocks that would be skipped.** Housy only places blocks in air. Existing blocks, plants, fluids and containers stay in place. Obstacles in empty rooms do not count. A blocked doorway, missing wall or unsupported roof can make the result unusable. Normal Minecraft physics still apply after placement.

When the house overlaps an obstacle, the server shows a warning with the number of skipped blocks and the cost. Choose **Reposition** or press Esc to keep adjusting without paying. Choose **Build anyway** to accept the incomplete house for the **full listed price** (free in Creative). Confirmation expires after 60 seconds at normal tick speed. The server checks the site again and warns again if a different set of blocks would be skipped.

A fully blocked house cannot be purchased. Choose flat open ground, raise the house with Page Up or move it with the arrows until the red areas disappear. Keep players and mobs outside the outline. The origin must be within 48 blocks by default. Housy checks world bounds, loaded chunks and vanilla interaction protection. Check third-party claim compatibility before using on a public server. Building is immediate and has no undo.

| Starter | Tier | W × H × L | Blocks | Emeralds |
| --- | --- | --- | ---: | ---: |
| Pine Lodge | Small | 9 × 13 × 9 | 237 | 500 |
| Birch Hall | Medium | 15 × 18 × 17 | 1,090 | 3,800 |
| Cherry Villa | Large | 25 × 23 × 25 | 3,343 | 17,000 |
| Grand Oak Mansion | Mansion | 41 × 28 × 43 | 10,856 | 88,000 |

## Add houses

### From the catalogue

The world owner and level-4 operators can use **Import → Choose file** or drop a single supported schematic onto the catalogue. Check the filename, then click **Import to server**. The host stores a copy in `config/housy/structures/` and refreshes everyone's catalogue immediately. Uploads are limited to 8 MiB and existing names cannot be overwritten. Use simple filenames like `spruce_retreat.nbt`. Letters are lowercased and spaces become underscores.

Use only trusted files. Housy reads raw, gzip and zlib Java structure NBT. Older versions go through Minecraft's structure data fixer. Unknown blocks, including missing modded furniture, are omitted along with any attached block entity data. The catalogue reports the number skipped. The original file is unchanged. Newer structures are best effort. Unsupported properties or container items can be lost. Supported inputs include the following.

| Extension | Reader |
| --- | --- |
| .nbt | Java Edition structure block, first palette |
| .litematic | Packed block states with multiple regions, including negative extents |
| .schem | Sponge v1–v3, commonly exported by WorldEdit |
| .schematic | Classic MCEdit numeric block IDs and metadata |

Conversion of the three non-vanilla formats imports block geometry and states only. Containers, sign text, block entity data, biomes and entities from those formats are excluded. Legacy numeric IDs without vanilla equivalents can be lost. Bedrock structures, arbitrary NBT data and corrupted files are unsupported. Use distinct basenames across formats.

### From the server folder

1. Export a supported schematic. Place it in `config/housy/structures/`, for example `grand_oak_mansion.nbt`. Use only trusted files. Block entity contents are placed, entities are ignored, and the first palette is used. Limit each axis to 256 and the bounding volume to 500,000 cells.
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

### Adjust server prices

Open **Prices** as the owner or a level-4 operator. Choose 25% to 200% in five-point steps, then select **Apply to all**. Reset selects 100% and still requires Apply. The server saves `pricePercent` to its Housy configuration, recalculates the automatic quotes before rounding and refreshes all catalogues. Explicit price overrides are preserved. Existing placements are cancelled on refresh to prevent purchases at stale prices.

### Set one house’s price

The world owner and level-4 operators can open **Admin → Fixed price**. Choose a house from the list, click its emerald amount, type a whole number from 1 to 2,000,000,000, then press **Save** or Enter. The list shows which houses use automatic or fixed pricing. **Use auto** removes only that price and restores the current calculated amount, including the server percentage.

The server saves changes in `config/housy/overrides.json` and refreshes every connected catalogue immediately. Changes to prices cancel active placement previews. If you edit that file by hand, run `/housy reload` before making further changes in the editor. Existing names, Y offsets and unrelated entries are preserved.

### Rename a house

Select **Admin → Rename**, choose a house, click the name field and enter up to 48 characters. Press Enter or **Save**. **Reset** restores the name derived from the schematic filename. The world owner and level-4 operators have access. Creative mode alone does not grant editing permission.

The server saves display names in `config/housy/overrides.json` and updates the catalogue for everyone. The schematic ID, filename, thumbnail, price and placement offset stay the same.

## Development

Use JDK 21. Run `./gradlew build` for the JAR, `./gradlew runGameTestServer` for the server tests, and `./gradlew runClient` for the development client. Run the tests with default config and no overrides.
