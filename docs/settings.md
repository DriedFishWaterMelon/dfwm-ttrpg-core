# Settings

Every rule that Minecraft made us change is a setting. They are in `serverconfig/dfwm_ttrpg-server.toml` in the world folder. To give all new worlds of your pack the same settings, copy that file to the `defaultconfigs` folder.

`/ttrpg rules original`, `adapted` or `light` writes a whole set into the file. It only changes settings whose three values differ, so your other changes stay. You can also edit single lines. `adapted` is the default.

Settings apply to the whole server. Single monsters, items and features are changed with files, see [modpacks.md](modpacks.md).

## systems

Switches for whole systems, for packs in which another mod does the same job. More of them are elsewhere: enableDeathSaves for falling, spellsNeedFocus and spellsCostMaterials for components, monsterSaves for the saves of monsters.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `armorClass` | true | true | true | `true`, `false` | When false Armor Class does nothing. Worn armor always protects as in plain Minecraft. |
| `rests` | true | true | true | `true`, `false` | When false there are no Short and Long Rests. Sleeping changes nothing, and spell slots and uses return by themselves. |
| `minutesWithoutRests` | 10 | 10 | 10 | 1 to 1200 | When rests is false: slots and uses all return this many minutes after the last time, outside of fights. |
| `exhaustion` | true | true | true | `true`, `false` | When false nobody is ever exhausted. |
| `classesChangeHealth` | true | true | true | `true`, `false` | When false everyone keeps the 20 hit points of Minecraft at every level, times hitPoints below. Spells such as Aid still add some. |

## combat

How weapons and spells work in a fight.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `weaponDamageMode` | MODPACK_NATIVE | MODPACK_NATIVE | MODPACK_NATIVE | `MODPACK_NATIVE`, `AUTO_DICE_AVG` | MODPACK_NATIVE keeps the damage of weapons as Minecraft and other mods made them. AUTO_DICE_AVG rolls dice with the same average. |
| `abilityModDamageScale` | 1.0 | 1.0 | 1.0 | 0.0 to 5.0 | How much of Strength or Dexterity is added to weapon damage. 1.0 is the whole bonus. |
| `slowWeaponsHitHarder` | false | true | true | `true`, `false` | Strength, Dexterity, Rage and similar bonuses count more on slow weapons and less on fast ones, so an axe or a bow gains as much from them as a sword does. |
| `resistedCantripsHurt` | false | true | true | `true`, `false` | A cantrip that is resisted still deals half damage. Other cantrips always hit here, so Sacred Flame and similar would fall behind. |
| `sneakAttackBetween` | false | true | true | `true`, `false` | Sneak Attack deals half of its dice when it is used again before its wait is over. When false it does nothing until then. |
| `castCooldownTicks` | 120 | 30 | 20 | 0 to 1200 | Wait between spells (20 = 1 second). Quick spells such as Shield, Healing Word and Misty Step ignore it. In the original rules you cast once per turn of 6 seconds. |
| `damageBreaksConcentration` | true | true | false | `true`, `false` | Taking damage can end the spell you concentrate on, unless you make a Constitution save. |
| `playersAreAllies` | false | true | true | `true`, `false` | Magic leaves other players, their pets and their summoned creatures alone, unless that player and the caster hit each other in the last seconds. Turn it off for player against player, or for friendly fire. |
| `playersAreAsked` | true | true | true | `true`, `false` | Teleport, Raise Dead and Resurrection ask other players in the chat before they carry them away. When false they come along at once. |
| `wizardsLearnSpells` | true | true | false | `true`, `false` | Wizards write spells into a spellbook and prepare only from it. When false they can prepare any wizard spell. |

## armor

What Armor Class does. It comes from Dexterity, classes, spells and feats. Worn armor and shields add nothing to it and protect as in plain Minecraft. Attacks are blows and shots of creatures; explosions, spells and everything in the damage tag dfwm_ttrpg:ignores_armor_class skip it.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `damagePerArmorClass` | 0.5 | 0.5 | 0.5 | 0.0 to 100.0 | Damage that each point of Armor Class takes off every attack. Raise it in packs whose monsters hit much harder. |
| `armorClassMostPercent` | 75 | 75 | 75 | 0 to 100 | Armor Class never takes off more than this share of an attack, so weak monsters still hurt. |
| `disadvantagePercent` | 25 | 25 | 25 | 0 to 100 | Attacks on a character deal this much less damage when the attacker has disadvantage, and this much more when it has advantage. |
| `playersRollToHit` | true | false | false | `true`, `false` | Weapon hits of characters roll a d20 against the Armor Class of the monster and can miss. When false every swing that connects hits. |

## materials

What spells need besides slots.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `spellsNeedFocus` | true | true | false | `true`, `false` | Many spells need a focus of the class or a component pouch in the hotbar or off hand. Items count through the item tags dfwm_ttrpg:focus/arcane, druidic, holy, musical and any. |
| `spellsCostMaterials` | true | true | false | `true`, `false` | Some spells need something precious, such as a diamond for Revivify. Files of spells can change what. |
| `scrollsCanFail` | true | false | false | `true`, `false` | Reading a scroll above your own spell level, or copying one into a spellbook, takes a check, and the scroll is lost when it fails. |
| `scrollCostPercent` | 100 | 100 | 50 | 0 to 1000 | Experience levels to write a scroll, in percent: 2 for a level 1 spell up to 30 for level 9. |
| `scrollLootChance` | 10 | 10 | 10 | 0 to 100 | Chance in percent that a treasure chest holds a spell scroll. Works for chests of other mods too, and not in villages. |

