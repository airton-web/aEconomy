package io.github.airtonweb.aeconomy.api;

import org.bukkit.Material;

import java.util.List;
import java.util.UUID;

// Permite que outros plugins (como o aFarm) exibam rankings extras no menu /tops do aEconomy.
public interface ExternalTopProvider {

    String id();

    String displayName();

    String unitLabel();

    Material icon();

    List<TopEntry> getTop(int limit);

    long getScore(UUID playerId);

    int getRank(UUID playerId);

    record TopEntry(UUID uuid, String name, long score) {}
}
