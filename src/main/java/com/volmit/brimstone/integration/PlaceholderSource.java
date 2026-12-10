package com.volmit.brimstone.integration;

import java.util.UUID;

public interface PlaceholderSource {
    boolean available();

    long cooldownMillis(UUID player);

    int activeTnt(UUID player);

    int tntLimit();

    int launches(UUID player);

    boolean launching(UUID player);

    int activeTnt();

    int activeSecondary();

    int types();

    boolean launchesEnabled();

    int regenerationPending();

    int placedLaunchers();
}
