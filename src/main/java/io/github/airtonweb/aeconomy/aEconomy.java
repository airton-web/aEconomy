package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;

public final class aEconomy extends JavaPlugin {

    // De quanto em quanto tempo o ranking se atualiza: 5 minutos
    private static final long REFRESH_SECONDS = 60 * 5;

    // O servidor conta o tempo em "ticks": 20 ticks = 1 segundo
    private static final long REFRESH_TICKS = 20L * REFRESH_SECONDS;

    private CurrencyRegistry registry;
    private Database database;
    private EconomyManager economy;
    private TopRanking ranking;

    @Override
    public void onEnable() {
        // Cria plugins/aEconomy/config.yml na primeira vez
        saveDefaultConfig();

        // Lê as moedas do config.yml
        registry = new CurrencyRegistry(getLogger());
        registry.load(getConfig());

        database = new Database(new File(getDataFolder(), "aEconomy.db"));

        try {
            database.connect();
            economy = new EconomyManager(database, registry, getLogger());
            economy.load();
        } catch (SQLException e) {
            getLogger().severe("Não foi possível abrir o banco de dados: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Publica a economia no "quadro de avisos" para outros plugins usarem
        getServer().getServicesManager().register(
                Economy.class, economy, this, ServicePriority.Normal);

        // Ranking: calcula agora e depois repete a cada REFRESH_TICKS
        ranking = new TopRanking(economy);
        ranking.refresh();
        getServer().getScheduler().runTaskTimer(this, ranking::refresh, REFRESH_TICKS, REFRESH_TICKS);

        // Comando /saldo, com autocompletar
        SaldoCommand saldoCommand = new SaldoCommand(economy, registry);
        getCommand("saldo").setExecutor(saldoCommand);
        getCommand("saldo").setTabCompleter(saldoCommand);

        // Comando /moneytop, com autocompletar
        TopCommand topCommand = new TopCommand(ranking, registry);
        getCommand("moneytop").setExecutor(topCommand);
        getCommand("moneytop").setTabCompleter(topCommand);

        // Menu /tops: registra o "ouvinte" de cliques e o comando
        TopsMenu topsMenu = new TopsMenu(ranking, registry);
        getServer().getPluginManager().registerEvents(topsMenu, this);
        getCommand("tops").setExecutor(new TopsCommand(ranking, registry, topsMenu));

        // Só registra os placeholders se o PlaceholderAPI estiver instalado e ligado
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new AEconomyExpansion(economy, ranking, getPluginMeta().getVersion()).register();
            getLogger().info("PlaceholderAPI encontrado: placeholders do aEconomy registrados.");
        }

        Bukkit.getConsoleSender().sendMessage("§2[aEconomy] §aPlugin ativado com sucesso!");
        Bukkit.getConsoleSender().sendMessage("§2[aEconomy] §aMoedas: §f" + String.join(", ", registry.ids()));
        Bukkit.getConsoleSender().sendMessage("§2[aEconomy] §aVersão do Plugin: " + getPluginMeta().getVersion());
    }

    @Override
    public void onDisable() {
        if (database != null) {
            database.close();
        }
        Bukkit.getConsoleSender().sendMessage("§4[aEconomy] §cPlugin desligado!");
    }
}
