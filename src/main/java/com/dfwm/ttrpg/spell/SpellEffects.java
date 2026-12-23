package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.data.Perks;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.Buffs;
import com.dfwm.ttrpg.systems.CombatAndRestEngine;
import com.dfwm.ttrpg.systems.Concentration;
import com.dfwm.ttrpg.systems.Conditions;
import com.dfwm.ttrpg.systems.Harm;
import com.dfwm.ttrpg.systems.Minions;
import com.dfwm.ttrpg.systems.MonsterStats;
import com.dfwm.ttrpg.systems.Passives;
import com.dfwm.ttrpg.systems.PlayerAttributeSync;
import com.dfwm.ttrpg.systems.Pulses;
import com.dfwm.ttrpg.systems.RestEngine;
import com.dfwm.ttrpg.systems.Saves;
import com.dfwm.ttrpg.systems.States;
import com.dfwm.ttrpg.systems.TempHp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** What sets single spells apart. Everything a spell shares with others is in SpellCastingEngine. */
public final class SpellEffects {
    private static final BlockState WALL = Blocks.STONE.defaultBlockState();

    private SpellEffects() {}

    // --- Before casting ---

    static boolean canAffect(SpellDef s, LivingEntity e) {
        return switch (s.icon()) {
            case "animal_friendship" -> e instanceof Animal;
            case "polymorph", "true_polymorph", "dominate_person", "dominate_monster" -> e instanceof Mob;
            case "dominate_beast" -> e instanceof Animal;
            case "counterspell" -> e instanceof ServerPlayer || MonsterStats.spellcaster(e).value();
            default -> true;
        };
    }

