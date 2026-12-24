package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.Downed;
import com.dfwm.ttrpg.systems.Harm;
import com.dfwm.ttrpg.systems.Invites;
import com.dfwm.ttrpg.systems.Pulses;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Spells that change the world or the caster's place in it, instead of hurting or healing. */
public final class UtilitySpells {
    private static final String HOME = "dfwm_ttrpg_teleport_home";
    /** When each player last died, so that they can be called back. */
    private static final Map<UUID, Long> DIED = new HashMap<>();

    private UtilitySpells() {}

    /** Why this spell would do nothing right now, or null. */
    static String whyNot(ServerPlayer p, SpellDef s) {
        return switch (s.shortId()) {
            case "elementalism", "prestidigitation" -> flame(p, s.range()) != null ? null : "Look at a campfire, candle or fire.";
            case "continual_flame" -> torchSpot(p, s.range()) != null ? null : "No room for a torch there.";
            case "passwall" -> behindWall(p, s.range()) != null ? null : "No open space behind that wall.";
            case "locate_object" -> nearestBlock(p, (int) s.range()) != null ? null : "Nothing like that nearby.";
            case "raise_dead", "resurrection" -> fallen(p, s) != null ? null : waiting(p) != null ? waiting(p) + " has to press Respawn first." : "Nobody to bring back.";
            case "find_the_path" -> p.serverLevel().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 60, false) != null ? null : "No village anywhere near.";
            case "teleport" -> p.isCrouching() || home(p) != null ? null : "Cast it while sneaking first, to remember a place.";
            default -> null;
        };
    }

    /** Returns what to tell the caster, or null when the spell isn't one of these. */
    static String cast(Cast c) {
        ServerPlayer p = c.caster();
        ServerLevel level = p.serverLevel();
        SpellDef s = c.spell();
        switch (s.shortId()) {
            case "elementalism", "prestidigitation" -> toggle(p, flame(p, c.range()));
            case "thaumaturgy" -> {
                List<BlockPos> doors = BlockPos.betweenClosedStream(p.blockPosition().offset(-9, -3, -9), p.blockPosition().offset(9, 3, 9)).map(BlockPos::immutable)
                        .filter(b -> level.getBlockState(b).is(BlockTags.WOODEN_DOORS) && level.getBlockState(b).getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && p.mayInteract(level, b)).toList();
                for (BlockPos b : doors) {
                    BlockState door = level.getBlockState(b);
                    ((DoorBlock) door.getBlock()).setOpen(p, level, door, b, !door.getValue(DoorBlock.OPEN));
                }
                Fx.ring(level, p.position(), 5, c.look());
                return doors.size() + (doors.size() == 1 ? " door moved" : " doors moved");
            }
            case "alarm" -> {
                Vec3 at = p.position();
                boolean[] rang = {false};
                Pulses.start(p, at, -1, c.duration(), () -> {
                    boolean near = !level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(s.radius()), e -> Harm.isFoe(p, e)).isEmpty();
                    if (near && !rang[0]) {
                        level.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1, 1);
                        p.displayClientMessage(Component.literal("Your alarm rings: a monster is near."), true);
                    }
                    rang[0] = near;
                    return true;
                });
                return "set here";
            }
            case "unseen_servant" -> Pulses.start(p, null, -1, c.duration(), () -> {
                for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(s.radius()), i -> !i.hasPickUpDelay() && i.getOwner() != p)) item.teleportTo(p.getX(), p.getY() + 0.3, p.getZ());
                return true;
            }).follows(left -> -1);
            case "continual_flame" -> place(p, torchSpot(p, c.range()), Blocks.TORCH.defaultBlockState());
            case "locate_object" -> {
                return describe(p, nearestBlock(p, (int) c.range()));
            }
            case "find_the_path" -> {
                BlockPos village = level.findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 60, false);
                return village == null ? "no village anywhere near" : describe(p, new BlockPos(village.getX(), p.getBlockY(), village.getZ()));
            }
            case "secret_chest" -> p.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory, who.getEnderChestInventory()), Component.translatable("container.enderchest")));
            case "passwall" -> move(p, level, behindWall(p, c.range()));
            case "raise_dead", "resurrection" -> {
                return raise(c, fallen(p, s));
            }
            case "teleport" -> {
                return teleport(c);
            }
            default -> {
                return null;
            }
        }
        return "";
    }

    // --- Fire and blocks ---

    private static BlockPos flame(ServerPlayer p, double range) {
        BlockPos pos = SpellEffects.block(p, range).getBlockPos();
        BlockState state = p.level().getBlockState(pos);
        boolean dry = !state.hasProperty(BlockStateProperties.WATERLOGGED) || !state.getValue(BlockStateProperties.WATERLOGGED);
        boolean lights = state.is(BlockTags.CAMPFIRES) || state.is(BlockTags.CANDLES) || state.is(BlockTags.CANDLE_CAKES);
        return p.mayInteract(p.level(), pos) && (state.is(BlockTags.FIRE) || lights && dry) ? pos : null;
    }

    private static void toggle(ServerPlayer p, BlockPos pos) {
        BlockState state = p.level().getBlockState(pos);
        if (state.is(BlockTags.FIRE)) p.level().removeBlock(pos, false);
        else p.level().setBlockAndUpdate(pos, state.cycle(BlockStateProperties.LIT));
    }

    private static BlockPos torchSpot(ServerPlayer p, double range) {
        BlockHitResult hit = SpellEffects.block(p, range);
        BlockPos pos = hit.getBlockPos().above();
        boolean fits = hit.getType() == HitResult.Type.BLOCK && p.level().getBlockState(pos).isAir() && Blocks.TORCH.defaultBlockState().canSurvive(p.level(), pos);
        return fits && p.mayInteract(p.level(), pos) ? pos : null;
    }

    /** Places a block the way a player would, so that protected land stays protected. */
    /** @param block a name, also from other mods */
    public static boolean put(ServerPlayer p, BlockPos pos, ResourceLocation block) {
        return ForgeRegistries.BLOCKS.containsKey(block) && p.mayInteract(p.level(), pos) && place(p, pos, ForgeRegistries.BLOCKS.getValue(block).defaultBlockState());
    }

    static boolean place(ServerPlayer p, BlockPos pos, BlockState state) {
        if (!p.mayBuild()) return false; // adventure mode
        BlockSnapshot before = BlockSnapshot.create(p.level().dimension(), p.level(), pos);
        p.level().setBlockAndUpdate(pos, state);
        if (!ForgeEventFactory.onBlockPlace(p, before, Direction.UP)) return true;
        before.restore(true, false);
        return false;
    }

    // --- Finding ---

    private static BlockPos nearestBlock(ServerPlayer p, int range) {
        Block wanted = p.getMainHandItem().getItem() instanceof BlockItem held ? held.getBlock() : Blocks.CHEST;
        BlockPos from = p.blockPosition();
        return BlockPos.findClosestMatch(from, range, range, b -> p.level().isLoaded(b) && p.level().getBlockState(b).is(wanted)).map(BlockPos::immutable).orElse(null);
    }

    private static String describe(ServerPlayer p, BlockPos to) {
        Vec3 way = Vec3.atCenterOf(to).subtract(p.position());
        String side = Direction.getNearest(way.x, 0, way.z).getName();
        int height = to.getY() - p.getBlockY();
        String depth = Math.abs(height) < 3 ? "" : ", " + Math.abs(height) + (height > 0 ? " up" : " down");
        return Math.round(way.horizontalDistance()) + " blocks " + side + depth;
    }

    // --- Moving ---

    /** The first open space on the far side of the wall looked at. */
    private static Vec3 behindWall(ServerPlayer p, double range) {
        BlockHitResult hit = SpellEffects.block(p, 5);
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        Vec3 way = Vec3.atLowerCornerOf(p.getDirection().getNormal());
        for (int d = 1; d <= range; d++) {
            Vec3 at = Vec3.atBottomCenterOf(hit.getBlockPos()).add(way.scale(d));
            for (int down = 0; down <= 1; down++) {
                Vec3 feet = at.subtract(0, down, 0);
                if (p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(feet))) return feet;
            }
        }
        return null;
    }

    private static void move(ServerPlayer p, ServerLevel to, Vec3 at) {
        Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1.2, Look.ARCANE);
        p.teleportTo(to, at.x, at.y, at.z, p.getYRot(), p.getXRot());
        p.fallDistance = 0;
        Fx.burst(to, at.add(0, 1, 0), 1.2, Look.ARCANE);
        Fx.sound(p, "teleport");
    }

    private static CompoundTag home(ServerPlayer p) {
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(HOME);
        return tag.isEmpty() ? null : tag;
    }

    static boolean hasHome(ServerPlayer p) {
        return home(p) != null;
    }

    /** Keeps the place where the player stands for Teleport. */
    static void rememberPlace(ServerPlayer p) {
        CompoundTag tag = new CompoundTag();
        tag.putString("World", p.level().dimension().location().toString());
        tag.putDouble("X", p.getX());
        tag.putDouble("Y", p.getY());
        tag.putDouble("Z", p.getZ());
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.put(HOME, tag);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    private static String teleport(Cast c) {
        ServerPlayer p = c.caster();
        if (p.isCrouching()) {
            rememberPlace(p);
            return "you will remember this place";
        }
        CompoundTag tag = home(p);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("World"));
        ServerLevel to = id == null ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (to == null) return "that world is gone";
        Vec3 at = new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
        List<Player> group = SpellEffects.allies(c);
        int asked = 0;
        for (Player member : group) {
            if (!(member instanceof ServerPlayer friend)) continue;
            // Who lies on the ground can't answer, and is glad to be carried out
            if (friend == p || SpellEffects.isDowned(friend)) move(friend, to, at);
            else if (!Invites.ask(friend, p.getGameProfile().getName() + " teleports away and offers to take you along.", "Go with them", who -> move(who, to, at))) asked++;
        }
        return asked == 0 ? "" : asked == 1 ? "a friend is asked to come along" : asked + " friends are asked to come along";
    }

    // --- The dead ---

    static void rememberDeath(ServerPlayer p) {
        DIED.put(p.getUUID(), p.server.overworld().getGameTime());
    }

    /** The next world has its own time and its own dead. */
    static void forgetDeaths() {
        DIED.clear();
    }

    private static ServerPlayer fallen(ServerPlayer p, SpellDef s) {
        LivingEntity aimed = SpellCastingEngine.findTarget(p, s.range(), SpellEffects::isDowned);
        if (aimed instanceof ServerPlayer down) return down;
        long now = p.server.overworld().getGameTime();
        int within = s.shortId().equals("resurrection") ? 72000 : 12000;
        return p.server.getPlayerList().getPlayers().stream().filter(o -> o != p && o.isAlive() && DIED.containsKey(o.getUUID()) && now - DIED.get(o.getUUID()) < within)
                .max(Comparator.comparingLong(o -> DIED.get(o.getUUID()))).orElse(null);
    }

    /** Someone who died and still looks at the death screen, or null. */
    private static String waiting(ServerPlayer p) {
        return p.server.getPlayerList().getPlayers().stream().filter(o -> !o.isAlive() && DIED.containsKey(o.getUUID())).map(o -> o.getGameProfile().getName()).findFirst().orElse(null);
    }

    private static String raise(Cast c, ServerPlayer dead) {
        boolean full = c.spell().shortId().equals("resurrection");
        if (!SpellEffects.isDowned(dead)) {
            ServerLevel to = c.caster().serverLevel();
            Vec3 at = c.caster().position();
            boolean back = Invites.ask(dead, c.caster().getGameProfile().getName() + " calls you back to where they are.", "Return", who -> {
                DIED.remove(who.getUUID());
                if (who.isSpectator() && who.server.isHardcore()) who.setGameMode(GameType.SURVIVAL);
                move(who, to, at);
                if (full) who.setHealth(who.getMaxHealth());
                Fx.column(to, at, 1, Look.HOLY);
            });
            return dead.getGameProfile().getName() + (back ? " is back" : " is asked to return");
        }
        DIED.remove(dead.getUUID());
        PlayerSheetCapability.get(dead).filter(CharacterSheet::isDowned).ifPresent(sheet -> Downed.getUp(dead, sheet, 1, "Life returns to you."));
        if (full) dead.setHealth(dead.getMaxHealth());
        Fx.column(dead.level(), dead.position(), 1, Look.HOLY);
        return dead.getGameProfile().getName() + " is back";
    }
}
