package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntUnaryOperator;

/** Magic that keeps acting: burning ground, circling spirits, floating weapons. Not saved. */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Pulses {
    public static final int EVERY = 40;
    private static final List<Pulse> RUNNING = new ArrayList<>();

    private Pulses() {}

    public static final class Pulse {
        private final ServerPlayer owner;
        private Level level;
        private Vec3 at;
        private int fxId;
        private IntUnaryOperator picture;
        private final BooleanSupplier act;
        private final int every;
        private int ticksLeft;
        private int age;

        private Pulse(ServerPlayer owner, Vec3 at, int fxId, int ticks, int every, BooleanSupplier act) {
            this.every = every;
            this.owner = owner;
            this.level = owner.level();
            this.at = at;
            this.fxId = fxId;
            this.ticksLeft = ticks;
            this.act = act;
        }

        /** Goes with its owner to another world. @param picture shows it there: from the ticks left to the id of the effect */
        public Pulse follows(IntUnaryOperator picture) {
            this.picture = picture;
            return this;
        }

        /** Shifts an area. @param picture shows it there: from the ticks left to the id of the effect. @return whether it still was going on here */
        public boolean moveTo(Vec3 to, IntUnaryOperator picture) {
            if (ticksLeft <= 0 || owner.level() != level || !RUNNING.contains(this)) return false;
            Fx.stop(level, fxId, at);
            at = to;
            fxId = picture.applyAsInt(ticksLeft);
            return true;
        }

        private void travel() {
            Fx.stop(level, fxId, owner.position());
            level = owner.level();
            fxId = picture.applyAsInt(ticksLeft);
        }

        /** Ends it now, picture included. */
        public void stop() {
            ticksLeft = 0;
        }
    }

    /**
     * Acts now and then every 2 seconds.
     *
     * @param at   where it is, or null when it follows its owner
     * @param fxId the effect to stop with it
     * @param act  returns false to end early
     */
    public static Pulse start(ServerPlayer owner, Vec3 at, int fxId, int ticks, BooleanSupplier act) {
        return start(owner, at, fxId, ticks, EVERY, act);
    }

    /** @param every ticks between two times it acts */
    public static Pulse start(ServerPlayer owner, Vec3 at, int fxId, int ticks, int every, BooleanSupplier act) {
        Pulse p = new Pulse(owner, at, fxId, ticks, every, act);
        RUNNING.add(p);
        return p;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RUNNING.isEmpty()) return;
        for (Pulse p : List.copyOf(RUNNING)) { // acting may start or stop others
            if (p.picture != null && p.owner.isAlive() && !p.owner.isRemoved() && p.owner.level() != p.level) p.travel();
            boolean gone = p.owner.isRemoved() || !p.owner.isAlive() || p.owner.level() != p.level;
            if (!gone && p.ticksLeft-- > 0 && (p.age++ % p.every != 0 || p.act.getAsBoolean())) continue;
            RUNNING.remove(p);
            Fx.stop(p.level, p.fxId, p.at != null ? p.at : p.owner.position());
        }
    }

    /** Ends everything this player keeps going. */
    public static void stopAll(ServerPlayer owner) {
        RUNNING.forEach(p -> {
            if (p.owner == owner) p.stop();
        });
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RUNNING.clear();
        SpellEffects.forgetDeaths();
    }
}
