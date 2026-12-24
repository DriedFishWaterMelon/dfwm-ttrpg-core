package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.Buffs;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Ends poison at once. Characters are also safe from it for a while. */
public final class Antitoxin extends Draught {
    private static final int TICKS = 5 * 60 * 20;
    /** The same protection as the spell gives. */
    private static final String BUFF = "protection_from_poison";

    Antitoxin(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, "Ends poison and protects from it for 5 minutes", "Hold use to drink, or use it on a friend");
    }

    @Override
    String whyNot(Player p) {
        return null;
    }

    @Override
    void work(ServerPlayer p) {
        p.removeEffect(MobEffects.POISON);
        Fx.on(p, Look.NATURE);
        CharacterSheet sheet = PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).orElse(null);
        if (sheet == null) return;
        long until = p.level().getGameTime() + TICKS;
        if (sheet.buffUntil(BUFF) < until) sheet.setBuff(BUFF, until); // the spell lasts longer
        Buffs.apply(p, sheet);
        ModNetwork.syncToPlayer(p, sheet);
    }
}
