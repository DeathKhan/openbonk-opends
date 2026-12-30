# OpenBonk OpenDS

OpenDS brings a second screen to [OpenBonk](https://github.com/martin2844/OpenBonk), the community Android port of Megabonk. The goal is to keep the fight on the upper display and put a live map and compass within thumb’s reach below.

**OpenDS is still in development.** There’s no OpenDS APK to install yet. We’re targeting Android handhelds that let apps use each display independently.

[See both screens](https://deathkhan.github.io/openbonk-opends/) · [Read the developer notes](opends/README.md)

## What can I play today?

| Your device | Where to start |
| --- | --- |
| AYN Thor | [OpenBonkDS releases](https://github.com/Maddex712/OpenBonkDS/releases) · [Dual-screen player guide](https://github.com/Maddex712/OpenBonkDS/blob/main/GUIDE.md) |
| Retroid Pocket Duo Lite Plus or another compatible Android device | [OpenBonk releases](https://github.com/martin2844/OpenBonk/releases) · [Single-screen installation guide](https://github.com/martin2844/OpenBonk/blob/main/docs/install/en.md) |

These are separate projects. Both require your own compatible Steam copy of Megabonk. If you’re waiting for dual-screen play on the Duo, watch [OpenDS releases](https://github.com/DeathKhan/openbonk-opends/releases).

## A run on the Duo

These captures show **Bonk Duo**, a separate test build based on OpenBonkDS v0.1.45-ds.5. They illustrate the layout we’re aiming for in OpenDS.

<p align="center">
  <img src="docs/shots/run-top.png" width="640" alt="Top screen showing combat in the Forest"><br>
  <img src="docs/shots/run-bottom.png" width="400" alt="Lower touchscreen showing the map and compass during the same run">
</p>

## Import your game files

**Already used DroidDeck?** If you prepared Megabonk in Ports, look in `Downloads/DroidDeckPorts` for `Megabonk.zip` and skip to step 3. Importing the ZIP only transfers game files. It doesn’t sync saves.

1. Install the app you chose above on your handheld. On your computer, open Megabonk in Steam and choose **Manage → Browse local files**.
2. Zip the whole `Megabonk_Data` folder. Open the ZIP to check that you can see that folder at the top level. Copy the ZIP to **Downloads** on the handheld.
3. In **Game**, tap **Megabonk game files ZIP** and choose the ZIP. **Import prepared Android data** is for an existing Android bundle.
4. Keep the launcher open while it prepares the textures. Once the files are ready, choose your input under **Controls**, then return to **Game → Play**.

<img src="docs/shots/setup.png" width="640" alt="Bonk Duo’s OpenBonkDS launcher before import, with Megabonk game files ZIP highlighted and Play disabled">

If your ZIP exceeds 1 GiB, follow the [smaller ZIP instructions](https://github.com/martin2844/OpenBonk/blob/main/docs/install/en.md#create-the-game-data-zip). Before switching builds, use **Game → Save profile → Export profile** and keep the backup outside the app.

## Contributing

Start with the [OpenDS module](opends/README.md) for the display code, map rendering and tests. The new module is [GPL-3.0-or-later](opends/LICENSE). Upstream files retain their original terms.

Thanks to [martin2844](https://github.com/martin2844/OpenBonk) for OpenBonk and [Maddex712](https://github.com/Maddex712/OpenBonkDS) for OpenBonkDS. This unofficial project does not include Megabonk game data.
