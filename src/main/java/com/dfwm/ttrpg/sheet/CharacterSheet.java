package com.dfwm.ttrpg.sheet;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.data.OriginFeat;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.data.SpeciesDef;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.nbt.CompoundTag;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Authoritative 5E character sheet state attached to each player.
 */
public class CharacterSheet {
    /** In front of the name of a bonus to Armor Class that a script gave for a while. */
    public static final String ARMOR_BONUS = "armor_bonus:";
    static final long NEVER = -1_000_000L;

    private boolean created = false;
    private CharacterBuild build = new CharacterBuild();
    /** A saved character whose species, background or class isn't there right now. Kept as it was until it is. */
    private CompoundTag lost;

    private final int[] currentSpellSlots = new int[9];
    private String lastSpellId = "";
    private String concentratingSpellId = "";
    private long concentrationExpiryTick = 0L;
    private final Set<String> freeCastsUsed = new LinkedHashSet<>();

    private int hitDiceRemaining = 1;
    private int exhaustionLevel = 0;
    private boolean heroicInspiration = false;
    private final Map<Pool, Integer> spent = new HashMap<>();

    /** Spells and powers at work on this player, by icon name. */
    private final TimedBonuses buffs = new TimedBonuses();
    private boolean flightGranted = false;

    private long lastShortRestTick = NEVER;
    private long lastLongRestTick = NEVER;
    private long lastAllAtOnceTick = NEVER;
    private boolean starterFocus;
    /** Magic items this character is attuned to, the oldest first. */
    private final Attunements attuned = new Attunements();
    /** Levels this player had before starting over. Up to here they cost nothing. */
    private int earnedLevel;
    /** Gifts that wait until the player turns them on. The others start switched on. */
    private static final Set<String> OFF_AT_FIRST = Set.of("darkvision");
    /** Gifts the player changed from how they start. */
    private final Set<String> switched = new HashSet<>();
    private int sleeplessDays;
    /** How far things are on their way back, by the names in {@code Cooldowns}. */
    private final Map<String, Integer> cooldowns = new HashMap<>();
    private boolean cooldownsWaiting;
    /** What scripts want to remember about this character. */
    private final Map<String, Integer> numbers = new HashMap<>();
    /** The look this player gave all of their magic, or null for what each spell looks like. */
    private Look magicLook;

    // Only meaningful within a session (never saved)
    private final Map<String, Long> lastUse = new HashMap<>();
    private UUID vexTargetUuid = null;
    private UUID markedTargetUuid = null;
    private final Swing swing = new Swing();
    private long lastCastTick = NEVER;

    private final Dying dying = new Dying();

    private final DiceTray dice = new DiceTray();

    // --- Backwards-clock-safe timer helpers ---
    public static boolean isTimerActive(long expiryTick, long nowTick, long maxDurationTicks) {
        if (expiryTick <= 0L) return false;
        long remaining = expiryTick - nowTick;
        if (remaining <= 0L) return false;
        // If clock jumped backwards by more than maxDurationTicks + 100, treat as stale.
        return remaining <= maxDurationTicks + 100L;
    }

    public static boolean isCooldownReady(long lastTick, long nowTick, long cooldownTicks) {
        long elapsed = nowTick - lastTick;
        if (elapsed < 0L) {
            return true; // Clock moved backwards -> reset stale cooldown
        }
        return elapsed >= cooldownTicks;
    }

    // --- Buffs ---

    public void setBuff(String id, long until, int power, UUID concentratingPlayer) {
        buffs.set(id, until, power, concentratingPlayer);
    }

    public void setBuff(String id, long until) {
        setBuff(id, until, 0, null);
    }

    /** A feature of this character starts. Files can change how long it lasts. */
    public void start(String feature, long now, int ticks) {
        setBuff(feature, now + Tuning.ticks(feature, ticks));
    }

    public boolean hasBuff(String id, long now) {
        return buffs.has(id, now);
    }

    public long buffUntil(String id) {
        return buffs.until(id);
    }

    public int buffPower(String id) {
        return buffs.power(id);
    }

