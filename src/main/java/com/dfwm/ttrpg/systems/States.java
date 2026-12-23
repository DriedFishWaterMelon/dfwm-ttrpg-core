package com.dfwm.ttrpg.systems;

import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Shows what is at work on a player where Minecraft shows potion effects. The sheet decides; these only follow it.
 * Taking one away, with a command or another mod, ends what it stands for.
 */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class States {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TtrpgMod.MOD_ID);
    public static final String CONCENTRATION = "concentration";
    public static final String EXHAUSTION = "exhaustion";
    /** A smite that waits for the next weapon hit. */
    public static final String SMITE = "smite_ready";
    /** Buffs of the sheet that get a status effect of the same name. */
    public static final List<String> SHOWN = List.of(
            "rage", "reckless_attack", "wolf_shape", "bear_shape", "hawk_shape", "action_surge", "hide", "steady_aim", "patient_defense", "step_of_the_wind",
            "flurry_of_blows", "superior_defense", "natures_veil", "natures_sanctuary", "sacred_weapon", "holy_nimbus", "innate_sorcery", "bardic_inspiration", "large_form",
            "divine_favor", "mage_armor", "shield", "sanctuary", "longstrider", "jump", "barkskin", "magic_weapon", "mirror_image", "blink", "fire_shield",
            "freedom_of_movement", "death_ward", "aid", "heroes_feast", "mind_blank", "foresight", "warding_bond", "water_walk", "shillelagh", "etherealness", "wind_walk",
            // spells that friends often receive, or that show nothing else
            "bless", "haste", "shield_of_faith", "invisibility", "greater_invisibility", "stoneskin", "heroism", "gaseous_form",
            "fly", "water_breathing", "feather_fall", "darkvision", "see_invisibility", "true_seeing", "regenerate", "protection_from_poison",
            "protection_from_energy", "speak_with_animals", "resistance", "guidance", "enhance_ability", "spider_climb", "pass_without_trace", "antimagic_field",
            // waiting for the next spell or hit
            "careful_spell", "distant_spell", "empowered_spell", "extended_spell", "heightened_spell", "quickened_spell", "subtle_spell",
            "transmuted_spell", "twinned_spell", "overchannel", "stunning_strike", "quivering_palm", "stroke_of_luck", "divine_intervention");
    private static final Map<String, RegistryObject<MobEffect>> BY_ID = new LinkedHashMap<>();
    /** Whether the change being made right now is our own. */
    private static boolean following;

    static {
        for (String id : List.of(CONCENTRATION, EXHAUSTION, SMITE)) BY_ID.put(id, EFFECTS.register(id, () -> new State(id)));
        for (String id : SHOWN) BY_ID.put(id, EFFECTS.register(id, () -> new State(id)));
    }

    private States() {}

    /** Its picture and text come from the client, so a spell's own icon can be shown. */
    public static final class State extends MobEffect {
        public final String id;

        State(String id) {
            super(id.equals(EXHAUSTION) ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL, 0xC8D2E0);
            this.id = id;
        }

        /** Not even milk. */
        @Override
        public List<ItemStack> getCurativeItems() {
            return List.of();
        }

        @Override
        public Component getDisplayName() {
            SpellDef spell = SpellRegistry.get(TtrpgMod.MOD_ID + ":" + id);
            return spell != null ? Component.literal(spell.name()) : Component.translatable("effect.dfwm_ttrpg." + id);
        }

        @Override
        public void initializeClient(Consumer<net.minecraftforge.client.extensions.common.IClientMobEffectExtensions> consumer) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.dfwm.ttrpg.client.StateIcons.init(this, consumer));
        }
    }

    public static MobEffect effect(String id) {
        return BY_ID.get(id).get();
    }

    static void follow(ServerPlayer p, CharacterSheet s) {
        long now = p.level().getGameTime();
        following = true;
        try {
            show(p, CONCENTRATION, s.getConcentratingSpellId().isEmpty() ? 0 : s.getConcentrationExpiryTick() - now, 0);
            show(p, EXHAUSTION, s.getExhaustionLevel() == 0 ? 0 : MobEffectInstance.INFINITE_DURATION, s.getExhaustionLevel() - 1);
            long smite = s.activeBuffs(now).stream().filter(b -> b.startsWith("smite:")).mapToLong(s::buffUntil).max().orElse(now);
            show(p, SMITE, smite - now, 0);
            String own = s.getConcentratingSpellId(); // has its picture on the concentration effect already
            for (String id : SHOWN) show(p, id, s.hasBuff(id, now) && !own.equals(TtrpgMod.MOD_ID + ":" + id) ? s.buffUntil(id) - now : 0, 0);
        } finally {
            following = false;
        }
    }

    /** @param ticks how long it still lasts, 0 for not at all */
    private static void show(ServerPlayer p, String id, long ticks, int level) {
        MobEffect effect = effect(id);
        MobEffectInstance there = p.getEffect(effect);
        if (ticks == 0) {
            if (there != null) p.removeEffect(effect);
            return;
        }
        if (there != null && there.getAmplifier() == level && Math.abs(there.getDuration() - ticks) < 30) return;
        if (there != null) p.removeEffect(effect); // or a shorter one would not replace it
        p.addEffect(new MobEffectInstance(effect, (int) ticks, level, false, false, true));
    }

    /** A totem takes every effect away, but only means the harmful ones of Minecraft. What the sheet says comes back by itself. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTotem(LivingUseTotemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        saved = p.getUUID();
        savedAt = p.server.getTickCount();
    }

    private static UUID saved;
    private static int savedAt;

    @SubscribeEvent
    public static void onRemove(MobEffectEvent.Remove event) {
        if (following || !(event.getEffect() instanceof State state) || !(event.getEntity() instanceof ServerPlayer p) || !p.hasEffect(state)) return;
        if (p.getUUID().equals(saved) && p.server.getTickCount() == savedAt) return;
        // Later, because Minecraft may be in the middle of clearing a whole list
        p.server.tell(new TickTask(p.server.getTickCount(), () -> PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).ifPresent(s -> {
            switch (state.id) {
                case CONCENTRATION -> Concentration.lose(p, s);
                case EXHAUSTION -> s.setExhaustionLevel(0);
                case SMITE -> s.activeBuffs(p.level().getGameTime()).stream().filter(b -> b.startsWith("smite:")).toList().forEach(s::endBuff);
                default -> s.endBuff(state.id);
            }
            Buffs.apply(p, s);
            com.dfwm.ttrpg.network.ModNetwork.syncToPlayer(p, s);
        })));
    }
}
