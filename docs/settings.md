# Settings

There are two kinds: the rules of a world, which count for everyone in it, and what each player likes for themselves. Both can be changed inside the game, in the settings window: press Settings on the character sheet, or open the list of mods, pick this one and press Config. The rules can only be changed by the owner of a singleplayer or LAN world while cheats are on, and on a separate server operators of level 4.

## The rules of a world

Every rule that Minecraft made us change is a setting. They are in `serverconfig/dfwm_ttrpg-server.toml` in the world folder. To give all new worlds of your pack the same settings, copy that file to the `defaultconfigs` folder.

There are three game modes, from the most balanced to the closest to the tabletop rules: `balanced`, `adapted` (the default) and `original`. Pick one in the settings window, for all rules, for one section or for a single rule. `/ttrpg gamemode balanced`, `adapted` or `original` does it for all rules, for the same people and the server console. A mode only changes settings whose three values differ, so your other changes stay.

Changes made in the window or with the command count at once for everyone who is online. After editing the file by hand, players see the new numbers in their windows when they join again. Single monsters, items and features are changed with files, see [modpacks.md](modpacks.md).

### systems

Switches for whole systems, for packs in which another mod does the same job. More of them are elsewhere: enableDeathSaves for falling, spellsNeedFocus and spellsCostMaterials for components, monsterSaves for the saves of monsters.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `armorClass` | true | true | true | `true`, `false` | When false Armor Class does nothing. Worn armor always protects as in plain Minecraft. |
| `exhaustion` | true | true | true | `true`, `false` | When false nobody is ever exhausted. |
| `classesChangeHealth` | true | true | true | `true`, `false` | When false everyone keeps the 20 hit points of Minecraft at every level, times hitPoints below. Spells such as Aid still add some. |
| `playersChooseMagicLook` | true | true | true | `true`, `false` | Players can give all of their magic another look, such as green fire, and everyone sees it. When false every spell looks like what it does. |

### recovery

How spell slots, limited uses and Hit Dice return: by resting, or by themselves. recoveryMode is for everything, and the settings below it can choose another way for one kind of thing. The times only count for what is set to COOLDOWNS. Files of packs can give single features a time of their own.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `recoveryMode` | COOLDOWNS | RESTS | RESTS | `RESTS`, `COOLDOWNS`, `ALL_AT_ONCE` | How everything returns that a character runs out of. The settings after this one can choose another way for spell slots, class features, feats, species traits or Hit Dice. RESTS: you sleep for a Long Rest and stand still for a Short Rest. COOLDOWNS: there are no Long Rests, and each slot and use returns by itself after the times below. ALL_AT_ONCE: there are no rests at all, and everything returns together after allAtOnceMinutes. |
| `spellSlotsReturn` | SAME | SAME | SAME | `SAME`, `RESTS`, `COOLDOWNS`, `ALL_AT_ONCE` | How spell slots return. SAME: as recoveryMode says. |
| `classFeaturesReturn` | SAME | SAME | SAME | `SAME`, `RESTS`, `COOLDOWNS`, `ALL_AT_ONCE` | How the uses of class features return, such as Rage, Second Wind and free castings from a class. SAME: as recoveryMode says. |
| `featsReturn` | SAME | SAME | SAME | `SAME`, `RESTS`, `COOLDOWNS`, `ALL_AT_ONCE` | How the uses of feats return, such as the free casting of Magic Initiate, the Boon of Fate and feats from addons. SAME: as recoveryMode says. |
| `speciesTraitsReturn` | SAME | SAME | SAME | `SAME`, `RESTS`, `COOLDOWNS`, `ALL_AT_ONCE` | How the uses of species traits return, such as a Dragonborn's breath, an elf's free castings and a human's Heroic Inspiration. SAME: as recoveryMode says. |
| `hitDiceReturn` | SAME | SAME | SAME | `SAME`, `RESTS`, `COOLDOWNS`, `ALL_AT_ONCE` | How Hit Dice return and how exhaustion goes away. SAME: as recoveryMode says. |
| `chargesReturn` | COOLDOWNS | EACH_DAY | EACH_DAY | `EACH_DAY`, `COOLDOWNS` | How the charges of wands and staffs return. EACH_DAY: some at every sunrise. COOLDOWNS: one at a time, after chargeSeconds. |
| `allAtOnceMinutes` | 10 | 10 | 10 | 1 to 1200 | Whatever is set to ALL_AT_ONCE returns this many minutes after the last time, outside of fights. |
| `slotSeconds` | 180 | 180 | 300 | 1 to 72000 | Until a level 1 spell slot returns. Every slot level has its own timer, and slots return one at a time. Warlocks wait half as long, because they have so few. |
| `slotSecondsPerLevel` | 60 | 60 | 110 | 0 to 72000 | Added for each slot level above 1. With 180 and 60, a level 5 slot takes 420 seconds. |
| `usesSeconds` | 600 | 600 | 1200 | 1 to 72000 | Until all uses of a class feature are back. They return one by one: with 600, a feature with 4 uses gets one every 150 seconds. |
| `featSeconds` | 600 | 600 | 1200 | 1 to 72000 | The same for feats. |
| `speciesTraitSeconds` | 600 | 600 | 1200 | 1 to 72000 | The same for species traits. |
| `quickUsesSeconds` | 300 | 300 | 600 | 1 to 72000 | The same for everything that a Short Rest refills, such as Action Surge and Monk's Focus. |
| `hitDiceSeconds` | 900 | 900 | 1200 | 1 to 72000 | Until all Hit Dice are back. They return one by one. |
| `exhaustionSeconds` | 600 | 600 | 1200 | 1 to 72000 | Until one level of exhaustion is gone. |
| `chargeSeconds` | 180 | 180 | 300 | 1 to 72000 | Until one charge of a wand or staff returns, when chargesReturn is COOLDOWNS. |
| `cooldownsInFights` | true | true | false | `true`, `false` | Whether time also counts during a fight. When false all timers pause until it is over. Charges of wands and staffs never pause. |
| `shortRestsToo` | true | true | true | `true`, `false` | Short Rests still work and bring back what they always do, on top of the timers. |
| `sleepRestoresToo` | false | false | false | `true`, `false` | Sleeping through the night still is a Long Rest that brings back everything at once. |

