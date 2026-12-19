Auto Farmer Trader 2.0 (Fabric, client-side) - Minecraft 1.21.11

BUILD
 1. Install JDK 21.
 2. Generate a blank project at https://fabricmc.net/develop/template/
    (Minecraft 1.21.11, Yarn mappings, package com.example.autotrader), then copy this
    project's src/ folder over the generated one (replace fabric.mod.json too).
    If Gradle says a version in gradle.properties doesn't exist, use the exact
    versions the template page gives you.
 3. ./gradlew build  -> jar in build/libs/ (use the one WITHOUT -sources)

INSTALL
 Vanilla/Fabric launcher: jar + Fabric API into .minecraft/mods
 Lunar Client:
   1. Pick Minecraft 1.21.11 in the version selector and enable the Fabric add-on.
   2. Open the mods (cog) window and drag autotrader-2.0.0.jar into it.
      (Lunar's Fabric add-on already includes Fabric API.)
   3. If something conflicts with Lunar's own features, switch to Lunar's "Vanilla" add-on
      (still with mods) and launch again.

AUTO SELL
 When the inventory has no free slot the bot runs /sell (command editable in
 config/autotrader.json -> "sellCommand"), shift-clicks ONLY apples and golden carrots into the
 menu, closes it (like pressing ESC/E) and goes back to trading. If the inventory is still
 full afterwards (full of other items) it stops. Toggle it in the K menu.

USE
 K  - open the menu: tick the items you want, set a stock limit, Start/Stop.
 J  - start/stop without opening the menu.
 Keys can be rebound under Controls -> Auto Trader.
 Settings are saved to config/autotrader.json.
