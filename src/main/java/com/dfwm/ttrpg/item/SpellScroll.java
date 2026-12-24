package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.Scrolls;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** One spell, written down. The spell's ID is in its tag, so scrolls work for spells of addons too. */
public final class SpellScroll extends Item {
    private static final String SPELL = "Spell";
    private static final int READING_TICKS = 24;

    SpellScroll(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String spellId) {
        ItemStack stack = new ItemStack(ModItems.SPELL_SCROLL.get());
        stack.getOrCreateTag().putString(SPELL, spellId);
        return stack;
    }

    public static String spellId(ItemStack stack) {
        return stack.getTag() == null ? "" : stack.getTag().getString(SPELL);
    }

    @Override
    public Component getName(ItemStack stack) {
        SpellDef spell = SpellRegistry.get(spellId(stack));
        return spell == null ? super.getName(stack) : Component.translatable("item.dfwm_ttrpg.spell_scroll.of", spell.name());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        SpellDef spell = SpellRegistry.get(spellId(stack));
        if (spell == null) return;
        out.add(Component.literal(spell.isCantrip() ? "Cantrip" : "Level " + spell.level() + " spell").withStyle(ChatFormatting.GRAY));
        String text = Turns.words(spell.description());
        for (int from = 0; from < text.length(); ) {
            int to = text.length() - from <= 44 ? text.length() : text.lastIndexOf(' ', from + 44);
            if (to <= from) to = text.length();
            out.add(Component.literal(text.substring(from, to).trim()).withStyle(ChatFormatting.DARK_GRAY));
            from = to + 1;
        }
        out.add(Component.literal("Hold use: cast it once, without a slot").withStyle(ChatFormatting.BLUE));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return READING_TICKS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.0f);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    /** Where no table is needed, sneaking learns the spell. A Teleport scroll that can't be learned marks the place instead. */
    private static boolean learnsByHand(Player p, CharacterSheet sheet, ItemStack stack) {
        if (TtrpgConfig.SCROLLS_NEED_TABLE.get() || !p.isShiftKeyDown() || !sheet.build().usesSpellbook()) return false;
        SpellDef spell = SpellRegistry.get(spellId(stack));
        return spell != null && (!spell.shortId().equals("teleport") || Scrolls.whyNotCopy(p, sheet, spell) == null);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return stack;
        CharacterSheet sheet = PlayerSheetCapability.get(p).filter(s -> s.isCreated() && !s.isDowned()).orElse(null);
        if (sheet == null) {
            p.displayClientMessage(Component.literal("Create a character to read magic."), true);
            return stack;
        }
        boolean gone = learnsByHand(p, sheet, stack) ? Scrolls.copy(p, sheet, stack) : Scrolls.read(p, sheet, stack);
        if (gone && !p.getAbilities().instabuild) stack.shrink(1);
        com.dfwm.ttrpg.network.ModNetwork.syncToPlayer(p, sheet);
        return stack;
    }
}
