package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

public class CurrencyCommand implements CommandExecutor, TabCompleter {

    private final String currencyId;
    private final Economy economy;
    private final CurrencyRegistry registry;
    private final SaldoCommand saldoCommand;
    private final TopsCommand topsCommand;
    private final Messages messages;

    public CurrencyCommand(String currencyId, Economy economy, CurrencyRegistry registry,
                           SaldoCommand saldoCommand, TopsCommand topsCommand, Messages messages) {
        this.currencyId = currencyId.toLowerCase(Locale.ROOT);
        this.economy = economy;
        this.registry = registry;
        this.saldoCommand = saldoCommand;
        this.topsCommand = topsCommand;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        CurrencyInfo currency = registry.get(currencyId);
        if (currency == null) {
            messages.send(sender, "saldo.unknown-currency", "currencies", String.join(", ", registry.ids()));
            return true;
        }

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                messages.send(sender, "commands.player-only");
                return true;
            }
            double balance = economy.getBalance(player.getUniqueId(), currency.id());
            messages.send(player, "saldo.single",
                    "currency", currency.display(),
                    "amount", MoneyFormat.format(balance));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("top")) {
            topsCommand.sendCurrencyTop(sender, currency, false);
            return true;
        }

        // Redireciona /<moeda> enviar|dar|remover|setar <jogador> <valor> para /saldo <subcmd> <jogador> <moeda> <valor>
        if (sub.equals("enviar") || sub.equals("dar") || sub.equals("remover") || sub.equals("setar")) {
            if (args.length != 3) {
                messages.send(sender, "saldo.usage", "usage", "/" + label + " " + sub + " <jogador> <valor>");
                return true;
            }
            saldoCommand.onCommand(sender, cmd, "saldo", new String[]{sub, args[1], currency.id(), args[2]});
            return true;
        }

        messages.send(sender, "saldo.usage", "usage", "/" + label + " [top | enviar <jogador> <valor>]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        Set<String> options = new TreeSet<>();
        CurrencyInfo currency = registry.get(currencyId);

        if (args.length == 1) {
            options.add("top");
            if (currency != null && currency.transferable() && sender.hasPermission("aeconomy.enviar")) {
                options.add("enviar");
            }
            if (sender.hasPermission("aeconomy.admin")) {
                options.add("dar");
                options.add("remover");
                options.add("setar");
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            boolean canPlayer = (sub.equals("enviar") && sender.hasPermission("aeconomy.enviar"))
                    || ((sub.equals("dar") || sub.equals("remover") || sub.equals("setar")) && sender.hasPermission("aeconomy.admin"));
            if (canPlayer) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (sub.equals("enviar") && sender instanceof Player p && p.getUniqueId().equals(online.getUniqueId())) {
                        continue;
                    }
                    options.add(online.getName());
                }
            }
        }

        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(args[args.length - 1], options, completions);
        return completions;
    }
}
