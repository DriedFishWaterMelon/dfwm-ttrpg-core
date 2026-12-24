package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.data.Power;
import org.junit.jupiter.api.Test;

import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PowersTest {
    @Test
    void everyPowerOfOursDoesSomething() {
        var ours = Power.values().stream().filter(p -> p.act == null).map(Power::name).collect(Collectors.toCollection(TreeSet::new));
        assertEquals(ours, new TreeSet<>(PowerEngine.OURS.keySet()));
    }
}
