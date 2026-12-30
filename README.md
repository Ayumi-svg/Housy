# Housy (NeoForge 1.21.1)

[About the development of this mod](#development-transparency)

## Supported versions

- [NeoForge 1.21.1 (Java 21)](https://github.com/Ayumi-svg/Housy/tree/main)
- [Forge 1.20.1 (Java 17)](https://github.com/Ayumi-svg/Housy/tree/forge-1.20.1)

NeoForge 1.21.1 is on **1.10.0**. Forge 1.20.1 (the `forge-1.20.1` branch) is still on **1.9.0**. Choose the branch matching your game and mod loader. The multi-currency features below are for NeoForge 1.21.1.

By **Pumpkyy** · [GPLv3 (original software)](LICENSE). Bundled and imported structures retain their respective rights holders' terms. The catalogue uses Pumpkyy’s Bento UI kit.

Remove any older Housy JAR first. Install **housy-1.10.0.jar** on both client and server with Minecraft 1.21.1, Java 21 and NeoForge 21.1.268. Only the host needs the house files. In single player and LAN, the host is the integrated server.

Catalogue sounds play locally and follow Minecraft’s Master Volume. Hovering plays a soft mango tap, clicking plays a peach click, and toggling a favorite plays a berry pop.

## Find a favorite

Open **Homes** and click the star beside a house name to save it. A gold star marks a favorite. Click again to remove it. Saving costs nothing and keeps the current preview in place.

- **All Homes** lists the builds available to you.
- **My Imports** shows your available uploads, including approved submissions. This filter appears when you can import or have existing uploads.
- **Favorites** shows only the homes you starred. Everyone can use it, even with imports disabled.

Favorites are private to your player in that world and survive death, reconnects, renames and catalogue reloads. They use the catalogue ID. Removing a build hides it from Favorites. Importing a new copy through the GUI gives it a new ID.

## Try a home in Creative

Search for **House Catalogue** in Creative or look in Tools & Utilities. By default, every Creative player can build without paying, including on multiplayer servers. Prices remain visible for comparison. The server checks game mode again on confirmation. Clearance, distance and world protection rules still apply.

## Multi-currency compatibility

Vanilla emeralds remain the built-in default when no external currency is available and no custom coins are configured. Housy has no required additional runtime mod dependencies. External currency adapters are registered only when their mod is loaded (`ModList.get().isLoaded(...)`) and the adapter initializes successfully. Choose a currency under **Settings → Economy**; the default setting, **Auto**, detects the first available provider.

| Currency | Type | Provider / mod ID | Default price rate |
| --- | --- | --- | ---: |
| Emeralds | Physical + Housy Bank (built-in) | `emeralds` | 1.0× |
| Lightman's Currency | Account / wallet | `lightmanscurrency` | 10.0× |
| Create: Numismatics | Account + carried coins | `numismatics` | 1.0× |
| Numismatic Overhaul: Reforged Again | Coin Purse | `numismaticoverhaul` | 10.0× |
| SDM Economy | Account | `sdmeconomy` | 1.0× |
| CobbleDollars | Account | `cobbledollars` | 50.0× |
| Dot Coin Mod | Physical item-coins + Housy Bank | `dotcoinmod` | 1.0× |
| Coins JE | Physical item-coins + Housy Bank | `coinsje` | 1.0× |
| Custom Item-Coins | Config-driven physical item-coins + Housy Bank | `custom` (built-in provider) | 1.0× |

Auto detection checks available providers in this order:

`lightmanscurrency` → `numismatics` → `numismaticoverhaul` → `sdmeconomy` → `cobbledollars` → `dotcoinmod` → `coinsje` → `custom` → `emeralds`.

Custom coins appear only when at least one valid item denomination is configured. A missing or unavailable manually selected provider falls back to emeralds.

### Why the Bank tab is hidden with some currency mods

- **Account, wallet, and purse mods** (Lightman's Currency, Create: Numismatics, Numismatic Overhaul, SDM Economy, and CobbleDollars) already manage storage on their own. Housy reads and spends directly from that mod's balance and automatically hides its built-in **Bank** tab to avoid having two separate banks.
- **Physical coin and item currencies** (Emeralds, Coins JE, Dot Coin Mod, and Custom Item-Coins) keep the **Bank** tab, with each currency storing its own separate balance.
- **Legacy Emerald Bank fallback:** If a world or server switches from Emeralds to an account-based currency mod while a player still has emeralds stored in Housy, the **Bank** tab stays visible in withdraw-only mode until those emeralds are taken out, then hides automatically. Back up the world before changing currencies.

## Buy a home

Craft a House Catalogue with this grid or use `/give @s housy:house_catalogue`.

| Left | Center | Right |
| --- | --- | --- |
| Gold ingot | Book | Gold ingot |
| Emerald block | Compass | Emerald block |
| Gold ingot | Cartography table | Gold ingot |

Right-click in air to browse. Scroll the list, click a row to inspect it, then drag the model to spin and tilt it. Scroll over the model to zoom. Right-click it to restore the starting view and automatic rotation. When using emeralds, **Bank → Deposit all** moves all carried emeralds and emerald blocks, including those inside shulker boxes, to a personal bank. Physical item-coin providers each keep their own separate balance in the Housy Bank. Withdraw up to one stack per click. Saved balances survive death. With account-, wallet-, or purse-based currency mods, Housy spends directly from that mod's balance and hides the Bank tab (see [Why the Bank tab is hidden with some currency mods](#why-the-bank-tab-is-hidden-with-some-currency-mods)).

Choose **Position house**. Keep holding the catalogue. The side panels show your current bindings. The translucent blueprint shows occupied blocks. Doors glow gold and the ground arrow marks the template’s local north edge. The arrow is a reference, so check the door if the original builder used another front. The gold cube marks the template origin.

| Control | Placement action |
| --- | --- |
| Left / Right | Move left / right relative to the camera |
| Up / Down | Move away / toward you along the nearest compass axis |
| Page Up / Page Down | Raise / lower by one block |
| R / M | Rotate 90° / mirror around the footprint center |
| Home | Recenter in front of you and reset orientation |
| V or right-click | Choose Blueprint or Detailed |
| Enter / Shift + Use | Build and open the review |
| Esc / X | Cancel without paying |

Tap for one step or hold a movement key for repeat. **Blueprint** is the default. It skips internal faces and groups cells for very large models. **Detailed** shows translucent block models and textures, with red highlights for obstructed positions. It caches geometry while moving, mirroring and rotating. Some special blocks may have simplified models. Builds over 20,000 blocks or models that cannot be rendered use Blueprint. Your selection is saved on this client in `housy-client.toml`.

 Rebind in Controls → Housy. Enter or Shift + Use confirms. Esc or X cancels. For emeralds and physical item-coins, the server spends Housy Bank funds first, then checks inventory and shulker boxes in slot order. Breaking a higher denomination returns change in the active item currency. Change that cannot fit is credited to the bank. Account-based providers handle payment through their own balance or wallet; Create: Numismatics can also use carried coins.

**Red areas mark house blocks that would be skipped.** Housy only places blocks in air. Existing blocks, plants, fluids and containers stay in place. Obstacles in empty rooms do not count. A blocked doorway, missing wall or unsupported roof can make the result unusable. Normal Minecraft physics still apply after placement.

With partial builds enabled, when the house overlaps an obstacle, the server shows a warning with the number of skipped blocks and the cost. Choose **Reposition** or press Esc to keep adjusting without paying. Choose **Build anyway** to accept the incomplete house for the **full listed price** (free in Creative by default). Confirmation expires after 60 seconds at normal tick speed. The server checks the site again and warns again if a different set of blocks would be skipped.

A fully blocked house cannot be purchased. Choose flat open ground, raise the house with Page Up or move it with the arrows until the red areas disappear. Keep players and mobs outside the outline. The server measures from your feet to the nearest point on the full preview box, including vertical distance. The default limit is 48 blocks, including in Creative. Near the limit the HUD shows distance rounded up to whole blocks. If you go too far, it shows how far to move toward the box. Housy checks world bounds, loaded chunks and vanilla interaction protection. Check third-party claim compatibility before using on a public server. Building is immediate. Each player can have one build under review.

## Inspect, undo and keep

Use the same version of Housy on all clients and the server. Review applies to builds placed with build-review support and recorded by Housy.

- **Inspect** or Esc lets you walk around. Use the catalogue again to reopen the review. Pending reviews have no timer and are saved with the player across reconnects and death.
- **Undo & move** removes the blocks Housy placed and refunds the amount actually paid in the original purchase currency. Free builds give no refund. If the house is still listed, positioning resumes with its previous origin, rotation and mirror. Rebuilding uses the current price and permissions. Repeat as often as needed, or cancel positioning to keep the refund.
- **Keep build → Confirm keep** permanently ends Housy undo for that placement. You can still use ordinary Minecraft building tools.

Pending build reviews store both the paid amount and its currency ID. Undo and failed placements use that original currency, even if the server has switched providers. If the original provider is unavailable or cannot accept a refund, Housy attempts to credit the saved Housy Bank balance instead (subject to its capacity); the amount is not converted using the new rate. Older reviews without a currency tag are treated as emerald purchases.

Inspect before editing, storing items or operating a farm. Undo requires the player to be nearby in the same dimension, the area loaded, and players outside the outline. The server checks every recorded position and block entity before removing anything. If a block or inventory changed, restore it and retry, or keep the build. Changes such as opening doors are allowed. Pre-existing obstructions are excluded. Undo does not roll back surrounding world changes from fluids, redstone or other game mechanics.

## Default catalogue

The JAR includes 40 distinct structures. No extra files are required. The Homes preview shows the author when the file supplies one. [Build credits and compatibility notes](STRUCTURES.md) are also included in the JAR. Farms include the build only. Add villagers and other entities yourself and check redstone and plant growth after placement.

To supply a verified credit, set `"author"` on the structure's entry in `config/housy/overrides.json`, for example `{"lighthouse": {"author": "Builder Name"}}`, then run `/housy reload`. An empty string hides the label. Removing this setting restores the embedded credit.

| Structure | Tier | W × H × L | Blocks | Default emeralds |
| --- | --- | --- | ---: | ---: |
| Ivy’s Starter House | Small | 15 × 11 × 12 | 651 | 1,850 |
| Medieval House | Small | 17 × 12 × 11 | 671 | 1,950 |
| Storage House | Small | 15 × 9 × 17 | 722 | 2,350 |
| Small Snowy Mountain House | Medium | 13 × 12 × 13 | 887 | 2,600 |
| Cozy Farmhouse | Medium | 18 × 15 × 21 | 1,105 | 4,400 |
| Small Starter House | Medium | 18 × 11 × 20 | 1,283 | 4,800 |
| Mossy Two Story Shack | Medium | 19 × 22 × 12 | 1,485 | 5,200 |
| Shoe Shop | Medium | 23 × 23 × 19 | 1,203 | 5,300 |
| Survival Base | Medium | 23 × 13 × 19 | 1,374 | 5,700 |
| Lighthouse | Medium | 15 × 37 × 16 | 1,641 | 6,200 |
| Small Farm House | Medium | 24 × 10 × 24 | 1,464 | 6,600 |
| Cinnabar House | Medium | 17 × 24 × 21 | 1,666 | 6,800 |
| Simple Sugar Cane Farm | Medium | 11 × 12 × 29 | 1,834 | 7,000 |
| Ivy’s Overgrown House | Medium | 19 × 17 × 19 | 1,827 | 7,300 |
| Medieval Windmill House | Medium | 24 × 14 × 22 | 1,648 | 7,400 |
| Small Cozy Cottage | Medium | 18 × 12 × 20 | 1,890 | 7,400 |
| Cherry Cottage | Medium | 23 × 26 × 20 | 1,877 | 8,500 |
| Iron Farm | Medium | 27 × 32 × 26 | 1,493 | 8,800 |
| Greenhouse | Medium | 17 × 16 × 24 | 2,250 | 9,500 |
| Medieval Duo Base | Large | 30 × 26 × 30 | 2,191 | 13,500 |
| Ultimate Survival Base | Large | 30 × 17 × 20 | 2,992 | 14,500 |
| Fantasy Starter House | Large | 20 × 32 × 28 | 3,154 | 16,000 |
| Medieval Cozy Cottage | Large | 26 × 25 × 24 | 3,237 | 16,500 |
| Medieval Survival House | Large | 28 × 36 × 16 | 3,814 | 19,000 |
| Large Medieval House | Large | 32 × 25 × 31 | 3,654 | 22,500 |
| Lumber Mill | Large | 37 × 25 × 37 | 3,132 | 22,500 |
| Medieval House With Tower | Large | 27 × 38 × 21 | 4,238 | 23,000 |
| Japanese House | Large | 37 × 21 × 34 | 4,188 | 27,500 |
| Cozy Mangrove House | Large | 39 × 26 × 35 | 4,164 | 29,500 |
| Windmill | Large | 39 × 44 × 39 | 3,415 | 29,500 |
| Dark Oak Estate | Large | 42 × 19 × 30 | 5,672 | 37,500 |
| Duo Lodge | Large | 31 × 22 × 38 | 5,944 | 39,000 |
| Medieval Manor | Mansion | 32 × 36 × 35 | 6,152 | 42,000 |
| Villager Farm | Mansion | 31 × 41 × 48 | 5,744 | 45,000 |
| Rustic Survival House | Mansion | 50 × 32 × 44 | 9,471 | 83,000 |
| Medieval Fantasy Tavern | Mansion | 44 × 37 × 61 | 11,266 | 109,000 |
| Medieval Town Hall & Watchtower | Mansion | 57 × 65 × 41 | 14,183 | 145,000 |
| Christmas House | Mansion | 64 × 64 × 48 | 12,730 | 147,000 |
| Snowman Hut | Mansion | 55 × 44 × 49 | 15,785 | 159,000 |
| Survival Stronghold | Mansion | 57 × 31 × 58 | 15,501 | 159,000 |

## Add houses

### Server settings and permissions

The world owner and level-4 operators see **Settings**. Everyone else starts with **Homes** and, when available, **Bank**. The Bank tab hides for account-based currencies when there is no remaining legacy emerald balance. **Import** appears with upload permission. Granting upload access alone never grants **Admin** or **Settings**. Lower-level operators who receive price or rename access see only their authorized editing tools in **Admin**.

1. Open **Settings → Access** and choose who can import, rename, set prices and run `/housy reload`. Defaults are level 4 for imports and editing and level 2 for reloading. Open any permission selector to see examples of Minecraft operator powers. A plus sign includes higher levels. Changing a Housy permission leaves Minecraft operator ranks unchanged. **Owner only** is available in integrated worlds. Dedicated servers use operator levels. **Disabled** stops all GUI imports.
2. Under **Imports**, choose a mode for future player uploads, set the per-player limit (default 10, range 1–100) and set the volume limit (default 500,000 block spaces, applies to all GUI uploads). Volume is width × height × length, including air. Existing builds retain their visibility. Lowering the quota keeps existing builds.
3. Under **Building**, adjust free Creative placement, partial builds and distance (default 48 blocks). Hold Shift for single-unit adjustments.
4. Open **Settings → Economy** to choose the server-wide currency. Click **Currency** to open the two-column **Active currency** selector. It offers Auto, emeralds, installed and successfully initialized currency mods, and Custom when valid denominations are configured. Click the **Price rate** value to type a multiplier (0.01× to 100,000×); this disables **Auto-rate defaults**. Turn Auto-rate defaults back on to use each provider's default rate.
5. Click **Save changes** to apply the draft to the server and persist it in `housy-server.toml`. **Reset defaults** changes the draft until you save. Changing settings refreshes clients and cancels active placement previews.

Click the value of any numeric stepper (**Builds per player**, **Maximum volume**, **Placement range**, **Price rate**) to enter a number directly. Enter or click outside to apply it to the draft; Esc cancels the edit. The same controls work for the percentage in **Admin → Server prices**. You hear the usual Housy typing feedback (`UiSounds`). Save or apply changes to send the draft to the server.

### From the catalogue

Choose **Import → Choose file** or drop one supported file onto the book. Check the mode and quota, then import or submit for review. Use a distinct filename up to 80 characters before the extension. Uploads are limited to 8 MiB and 256 blocks per axis. The server prices builds automatically.

| Player mode | Who sees the build |
| --- | --- |
| Personal (default when enabled) | Only its uploader can preview or buy it. Use **My Imports** in Homes to filter your uploads. |
| Shared | Everyone receives the listing immediately, including open catalogues and future joiners. A gold **NEW** badge stays until the first preview. |
| Approval | Moderators can preview it in **Admin → Review submissions**. Approval shares it with everyone. Declining archives the file. |

Owners and level-4 operators upload directly to the shared catalogue and are exempt from the player quota. Online moderators receive submission and sharing notices. **Admin → Remove structure** archives shared imports after confirmation. Bundled builds are protected. Removing a listing leaves previously placed buildings intact. Personal imports are private and cannot be moderated through the shared list.

GUI uploads live inside the world's `housy` folder, grouped by mode. Keep the filenames intact because they identify the upload and owner. Removed GUI files go to the world's `housy/archive`. Earlier server-folder imports remain shared and go to `config/housy/archive` on removal. To retire a personal upload, an administrator can move the file from the world's `housy/Personal` folder outside the scanned folders and reload. Back up both the world and the server configuration.

Player uploads count across all three modes, including pending submissions. The server enforces a five-second upload cooldown at normal tick speed. It strips stored inventories and block entity data, rejects hazardous blocks such as command blocks and TNT, and omits materials outside its vanilla building palette. Check the skipped count before buying. This can affect decorations and machinery. Auto-pricing uses size and count, so consider **Approval** for public survival servers. A personal listing still places real blocks in the world.

### Trusted administrator files

Use only trusted files. Housy reads raw, gzip and zlib Java structure NBT. Older versions go through Minecraft's structure data fixer. Unknown blocks, including missing modded furniture, are omitted along with any attached block entity data. The catalogue reports the number skipped. The original file is unchanged. Newer structures are best effort. Unsupported properties or container items can be lost. Supported inputs include the following.

| Extension | Reader |
| --- | --- |
| .nbt | Java Edition structure block, first palette |
| .litematic | Packed block states with multiple regions, including negative extents |
| .schem | Sponge v1–v3, commonly exported by WorldEdit |
| .schematic | Classic MCEdit numeric block IDs and metadata |

Conversion of the three non-vanilla formats imports block geometry and states only. Containers, sign text, block entity data, biomes and entities from those formats are excluded. Legacy numeric IDs without vanilla equivalents can be lost. Bedrock structures, arbitrary NBT data and corrupted files are unsupported. Use distinct basenames across formats.

### From the server folder

1. Export a supported schematic. Place it in `config/housy/structures/`, for example `grand_oak_mansion.nbt`. Use only trusted files. Block entity contents are placed, entities are ignored, and the first palette is used. Limit each axis to 256 and the bounding volume to 500,000 block spaces.
2. Optionally put a PNG of the same name beside it (up to 800,000 bytes) for a static preview.
3. Run `/housy reload` with reload permission (level 2 by default). Connected clients receive the new list. Check server logs for rejected files. External entries shadow bundled files with the same relative path. Remove the external file and reload to restore a bundled one.

Optional `config/housy/overrides.json` uses filenames without extensions, including relative folders with forward slashes. Each field is optional. A fixed price stores its currency provider ID alongside the amount. The Y offset changes the starting preview height.

```json
{
  "grand_oak_mansion": { "name": "Oak Court", "price": 95000, "currency": "emeralds", "yOffset": 1 }
}
```

A price tagged for a different active currency is ignored in favor of the current automatic price; it is not converted or deleted. Untagged older fixed prices are treated as emerald overrides.

### Server config (housy-server.toml)

Edit `config/housy-server.toml` (or the world's serverconfig override) and restart or reload after config changes. The economy settings are:

| Key | Default | Purpose |
| --- | --- | --- |
| `currency` | `"auto"` | `auto` or a provider ID from the table above. Select `emeralds` to force the built-in currency. |
| `currencyRate` | `1.0` | Manual multiplier on base emerald prices, from 0.01 to 100000.0; used when auto-rate is off. |
| `autoRate` | `true` | Use the active provider's default price rate. |
| `customCoins` | `[]` | Custom item denominations in the form `"modid:item_id=value"`; values must be positive whole numbers and items must exist. |
| `sdmCurrencyId` | `""` | Optional SDM Economy currency name/ID. Blank selects the first registered SDM currency. |

For example, with valid items from your installed mods:

```toml
currency = "custom"
currencyRate = 1.0
autoRate = false
customCoins = ["modid:copper_coin=1", "modid:gold_coin=100"]
sdmCurrencyId = ""
```

Automatic prices still start with the base emerald formula
`basePrice × ((count + footprintWeight × W × L + volumeWeight × W × H × L) / 340)^exponent`,
with base 500, weights 1 and 0.02, exponent 1.4. Air variants and structure void contribute nothing to count. Rounding steps are 50, 100, 500 and 1,000. Tier thresholds are 2,500, 10,000 and 40,000. Tiers (**Small**, **Medium**, **Large**, **Mansion**) use the automatic base emerald quote, including the server percentage, before currency conversion or fixed price overrides. Prices and balances use long integers; the base quote is scaled by the effective currency rate and rounded to a whole currency unit, capped at 999,999,999,999.

### Adjust server prices

Open **Admin → Server prices** with price permission. Choose 25% to 200% in five-point steps, or click the percentage to type a whole number, then select **Apply changes**. Reset selects 100% and still requires Apply. The server saves `pricePercent` to its Housy configuration, recalculates the base emerald quotes before rounding, applies the active currency rate and refreshes all catalogues. Matching fixed price overrides are preserved. Existing placements are cancelled on refresh to prevent purchases at stale prices.

### Set one house’s price

Open **Admin → Edit houses → Fixed price** with price permission. Choose a house from the list, click its price, type a whole number from 1 to 999,999,999,999 in the active currency, then press **Save** or Enter. The list shows which houses use automatic or fixed pricing. **Use auto** removes the fixed price and its currency tag and restores the calculated amount, including the server percentage and currency rate.

The server saves the price and active currency ID in `config/housy/overrides.json` and refreshes every connected catalogue immediately. A fixed override applies only while its currency matches the active provider. Changes to prices cancel active placement previews. If you edit that file by hand, run `/housy reload` before making further changes in the editor. Existing names, Y offsets and unrelated entries are preserved.

### Rename a house

Select **Admin → Edit houses → Rename**, choose a house, click the name field and enter up to 48 characters. Press Enter or **Save**. **Reset** restores the name derived from the schematic filename. The world owner and level-4 operators have access by default. Creative mode alone does not grant editing permission.

The server saves display names in `config/housy/overrides.json` and updates the catalogue for everyone. The schematic ID, filename, thumbnail, price and placement offset stay the same.

## Development

Use JDK 21. Run `./gradlew build` for the JAR, `./gradlew runGameTestServer` for the server tests, and `./gradlew runClient` for the development client. Run the tests with default config and no overrides.

## Development Transparency

Hii everybody!! My name's Pumpkyy :> I'm a college student, and I **LOVE** both playing Minecraft and creating things for it.

I originally made these mods for my own gameplay :'> My bf and I play A LOT together, and I've always wanted our modpacks to have a bit more purpose, so we'll have more reason to keep playing and working towards things together. I looked around for mods with the mechanics I had in mind, but I couldn't quite find them :< so I thought, okay... I'll just try making my own, considering how powerful AI is these days (it's honestly scary T^T)

I wanna be really transparent about how I made them. I used AI (**mostly Astra 6.3**) for a big chunk of the coding and implementation. On my end, I worked on the GUIs, layered the SFX, planned out the gameplay mechanics, and spent so much time experimenting, testing, and tweaking little details until it felt right. It's really not a "one prompt and you're done" type of thing T^T

***UPDATE: im learning how to use blockbench now! (i think im pretty good at design, and i wanna use that skill instead of blindly relying on AI, i just need to get used to the interface of blockbench) I'll be remodeling and redesigning the assets myself, now that I have more free time before classes start this January, ngl blockbench is so fun, i wish i knew about this sooner. All of these new designs, along with some new mechanics will drop in the major 2.0.0+ update***

I'll NEVER say my work is on the same level as what mod studios do, I'll **forever be way below that**. Still, I didn't wanna publish something rushed that looks like zero effort went into it. 😭

I'm still learning, and I'm DEFINITELY NOT an experienced mod dev. Profit was never the main goal. I really just wanted something fun for me and my BF to play, and somewhere along the way I thought, "hmm, maybe other people would enjoy this too."

There'll probably be bugs and things that could be done better, but I genuinely wanna keep improving these mods. **Constructive feedback and suggestions are always welcome**, and I hope to learn a lot from the community along the way!

<p align="center">Lastly, tysm for being here and trying my little projects! Little by little, I wanna learn to do more of it myself, so I hope you'll stick around while I figure it out :'&gt; 🧡</p>
