package io.github.airtonweb.aeconomy;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

public class TopCommand implements CommandExecutor, TabCompleter {

    private final CurrencyRegistry registry;
    private final TopsCommand topsCommand;
    private final Messages messages;

    public TopCommand(CurrencyRegistry registry, TopsCommand topsCommand, Messages messages) {
        this.registry = registry;
        this.topsCommand = topsCommand;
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

        topsCommand.sendCurrencyTop(sender, currency);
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
