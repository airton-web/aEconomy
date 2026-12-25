package io.github.airtonweb.aeconomy;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

public class CurrencyRegistry {

    // Nomes que não podem ser moedas (são subcomandos do /saldo)
    private static final Set<String> RESERVED = Set.of("enviar", "dar", "remover", "setar");

    private final Logger logger;

    // id -> moeda. O LinkedHashMap mantém a ORDEM do config.yml.
    // volatile + mapa imutável: outras threads sempre enxergam uma lista completa.
    private volatile Map<String, CurrencyInfo> currencies = Collections.emptyMap();

    // A moeda principal: a primeira do config.yml
    private volatile String defaultCurrency = "coins";

    public CurrencyRegistry(Logger logger) {
        this.logger = logger;
    }

    // Lê as moedas do config.yml
    public void load(FileConfiguration config) {
        Map<String, CurrencyInfo> loaded = new LinkedHashMap<>();

        ConfigurationSection section = config.getConfigurationSection("currencies");
        if (section != null) {
            for (String rawId : section.getKeys(false)) {
                ConfigurationSection data = section.getConfigurationSection(rawId);
                if (data == null) {
                    continue;
                }

                String id = rawId.toLowerCase(Locale.ROOT);

                // Só letras minúsculas e números: evita confusão com os placeholders
                if (!id.matches("[a-z0-9]+")) {
                    logger.warning("Moeda ignorada (use só letras e números no ID): " + rawId);
                    continue;
                }
                if (RESERVED.contains(id)) {
                    logger.warning("Moeda ignorada (nome reservado): " + rawId);
                    continue;
                }

                String name = data.getString("name", rawId);
                String color = data.getString("color", "&f").replace('&', '§');
                boolean transferable = data.getBoolean("transferable", true);

                // Ícone do menu: procura o item pelo nome. Se não achar, usa papel.
                Material icon = Material.matchMaterial(data.getString("icon", "PAPER"));
                if (icon == null || !icon.isItem()) {
                    logger.warning("Ícone inválido na moeda '" + rawId + "'. Usando PAPER.");
                    icon = Material.PAPER;
                }

                loaded.put(id, new CurrencyInfo(id, name, color, transferable, icon));
            }
        }

        if (loaded.isEmpty()) {
            logger.warning("Nenhuma moeda válida no config.yml! Usando 'coins' por padrão.");
            loaded.put("coins", new CurrencyInfo("coins", "Coins", "§a", true, Material.GOLD_INGOT));
        }

        currencies = Collections.unmodifiableMap(loaded);
        defaultCurrency = loaded.keySet().iterator().next();
    }

    public boolean exists(String id) {
        return currencies.containsKey(id);
    }

    // Devolve a moeda, ou null se o ID não existir
    public CurrencyInfo get(String id) {
        return currencies.get(id);
    }

    // Os IDs das moedas, na ordem do config.yml
    public Set<String> ids() {
        return currencies.keySet();
    }

    public Collection<CurrencyInfo> all() {
        return currencies.values();
    }

    public String defaultCurrency() {
        return defaultCurrency;
    }
}
