package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

public class TopCommand implements CommandExecutor, TabCompleter {

    private final TopRanking ranking;
    private final CurrencyRegistry registry;

    public TopCommand(TopRanking ranking, CurrencyRegistry registry) {
        this.ranking = ranking;
        this.registry = registry;
    }

    // /moneytop [moeda]
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        // Sem argumento: usa a moeda principal (a primeira do config.yml)
        String id = args.length > 0 ? args[0].toLowerCase() : registry.defaultCurrency();

        CurrencyInfo currency = registry.get(id);
        if (currency == null) {
            sender.sendMessage("§cMoeda inválida. Disponíveis: §f" + String.join(", ", registry.ids()));
            return true;
        }

        List<TopRanking.Entry> top = ranking.getTop(currency.id());

        sender.sendMessage("§6§lTOP " + TopRanking.SIZE + " §7- " + currency.display());

        if (top.isEmpty()) {
            sender.sendMessage("§7Ninguém no ranking ainda.");
            return true;
        }

        for (int i = 0; i < top.size(); i++) {
            TopRanking.Entry entry = top.get(i);
            sender.sendMessage("§e" + (i + 1) + "º §f" + entry.name()
                    + " §7- §a" + MoneyFormat.format(entry.amount()));
        }
        return true;
    }

    // Tab: sugere as moedas
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) {
            return new ArrayList<>();
        }

        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(args[0], registry.ids(), completions);
        return completions;
    }
}
