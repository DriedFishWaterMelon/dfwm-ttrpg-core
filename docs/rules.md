# How this mod differs from the free 5E rules

The mod follows the System Reference Document 5.2.1. Minecraft runs in real time and has far more fights a day, so some rules had to change.
`/ttrpg gamemode balanced`, `adapted` (the default) or `original` chooses how close you play; each setting can also be changed on its own (see [settings.md](settings.md)).
Everything not listed here is meant to work as written. If it doesn't, that is a bug.

## Fighting

| In the rules | In this mod |
|---|---|
| Roll to hit against Armor Class. | Your hits always connect, and the d20 decides critical hits. Attacks on you always connect too: each point of Armor Class takes half a point of damage off, at most three quarters of a hit. |
| A round is 6 seconds. | "Once per turn" means once every second, about as often as you swing. What costs a whole action, and lasting damage and healing, act every 2 seconds. |
| Many effects last one turn. | They last 12 seconds, so they are worth using. Bursts of speed last 6. Stuns and fear stay short. |
| Attacks on you with disadvantage or advantage. | They deal 25% less or 25% more damage. |
| Armor Class is 10 plus armor, shield and Dexterity. | It starts at 0 and comes from Dexterity, classes, spells and feats. Worn armor and shields add nothing to it and work as in Minecraft, so armor from every mod counts. Barkskin makes it at least 7. |
| Hit points don't come back by themselves. | Food heals out of combat, up to half of your hit points and at least up to 10. The rest comes from Hit Dice, magic, potions and sleep. |
| Sneak Attack needs advantage or an ally next to the target. | It also works from behind, and on a target that fights someone else. |
| Stunned, Paralyzed and Incapacitated differ. | One state, "held": the creature can't move or act and is easy to hit. |
| Poisoned, Grappled, Deafened. | Poison is Minecraft's own. Grappling and deafness are left out. |
| Spells in an area hit everyone in it, friends too. | Other players and their creatures are spared, unless you hit each other. |
| A downed creature needs a Medicine check or magic. | A friend holds use on them for a few seconds, and they get up with 1 hit point. |
| Someone who is dying waits for the dice. | They can also hold the use feature key (`V`) for 3 seconds to give up and die. |
| Every hit on a downed creature is a failed death save. | At most one every 3 seconds, because several monsters often strike at once. |
| Opportunity attacks, reactions, ready. | Left out: they need turns. Reaction spells such as Shield are cast by hand, without the usual wait. |
| Graze works on a miss. | It works on weak or hindered swings. |
| Extra Attack gives one, two or three more attacks a turn. | You attack 35%, 75% or 120% faster, and draw bows faster too. |
| Bonuses such as Strength count the same for every weapon. | Slow weapons carry more of them, up to twice as much, because they hit less often. |
| Flurry of Blows gives two more strikes. | For one turn, each blow deals your martial arts die once more, or twice more from level 10. |
| Conjure Minor Elementals adds its dice to every hit. | Once every 2 seconds. |
| Sneak Attack once per turn. | All dice once every second, half of them on hits in between. |
| Quickened Spell once per turn. | Once every 12 seconds. |
| A cantrip with a save does nothing when resisted. | It deals half, because cantrips with an attack roll always hit here. |
| Quivering Palm works on one creature at a time. | Once every 12 seconds. |
| Bless helps every hit to connect, and Divine Favor adds to every hit. | They add damage, once per turn. |
| Sacred Weapon adds Charisma to hit. | It adds Charisma and Proficiency Bonus to the damage. |
| Holy Nimbus deals Charisma and Proficiency Bonus. | Half your level more. |
| Nick gives an extra attack. | Your attacks are faster for a moment. |

## Resting and health

| In the rules | In this mod |
|---|---|
| A Short Rest takes an hour. | Stand still for a few seconds, out of combat, then wait before the next one. |
| Many spells reach one more creature or last longer with a higher slot. | A higher slot adds damage, healing, creatures or health. Spells such as Bless, Hold Person and Hex gain nothing from one, and the wheel offers no choice for them. |
| Most spell slots return only with a Long Rest. | A Short Rest returns a few: slot levels worth a quarter of your level. |
| A Long Rest takes 8 hours. | Sleep in a bed through the night. |
| You rest to get things back. | A setting (`recoveryMode`) can replace Long Rests with cooldowns: every slot, use and Hit Die returns by itself, one at a time. Spell slots, class features, feats, species traits and Hit Dice can each have a way of their own. |
| Arcane Recovery, Natural Recovery and similar happen during a Short Rest. | They have their own button. |
| Exhaustion from hardship. | Each day after the third without sleep (Constitution save), every minute with an empty stomach, and every 30 seconds of freezing add a level, up to 5. |

## Materials and scrolls

