package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.data.Content;
import com.dfwm.ttrpg.data.PackRules;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.network.ContentS2CPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Reads the addon files of every data pack and mod when a world starts and on /reload, and hands them to the players. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class ContentLoader extends SimplePreparableReloadListener<Map<String, Map<String, String>>> {
    /** What the packs of this server change or add, as text. */
    private static volatile Map<String, Map<String, String>> changes = Map.of();

    @SubscribeEvent
    public static void onAddListeners(AddReloadListenerEvent event) {
        event.addListener(new ContentLoader());
    }

    @Override
    protected Map<String, Map<String, String>> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Map<String, String>> ours = Content.builtInFiles();
        Map<String, Map<String, String>> out = new HashMap<>();
        List<String> kinds = new ArrayList<>(Content.KINDS);
        kinds.addAll(PackRules.KINDS);
        kinds.add(Tuning.KIND);
        for (String kind : kinds) {
            String folder = "ttrpg/" + kind;
            Map<String, String> files = new TreeMap<>();
            for (Map.Entry<ResourceLocation, Resource> e : manager.listResources(folder, p -> p.getPath().endsWith(".json")).entrySet()) {
                String path = e.getKey().getPath();
                String id = e.getKey().getNamespace() + ":" + path.substring(folder.length() + 1, path.length() - 5);
                try (InputStream in = e.getValue().open()) {
                    String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    if (!text.equals(ours.getOrDefault(kind, Map.of()).get(id))) files.put(id, text);
                } catch (IOException x) {
                    TtrpgMod.LOGGER.error("Could not read {}", e.getKey(), x);
                }
            }
            if (!files.isEmpty()) out.put(kind, files);
        }
        return out;
    }

    @Override
    protected void apply(Map<String, Map<String, String>> files, ResourceManager manager, ProfilerFiller profiler) {
        changes = files;
        loadAll(files);
        if (Scripts.canRun()) return;
        manager.listResources("kubejs", p -> p.getPath().endsWith(".js")).keySet().stream().map(ResourceLocation::getNamespace).distinct()
                .forEach(n -> Content.addProblems(List.of("The addon \"" + n + "\" has scripts. They need the mod KubeJS.")));
    }

    /** Takes over files, on the server or as a server sent them. */
    public static void loadAll(Map<String, Map<String, String>> files) {
        Content.loadWith(files);
        Content.addProblems(PackRules.load(files));
        Content.addProblems(Tuning.load(files));
    }

    /** A player joins, or everyone after /reload. Comes before the character of a joining player is sent. */
    @SubscribeEvent
    public static void onSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            ContentS2CPacket.send(event.getPlayer(), changes);
            tellProblems(event.getPlayer());
            return;
        }
        for (ServerPlayer p : event.getPlayerList().getPlayers()) {
            ContentS2CPacket.send(p, changes);
            tellProblems(p);
            PlayerSheetCapability.get(p).ifPresent(sheet -> {
                sheet.loadNbt(sheet.saveNbt()); // look everything up again
                PlayerAttributeSync.applyAll(p, sheet);
                ModNetwork.syncToPlayer(p, sheet);
                tellMissing(p, sheet);
            });
        }
    }

    /** Says why a character can't be played right now. */
    static void tellMissing(ServerPlayer p, CharacterSheet sheet) {
        if (sheet.missingContent().isEmpty()) return;
        p.sendSystemMessage(Component.literal("Your character uses something that isn't installed right now: " + sheet.missingContent()
                + ". It is kept safe and comes back with it. To start over, an operator can use /ttrpg reset."));
    }

    /** Only for operators: they can do something about it. */
    private static void tellProblems(ServerPlayer p) {
        if (Content.problems().isEmpty() || !p.hasPermissions(2)) return;
        int n = Content.problems().size();
        p.sendSystemMessage(Component.literal(n + (n == 1 ? " file of an addon or pack has a mistake" : " files of addons or packs have mistakes") + " and was skipped. See /ttrpg addons.").withStyle(ChatFormatting.RED));
    }
}
