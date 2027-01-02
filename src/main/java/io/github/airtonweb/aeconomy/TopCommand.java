package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

public class TopCommand implements CommandExecutor, TabCompleter {

    private final TopRanking ranking;
    private final CurrencyRegistry registry;
    private final TopsMenu menu;
    private final Messages messages;

    public TopCommand(TopRanking ranking, CurrencyRegistry registry, TopsMenu menu, Messages messages) {
        this.ranking = ranking;
        this.registry = registry;
        this.menu = menu;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String id = args.length > 0 ? args[0].toLowerCase() : registry.defaultCurrency();

        CurrencyInfo currency = registry.get(id);
        if (currency == null) {
            messages.send(sender, "saldo.unknown-currency", "currencies", String.join(", ", registry.ids()));
            return true;
        }

        if (sender instanceof Player player) {
            menu.openCurrency(player, currency);
            return true;
        }

        List<TopRanking.Entry> top = ranking.getTop(currency.id());
        messages.send(sender, "top.header", "size", String.valueOf(TopRanking.SIZE), "currency", currency.display());

        if (top.isEmpty()) {
            messages.send(sender, "top.empty");
            return true;
        }

        for (int i = 0; i < top.size(); i++) {
            TopRanking.Entry entry = top.get(i);
            messages.send(sender, "top.entry",
                    "pos", String.valueOf(i + 1),
                    "player", entry.name(),
                    "amount", MoneyFormat.format(entry.amount()));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) return new ArrayList<>();
        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(args[0], registry.ids(), completions);
        return completions;
    }
}
