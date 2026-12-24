package com.dfwm.ttrpg;

import com.dfwm.ttrpg.block.ModBlocks;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Content;
import com.dfwm.ttrpg.fx.ModSounds;
import com.dfwm.ttrpg.item.ModItems;
import com.dfwm.ttrpg.item.ScrollLoot;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.systems.Conditions;
import com.dfwm.ttrpg.systems.States;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(TtrpgMod.MOD_ID)
public class TtrpgMod {
    public static final String MOD_ID = "dfwm_ttrpg";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TtrpgMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(this::onCommonSetup);
        modEventBus.addListener(TtrpgConfig::onFileRead);
        modEventBus.addListener(Mine::onFileRead);
        ModSounds.SOUND_EVENTS.register(modEventBus);
        Conditions.EFFECTS.register(modEventBus);
        States.EFFECTS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModItems.TABS.register(modEventBus);
        ModItems.ENTITIES.register(modEventBus);
        ScrollLoot.SERIALIZERS.register(modEventBus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, TtrpgConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Mine.SPEC);
        MinecraftForge.EVENT_BUS.register(this);
        LOGGER.info("5E engine initialized.");
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModNetwork.register();
            Content.reset(); // now that every mod has registered its own effects
        });
    }
}
