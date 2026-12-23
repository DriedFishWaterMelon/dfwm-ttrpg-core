package com.dfwm.ttrpg;

import com.dfwm.ttrpg.data.Perks;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellDef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * For mods with code that build on this one. Most addons need none: see docs/addons.md for what files can do, and docs/api.md for this class.
 * Register everything while your mod is constructed, on both sides, so that it is there before files are read.
 */
public final class TtrpgApi {
    /** Runs after the spell did what its file says. */
    public interface SpellAction {
        /**
         * @param target the creature aimed at, or null when the spell's shape has none
         * @param at     the spot aimed at, or null
         * @return what to tell the player, or empty
         */
        String cast(ServerPlayer caster, CharacterSheet sheet, SpellDef spell, int slot, LivingEntity target, Vec3 at);
    }

    private static final Map<String, SpellAction> SPELL_ACTIONS = new ConcurrentHashMap<>();

    private TtrpgApi() {}

    /** A new "type" for the effects of features. @param type with your namespace, such as example:lifesteal */
    public static void registerEffect(String type, Perks.Kind kind) {
        Perks.register(type, kind);
    }

    /** A new "action" for powers. Throw {@link Power.Refused} to call it off without a cost. */
    public static void registerPowerAction(String name, Power.Act act) {
        Perks.registerAction(name, act);
    }

    /** A new "action" for spells. */
    public static void registerSpellAction(String name, SpellAction action) {
        if (!name.contains(":")) throw new IllegalArgumentException("Give " + name + " a namespace, such as example:" + name);
        SPELL_ACTIONS.put(name, action);
    }

    public static SpellAction spellAction(String name) {
        return SPELL_ACTIONS.get(name);
    }

    /** The character of a player, once it is made. */
    public static Optional<CharacterSheet> character(Player player) {
        return PlayerSheetCapability.get(player).filter(CharacterSheet::isCreated);
    }
}
