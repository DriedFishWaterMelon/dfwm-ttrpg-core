# Making addons

An addon can bring its own spells, classes, subclasses, species, backgrounds and feats, or change ours. Most addons are only text files in a data pack. No programming needed. For subclasses that do something of their own, a file can have a small script next to it: see [scripts.md](scripts.md).

[examples/moonlit_paths](examples/moonlit_paths) is a complete small addon with one of each. Copy it and change it.

## Try the example

1. Copy the folder `moonlit_paths` into the `datapacks` folder of your world.
2. In the game, run `/reload`.
3. Run `/ttrpg addons`. It shows how much was loaded and explains every mistake it found.

On a server only the server needs the files. Players receive them when they join.

## Where files go

```
my_addon/
  pack.mcmeta
  data/
    example/              your own short name, never dfwm_ttrpg for new things
      ttrpg/
        spells/moon_dart.json
        classes/stargazer.json
        subclasses/moonlit_guard.json
        species/mossling.json
        backgrounds/lamplighter.json
        feats/night_walker.json
```

The name of a thing is your short name, a colon and the file name: `example:moon_dart`. Our own things can be written without the first part: `fireball` is `dfwm_ttrpg:fireball`.

Things that work in every file:

- `"disabled": true` ignores the file.
- `"icon"` is a picture. One of ours by name (`"fireball"`), or your own as `"example:my_picture"`, a 16 by 16 PNG in a resource pack at `assets/example/textures/gui/icon/my_picture.png`. Without a picture it shows a d20.
- **Amounts** are written like `"2d6+wis+3"`. You can add up dice, numbers, `level`, `half_level`, `proficiency`, and the abilities `str dex con int wis cha`.

## Change something of ours

Use our short name and only write what should be different. This makes Fireball weaker and leaves the rest alone (`data/dfwm_ttrpg/ttrpg/spells/fireball.json`):

```json
{"dice": "6d6"}
```

- Spells and classes: a file changes only the fields it has. `"remove": true` takes a spell out.
- Subclasses, species and backgrounds: a file with our name replaces ours completely. Copy ours from `data/dfwm_ttrpg/ttrpg` in the mod and edit the copy. `"disabled": true` takes it out.

## Spells

| Field | Meaning | If left out |
|---|---|---|
| `name`, `description` | What players read | name is required |
| `level` | 0 (cantrip) to 9 | 1 |
| `shape` | How it finds its targets, see below | required |
| `classes` | Who can learn it: `"wizard"`, `"example:stargazer"` | nobody |
| `range`, `area` | In blocks | 18 and 4 |
| `dice`, `damage` | Such as `"8d6"` or `"1d4+1"`, and the element. Healing spells only need `dice` | no damage |
| `upcast_dice` | More dice for each higher spell slot | 0 |
| `add_ability` | Adds the casting ability to the roll | false |
| `save`, `half_on_save` | The ability that resists it, and whether half the damage still gets through | nobody can resist |
| `condition` | `{"type": "held", "seconds": 6}` | none |
| `seconds` | How long it lasts | 0, or 60 for shapes that need a time |
| `concentration`, `quick`, `ritual` | Yes or no. Quick spells don't wait for other spells | false |
| `repeatable` | While you concentrate, cast it again without a slot | false |
| `needs_focus` | Whether a focus or component pouch has to be at hand | false |
| `materials` | Precious things it needs: `[{"item": "minecraft:diamond", "count": 1, "used_up": true}]`. An item, or a tag with `#` in front | none |
| `needs_target` | Whether a `bolt` can only be cast at a creature. Without it, spells that would need an attack roll can be shot at nothing | automatic |
| `lingering` | The target is hurt every 2 seconds until it resists | false |
| `traits` | What it does differently from others of its shape, such as `["ray"]`, see below | none |
| `model` | What flies or stands there: `fireball dart orb ice_shard meteor hail stone_spike tentacle vine thorn web sword spirit guardian skull`. In a `burst`, `meteor` and `hail` fall from the sky | none |
| `potions` | `[{"potion": "minecraft:speed", "level": 2, "seconds": 20}]`, on everyone it helps or hits. Potions of other mods work too | none |
| `temporary_hit_points` | An amount, for spells that help | 0 |
| `summon` | `{"entity": "minecraft:wolf", "count": 2, "more_per_slot": 1}` | required for the shape `summon` |
| `ability` | Always cast with this ability | the class decides |
| `look` | Colours, effects and sound: `fire`, `frost` (white and blue), `lightning` (blue and white), `acid`, `poison` (green), `holy` (gold, also for protection), `necrotic` (cold green), `force` (red), `psychic` (pink, also for charms), `nature`, `thunder` (purple), `stone`, `shadow` (deep blue), `heal`, `wind`, `eldritch` (deep purple), `arcane` (teal, for everything else) | from the element |