## world

What the world does to characters.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `nightsWithoutSleep` | 1 | 3 | 0 | 0 to 100 | After this many days without sleep each further day can add a level of exhaustion, unless you make a Constitution save. 0 turns it off. |
| `exhaustionFromHungerAndCold` | true | true | false | `true`, `false` | An empty stomach adds a level of exhaustion every minute, and freezing every 30 seconds, up to 5 levels. |

## time

How long a turn of the original rules is in Minecraft. Three numbers, because longer effects are fun and longer waits are not.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `turnEffectSeconds` | 6 | 12 | 12 | 1 to 120 | How long effects of one turn last, such as Action Surge, Reckless Attack or the Shield spell. Bursts of speed last half as long. Stuns and fear are not changed by it. |
| `oncePerTurnSeconds` | 6 | 1 | 1 | 0 to 120 | Wait between bonuses that work once per turn, such as Sneak Attack. In one second you swing about as often as in one turn of the original rules. |
| `readyAgainSeconds` | 6 | 6 | 4 | 0 to 120 | Wait before a power without limited uses is ready again, such as Dash. |

## health

Getting healthy without magic.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `foodHealingLimit` | 0 | 50 | 100 | 0 to 100 | Food heals characters up to this share of their maximum hit points, but at least up to 10 unless it is 0. The rest comes from Hit Dice, magic, potions and sleep. |
| `foodHealsInFights` | false | false | true | `true`, `false` | Whether food also heals during a fight. |
| `foodHealingSpeed` | 1.0 | 1.0 | 1.0 | 0.0 to 20.0 | Food heals a share of the maximum hit points, so large characters don't wait longer. This multiplies it. |
| `fightSeconds` | 10 | 10 | 10 | 0 to 600 | A fight is over when this many seconds passed without a hit and without an enemy hunting you. |
| `shortRestSlots` | 0 | 25 | 50 | 0 to 100 | Spell slots that come back with a Short Rest, for classes that only regain them with a Long Rest: slot levels in percent of the character level, up to level 5 slots. |

## rests

Falling, resting and healing.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `enableDeathSaves` | true | true | false | `true`, `false` | At 0 hit points you are downed and roll to stay alive. When false you die like in plain Minecraft. |
| `secondsBetweenDeathFailures` | 0 | 3 | 3 | 0 to 60 | At most one failed death save in this many seconds, so a group of monsters doesn't kill a downed player at once. A single hit as large as the maximum hit points still kills. |
| `helpUpSeconds` | 6 | 4 | 2 | 0 to 60 | Hold use on a downed player for this long to get them up with 1 hit point. 0 turns it off. |
| `shortRestSeconds` | 60 | 6 | 3 | 1 to 3600 | How long to stand still for a Short Rest. |
| `shortRestCooldownSeconds` | 600 | 300 | 120 | 0 to 72000 | Wait between Short Rests. |
| `longRestBedSeconds` | 60 | 30 | 10 | 5 to 600 | Sleeping through the night is a Long Rest. When others keep the night from passing, this many seconds in bed count as one too. Species that don't sleep need half. |
| `longRestCooldownSeconds` | 1200 | 1200 | 600 | 0 to 72000 | Wait between Long Rests while the night doesn't pass (1200 = one Minecraft day). Sleeping through the night always counts. |

## monsters

Saving throws of monsters. Single monsters are set with files, see [modpacks.md](modpacks.md).

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `monsterSaves` | FILES | FILES | FILES | `FILES`, `FIXED`, `OFF` | FILES uses the files of packs, and works a bonus out from health, damage and speed where there is none. FIXED gives every monster the bonus below. OFF means spells always work fully; bosses still can't be controlled. |
| `monsterFixedSave` | 2 | 2 | 2 | -10 to 30 | The bonus of every monster when monsterSaves is FIXED. |
| `monsterSaveBonus` | 0 | 0 | 0 | -20 to 30 | Added to every saving throw of every monster. Raise it when spells are too reliable in your pack. |
| `bossHealth` | 200 | 200 | 200 | 0 to 1000000 | Creatures with at least this much maximum health count as bosses that can't be held, charmed or turned into something else, even when no file or tag says so. Raise it in packs where ordinary monsters are this tough. 0 turns it off. |

## balance

Numbers for the whole pack.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `hitPoints` | 1.0 | 1.0 | 1.0 | 0.1 to 20.0 | Multiplies the maximum hit points of characters. |
| `spellDamage` | 1.0 | 1.0 | 1.0 | 0.0 to 50.0 | Multiplies the damage of spells and powers. |
| `healing` | 1.0 | 1.0 | 1.0 | 0.0 to 50.0 | Multiplies the healing of spells, powers and Hit Dice. |
| `saveDifficulty` | 0 | 0 | 0 | -20 to 30 | Added to what others must roll against the spells and powers of characters. |

## progression

Character levels.

| Setting | original | adapted | light | Allowed | What it does |
|---|---|---|---|---|---|
| `levelCap` | 20 | 20 | 20 | 1 to 20 | Highest character level. |
| `levelUpCost` | 5 | 5 | 3 | 0 to 100 | Minecraft experience levels per character level, up to 30 at once. With 5, reaching level 2 costs 5, level 3 costs 10, and level 7 and later cost 30. |
