package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Random;

/** Heals by dice of four sides, and gets a downed player up. */
public final class HealingPotion extends Draught {
    private static final Random RNG = new Random();

    private final int dice;
    private final int flat;

    HealingPotion(Properties properties, int dice, int flat) {
        super(properties);
        this.dice = dice;
        this.flat = flat;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, "Heals " + dice + "d4 + " + flat, "Hold use to drink, or use it on a friend, even a downed one");
    }

    @Override
    String whyNot(Player p) {
        return p.getHealth() >= p.getMaxHealth() ? "You are already at full health." : null;
    }

    @Override
    void work(ServerPlayer p) {
        CharacterSheet sheet = PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).orElse(null);
        DiceEngine.DiceResult roll = DiceEngine.rollDice(dice, 4, flat, RNG);
        p.heal((float) (roll.total() * TtrpgConfig.HEALING.get()));
        Fx.on(p, Look.HEAL);
        Fx.sound(p, "cast_heal");
        if (sheet == null) return;
        sheet.dice().open();
        sheet.dice().add(roll);
        ModNetwork.sendDiceFeed(p, sheet, roll.format(getDescription().getString()));
    }
}
