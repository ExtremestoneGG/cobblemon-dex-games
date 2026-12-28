# A tour of Dex Games

[Home](../README.md) · [Controls and compatibility](PLAY.md) · [Build instructions](BUILD.md)

These are in-game captures from an isolated Minecraft world with Cobblemon installed. The library was empty. The projection uses a test frame and the bag screens use example stacks. Select a screenshot for the full-size image.

## Floating displays

[![A floating display above a Minecraft path with the keyboard and mouse guide](images/floating-display.png)](images/floating-display.png)

Choose **Project** to anchor a display ahead of you. The colored outline indicates control. Turn to look around, press **Esc** to hand movement back to Minecraft, then approach and right-click to resume. You can leave the session running. Beyond the owner's viewing range the display retracts.

DexBoy uses one display. DexDS places the second panel at an angle to make it easier to aim at the touchscreen. Dex3DS keeps that layout with a wider upper panel. While aiming at the bottom panel, drag with the left button to use the stylus. The middle button acts as A and the right button remains B.

## Console homes

| Device | In hand | Creative inventory |
| --- | :---: | :---: |
| **DexBoy** | [![Yellow DexBoy and the single-screen GBA shelf](images/yellow-dexboy.png)](images/yellow-dexboy.png) | [![DexBoy search results](images/creative-dexboy.png)](images/creative-dexboy.png) |
| **DexDS** | [![Light blue DexDS showing the calendar and carousel](images/blue-dexds.png)](images/blue-dexds.png) | [![DexDS search results](images/creative-dexds.png)](images/creative-dexds.png) |
| **Dex3DS** | [![Purple Dex3DS showing the wide top panel and tiles](images/purple-dex3ds.png)](images/purple-dex3ds.png) | [![Dex3DS search results](images/creative-dex3ds.png)](images/creative-dex3ds.png) |

Search by device name to see all 16 colors. In a crafting grid, put a console and a different dye in any two slots. You can recolor a named console and keep its custom name. The console is a way to access your profiles. Recoloring or replacing it leaves your game data in place.

- **DexBoy** keeps the five GBA shortcuts, current selection and play options on one green LCD. Choose **On DexBoy** for handheld play.
- **DexDS** shows the clock, date and party count on top. Swipe the lower card or use the arrows to change games. The dots let you jump to a title.
- **Dex3DS** uses the upper display for the selected title and update status. Scroll the lower grid to pick a game. Imported icons come from local files.

## Pokédex and Scan

Start a supported title first. Open the guide with **P** from the handheld menu and check the title before browsing. Availability depends on the selected game and its progress.

| Device | What you can inspect |
| --- | --- |
| DexBoy | Scroll through the species list, open details, read the entry and check level-up moves. Compare regular and shiny artwork. |
| DexDS | Use the lower panel to navigate. Flip the sprite, compare shiny colors or select a move for its category, power, accuracy and PP where available. |
| Dex3DS | Browse species and the party. Look at the Cobblemon model, types, base stats and level-up moves. Party entries can show current HP, level, ability and held item. |

1. Select **Scan** on the device. Keep the matching console in your main hand.
2. Aim at a visible Pokémon within 16 blocks. Keep a clear line of sight for approximately two seconds. Look at another Pokémon to start a new reading.
3. Review the name, level and HP. Press **Enter** to return to the guide after a successful reading.
4. Check the **seen** and **caught** indicators separately. Viewing or scanning a species cannot add it to your party or grant capture credit. Dex3DS keeps field sightings in a local notebook alongside what the save reports. Availability in one edition does not guarantee that another edition supports the species.

## Campaign bags

[![Creative inventory showing all twenty campaign bag sprites](images/creative-bags.png)](images/creative-bags.png)

| Emerald · GBA | Black · DS | Moon · 3DS |
| :---: | :---: | :---: |
| [![Emerald shoulder bag](images/bag-emerald.png)](images/bag-emerald.png) | [![Black campaign bag](images/bag-black.png)](images/bag-black.png) | [![Moon campaign bag](images/bag-moon.png)](images/bag-moon.png) |

Use a local single-player world. Start the matching game and reach its map. Close in-game menus before transferring. Hold **Bag • [game name]** and right-click. A previous session may need a moment to resume in the background.

| Action | Result |
| --- | --- |
| Left-click a stack in the upper three rows | Withdraw the displayed stack. Right-click to take half. |
| Pick up a supported Minecraft item and click a free upper slot | Deposit the stack. Right-click to deposit one item. |
| Shift-click with an empty cursor | Request a quick transfer between inventories. |
| Scroll over the top grid or use the arrows | Change pages when there are more than 27 stacks. |

The upper grid represents items in the campaign. The lower grid and hotbar belong to your Minecraft player. Only items with a supported equivalent can move. Modified stacks, unavailable pockets and full inventories can block transfers. Wait for confirmation before switching games. The bag item itself stores no inventory, so making a copy cannot duplicate its contents.

## Engine settings

Open the cartridge menu and choose **Engines**. The three devices keep separate profiles. Start at native resolution, change one option at a time and press **Apply** before leaving.

| DexBoy | DexDS |
| :---: | :---: |
| [![Game Boy volume, frame rate, scale and filter](images/engine-gba.png)](images/engine-gba.png) | [![DS volume, frame rate, 3D resolution and filter](images/engine-ds.png)](images/engine-ds.png) |
| **Dex3DS** | **Advanced · Azahar** |
| [![3DS settings including Circle Pad range](images/engine-3ds.png)](images/engine-3ds.png) | [![3DS renderer, internal resolution and shader settings](images/azahar.png)](images/azahar.png) |

- **Frame rate** can blend video frames above the original game rate. This can leave trails. **Z** changes actual game speed and pauses audio in fast mode.
- **DexBoy** can scale pixel art with Scale2x. **DexDS** can increase 3D resolution while keeping the original 2D sprites.
- **Dex3DS** has a separate Circle Pad range. Open **Advanced** to change internal resolution, graphics API, texture filtering or shader behavior. The game renderer does not change the renderer used by Minecraft.
- Apply changes marked with an asterisk and allow the engine to restart. Check the active renderer with **Alt + 1**. Toggle a local performance trace with **Alt + 2**.

## Controls on the device

| DexDS | Dex3DS |
| :---: | :---: |
| [![DS help panel](images/controls-ds.png)](images/controls-ds.png) | [![3DS help panel](images/controls-3ds.png)](images/controls-3ds.png) |

[Full controls](PLAY.md#controls) · [Engine source and licensing](../THIRD_PARTY.md)
