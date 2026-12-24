package com.dfwm.ttrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** What items say about themselves. */
final class Hints {
    /** An item that needs no code of its own, only words. */
    static final class Plain extends Item {
        private final String[] lines;

        Plain(Properties properties, String... lines) {
            super(properties);
            this.lines = lines;
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
            add(out, lines);
        }
    }

    private Hints() {}

    /** The last line is how to use it. */
    static void add(List<Component> out, String... lines) {
        for (int i = 0; i < lines.length; i++) out.add(Component.literal(lines[i]).withStyle(i == lines.length - 1 ? ChatFormatting.BLUE : ChatFormatting.GRAY));
    }

    /** Above the hotbar, once: only the server says it. */
    static void tell(Player p, String what) {
        if (!p.level().isClientSide()) p.displayClientMessage(Component.literal(what), true);
    }
}