**Shapes:** `bolt` (one creature), `burst` (around the spot you look at), `cone`, `line`, `nova` (around you), `zone` (stays on the ground), `aura` (moves with you), `heal` (one ally or you), `heal_area`, `self`, `ally`, `allies`, `smite` (your next weapon hit), `teleport`, `summon`.

**Traits:**
- For a `bolt`: `ray` (a straight beam) and `appears` (nothing flies, it simply happens to the target).
- For a `burst`: `explodes` (a real explosion).
- For a `zone`: `slows`, `trap` (waits for the first enemy to step on it, then acts once) and `movable` (while you concentrate, casting it again moves it).
- For anything with an area: `spares_bystanders` (leaves out villagers, golems and pets).
- For anything with concentration: `ends_on_recast` (casting it again only ends it).

**Times in descriptions:** write `{turn}`, `{burst}`, `{once}` or `{again}` and the player reads the time from the settings of the pack, such as "12 seconds".

**Elements:** `fire cold lightning acid poison necrotic radiant force psychic thunder bludgeoning piercing slashing`

**Conditions:** `held asleep frightened charmed restrained prone blinded revealed baned banished`

## Classes

| Field | Meaning | If left out |
|---|---|---|
| `name`, `description`, `difficulty` | What players read | name is required |
| `hit_die` | 4 to 20 | 8 |
| `main_ability` | | required |
| `suggested_scores` | Six numbers in the order str dex con int wis cha. A player must be able to buy them with 27 points | required |
| `saves` | Two abilities | none |
| `skill_count`, `skills` | How many skills, and from which list | 2, from all |
| `armor` | The heaviest it can wear: `none light medium heavy` | none |
| `shields` | Yes or no | false |
| `spell_slots` | `none half full pact` (few slots that return on a Short Rest) | none |
| `magic_ability` | Needed when it has spell slots | |
| `spell_lists` | Classes whose spells it can learn as well | none |
| `cantrips`, `prepared_spells`, `weapon_masteries`, `expertise` | How many, by level: `{"1": 2, "4": 3}` is 2 from level 1 and 3 from level 4 | 0, spells like other classes with the same slots |
| `ability_bonus_levels` | Levels with an ability increase or feat | 4, 8, 12, 16, 19 |
| `subclass_level` | | 3 |
| `features` | See below | none |
| `remove_features` | Names of our features to take out, when you change one of our classes | none |

A class works without a subclass.

## Subclasses, species, backgrounds and feats

**Subclass:** `class`, `name`, `description`, `icon`, `features`. At its subclass level the player is asked to choose, also when there is only one.

Barbarians, fighters, monks and rogues have no magic of their own. A subclass can bring it, with spell slots for a third of the level:

```json
"casting": {"magic_ability": "int", "spell_lists": ["wizard"], "cantrips": {"3": 2, "10": 3}, "prepared_spells": {"3": 3, "4": 4, "7": 5}}
```

**Species:** `name`, `description`, `icon`, `speed` (30 is normal), `hit_points_per_level`, `resistances`, `features`, `details` (a list of `name` and `text` for the creation window), and `traits`: abilities our own species have. You can use `darkvision` (18 blocks; add `far_darkvision` for 36), `trance`, `fey_ancestry`, `luck`, `brave`, `resourceful`, `gnomish_cunning`, `stonecunning`, `adrenaline_rush`, `relentless_endurance`, `large_form`, `extra_skill`, `extra_feat`, `keen_senses`, `elven_lineage`, `gnomish_lineage`, `fiendish_legacy`, `dragon_ancestry` and `giant_ancestry`.

