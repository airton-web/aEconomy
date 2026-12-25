package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class TopsCommand implements CommandExecutor {

    // Quantos jogadores aparecem no resumo de cada moeda (só no console)
    private static final int PREVIEW_SIZE = 3;

    private final TopRanking ranking;
    private final CurrencyRegistry registry;
    private final TopsMenu menu;

    public TopsCommand(TopRanking ranking, CurrencyRegistry registry, TopsMenu menu) {
        this.ranking = ranking;
        this.registry = registry;
        this.menu = menu;
    }

    // /tops
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {

        // Jogador: abre o menu
        if (sender instanceof Player) {
            menu.openMain((Player) sender);
            return true;
        }

        // Console: não tem inventário, então mostra o resumo em texto
        sender.sendMessage("§6§lTOPS");

        for (CurrencyInfo currency : registry.all()) {
            sender.sendMessage(currency.display());

            List<TopRanking.Entry> top = ranking.getTop(currency.id());

            if (top.isEmpty()) {
                sender.sendMessage("  §7Ninguém no ranking ainda.");
                continue;
            }

            int shown = Math.min(PREVIEW_SIZE, top.size());
            for (int i = 0; i < shown; i++) {
                TopRanking.Entry entry = top.get(i);
                sender.sendMessage("  §e" + (i + 1) + "º §f" + entry.name()
                        + " §7- §a" + MoneyFormat.format(entry.amount()));
            }
        }
        return true;
    }
}
