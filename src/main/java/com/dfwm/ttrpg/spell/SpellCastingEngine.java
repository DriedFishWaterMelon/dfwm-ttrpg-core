package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.TtrpgApi;
import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.dfwm.ttrpg.systems.Buffs;
import com.dfwm.ttrpg.systems.Concentration;
import com.dfwm.ttrpg.systems.Conditions;
import com.dfwm.ttrpg.systems.Harm;
import com.dfwm.ttrpg.systems.Pulses;
import com.dfwm.ttrpg.systems.RestEngine;
import com.dfwm.ttrpg.systems.Saves;
import com.dfwm.ttrpg.systems.TempHp;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Casts spells: checks, aims, pays, and then lets the spell's shape decide what happens. */
public final class SpellCastingEngine {
    /** One-time powers that wait for the next spell. */
    private static final List<String> BENDS = List.of("careful_spell", "distant_spell", "empowered_spell", "extended_spell", "heightened_spell", "quickened_spell", "subtle_spell", "transmuted_spell", "twinned_spell", "overchannel");

    private SpellCastingEngine() {}

    /** What keeps this character from any magic, or null. */
    private static String whyNoMagic(ServerPlayer player, CharacterSheet sheet, long now) {
        if (ArmorClass.of(player, sheet, now).untrained()) return "You can't cast in armor you aren't trained for.";
        if (sheet.hasBuff("rage", now)) return "You are too angry to cast spells. Wait for your rage to end.";
        if (Buffs.isShaped(sheet, now) && !sheet.build().has("beast_spells")) return "You can't cast spells in animal shape.";
        return Conditions.isHelpless(player) ? "You can't act." : null;
    }

    static String whyNoScroll(ServerPlayer player, CharacterSheet sheet, SpellDef spell) {
        long now = player.level().getGameTime();
        String why = whyNoMagic(player, sheet, now);
        if (why != null) return why;
        if (sheet.hasBuff("gaseous_form", now) || sheet.hasBuff("antimagic_field", now)) return "Not possible right now.";
        try {
            aim(new Cast(player, sheet, spell, spell.level(), now, FROM_SCROLL, null, null));
        } catch (Power.Refused r) {
            return r.getMessage();
        }
        return null;
    }

    private static final Set<String> FROM_SCROLL = Set.of("scroll");

    /** From a wand or staff. Its spells are as hard to resist as those of a scroll. @return whether it was cast */
    public static boolean castFromItem(ServerPlayer player, CharacterSheet sheet, SpellDef spell, int slot) {
        if (!CharacterSheet.isCooldownReady(sheet.getLastCastTick(), player.level().getGameTime(), TtrpgConfig.CAST_COOLDOWN_TICKS.get())) return refuse(player, "Too soon after your last spell.");
        String whyNot = whyNoScroll(player, sheet, spell);
        return whyNot == null ? castScroll(player, sheet, spell, slot) : refuse(player, whyNot);
    }

    /** Needs no slot, no materials and no preparation. */
    static boolean castScroll(ServerPlayer player, CharacterSheet sheet, SpellDef spell, int slot) {
        long now = player.level().getGameTime();
        Aim aim;
        try {
            aim = aim(new Cast(player, sheet, spell, slot, now, FROM_SCROLL, null, null));
        } catch (Power.Refused r) {
            return refuse(player, r.getMessage());
        }
        sheet.setLastCastTick(now);
        finish(new Cast(player, sheet, spell, slot, now, FROM_SCROLL, aim.target, aim.at), false);
        return true;
    }

    /** The spell happens: concentration, dice, effects. @param again a repeated spell that already runs */
    private static void finish(Cast cast, boolean again) {
        SpellDef spell = cast.spell();
        CharacterSheet sheet = cast.sheet();
        if (spell.concentration() && !again) {
            Concentration.begin(cast.caster(), sheet, spell.id(), cast.now() + cast.duration());
            if (spell.isRepeatable()) sheet.setBuff(spell.againKey(), cast.now() + cast.duration(), cast.slot(), cast.caster().getUUID());
        }
        sheet.dice().open();
        String result = Fx.by(sheet, () -> launch(cast));
        ModNetwork.sendDiceFeed(cast.caster(), sheet, spell.name() + (cast.slot() > spell.level() ? " (level " + cast.slot() + ")" : "") + (result.isEmpty() ? "" : ": " + result));
        Buffs.apply(cast.caster(), sheet);
        Scripts.fireCast(cast.caster(), sheet, spell.id(), cast.slot());
    }

