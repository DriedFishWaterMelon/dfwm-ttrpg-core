package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.Harm;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Glass to throw. It hurts one creature: the one it hits, or the nearest to where it breaks. */
public final class Vial extends Item {
    private static final Random RNG = new Random();
    private static final int THROW_AGAIN_TICKS = 20;
    private static final double SPLASH = 1.5;

    enum Kind {
        FIRE(1, 4, DamageType.FIRE, 8, "1d4 fire damage, and it burns on for 8 seconds"),
        ACID(2, 6, DamageType.ACID, 0, "2d6 acid damage"),
        HOLY(2, 8, DamageType.RADIANT, 0, "2d8 radiant damage to undead and fiends");

        final int count;
        final int sides;
        final DamageType type;
        final int burns;
        final String text;

        Kind(int count, int sides, DamageType type, int burns, String text) {
            this.count = count;
            this.sides = sides;
            this.type = type;
            this.burns = burns;
            this.text = text;
        }
    }

    final Kind kind;

    Vial(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, kind.text, "Use to throw");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        if (p instanceof ServerPlayer sp && AttunedItem.isDowned(sp)) {
            Hints.tell(p, "Not while you are down.");
            sp.inventoryMenu.sendAllDataToRemote(); // the client believes it threw one
            return InteractionResultHolder.fail(held);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.SPLASH_POTION_THROW, p.getSoundSource(), 0.5f, 1.0f);
        p.getCooldowns().addCooldown(this, THROW_AGAIN_TICKS);
        if (!level.isClientSide()) {
            Thrown thrown = new Thrown(level, p);
            thrown.setItem(held);
            thrown.shootFromRotation(p, p.getXRot(), p.getYRot(), -10.0f, 0.9f, 0.5f);
            level.addFreshEntity(thrown);
        }
        if (!p.getAbilities().instabuild) held.shrink(1);
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    private void shatter(ServerPlayer from, LivingEntity on) {
        if (kind == Kind.HOLY && !Harm.isUnholy(on)) {
            Hints.tell(from, "Holy water does nothing to it.");
            return;
        }
        DiceEngine.DiceResult roll = DiceEngine.rollDice(kind.count, kind.sides, 0, RNG);
        Harm.deal(from, on, roll.total(), kind.type);
        if (kind.burns > 0 && !on.fireImmune()) on.setSecondsOnFire(kind.burns);
        CharacterSheet sheet = PlayerSheetCapability.get(from).filter(CharacterSheet::isCreated).orElse(null);
        if (sheet == null) return;
        sheet.dice().open();
        sheet.dice().add(roll);
        ModNetwork.sendDiceFeed(from, sheet, roll.format(getDescription().getString()));
    }

    /** One of them in flight. */
    public static final class Thrown extends ThrowableItemProjectile {
        public Thrown(EntityType<? extends Thrown> type, Level level) {
            super(type, level);
        }

        private Thrown(Level level, LivingEntity from) {
            super(ModItems.THROWN_VIAL.get(), from, level);
        }

        @Override
        protected Item getDefaultItem() {
            return ModItems.ALCHEMISTS_FIRE.get();
        }

        @Override
        protected void onHit(HitResult hit) {
            super.onHit(hit);
            if (level().isClientSide()) return;
            Vec3 at = hit.getLocation();
            level().playSound(null, at.x, at.y, at.z, SoundEvents.SPLASH_POTION_BREAK, getSoundSource(), 0.8f, 1.0f);
            if (getItem().getItem() instanceof Vial vial) {
                Fx.burst(level(), at, SPLASH, Look.of(vial.kind.type));
                LivingEntity on = getOwner() instanceof ServerPlayer from ? victim(from, hit, at) : null;
                if (on != null) vial.shatter((ServerPlayer) getOwner(), on);
            }
            discard();
        }

        private LivingEntity victim(ServerPlayer from, HitResult hit, Vec3 at) {
            if (hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity direct) return Harm.canHarm(from, direct) ? direct : null;
            return level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 2 * SPLASH, 2 * SPLASH, 2 * SPLASH), e -> Harm.canHarm(from, e)).stream()
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
        }
    }
}