    /** @return whether it was there */
    public boolean endBuff(String id) {
        return buffs.end(id);
    }

    /** The player whose concentration keeps it up, or null. */
    public UUID buffFrom(String id) {
        return buffs.from(id);
    }

    /** Ends what depends on the concentration of players who no longer keep it up. */
    public boolean endBuffsFrom(Predicate<UUID> gone) {
        return buffs.endFrom(gone);
    }

    /** Ends what this player's concentration kept up. */
    public boolean endBuffsFrom(UUID concentratingPlayer) {
        return buffs.endFrom(concentratingPlayer::equals);
    }

    /** Every buff still running. Forgets the rest. */
    public Set<String> activeBuffs(long now) {
        return buffs.active(now);
    }

    /** Things that work only so often: true, and the wait starts, when enough time passed since the last use. */
    public boolean tryUse(String id, long now, int waitTicks) {
        if (!isReady(id, now, waitTicks)) return false;
        lastUse.put(id, now);
        return true;
    }

    /** Whether {@link #tryUse} would say yes, without using it. */
    public boolean isReady(String id, long now, int waitTicks) {
        return isCooldownReady(lastUse.getOrDefault(id, NEVER), now, Tuning.wait(id, waitTicks));
    }

    public int getNumber(String id) {
        return numbers.getOrDefault(id, 0);
    }

    public void setNumber(String id, int value) {
        if (value == 0) numbers.remove(id);
        else numbers.put(id, value);
    }

    /** See {@link CharacterBuild#value}. */
    public int value(String word) {
        return build.value(word);
    }

    // --- Limited uses ---

    public int max(Pool p) {
        return p.max(build);
    }

    public int left(Pool p) {
        return Math.max(0, max(p) - spent.getOrDefault(p, 0));
    }

    public boolean spend(Pool p, int uses) {
        if (left(p) < uses) return false;
        spent.merge(p, uses, Integer::sum);
        return true;
    }

    /** Metamagic at level 20 during Innate Sorcery. */
    public boolean isFree(Power p, long now) {
        return p.isMetamagic() && build.has("arcane_apotheosis") && hasBuff("innate_sorcery", now);
    }

    /** Whether a feature can be paid for now, from its own uses or from what may stand in for them. */
    public boolean canPayFor(Power p) {
        return p.pool == null || left(p.pool) >= p.cost || canPayInstead(p.instead(build));
    }

    private boolean canPayInstead(Power.Instead i) {
        return i != null && (i.pool() == null ? lowestSlot(i.slot()) > 0 : left(i.pool()) >= i.cost());
    }

    public void payFor(Power p) {
        if (p.pool == null || spend(p.pool, p.cost)) return;
        Power.Instead i = p.instead(build);
        if (!canPayInstead(i)) return;
        if (i.pool() == null) consumeSpellSlot(lowestSlot(i.slot()));
        else spend(i.pool(), i.cost());
        if (i.pool() != Pool.PERSISTENT_RAGE) return;
        regain(Pool.RAGE, 1000);
        spend(Pool.RAGE, 1);
    }

    /** The lowest level, from this one up, that still has a spell slot, or 0. */
    public int lowestSlot(int from) {
        for (int l = Math.max(1, from); l <= 9; l++) if (currentSpellSlots[l - 1] > 0) return l;
        return 0;
    }

    public void regain(Pool p, int uses) {
        spent.computeIfPresent(p, (k, was) -> was <= uses ? null : was - uses);
    }

    // --- Creation and levels ---

    /** Starts play with a finished build. Check it with {@link Choices} first. */
    public void create(CharacterBuild newBuild) {
        this.created = true;
        this.lost = null;
        this.build = newBuild;
        completeLongRest();
    }

    /** The decisions behind this character. */
    public CharacterBuild build() {
        return build;
    }