### combat

How weapons and spells work in a fight.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `weaponDamageMode` | MODPACK_NATIVE | MODPACK_NATIVE | MODPACK_NATIVE | `MODPACK_NATIVE`, `AUTO_DICE_AVG` | MODPACK_NATIVE keeps the damage of weapons as Minecraft and other mods made them. AUTO_DICE_AVG rolls dice with the same average. |
| `abilityModDamageScale` | 1.0 | 1.0 | 1.0 | 0.0 to 5.0 | How much of Strength or Dexterity is added to weapon damage. 1.0 is the whole bonus. |
| `slowWeaponsHitHarder` | true | true | false | `true`, `false` | Strength, Dexterity, Rage and similar bonuses count more on slow weapons and less on fast ones, so an axe or a bow gains as much from them as a sword does. |
| `resistedCantripsHurt` | true | true | false | `true`, `false` | A cantrip that is resisted still deals half damage. Other cantrips always hit here, so Sacred Flame and similar would fall behind. |
| `sneakAttackBetween` | true | true | false | `true`, `false` | Sneak Attack deals half of its dice when it is used again before its wait is over. When false it does nothing until then. |
| `castCooldownTicks` | 30 | 30 | 120 | 0 to 1200 | Wait between spells (20 = 1 second). Quick spells such as Shield, Healing Word and Misty Step ignore it. In the original rules you cast once per turn of 6 seconds. |
| `damageBreaksConcentration` | true | true | true | `true`, `false` | Taking damage can end the spell you concentrate on, unless you make a Constitution save. |
| `playersAreAllies` | true | true | false | `true`, `false` | Magic leaves other players, their pets and their summoned creatures alone, unless that player and the caster hit each other in the last seconds. Turn it off for player against player, or for friendly fire. |
| `playersAreAsked` | true | true | true | `true`, `false` | Teleport, Raise Dead and Resurrection ask other players in the chat before they carry them away. When false they come along at once. |
| `wizardsLearnSpells` | true | true | true | `true`, `false` | Wizards write spells into a spellbook and prepare only from it. When false they can prepare any wizard spell. |

### armor

What Armor Class does. It comes from Dexterity, classes, spells and feats. Worn armor and shields add nothing to it and protect as in plain Minecraft. Attacks are blows and shots of creatures; explosions, spells and everything in the damage tag dfwm_ttrpg:ignores_armor_class skip it.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `damagePerArmorClass` | 0.5 | 0.5 | 0.5 | 0.0 to 100.0 | Damage that each point of Armor Class takes off every attack. Raise it in packs whose monsters hit much harder. |
| `armorClassMostPercent` | 75 | 75 | 75 | 0 to 100 | Armor Class never takes off more than this share of an attack, so weak monsters still hurt. |
| `disadvantagePercent` | 25 | 25 | 25 | 0 to 100 | Attacks on a character deal this much less damage when the attacker has disadvantage, and this much more when it has advantage. |
| `playersRollToHit` | false | false | true | `true`, `false` | Weapon hits of characters roll a d20 against the Armor Class of the monster and can miss. When false every swing that connects hits. |

