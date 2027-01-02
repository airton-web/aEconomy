package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class TopsCommand implements CommandExecutor {

    private static final int PREVIEW_SIZE = 3;

    private final TopRanking ranking;
    private final CurrencyRegistry registry;
    private final TopsMenu menu;
    private final Messages messages;

    public TopsCommand(TopRanking ranking, CurrencyRegistry registry, TopsMenu menu, Messages messages) {
        this.ranking = ranking;
        this.registry = registry;
        this.menu = menu;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player player) {
            if (args.length > 0 && menu.openById(player, args[0])) {
                return true;
            }
            menu.openMain(player);
            return true;
        }

        for (CurrencyInfo currency : registry.all()) {
            messages.send(sender, "top.header", "size", String.valueOf(PREVIEW_SIZE), "currency", currency.display());
            List<TopRanking.Entry> top = ranking.getTop(currency.id());
            if (top.isEmpty()) {
                messages.send(sender, "top.empty");
                continue;
            }
            int shown = Math.min(PREVIEW_SIZE, top.size());
            for (int i = 0; i < shown; i++) {
                TopRanking.Entry entry = top.get(i);
                messages.send(sender, "top.entry",
                        "pos", String.valueOf(i + 1),
                        "player", entry.name(),
                        "amount", MoneyFormat.format(entry.amount()));
            }
        }
        return true;
    }
}