    /** Gains one level. New picks then show up in {@code Choices.missing}. */
    public void levelUp() {
        int[] slotsBefore = getMaxSpellSlots();
        build.level++;
        Choices.prune(build); // the level may bring for free what was picked before
        hitDiceRemaining++;
        int[] slotsAfter = getMaxSpellSlots();
        for (int i = 0; i < 9; i++) currentSpellSlots[i] = Math.max(0, currentSpellSlots[i] + slotsAfter[i] - slotsBefore[i]);
        if (getCharacterClass().getCaster() == CharacterClass.Caster.PACT) restoreSlots(); // pact slots move up a level instead of adding up
    }

    /** Minecraft experience levels the next character level costs. */
    public int levelUpCost() {
        return build.level < earnedLevel ? 0 : TtrpgConfig.levelUpCost(build.level);
    }

    public boolean isOn(String gift) {
        return switched.contains(gift) == OFF_AT_FIRST.contains(gift);
    }

    /** @return whether it is on now */
    public boolean flip(String gift) {
        if (!switched.remove(gift)) switched.add(gift);
        return isOn(gift);
    }

    /** How far, in blocks, this character sees in the dark in black and white right now. 0 when it doesn't. */
    public int darkvision(long now) {
        if (hasBuff("true_seeing", now) || isOn("darkvision") && build.seesColoursInDark()) return 0;
        int own = isOn("darkvision") ? build.darkvision() : 0;
        return hasBuff("darkvision", now) ? Math.max(own, 45) : own;
    }

    /** Back to having no character. @param keepLevels the new one may grow to the same level for free */
    public void startOver(boolean keepLevels) {
        CharacterSheet fresh = new CharacterSheet();
        fresh.magicLook = magicLook;
        fresh.flightGranted = flightGranted;
        if (keepLevels) {
            fresh.earnedLevel = Math.max(earnedLevel, build.level);
            fresh.starterFocus = starterFocus;
            fresh.exhaustionLevel = exhaustionLevel;
            fresh.sleeplessDays = sleeplessDays;
        }
        copyFrom(fresh);
    }

    private void restoreSlots() {
        System.arraycopy(getMaxSpellSlots(), 0, currentSpellSlots, 0, 9);
    }

    // --- Attunement ---

    public boolean isAttuned(UUID item) {
        return attuned.has(item);
    }

    public int attunements() {
        return attuned.count();
    }

    /** @return the names of older items that had to make room */
    public List<String> attune(UUID item, String name, int limit) {
        return attuned.add(item, name, limit);
    }

    // --- Rests ---

    public void completeShortRest() {
        for (Pool p : Pool.values()) if (p.kind().onShortRest()) regain(p, p.shortRestGain(build));
        if (getCharacterClass().getCaster() == CharacterClass.Caster.PACT && Recovers.SPELL_SLOTS.onShortRest()) restoreSlots();
        if (!Recovers.CLASS_FEATURES.onShortRest()) return;
        if (max(Pool.SORCERY_POINTS) - left(Pool.SORCERY_POINTS) >= Math.max(1, build.level / 2) && spend(Pool.SORCEROUS_RESTORATION, 1)) regain(Pool.SORCERY_POINTS, build.level / 2);
        if (build.has("tireless")) setExhaustionLevel(exhaustionLevel - 1);
        freeCastsUsed.removeAll(build.picks("class.signature"));
    }

    public void completeLongRest() {
        recover(kind -> true);
        clearDownedState();
    }

    /** Brings back everything of these kinds. */
    public void recover(Predicate<Recovers> which) {
        if (which.test(Recovers.HIT_DICE)) {
            this.hitDiceRemaining = build.level;
            this.exhaustionLevel = Math.max(0, this.exhaustionLevel - 1);
        }
        if (which.test(Recovers.SPELL_SLOTS)) restoreSlots();
        spent.keySet().removeIf(p -> which.test(p.kind()));
        freeCastsUsed.removeIf(id -> which.test(build.freeSpellKind(id)));
        if (which.test(Recovers.SPECIES_TRAITS) && getSpecies().has("resourceful")) this.heroicInspiration = true;
    }

    public boolean spendHitDie() {
        if (hitDiceRemaining <= 0) return false;
        hitDiceRemaining--;
        return true;
    }