**Background:** `name`, `icon`, `abilities` (usually three), `skills` (usually two) and `feat`: `alert`, `magic_initiate_cleric`, `magic_initiate_wizard`, `savage_attacker`, `skilled` or one of yours, such as `example:night_walker`.

**Feat:** `name`, `description`, `icon` and `effects`, the same effects as for features below. `kind` says where it is offered: `origin` (if left out), `general` (in place of ability bonuses; it brings one point), `fighting_style` or `epic_boon`. `abilities` lists what the point of a general feat or boon can go to. `needs` says who can take it: `{"score": ["str", "dex"], "magic": true, "armor": "medium", "shields": true}`, where one of the scores has to be 13. For origin feats: Humans, everyone with `extra_feat` and Warlocks with Lessons of the First Ones can pick it, and backgrounds can bring it. Our own five feats can't be replaced, but a file in `numbers` changes their strength or switches them off (see [modpacks.md](modpacks.md)).

## Features

A feature is something a class, subclass or species gives at a level:

```json
{
  "level": 3,
  "id": "moonlit_blade",
  "name": "Moonlit Blade",
  "description": "What players read.",
  "icon": "sacred_weapon",
  "effects": [
    {"type": "extra_damage", "damage": "1d6", "element": "radiant"},
    {"type": "resistance", "damage": "cold"}
  ]
}
```

**Reuse ours:** a feature with the `id` of one of ours does what ours does. `{"level": 7, "id": "evasion"}` is all you need. The names are at the end of this page.

### Effects

| `type` | Fields |
|---|---|
| `resistance` | `damage`: one element or a list. Half damage |
| `skills` | `skills`: one or a list |
| `expertise` | `skills`: one or a list. Trained, or double the bonus where the character is trained already |
| `saves` | `saves`: abilities whose saving throws are trained |
| `armor_training` | `armor`: `light medium heavy`, `shields`: yes or no |
| `masteries` | `count`: this many more weapon masteries |
| `spell_range` | `blocks`: spells with a range of 3 or more reach this much further |
| `steady_concentration` | Advantage on the saving throw that keeps concentration when hurt |
| `speed` | `feet`: 10 is a third faster |
| `hit_points` | `per_level` |
| `critical_range` | `from`: 19 means a 19 or 20 is a critical hit |
| `attack_speed` | `percent` |
| `armor_class` | `bonus`: an amount |
| `spells` | `spells`: `{"3": ["bless"], "5": ["fireball"]}`, always ready from that level. `free`: also once per Long Rest without a slot |
| `extra_damage` | On full weapon hits. `damage` (amount), `element`, `with` (`any melee ranged`), `every_seconds` (2), `only_critical`, `condition`, `condition_seconds`, `save`, `potions` |
| `less_damage` | `percent`, `amount`, `from` (`attacks magic everything`), `every_seconds` |
| `spell_damage` | `bonus` (amount), `damage`: only these elements |
| `on_kill` | `heal`, `temporary_hit_points` (amounts), `potions` |
| `regain` | `heal` (amount), `every_seconds` |
| `potion` | `potion`, `level`: works all the time |
| `power` | A button in the feature wheel, see below |
| `points` | Points without a button, for other powers to use with `shares`, or for a script. `id`, `uses`, `returns` |
| `choice` | A question for the player, see below |

Most effects can have a `when`: `below_half`, `unhurt`, `in_combat`, `out_of_combat`, `in_darkness`, `in_light`, `in_water`, `sneaking`, `no_armor`, `concentrating`, or the name of a power or spell that is running, such as `rage`. It doesn't work on `resistance`, `skills`, `speed`, `hit_points`, `critical_range`, `spells`, `power` and `choice`, because those are written on the character sheet.

### Powers

```json
{"type": "power", "uses": "proficiency", "returns": "short_rest", "cast": {"shape": "teleport", "range": 6}}
```

