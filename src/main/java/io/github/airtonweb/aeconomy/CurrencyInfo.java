package io.github.airtonweb.aeconomy;

import org.bukkit.Material;

// Os dados de uma moeda, lidos do config.yml.
// (record = classe curta só para guardar dados)
public record CurrencyInfo(String id, String displayName, String color, boolean transferable, Material icon) {

    // Nome colorido, pronto para mostrar: "§6Cash"
    public String display() {
        return color + displayName;
    }
}