    public void regainHitDice(int n) {
        hitDiceRemaining = Math.min(build.level, hitDiceRemaining + n);
    }

    /** Spells whose free casting is spent. */
    public Set<String> freeCastsUsed() {
        return freeCastsUsed;
    }

    public Map<String, Integer> cooldowns() {
        return cooldowns;
    }

    /** Paused, by a fight or because the character is down. */
    public boolean areCooldownsWaiting() { return cooldownsWaiting; }
    public void setCooldownsWaiting(boolean waiting) { this.cooldownsWaiting = waiting; }

    public Look getMagicLook() { return magicLook; }
    public void setMagicLook(Look look) { this.magicLook = look; }

    // --- Derived 5E Stats ---
    public int getAbilityScore(Ability ability) {
        return build.score(ability);
    }

    public int getAbilityMod(Ability ability) {
        return build.mod(ability);
    }

    public int getProficiencyBonus() {
        return Rules5e.proficiencyBonus(build.level);
    }

    public int getSkillMod(Skill skill) {
        ProficiencyLevel trained = build.skill(skill);
        int mod = getAbilityMod(skill.getAbility()) + trained.apply(getProficiencyBonus());
        if (trained == ProficiencyLevel.NONE && build.has("jack_of_all_trades")) mod += getProficiencyBonus() / 2;
        boolean studied = build.hasOrder("THAUMATURGE") && (skill == Skill.ARCANA || skill == Skill.RELIGION)
                || build.hasOrder("MAGICIAN") && (skill == Skill.ARCANA || skill == Skill.NATURE);
        return mod + (studied ? Math.max(1, getAbilityMod(Ability.WIS)) : 0);
    }

    public boolean isSaveProficient(Ability ability) {
        return getCharacterClass().getSavingThrowProficiencies().contains(ability) || build.has("disciplined_survivor") || build.perks().stream().anyMatch(p -> p.saves().contains(ability))
                || build.has("slippery_mind") && (ability == Ability.WIS || ability == Ability.CHA);
    }

    public int getSaveMod(Ability ability) {
        return getAbilityMod(ability) + (isSaveProficient(ability) ? getProficiencyBonus() : 0);
    }

    public int getMaxHp() {
        return build.maxHp() + buffPower("aid") + buffPower("heroes_feast");
    }

    public int getCritThreshold() {
        int from = 20;
        for (Perk p : build.perks()) from = Math.min(from, p.criticalFrom());
        return from;
    }

    public int[] getMaxSpellSlots() {
        return build.clazz == null ? new int[9] : build.slots();
    }

    public int getSpellSaveDc(String spellId) {
        return Rules5e.spellSaveDc(build.level, getAbilityMod(build.castingAbility(spellId))) + TtrpgConfig.SAVE_DIFFICULTY.get();
    }

    /** The difficulty of the saves that class features ask for. */
    public int getFeatureDc(Ability ability) {
        return Rules5e.spellSaveDc(build.level, getAbilityMod(ability)) + TtrpgConfig.SAVE_DIFFICULTY.get();
    }

    public boolean hasSpellSlot(int slotLevel) {
        if (slotLevel <= 0) return true;
        if (slotLevel > 9) return false;
        return currentSpellSlots[slotLevel - 1] > 0;
    }

    public boolean consumeSpellSlot(int slotLevel) {
        if (slotLevel <= 0) return true;
        if (slotLevel > 9 || currentSpellSlots[slotLevel - 1] <= 0) return false;
        currentSpellSlots[slotLevel - 1]--;
        return true;
    }

    /** Gives back spell slots worth this many levels, strongest first, none above level 5. Returns how many came back. */
    public int recoverSlots(int levels) {
        int back = 0;
        int[] max = getMaxSpellSlots();
        for (int l = 5; l >= 1; l--) {
            while (levels >= l && currentSpellSlots[l - 1] < max[l - 1]) {
                currentSpellSlots[l - 1]++;
                levels -= l;
                back++;
            }
        }
        return back;
    }

