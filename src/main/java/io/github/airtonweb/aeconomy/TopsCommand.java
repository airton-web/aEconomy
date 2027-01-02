package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.ExternalTopProvider;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TopsCommand implements CommandExecutor, TabCompleter {

    private final Economy economy;
    private final TopRanking ranking;
    private final CurrencyRegistry registry;
    private final Messages messages;

    public TopsCommand(Economy economy, TopRanking ranking, CurrencyRegistry registry, Messages messages) {
        this.economy = economy;
        this.ranking = ranking;
        this.registry = registry;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String targetId = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : registry.defaultCurrency();

        CurrencyInfo currency = registry.get(targetId);
        if (currency != null) {
            sendCurrencyTop(sender, currency);
            return true;
        }

        ExternalTopProvider ext = findExternalProvider(targetId);
        if (ext != null) {
            sendExternalTop(sender, ext);
            return true;
        }

        List<String> valid = new ArrayList<>(registry.ids());
        for (ExternalTopProvider p : getExternalProviders()) {
            valid.add(p.id());
        }
        sender.sendMessage(messages.format("<gradient:#FF416C:#FF4B2B>Ranking inválido. Disponíveis:</gradient> &f" + String.join(", ", valid)));
        return true;
    }

    public void sendCurrencyTop(CommandSender sender, CurrencyInfo currency) {
        sendCurrencyTop(sender, currency, true);
    }

    public void sendCurrencyTop(CommandSender sender, CurrencyInfo currency, boolean showCategoryBar) {
        sender.sendMessage(Component.empty());
        sender.sendMessage(messages.format(" <gradient:#FF4E00:#FFD700><bold>TOP " + TopRanking.SIZE + "</bold></gradient> &8» " + currency.display()));
        sender.sendMessage(Component.empty());

        List<TopRanking.Entry> top = ranking.getTop(currency.id());
        if (top.isEmpty()) {
            sender.sendMessage(messages.format("  &7Ninguém no ranking ainda."));
        } else {
            for (int i = 0; i < top.size(); i++) {
                TopRanking.Entry entry = top.get(i);
                sender.sendMessage(messages.format(
                        "  " + posPrefix(i + 1) + " &f" + entry.name() + " &8— &a" + MoneyFormat.format(entry.amount()) + " " + currency.display()
                ));
            }
        }

        if (sender instanceof Player player) {
            double myBal = economy.getBalance(player.getUniqueId(), currency.id());
            int myRank = ranking.getRankOf(currency.id(), player.getUniqueId());
            String rankStr = myRank > 0 ? "&e#" + myRank : "&7-";
            sender.sendMessage(Component.empty());
            sender.sendMessage(messages.format("  &7Sua posição: " + rankStr + " &8(&a" + MoneyFormat.format(myBal) + " " + currency.display() + "&8)"));
            if (showCategoryBar) {
                sendCategoryBar(player, currency.id());
            }
        }
        sender.sendMessage(Component.empty());
    }

    public void sendExternalTop(CommandSender sender, ExternalTopProvider provider) {
        sender.sendMessage(Component.empty());
        sender.sendMessage(messages.format(" <gradient:#FF4E00:#FFD700><bold>TOP " + TopRanking.SIZE + "</bold></gradient> &8» " + provider.displayName()));
        sender.sendMessage(Component.empty());

        List<ExternalTopProvider.TopEntry> top = provider.getTop(TopRanking.SIZE);
        if (top.isEmpty()) {
            sender.sendMessage(messages.format("  &7Ninguém no ranking ainda."));
        } else {
            for (int i = 0; i < top.size(); i++) {
                ExternalTopProvider.TopEntry entry = top.get(i);
                sender.sendMessage(messages.format(
                        "  " + posPrefix(i + 1) + " &f" + entry.name() + " &8— &a" + MoneyFormat.format(entry.score()) + " &7" + provider.unitLabel()
                ));
            }
        }

        if (sender instanceof Player player) {
            long myScore = provider.getScore(player.getUniqueId());
            int myRank = provider.getRank(player.getUniqueId());
            String rankStr = myRank > 0 ? "&e#" + myRank : "&7-";
            sender.sendMessage(Component.empty());
            sender.sendMessage(messages.format("  &7Sua posição: " + rankStr + " &8(&a" + MoneyFormat.format(myScore) + " &7" + provider.unitLabel() + "&8)"));
            sendCategoryBar(player, provider.id());
        }
        sender.sendMessage(Component.empty());
    }

    private void sendCategoryBar(Player player, String activeId) {
        Component line = messages.format("  &7Rankings: ");
        boolean first = true;

        for (CurrencyInfo cur : registry.all()) {
            if (!first) line = line.append(Component.text(" "));
            first = false;
            boolean active = cur.id().equalsIgnoreCase(activeId);
            String cleanName = stripTags(cur.display());
            String label = active ? "&6[&l" + cleanName + "&6]" : "&8[&7" + cleanName + "&8]";
            Component btn = messages.format(label)
                    .clickEvent(ClickEvent.runCommand("/tops " + cur.id()))
                    .hoverEvent(HoverEvent.showText(messages.format("&eClique para ver o Top 10 de " + cur.display())));
            line = line.append(btn);
        }

        for (ExternalTopProvider ext : getExternalProviders()) {
            if (!first) line = line.append(Component.text(" "));
            first = false;
            boolean active = ext.id().equalsIgnoreCase(activeId);
            String cleanName = stripTags(ext.displayName());
            String label = active ? "&6[&l" + cleanName + "&6]" : "&8[&7" + cleanName + "&8]";
            Component btn = messages.format(label)
                    .clickEvent(ClickEvent.runCommand("/tops " + ext.id()))
                    .hoverEvent(HoverEvent.showText(messages.format("&eClique para ver o Top 10 de " + ext.displayName())));
            line = line.append(btn);
        }

        player.sendMessage(line);
    }

    private String posPrefix(int pos) {
        return switch (pos) {
            case 1 -> "<gradient:#FFD700:#FF8C00><bold>1º</bold></gradient>";
            case 2 -> "<gradient:#E0E0E0:#A8A8A8><bold>2º</bold></gradient>";
            case 3 -> "<gradient:#CD7F32:#FFAA00><bold>3º</bold></gradient>";
            default -> "&8" + pos + "º";
        };
    }

    private String stripTags(String text) {
        if (text == null) return "";
        return text.replaceAll("<[^>]+>", "").replaceAll("[&§][0-9a-fA-Fk-oK-OrR]", "").trim();
    }

    private List<ExternalTopProvider> getExternalProviders() {
        List<ExternalTopProvider> list = new ArrayList<>();
        for (RegisteredServiceProvider<ExternalTopProvider> reg :
                Bukkit.getServicesManager().getRegistrations(ExternalTopProvider.class)) {
            list.add(reg.getProvider());
        }
        return list;
    }

    private ExternalTopProvider findExternalProvider(String id) {
        for (ExternalTopProvider p : getExternalProviders()) {
            if (p.id().equalsIgnoreCase(id)) return p;
        }
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> all = new ArrayList<>(registry.ids());
        for (ExternalTopProvider p : getExternalProviders()) {
            all.add(p.id());
        }
        List<String> out = new ArrayList<>();
        StringUtil.copyPartialMatches(args[0], all, out);
        return out;
    }
}
