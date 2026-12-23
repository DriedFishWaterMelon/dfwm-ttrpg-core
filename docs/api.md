# Using the mod from code

Read this if you write a Forge mod for Minecraft 1.20.1 that adds to this one or reads its characters. If you only want new classes, spells, species or feats, you don't need code: see [addons.md](addons.md).

The two work together. Your code adds a new building block, and files use it by name.

## Add the mod to your project

1. Put `dfwm_ttrpg-0.1.0.jar` into a folder named `libs` in your project.
2. Add this to `build.gradle`:

```groovy
repositories {
    flatDir { dirs 'libs' }
}

dependencies {
    implementation fg.deobf('blank:dfwm_ttrpg:0.1.0')
}
```

3. Add this to `META-INF/mods.toml`, with your own mod ID:

```toml
[[dependencies.yourmod]]
modId="dfwm_ttrpg"
mandatory=true
versionRange="[0.1.0,0.2)"
ordering="AFTER"
side="BOTH"
```

## What you can rely on

| Package | Class | For |
|---|---|---|
| `com.dfwm.ttrpg` | `TtrpgApi` | Registering, and finding a player's character |
| `com.dfwm.ttrpg.data` | `Perk`, `Perks.Kind` | What a feature does |
| `com.dfwm.ttrpg.data` | `Power.Act`, `Power.Refused` | What a button in the feature wheel does |
| `com.dfwm.ttrpg.sheet` | `CharacterSheet` | Reading a character |
| `com.dfwm.ttrpg.rules` | `Ability`, `Skill`, `DamageType`, `Amount` | Words and dice of the rules |

Every other class is internal and can change in any version. The version is still 0.x, so the classes above can change too, but only when the second number goes up (0.1 to 0.2), and the release notes will say how. That is why the range above ends before 0.2.

## Registering

Register in the constructor of your mod, on both sides. The names must be known before data files are read. Every name needs your namespace, such as `example:lifesteal`. A name without one throws an exception.

| Method | Files use it as |
|---|---|
| `registerEffect(type, kind)` | `"type"` of an effect |
| `registerPowerAction(name, act)` | `"action"` of a power |
| `registerSpellAction(name, action)` | `"action"` of a spell |

## A full example

```java
package com.example.addon;

import com.dfwm.ttrpg.TtrpgApi;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.rules.Amount;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.fml.common.Mod;

@Mod("example")
public class ExampleAddon {
    public ExampleAddon() {
        // An effect: melee hits heal the attacker.
        TtrpgApi.registerEffect("example:lifesteal", (fields, source) -> {
            Amount heal = Amount.parse(GsonHelper.getAsString(fields, "heal", "1"));
            return new Perk() {
                @Override
                public float onWeaponHit(WeaponHit hit) {
                    if (hit.melee()) hit.attacker().heal(heal.roll(hit.sheet()::value));
                    return 0; // no extra damage
                }
            };
        });

        // A power: puts out the fire on the player, and costs nothing when there is none.
        TtrpgApi.registerPowerAction("example:douse", (player, sheet) -> {
            if (!player.isOnFire()) throw new Power.Refused("You are not on fire.");
            player.clearFire();
            return "The flames go out";
        });

        // A spell: throws the target into the air, higher with a stronger slot.
        TtrpgApi.registerSpellAction("example:launch", (caster, sheet, spell, slot, target, at) -> {
            if (target == null) return "";
            target.push(0, 0.5 + 0.1 * slot, 0);
            target.hurtMarked = true;
            return "up it goes";
        });
    }
}
```

A feature that uses the effect and the power:

```json
{
  "level": 3,
  "id": "ember_blood",
  "name": "Ember Blood",
  "description": "Your blows give you strength, and you can put yourself out.",
  "effects": [
    {"type": "example:lifesteal", "heal": "1d4"},
    {"type": "power", "action": "example:douse", "wait_seconds": 30}
  ]
}
```

A spell that uses the action, in `data/example/ttrpg/spells/launch.json`:

```json
{
  "name": "Launch",
  "description": "Throws a creature into the air.",
  "level": 1,
  "shape": "bolt",
  "classes": ["wizard"],
  "dice": "2d6",
  "damage": "force",
  "action": "example:launch"
}
```

Your mod can carry these files in its own `data` folder. Players don't need a separate data pack.

## Effects

`Perks.Kind` gets the JSON object of the effect and returns a `Perk`. It runs once each time the files are read, so read and check all fields there. Throw an exception with a clear message when a field makes no sense: the file is skipped, and `/ttrpg addons` shows your message.

One `Perk` is shared by all characters that have the feature. Don't store anything about a single player in it.

Override only what you need:

| Method | When it is asked |
|---|---|
| `resistances`, `skills`, `speedFeet`, `hitPointsPerLevel`, `criticalFrom`, `spells`, `spellsAreFree`, `powers` | For the character sheet |
| `armorClass` | For the sheet and for every attack on the character. Also runs on the player's own computer |
| `attackSpeed` | For attack speed. `0.35` is 35% faster |
| `onWeaponHit` | A weapon hit that was not too weak to count. Returns extra damage |
| `onHurt` | The character is hurt. Returns the damage that is left |
| `onSpellDamage` | A spell of the character hits a creature. Returns extra damage |
| `onKill` | The character killed something |
| `everySecond` | Once a second |

The methods from `onWeaponHit` down run on the server only. The field `"when"` works for your effects without any code. As with ours, it only counts for `armorClass`, `attackSpeed` and the server methods, not for the ones in the first row.

## Powers and spells

- A power action returns what the player is told, or an empty text. Throw `Power.Refused` to call it off: the player sees your reason and no use is spent.
- A power can have `cast` as well as `action`. The spell comes first, so a refusal then is too late to stop it.
- A spell action runs after the spell did what its file says. `target` is null for shapes that don't aim at a creature, and `at` can be null too.
- A spell with an action that no mod registered still works, without the extra part. A power with an unknown action is a mistake in the file, and `/ttrpg addons` lists it.
- The character is sent to the player after each use of a power or spell. You don't need to send anything.

## Reading a character

```java
TtrpgApi.character(player).ifPresent(sheet -> {
    int level = sheet.getLevel();
    int wisdom = sheet.getAbilityMod(Ability.WIS);
    boolean raging = sheet.hasBuff("rage", player.level().getGameTime());
});
```

`character` is empty until the player has made one. On the server it works for every player. On a client it only knows that client's own player.

| Method | What you get |
|---|---|
| `getLevel()`, `getProficiencyBonus()`, `getMaxHp()` | Numbers of the sheet |
| `getCharacterClass()`, `getSpecies()` | What the player picked |
| `getAbilityScore(ability)`, `getAbilityMod(ability)` | An ability, and its bonus |
| `getSkillMod(skill)`, `getSaveMod(ability)` | The bonus on a d20 |
| `value(word)` | The words that amounts in files use, such as `"level"`, `"proficiency"` or `"wis"` |
| `knowsSpell(id)`, `getCastableSpells()` | Spells that are ready |
| `getCurrentSpellSlots()`, `getMaxSpellSlots()` | Spell slots |
| `getConcentratingSpellId()` | The spell the player concentrates on, or an empty text |
| `hasBuff(id, gameTime)` | Whether a power or spell is running |
| `isDowned()`, `getExhaustionLevel()` | How the character is doing |

Treat the sheet as read-only. Its other methods are public for our own code. They don't send changes to the player and don't check whether a change is allowed.