    public boolean hasResistance(DamageType type) {
        return build.resistances().contains(type);
    }

    public boolean canPayFor(SpellDef spell) {
        if (spell.isCantrip() || hasFreeCast(spell.id()) || goesOn(spell.id()) || hasDivineIntervention(spell)) return true;
        for (int slot = spell.level(); slot <= 9; slot++) if (hasSpellSlot(slot)) return true;
        return false;
    }

    /** Whether a Divine Intervention is waiting that can pay for this spell. */
    public boolean hasDivineIntervention(SpellDef spell) {
        return buffs.isSet("divine_intervention") && (spell.level() <= 5 || build.has("greater_intervention"));
    }

    /** What death takes away. */
    public void forgetBuffs() {
        buffs.clear();
    }

    /** Whether the spell can be cast now without a slot. */
    public boolean hasFreeCast(String spellId) {
        return build.atWillSpells().contains(spellId)
                || spellId.equals("dfwm_ttrpg:hunters_mark") && left(Pool.FAVORED_ENEMY) > 0
                || build.freeSpells().contains(spellId) && !freeCastsUsed.contains(spellId);
    }

    public void useFreeCast(String spellId) {
        if (build.atWillSpells().contains(spellId)) return;
        if (!spellId.equals("dfwm_ttrpg:hunters_mark") || !spend(Pool.FAVORED_ENEMY, 1)) freeCastsUsed.add(spellId);
    }