- What it costs, one of: `uses` (an amount) with `returns` (`long_rest`, `short_rest` or `one_per_short_rest`), `shares` (uses of another power, such as `focus`, `rage`, `channel_divinity`, `sorcery_points`) with `cost`, or `wait_seconds`.
- What it does, any of: `cast` (written like a spell, it costs no slot; `slot_level` makes it stronger), `heal`, `temporary_hit_points`, `potions`, and `seconds`. With `seconds` the power counts as running, so other effects can use its name in `when`.
- Or `"action": "script"`: a [script](scripts.md) says what it does. `"switch": true` in place of an action makes something the player turns on and off; it is on at first.
- `uses` can also grow by level: `{"3": 4, "7": 5}` is 4 from level 3 and 5 from level 7.
- `id`, `name`, `description` and `icon` come from the feature unless you write others.
- `group`: powers with the same group share one slice of the feature wheel, which opens a wheel of its own. Use `metamagic`, `channel_divinity` or `wild_shape` to join ours, or any other text as the name of a new group. Powers that share `channel_divinity` or `wild_shape` join by themselves. A group with a single power is shown as a normal slice.

### Choices

```json
{"type": "choice", "title": "your sky", "count": 1, "can_change": false, "options": [
  {"id": "clear", "name": "Clear sky", "description": "...", "effects": [{"type": "spell_damage", "bonus": "int"}]}
]}
```

`count` can grow by level too: `{"3": 3, "7": 5}`. An option can hold any effects, also powers.

## When something goes wrong

- A file with a mistake is skipped, and the rest still works. `/ttrpg addons` and the log say which file and why.
- If an addon is removed, characters who need its class, species or background are kept as they are. They can be played again when it's back. An operator can use `/ttrpg reset <player>` to let someone start over.
- Removing a single spell or subclass only removes that choice. The player picks again.

## Addons with scripts or code

When files are not enough, add a script to the same folder. See [scripts.md](scripts.md). It needs the mod KubeJS.

If you make a mod anyway, a Forge mod can add new kinds of effects, powers and spells. See [api.md](api.md).

## Rights

Only share what you made yourself or have permission to share. You are responsible for what is in your addon.

## Names of our features

- **Barbarian:** rage, unarmored_defense, reckless_attack, danger_sense, primal_knowledge, extra_attack, fast_movement, instinctive_pounce, feral_instinct, brutal_strike, improved_brutal_strike, greater_brutal_strike, relentless_rage, persistent_rage, indomitable_might, primal_champion
- **Bard:** bardic_inspiration, jack_of_all_trades, font_of_inspiration, countercharm, magical_secrets, superior_inspiration, words_of_creation
- **Cleric:** divine_order, channel_divinity, sear_undead, blessed_strikes, improved_blessed_strikes, divine_intervention, greater_intervention
- **Druid:** primal_order, wild_shape, wild_resurgence, elemental_fury, improved_elemental_fury, beast_spells, archdruid
- **Fighter:** second_wind, fighting_style, action_surge, tactical_shift, indomitable, tactical_master, two_extra_attacks, three_extra_attacks, studied_attacks
- **Monk:** martial_arts, mindful_defense, monks_focus, unarmored_movement, uncanny_metabolism, deflect_attacks, deflect_energy, slow_fall, stunning_strike, empowered_strikes, evasion, acrobatic_movement, heightened_focus, self_restoration, disciplined_survivor, perfect_focus, superior_defense, body_and_mind
- **Paladin:** lay_on_hands, paladins_smite, divine_sense, faithful_steed, aura_of_protection, aura_of_courage, aura_expansion, abjure_foes, radiant_strikes, restoring_touch
- **Ranger:** favored_enemy, roving, tireless, relentless_hunter, natures_veil, precise_hunter, feral_senses, foe_slayer
- **Rogue:** sneak_attack, cunning_action, steady_aim, cunning_strike, improved_cunning_strike, devious_strikes, uncanny_dodge, reliable_talent, slippery_mind, elusive, stroke_of_luck
- **Sorcerer:** innate_sorcery, font_of_magic, metamagic, sorcerous_restoration, sorcery_incarnate, arcane_apotheosis
- **Warlock:** eldritch_invocations, magical_cunning, mystic_arcanum, eldritch_master
- **Wizard:** arcane_recovery, scholar, spell_mastery, signature_spells
- **Subclasses:** the files in `data/dfwm_ttrpg/ttrpg/subclasses` of the mod show all of them, such as frenzy, retaliation, cutting_words, preserve_life, supreme_healing, circle_spells, open_hand_technique, sacred_weapon, elemental_affinity, dragon_wings, potent_cantrip, sculpt_spells, overchannel
