package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.systems.Harm;
import com.dfwm.ttrpg.systems.Saves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.List;

/** A water bucket that never runs dry. Sneaking lets out all of it at once. */
public final class Decanter extends Item {
    private static final int GEYSER_REACH = 9;
    private static final int GEYSER_DC = 13;
    private static final int GEYSER_AGAIN_TICKS = 40;

    Decanter(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, "Use: pours out water and never runs dry", "Sneak and use: a geyser that throws creatures back and puts out fire");
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (c.getPlayer() == null || c.getPlayer().isShiftKeyDown() || !c.getLevel().getBlockState(c.getClickedPos()).is(Blocks.CAULDRON)) return InteractionResult.PASS;
        if (!c.getLevel().isClientSide()) {
            c.getLevel().setBlockAndUpdate(c.getClickedPos(), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL));
            c.getLevel().playSound(null, c.getClickedPos(), SoundEvents.BUCKET_EMPTY, c.getPlayer().getSoundSource(), 1.0f, 1.0f);
        }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        if (p.isShiftKeyDown()) {
            p.getCooldowns().addCooldown(this, GEYSER_AGAIN_TICKS);
            if (p instanceof ServerPlayer sp) geyser(sp);
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, p, ClipContext.Fluid.NONE);
        InteractionResultHolder<ItemStack> decided = ForgeEventFactory.onBucketUse(p, level, held, hit); // other mods protect land this way
        if (decided != null) return decided;
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(held);
        BlockPos beside = hit.getBlockPos().relative(hit.getDirection());
        if (!level.mayInteract(p, hit.getBlockPos()) || !p.mayUseItemAt(beside, hit.getDirection(), held)) return InteractionResultHolder.fail(held);
        BlockState at = level.getBlockState(hit.getBlockPos());
        boolean into = at.getBlock() instanceof LiquidBlockContainer box && box.canPlaceLiquid(level, hit.getBlockPos(), at, Fluids.WATER);
        boolean poured = ((BucketItem) Items.WATER_BUCKET).emptyContents(p, level, into ? hit.getBlockPos() : beside, hit, held);
        return poured ? InteractionResultHolder.sidedSuccess(held, level.isClientSide()) : InteractionResultHolder.fail(held);
    }

    private static void geyser(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 from = p.getEyePosition().subtract(0, 0.3, 0);
        Vec3 look = p.getLookAngle();
        Vec3 to = level.clip(new ClipContext(from, from.add(look.scale(GEYSER_REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, p.getSoundSource(), 0.8f, 1.2f);
        for (double along = 0.6; along < from.distanceTo(to); along += 0.25) {
            Vec3 at = from.add(look.scale(along));
            level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 5, 0.15, 0.15, 0.15, 0.1);
            level.sendParticles(ParticleTypes.FALLING_WATER, at.x, at.y, at.z, 1, 0.1, 0.1, 0.1, 0);
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1), e -> e != p && e.getBoundingBox().inflate(0.5).clip(from, to).isPresent())) {
            e.clearFire();
            if (!Harm.canHarm(p, e) || Saves.resists(e, Ability.STR, GEYSER_DC, false)) continue;
            Harm.deal(p, e, 1 + p.getRandom().nextInt(4), DamageType.BLUDGEONING);
            e.push(look.x * 1.3, 0.35, look.z * 1.3);
            e.hurtMarked = true;
        }
    }
}