### materials

What spells need besides slots.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `spellsNeedFocus` | true | true | true | `true`, `false` | Many spells need a focus of the class or a component pouch in the hotbar or off hand. Items count through the item tags dfwm_ttrpg:focus/arcane, druidic, holy, musical and any. |
| `spellsCostMaterials` | true | true | true | `true`, `false` | Some spells need something precious, such as a diamond for Revivify. Files of spells can change what. |
| `scrollsNeedTable` | true | true | true | `true`, `false` | Writing a scroll, and learning a spell from one, takes a Scribe's Table. When false you can also write on the character sheet, and learn by sneaking while you read. Casting from a scroll works anywhere. |
| `scrollsCanFail` | false | false | true | `true`, `false` | Reading a scroll above your own spell level, or copying one into a spellbook, takes a check, and the scroll is lost when it fails. |
| `scrollCostPercent` | 100 | 100 | 100 | 0 to 1000 | Experience levels to write a scroll, in percent: 2 for a level 1 spell up to 30 for level 9. |
| `scrollLootChance` | 10 | 10 | 10 | 0 to 100 | Chance in percent that a treasure chest holds a spell scroll. Works for chests of other mods too, and not in villages. |

### magicItems

Potions, wands and other magic items.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `magicItemLootChance` | 8 | 8 | 8 | 0 to 100 | Chance in percent that a treasure chest holds a magic item out of the item tag dfwm_ttrpg:treasure. Works for chests of other mods too, and not in villages. 0 turns it off. |
| `attunementLimit` | 3 | 3 | 3 | 0 to 100 | How many strong magic items work for a character at once. With 0 there is no attunement, and all of them work. |
| `chargesReturnPercent` | 100 | 100 | 100 | 0 to 1000 | How many charges wands and staffs get back each day, in percent. It only counts while chargesReturn is EACH_DAY. |

### world

What the world does to characters.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `nightsWithoutSleep` | 0 | 3 | 1 | 0 to 100 | After this many days without sleep each further day can add a level of exhaustion, unless you make a Constitution save. 0 turns it off. |
| `exhaustionFromHungerAndCold` | true | true | true | `true`, `false` | An empty stomach adds a level of exhaustion every minute, and freezing every 30 seconds, up to 5 levels. |

### time

How long a turn of the original rules is in Minecraft. Three numbers, because longer effects are fun and longer waits are not.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `turnEffectSeconds` | 12 | 12 | 6 | 1 to 120 | How long effects of one turn last, such as Action Surge, Reckless Attack or the Shield spell. Bursts of speed last half as long. Stuns and fear are not changed by it. |
| `oncePerTurnSeconds` | 1 | 1 | 6 | 0 to 120 | Wait between bonuses that work once per turn, such as Sneak Attack. In one second you swing about as often as in one turn of the original rules. |
| `readyAgainSeconds` | 6 | 6 | 6 | 0 to 120 | Wait before a power without limited uses is ready again, such as Dash. |

### health

Getting healthy without magic.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `foodHealingLimit` | 50 | 50 | 0 | 0 to 100 | Food heals characters up to this share of their maximum hit points, but at least up to 10 unless it is 0. The rest comes from Hit Dice, magic, potions and sleep. |
| `foodHealsInFights` | false | false | false | `true`, `false` | Whether food also heals during a fight. |
| `foodHealingSpeed` | 1.0 | 1.0 | 1.0 | 0.0 to 20.0 | Food heals a share of the maximum hit points, so large characters don't wait longer. This multiplies it. |
| `fightSeconds` | 10 | 10 | 10 | 0 to 600 | A fight is over when this many seconds passed without a hit and without an enemy hunting you. |
| `shortRestSlots` | 0 | 25 | 0 | 0 to 100 | Spell slots that come back with a Short Rest, for classes that only regain them with a Long Rest: slot levels in percent of the character level, up to level 5 slots. |

### rests