    /** @return whether it was cast */
    public static boolean castSpell(ServerPlayer player, CharacterSheet sheet, String spellId, int requestedSlot, boolean asRitual) {
        SpellDef spell = SpellRegistry.get(spellId);
        if (spell == null) return refuse(player, "No spell selected.");
        if (!sheet.knowsSpell(spellId) && !sheet.goesOn(spellId)) return refuse(player, "Spell not prepared: " + spell.name());

        long now = player.level().getGameTime();
        sheet.setLastSpellId(spellId);
        String whyNot = whyNoMagic(player, sheet, now);
        if (whyNot != null) return refuse(player, whyNot);
        boolean concentrating = sheet.getConcentratingSpellId().equals(spellId);
        if (concentrating && spell.has(SpellDef.Trait.ENDS_ON_RECAST)) {
            Concentration.end(player, sheet); // which sets off the fireball
            Buffs.apply(player, sheet);
            return true;
        }
        if (sheet.hasBuff("gaseous_form", now)) return refuse(player, "Mist can't cast spells.");
        if (sheet.hasBuff("antimagic_field", now)) return refuse(player, "No magic works inside your antimagic field.");
        if (concentrating && spell.has(SpellDef.Trait.MOVABLE) && MOVING.containsKey(player.getUUID())) return moveArea(player, sheet, spell, now);
        boolean again = concentrating && sheet.hasBuff(spell.againKey(), now);

        Set<String> bends = new HashSet<>();
        for (String b : BENDS) if (sheet.hasBuff(b, now) && applies(b, spell)) bends.add(b);
        if (!spell.quick() && !bends.contains("quickened_spell") && !CharacterSheet.isCooldownReady(sheet.getLastCastTick(), now, TtrpgConfig.CAST_COOLDOWN_TICKS.get())) return spell.isCantrip() ? false : refuse(player, "Too soon after your last spell.");

        if (again && !sheet.isReady(spell.againKey(), now, Turns.action())) return refuse(player, spell.name() + " is not ready yet."); // once per turn, also for quick spells

        String needs = again ? null : Materials.missing(player, sheet, spell);
        if (needs != null) return refuse(player, needs);

        // Work out the target first: a spell that can't do anything must not cost a slot.
        Aim aim;
        try {
            aim = aim(new Cast(player, sheet, spell, spell.level(), now, bends, null, null));
        } catch (Power.Refused r) {
            return refuse(player, r.getMessage());
        }

        if (bends.contains("twinned_spell") && second(new Cast(player, sheet, spell, spell.level(), now, bends, aim.target, aim.at)) == null) bends.remove("twinned_spell"); // nobody to share it, so it waits
        if (again) bends.removeAll(List.of("extended_spell", "subtle_spell"));

        boolean remembers = spell.shortId().equals("teleport") && player.isCrouching(); // only going there costs a slot
        int slot = remembers ? spell.level() : again ? sheet.buffPower(spell.againKey()) : spell.isCantrip() ? 0 : pay(player, sheet, spell, requestedSlot, asRitual);
        if (slot < 0) {
            boolean pact = sheet.getCharacterClass().getCaster() == CharacterClass.Caster.PACT;
            if (requestedSlot > spell.level()) return refuse(player, "No level " + requestedSlot + " slots left. Choose another in the spell wheel.");
            return refuse(player, Turns.words("No level " + spell.level() + "+ spell slots left. Take a " + (pact ? "Short" : "Long") + " Rest.", Recovers.SPELL_SLOTS));
        }
        if (!again) Materials.pay(player, spell);
        if (spell.isRepeatable()) sheet.tryUse(spell.againKey(), now, 0); // the wait starts
        bends.forEach(sheet::endBuff);
        sheet.setLastCastTick(bends.contains("quickened_spell") ? now - 1000 : now);

        finish(new Cast(player, sheet, spell, slot, now, bends, aim.target, aim.at), again);
        return true;
    }

    /** A power from a file that works like a spell. Costs no slot. @throws Power.Refused when it can't do anything right now */
    public static String castFree(ServerPlayer player, CharacterSheet sheet, SpellDef spell, int slot) {
        long now = player.level().getGameTime();
        Aim aim = aim(new Cast(player, sheet, spell, slot, now, Set.of(), null, null));
        Cast cast = new Cast(player, sheet, spell, slot, now, Set.of(), aim.target, aim.at);
        if (spell.concentration()) Concentration.begin(player, sheet, spell.id(), now + cast.duration());
        return launch(cast);
    }

    private record Aim(LivingEntity target, Vec3 at) {}

