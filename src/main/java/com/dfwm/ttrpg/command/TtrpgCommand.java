package com.dfwm.ttrpg.command;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Content;
import com.dfwm.ttrpg.data.OriginFeat;
import com.dfwm.ttrpg.network.ChangeRulesC2SPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.dfwm.ttrpg.systems.Invites;
import com.dfwm.ttrpg.systems.PlayerAttributeSync;
import com.dfwm.ttrpg.systems.RestEngine;
import com.dfwm.ttrpg.systems.StartOver;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class TtrpgCommand {
    private static final Random RNG = new Random();

    private TtrpgCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ttrpg")
                .then(Commands.literal("info").executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                    PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                        if (!sheet.isCreated()) {
                            ctx.getSource().sendSuccess(() -> Component.literal("No character created yet. Use the d20 button in your inventory."), false);
                            return;
                        }
                        int ac = ArmorClass.of(sp, sheet, sp.level().getGameTime()).total();
                        ctx.getSource().sendSuccess(() -> Component.literal(
                                sheet.getSpecies().name() + " " + sheet.getCharacterClass().getDisplayName()
                                        + " L" + sheet.getLevel() + " | HP " + (int) sp.getHealth() + "/" + sheet.getMaxHp()
                                        + " | AC " + ac + " | PB +" + sheet.getProficiencyBonus()
                        ), false);
                    });
                    return 1;
                }))
                .then(Commands.literal("roll")
                        .then(Commands.argument("skill_or_ability", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            String target = StringArgumentType.getString(ctx, "skill_or_ability");
                            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                                if (isMissing(ctx.getSource(), sheet)) return;
                                try {
                                    Skill skill = Skill.fromId(target);
                                    DiceEngine.D20Result res = PlayerRolls.skill(sp, sheet, skill, sp.level().getGameTime(), RNG);
                                    String msg = res.format(skill.getDisplayName() + " Check", null);
                                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                                } catch (IllegalArgumentException e) {
                                    try {
                                        Ability ab = Ability.fromId(target);
                                        DiceEngine.D20Result res = PlayerRolls.check(sheet, sheet.getAbilityMod(ab), sp.level().getGameTime(), RNG);
                                        String msg = res.format(ab.getShortName() + " Check", null);
                                        ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                                    } catch (IllegalArgumentException ex) {
                                        ctx.getSource().sendFailure(Component.literal("Unknown skill or ability: " + target));
                                    }
                                }
                            });
                            return 1;
                        })))
                .then(Commands.literal("rest")
                        .then(Commands.literal("short").executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                                if (isMissing(ctx.getSource(), sheet)) return;
                                RestEngine.begin(sp, sheet);
                                ModNetwork.syncToPlayer(sp, sheet);
                            });
                            return 1;
                        }))
                        .then(Commands.literal("long").requires(src -> src.hasPermission(2)).executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            PlayerSheetCapability.get(sp).filter(s -> !isMissing(ctx.getSource(), s)).ifPresent(sheet -> RestEngine.finishLongRest(sp, sheet, all -> true));
                            return 1;
                        })))
                .then(Commands.literal("level").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                    PlayerSheetCapability.get(sp).filter(s -> !isMissing(ctx.getSource(), s)).ifPresent(sheet -> {
                        if (sheet.getLevel() >= TtrpgConfig.MAX_LEVEL.get()) {
                            ctx.getSource().sendFailure(Component.literal("This is the highest level already."));
                            return;
                        }
                        sheet.levelUp();
                        PlayerAttributeSync.applyAll(sp, sheet);
                        ModNetwork.syncToPlayer(sp, sheet);
                        ctx.getSource().sendSuccess(() -> Component.literal("You are now level " + sheet.getLevel() + "."), false);
                    });
                    return 1;
                }))
                .then(Commands.literal("reset").requires(src -> src.hasPermission(2))
                        .executes(ctx -> reset(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> reset(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("accept").executes(ctx -> {
                    if (Invites.accept(ctx.getSource().getPlayerOrException())) return 1;
                    ctx.getSource().sendFailure(Component.literal("Nobody is asking you anything right now."));
                    return 0;
                }))
                .then(Commands.literal("gamemode").requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal("Game mode: " + TtrpgConfig.title(TtrpgConfig.current()) + "."), false);
                            return 1;
                        })
                        .then(Commands.literal("balanced").requires(ChangeRulesC2SPacket::isAllowed).executes(ctx -> play(ctx.getSource(), TtrpgConfig.GameMode.BALANCED)))
                        .then(Commands.literal("adapted").requires(ChangeRulesC2SPacket::isAllowed).executes(ctx -> play(ctx.getSource(), TtrpgConfig.GameMode.ADAPTED)))
                        .then(Commands.literal("original").requires(ChangeRulesC2SPacket::isAllowed).executes(ctx -> play(ctx.getSource(), TtrpgConfig.GameMode.ORIGINAL))))
                .then(Commands.literal("inspect").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    Inspect.look(ctx.getSource().getPlayerOrException()).forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
                    return 1;
                }))
                .then(Commands.literal("addons").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    int classes = CharacterClass.values().size();
                    int subclasses = CharacterClass.values().stream().mapToInt(c -> Content.subclasses(c).size()).sum();
                    String loaded = classes + " classes, " + subclasses + " subclasses, " + Content.species().size() + " species, " + Content.backgrounds().size() + " backgrounds, " + OriginFeat.values().size() + " feats and " + SpellRegistry.all().size() + " spells.";
                    ctx.getSource().sendSuccess(() -> Component.literal(loaded + (Content.problems().isEmpty() ? " No mistakes in any file." : "")), false);
                    for (String problem : Content.problems()) ctx.getSource().sendFailure(Component.literal(problem));
                    return 1;
                }))
        );
    }

    /** Says so when there is no character. */
    private static boolean isMissing(CommandSourceStack from, CharacterSheet sheet) {
        if (!sheet.isCreated()) from.sendFailure(Component.literal("No character created yet. Use the d20 button in your inventory."));
        return !sheet.isCreated();
    }

    private static int play(CommandSourceStack from, TtrpgConfig.GameMode mode) {
        int changed = TtrpgConfig.use(mode);
        ChangeRulesC2SPacket.spread(from.getServer());
        from.sendSuccess(() -> Component.literal("The game mode is now: " + TtrpgConfig.title(mode) + ". " + changed + (changed == 1 ? " setting was" : " settings were") + " changed."), true);
        return 1;
    }

    private static int reset(CommandSourceStack from, ServerPlayer sp) {
        PlayerSheetCapability.get(sp).ifPresent(sheet -> {
            StartOver.run(sp, sheet, false);
            if (from.getEntity() != sp) from.sendSuccess(() -> Component.literal("Reset the character of " + sp.getGameProfile().getName() + "."), true);
        });
        return 1;
    }
}
