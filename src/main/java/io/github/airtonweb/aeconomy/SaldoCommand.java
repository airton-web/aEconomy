package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public class SaldoCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("enviar", "dar", "remover", "setar");

    private final Economy economy;
    private final CurrencyRegistry registry;
    private final Messages messages;

    public SaldoCommand(Economy economy, CurrencyRegistry registry, Messages messages) {
        this.economy = economy;
        this.registry = registry;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length > 0) {
            String sub = args[0].toLowerCase();
            if (sub.equals("enviar")) { send(sender, args); return true; }
            if (sub.equals("dar")) { give(sender, args); return true; }
            if (sub.equals("remover")) { remove(sender, args); return true; }
            if (sub.equals("setar")) { set(sender, args); return true; }
            showOne(sender, args[0]);
            return true;
        }
        showAll(sender);
        return true;
    }

    private void showAll(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "commands.player-only");
            return;
        }
        messages.send(player, "saldo.header");
        for (CurrencyInfo currency : registry.all()) {
            double balance = economy.getBalance(player.getUniqueId(), currency.id());
            messages.send(player, "saldo.entry",
                    "currency", currency.display(),
                    "amount", MoneyFormat.format(balance));
        }
    }

    private void showOne(CommandSender sender, String text) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "commands.player-only");
            return;
        }
        CurrencyInfo currency = registry.get(text.toLowerCase());
        if (currency == null) {
            messages.send(player, "saldo.unknown-currency", "currencies", String.join(", ", registry.ids()));
            return;
        }
        double balance = economy.getBalance(player.getUniqueId(), currency.id());
        messages.send(player, "saldo.single",
                "currency", currency.display(),
                "amount", MoneyFormat.format(balance));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        Set<String> options = new TreeSet<>();
        String sub = args[0].toLowerCase();

        if (args.length == 1) {
            for (String name : SUBCOMMANDS) {
                if (canUse(sender, name)) options.add(name);
            }
            options.addAll(registry.ids());
        } else if (args.length == 2 && canUse(sender, sub)) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (sub.equals("enviar") && isSamePlayer(sender, online)) continue;
                options.add(online.getName());
            }
        } else if (args.length == 3 && canUse(sender, sub)) {
            if (sub.equals("enviar") && sender instanceof Player p) {
                UUID id = p.getUniqueId();
                for (CurrencyInfo currency : registry.all()) {
                    if (currency.transferable() && economy.getBalance(id, currency.id()) > 0) {
                        options.add(currency.id());
                    }
                }
            } else {
                options.addAll(registry.ids());
            }
        }

        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(args[args.length - 1], options, completions);
        return completions;
    }

    private boolean canUse(CommandSender sender, String sub) {
        String name = sub.toLowerCase();
        if (name.equals("enviar")) return sender.hasPermission("aeconomy.enviar");
        if (name.equals("dar") || name.equals("remover") || name.equals("setar")) {
            return sender.hasPermission("aeconomy.admin");
        }
        return false;
    }

    private boolean isSamePlayer(CommandSender sender, Player other) {
        return sender instanceof Player p && p.getUniqueId().equals(other.getUniqueId());
    }

    private void send(CommandSender sender, String[] args) {
        if (!(sender instanceof Player from)) {
            messages.send(sender, "commands.player-only");
            return;
        }
        if (!from.hasPermission("aeconomy.enviar")) {
            messages.send(from, "commands.no-permission");
            return;
        }
        if (args.length != 4) {
            messages.send(from, "saldo.usage", "usage", "/saldo enviar <jogador> <moeda> <valor>");
            return;
        }

        Player to = Bukkit.getPlayerExact(args[1]);
        if (to == null) {
            messages.send(from, "saldo.player-not-found", "player", args[1]);
            return;
        }
        if (to.getUniqueId().equals(from.getUniqueId())) {
            messages.send(from, "saldo.cannot-send-self");
            return;
        }

        CurrencyInfo currency = findCurrency(from, args[2]);
        if (currency == null) return;

        if (!currency.transferable()) {
            messages.send(from, "saldo.not-transferable", "currency", currency.display());
            return;
        }

        Double amount = parseAmount(from, args[3], false);
        if (amount == null) return;

        double balance = economy.getBalance(from.getUniqueId(), currency.id());
        if (balance < amount) {
            messages.send(from, "saldo.insufficient",
                    "balance", MoneyFormat.format(balance),
                    "currency", currency.display());
            return;
        }

        if (!economy.transfer(from.getUniqueId(), to.getUniqueId(), currency.id(), amount)) {
            messages.send(from, "saldo.transfer-error");
            return;
        }

        String shown = MoneyFormat.format(amount);
        messages.send(from, "saldo.sent", "amount", shown, "currency", currency.display(), "target", to.getName());
        messages.send(to, "saldo.received", "amount", shown, "currency", currency.display(), "sender", from.getName());
        to.playSound(to.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
    }

    private void give(CommandSender sender, String[] args) {
        Player target = prepare(sender, args, "/saldo dar <jogador> <moeda> <valor>");
        if (target == null) return;

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) return;

        Double amount = parseAmount(sender, args[3], false);
        if (amount == null) return;

        economy.addBalance(target.getUniqueId(), currency.id(), amount);

        String shown = MoneyFormat.format(amount);
        messages.send(sender, "saldo.gave", "amount", shown, "currency", currency.display(), "target", target.getName());
        messages.send(target, "saldo.received-admin", "amount", shown, "currency", currency.display());
    }

    private void remove(CommandSender sender, String[] args) {
        Player target = prepare(sender, args, "/saldo remover <jogador> <moeda> <valor>");
        if (target == null) return;

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) return;

        Double amount = parseAmount(sender, args[3], false);
        if (amount == null) return;

        if (!economy.removeBalance(target.getUniqueId(), currency.id(), amount)) {
            messages.send(sender, "saldo.remove-error", "target", target.getName(), "currency", currency.display());
            return;
        }

        String shown = MoneyFormat.format(amount);
        messages.send(sender, "saldo.removed", "amount", shown, "currency", currency.display(), "target", target.getName());
        messages.send(target, "saldo.removed-target", "amount", shown, "currency", currency.display());
    }

    private void set(CommandSender sender, String[] args) {
        Player target = prepare(sender, args, "/saldo setar <jogador> <moeda> <valor>");
        if (target == null) return;

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) return;

        Double amount = parseAmount(sender, args[3], true);
        if (amount == null) return;

        if (!economy.setBalance(target.getUniqueId(), currency.id(), amount)) {
            messages.send(sender, "saldo.set-error");
            return;
        }

        String shown = MoneyFormat.format(amount);
        messages.send(sender, "saldo.set", "target", target.getName(), "currency", currency.display(), "amount", shown);
        messages.send(target, "saldo.set-target", "currency", currency.display(), "amount", shown);
    }

    private Player prepare(CommandSender sender, String[] args, String usage) {
        if (!sender.hasPermission("aeconomy.admin")) {
            messages.send(sender, "commands.no-permission");
            return null;
        }
        if (args.length != 4) {
            messages.send(sender, "saldo.usage", "usage", usage);
            return null;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            messages.send(sender, "saldo.player-not-found", "player", args[1]);
            return null;
        }
        return target;
    }

    private CurrencyInfo findCurrency(CommandSender sender, String text) {
        CurrencyInfo currency = registry.get(text.toLowerCase());
        if (currency == null) {
            messages.send(sender, "saldo.unknown-currency", "currencies", String.join(", ", registry.ids()));
            return null;
        }
        return currency;
    }

    private Double parseAmount(CommandSender sender, String text, boolean allowZero) {
        Double amount = MoneyFormat.parse(text);
        if (amount == null) {
            messages.send(sender, "saldo.invalid-amount");
            return null;
        }
        if (amount == 0 && !allowZero) {
            messages.send(sender, "saldo.must-be-positive");
            return null;
        }
        return amount;
    }
}
