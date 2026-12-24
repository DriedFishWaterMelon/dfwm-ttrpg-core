# For pack makers

The mod works with other mods without any setup. This page is for changing what it does.

[examples/pack_rules](examples/pack_rules) is a small data pack that does everything on this page. To change classes, spells or species, see [addons.md](addons.md). All commands are in [commands.md](commands.md).

## Which game mode?

Run one of these in the game:

| Command | What you get |
|---|---|
| `/ttrpg gamemode balanced` | Made for modpacks. Spell slots, features and charges return on cooldowns, so every class keeps up all day and nobody needs a bed. |
| `/ttrpg gamemode adapted` | The default. Magic returns with rests, and the numbers fit Minecraft's many fights. |
| `/ttrpg gamemode original` | As close to the tabletop rules as Minecraft allows. Slow and dangerous. |

This writes the numbers into `serverconfig/dfwm_ttrpg-server.toml` in the world folder. You can then change each line on its own. Every line says what the three modes would use, and [settings.md](settings.md) lists them all.

To give all new worlds of your pack the same rules, copy that file to the `defaultconfigs` folder.

## What does the mod think of this monster or item?

Look at a monster, or hold an item, and run `/ttrpg inspect`. It shows every value and which file it comes from. "Automatic" means no file says anything, so the mod worked it out.

After changing a file, run `/reload`. `/ttrpg addons` lists files with mistakes.

## Monsters

Put a file with any name in `data/<your pack>/ttrpg/monsters/`:

```json
{
  "for": ["minecraft:zombie", "#minecraft:raiders"],
  "saves": {"str": 2, "wis": 6},
  "armor_class": 14,
  "resistances": ["cold"],
  "weaknesses": ["radiant"],
  "immunities": ["poison"],
  "uncontrollable": true,
  "spellcaster": false
}
```

| Field | Meaning | If no file says |
|---|---|---|
| `for` | One monster or several. With `#` it is a tag: a whole group | required |
| `saves` | Bonus to saving throws: `str dex con int wis cha` | Health gives con, damage and steadiness give str, speed gives dex. The other three are 0. Never more than 7 |
| `armor_class` | Only used when the setting `playersRollToHit` is on | From speed and armor |
| `resistances`, `weaknesses`, `immunities` | Half, double and no damage from spells and powers of these elements | Undead take half from poison and necrotic. What doesn't burn is immune to fire |
| `uncontrollable` | Can't be held, charmed, frightened or put to sleep | Members of the tag `dfwm_ttrpg:uncontrollable`, which holds all `forge:bosses` |
| `spellcaster` | Silence and Counterspell stop it | Members of the tag `dfwm_ttrpg:spellcasters` |

Write only what you want to change. Each value is looked up on its own:

1. A file that names the monster.
2. A file that names a group it is in.
3. Automatic.

If two files are equally close, yours wins over ours. Between two packs, the later name in the alphabet wins.

Settings for all monsters at once are in the settings file under `monsters`: one fixed bonus for all, no saves at all, or a bonus on top of everything.

## Items

`data/<your pack>/ttrpg/items/`:

```json
{
  "for": "minecraft:stick",
  "mastery": "topple",
  "finesse": true
}
```

| Field | Meaning | If no file says |
|---|---|---|
| `mastery` | The weapon trait: `cleave graze nick push sap slow topple vex`, or `none` | The tags `dfwm_ttrpg:weapon_mastery/<trait>`, then the kind of item and its attack speed |
| `finesse` | Can use Dexterity | The tag `dfwm_ttrpg:finesse_weapons`, or a light sword |
| `armor` | `none light medium heavy`. Decides who can wear it well | From how much the chestplate of the same set protects |

## Features and feats

`data/<your pack>/ttrpg/numbers/` changes the numbers of single features. One file can hold many:

```json
{
  "rage": { "seconds": 90, "strength": 1.5 },
  "action_surge": { "seconds": 20, "more_uses": 1 },
  "steady_aim": { "wait_seconds": 4 },
  "wild_shape": { "off": true }
}
```

| Field | Meaning |
|---|---|
| `seconds` | How long it lasts |
| `wait_seconds` | The wait before it works again |
| `more_uses` | Uses on top of what the rules give. May be negative. Only for features with limited uses |
| `uses_per_short_rest` | How many uses a Short Rest brings back. 1000 means all |
| `return_seconds` | Seconds until one use is back, where `recoveryMode` is `COOLDOWNS` |
| `strength` | 1 is normal, 1.5 is half as much again. Counts for its dice and bonuses |
| `off` | `true`: nobody has it |

The names are those that addons use for our features, such as `second_wind`. Feats have names too, such as `savage_attacker`. A field that means nothing for a feature is ignored. If two packs name the same feature, the later one in the alphabet wins, field by field.

One single creature can also be protected from spells that control it: `/tag <creature> add dfwm_ttrpg.uncontrollable`.

## Starting over

