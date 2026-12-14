# SBA for Screaming BedWars 0.3.0

This branch targets the 0.3.0-SNAPSHOT Bukkit and universal builds of Screaming BedWars. It needs Java 17 or newer and a server compatible with that BedWars build. The previous 0.2.x API is incompatible.

## Installation

1. Stop the server and keep your working BedWars plugin installed. The Bukkit and universal builds use the plugin names `BedWars` and `ScreamingBedWars` respectively. Install only one of them.
2. Replace the existing SBA JAR in `plugins/` with `plugin/build/libs/SBA-2.0-all.jar`. Keep only one copy of SBA.
3. Restart and check for `SBA initialized using BedWars 0.3.0` and `Plugin has finished loading!` in the console.
4. Join a local arena, open a shop, buy an item, check team upgrades, then finish a game and join again.

SBA uses `plugins/SBA/shops/shop.yml` for items and `plugins/SBA/shops/upgradeShop.yml` for team upgrades. Give the upgrade shopkeeper the file name `upgradeShop.yml` in BedWars. The item shopkeeper can keep its default assignment.

An arena's named shop takes priority when its file exists in `plugins/SBA/shops/`. Otherwise SBA selects the upgrade shop if the file name contains `upgrade` (case insensitive), and the item shop for other names. If no file is assigned, SBA checks the shopkeeper's custom name. An empty shop uses the matching bundled menu in memory and logs a warning. Existing files stay in place.

SBA uses local arenas for its features. Remote arenas have no local players, world, or shop entities. Separate addons compiled against SBA's old game and team types need to be updated and recompiled.

## Building

Run `./gradlew :SBA:shadowJar :SBA:check` from this directory. By default the build looks for the sibling `../BedWars/plugin/bukkit/build/libs/BedWars-bukkit-0.3.0-SNAPSHOT-dev.jar`, then falls back to the Maven artifact. To build against another distributed 0.3.0 JAR, pass `-PbedWarsJar=/path/to/BedWars.jar`. Use the shaded BedWars JAR so the platform types match the running plugin.

## Features:

- Permanent Armor - saving player armor stats on death and loading them in after respawn cooldown
- Auto Equips armor for you after purchase
- Gives players wooden sword at start of the game
- Permanent Sword and Armor [TEAM] Enchantments
- Prevent Player from dropping swords.
- Hypixel store like prices
- EventListeners so that Players can't unequip Armor
- Downgrade Pickaxe and Axe each time player dies!
- Disable certain inventory movements and putting certain items in chest
- Purchase and purchase fail messages
- Team Upgrades store!
- Improved team upgrade shop to be like hypixel's upgrades
- Scoreboard system!
- Tab and player prefixing
- Disabled Armor and swords breaking
- Custom Titles
- Games Inventory GUI!
- Party System!
- Party Chat
- Automatic Spawner Upgrades
- Lobby Scoreboard!
- Shout Command!
- Blindess Trap!
- Heal Pool!
- Floating Rotating Generators!


## Credits
Special thanks to the [ScreamingSandals team](https://github.com/ScreamingSandals) and [NotFoundName](https://github.com/notfoundname) (for his XpWars addon that helped in the creation of this one). This wouldn't have been possible without them. 
