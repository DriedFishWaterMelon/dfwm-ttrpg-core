package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.item.ModItems;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Turns the buffs on a sheet into things vanilla already does: seeing in the dark, flying, being invisible.
 * Bonuses to armor, speed, damage and saves are read from the sheet where they are needed.
 */
public final class Buffs {
    private static final int REFRESH = 260; // night vision flickers below 200
    /** What the mod keeps up on each player, so it can take away exactly that. */
    private static final Map<UUID, Set<MobEffect>> GIVEN = new HashMap<>();
    /** Buffs that end as soon as you attack or cast at someone. */
    private static final List<String> SECRET = List.of("invisibility", "hide", "natures_veil", "one_with_shadows", "sanctuary", "mislead", "etherealness");
    private static final List<String> UNSEEN = List.of("invisibility", "greater_invisibility", "hide", "natures_veil", "one_with_shadows", "etherealness", "mislead");
    private static final List<String> FLIGHT = List.of("fly", "dragon_wings", "draconic_flight", "hawk_shape", "gaseous_form", "wind_walk");
    public static final List<String> SHAPES = List.of("wolf_shape", "bear_shape", "hawk_shape");

    private Buffs() {}

    /** Brings everything in line with the sheet. Runs every second and right after something changed. */
    public static void apply(ServerPlayer player, CharacterSheet sheet) {
        long now = player.level().getGameTime();
        boolean goggles = player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES_OF_NIGHT.get());
        if (sheet.build().goggles != goggles) {
            sheet.build().goggles = goggles;
            ModNetwork.syncToPlayer(player, sheet);
        }
        Set<String> active = sheet.activeBuffs(now);
        Map<MobEffect, Integer> wanted = new HashMap<>();
        for (String id : active) {
            switch (id) {
                case "light", "dancing_lights", "darkvision", "true_seeing", "daylight" -> wanted.put(MobEffects.NIGHT_VISION, 0);
                case "jump", "step_of_the_wind" -> wanted.put(MobEffects.JUMP, 2);
                case "feather_fall" -> wanted.put(MobEffects.SLOW_FALLING, 0);
                case "water_breathing", "alter_self" -> wanted.put(MobEffects.WATER_BREATHING, 0);
                case "fire_shield" -> wanted.put(MobEffects.FIRE_RESISTANCE, 0);
                case "regenerate" -> wanted.put(MobEffects.REGENERATION, 1);
                default -> {}
            }
        }
        if (isUnseen(sheet, now)) wanted.put(MobEffects.INVISIBILITY, 0);
        if (sheet.build().seesInDark() && sheet.isOn("darkvision")) wanted.put(MobEffects.NIGHT_VISION, 0);
        if (sheet.build().has(Invocation.GIFT_OF_THE_DEPTHS)) wanted.put(MobEffects.WATER_BREATHING, 0);

        Set<MobEffect> given = GIVEN.computeIfAbsent(player.getUUID(), k -> new HashSet<>());
        given.removeIf(e -> {
            if (wanted.containsKey(e)) return false;
            MobEffectInstance running = player.getEffect(e);
            if (running != null && running.isAmbient()) player.removeEffect(e); // a potion of the same kind stays
            return true;
        });
        wanted.forEach((effect, power) -> {
            given.add(effect);
            player.addEffect(new MobEffectInstance(effect, REFRESH, power, true, false, false));
        });
        cleanse(player, sheet, active, now);
        updateFlight(player, sheet, active);
        PlayerAttributeSync.applyAll(player, sheet);
        PlayerShapes.update(player, active);
        States.follow(player, sheet);
    }

    private static void cleanse(ServerPlayer p, CharacterSheet s, Set<String> active, long now) {
        if (active.contains("freedom_of_movement")) p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (active.contains("protection_from_poison") || active.contains("heroes_feast")) p.removeEffect(MobEffects.POISON);
        boolean clearSight = active.contains("mind_blank") || s.build().has(Invocation.DEVILS_SIGHT) && !s.isDowned();
        boolean clearMind = active.contains("mind_blank") || active.contains("rage") && s.build().has("mindless_rage");
        if (s.build().has("self_restoration") && now % 40 == 0 && !s.isDowned()) {
            p.removeEffect(MobEffects.POISON);
            clearSight = clearMind = true;
        }
        if (s.build().has("natures_ward")) p.removeEffect(MobEffects.POISON);
        if (clearSight || clearMind) p.removeEffect(MobEffects.DARKNESS);
        if (clearSight) p.removeEffect(MobEffects.BLINDNESS);
        if (clearMind) {
            p.removeEffect(MobEffects.CONFUSION);
            Conditions.end(p, Condition.FRIGHTENED);
            Conditions.end(p, Condition.CHARMED);
        }
    }

    private static void updateFlight(ServerPlayer player, CharacterSheet sheet, Set<String> active) {
        boolean flies = FLIGHT.stream().anyMatch(active::contains) && !sheet.isDowned();
        var abilities = player.getAbilities();
        if (flies && !abilities.mayfly) {
            abilities.mayfly = true;
            sheet.setFlightGranted(true);
            player.onUpdateAbilities();
        } else if (!flies && sheet.isFlightGranted()) {
            sheet.setFlightGranted(false);
            if (player.isCreative() || player.isSpectator()) return;
            abilities.mayfly = false;
            abilities.flying = false;
            player.onUpdateAbilities();
            sheet.setBuff("feather_fall", player.level().getGameTime() + 200); // so running out of magic up high isn't deadly
        }
    }

    public static boolean isUnseen(CharacterSheet sheet, long now) {
        for (String id : UNSEEN) if (sheet.hasBuff(id, now)) return true;
        return false;
    }

    /** Attacking gives you away. */
    public static void revealBy(ServerPlayer attacker, CharacterSheet sheet) {
        boolean any = false;
        boolean own = sheet.getConcentratingSpellId().equals("dfwm_ttrpg:mislead") || sheet.getConcentratingSpellId().equals("dfwm_ttrpg:invisibility") && sheet.hasBuff("invisibility", attacker.level().getGameTime());
        for (String id : SECRET) {
            UUID from = sheet.buffFrom(id);
            any |= sheet.endBuff(id);
            if (from != null && !from.equals(attacker.getUUID())) letGo(attacker.server.getPlayerList().getPlayer(from), id);
        }
        if (own) Concentration.end(attacker, sheet);
        if (any) apply(attacker, sheet);
    }

    /** A friend's spell on you ended, so they needn't concentrate on it any longer, unless it still helps someone else. */
    private static void letGo(ServerPlayer caster, String spell) {
        if (caster == null) return;
        for (ServerPlayer p : caster.server.getPlayerList().getPlayers()) {
            if (PlayerSheetCapability.get(p).filter(s -> caster.getUUID().equals(s.buffFrom(spell))).isPresent()) return;
        }
        PlayerSheetCapability.get(caster).filter(s -> s.getConcentratingSpellId().equals("dfwm_ttrpg:" + spell)).ifPresent(s -> {
            Concentration.lose(caster, s);
            ModNetwork.syncToPlayer(caster, s);
        });
    }

    public static boolean isShaped(CharacterSheet sheet, long now) {
        for (String id : SHAPES) if (sheet.hasBuff(id, now)) return true;
        return false;
    }

    public static void forget(ServerPlayer player) {
        GIVEN.remove(player.getUUID());
    }
}