    /** Everything that can be cast right now, cantrips first, then by spell level. */
    public List<SpellDef> getCastableSpells() {
        Set<String> ids = new LinkedHashSet<>(build.cantrips());
        ids.addAll(build.readySpells());
        if (goesOn(concentratingSpellId)) ids.add(concentratingSpellId);
        return ids.stream().map(SpellRegistry::get).filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(SpellDef::level)).toList();
    }

    /** Whether casting this again carries on with what already runs, for free. Also when it came from a scroll. */
    public boolean goesOn(String spellId) {
        SpellDef spell = SpellRegistry.get(spellId);
        return spell != null && spellId.equals(concentratingSpellId) && (buffs.isSet(spell.againKey()) || spell.has(SpellDef.Trait.ENDS_ON_RECAST) || spell.has(SpellDef.Trait.MOVABLE));
    }

    public boolean knowsSpell(String spellId) {
        return build.cantrips().contains(spellId) || build.readySpells().contains(spellId);
    }

    // --- Death Saves ---
    public void enterDownedState() {
        dying.start(true);
    }

    public void clearDownedState() {
        dying.start(false);
    }

    // --- Getters & Setters ---
    public boolean isCreated() { return created; }

    /** What an unreadable character needs, such as "example:witch", or empty when nothing is wrong. */
    public String missingContent() {
        return lost == null ? "" : CharacterBuild.missingContent(lost.getCompound("Build"));
    }

    public SpeciesDef getSpecies() { return build.species; }
    public CharacterClass getCharacterClass() { return build.clazz; }
    public int getLevel() { return build.level; }
    public Set<OriginFeat> getOriginFeats() { return build.feats(); }
    public boolean hasMastery(WeaponMastery mastery) {
        return mastery != null && build.picks("class.masteries").contains(mastery.name());
    }
    public int[] getCurrentSpellSlots() { return currentSpellSlots; }
    public String getLastSpellId() { return lastSpellId; }
    public void setLastSpellId(String id) { this.lastSpellId = id; }
    public String getConcentratingSpellId() { return concentratingSpellId; }
    public long getConcentrationExpiryTick() { return concentrationExpiryTick; }
    /** Use {@code Concentration} to end it, so that what it kept up ends too. */
    public void setConcentration(String spellId, long expiryTick) {
        this.concentratingSpellId = spellId;
        this.concentrationExpiryTick = expiryTick;
    }

    public int getHitDiceRemaining() { return hitDiceRemaining; }
    public int getExhaustionLevel() { return TtrpgConfig.EXHAUSTION.get() ? exhaustionLevel : 0; }
    public void setExhaustionLevel(int level) { this.exhaustionLevel = Math.max(0, Math.min(6, level)); }
    public boolean hasHeroicInspiration() { return heroicInspiration; }
    public void setHeroicInspiration(boolean val) { this.heroicInspiration = val; }

    /** Whether the mod switched on flying, so it only ever switches off its own. */
    public boolean isFlightGranted() { return flightGranted; }
    public void setFlightGranted(boolean granted) { this.flightGranted = granted; }

    public UUID getVexTargetUuid() { return vexTargetUuid; }
    public void setVexTarget(UUID uuid) { this.vexTargetUuid = uuid; }
    /** The target of Hex or Hunter's Mark. */
    public UUID getMarkedTargetUuid() { return markedTargetUuid; }
    public void setMarkedTarget(UUID uuid) { this.markedTargetUuid = uuid; }
    public long getLastShortRestTick() { return lastShortRestTick; }
    public void setLastShortRestTick(long t) { this.lastShortRestTick = t; }
    /** Whether the first focus was handed out already. */
    public boolean hasStarterFocus() { return starterFocus; }
    public void setStarterFocus(boolean given) { this.starterFocus = given; }
    /** Days without sleep that already had their chance to tire this character. */
    public int getSleeplessDays() { return sleeplessDays; }
    public void setSleeplessDays(int days) { this.sleeplessDays = days; }
    public long getLastLongRestTick() { return lastLongRestTick; }
    public void setLastLongRestTick(long t) { this.lastLongRestTick = t; }
    /** When everything last returned that returns every few minutes. */
    public long getLastAllAtOnceTick() { return lastAllAtOnceTick; }
    public void setLastAllAtOnceTick(long t) { this.lastAllAtOnceTick = t; }
    public long getLastCastTick() { return lastCastTick; }
    public void setLastCastTick(long t) { this.lastCastTick = t; }

    /** Remembers which creature the player swung at, so sweeps and Cleave don't count as full weapon hits. */
    public void beginSwing(int targetEntityId, long nowTick, float strength) {
        swing.begin(targetEntityId, nowTick, strength);
    }

    /** Returns the swing strength (0..1) if this creature is the current swing's target, else -1. One use per swing. */
    public float consumeSwing(int entityId, long nowTick) {
        return swing.consume(entityId, nowTick);
    }

    public boolean isDowned() { return dying.downed; }
    public int getDeathSuccesses() { return dying.successes; }
    public void setDeathSuccesses(int n) { dying.successes = Math.max(0, Math.min(3, n)); }
    public int getDeathFailures() { return dying.failures; }
    public long getLastDeathFailure() { return dying.lastFailure; }
    public void setLastDeathFailure(long tick) { dying.lastFailure = tick; }
    public void setDeathFailures(int n) { dying.failures = Math.max(0, Math.min(3, n)); }
    public DiceTray dice() { return dice; }

    // --- NBT Serialization ---
    public CompoundTag saveNbt() {
        if (lost != null) return lost.copy();
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Created", created);
        tag.put("Build", build.save());
        tag.putIntArray("SpellSlots", currentSpellSlots);
        tag.putString("LastSpell", lastSpellId);
        tag.putString("ConcentratingSpell", concentratingSpellId);
        tag.putLong("ConcentrationExpiry", concentrationExpiryTick);
        tag.putString("FreeCastsUsed", String.join(",", freeCastsUsed));

        tag.putInt("HitDice", hitDiceRemaining);
        tag.putInt("Exhaustion", exhaustionLevel);
        tag.putBoolean("HeroicInspiration", heroicInspiration);
        CompoundTag spentTag = new CompoundTag();
        spent.forEach((pool, uses) -> spentTag.putInt(pool.name(), uses));
        tag.put("Spent", spentTag);
        buffs.save(tag);
        tag.putBoolean("FlightGranted", flightGranted);
        tag.putLong("ShortRestTick", lastShortRestTick);
        tag.putLong("LongRestTick", lastLongRestTick);
        tag.putLong("AllAtOnceTick", lastAllAtOnceTick);

        dying.save(tag);
        tag.putBoolean("StarterFocus", starterFocus);
        tag.putInt("EarnedLevel", earnedLevel);
        tag.putString("SwitchedOff", String.join(" ", switched));
        tag.putInt("SleeplessDays", sleeplessDays);
        attuned.save(tag);
        CompoundTag cooldownsTag = new CompoundTag();
        cooldowns.forEach(cooldownsTag::putInt);
        tag.put("Cooldowns", cooldownsTag);
        CompoundTag numbersTag = new CompoundTag();
        numbers.forEach(numbersTag::putInt);
        tag.put("Numbers", numbersTag);
        tag.putBoolean("CooldownsWaiting", cooldownsWaiting);
        if (magicLook != null) tag.putString("MagicLook", magicLook.id());
        return tag;
    }

    public void loadNbt(CompoundTag tag) {
        lastUse.clear();
        if (tag == null) return;
        this.build = CharacterBuild.load(tag.getCompound("Build"));
        this.lost = tag.getBoolean("Created") && !CharacterBuild.missingContent(tag.getCompound("Build")).isEmpty() ? tag.copy() : null;
        // Characters from before the choice system have no build and must be made again.
        this.created = tag.getBoolean("Created") && build.species != null && build.background != null && build.clazz != null;

        int[] slots = tag.getIntArray("SpellSlots");
        if (slots.length == 9) System.arraycopy(slots, 0, this.currentSpellSlots, 0, 9);
        this.lastSpellId = tag.getString("LastSpell");
        this.concentratingSpellId = tag.getString("ConcentratingSpell");
        this.concentrationExpiryTick = tag.getLong("ConcentrationExpiry");
        this.freeCastsUsed.clear();
        for (String id : tag.getString("FreeCastsUsed").split(",")) if (!id.isEmpty()) freeCastsUsed.add(id);

        this.hitDiceRemaining = tag.getInt("HitDice");
        this.exhaustionLevel = Math.max(0, Math.min(6, tag.getInt("Exhaustion")));
        this.heroicInspiration = tag.getBoolean("HeroicInspiration");
        this.spent.clear();
        CompoundTag spentTag = tag.getCompound("Spent");
        for (Pool p : Pool.values()) if (spentTag.getInt(p.name()) > 0) spent.put(p, spentTag.getInt(p.name()));
        this.buffs.load(tag);
        this.flightGranted = tag.getBoolean("FlightGranted");
        this.lastShortRestTick = tag.contains("ShortRestTick") ? tag.getLong("ShortRestTick") : NEVER;
        this.lastLongRestTick = tag.contains("LongRestTick") ? tag.getLong("LongRestTick") : NEVER;
        this.lastAllAtOnceTick = tag.contains("AllAtOnceTick") ? tag.getLong("AllAtOnceTick") : NEVER;

        this.dying.load(tag);
        this.starterFocus = tag.getBoolean("StarterFocus");
        this.earnedLevel = tag.getInt("EarnedLevel");
        this.switched.clear();
        for (String id : tag.getString("SwitchedOff").split(" ")) if (!id.isEmpty()) switched.add(id);
        this.sleeplessDays = tag.getInt("SleeplessDays");
        this.attuned.load(tag);
        this.cooldowns.clear();
        CompoundTag cooldownsTag = tag.getCompound("Cooldowns");
        for (String id : cooldownsTag.getAllKeys()) cooldowns.put(id, cooldownsTag.getInt(id));
        this.numbers.clear();
        CompoundTag numbersTag = tag.getCompound("Numbers");
        for (String id : numbersTag.getAllKeys()) numbers.put(id, numbersTag.getInt(id));
        this.cooldownsWaiting = tag.getBoolean("CooldownsWaiting");
        this.magicLook = tag.contains("MagicLook") ? Look.byId(tag.getString("MagicLook")) : null;
        if (created) Choices.prune(build); // spells and options that a newer version of the mod renamed or dropped
    }

    public void copyFrom(CharacterSheet other) {
        loadNbt(other.saveNbt());
    }
}
