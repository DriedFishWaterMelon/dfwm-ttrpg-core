package com.dfwm.ttrpg.sheet;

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
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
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
    private static final long NEVER = -1_000_000L;
    /** The longest any buff may run: an hour, doubled by Extended Spell. Anything longer means the clock went backwards. */
    private static final int MAX_BUFF_TICKS = 144_000;

    /**
     * A timed bonus.
     *
     * @param power a number its effect uses, such as the slot level it was cast with
     * @param from  the player whose concentration keeps it up, or null
     */
    private record Buff(long until, int power, UUID from) {}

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
    private final Map<String, Buff> buffs = new HashMap<>();
    private boolean flightGranted = false;

    private long lastShortRestTick = NEVER;
    private long lastLongRestTick = NEVER;
    private boolean starterFocus;
    /** Levels this player had before starting over. Up to here they cost nothing. */
    private int earnedLevel;
    /** Gifts that work by themselves, but not now because the player wants to keep them. */
    private final Set<String> switchedOff = new HashSet<>();
    private int sleeplessDays;

    // Only meaningful within a session (never saved)
    private final Map<String, Long> lastUse = new HashMap<>();
    private UUID vexTargetUuid = null;
    private UUID markedTargetUuid = null;
    private int swingTargetId = -1;
    private long swingTick = NEVER;
    private float swingStrength = 0.0f;
    private long lastCastTick = NEVER;

    private boolean downed = false;
    private int deathSuccesses = 0;
    private int deathFailures = 0;
    private long lastDeathFailure = NEVER; // not saved

    private boolean diceInChat = false;
    private boolean dicePictures = true;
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
        buffs.put(id, new Buff(until, power, concentratingPlayer));
    }

    public void setBuff(String id, long until) {
        setBuff(id, until, 0, null);
    }

    /** A feature of this character starts. Files can change how long it lasts. */
    public void start(String feature, long now, int ticks) {
        setBuff(feature, now + Tuning.ticks(feature, ticks));
    }

    public boolean hasBuff(String id, long now) {
        Buff b = buffs.get(id);
        return b != null && isTimerActive(b.until, now, MAX_BUFF_TICKS);
    }

    public long buffUntil(String id) {
        Buff b = buffs.get(id);
        return b == null ? 0 : b.until;
    }

    public int buffPower(String id) {
        Buff b = buffs.get(id);
        return b == null ? 0 : b.power;
    }

    /** @return whether it was there */
    public boolean endBuff(String id) {
        return buffs.remove(id) != null;
    }

    /** The player whose concentration keeps it up, or null. */
    public UUID buffFrom(String id) {
        Buff b = buffs.get(id);
        return b == null ? null : b.from;
    }

    /** Ends what depends on the concentration of players who no longer keep it up. */
    public boolean endBuffsFrom(Predicate<UUID> gone) {
        return buffs.values().removeIf(b -> b.from != null && gone.test(b.from));
    }

    /** Ends what this player's concentration kept up. */
    public boolean endBuffsFrom(UUID concentratingPlayer) {
        return buffs.values().removeIf(b -> concentratingPlayer.equals(b.from));
    }

    /** Every buff still running. Forgets the rest. */
    public Set<String> activeBuffs(long now) {
        buffs.values().removeIf(b -> !isTimerActive(b.until, now, MAX_BUFF_TICKS));
        return Set.copyOf(buffs.keySet());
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
        return !switchedOff.contains(gift);
    }

    /** @return whether it is on now */
    public boolean flip(String gift) {
        return switchedOff.remove(gift) || !switchedOff.add(gift);
    }

    /** Back to having no character. @param keepLevels the new one may grow to the same level for free */
    public void startOver(boolean keepLevels) {
        CharacterSheet fresh = new CharacterSheet();
        fresh.diceInChat = diceInChat;
        fresh.dicePictures = dicePictures;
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

    // --- Rests ---

    public void completeShortRest() {
        for (Pool p : Pool.values()) regain(p, p.shortRestGain(build));
        if (getCharacterClass().getCaster() == CharacterClass.Caster.PACT) restoreSlots();
        if (max(Pool.SORCERY_POINTS) - left(Pool.SORCERY_POINTS) >= Math.max(1, build.level / 2) && spend(Pool.SORCEROUS_RESTORATION, 1)) regain(Pool.SORCERY_POINTS, build.level / 2);
        if (build.has("tireless")) setExhaustionLevel(exhaustionLevel - 1);
        freeCastsUsed.removeAll(build.picks("class.signature"));
    }

    public void completeLongRest() {
        this.hitDiceRemaining = build.level;
        this.exhaustionLevel = Math.max(0, this.exhaustionLevel - 1);
        restoreSlots();
        spent.clear();
        this.freeCastsUsed.clear();
        if (getSpecies().has("resourceful")) {
            this.heroicInspiration = true;
        }
        clearDownedState();
    }

    public boolean spendHitDie() {
        if (hitDiceRemaining <= 0) return false;
        hitDiceRemaining--;
        return true;
    }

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
        return getCharacterClass().getSavingThrowProficiencies().contains(ability) || build.has("disciplined_survivor")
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
        return getCharacterClass().slots(build.level);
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
        return buffs.containsKey("divine_intervention") && (spell.level() <= 5 || build.has("greater_intervention"));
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
        return spell != null && spellId.equals(concentratingSpellId) && (buffs.containsKey(spell.againKey()) || SpellCastingEngine.ENDS_ITSELF.contains(spell.icon()) || SpellCastingEngine.MOVES.contains(spell.icon()));
    }

    public boolean knowsSpell(String spellId) {
        return build.cantrips().contains(spellId) || build.readySpells().contains(spellId);
    }

    // --- Death Saves ---
    public void enterDownedState() {
        this.downed = true;
        this.deathSuccesses = 0;
        this.deathFailures = 0;
    }

    public void clearDownedState() {
        this.downed = false;
        this.deathSuccesses = 0;
        this.deathFailures = 0;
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
    public long getLastCastTick() { return lastCastTick; }
    public void setLastCastTick(long t) { this.lastCastTick = t; }

    /** Remembers which creature the player swung at, so sweeps and Cleave don't count as full weapon hits. */
    public void beginSwing(int targetEntityId, long nowTick, float strength) {
        this.swingTargetId = targetEntityId;
        this.swingTick = nowTick;
        this.swingStrength = strength;
    }

    /** Returns the swing strength (0..1) if this creature is the current swing's target, else -1. One use per swing. */
    public float consumeSwing(int entityId, long nowTick) {
        if (swingTargetId != entityId || swingTick != nowTick) return -1.0f;
        swingTargetId = -1;
        return swingStrength;
    }

    public boolean isDowned() { return downed; }
    public int getDeathSuccesses() { return deathSuccesses; }
    public void setDeathSuccesses(int n) { this.deathSuccesses = Math.max(0, Math.min(3, n)); }
    public int getDeathFailures() { return deathFailures; }
    public long getLastDeathFailure() { return lastDeathFailure; }
    public void setLastDeathFailure(long tick) { this.lastDeathFailure = tick; }
    public void setDeathFailures(int n) { this.deathFailures = Math.max(0, Math.min(3, n)); }
    public boolean isDiceInChat() { return diceInChat; }
    public void setDiceInChat(boolean shown) { this.diceInChat = shown; }
    public boolean hasDicePictures() { return dicePictures; }
    public void setDicePictures(boolean shown) { this.dicePictures = shown; }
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
        CompoundTag buffsTag = new CompoundTag();
        buffs.forEach((id, b) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("Until", b.until);
            one.putInt("Power", b.power);
            if (b.from != null) one.putUUID("From", b.from);
            buffsTag.put(id, one);
        });
        tag.put("Buffs", buffsTag);
        tag.putBoolean("FlightGranted", flightGranted);
        tag.putLong("ShortRestTick", lastShortRestTick);
        tag.putLong("LongRestTick", lastLongRestTick);

        tag.putBoolean("Downed", downed);
        tag.putInt("DeathSuccesses", deathSuccesses);
        tag.putInt("DeathFailures", deathFailures);
        tag.putBoolean("StarterFocus", starterFocus);
        tag.putInt("EarnedLevel", earnedLevel);
        tag.putString("SwitchedOff", String.join(" ", switchedOff));
        tag.putInt("SleeplessDays", sleeplessDays);
        tag.putBoolean("DiceInChat", diceInChat);
        tag.putBoolean("HideDice", !dicePictures);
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
        this.buffs.clear();
        CompoundTag buffsTag = tag.getCompound("Buffs");
        for (String id : buffsTag.getAllKeys()) {
            CompoundTag one = buffsTag.getCompound(id);
            buffs.put(id, new Buff(one.getLong("Until"), one.getInt("Power"), one.hasUUID("From") ? one.getUUID("From") : null));
        }
        this.flightGranted = tag.getBoolean("FlightGranted");
        this.lastShortRestTick = tag.contains("ShortRestTick") ? tag.getLong("ShortRestTick") : NEVER;
        this.lastLongRestTick = tag.contains("LongRestTick") ? tag.getLong("LongRestTick") : NEVER;

        this.downed = tag.getBoolean("Downed");
        this.deathSuccesses = tag.getInt("DeathSuccesses");
        this.deathFailures = tag.getInt("DeathFailures");
        this.starterFocus = tag.getBoolean("StarterFocus");
        this.earnedLevel = tag.getInt("EarnedLevel");
        this.switchedOff.clear();
        for (String id : tag.getString("SwitchedOff").split(" ")) if (!id.isEmpty()) switchedOff.add(id);
        this.sleeplessDays = tag.getInt("SleeplessDays");
        this.diceInChat = tag.getBoolean("DiceInChat");
        this.dicePictures = !tag.getBoolean("HideDice");
        if (created) Choices.prune(build); // spells and options that a newer version of the mod renamed or dropped
    }

    public void copyFrom(CharacterSheet other) {
        loadNbt(other.saveNbt());
    }
}