The Hourglass of New Beginnings (`dfwm_ttrpg:hourglass`) lets a player make their character anew. They can grow back to their old level for free. It has no recipe and is not in any chest: add it to a recipe, a quest, a shop or a loot table if your players should have it. `/ttrpg reset` is for operators and does not give the levels back.

## The handbook

Everyone gets the Adventurer's Handbook (`dfwm_ttrpg:handbook`) once, when they first join. It lists every class, subclass and spell, those of addons and packs too, so there is nothing to write yourself. A lost one is crafted from a book and lapis lazuli. Set `giveHandbook` to `false` when your pack already fills the first inventory, and hand it out in your own way.

## Players and each other

`playersAreAllies` decides whether magic spares other players. `playersAreAsked` decides whether Teleport and Raise Dead ask them first. `helpUpSeconds` and `secondsBetweenDeathFailures` decide how hard it is to save someone who is down, and `giveUpSeconds` how long a downed player holds the key to die at once. A creature with 200 health or more (`bossHealth`) counts as a boss that spells can't control, unless a file says otherwise.

## Cooldowns in place of rests

With `recoveryMode` set to `COOLDOWNS` nobody needs a bed. Every spell slot level, feature, and the Hit Dice have a timer of their own, and one comes back each time it runs out. The section `recovery` in [settings.md](settings.md) has the times. `recoveryMode` is for everything. `spellSlotsReturn`, `classFeaturesReturn`, `featsReturn`, `speciesTraitsReturn` and `hitDiceReturn` can each choose another way, so feats can have a cooldown while spell slots still need sleep. `chargesReturn` does the same for wands and staffs. Things to decide:

- `cooldownsInFights`: with `false` the timers pause during a fight, which makes slots as precious as in the original rules.
- `shortRestsToo`: Short Rests still give back what they always do. Turn it off when time alone should count.

Timers only run while the player is online. `ALL_AT_ONCE` is the simpler choice: everything returns together every few minutes.

## Next to other mods

- **One mod per job.** If another mod already knocks players out instead of killing them, turn `enableDeathSaves` off here or that part off there, or players see both. The same goes for rests, health from classes, exhaustion and focus items: each has its own switch.
- **Without our downed state.** With `enableDeathSaves` off nobody is ever downed by this mod: no lying down, no death saves, no helping up and no giving up. Spare the Dying and Revivify then have nobody to help. Raise Dead and Resurrection still bring back players who died.
- **Knock-out mods.** Most catch the last hit before we do, so theirs is the one players see. Our healing spells don't end their knock-out. If you want ours, turn theirs off.
- **Food and golden apples.** Mods that replace healing by food or yellow hearts win over ours. Hit Dice, spells and beds still heal. A body that mends by itself never ends our downed state; potions, spells, items and friends do.
- **Tough monsters.** If a mod gives monsters more health, look at `bossHealth` and `damagePerArmorClass`.
- **Keys.** Players start with `Z`, `X`, `R`, `V` and `K`. Other magic mods often use the same ones, and then both react. Choose free keys in the `options.txt` that comes with your pack.
- **Two sets of classes.** If your pack also has classes from another mod, players choose twice and get both.

## Armor

Worn armor and shields of every mod protect exactly as in Minecraft, and add nothing to Armor Class. Armor Class comes only from the character: Dexterity, classes, spells, feats and addons. Each point takes `damagePerArmorClass` (0.5) off every attack, up to `armorClassMostPercent` (75) of the hit. If monsters in your pack hit for 20 or more, raise the first one.

## Tags

| Tag | What it is for |
|---|---|
| Item tags `dfwm_ttrpg:focus/arcane`, `druidic`, `holy`, `musical` | Items that work as a spell focus of that kind, such as wands of another mod |
| Item tag `dfwm_ttrpg:focus/any` | Works for every class, like the component pouch |
| Item tag `dfwm_ttrpg:treasure` | Magic items that treasure chests can hold, see below |
| Damage tag `dfwm_ttrpg:ignores_armor_class` | Damage that Armor Class takes nothing off, such as spells and explosions |

Writing scrolls and learning from them takes a Scribe's Table (`dfwm_ttrpg:scribe_table`), which players craft. Change its recipe with a data pack like any other, or set `scrollsNeedTable` to false to do without it. Casting from a scroll works anywhere.

Spell scrolls appear in every loot table whose path starts with `chests/`, those of other mods included. `scrollLootChance` changes how often.

## Magic items

About `magicItemLootChance` percent of the same chests also hold a magic item. Which ones is the item tag `dfwm_ttrpg:treasure`. Add items of any mod to it, or replace it to take ours out. Uncommon items are found twice as often as rare ones, and rare ones twice as often as epic ones.

- `attunementLimit` is how many of the strongest items work for a character at once. With 0 nobody has to attune.
- `chargesReturnPercent` changes how fast wands and staffs recharge.
- `healing` also changes the Potions of Healing.
- To take an item out of your pack, remove its recipe or its entry in the tag.
- The contents of all Bags of Holding are in the world folder, in `data/dfwm_ttrpg_bags.dat`. A bag only names its space, so copies of one bag share the same contents.