Falling, resting and healing.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `enableDeathSaves` | true | true | true | `true`, `false` | At 0 hit points you are downed and roll to stay alive. When false you die like in plain Minecraft, and another mod can do its own knock-out. Whoever is down at that moment gets up. |
| `secondsBetweenDeathFailures` | 3 | 3 | 0 | 0 to 60 | At most one failed death save in this many seconds, so a group of monsters doesn't kill a downed player at once. A single hit as large as the maximum hit points still kills. |
| `helpUpSeconds` | 4 | 4 | 6 | 0 to 60 | Hold use on a downed player for this long to get them up with 1 hit point. 0 turns it off. |
| `giveUpSeconds` | 3 | 3 | 3 | 0 to 60 | A downed player who holds the use feature key (V) for this long gives up and dies. 0 turns it off. |
| `shortRestSeconds` | 6 | 6 | 60 | 1 to 3600 | How long to stand still for a Short Rest. |
| `shortRestCooldownSeconds` | 300 | 300 | 600 | 0 to 72000 | Wait between Short Rests. |
| `longRestBedSeconds` | 30 | 30 | 60 | 5 to 600 | Sleeping through the night is a Long Rest. When others keep the night from passing, this many seconds in bed count as one too. Species that don't sleep need half. |
| `longRestCooldownSeconds` | 1200 | 1200 | 1200 | 0 to 72000 | Wait between Long Rests while the night doesn't pass (1200 = one Minecraft day). Sleeping through the night always counts. |

### monsters

Saving throws of monsters. Single monsters are set with files, see [modpacks.md](modpacks.md).

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `monsterSaves` | FILES | FILES | FILES | `FILES`, `FIXED`, `OFF` | FILES uses the files of packs, and works a bonus out from health, damage and speed where there is none. FIXED gives every monster the bonus below. OFF means spells always work fully; bosses still can't be controlled. |
| `monsterFixedSave` | 2 | 2 | 2 | -10 to 30 | The bonus of every monster when monsterSaves is FIXED. |
| `monsterSaveBonus` | 0 | 0 | 0 | -20 to 30 | Added to every saving throw of every monster. Raise it when spells are too reliable in your pack. |
| `bossHealth` | 200 | 200 | 200 | 0 to 1000000 | Creatures with at least this much maximum health count as bosses that can't be held, charmed or turned into something else, even when no file or tag says so. Raise it in packs where ordinary monsters are this tough. 0 turns it off. |

### balance

Numbers for the whole pack.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `hitPoints` | 1.0 | 1.0 | 1.0 | 0.1 to 20.0 | Multiplies the maximum hit points of characters. |
| `spellDamage` | 1.0 | 1.0 | 1.0 | 0.0 to 50.0 | Multiplies the damage of spells and powers. |
| `healing` | 1.0 | 1.0 | 1.0 | 0.0 to 50.0 | Multiplies the healing of spells, powers, Hit Dice and the Potions of Healing. |
| `saveDifficulty` | 0 | 0 | 0 | -20 to 30 | Added to what others must roll against the spells and powers of characters. |

### progression

Starting out and growing.

| Setting | balanced | adapted | original | Allowed | What it does |
|---|---|---|---|---|---|
| `giveHandbook` | true | true | true | `true`, `false` | Everyone gets the Adventurer's Handbook when they first join: a book to read about every class, subclass and spell. When false they have to craft it, out of a book and lapis lazuli. |
| `levelCap` | 20 | 20 | 20 | 1 to 20 | Highest character level. |
| `levelUpCost` | 5 | 5 | 5 | 0 to 100 | Minecraft experience levels per character level, up to 30 at once. With 5, reaching level 2 costs 5, level 3 costs 10, and level 7 and later cost 30. |

## What players change for themselves

These are in the tab "For me" and in `config/dfwm_ttrpg-client.toml` of each player. They change what that player sees and hears, never the rules. To give your pack other starting values, ship that file with it.

The tab also has "My magic looks like", which gives all magic of a character one look, such as green flames. Everyone sees it, so it is kept with the character on the server. `playersChooseMagicLook` turns it off.

### dice

The dice you roll, and what is said about them.