    /** Why this spell would do nothing right now, or null. */
    static String whyNot(ServerPlayer p, CharacterSheet sheet, SpellDef s, LivingEntity target) {
        if (target != null && s.shape() == SpellDef.Shape.BOLT && !s.dealsDamage() && s.condition() != null && Conditions.isControl(s.condition()) && Conditions.isUncontrollable(target)) {
            return target.getName().getString() + " is too powerful for that.";
        }
        if (s.shape() == SpellDef.Shape.HEAL_AREA && s.potions().isEmpty()) {
            boolean needed = p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(s.radius()), a -> a.isAlive() && !a.isSpectator())
                    .stream().anyMatch(a -> a.getHealth() < a.getMaxHealth() || s.level() >= 6 && isIll(a, false));
            needed |= !p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(s.radius()), e -> e.isAlive() && Harm.isBystander(p, e) && e.getHealth() < e.getMaxHealth()).isEmpty();
            if (!needed) return "Nobody nearby is hurt.";
        }
        return switch (s.icon()) {
            case "lesser_restoration" -> isIll(target, true) ? null : "Nothing to cure.";
            case "remove_curse" -> isIll(target, false) ? null : "Nothing to cure.";
            case "greater_restoration" -> isIll(target, false) || target instanceof Player t && PlayerSheetCapability.get(t).filter(c -> c.getExhaustionLevel() > 0).isPresent() ? null : "Nothing to cure.";
            case "false_life" -> p.getAbsorptionAmount() >= 12 ? "You already have more temporary hit points." : null;
            case "create_food" -> p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(Math.max(1, s.radius())), a -> a.getFoodData().needsFood()).isEmpty() ? "Nobody is hungry." : null;
            case "spare_the_dying", "revivify" -> isDowned(target) ? null : "Look at a fallen ally.";
            case "mending" -> p.getMainHandItem().isDamaged() ? null : "Hold a damaged item.";
            case "druidcraft" -> growable(p, s.range()) != null ? null : "Look at a plant that can grow.";
            case "knock" -> locked(p, s.range()) != null ? null : "Look at a closed door, trapdoor or gate.";
            case "animate_dead", "create_undead", "giant_insect", "conjure_elemental" -> p.level().getDifficulty() == Difficulty.PEACEFUL ? "Monsters vanish in peaceful mode." : null;
            case "control_weather" -> p.level().dimensionType().hasSkyLight() ? null : "There is no weather here.";
            case "prayer_of_healing" -> RestEngine.inCombat(p) ? "Not possible while an enemy is hunting you." : null;
            case "power_word_stun" -> target.getHealth() <= 150 ? null : target.getName().getString() + " is too healthy for that.";
            case "polymorph", "true_polymorph", "dominate_person", "dominate_beast", "dominate_monster", "imprisonment" -> Conditions.isUncontrollable(target) ? target.getName().getString() + " is too powerful for that."
                    : Minions.isSummoned(target) ? "That creature is made of magic." : null;
            default -> UtilitySpells.whyNot(p, s);
        };
    }

    private static final List<MobEffect> COMMON_ILLS = List.of(MobEffects.POISON, MobEffects.BLINDNESS, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS);

    /** Whether there is something to cure. @param common only what Lesser Restoration helps against */
    public static boolean isIll(LivingEntity e, boolean common) {
        if (common) return COMMON_ILLS.stream().anyMatch(e::hasEffect) || Conditions.has(e, Condition.BLINDED);
        return e.getActiveEffects().stream().anyMatch(i -> i.getEffect().getCategory() == MobEffectCategory.HARMFUL && !(i.getEffect() instanceof States.State));
    }

    public static boolean hasCharacter(LivingEntity e) {
        return e instanceof ServerPlayer p && PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).isPresent();
    }

    static boolean isDowned(LivingEntity e) {
        return e instanceof Player p && PlayerSheetCapability.get(p).filter(CharacterSheet::isDowned).isPresent();
    }

    /** The model in models/fx that goes with a spell, or empty. */
    static String model(SpellDef s) {
        return switch (s.icon()) {
            case "fireball", "delayed_blast_fireball", "produce_flame", "fire_bolt", "flaming_sphere", "hellish_rebuke" -> "fireball";
            case "meteor_swarm", "fire_storm" -> "meteor";
            case "ice_storm" -> "hail";
            case "ice_knife", "wall_of_ice", "freezing_sphere" -> "ice_shard";
            case "magic_missile", "starry_wisp", "sorcerous_burst" -> "dart";
            case "chromatic_orb", "vitriolic_sphere", "acid_splash", "acid_arrow", "poison_spray" -> "orb";
            case "wall_of_stone", "earthquake" -> "stone_spike";
            case "black_tentacles" -> "tentacle";
            case "entangle", "ensnaring_strike" -> "vine";
            case "wall_of_thorns", "spike_growth" -> "thorn";
            case "web" -> "web";
            case "blade_barrier" -> "sword";
            case "spirit_guardians" -> "spirit";
            case "guardian_of_faith" -> "guardian";
            case "blight", "circle_of_death", "phantasmal_killer", "weird" -> "skull";
            default -> "";
        };
    }

    // --- Hits ---

    /** Extra damage against the creature the caster marked, for spells. */
    static int markBonus(Cast c, LivingEntity t) {
        if (!c.sheet().getConcentratingSpellId().equals("dfwm_ttrpg:hex")) return 0;
        if (c.sheet().getMarkedTargetUuid() == null) c.sheet().setMarkedTarget(t.getUUID()); // as with weapons: the last one died
        return t.getUUID().equals(c.sheet().getMarkedTargetUuid()) ? Cast.roll(1, 6) : 0;
    }

    /** After a single creature failed its save, or got none. Returns what to add to the result. */
    static String onHit(Cast c, LivingEntity t, float dealt) {
        ServerPlayer p = c.caster();
        for (Perks.Potion potion : c.spell().potions()) potion.give(t, p);
        switch (c.spell().icon()) {
            case "ray_of_frost" -> t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), p);
            case "ray_of_sickness", "contagion" -> t.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 0), p);
            case "shocking_grasp" -> Conditions.apply(t, Condition.HELD, 12, p);
            case "starry_wisp" -> Conditions.apply(t, Condition.REVEALED, 60, p);
            case "eldritch_blast" -> {
                if (c.sheet().build().has(Invocation.REPELLING_BLAST)) push(t, p.position(), 0.9, 0.25);
            }
            case "acid_arrow" -> {
                Pulses.start(p, t.position(), 0, Pulses.EVERY * 2 + 1, () -> {
                    if (t.isAlive() && t.hurtTime == 0) Harm.deal(p, t, Cast.roll(2, 4), DamageType.ACID);
                    return t.isAlive();
                });
            }
            case "vampiric_touch" -> {
                p.heal(dealt / 2);
                Fx.on(p, Look.HEAL);
                return "+" + Math.round(dealt / 2) + " hit points for you";
            }
            case "hex", "hunters_mark", "bestow_curse" -> {
                c.sheet().setMarkedTarget(t.getUUID());
                if (c.spell().icon().equals("hunters_mark")) huntersLore(p, c.sheet(), t);
                return "marked";
            }
            case "levitate" -> {
                t.addEffect(new MobEffectInstance(MobEffects.LEVITATION, c.duration(), 0), p);
                Concentration.onEnd(p, () -> t.removeEffect(MobEffects.LEVITATION));
                return "lifted";
            }
            case "telekinesis" -> push(t, p.position(), 0.8, 1.2);
            case "animal_friendship" -> {
                return befriend(p, t);
            }
            case "polymorph", "true_polymorph" -> {
                Mob sheep = Minions.polymorph((Mob) t, c.duration());
                if (sheep == null) return "nothing happens";
                Fx.burst(p.level(), sheep.position().add(0, 0.6, 0), 1.5, Look.NATURE);
                long lasting = c.now() + c.duration() - 20;
                boolean forever = c.spell().icon().equals("true_polymorph");
                Concentration.onEnd(p, () -> {
                    if (forever && p.level().getGameTime() >= lasting) Minions.makePermanent(sheep);
                    else Minions.unpolymorph(sheep);
                });
                return "now a sheep";
            }
            case "counterspell" -> {
                Conditions.apply(t, Condition.HELD, 60, p);
                if (t instanceof ServerPlayer other) {
                    PlayerSheetCapability.get(other).ifPresent(sheet -> Concentration.end(other, sheet));
                    return "its spell breaks";
                }
                return "silenced";
            }
            case "dominate_person", "dominate_beast", "dominate_monster" -> {
                Mob mob = (Mob) t;
                Minions.control(mob, p, c.duration());
                Concentration.onEnd(p, () -> Minions.release(mob));
                return "fights for you";
            }
            case "dispel_magic" -> {
                if (t instanceof Mob mob && Minions.isSummoned(mob)) Minions.release(mob);
                t.removeAllEffects();
                return "its magic is gone";
            }
            case "power_word_kill" -> {
                if (t.isAlive() && t.getHealth() <= 100 && !Conditions.isUncontrollable(t)) Harm.deal(p, t, t.getHealth() * 10 + 100, DamageType.PSYCHIC);
            }
            default -> {}
        }
        return "";
    }

    /** The marked creature glows, for rangers who know how to look. */
    public static void huntersLore(ServerPlayer p, CharacterSheet sheet, LivingEntity t) {
        if (!sheet.build().has("hunters_lore")) return;
        int ticks = (int) Math.max(20, sheet.getConcentrationExpiryTick() - p.level().getGameTime());
        t.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false), p);
        Concentration.onEnd(p, () -> t.removeEffect(MobEffects.GLOWING));
    }

    /** Every 2 seconds the target shakes the spell off or is hurt again. */
    static void linger(ServerPlayer p, SpellDef s, LivingEntity t, int dice, int dc, int ticks) {
        boolean[] first = {true};
        Pulses.Pulse pulse = Pulses.start(p, null, -1, ticks, () -> {
            if (first[0]) { // it was hurt just now
                first[0] = false;
                return true;
            }
            if (t.isAlive() && !Saves.resists(t, s.save(), dc, false)) {
                Harm.deal(p, t, Cast.roll(dice, s.sides()), s.type());
                Fx.on(t, Look.of(s));
                return t.isAlive();
            }
            if (s.condition() != null) Conditions.end(t, s.condition());
            boolean alone = s.shape() != SpellDef.Shape.BURST;
            if (alone && s.concentration()) PlayerSheetCapability.get(p).filter(sheet -> sheet.getConcentratingSpellId().equals(s.id())).ifPresent(sheet -> Concentration.end(p, sheet));
            return false;
        });
        if (s.concentration()) Concentration.onEnd(p, pulse::stop);
    }

    /** Waits on the ground, growing, and explodes when the caster's concentration ends for whatever reason. */
    static String bead(Cast c) {
        ServerPlayer p = c.caster();
        int fx = Fx.zone(p.level(), c.at(), 0.7, c.duration(), c.look(), "fireball");
        int[] beats = {-1};
        Pulses.Pulse pulse = Pulses.start(p, c.at(), fx, c.duration() + 5, () -> {
            beats[0]++;
            return true;
        });
        Concentration.onEnd(p, () -> {
            pulse.stop();
            SpellCastingEngine.burst(c, beats[0] <= 0 ? 0 : Cast.roll(beats[0], 6));
        });
        return "cast it again to set it off";
    }

    private static String befriend(ServerPlayer p, LivingEntity t) {
        if (t instanceof TamableAnimal pet && !pet.isTame()) pet.tame(p);
        else if (t instanceof AbstractHorse horse && !horse.isTamed()) horse.tameWithName(p);
        else ((Animal) t).setInLove(p);
        return "trusts you";
    }

    static void onAreaHit(Cast c, LivingEntity t, Vec3 from) {
        for (Perks.Potion potion : c.spell().potions()) potion.give(t, c.caster());
        switch (c.spell().icon()) {
            case "thunderwave" -> push(t, from, 1.1, 0.35);
            case "tsunami" -> push(t, from, 2.0, 0.5);
            case "silence" -> {
                if (MonsterStats.spellcaster(t).value()) Conditions.apply(t, Condition.HELD, 50, c.caster());
            }
            case "magic_circle" -> {
                if (Passives.isUnholy(t)) push(t, from, 1.4, 0.3);
            }
            case "tiny_hut" -> {
                if (Harm.isFoe(c.caster(), t)) push(t, from, 1.4, 0.3);
            }
            case "antilife_shell" -> {
                if (t.getMobType() != MobType.UNDEAD) push(t, from, 1.2, 0.2);
            }
            case "gust_of_wind", "wind_wall" -> push(t, from, 1.6, 0.4);
            case "wall_of_force" -> push(t, from, 2.2, 0.4);
            case "ice_storm" -> t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1), c.caster());
            case "reverse_gravity" -> t.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 40, 7), c.caster());
            case "divine_word" -> {
                if (t.getHealth() <= 20 && !Conditions.isUncontrollable(t)) Harm.deal(c.caster(), t, 200, DamageType.RADIANT);
            }
            default -> {}
        }
    }

    /** Things an area spell also does for its caster. */
    static void afterArea(Cast c, Vec3 at) {
        boolean wind = c.spell().icon().equals("wind_wall");
        if (wind || c.spell().icon().equals("wall_of_force")) {
            buff(c, c.caster(), c.sheet());
            int fx = Fx.orbit(c.caster(), 2, c.duration(), c.look(), wind ? "" : "shield", 6);
            Concentration.onEnd(c.caster(), () -> Fx.stop(c.caster().level(), fx, c.caster().position()));
        }
    }

    public static void push(LivingEntity t, Vec3 from, double along, double up) {
        Vec3 away = t.position().subtract(from).multiply(1, 0, 1).normalize().scale(along);
        t.push(away.x, up, away.z);
        t.hurtMarked = true;
    }

    // --- Healing ---

    static List<Player> allies(Cast c) {
        return c.caster().level().getEntitiesOfClass(Player.class, c.caster().getBoundingBox().inflate(c.spell().radius()), a -> a.isAlive() && !a.isSpectator());
    }

    static int heal(Cast c, LivingEntity target) {
        int amount = c.healing();
        float before = target.getHealth();
        target.heal(amount);
        Fx.on(target, Look.HEAL);
        Fx.sound(target, "hit_heal");
        if (c.spell().level() >= 6) cure(target, c.spell().level() >= 9);
        extras(c, target);
        if (target != c.caster() && c.sheet().build().has("blessed_healer")) c.caster().heal(2 + c.slot());
        return Math.round(target.getHealth() - before);
    }

    /** @param all every harmful effect, not only the common ones */
    private static void cure(LivingEntity e, boolean all) {
        for (MobEffect effect : COMMON_ILLS) e.removeEffect(effect);
        Conditions.end(e, Condition.BLINDED);
        if (!all) return;
        for (MobEffectInstance i : List.copyOf(e.getActiveEffects())) if (i.getEffect().getCategory() == MobEffectCategory.HARMFUL) e.removeEffect(i.getEffect());
        Conditions.endAll(e);
    }

    public static void restore(LivingEntity e) {
        cure(e, true);
    }

    // --- Buffs ---

    /** Puts the spell itself on a sheet for as long as it lasts. */
    private static void buff(Cast c, ServerPlayer on, CharacterSheet sheet) {
        UUID keptBy = c.spell().concentration() ? c.caster().getUUID() : null;
        sheet.setBuff(c.spell().icon(), c.now() + c.duration(), c.slot(), keptBy);
    }

    /** Potion effects and temporary hit points that a file gives to a helpful spell. */
    private static void extras(Cast c, LivingEntity on) {
        for (Perks.Potion potion : c.spell().potions()) potion.give(on, c.caster());
        int more = c.spell().temporary().roll(c.sheet()::value);
        if (more > 0 && on instanceof ServerPlayer p) TempHp.give(p, more);
    }

    /** A helpful spell reaching one player, the caster included. */
    static String ally(Cast c, ServerPlayer on) {
        CharacterSheet sheet = PlayerSheetCapability.get(on).filter(CharacterSheet::isCreated).orElse(null);
        if (sheet == null) return "";
        Fx.on(on, c.look());
        extras(c, on);
        String who = on == c.caster() ? "you" : on.getGameProfile().getName();
        switch (c.spell().icon()) {
            case "spare_the_dying" -> CombatAndRestEngine.getUp(on, sheet, 1, "Someone pulls you back to your feet.");
            case "revivify" -> CombatAndRestEngine.getUp(on, sheet, 1, "Life floods back into you.");
            case "lesser_restoration" -> cure(on, false);
            case "remove_curse" -> cure(on, true);
            case "greater_restoration" -> {
                cure(on, true);
                sheet.setExhaustionLevel(0);
            }
            case "aid" -> {
                int more = Math.max(0, 5 * (c.slot() - 1) - sheet.buffPower("aid"));
                sheet.setBuff("aid", c.now() + c.duration(), Math.max(sheet.buffPower("aid"), 5 * (c.slot() - 1)), null);
                PlayerAttributeSync.applyAll(on, sheet);
                on.heal(more);
            }
            case "magic_weapon" -> sheet.setBuff("magic_weapon", c.now() + c.duration(), c.slot() >= 6 ? 3 : c.slot() >= 3 ? 2 : 1, null);
            case "create_food" -> on.getFoodData().eat(20, 0.6f);
            case "heroism" -> sheet.setBuff("heroism", c.now() + c.duration(), Math.max(1, c.mod()), c.caster().getUUID());
            case "regenerate" -> {
                heal(c, on);
                buff(c, on, sheet);
            }
            case "heroes_feast" -> {
                int more = Cast.roll(2, 10);
                on.heal(sheet.hasBuff("heroes_feast", c.now()) ? 0 : more);
                sheet.setBuff("heroes_feast", c.now() + c.duration(), more, null);
                PlayerAttributeSync.applyAll(on, sheet);
                on.setHealth(on.getHealth() + more);
                on.getFoodData().eat(20, 1.0f);
            }
            case "protection_from_poison" -> {
                on.removeEffect(MobEffects.POISON);
                buff(c, on, sheet);
            }
            case "greater_invisibility", "invisibility", "sanctuary" -> {
                buff(c, on, sheet);
                loseTargets(on);
            }
            default -> buff(c, on, sheet);
        }
        if (on != c.caster()) {
            Buffs.apply(on, sheet);
            ModNetwork.syncToPlayer(on, sheet);
            on.displayClientMessage(Component.literal(c.caster().getGameProfile().getName() + " cast " + c.spell().name() + " on you."), true);
        }
        return c.spell().shape() == SpellDef.Shape.ALLIES ? "" : "on " + who;
    }

    /** Mobs hunting this player lose track. */
    public static void loseTargets(ServerPlayer p) {
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p)) m.setTarget(null);
    }

    static String self(Cast c) {
        ServerPlayer p = c.caster();
        CharacterSheet sheet = c.sheet();
        ServerLevel level = p.serverLevel();
        String id = c.spell().icon();
        extras(c, p);
        Fx.on(p, c.look());
        switch (id) {
            case "druidcraft" -> grow(level, growable(p, c.range()));
            case "plant_growth" -> {
                BlockPos.betweenClosedStream(p.blockPosition().offset(-6, -2, -6), p.blockPosition().offset(6, 2, 6)).map(BlockPos::immutable)
                        .filter(b -> isCrop(level, b)).forEach(b -> {
                            grow(level, b);
                            grow(level, b);
                        });
            }
            case "mage_hand" -> {
                List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(c.range()));
                for (ItemEntity item : items) item.teleportTo(p.getX(), p.getY() + 0.5, p.getZ());
                return items.size() + (items.size() == 1 ? " item" : " items") + " fetched";
            }
            case "mending" -> {
                ItemStack held = p.getMainHandItem();
                held.setDamageValue(held.getDamageValue() - 15);
                return "repaired a little";
            }
            case "false_life" -> {
                int hp = Cast.roll(2, 4) + 4 + 5 * c.upcast();
                boolean more = hp > p.getAbsorptionAmount();
                TempHp.give(p, hp);
                return more ? "+" + hp + " temporary hit points" : hp + ", but you already had as many temporary hit points";
            }
            case "goodberry" -> {
                p.getFoodData().eat(10, 0.6f);
                p.heal(5);
            }
            case "wall_of_stone" -> {
                return raiseWall(c);
            }
            case "daylight" -> {
                putBuff(c);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(c.spell().radius()), e -> Harm.canHarm(p, e) && e.getMobType() == MobType.UNDEAD)) e.setSecondsOnFire(8);
            }
            case "mirror_image" -> {
                sheet.setBuff(id, c.now() + c.duration(), 3, null);
                Fx.orbit(p, 1.0, c.duration(), Look.PSYCHIC, "spirit", 3);
            }
            case "shield" -> {
                putBuff(c);
                Fx.sound(p, "shield");
                Fx.orbit(p, 1.1, c.duration(), Look.FORCE, "shield", 3);
            }
            case "knock" -> open(level, locked(p, c.range()));
            case "spiritual_weapon" -> spirit(c, "hammer", 12);
            case "arcane_hand" -> spirit(c, "hand", 14);
            case "arcane_sword" -> spirit(c, "sword", 14);
            case "word_of_recall" -> recall(p);
            case "control_weather" -> {
                boolean clear = level.isRaining();
                level.setWeatherParameters(clear ? c.duration() : 0, clear ? 0 : c.duration(), !clear, !clear);
                if (!clear) Concentration.onEnd(p, () -> level.setWeatherParameters(6000, 0, false, false));
                return clear ? "the sky clears" : "a storm gathers";
            }
            case "etherealness" -> {
                putBuff(c);
                loseTargets(p);
            }
            case "wish" -> {
                p.setHealth(p.getMaxHealth());
                restore(p);
                int[] now = sheet.getCurrentSpellSlots();
                int[] max = sheet.getMaxSpellSlots();
                for (int i = 0; i < 8; i++) now[i] = max[i];
                for (Pool pool : Pool.values()) sheet.regain(pool, 1000);
                return "granted";
            }
            case "dancing_lights" -> {
                putBuff(c);
                int fx = Fx.orbit(p, 1.6, c.duration(), Look.HOLY, "spirit", 4);
                Concentration.onEnd(p, () -> Fx.stop(level, fx, p.position()));
            }
            case "conjure_minor_elementals" -> {
                putBuff(c);
                int fx = Fx.orbit(p, 1.8, c.duration(), Look.FIRE, "fireball", 4);
                Concentration.onEnd(p, () -> Fx.stop(level, fx, p.position()));
            }
            case "animate_objects" -> spirit(c, "sword", 14);
            case "conjure_fey" -> spirit(c, "spirit", 14);
            case "mislead" -> {
                putBuff(c);
                loseTargets(p);
            }
            default -> {
                String done = UtilitySpells.cast(c);
                if (done != null) return done;
                putBuff(c);
            }
        }
        return "";
    }

    private static void putBuff(Cast c) {
        buff(c, c.caster(), c.sheet());
    }

    /** A weapon of magic that floats beside the caster and strikes the nearest enemy every 2 seconds. */
    private static void spirit(Cast c, String model, double reach) {
        ServerPlayer p = c.caster();
        int fx = Fx.orbit(p, 1.4, c.duration(), c.look(), model, 1);
        Pulses.Pulse pulse = Pulses.start(p, null, fx, c.duration(), () -> {
            p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach), e -> Harm.isFoe(p, e) && p.hasLineOfSight(e)).stream()
                    .min(Comparator.comparingDouble(p::distanceToSqr)).ifPresent(foe -> {
                        Vec3 at = foe.getBoundingBox().getCenter();
                        Fx.bolt(p.level(), p.getEyePosition().add(0, 0.4, 0), at, c.look(), model);
                        Fx.sound(foe, "hit_" + c.look().id());
                        Harm.deal(p, foe, c.damage(), c.spell().type());
                        if (c.spell().icon().equals("conjure_fey") && !Saves.resists(foe, Ability.WIS, c.dc(), false)) Conditions.apply(foe, Condition.FRIGHTENED, 40, p);
                    });
            return true;
        }).follows(left -> Fx.orbit(p, 1.4, left, c.look(), model, 1));
        Concentration.onEnd(p, pulse::stop);
    }

    static String summon(Cast c) {
        ServerPlayer p = c.caster();
        if (c.spell().summon() != null) {
            SpellDef.Summon s = c.spell().summon();
            int came = 0;
            for (int i = 0; i < Math.min(12, s.count() + c.upcast() * s.perSlot()); i++) {
                Mob mob = Minions.summon(p, s.entity(), c.duration(), c.slot());
                if (mob == null) continue;
                if (c.spell().concentration()) Concentration.onEnd(p, Minions.releaseLater(mob));
                came++;
            }
            return came == 0 ? "nothing answers" : came == 1 ? "it follows you" : came + " follow you";
        }
        EntityType<? extends Mob> type = switch (c.spell().icon()) {
            case "animate_dead" -> EntityType.SKELETON;
            case "conjure_animals" -> EntityType.WOLF;
            case "giant_insect" -> EntityType.SPIDER;
            case "conjure_elemental" -> EntityType.BLAZE;
            case "conjure_celestial" -> EntityType.IRON_GOLEM;
            case "find_steed" -> EntityType.HORSE;
            case "phantom_steed" -> EntityType.SKELETON_HORSE;
            case "find_familiar" -> EntityType.CAT;
            case "create_undead" -> EntityType.HUSK;
            default -> null;
        };
        if (type == null) {
            spirit(c, "dragon", 16);
            return "a dragon spirit circles you";
        }
        if (List.of("find_steed", "phantom_steed", "find_familiar").contains(c.spell().icon())) Minions.replace(p, type);
        int count = c.spell().icon().equals("conjure_animals") ? 2 + c.upcast() : c.spell().icon().equals("animate_dead") ? 1 + c.upcast() : c.spell().icon().equals("create_undead") ? 3 + c.upcast() : 1;
        for (int i = 0; i < Math.min(6, count); i++) {
            Mob mob = Minions.summon(p, type, c.duration(), c.slot());
            if (mob == null) continue;
            if (c.spell().concentration()) Concentration.onEnd(p, Minions.releaseLater(mob));
            if (c.spell().icon().equals("phantom_steed")) mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.4);
            if (c.spell().icon().equals("find_familiar")) {
                UUID id = mob.getUUID();
                Pulses.start(p, null, -1, c.duration(), () -> {
                    Mob cat = Minions.find(p.server, id);
                    if (cat != null && cat.level() == p.level() && cat.distanceToSqr(p) < 256 && RestEngine.inCombat(p) && c.sheet().tryUse("familiar", p.level().getGameTime(), Turns.again())) c.sheet().setBuff("studied_attacks", p.level().getGameTime() + Turns.effect());
                    return cat != null;
                }).follows(left -> -1);
            }
        }
        return count == 1 ? "it follows you" : count + " follow you";
    }

    // --- Blocks ---

    /** Builds only into empty space, and only where the player may build. */
    private static String raiseWall(Cast c) {
        ServerPlayer p = c.caster();
        ServerLevel level = p.serverLevel();
        Direction facing = p.getDirection();
        BlockPos middle = BlockPos.containing(SpellCastingEngine.lookedAt(p, c.range(), true));
        List<BlockPos> built = new ArrayList<>();
        for (int side = -4; side <= 4; side++) {
            for (int up = -2; up <= 3; up++) {
                BlockPos pos = middle.relative(facing.getClockWise(), side).above(up);
                if (!level.getBlockState(pos).canBeReplaced() || !p.mayInteract(level, pos) || p.blockPosition().equals(pos) || p.blockPosition().above().equals(pos)) continue;
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> e != p)) {
                    e.teleportTo(e.getX() + facing.getStepX() * 1.5, e.getY(), e.getZ() + facing.getStepZ() * 1.5);
                }
                if (UtilitySpells.place(p, pos, WALL)) built.add(pos);
            }
        }
        Fx.rise(level, Vec3.atBottomCenterOf(middle), 4, Look.of(c.spell()), "stone_spike", 10);
        Fx.sound(level, Vec3.atCenterOf(middle), "hit_nature");
        long permanent = c.now() + c.duration();
        Concentration.onEnd(p, () -> {
            if (level.getGameTime() >= permanent) return;
            for (BlockPos pos : built) if (level.getBlockState(pos) == WALL) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        });
        return "the wall stands";
    }

    static BlockHitResult block(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
    }

    private static boolean isCrop(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.is(Blocks.GRASS_BLOCK) && state.getBlock() instanceof BonemealableBlock b && b.isValidBonemealTarget(level, pos, state, false);
    }

    private static BlockPos growable(ServerPlayer p, double range) {
        BlockPos pos = block(p, range).getBlockPos();
        BlockState state = p.level().getBlockState(pos);
        return p.mayInteract(p.level(), pos) && state.getBlock() instanceof BonemealableBlock b && b.isValidBonemealTarget(p.level(), pos, state, false) ? pos : null;
    }

    private static void grow(ServerLevel level, BlockPos pos) {
        if (BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, pos)) level.levelEvent(1505, pos, 0);
    }

    private static BlockPos locked(ServerPlayer p, double range) {
        BlockPos pos = block(p, range).getBlockPos();
        BlockState state = p.level().getBlockState(pos);
        boolean closed = state.hasProperty(BlockStateProperties.OPEN) && !state.getValue(BlockStateProperties.OPEN) && !(state.getBlock() instanceof BaseEntityBlock);
        return closed && p.mayInteract(p.level(), pos) ? pos : null;
    }

    private static void open(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, level.getBlockState(pos).setValue(BlockStateProperties.OPEN, true), 10);
    }

    /** So that Raise Dead can call them back. */
    public static void rememberDeath(ServerPlayer p) {
        UtilitySpells.rememberDeath(p);
    }

    public static void forgetDeaths() {
        UtilitySpells.forgetDeaths();
    }

    /** Back to bed, or to where the world starts. */
    public static void recall(ServerPlayer p) {
        ServerLevel home = p.server.getLevel(p.getRespawnDimension());
        BlockPos bed = p.getRespawnPosition();
        Vec3 at = home == null || bed == null ? null : Player.findRespawnPositionAndUseSpawnBlock(home, bed, p.getRespawnAngle(), p.isRespawnForced(), true).orElse(null);
        if (at == null) {
            home = p.server.overworld();
            BlockPos spawn = home.getSharedSpawnPos();
            at = Vec3.atBottomCenterOf(home.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn));
        }
        p.teleportTo(home, at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    /** What a charged smite adds to a weapon hit, and what else it does to the target. */
    public static int smite(CharacterSheet sheet, ServerPlayer p, LivingEntity t, boolean crit) {
        long now = p.level().getGameTime();
        int total = 0;
        for (SpellDef s : SpellRegistry.all()) {
            String key = "smite:" + s.icon();
            if (s.shape() != SpellDef.Shape.SMITE || !sheet.hasBuff(key, now)) continue;
            int up = Math.max(0, sheet.buffPower(key) - s.level());
            sheet.endBuff(key);
            Look look = Look.of(s);
            Fx.burst(t.level(), t.getBoundingBox().getCenter(), 1.4, look);
            Fx.sound(t, "smite");
            if (s.icon().equals("true_strike")) {
                total += Math.max(0, sheet.getAbilityMod(sheet.build().castingAbility(s.id()))) + Cast.roll(1 + (sheet.getLevel() + 1) / 6, 6);
                continue;
            }
            int dice = s.dice() + up * s.upDice() + (s.icon().equals("divine_smite") && t.getMobType() == MobType.UNDEAD ? 1 : 0);
            total += Cast.roll(dice * (crit ? 2 : 1), s.sides());
            boolean took = s.icon().equals("searing_smite") || s.save() == null || !Saves.resists(t, s.save(), sheet.getSpellSaveDc(s.id()), false);
            if (took && s.condition() != null) {
                Conditions.apply(t, s.condition(), s.conditionTicks(), p);
                if (s.concentration()) Concentration.onEnd(p, () -> Conditions.end(t, s.condition()));
            }
            if (took && s.lingers()) linger(p, s, t, s.dice() + up * s.upDice(), sheet.getSpellSaveDc(s.id()), s.durationTicks());
            if (!took && s.concentration()) Concentration.end(p, sheet);
            switch (s.icon()) {
                case "searing_smite" -> t.setSecondsOnFire(4);
                case "ensnaring_strike" -> Fx.rise(t.level(), t.position(), 0.8, Look.NATURE, "vine", 4);
                case "divine_smite" -> {
                    if (sheet.build().has("smite_of_protection")) {
                        for (Player ally : t.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(10))) {
                            PlayerSheetCapability.get(ally).ifPresent(a -> a.setBuff("smite_of_protection", now + Turns.effect()));
                        }
                    }
                }
                default -> {}
            }
        }
        return total;
    }
}
