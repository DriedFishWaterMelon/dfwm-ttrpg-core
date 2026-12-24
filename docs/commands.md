# Commands

"Operator" means permission level 2, the same as `/gamemode`. Command blocks and the server console can only use the commands marked with a star. The others need a player to run them.

## For everyone

| Command | What it does |
|---|---|
| `/ttrpg info` | Your species, class, level, hit points, Armor Class and proficiency bonus |
| `/ttrpg roll <skill or ability>` | Rolls a check, such as `/ttrpg roll stealth` or `/ttrpg roll wis` |
| `/ttrpg rest short` | Starts a Short Rest, like the button on the character sheet |
| `/ttrpg accept` | Says yes when another player wants to take you along, for example with Teleport |

## For operators

| Command | What it does |
|---|---|
| `/ttrpg gamemode` * | Shows which game mode is in use |
| `/ttrpg gamemode balanced`, `adapted` or `original` * | Changes every setting the three game modes disagree about. Only for the owner of a singleplayer or LAN world while cheats are on, and on a separate server operators of level 4, and for the console, not for command blocks. See [settings.md](settings.md) |
| `/ttrpg inspect` | What the mod thinks of the monster you look at or the item you hold, and which file says so |
| `/ttrpg addons` * | Counts what was loaded and lists every mistake in data files |
| `/ttrpg level` | Gives you one character level for free |
| `/ttrpg rest long` | Finishes a Long Rest at once |
| `/ttrpg reset` | Deletes your character, so you can make a new one |
| `/ttrpg reset <player>` * | Does the same for another player. Levels are not given back |

After changing data files, run `/reload` and then `/ttrpg addons`.

## Protecting one creature

`/tag <creature> add dfwm_ttrpg.uncontrollable` protects a single creature from spells that would hold, charm, frighten or put it to sleep. This is a normal Minecraft tag, so it also works in functions and on spawned creatures.