| Setting | Normal | Allowed | What it does |
|---|---|---|---|
| `dicePictures` | true | `true`, `false` | Shows your dice on the screen for a moment. |
| `diceInChat` | false | `true`, `false` | Also writes every roll in your chat. Nobody else sees it. |
| `dicePlace` | MIDDLE_RIGHT | `TOP_LEFT`, `TOP_MIDDLE`, `TOP_RIGHT`, `MIDDLE_LEFT`, `MIDDLE_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` | Where on the screen the dice appear. |
| `diceColor` | BONE | `BONE`, `MY_CLASS`, `RED`, `ORANGE`, `YELLOW`, `GREEN`, `TEAL`, `BLUE`, `PURPLE`, `PINK`, `GRAY` | What your dice are made of. A 20 still turns green and a 1 red. |
| `diceSize` | 1 | 1 to 3 | How large the dice are. 2 is twice as large. |
| `diceSeconds` | 2.0 | 0.5 to 20.0 | How long dice stay. Long texts stay a little longer. |
| `diceAtOnce` | 3 | 1 to 8 | How many rolls are shown at the same time. Older ones make room. |
| `diceSpin` | true | `true`, `false` | The numbers spin for a moment before the dice settle. |
| `diceText` | true | `true`, `false` | Words under the dice that say what came of the roll. |

### wheels

The spell wheel, the feature wheel and the quick bar.

| Setting | Normal | Allowed | What it does |
|---|---|---|---|
| `wheelDarkness` | 58 | 0 to 100 | How dark the wheels are, in percent. With 0 you see only the pictures. |
| `wheelSize` | LARGE | `LARGE`, `SMALL` | On a small screen the wheels are always small. |
| `wheelText` | true | `true`, `false` | The explanation below the wheel. |
| `releaseChooses` | true | `true`, `false` | Letting go of the key chooses what you point at. When off the wheel stays open until you click, so you never have to hold a key. |
| `walkWithWheel` | true | `true`, `false` | You can keep walking while a wheel is open. |
| `quickBar` | true | `true`, `false` | The nine places below the wheels. When off the number keys do nothing in a wheel. |
| `holdForCantrips` | true | `true`, `false` | Holding the cast key goes on casting a cantrip. |
| `sayWhatIsActive` | true | `true`, `false` | After you choose something, a line says what it is and which key uses it. |
| `sayWhatReturned` | true | `true`, `false` | In worlds with cooldowns, a line says when something you had run out of is back. |

### windows

The book and other things on your screen.

| Setting | Normal | Allowed | What it does |
|---|---|---|---|
| `accentColor` | MY_CLASS | `MY_CLASS`, `RUST`, `MAGENTA`, `TEAL`, `OLIVE`, `RED`, `JADE`, `BLUE`, `GREEN`, `PINE`, `CRIMSON`, `VIOLET`, `INDIGO` | The color of headings, bookmarks and the main button. Every class has its own unless you pick one. |
| `paper` | CREAM | `CREAM`, `GRAY`, `SKY`, `MINT`, `ROSE`, `LILAC`, `SAND` | The color of the pages. |
| `pagePictures` | true | `true`, `false` | The faint landscape at the top of the left page. |
| `dimBehind` | 63 | 0 to 100 | How dark the world is behind an open window, in percent. |
| `pageVolume` | 50 | 0 to 100 | How loud a page turns. 0 is silent. |
| `inventoryButton` | true | `true`, `false` | The d20 button in the inventory. The character key still opens the sheet when it is off. |
| `inventoryButtonX` | 0 | -400 to 400 | Moves the d20 button to the right, or to the left below 0. Use it when a button of another mod is in the way. |
| `inventoryButtonY` | 0 | -400 to 400 | Moves the d20 button down, or up below 0. |
| `armorTooltips` | true | `true`, `false` | Armor and shields say whether they are light, medium or heavy and whether you are trained. |
| `greenHearts` | true | `true`, `false` | Temporary hit points are green hearts. When off they stay yellow as in Minecraft. |

### magic

How spells look and sound to you.

| Setting | Normal | Allowed | What it does |
|---|---|---|---|
| `sparks` | 100 | 0 to 100 | How many small sparks fly around, in percent. Less is calmer and faster. The areas of spells stay visible. |
| `circlingMe` | true | `true`, `false` | Shields, spirits and blades that circle you are also shown in your own view. Others always see them. |
| `magicVolume` | 100 | 0 to 100 | How loud all sounds of this mod are, in percent. |

### darkvision

How seeing in the dark looks to you.

| Setting | Normal | Allowed | What it does |
|---|---|---|---|
| `darkvisionLook` | BLACK_AND_WHITE | `BLACK_AND_WHITE`, `PALE_COLORS`, `FULL_COLORS` | What you see with darkvision. In the original rules the dark has no colors. |
| `darkvisionBeyond` | 12 | 0 to 30 | How bright the night is beyond the reach of your darkvision, in percent. |
