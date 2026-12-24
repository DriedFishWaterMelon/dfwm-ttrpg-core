package com.dfwm.ttrpg.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * As much room as a large chest. The item only names its space, and the world keeps what is in there: a full bag weighs
 * nothing in the network, and a copied one opens the same space instead of doubling it.
 */
public final class BagOfHolding extends Item {
    private static final String ID = "Space";
    private static final int ROWS = 6;
    private static final int SLOTS = ROWS * 9;

    BagOfHolding(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, "Room for " + SLOTS + " stacks", "Use to open");
    }

    /** Or a bag could end up inside itself. */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    private static UUID space(ItemStack stack) {
        CompoundTag tag = stack.getItem() instanceof BagOfHolding ? stack.getTag() : null;
        return tag != null && tag.hasUUID(ID) ? tag.getUUID(ID) : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            if (space(held) == null) held.getOrCreateTag().putUUID(ID, UUID.randomUUID());
            UUID space = space(held);
            Container inside = p.server.overworld().getDataStorage().computeIfAbsent(Spaces::load, Spaces::new, "dfwm_ttrpg_bags").open(space);
            level.playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, p.getSoundSource(), 0.8f, 0.8f);
            p.openMenu(new SimpleMenuProvider((id, inventory, who) -> new Menu(id, inventory, inside, space), held.getHoverName()));
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    /** The insides of all bags of this world. */
    private static final class Spaces extends SavedData {
        private final Map<UUID, SimpleContainer> all = new HashMap<>();

        SimpleContainer open(UUID id) {
            return all.computeIfAbsent(id, k -> new SimpleContainer(SLOTS) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    setDirty();
                }
            });
        }

        static Spaces load(CompoundTag tag) {
            Spaces out = new Spaces();
            for (String id : tag.getAllKeys()) {
                SimpleContainer inside = out.open(UUID.fromString(id));
                for (Tag t : tag.getList(id, Tag.TAG_COMPOUND)) {
                    CompoundTag one = (CompoundTag) t;
                    if (one.getInt("Slot") >= 0 && one.getInt("Slot") < SLOTS) inside.setItem(one.getInt("Slot"), ItemStack.of(one));
                }
            }
            out.setDirty(false);
            return out;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            all.forEach((id, inside) -> {
                ListTag list = new ListTag();
                for (int i = 0; i < SLOTS; i++) {
                    if (inside.getItem(i).isEmpty()) continue;
                    CompoundTag one = inside.getItem(i).save(new CompoundTag());
                    one.putInt("Slot", i);
                    list.add(one);
                }
                if (!list.isEmpty()) tag.put(id.toString(), list);
            });
            return tag;
        }
    }

    /** Looks like a large chest to the client. */
    private static final class Menu extends AbstractContainerMenu {
        private final UUID space;

        Menu(int id, Inventory own, Container inside, UUID space) {
            super(MenuType.GENERIC_9x6, id);
            this.space = space;
            for (int i = 0; i < SLOTS; i++) {
                addSlot(new Slot(inside, i, 8 + i % 9 * 18, 18 + i / 9 * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return !(stack.getItem() instanceof BagOfHolding);
                    }
                });
            }
            for (int i = 0; i < 27; i++) addSlot(new Slot(own, 9 + i, 8 + i % 9 * 18, 139 + i / 9 * 18));
            for (int i = 0; i < 9; i++) addSlot(new Slot(own, i, 8 + i * 18, 197));
        }

        @Override
        public ItemStack quickMoveStack(Player p, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack before = stack.copy();
            if (index < SLOTS ? !moveItemStackTo(stack, SLOTS, slots.size(), true) : !moveItemStackTo(stack, 0, SLOTS, false)) return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            return before;
        }

        /** Only while the bag is still there. */
        @Override
        public boolean stillValid(Player p) {
            if (space.equals(space(getCarried()))) return true;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (space.equals(space(p.getInventory().getItem(i)))) return true;
            return false;
        }
    }
}