| In the rules | In this mod |
|---|---|
| Material components, or a focus or pouch. | A focus of your class or a component pouch in the hotbar or off hand. New casters start with one. |
| Components with a price in gold. | Minecraft items: about 300 gold pieces are a diamond. Revivify takes a diamond, Stoneskin takes diamond dust. |
| Reading a scroll above your level can fail. | It always works. |
| Copying a spell takes a check, gold and hours. | It takes lapis lazuli, and always works. |
| Writing a scroll takes days and gold. | Paper, an ink sac, a spell slot and experience levels, at a Scribe's Table. |

## Magic items and gear

Simple gear is crafted. Magic items are found in treasure chests, and can be made craftable with a data pack.

| Item | In this mod |
|---|---|
| Potions of Healing | 2d4 + 2, 4d4 + 4, 8d4 + 8 and 10d4 + 20 hit points. Drink one, or use it on a friend. |
| Healer's Kit | Gets a downed friend up with 1 hit point at once, where the rules only stabilize them. 10 uses. |
| Alchemist's Fire, Acid, Holy Water | Thrown at one creature. There is no saving throw, because you have to aim. Holy Water hurts undead, and monsters that fire can't hurt count as fiends. |
| Antitoxin | Ends poison, and protects a character from it for 5 minutes. |
| Wand of Magic Missiles, Wand of Fireballs | 7 charges, and 1d6 + 1 return at sunrise. Hold use longer to spend up to 3. They never crumble. |
| Staff of Healing | 10 charges, and 1d6 + 4 return at sunrise. 1 to 4 charges cast Cure Wounds of that level, 5 cast Mass Cure Wounds. It has no Lesser Restoration. |
| Bag of Holding | Room for 54 stacks. Another Bag of Holding doesn't fit. |
| Immovable Rod | A block that can be set into the air and holds any weight. Using it again takes it back. |
| Goggles of Night | 18 blocks of Darkvision, or 18 more. The wearer switches it on in the feature wheel. |
| Boots of Elvenkind | Steps make no sound, Hide rolls with advantage, and monsters notice you only within 8 blocks unless you run or hit them. |
| Cloak of Protection | +1 to Armor Class and saving throws while you carry it. It takes no armor slot. |
| Decanter of Endless Water | A water bucket that never runs dry. Sneak and use it for a geyser: Strength save against 13, or 1d4 damage and thrown back. |

The Wand of Fireballs, the Staff of Healing and the Cloak of Protection need attunement: hold use for 2 seconds. Three of them work at once. Attuning to a fourth ends the oldest bond, so an item you lost never blocks you.

## Characters

| In the rules | In this mod |
|---|---|
| Levels come from adventure experience. | You pay Minecraft experience on the character sheet. |
| Prepared spells and masteries change after a Long Rest. | They change whenever you are out of combat. |
| Rage has to be kept going every turn. | It lasts a minute. |
| Wild Shape has many animals. | Wolf, bear and hawk. |
| Languages, tools, carrying weight, money. | Left out. Minecraft has its own crafting and trade. |

Class features left out, because they only matter around a table or need turns: Tactical Mind, Seeking Spell, Ritual Adept, Memorize Spell, Contact Patron, Fast Hands, Nature Magician,
Gift of the Protectors, Gaze of Two Minds, the illusion and disguise invocations, and the Grappler feat.

## Spells that are not in the mod

265 of the spells in the free rules are in. The rest need a game master, talking, travel to other worlds, or changes to the land that would let players tear up a server.

- **Questions and stories**: Augury, Commune, Contact Other Plane, Legend Lore, Identify, Speak with Dead, Speak with Plants, Zone of Truth, Geas, Modify Memory, Dream, Awaken, Planar Ally, Planar Binding.
- **Talking and messages**: Message, Sending, Animal Messenger, Comprehend Languages, Tongues, Telepathic Bond, Magic Mouth, Illusory Script, Enthrall, Glibness.
- **Looking like something else**: Disguise Self, Seeming, Silent Image, Major Image, Programmed Illusion, Project Image, Hallucinatory Terrain, Mirage Arcane, Arcanist's Magic Aura, Nondetection, Sequester.
- **Other worlds and hidden rooms**: Plane Shift, Gate, Astral Projection, Demiplane, Magnificent Mansion, Rope Trick, Magic Jar.
- **Travel already covered by other spells**: Teleportation Circle, Transport via Plants, Tree Stride, Arcane Eye, Instant Summons, Floating Disk.
- **Changing land, buildings and things**: Move Earth, Control Water, Stone Shape, Meld into Stone, Creation, Fabricate, Arcane Lock, Guards and Wards, Hallow.
- **Little to do in Minecraft**: Purify Food and Drink, Detect Poison and Disease, Find Traps, Gentle Repose, Locate Animals or Plants.
- **Would copy a spell the mod has, or need far too much**: Reincarnate, True Resurrection, Contingency, Simulacrum, Shapechange, Animal Shapes.
