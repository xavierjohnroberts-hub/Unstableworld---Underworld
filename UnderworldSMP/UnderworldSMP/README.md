# UnderworldSMP (Paper 26.3)

An Underworld beneath the Nether, inspired by Unstable SMP.

## Build
Needs JDK 25 and Gradle 9.1 or newer (or just open the folder in IntelliJ IDEA and run the `build` task).

    gradle build

The plugin jar appears in `build/libs/UnderworldSMP-1.0.0.jar`. Drop it into your server's `plugins` folder and restart.

## How it plays
- **Getting in:** fall into the void under the Nether and you land in the Underworld instead of dying.
- **Blocks:** nobody can break or place blocks there without their own Soul Totem in the off-hand.
- **Soul Keepers:** guards hunt intruders. Kill them for Soul Fragments. If one lands a killing blow you are captured and held in the prison instead of dying.
- **The Forge:** right-click it holding a Totem of Undying (8 fragments) to make your Soul Totem, or holding netherite gear to soulforge it.
- **Getting out:** hold the Soul Totem in your main hand, sneak + right-click and stand still for 5 seconds. Dying also sends you home.

## Admin setup (ops)
1. `/underworld tp` to go there.
2. Build a forge, look at its centre block and run `/underworld setforge`.
3. Build a cage, stand inside and run `/underworld setprison`.
4. `/underworld keeper <player>` makes a player a Soul Keeper (can build, guards ignore them).
5. `/underworld give totem|fragment [player] [amount]`, `/underworld release <player>`, `/underworld reload`.

Costs, timers and forge recipes are in `plugins/UnderworldSMP/config.yml`.
