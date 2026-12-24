package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.Cooldowns;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/** A wand or staff: casts without slots, from charges that return each day. Holding use longer puts more charges into the spell. */
public final class ChargedItem extends AttunedItem {
    private static final Pattern DAILY = Pattern.compile("1d6 \\+ \\d (charges )?return each day");
    private static final String CHARGES = "Charges"; // missing while full
    private static final String DAY = "Day";
    private static final String TIME = "Time";
    private static final int DAY_TICKS = 24000;
    /** Further days without the item add nothing: it is full by then. */
    private static final int MOST_DAYS = 10;
    private static final int TICKS_PER_CHARGE = 15;

    /** What some charges do. */
    record Spell(String icon, int slot) {}

    private final int most;
    private final int back;
    private final int atOnce;
    private final IntFunction<Spell> spells;

    /**
     * @param most   charges when full
     * @param back   what returns each day besides 1d6
     * @param atOnce the most charges one spell can take
     */
    ChargedItem(Properties properties, Need need, int most, int back, int atOnce, IntFunction<Spell> spells, String... lines) {
        super(properties, need, lines);
        this.most = most;
        this.back = back;
        this.atOnce = atOnce;
        this.spells = spells;
    }

    public static int charges(ItemStack stack) {
        int most = ((ChargedItem) stack.getItem()).most;
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(CHARGES) ? Math.min(most, tag.getInt(CHARGES)) : most;
    }

    private void set(ItemStack stack, int charges, Level level) {
        CompoundTag tag = stack.getOrCreateTag();
        if (charges >= most) {
            for (String key : List.of(CHARGES, DAY, TIME)) tag.remove(key);
            return;
        }
        if (!tag.contains(CHARGES)) remember(tag, level);
        tag.putInt(CHARGES, charges);
    }

    private static void remember(CompoundTag tag, Level level) {
        tag.putLong(DAY, level.getDayTime() / DAY_TICKS);
        tag.putLong(TIME, level.getGameTime());
    }

    /** A new day is a sunrise, slept through or not. Where the sun stands still, a day's worth of time counts. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        CompoundTag tag = stack.getTag();
        if (level.isClientSide() || tag == null || !tag.contains(CHARGES)) return;
        if (oneByOne()) {
            long wait = TtrpgConfig.CHARGE_SECONDS.get() * 20L;
            long passed = level.getGameTime() - tag.getLong(TIME);
            if (passed >= 0 && passed < wait) return;
            tag.putLong(DAY, level.getDayTime() / DAY_TICKS);
            tag.putLong(TIME, passed < 0 ? level.getGameTime() : tag.getLong(TIME) + passed / wait * wait);
            if (passed > 0) set(stack, charges(stack) + (int) Math.min(most, passed / wait), level);
            return;
        }
        long days = Math.max(level.getDayTime() / DAY_TICKS - tag.getLong(DAY), (level.getGameTime() - tag.getLong(TIME)) / DAY_TICKS);
        if (days == 0) return;
        remember(tag, level); // also when the clock was set back
        if (days < 0) return;
        set(stack, charges(stack) + returning((int) Math.min(MOST_DAYS, days), level.getRandom()), level);
    }

    private static boolean oneByOne() {
        return TtrpgConfig.CHARGES_RETURN.get() == TtrpgConfig.Charges.COOLDOWNS;
    }

    private int returning(int days, RandomSource rng) {
        int sum = 0;
        for (int i = 0; i < days; i++) sum += 1 + rng.nextInt(6) + back;
        return (int) Math.round(sum * TtrpgConfig.CHARGES_RETURN_PERCENT.get() / 100.0);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        out.add(Component.literal("Charges: " + charges(stack) + " of " + most).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, out, flag);
        if (!oneByOne()) return;
        long wait = TtrpgConfig.CHARGE_SECONDS.get();
        if (level == null || charges(stack) == most) return;
        long left = Math.max(1, Math.min(wait, wait - (level.getGameTime() - stack.getOrCreateTag().getLong(TIME)) / 20));
        out.add(Component.literal("Next charge in " + Cooldowns.clock(left)).withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected String line(String text) {
        return oneByOne() ? DAILY.matcher(text).replaceAll("One charge returns every " + Cooldowns.clock(TtrpgConfig.CHARGE_SECONDS.get()) + " minutes") : text;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return charges(stack) < most;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0f * charges(stack) / most);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x7FA8FF;
    }

    /** The bonds and charges change while it is held, which must not look like a new item each time. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || !after.is(before.getItem());
    }

    @Override
    String whyNotUse(ServerPlayer p, ItemStack stack) {
        return charges(stack) == 0 && !p.getAbilities().instabuild ? oneByOne() ? "No charges left. They return one by one." : "No charges left. Some return each day." : null;
    }

    private int spending(ServerPlayer p, ItemStack stack, int ticks) {
        return Math.max(1, Math.min(1 + ticks / TICKS_PER_CHARGE, Math.min(atOnce, p.getAbilities().instabuild ? atOnce : charges(stack))));
    }

    private static SpellDef find(Spell spell) {
        return SpellRegistry.get(TtrpgMod.MOD_ID + ":" + spell.icon);
    }

    @Override
    void hold(ServerPlayer p, ItemStack stack, int ticks) {
        int now = spending(p, stack, ticks);
        if (ticks > 1 && now == spending(p, stack, ticks - 1)) return;
        SpellDef def = find(spells.apply(now));
        if (def == null) return;
        Hints.tell(p, def.name() + ", level " + spells.apply(now).slot + " (" + now + (now == 1 ? " charge)" : " charges)"));
        if (now > 1) p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, p.getSoundSource(), 0.8f, 0.8f + 0.15f * now);
    }

    @Override
    void release(ServerPlayer p, CharacterSheet sheet, ItemStack stack, int ticks) {
        if (whyNotUse(p, stack) != null) return;
        int spent = spending(p, stack, ticks);
        Spell spell = spells.apply(spent);
        SpellDef def = find(spell);
        if (def == null || !SpellCastingEngine.castFromItem(p, sheet, def, spell.slot)) return;
        if (!p.getAbilities().instabuild) set(stack, charges(stack) - spent, p.level());
        ModNetwork.syncToPlayer(p, sheet);
    }
}
