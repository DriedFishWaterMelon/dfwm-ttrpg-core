package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Magic that works only for whoever has attuned to it, by holding use. The character sheet keeps the list, so an item
 * that was lost or given away needs no goodbye: it makes room when the list is full.
 */
public class AttunedItem extends Item {
    private static final String ID = "Attunement";
    private static final int ATTUNING_TICKS = 40;
    /** So that a key held a moment too long does not use the item right away. */
    private static final int PAUSE_TICKS = 30;

    /** @param who as in "Needs attunement by a spellcaster", or empty for anyone */
    record Need(String who, Predicate<CharacterSheet> may) {}

    static final Need ANYONE = new Need("", s -> true);

    private final Need need;
    private final String[] lines;

    /** @param need null when it works for everyone */
    AttunedItem(Properties properties, Need need, String... lines) {
        super(properties);
        this.need = need;
        this.lines = lines;
    }

    /** How one of its lines reads with the rules of this world. */
    protected String line(String text) {
        return text;
    }

    private static UUID id(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.hasUUID(ID) ? tag.getUUID(ID) : null;
    }

    final boolean works(CharacterSheet sheet, ItemStack stack) {
        if (need == null) return true;
        return need.may.test(sheet) && (TtrpgConfig.ATTUNEMENT_LIMIT.get() == 0 || sheet.isAttuned(id(stack)));
    }

    /** +1 to Armor Class and saving throws while a player carries a Cloak of Protection that works for them. More of them add nothing. */
    public static int protection(Player p, CharacterSheet sheet) {
        Inventory all = p.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) {
            ItemStack stack = all.getItem(i);
            if (stack.is(ModItems.CLOAK_OF_PROTECTION.get()) && ((AttunedItem) stack.getItem()).works(sheet, stack)) return 1;
        }
        return 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, Arrays.stream(lines).map(this::line).toArray(String[]::new));
        if (need == null) return;
        CharacterSheet sheet = DistExecutor.unsafeCallWhenOn(Dist.CLIENT, () -> com.dfwm.ttrpg.client.ClientSheetState::getSheet);
        boolean all = TtrpgConfig.ATTUNEMENT_LIMIT.get() == 0;
        String by = need.who.isEmpty() ? "" : " by " + need.who;
        if (!all && sheet != null && sheet.isCreated() && works(sheet, stack)) out.add(Component.literal("You are attuned to it").withStyle(ChatFormatting.GREEN));
        else if (!all) out.add(Component.literal("Hold use to attune: needs attunement" + by).withStyle(ChatFormatting.LIGHT_PURPLE));
        else if (!by.isEmpty()) out.add(Component.literal("Works only when carried" + by).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    /** Why an item that works can't be used now, or null. */
    String whyNotUse(ServerPlayer p, ItemStack stack) {
        return "You are attuned to it. It works while you carry it.";
    }

    /** Every tick while use is held, once the item works. */
    void hold(ServerPlayer p, ItemStack stack, int ticks) {}

    void release(ServerPlayer p, CharacterSheet sheet, ItemStack stack, int ticks) {}

    @Override
    public final InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            CharacterSheet sheet = sheet(p);
            String whyNot = sheet == null ? isDowned(p) ? "Not while you are down." : "Create a character to use this magic."
                    : works(sheet, held) ? whyNotUse(p, held)
                    : !need.may.test(sheet) ? "Only " + need.who + " can use it." : null;
            if (whyNot != null) {
                Hints.tell(p, whyNot);
                return InteractionResultHolder.fail(held);
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(held);
    }

    @Override
    public final void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        CharacterSheet sheet = user instanceof ServerPlayer p ? sheet(p) : null;
        if (sheet == null) return;
        ServerPlayer p = (ServerPlayer) user;
        int ticks = getUseDuration(stack) - left;
        if (works(sheet, stack)) {
            hold(p, stack, ticks);
        } else if (ticks < ATTUNING_TICKS) {
            if (ticks == 1) Hints.tell(p, "Attuning...");
        } else {
            p.stopUsingItem();
            p.getCooldowns().addCooldown(this, PAUSE_TICKS);
            attune(p, sheet, stack);
        }
    }

    @Override
    public final void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        CharacterSheet sheet = user instanceof ServerPlayer p ? sheet(p) : null;
        if (sheet != null && works(sheet, stack)) release((ServerPlayer) user, sheet, stack, getUseDuration(stack) - left);
    }

    private static CharacterSheet sheet(ServerPlayer p) {
        return PlayerSheetCapability.get(p).filter(s -> s.isCreated() && !s.isDowned()).orElse(null);
    }

    static boolean isDowned(ServerPlayer p) {
        return PlayerSheetCapability.get(p).filter(CharacterSheet::isDowned).isPresent();
    }

    private void attune(ServerPlayer p, CharacterSheet sheet, ItemStack stack) {
        UUID id = UUID.randomUUID(); // a new one each time, so whoever had it before is no longer attuned
        stack.getOrCreateTag().putUUID(ID, id);
        int limit = TtrpgConfig.ATTUNEMENT_LIMIT.get();
        List<String> gone = sheet.attune(id, getDescription().getString(), limit);
        Hints.tell(p, "You are attuned to the " + getDescription().getString() + " (" + sheet.attunements() + " of " + limit + ").");
        if (!gone.isEmpty()) p.sendSystemMessage(Component.literal("Your bond to an older item ended: " + String.join(", ", gone) + ". Hold use with it to attune again."));
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "cast_force");
        ModNetwork.syncToPlayer(p, sheet);
    }
}
