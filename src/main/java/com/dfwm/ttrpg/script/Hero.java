package com.dfwm.ttrpg.script;

import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Amount;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellEffects;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.dfwm.ttrpg.systems.Buffs;
import com.dfwm.ttrpg.systems.Conditions;
import com.dfwm.ttrpg.systems.Harm;
import com.dfwm.ttrpg.systems.Saves;
import com.dfwm.ttrpg.systems.TempHp;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Predicate;

/** A player with a character, as scripts see them. Every method is described in docs/scripts.md. */
public final class Hero {
    private static final Random RNG = new Random();

    private final ServerPlayer player;
    private final CharacterSheet sheet;
    private boolean changed;

    Hero(ServerPlayer player, CharacterSheet sheet) {
        this.player = player;
        this.sheet = sheet;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public int getLevel() {
        return sheet.getLevel();
    }

    public int getProficiency() {
        return sheet.getProficiencyBonus();
    }

    /** What the main hand holds. */
    public Weapon getWeapon() {
        return Weapon.held(player.getMainHandItem());
    }

    /** light, medium or heavy, or empty text. */
    public String getArmor() {
        ArmorClass.Weight worn = ArmorClass.worn(player);
        return worn == null ? "" : worn.name().toLowerCase(Locale.ROOT);
    }

    /** Whether a shield is in one of the hands. */
    public boolean getShield() {
        return ArmorClass.isShield(player.getMainHandItem()) || ArmorClass.isShield(player.getOffhandItem());
    }

    private long now() {
        return player.level().getGameTime();
    }

    // --- The character ---

    /** The bonus of an ability, such as "str". */
    public int mod(String ability) {
        return sheet.getAbilityMod(Ability.fromId(ability));
    }

    public int score(String ability) {
        return sheet.getAbilityScore(Ability.fromId(ability));
    }

    /** Whether this character has a feature, or picked an option of one. */
    public boolean has(String id) {
        return sheet.build().has(id) || sheet.build().answered(id);
    }

    /** How hard this character's powers are to resist: 8 + proficiency + the better of these abilities. */
    public int dc(String... abilities) {
        int best = -5;
        for (String a : abilities) best = Math.max(best, mod(a));
        return 8 + getProficiency() + best;
    }

    /** Rolls an amount such as "2d6+wis+3" and shows the dice. */
    public int roll(String amount) {
        int total = 0;
        for (Amount.Part p : Amount.parse(amount).parts()) {
            total += !p.word().isEmpty() ? sheet.value(p.word()) : p.sides() == 1 ? p.count() : sheet.dice().add(DiceEngine.rollDice(p.count(), p.sides(), 0, RNG)).total();
        }
        return total;
    }

    // --- Points and numbers ---

    private static Pool pool(String name) {
        for (Pool p : Pool.values()) if (p.name().equalsIgnoreCase(name)) return p;
        throw new IllegalArgumentException("There are no points called \"" + name + "\"");
    }

    public int left(String points) {
        return sheet.left(pool(points));
    }

    public int max(String points) {
        return sheet.max(pool(points));
    }

    /** @return whether there were enough. If not, none are spent */
    public boolean spend(String points, int count) {
        touch();
        return sheet.spend(pool(points), count);
    }

    public void regain(String points, int count) {
        touch();
        sheet.regain(pool(points), count);
    }

    /** A number that stays with the character, also after leaving the game. 0 until it is set. */
    public int number(String id) {
        return sheet.getNumber(id);
    }

    public void setNumber(String id, int value) {
        touch();
        sheet.setNumber(id, value);
    }

    // --- Time ---

    /** Something runs for a while. Files can use its name in "when". */
    public void start(String id, double seconds, int power) {
        touch();
        sheet.setBuff(id, now() + ticks(seconds), power, null);
    }

    public void start(String id, double seconds) {
        start(id, seconds, 0);
    }

    public boolean isRunning(String id) {
        return sheet.hasBuff(id, now());
    }

    /** The number it was started with. */
    public int power(String id) {
        return isRunning(id) ? sheet.buffPower(id) : 0;
    }

    /** @return whether it was running */
    public boolean end(String id) {
        boolean was = isRunning(id);
        if (was) touch();
        sheet.endBuff(id);
        return was;
    }

    /** True at most once in this many seconds. */
    public boolean once(String id, double seconds) {
        return sheet.tryUse("script:" + id, now(), ticks(seconds));
    }

    /** True at most once per turn, as long as the rules of this world say a turn is. */
    public boolean oncePerTurn(String id) {
        return sheet.tryUse("script:" + id, now(), Turns.once());
    }

    /** Whether a power with "switch" is on. */
    public boolean isOn(String id) {
        return sheet.isOn(id);
    }

    static int ticks(double seconds) {
        return (int) Math.round(seconds * 20);
    }

    // --- Spells ---

    /** Casts a spell without paying for it, as with a slot of this level. @return what to tell the player */
    public String cast(String spell, int slot) {
        SpellDef s = spell(spell);
        touch();
        try {
            return SpellCastingEngine.castFree(player, sheet, s, Math.max(slot, s.level()));
        } catch (Power.Refused r) {
            return r.getMessage();
        }
    }

    /** Why a spell would do nothing right now, or empty. */
    public String whyNot(String spell) {
        String why = SpellCastingEngine.whyNot(player, sheet, spell(spell));
        return why == null ? "" : why;
    }

    private static SpellDef spell(String id) {
        SpellDef s = SpellRegistry.get(id.contains(":") ? id : "dfwm_ttrpg:" + id);
        if (s == null) throw new IllegalArgumentException("There is no spell \"" + id + "\"");
        return s;
    }

    /** Pays with the lowest spell slot of at least this level. @return whether there was one */
    public boolean useSlot(int level) {
        int slot = sheet.lowestSlot(level);
        if (slot <= 0) return false;
        touch();
        return sheet.consumeSpellSlot(slot);
    }

    /** Gives back spell slots worth this many levels, strongest first, none above level 5. @return how many came back */
    public int regainSlot(int levels) {
        touch();
        return sheet.recoverSlots(levels);
    }

    // --- Doing things ---

    /** Damage of an element, as from magic. */
    public void hurt(LivingEntity target, double amount, String element) {
        Harm.deal(player, target, (float) amount, DamageType.valueOf(element.toUpperCase(Locale.ROOT)));
    }

    /** One more blow with the weapon in hand. */
    public void strike(LivingEntity target, double more) {
        Scripts.blow(player, target, more);
    }

    /** Whether the target shakes it off. */
    public boolean resists(LivingEntity target, String ability, int dc) {
        return Saves.resists(target, Ability.fromId(ability), dc, false);
    }

    /** @return whether it took hold. Bosses can't be stopped from fighting */
    public boolean afflict(LivingEntity target, String condition, double seconds) {
        return Conditions.apply(target, Condition.valueOf(condition.toUpperCase(Locale.ROOT)), ticks(seconds), player);
    }

    /** Pushes a creature away from this player. 1 is about 4 blocks. */
    public void push(LivingEntity target, double strength) {
        SpellEffects.push(target, player.position(), strength, 0.3);
    }

    /** Throws this player where they look. 1 is about 4 blocks, and an "up" of 0.4 is a normal jump. */
    public void leap(double forward, double up) {
        Vec3 way = Vec3.directionFromRotation(0, player.getYRot()).scale(forward);
        player.setDeltaMovement(way.x, up, way.z);
        player.connection.send(new ClientboundSetEntityMotionPacket(player)); // players move themselves, so their game has to know
    }

    /** Makes a creature drop what it holds. @return whether it held something */
    public boolean disarm(LivingEntity target) {
        ItemStack held = target.getMainHandItem();
        if (held.isEmpty()) return false;
        target.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ItemEntity dropped = target.spawnAtLocation(held);
        if (dropped != null) dropped.setPickUpDelay(40);
        return true;
    }

    public void heal(LivingEntity target, double amount) {
        target.heal((float) amount);
        Fx.on(target, Look.HEAL);
    }

    /** Takes away poison, blindness, curses and everything else that harms. */
    public void cure(LivingEntity target) {
        SpellEffects.restore(target);
    }

    public void temporary(LivingEntity target, double amount) {
        TempHp.give(target, (float) amount);
    }

    /** Armor Class for a while. Works for other players too, when you ask their hero. */
    public void armorBonus(String name, double seconds, int bonus) {
        start(CharacterSheet.ARMOR_BONUS + name, seconds, bonus);
    }

    /** Shows a message with the dice that were just rolled. */
    public void say(String text) {
        ModNetwork.sendDiceFeed(player, sheet, text);
    }

    // --- Looking around ---

    /** The creature you look at that you may hurt, or null. */
    public LivingEntity target(double blocks) {
        return SpellCastingEngine.findTarget(player, blocks, e -> Harm.canHarm(player, e));
    }

    /** The friend you look at, or null: players, pets, summoned creatures, villagers and golems. */
    public LivingEntity friend(double blocks) {
        return SpellCastingEngine.findTarget(player, blocks, this::isFriend);
    }

    public List<LivingEntity> foes(double blocks) {
        return near(blocks, e -> Harm.isFoe(player, e));
    }

    /** Friends around you, without you. */
    public List<LivingEntity> friends(double blocks) {
        return near(blocks, this::isFriend);
    }

    public boolean canHurt(LivingEntity e) {
        return Harm.canHarm(player, e);
    }

    public boolean isFriend(LivingEntity e) {
        return e != player && (e instanceof Player other ? !other.isSpectator() && !Harm.isRival(player, other) : Harm.isBystander(player, e));
    }

    private List<LivingEntity> near(double blocks, Predicate<LivingEntity> which) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(blocks), e -> e != player && e.isAlive() && e.distanceTo(player) <= blocks + 1 && which.test(e));
    }

    private void touch() {
        if (!changed) Scripts.settleLater(this);
        changed = true;
    }

    /** Tells the player's game what a script changed. */
    void settle() {
        changed = false;
        Buffs.apply(player, sheet);
        ModNetwork.syncToPlayer(player, sheet);
    }
}
