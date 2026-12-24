# Addons with scripts

Files are enough for spells and for features made of known parts: more damage, a resistance, a button that casts something. Many subclasses do something nobody else does. For those, put a small script next to your files. It says what happens; the files keep saying what players read, at which level, and what it costs.

Scripts are written in JavaScript and run by the mod **KubeJS**, which has to be installed together with its two helpers Rhino and Architectury. On a server only the server needs it. Addons without scripts work without it.

[examples/grudge_keeper](examples/grudge_keeper) is a complete small subclass with a script of 30 lines. Copy it and change it.

## Where scripts go

In the same folder as the rest of your addon:

```
my_addon/
  pack.mcmeta
  data/
    example/
      ttrpg/subclasses/grudge_keeper.json
      kubejs/grudge_keeper.js
```

`/reload` reads both again, so you can change a script while you play.

## The idea

You wait for something to happen, for one feature:

```js
TTRPG.onHit('hold_grudge', hit => {
  hit.addDamage(hit.hero.roll('1d6'))
})
```

This runs when a character who has the feature `hold_grudge` lands a hit. In place of a feature you can name an option the player picked in a `choice`, or `'*'` for every character.

## Buttons

Give the feature a power with `"action": "script"`, and say what it does:

```json
{"type": "power", "uses": "proficiency", "returns": "long_rest", "action": "script"}
```

```js
TTRPG.onPower('hold_grudge', use => {
  let target = use.hero.target(16)
  if (target == null) use.refuse('Look at an enemy.')
  use.say('I will remember you')
})
```

`use.refuse(text)` stops and costs no use of the power. Call it before you change anything. The name is the `id` of the power. The first power of a feature can do without one and has the name of the feature. Powers in the options of a choice always need one.

For something that works by itself but that players may want to turn off, write `"switch": true` in place of `"action"`, and ask `hero.isOn('its_name')`.

## What you can wait for

| | When | What you can do with it, besides `hero` |
|---|---|---|
| `onPower` | A button is used | `say(text)`, `refuse(text)` |
| `onAttack` | Before the dice of a full weapon hit | `target`, `melee`, `weapon`, `advantage()`, `disadvantage()` |
| `onAttackRoll` | The die fell and it isn't enough. Where every blow lands: not enough for a critical hit | `die`, `missing`, `add(number)`, `target`, `melee` |
| `onHit` | A full weapon hit lands | `target`, `melee`, `critical`, `weapon`, `addDamage(number)`, `note(text)` |
| `onKill` | The character kills something | `target`, `melee` |
| `onHurt` | The character is hurt | `element`: such as `fire`, or empty, `damage`, `setDamage(number)`, `lessen(number)`, `melee`, `target`: who did it, or null |
| `onDodge` | An attack on the character does nothing: a shield, a miss, no damage left | `target`: who tried, `melee` |
| `onSkillRoll` | A skill or ability is rolled | `about`: such as `stealth`, `die`, `add(number)` |
| `onFailedSave` | A saving throw failed | `about`: such as `wis`, `die`, `missing`, `add(number)` |
| `onCast` | A spell was cast | `spell`, `slot` |
| `onRest` | A rest ended | `isLong` |
| `onDowned` | The character goes down | |
| `everySecond` | Every second | |

Three are for spells. Give the spell `"action": "script"` in its file, and name the spell in place of a feature, with its namespace: `TTRPG.onSpell('example:launch', cast => ...)`.

| | When | What you can do with it, besides `hero` |
|---|---|---|
| `beforeSpell` | Before it costs anything | `refuse(text)`, and everything you can read below |
| `onSpell` | The spell is cast. What its `shape` does happens as well | `target` or null, `x`, `y`, `z` (the spot), `slot`, `above` (levels above its own), `dc`, `mod`, `seconds`, `say(text)`, `resists(creature, 'wis')`, `whenOver(() => ...)`, `summon('minecraft:wolf', health, damage)`, `place(x, y, z, 'minecraft:stone')` |
| `onSpellHit` | For each creature it takes hold of | The same. `target` is the creature, `dealt` the damage it took from a `bolt` |

Two are about everyone, also monsters, so they take no name:

- `TTRPG.onAnyBlow(blow => ...)`: any creature hurts another. `attacker`, `target`, `melee`, `damage`, `setDamage(number)`, `lessen(number)`, `advantage()`, `disadvantage()`, and `armor(number)`, which takes off as much as that much Armor Class would.
- `TTRPG.onAnyHealing(healing => ...)`: any creature is healed. `target`, `amount`, `stop()`.

## The hero

`hero` is the player's character.

