package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.util.List;

public final class aEconomy extends JavaPlugin {

    private static final long REFRESH_SECONDS = 60 * 5;
    private static final long REFRESH_TICKS = 20L * REFRESH_SECONDS;

    private CurrencyRegistry registry;
    private Messages messages;
    private Database database;
    private EconomyManager economy;
    private TopRanking ranking;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        messages = new Messages(this);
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

        getServer().getServicesManager().register(
                Economy.class, economy, this, ServicePriority.Normal);

        ranking = new TopRanking(economy);
        ranking.refresh();
        getServer().getScheduler().runTaskTimer(this, ranking::refresh, REFRESH_TICKS, REFRESH_TICKS);

        SaldoCommand saldoCommand = new SaldoCommand(economy, registry, messages);
        registerCommand("saldo", saldoCommand, saldoCommand);

        TopsCommand topsCommand = new TopsCommand(economy, ranking, registry, messages);
        registerCommand("tops", topsCommand, topsCommand);

        TopCommand topCommand = new TopCommand(registry, topsCommand, messages);
        registerCommand("moneytop", topCommand, topCommand);

        for (String curId : List.of("coins", "cash", "tokens")) {
            CurrencyCommand curCmd = new CurrencyCommand(curId, economy, registry, saldoCommand, topsCommand, messages);
            registerCommand(curId, curCmd, curCmd);
        }

        ChequeItems chequeItems = new ChequeItems(this, messages);
        getServer().getPluginManager().registerEvents(
                new ChequeListener(economy, registry, chequeItems, messages), this);

        ChequeCommand chequeCommand = new ChequeCommand(economy, registry, ranking, chequeItems, messages, getLogger());
        registerCommand("cheque", chequeCommand, chequeCommand);

        PluginCommand adminCmd = getCommand("aeconomy");
        if (adminCmd != null) {
            adminCmd.setExecutor((sender, cmd, label, args) -> {
                if (!sender.hasPermission("aeconomy.admin")) {
                    messages.send(sender, "commands.no-permission");
                    return true;
                }
                if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                    reloadConfig();
                    messages.reload();
                    registry.load(getConfig());
                    ranking.refresh();
                    messages.send(sender, "commands.reloaded");
                    return true;
                }
                messages.send(sender, "commands.usage-admin");
                return true;
            });
            adminCmd.setTabCompleter((sender, cmd, alias, args) ->
                    args.length == 1 && "reload".startsWith(args[0].toLowerCase()) ? List.of("reload") : List.of());
        }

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

    private void registerCommand(String name, org.bukkit.command.CommandExecutor executor,
                                 org.bukkit.command.TabCompleter completer) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) return;
        cmd.setExecutor(executor);
        if (completer != null) cmd.setTabCompleter(completer);
    }
}
