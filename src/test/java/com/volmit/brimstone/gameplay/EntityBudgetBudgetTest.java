package com.volmit.brimstone.gameplay;

import com.sun.management.ThreadMXBean;
import com.volmit.brimstone.config.BrimstoneConfig;
import com.volmit.brimstone.config.EntityLimits;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

final class EntityBudgetBudgetTest {
    private static final long PARTICLE_P99_NANOS = 2_000L;
    private static final long ADMISSION_P99_NANOS = 10_000L;
    private static final int SAMPLES = 100_000;

    @Test
    void particleGrantsMeetTheP99BudgetWithoutAllocating() {
        long[] clock = {0L};
        EntityBudget budget = new EntityBudget(() -> clock[0]);
        for (int warmup = 0; warmup < 200_000; warmup++) {
            clock[0] += 1_000L;
            budget.particles(4, 4096);
        }
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long[] samples = new long[SAMPLES];
        long granted = 0L;
        long allocatedBefore = threads.getCurrentThreadAllocatedBytes();
        for (int index = 0; index < samples.length; index++) {
            clock[0] += 1_000L;
            long started = System.nanoTime();
            granted += budget.particles(4, 4096);
            samples[index] = System.nanoTime() - started;
        }
        long allocated = threads.getCurrentThreadAllocatedBytes() - allocatedBefore;
        Arrays.sort(samples);
        assertThat(granted).isPositive();
        assertThat(samples[(int) (samples.length * 0.99D)]).as("p99 particle grant nanos").isLessThan(PARTICLE_P99_NANOS);
        assertThat(allocated).as("bytes allocated by 100000 particle grants").isLessThan(SAMPLES / 16L);
    }

    @Test
    void launchAdmissionMeetsTheP99Budget() {
        EntityBudget budget = new EntityBudget(System::nanoTime);
        EntityLimits limits = EntityLimits.from(new BrimstoneConfig().limits);
        UUID[] owners = new UUID[64];
        for (int index = 0; index < owners.length; index++) {
            owners[index] = UUID.randomUUID();
        }
        UUID world = UUID.randomUUID();
        for (int warmup = 0; warmup < 200_000; warmup++) {
            cycle(budget, owners[warmup & 63], world, limits);
        }
        long[] samples = new long[SAMPLES];
        for (int index = 0; index < samples.length; index++) {
            long started = System.nanoTime();
            cycle(budget, owners[index & 63], world, limits);
            samples[index] = System.nanoTime() - started;
        }
        Arrays.sort(samples);
        assertThat(budget.count(EntityBudget.Kind.TNT)).isZero();
        assertThat(samples[(int) (samples.length * 0.99D)]).as("p99 reserve, activate and release nanos")
                .isLessThan(ADMISSION_P99_NANOS);
    }

    private static void cycle(EntityBudget budget, UUID owner, UUID world, EntityLimits limits) {
        EntityBudget.Admission admission = budget.reserve(owner, world, EntityBudget.Kind.TNT, limits, budget.generation());
        budget.activate(admission.ticket());
        budget.release(admission.ticket());
    }
}