| | |
|---|---|
| `player`, `level`, `proficiency` | `player` is the Minecraft player |
| `weapon`, `armor`, `shield` | The weapon in hand, `light`, `medium`, `heavy` or empty text, and whether there is a shield |
| `mod('str')`, `score('str')` | Bonus and score of an ability |
| `has('name')` | Has this feature, or picked this option |
| `dc('str', 'dex')` | How hard it is to resist: 8, proficiency and the better of these abilities |
| `roll('2d6+wis')` | Rolls and shows the dice |
| `left('points')`, `max('points')` | Points of a `points` effect, or of ours: `focus`, `rage`, `channel_divinity`, `sorcery_points` |
| `spend('points', 1)` | Says `false` and takes nothing when there are too few |
| `regain('points', 1)` | |
| `number('name')`, `setNumber('name', 5)` | A number that stays with the character for good |
| `start('name', seconds)`, `start('name', seconds, number)` | Something runs for a while. Files can use the name in `when` |
| `isRunning('name')`, `power('name')`, `end('name')` | Whether it runs, the number it was started with, and stopping it. `end` says whether it was running |
| `oncePerTurn('name')`, `once('name', seconds)` | True at most once in that time |
| `isOn('name')` | Whether a power with `switch` is on |
| `cast('bless', 1)` | Casts a spell without paying, as with a slot of this level |
| `whyNot('bless')` | Why a spell would do nothing right now, or empty text |
| `useSlot(1)`, `regainSlot(1)` | Pays with a spell slot of at least this level, or gives back slots worth this many levels |
| `hurt(target, number, 'fire')` | Damage of an element |
| `strike(target, number)` | One more blow with the weapon in hand, with this much extra |
| `resists(target, 'wis', dc)` | The target rolls a saving throw |
| `afflict(target, 'prone', seconds)` | One of the [conditions](addons.md#spells) |
| `push(target, 1)` | About 4 blocks away from the player |
| `leap(1, 0.6)` | Throws the player where they look: how far, and how high |
| `disarm(target)` | It drops what it holds |
| `heal(target, number)`, `temporary(target, number)` | Hit points, temporary hit points |
| `cure(target)` | Takes away everything that harms it |
| `armorBonus('name', seconds, number)` | Armor Class for a while |
| `say(text)` | A message |
| `target(blocks)`, `friend(blocks)` | Who the player looks at, or null |
| `foes(blocks)`, `friends(blocks)` | Everyone around. Friends are players, pets, summoned creatures, villagers and golems |
| `canHurt(creature)`, `isFriend(creature)` | |

A `weapon` has `wound` (`slashing`, `piercing` or `bludgeoning`), `unarmed`, `heavy`, `finesse`, `ranged`, `thrown` and `pole`.

## Other tools

| | |
|---|---|
| `TTRPG.hero(creature)` | The character of a player, or null |
| `TTRPG.heroesNear(creature, blocks)` | Characters around it |
| `TTRPG.mark(creature, 'name', seconds, number)` | Remembers something about any creature for a while |
| `TTRPG.isMarked(creature, 'name')`, `markPower`, `unmark` | Whether it is, the number, and forgetting it |
| `TTRPG.strike(attacker, target, number)` | One blow by any creature |
| `TTRPG.resistances(creature)`, `weaknesses`, `immunities` | Lists of elements |
| `TTRPG.turn` | How many seconds a turn is in this world. Use it for everything that lasts "until your next turn" |
| `TTRPG.later(seconds, () => ...)` | Does something later |

Everything else KubeJS can do works as well: `player.potionEffects.add('minecraft:speed', 100, 1)`, sounds, items, blocks. See the pages of KubeJS. It gives a few things of Minecraft other names, such as `distanceToEntity` for the distance between two creatures.

## When something goes wrong

- A mistake while something happens doesn't stop the game. `/ttrpg addons` and the log say in which feature it was and why.
- A mistake that keeps a script from being read at all is shown by KubeJS: `/kubejs errors`.
- Without KubeJS, `/ttrpg addons` says which addons need it, and their buttons say so too.
- Give your features names nobody else will use. `trip` may be taken, `mypack_trip` won't be.
- Lists that come from the game, such as `hero.foes(9)`, know `forEach`, `filter`, `map`, `some` and `find`. `...list`, `Array.from(list)` and a `slice` longer than the list don't work on them. Collect them into a list of your own first: `list.forEach(e => { mine.push(e) })`.
- KubeJS has other names for a few things: `yaw` and `pitch`, `motionX`, and `setPositionAndRotation`.
- Write `let`, not `const`, inside functions. The older JavaScript of KubeJS mixes up `const` in loops.