    private static Aim aim(Cast c) {
        ServerPlayer player = c.caster();
        SpellDef spell = c.spell();
        LivingEntity target = null;
        Vec3 at = null;
        switch (spell.shape()) {
            case BOLT -> {
                target = findTarget(player, c.range(), e -> Harm.canHarm(player, e) && SpellEffects.canAffect(spell, e));
                if (spell.shortId().equals("hellish_rebuke") && player.getLastHurtByMob() != null) {
                    LivingEntity attacker = player.getLastHurtByMob();
                    if (Harm.canHarm(player, attacker) && attacker.distanceTo(player) <= c.range()) target = attacker;
                }
                if (target == null && !spell.flies()) throw new Power.Refused("No target in sight for " + spell.name() + ".");
                if (target == null) return new Aim(null, lookedAt(player, c.range(), false));
            }
            case HEAL, ALLY -> {
                boolean heal = spell.shape() == SpellDef.Shape.HEAL;
                boolean raises = spell.shortId().equals("spare_the_dying") || spell.shortId().equals("revivify");
                target = player.isShiftKeyDown() && !raises ? player : findTarget(player, c.range(), e -> raises ? SpellEffects.isDowned(e) : heal ? (e instanceof Player || Harm.isBystander(player, e)) && e.getHealth() < e.getMaxHealth() : SpellEffects.hasCharacter(e));
                if (target == null) target = player;
                if (heal && target.getHealth() >= target.getMaxHealth() && !(spell.level() >= 6 && SpellEffects.isIll(target, false))) throw new Power.Refused("You are already at full health.");
            }
            case TELEPORT -> {
                at = findStepDestination(player, c.range());
                if (at == null) throw new Power.Refused("No room to step there.");
            }
            case BURST, ZONE -> at = lookedAt(player, c.range(), spell.shape() == SpellDef.Shape.ZONE);
            case SMITE -> {
                if (c.sheet().hasBuff("smite:" + spell.shortId(), c.now())) throw new Power.Refused(spell.name() + " is already waiting for your next hit.");
            }
            case CONE, LINE, NOVA, AURA, HEAL_AREA, SELF, ALLIES, SUMMON -> {}
        }
        String whyNot = SpellEffects.whyNot(player, c.sheet(), spell, target);
        if (whyNot != null) throw new Power.Refused(whyNot);
        boolean onlyAfflicts = spell.condition() != null && spell.save() != null && !spell.dealsDamage() && spell.action().isEmpty();
        boolean atOnce = spell.shape() == SpellDef.Shape.BURST || spell.shape() == SpellDef.Shape.CONE || spell.shape() == SpellDef.Shape.LINE || spell.shape() == SpellDef.Shape.NOVA;
        if (onlyAfflicts && atOnce && reached(new Cast(player, c.sheet(), spell, c.slot(), c.now(), c.bends(), null, at)).isEmpty()) throw new Power.Refused("Nobody there for " + spell.name() + ".");
        Scripts.checkSpell(new Cast(player, c.sheet(), spell, c.slot(), c.now(), c.bends(), target, at));
        return new Aim(target, at);
    }

    /** Why the spell would do nothing right now, or null. */
    public static String whyNot(ServerPlayer player, CharacterSheet sheet, SpellDef spell) {
        try {
            aim(new Cast(player, sheet, spell, spell.level(), player.level().getGameTime(), Set.of(), null, null));
            return null;
        } catch (Power.Refused r) {
            return r.getMessage();
        }
    }

    private static String launch(Cast c) {
        SpellDef spell = c.spell();
        boolean harms = spell.shape() == SpellDef.Shape.BOLT || spell.dealsDamage() && spell.shape() != SpellDef.Shape.SMITE && spell.shape() != SpellDef.Shape.SELF;
        if (harms && !c.bent("subtle_spell")) Buffs.revealBy(c.caster(), c.sheet());
        Fx.sound(c.caster(), spell.shape() == SpellDef.Shape.TELEPORT ? "teleport" : spell.shape() == SpellDef.Shape.SUMMON ? "summon" : c.look().castSound());
        Fx.cast(c.caster(), hand(c.caster()), c.look(), spell.isCantrip() ? 0 : c.slot());
        String result = perform(c);
        TtrpgApi.SpellAction action = TtrpgApi.spellAction(spell.action());
        String more = action == null ? "" : action.cast(c.caster(), c.sheet(), spell, c.slot(), c.target(), c.at());
        String told = Scripts.fireSpell("spell", c, c.target(), 0);
        return Stream.of(result, more == null ? "" : more, told).filter(t -> !t.isEmpty()).collect(Collectors.joining(", "));
    }

    private static boolean refuse(ServerPlayer player, String why) {
        player.displayClientMessage(Component.literal(why), true);
        return false;
    }

    /** Whether a waiting power has anything to do with this spell. Otherwise it keeps waiting. */
    private static boolean applies(String bend, SpellDef s) {
        boolean single = s.shape() == SpellDef.Shape.BOLT || s.shape() == SpellDef.Shape.HEAL || s.shape() == SpellDef.Shape.ALLY;
        return switch (bend) {
            case "careful_spell" -> s.shape() == SpellDef.Shape.BURST || s.shape() == SpellDef.Shape.CONE || s.shape() == SpellDef.Shape.LINE || s.shape() == SpellDef.Shape.NOVA || s.shape() == SpellDef.Shape.ZONE || s.shape() == SpellDef.Shape.AURA;
            case "distant_spell" -> s.range() > 0;
            case "empowered_spell" -> s.dealsDamage();
            case "extended_spell" -> s.durationTicks() > 0 || s.conditionTicks() > 0;
            case "heightened_spell" -> s.save() != null;
            case "quickened_spell" -> !s.quick();
            case "subtle_spell" -> true;
            case "transmuted_spell" -> s.dealsDamage() && Cast.CHANGEABLE.contains(s.type());
            case "twinned_spell" -> single;
            case "overchannel" -> s.dealsDamage() && !s.isCantrip() && s.level() <= 5;
            default -> false;
        };
    }

