# driedfishwatermelon's ttrpg core

Tabletop roleplaying characters in Minecraft: create one, pick a class, level up to 20, cast spells, and fight in real time. 5E compatible, and made to be the base of a modpack.

Minecraft 1.20.1, Forge 47. Nothing else is needed. Install it on the server and on every client.

## What is in it

- 12 classes with one subclass each, 9 species, 4 backgrounds, over 250 spells
- Armor Class, saving throws, advantage, conditions, concentration, resting, death saves
- Spell scrolls, a wizard's spellbook, focus items and costly materials
- Swings hit when they connect. Dice decide critical hits, saves and damage

## How to play

1. Open your inventory and click the d20 to make a character.
2. Hold `Z` to choose a spell and press `R` to cast it.
3. Hold `X` to choose a feature and press `V` to use it.
4. Click the d20 again for your character sheet. You rest and level up there, and a level costs Minecraft experience.

All keys can be changed in Minecraft's controls.

## Making it yours

| I want to | Read |
|---|---|
| know what differs from the original rules | [docs/rules.md](docs/rules.md) |
| set the mod up for my modpack, or change monsters, items and features | [docs/modpacks.md](docs/modpacks.md) |
| look up a setting | [docs/settings.md](docs/settings.md) |
| look up a command | [docs/commands.md](docs/commands.md) |
| add classes, species or spells with files | [docs/addons.md](docs/addons.md) |
| use the mod from the code of my own mod | [docs/api.md](docs/api.md) |

[docs/examples](docs/examples) has two small data packs to copy and change.

## Building

Run `gradlew build` with Java 17. The jar appears in `build/libs`.

## Licence and credits

The code is under the [MIT licence](LICENSE). The rules come from the System Reference Document 5.2.1, which is under CC BY 4.0, and the sounds come from CC0 recordings. [CREDITS.md](CREDITS.md) has the full text and the names. If you share the mod or parts of it, keep both files with it.

This mod is not affiliated with or endorsed by the publisher of those rules.
