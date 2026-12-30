package io.github.airtonweb.aeconomy;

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
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChequeCommand implements CommandExecutor, TabCompleter {

    private static final double MIN_AMOUNT = 1;
    private static final Pattern PERCENT = Pattern.compile("^(\\d+(?:\\.\\d+)?)%$");

    private final EconomyManager economy;
    private final CurrencyRegistry registry;
    private final TopRanking ranking;
    private final ChequeItems items;
    private final Messages messages;
    private final Logger logger;

    public ChequeCommand(EconomyManager economy, CurrencyRegistry registry, TopRanking ranking,
                         ChequeItems items, Messages messages, Logger logger) {
        this.economy = economy;
        this.registry = registry;
        this.ranking = ranking;
        this.items = items;
        this.messages = messages;
        this.logger = logger;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("criar")) {
            create(sender, args);
        } else if (sub.equals("dar")) {
            give(sender, args);
        } else {
            sendUsage(sender);
        }
        return true;
    }

    private void sendUsage(CommandSender sender) {
        messages.send(sender, "cheque.header");
        if (sender.hasPermission("aeconomy.cheque")) {
            messages.send(sender, "cheque.help-player");
        }
        if (sender.hasPermission("aeconomy.admin")) {
            messages.send(sender, "cheque.help-admin");
            messages.send(sender, "cheque.help-percent", "size", String.valueOf(TopRanking.SIZE));
        }
    }

    private void create(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "commands.player-only");
            return;
        }
        if (!player.hasPermission("aeconomy.cheque")) {
            messages.send(player, "commands.no-permission");
            return;
        }
        if (args.length != 3) {
            messages.send(player, "saldo.usage", "usage", "/cheque criar <moeda> <valor>");
            return;
        }

        CurrencyInfo currency = findCurrency(player, args[1]);
        if (currency == null) return;

        if (!currency.transferable()) {
            messages.send(player, "cheque.not-transferable", "currency", currency.display());
            return;
        }

        Double amount = MoneyFormat.parse(args[2]);
        if (amount == null) {
            messages.send(player, "saldo.invalid-amount");
            return;
        }
        if (amount < MIN_AMOUNT) {
            messages.send(player, "cheque.min-amount", "min", MoneyFormat.format(MIN_AMOUNT));
            return;
        }

        double balance = economy.getBalance(player.getUniqueId(), currency.id());
        if (balance < amount) {
            messages.send(player, "saldo.insufficient",
                    "balance", MoneyFormat.format(balance),
                    "currency", currency.display());
            return;
        }

        if (player.getInventory().firstEmpty() == -1) {
            messages.send(player, "cheque.inventory-full");
            return;
        }

        String chequeId = UUID.randomUUID().toString();
        if (!economy.createChequeFromBalance(chequeId, player.getUniqueId(), currency.id(), amount)) {
            messages.send(player, "cheque.create-error");
            return;
        }

        player.getInventory().addItem(items.create(chequeId, currency, amount, player.getName()));
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.1f);

        messages.send(player, "cheque.created",
                "amount", MoneyFormat.format(amount),
                "currency", currency.display(),
                "balance", MoneyFormat.format(economy.getBalance(player.getUniqueId(), currency.id())));

        logger.info("Cheque " + chequeId + " criado por " + player.getName() + ": " + amount + " " + currency.id());
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission("aeconomy.admin")) {
            messages.send(sender, "commands.no-permission");
            return;
        }
        if (args.length != 4) {
            messages.send(sender, "saldo.usage", "usage", "/cheque dar <jogador> <moeda> <valor|%>");
            return;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            messages.send(sender, "saldo.player-not-found", "player", args[1]);
            return;
        }

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) return;

        Double amount = resolveAmount(sender, currency, args[3]);
        if (amount == null) return;
        if (amount < MIN_AMOUNT) {
            messages.send(sender, "cheque.min-amount", "min", MoneyFormat.format(MIN_AMOUNT));
            return;
        }

        if (target.getInventory().firstEmpty() == -1) {
            messages.send(sender, "cheque.target-inventory-full", "target", target.getName());
            return;
        }

        String chequeId = UUID.randomUUID().toString();
        String creator = sender.getName();

        if (!economy.createFreeCheque(chequeId, creator, currency.id(), amount)) {
            messages.send(sender, "cheque.create-error");
            return;
        }

        target.getInventory().addItem(items.create(chequeId, currency, amount, creator));
        target.playSound(target.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.1f);

        String shown = MoneyFormat.format(amount);
        messages.send(sender, "cheque.gave", "amount", shown, "currency", currency.display(), "target", target.getName());
        messages.send(target, "cheque.received", "amount", shown, "currency", currency.display());

        logger.info("Cheque " + chequeId + " (sem custo) criado por " + creator + " para "
                + target.getName() + ": " + amount + " " + currency.id());
    }

    private Double resolveAmount(CommandSender sender, CurrencyInfo currency, String text) {
        Matcher matcher = PERCENT.matcher(text.trim());
        if (matcher.matches()) {
            double percent = Double.parseDouble(matcher.group(1));
            if (percent <= 0 || percent > 100) {
                messages.send(sender, "cheque.percent-invalid");
                return null;
            }
            double sum = ranking.topSum(currency.id());
            if (sum <= 0) {
                messages.send(sender, "cheque.percent-empty", "currency", currency.display());
                return null;
            }
            double amount = sum * percent / 100.0;
            messages.send(sender, "cheque.percent-calc",
                    "percent", matcher.group(1),
                    "sum", MoneyFormat.format(sum),
                    "size", String.valueOf(TopRanking.SIZE),
                    "amount", MoneyFormat.format(amount));
            return amount;
        }

        Double amount = MoneyFormat.parse(text);
        if (amount == null) {
            messages.send(sender, "saldo.invalid-amount");
            return null;
        }
        return amount;
    }

    private CurrencyInfo findCurrency(CommandSender sender, String text) {
        CurrencyInfo currency = registry.get(text.toLowerCase());
        if (currency == null) {
            messages.send(sender, "saldo.unknown-currency", "currencies", String.join(", ", registry.ids()));
            return null;
        }
        return currency;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        Set<String> options = new TreeSet<>();
        String sub = args[0].toLowerCase();

        if (args.length == 1) {
            if (sender.hasPermission("aeconomy.cheque")) options.add("criar");
            if (sender.hasPermission("aeconomy.admin")) options.add("dar");
        } else if (args.length == 2) {
            if (sub.equals("criar") && sender.hasPermission("aeconomy.cheque")) {
                for (CurrencyInfo currency : registry.all()) {
                    if (currency.transferable()) options.add(currency.id());
                }
            } else if (sub.equals("dar") && sender.hasPermission("aeconomy.admin")) {
                for (Player online : Bukkit.getOnlinePlayers()) options.add(online.getName());
            }
        } else if (args.length == 3) {
            if (sub.equals("dar") && sender.hasPermission("aeconomy.admin")) {
                options.addAll(registry.ids());
            }
        } else if (args.length == 4) {
            if (sub.equals("dar") && sender.hasPermission("aeconomy.admin")) {
                options.addAll(List.of("1k", "1M", "1B", "10%", "15%", "25%", "50%"));
            }
        }

        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(args[args.length - 1], options, completions);
        return completions;
    }
}
