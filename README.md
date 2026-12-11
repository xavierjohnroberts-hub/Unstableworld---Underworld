# UnderworldSMP (Paper 26.3)

An Underworld beneath the Nether, inspired by Unstable SMP.

## Build
Needs JDK 25 and Gradle 9.1 or newer (or just open the folder in IntelliJ IDEA and run the `build` task).

    gradle build

The plugin jar appears in `build/libs/UnderworldSMP-1.6.0.jar`. Drop it into your server's `plugins` folder and restart.

## How it plays
- **Getting in:** fall into the void under the Nether and you land in the Underworld instead of dying.
- **Blocks:** nobody can break or place blocks there without their own Soul Totem in the off-hand.
- **Soul Keepers:** guards hunt intruders. Kill them for Soul Fragments. If one lands a killing blow you are captured and held in the prison instead of dying.
- **The Forge:** right-click it holding a Totem of Undying (8 fragments) to make your Soul Totem, or holding netherite gear to soulforge it.
- **Shrines:** four shrines each hold one piece of the Soulkeeper's armour (trimmed netherite, Protection 5, Fire Protection 4, Projectile Protection 4). Right-click a shrine to take its piece; by default only the first player gets it.
- **Trial of the Forge:** right-click the Forge with an empty hand to begin. Slay 15 Soul Keepers, touch every shrine, defeat the Forge Guardian, then bring a netherite sword and 24 fragments to receive Soulbrand. Right-click the Forge empty-handed any time to hear your progress.
- **Getting out:** hold the Soul Totem in your main hand, sneak + right-click and stand still for 5 seconds. Dying also sends you home.

## Admin setup (ops)
1. `/underworld tp` to go there.
2. Build a forge, look at its centre block and run `/underworld setforge`.
3. Build a cage, stand inside and run `/underworld setprison`.
4. Build four shrines, look at each one's centre block and run `/underworld setshrine helmet` (then `chestplate`, `leggings`, `boots`). `/underworld resetshrine <piece>` refills one.
5. `/underworld keeper <player>` makes a player a Soul Keeper (can build, guards ignore them).
6. `/underworld give totem|fragment [player] [amount]`, `/underworld release <player>`, `/underworld reload`.

Costs, timers and forge recipes are in `plugins/UnderworldSMP/config.yml`.

## Resource pack
`resourcepack/UnderworldPack.zip` gives Soulbrand its custom texture. Players put it in their `resourcepacks` folder, or host it and set `resource-pack=` in `server.properties`. Without it, set `quest.custom-texture: false` in the config.

New terrain (sculk fields, basalt flats, obsidian shores, bone spires) only appears in chunks generated after updating.

## The Underworld's regions
Soul wastes, sculk fields, ashen badlands with green crystal spikes, warped and crimson groves, giant snowy forests, void islands, a lava sea with volcano islands, the Great Chasm (bottomless, near z -700) and the Labyrinth (x/z 800 to 1312). `/underworld places` shows the coordinates. To regenerate the world with these, stop the server, delete the `underworld` world folder and start it again.