    /** Returns the slot level spent, the spell's own level if it was free, or -1 if nothing could pay for it. */
    private static int pay(ServerPlayer player, CharacterSheet sheet, SpellDef spell, int requestedSlot, boolean asRitual) {
        long now = player.level().getGameTime();
        if (asRitual && spell.ritual() && !RestEngine.inCombat(player)) return spell.level();
        if (sheet.hasBuff("divine_intervention", now) && (spell.level() <= 5 || sheet.build().has("greater_intervention"))) {
            sheet.endBuff("divine_intervention");
            return spell.level();
        }
        if (requestedSlot > spell.level()) return sheet.consumeSpellSlot(requestedSlot) ? requestedSlot : -1;
        if (sheet.hasFreeCast(spell.id())) {
            sheet.useFreeCast(spell.id());
            return spell.level();
        }
        for (int slot = spell.level(); slot <= 9; slot++) {
            if (!sheet.hasSpellSlot(slot)) continue;
            boolean recalled = slot <= 4 && sheet.build().chose("class.boon", "RECALL") && player.getRandom().nextInt(4) == 0;
            if (!recalled) sheet.consumeSpellSlot(slot);
            return slot;
        }
        return -1;
    }

    // --- Shapes ---

    /** Does what the spell does and says how it went. */
    private static String perform(Cast c) {
        ServerPlayer p = c.caster();
        SpellDef s = c.spell();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        return switch (s.shape()) {
            case BOLT -> bolt(c);
            case BURST -> s.shortId().equals("delayed_blast_fireball") ? SpellEffects.bead(c) : burst(c, 0);
            case CONE -> {
                Fx.cone(p.level(), hand(p), look, s.radius(), c.look());
                yield area(c, reached(c), eye);
            }
            case LINE -> {
                double length = length(c);
                if (s.shortId().equals("gust_of_wind")) Fx.gust(p.level(), hand(p), eye.add(look.scale(length)), c.look());
                else Fx.beam(p.level(), hand(p), eye.add(look.scale(length)), c.look());
                Fx.sound(p, c.look().hitSound());
                yield area(c, reached(c), eye);
            }
            case NOVA -> {
                Fx.ring(p.level(), p.position(), s.radius(), c.look());
                String model = s.model();
                if (!model.isEmpty()) Fx.rise(p.level(), p.position(), s.radius(), c.look(), model, 14);
                yield area(c, reached(c), p.position());
            }
            case ZONE, AURA -> s.has(SpellDef.Trait.TRAP) ? trap(c) : zone(c);
            case HEAL -> {
                int healed = SpellEffects.heal(c, c.target());
                LivingEntity second = c.bent("twinned_spell") ? second(c) : null;
                if (second != null) SpellEffects.heal(c, second);
                yield "+" + healed + " hit points" + (c.target() == p ? "" : " for " + c.target().getName().getString());
            }
            case HEAL_AREA -> {
                Fx.ring(p.level(), p.position(), s.radius(), Look.HEAL);
                int healed = 0;
                List<Player> allies = SpellEffects.allies(c);
                for (Player ally : allies) healed += SpellEffects.heal(c, ally);
                List<LivingEntity> others = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(s.radius()), e -> e.isAlive() && Harm.isBystander(p, e) && e.getHealth() < e.getMaxHealth());
                for (LivingEntity other : others) healed += SpellEffects.heal(c, other);
                int more = allies.size() - 1 + others.size();
                yield "+" + healed + " hit points for you" + (more == 0 ? "" : " and " + more + (more == 1 ? " friend" : " friends"));
            }
            case ALLY -> {
                LivingEntity second = c.bent("twinned_spell") ? second(c) : null;
                if (second instanceof ServerPlayer other) SpellEffects.ally(c, other);
                yield SpellEffects.ally(c, (ServerPlayer) c.target());
            }
            case ALLIES -> {
                Fx.ring(p.level(), p.position(), s.radius(), c.look());
                String result = "";
                for (Player ally : SpellEffects.allies(c)) result = SpellEffects.ally(c, (ServerPlayer) ally);
                yield result;
            }
            case SELF -> SpellEffects.self(c);
            case SMITE -> {
                Fx.on(p, c.look());
                c.sheet().setBuff("smite:" + s.shortId(), c.now() + c.duration(), c.slot(), s.concentration() ? p.getUUID() : null);
                yield "ready for your next weapon hit";
            }
            case TELEPORT -> {
                Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1.2, c.look());
                p.stopRiding();
                p.teleportTo(c.at().x, c.at().y, c.at().z);
                p.fallDistance = 0.0f;
                Fx.burst(p.level(), c.at().add(0, 1, 0), 1.2, c.look());
                yield "";
            }
            case SUMMON -> SpellEffects.summon(c);
        };
    }

    /** How far a ray gets before a wall stops it. */
    private static double length(Cast c) {
        ServerPlayer p = c.caster();
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(c.range())), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation().distanceTo(eye);
    }

    /** Whom an area that acts at once would touch right now. */
    private static List<LivingEntity> reached(Cast c) {
        ServerPlayer p = c.caster();
        double radius = c.spell().radius();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        return switch (c.spell().shape()) {
            case CONE -> around(c, eye, radius, e -> look.dot(e.getBoundingBox().getCenter().subtract(eye).normalize()) > 0.6 && p.hasLineOfSight(e));
            case LINE -> {
                double length = length(c);
                yield around(c, eye, length + 1, e -> {
                    Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
                    double along = to.dot(look);
                    return along > 0 && along < length + 1 && to.subtract(look.scale(along)).length() < 1.2 + e.getBbWidth() / 2;
                });
            }
            case NOVA -> around(c, p.position(), radius, e -> true);
            default -> around(c, c.at(), radius, e -> Explosion.getSeenPercent(c.at().add(0, 0.3, 0), e) > 0.0f);
        };
    }

    /** @param more extra damage */
    static String burst(Cast c, int more) {
        ServerPlayer p = c.caster();
        SpellDef s = c.spell();
        String model = s.model();
        if (s.has(SpellDef.Trait.EXPLODES)) {
            if (s.shortId().equals("flame_strike")) Fx.column(p.level(), c.at(), s.radius(), Look.FIRE);
            else Fx.missile(p.level(), hand(p), c.at(), c.look(), model);
            Fx.blast(p.level(), c.at().add(0, 0.5, 0), s.radius(), c.look());
            return area(c, reached(c), c.at(), more);
        }
        if (model.equals("meteor")) {
            Fx.fall(p.level(), c.at(), s.radius(), c.look(), model, 7); // each of them explodes where it lands
            return area(c, reached(c), c.at(), more);
        }
        if (model.equals("hail")) {
            Fx.fall(p.level(), c.at(), s.radius(), c.look(), model, 14);
            return area(c, reached(c), c.at(), more);
        }
        if (s.dealsDamage()) Fx.bolt(p.level(), hand(p), c.at(), c.look(), model);
        Fx.burst(p.level(), c.at().add(0, 0.5, 0), s.radius(), c.look());
        Fx.sound(p.level(), c.at(), c.look().hitSound());
        return area(c, reached(c), c.at(), more);
    }

    /** Whom Twinned Spell reaches besides the target: the nearest foe, or a friend, or you. Null when there is nobody. */
    private static LivingEntity second(Cast c) {
        if (c.target() == null) return null;
        if (c.spell().shape() == SpellDef.Shape.BOLT) return nearest(c, c.target(), 8, List.of(c.target())).orElse(null);
        boolean heal = c.spell().shape() == SpellDef.Shape.HEAL;
        return c.target().level().getEntitiesOfClass(Player.class, c.target().getBoundingBox().inflate(8), a -> a != c.target() && a.isAlive() && !a.isSpectator()
                && (heal ? a.getHealth() < a.getMaxHealth() : SpellEffects.hasCharacter(a))).stream().min(Comparator.comparing((Player a) -> a == c.caster()).thenComparing(c.target()::distanceToSqr)).orElse(null);
    }

    /** Where spells leave the caster. */
    private static Vec3 hand(ServerPlayer p) {
        return p.getEyePosition().add(p.getLookAngle().scale(0.6)).add(p.getLookAngle().cross(new Vec3(0, 1, 0)).scale(0.3)).subtract(0, 0.25, 0);
    }

    private static List<LivingEntity> around(Cast c, Vec3 center, double radius, Predicate<LivingEntity> also) {
        boolean spare = c.bent("careful_spell") || c.sheet().build().has("sculpt_spells");
        boolean chooses = spare || c.spell().has(SpellDef.Trait.SPARES_BYSTANDERS);
        return c.caster().level().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius), e -> Harm.canHarm(c.caster(), e)
                && !(spare && Harm.isFriendly(e)) && !(chooses && Harm.isBystander(c.caster(), e)) && e.getBoundingBox().distanceToSqr(center) <= radius * radius && also.test(e));
    }

    /** The spell on its way from the caster's hand. @param target may be null */
    private static void fly(Cast c, Vec3 to, LivingEntity target) {
        if (c.spell().has(SpellDef.Trait.APPEARS)) return;
        if (target != null && !c.spell().dealsDamage() && !c.spell().has(SpellDef.Trait.RAY)) {
            Fx.ribbon(hand(c.caster()), target, c.look());
            return;
        }
        if (c.spell().has(SpellDef.Trait.RAY)) Fx.beam(c.caster().level(), hand(c.caster()), to, c.look());
        else if (c.caster().getEyePosition().distanceTo(to) > 3) Fx.bolt(c.caster().level(), hand(c.caster()), to, c.look(), c.spell().model());
    }

    private static String bolt(Cast c) {
        if (c.spell().shortId().equals("eldritch_blast")) {
            // Something from beyond answers: death first, then a whisper in the mind
            Vec3 at = c.target() == null ? c.at() : c.target().getBoundingBox().getCenter();
            Fx.echo(c.caster().level(), at, Look.NECROTIC.hitSound(), 5);
            Fx.echo(c.caster().level(), at, Look.PSYCHIC.hitSound(), 9);
        }
        if (c.target() == null) {
            fly(c, c.at(), null);
            Fx.burst(c.caster().level(), c.at(), 0.8, c.look());
            Fx.sound(c.caster().level(), c.at(), c.look().hitSound());
            return "hits nobody";
        }
        List<LivingEntity> targets = new ArrayList<>(List.of(c.target()));
        if (c.bent("twinned_spell")) nearest(c, c.target(), 8, targets).ifPresent(targets::add);
        StringBuilder out = new StringBuilder();
        for (LivingEntity t : targets) {
            Vec3 middle = t.getBoundingBox().getCenter();
            fly(c, middle, t);
            if (c.spell().shortId().equals("guiding_bolt") || c.spell().shortId().equals("sacred_flame")) Fx.column(t.level(), t.position(), 0.8, Look.HOLY);
            Fx.burst(t.level(), middle, c.spell().dealsDamage() ? 1 + c.slot() * 0.07 : 0.8, c.look());
            Fx.sound(t, c.look().hitSound());
            out.append(out.isEmpty() ? "" : "; ").append(strike(c, t, c.spell().dealsDamage() ? c.damage() : 0));
        }
        if (c.spell().shortId().equals("chain_lightning")) {
            List<LivingEntity> hit = new ArrayList<>(targets);
            for (int i = 0; i < 3 + c.upcast(); i++) {
                LivingEntity next = nearest(c, c.target(), 9, hit).orElse(null);
                if (next == null) break;
                hit.add(next);
                Fx.beam(next.level(), c.target().getBoundingBox().getCenter(), next.getBoundingBox().getCenter(), Look.LIGHTNING);
                strike(c, next, c.damage());
            }
            if (hit.size() > targets.size()) out.append(", and ").append(hit.size() - targets.size()).append(" more struck");
        }
        // Nothing took hold, so there is nothing to concentrate on
        boolean control = c.spell().concentration() && !c.spell().dealsDamage() && c.spell().save() != null && !c.spell().isRepeatable();
        if (control && Arrays.stream(out.toString().split("; ")).allMatch(r -> r.startsWith("resisted"))) Concentration.end(c.caster(), c.sheet());
        return out.toString();
    }

    private static Optional<LivingEntity> nearest(Cast c, LivingEntity from, double range, List<LivingEntity> except) {
        return from.level().getEntitiesOfClass(LivingEntity.class, from.getBoundingBox().inflate(range), e -> !except.contains(e) && Harm.isFoe(c.caster(), e) && from.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(from::distanceToSqr));
    }

    /** One creature against the spell: its save, the damage, and whatever else the spell does. */
    private static String strike(Cast c, LivingEntity t, int damage) {
        SpellDef s = c.spell();
        boolean resisted = s.save() != null && Saves.resists(t, s.save(), c.dc(), c.bent("heightened_spell"));
        float dealt = damage;
        if (resisted) dealt = damage * resistedPart(c);
        DamageType type = s.dealsDamage() ? c.type(t) : s.type();
        if (type != null && Harm.isImmune(t, type)) dealt = 0;
        if (dealt > 0) {
            dealt += SpellEffects.markBonus(c, t);
            Harm.deal(c.caster(), t, dealt, type);
            tempHpFromPotent(c);
        }
        boolean took = !resisted && t.isAlive() && s.condition() != null && afflict(c, t);
        String extra = resisted ? "" : SpellEffects.onHit(c, t, dealt);
        List<String> out = new ArrayList<>();
        if (s.dealsDamage()) out.add(Math.round(dealt) + " " + type.getDisplayName().toLowerCase());
        if (resisted) out.add("resisted");
        else if (s.condition() != null && t.isAlive()) out.add(took ? s.condition().done : "too strong to be " + s.condition().done);
        if (!extra.isEmpty()) out.add(extra);
        if (s.lingers() && !resisted) SpellEffects.linger(c.caster(), s, t, s.dice() + c.upcast() * s.upDice(), c.dc(), c.duration());
        else if (s.lingers()) Concentration.end(c.caster(), c.sheet());
        if (!t.isAlive()) out.add("slain");
        return String.join(", ", out);
    }

    /** How much of the damage reaches a creature that made its save. */
    private static float resistedPart(Cast c) {
        if (c.spell().half()) return 0.5f;
        if (!c.spell().isCantrip()) return 0;
        return (TtrpgConfig.RESISTED_CANTRIPS_HURT.get() ? 0.5f : 0) + (c.sheet().build().has("potent_cantrip") ? 0.5f : 0);
    }

    private static void tempHpFromPotent(Cast c) {
        if (!c.spell().isCantrip() || !c.sheet().build().has("improved_blessed_strikes") || !c.sheet().build().chose("class.strikes", "POTENT")) return;
        TempHp.give(c.caster(), 2 * Math.max(1, c.mod()));
    }

    private static boolean afflict(Cast c, LivingEntity t) {
        Condition cond = c.spell().condition();
        if (!Conditions.apply(t, cond, c.conditionTicks(), c.caster(), c.look())) return false;
        if (c.spell().concentration()) Concentration.onEnd(c.caster(), () -> Conditions.end(t, cond));
        return true;
    }

    private static String area(Cast c, List<LivingEntity> targets, Vec3 from) {
        return area(c, targets, from, 0);
    }

    private static String area(Cast c, List<LivingEntity> targets, Vec3 from, int more) {
        SpellDef s = c.spell();
        int damage = s.dealsDamage() ? c.damage() + more : 0;
        int resisted = 0;
        int slain = 0;
        int immune = 0;
        for (LivingEntity t : targets) {
            boolean strong = s.save() != null && Saves.resists(t, s.save(), c.dc(), c.bent("heightened_spell"));
            if (strong) resisted++;
            float dealt = strong ? damage * resistedPart(c) : damage;
            if (dealt > 0) Harm.deal(c.caster(), t, dealt, c.type(t));
            if (!strong && t.isAlive()) {
                if (s.condition() != null && !afflict(c, t)) immune++;
                SpellEffects.onAreaHit(c, t, from);
                if (s.lingers()) SpellEffects.linger(c.caster(), s, t, s.dice() / 2, c.dc(), c.duration());
            }
            if (!t.isAlive()) slain++;
        }
        SpellEffects.afterArea(c, from);
        if (targets.isEmpty()) return "nobody was hit";
        String who = targets.size() == 1 ? "1 creature" : targets.size() + " creatures";
        return (damage > 0 ? damage + " " + s.type().getDisplayName().toLowerCase() + " to " + who : who + " caught") + (resisted > 0 ? ", " + resisted + " resisted" : "") + (immune > 0 ? ", " + immune + " too strong" : "") + (slain > 0 ? ", " + slain + " slain" : "");
    }

    /** Waits unseen until an enemy steps on it, then bursts. */
    private static String trap(Cast c) {
        ServerPlayer p = c.caster();
        AABB plate = new AABB(c.at(), c.at()).inflate(1.5, 1, 1.5);
        Fx.ring(p.level(), c.at(), 1.5, c.look());
        Pulses.start(p, c.at(), -1, c.duration(), 4, () -> { // often, or runners would get across
            if (p.level().getEntitiesOfClass(LivingEntity.class, plate, e -> Harm.isFoe(p, e)).isEmpty()) return true;
            burst(c, 0);
            return false;
        });
        return "it waits for an enemy";
    }

    private static final Map<LivingEntity, Map<String, Long>> TOUCHED = new WeakHashMap<>();

    /** Several areas of the same spell don't add up, whoever cast them. */
    private static boolean soloHit(LivingEntity t, String spell) {
        long now = t.level().getGameTime();
        Map<String, Long> last = TOUCHED.computeIfAbsent(t, k -> new HashMap<>());
        if (now - last.getOrDefault(spell, now - Pulses.EVERY) < Pulses.EVERY) return false;
        last.put(spell, now);
        return true;
    }

    /** An area on the ground that its caster can still move. */
    private record Moving(Pulses.Pulse pulse, Vec3[] center, Cast cast) {}

    private static final Map<UUID, Moving> MOVING = new HashMap<>();

    private static boolean moveArea(ServerPlayer player, CharacterSheet sheet, SpellDef spell, long now) {
        Moving area = MOVING.get(player.getUUID());
        if (!sheet.tryUse("move:" + spell.shortId(), now, Turns.action())) return refuse(player, spell.name() + " can't move again yet.");
        Vec3 to = lookedAt(player, area.cast.range(), true);
        if (!area.pulse.moveTo(to, left -> Fx.zone(player.level(), to, spell.radius(), left, area.cast.look(), spell.model()))) return refuse(player, spell.name() + " is too far away.");
        area.center[0] = to;
        Fx.sound(player, area.cast.look().castSound());
        return true;
    }

    /** An area that keeps acting, on the ground or around the caster. */
    private static String zone(Cast c) {
        ServerPlayer p = c.caster();
        SpellDef s = c.spell();
        boolean moves = s.shape() == SpellDef.Shape.AURA;
        String model = s.model();
        int fx = moves ? Fx.orbit(p, s.radius() * 0.6, c.duration(), c.look(), model, 5) : Fx.zone(p.level(), c.at(), s.radius(), c.duration(), c.look(), model);
        boolean guardian = s.shortId().equals("guardian_of_faith");
        int[] budget = {guardian ? 60 : Integer.MAX_VALUE};
        boolean[] first = {true};
        Vec3[] spot = {c.at()};
        Pulses.Pulse pulse = Pulses.start(p, c.at(), fx, c.duration(), () -> {
            Vec3 center = moves ? p.position() : spot[0];
            boolean any = false;
            for (LivingEntity t : around(c, center, s.radius(), e -> Harm.isFoe(p, e) || e instanceof Player other && (!moves || Harm.isRival(p, other)))) {
                if (!soloHit(t, s.shortId())) continue;
                boolean strong = s.save() != null && Saves.resists(t, s.save(), c.dc(), c.bent("heightened_spell"));
                if (moves || s.has(SpellDef.Trait.SLOWS)) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1), p);
                if (!strong && s.condition() != null) Conditions.apply(t, s.condition(), s.conditionTicks(), p, c.look());
                if (!strong) SpellEffects.onAreaHit(c, t, center);
                if (!s.dealsDamage() || strong && !s.half()) continue;
                float dealt = (c.damage() + (first[0] && s.shortId().equals("wall_of_ice") ? c.damage() : 0)) * (strong ? 0.5f : 1.0f);
                Harm.deal(p, t, dealt, c.type(t));
                Fx.on(t, c.look());
                budget[0] -= Math.round(dealt);
                any = true;
            }
            first[0] = false;
            if (any) Fx.sound(p.level(), center, c.look().hitSound());
            return budget[0] > 0;
        });
        if (moves) pulse.follows(left -> Fx.orbit(p, s.radius() * 0.6, left, c.look(), model, 5));
        if (s.concentration()) Concentration.onEnd(p, pulse::stop);
        if (s.has(SpellDef.Trait.MOVABLE)) {
            MOVING.put(p.getUUID(), new Moving(pulse, spot, c));
            Concentration.onEnd(p, () -> MOVING.remove(p.getUUID()));
        }
        return "";
    }

    // --- Aiming ---

    /** The visible creature closest to the crosshair, or null. */
    public static LivingEntity findTarget(ServerPlayer player, double range, Predicate<LivingEntity> filter) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(2.0);
        LivingEntity best = null;
        double bestMiss = Double.MAX_VALUE;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive() && filter.test(e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            if (along <= 0 || along > range) continue;
            // Distance from the aim line, minus the body's own size: a little aim assist at any range.
            double miss = Math.sqrt(Math.max(0, to.lengthSqr() - along * along)) - Math.max(e.getBbWidth(), e.getBbHeight()) / 2.0;
            if (miss < 0.75 && miss < bestMiss && player.hasLineOfSight(e)) {
                best = e;
                bestMiss = miss;
            }
        }
        return best;
    }

    /** The block or creature under the crosshair. @param onGround drops the spot to the floor below it */
    static Vec3 lookedAt(ServerPlayer player, double range, boolean onGround) {
        LivingEntity aimedAt = findTarget(player, range, e -> Harm.canHarm(player, e));
        Vec3 spot;
        if (aimedAt != null) {
            spot = aimedAt.position().add(0, onGround ? 0.05 : aimedAt.getBbHeight() * 0.4, 0);
        } else {
            Vec3 start = player.getEyePosition();
            BlockHitResult hit = player.level().clip(new ClipContext(start, start.add(player.getLookAngle().scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            spot = hit.getLocation().subtract(player.getLookAngle().scale(0.3));
        }
        if (!onGround) return spot;
        BlockHitResult floor = player.level().clip(new ClipContext(spot.add(0, 0.5, 0), spot.subtract(0, 12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return floor.getLocation().add(0, 0.05, 0);
    }

    /** Up in the air you would only fall, so the spot is on the ground below. Null over the void. */
    private static Vec3 onGround(ServerPlayer player, Vec3 feet) {
        BlockHitResult below = player.level().clip(new ClipContext(feet, feet.subtract(0, 128, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        if (below.getType() == HitResult.Type.MISS) return null;
        if (feet.y - below.getLocation().y <= 3) return feet;
        Vec3 ground = below.getLocation();
        return player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(ground)) ? ground : feet;
    }

    /** The farthest spot along the crosshair where the player fits, or null. */
    public static Vec3 findStepDestination(ServerPlayer player, double range) {
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        BlockHitResult hit = player.level().clip(new ClipContext(start, start.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        for (double d = hit.getLocation().distanceTo(start); d >= 1.5; d -= 0.25) {
            Vec3 aim = start.add(look.scale(d));
            for (double drop = 0.0; drop <= player.getEyeHeight(); drop += 0.4) {
                Vec3 feet = aim.subtract(0, drop, 0);
                if (player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(feet))) return onGround(player, feet);
            }
        }
        return null;
    }
}
