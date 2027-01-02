package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.ExternalTopProvider;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TopsMenu implements Listener {

    private static final int MENU_SIZE = 54;
    // Pódio aberto em 54 slots (sem vidro poluindo o fundo):
    // #1 no topo (22), #2 e #3 abaixo (30, 32), #4-#10 na fileira 5 (37-43)
    private static final int[] PODIUM_SLOTS = {22, 30, 32, 37, 38, 39, 40, 41, 42, 43};
    private static final int REFRESH_SLOT = 48;
    private static final int SELF_SLOT = 49;
    private static final int CLOSE_SLOT = 50;

    private final Economy economy;
    private final TopRanking ranking;
    private final CurrencyRegistry registry;
    private final Messages messages;

    public TopsMenu(Economy economy, TopRanking ranking, CurrencyRegistry registry, Messages messages) {
        this.economy = economy;
        this.ranking = ranking;
        this.registry = registry;
        this.messages = messages;
    }

    private sealed interface Tab permits CurrencyTab, ExternalTab {
        String id();
        String displayName();
        Material icon();
    }

    private record CurrencyTab(CurrencyInfo currency) implements Tab {
        @Override public String id() { return currency.id(); }
        @Override public String displayName() { return currency.display(); }
        @Override public Material icon() { return currency.icon(); }
    }

    private record ExternalTab(ExternalTopProvider provider) implements Tab {
        @Override public String id() { return provider.id(); }
        @Override public String displayName() { return provider.displayName(); }
        @Override public Material icon() { return provider.icon(); }
    }

    private static class MenuHolder implements InventoryHolder {
        private final String activeId;
        private final boolean activeExternal;
        private final Map<Integer, Tab> tabSlots = new HashMap<>();
        private Inventory inventory;

        private MenuHolder(String activeId, boolean activeExternal) {
            this.activeId = activeId;
            this.activeExternal = activeExternal;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void openMain(Player player) {
        CurrencyInfo def = registry.get(registry.defaultCurrency());
        if (def != null) {
            openCurrency(player, def);
        } else {
            List<Tab> tabs = collectTabs();
            if (!tabs.isEmpty()) {
                openTab(player, tabs.get(0));
            }
        }
    }

    public boolean openById(Player player, String id) {
        CurrencyInfo currency = registry.get(id.toLowerCase());
        if (currency != null) {
            openCurrency(player, currency);
            return true;
        }
        ExternalTopProvider ext = findExternalProvider(id);
        if (ext != null) {
            openExternal(player, ext);
            return true;
        }
        return false;
    }

    public void openCurrency(Player player, CurrencyInfo currency) {
        openTab(player, new CurrencyTab(currency));
    }

    public void openExternal(Player player, ExternalTopProvider provider) {
        openTab(player, new ExternalTab(provider));
    }

    private void openTab(Player player, Tab active) {
        boolean isExt = active instanceof ExternalTab;
        MenuHolder holder = new MenuHolder(active.id(), isExt);
        Component title = messages.format("<gradient:#FF4E00:#FFD700><bold>Rankings</bold></gradient> &8» " + active.displayName());
        Inventory inv = Bukkit.createInventory(holder, MENU_SIZE, title);
        holder.inventory = inv;

        // 1. Abas de categorias na Fileira 1 (0-8) + linha indicadora na Fileira 2 (9-17)
        List<Tab> tabs = collectTabs();
        int[] slots = pickTabSlots(tabs.size());
        int activeTabSlot = -1;

        for (int i = 0; i < slots.length; i++) {
            Tab tab = tabs.get(i);
            boolean selected = (tab instanceof ExternalTab) == isExt && tab.id().equalsIgnoreCase(active.id());
            if (selected) activeTabSlot = slots[i];
            inv.setItem(slots[i], buildTabItem(player, tab, selected));
            holder.tabSlots.put(slots[i], tab);
        }

        ItemStack divider = simpleItem(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of(), false);
        ItemStack activeIndicator = simpleItem(
                Material.ORANGE_STAINED_GLASS_PANE,
                messages.format("<gradient:#FF4E00:#FFD700>▲ Aba Selecionada</gradient>"),
                List.of(),
                false
        );
        for (int col = 0; col < 9; col++) {
            int sepSlot = 9 + col;
            inv.setItem(sepSlot, (col == activeTabSlot) ? activeIndicator : divider);
        }

        // 2. Pódio em espaço aberto (sem spam de vidro nas fileiras 3, 4 e 5)
        if (active instanceof CurrencyTab ct) {
            renderCurrencyPodium(inv, player, ct.currency());
        } else if (active instanceof ExternalTab et) {
            renderExternalPodium(inv, player, et.provider());
        }

        // 3. Barra inferior limpa (Fileira 6: Atualizar | Sua Posição | Fechar)
        inv.setItem(REFRESH_SLOT, simpleItem(
                Material.CLOCK,
                messages.format("<gradient:#56AB2F:#A8E063><bold>Atualizar Ranking</bold></gradient>"),
                List.of(
                        Component.empty(),
                        messages.format("&7Clique para atualizar os"),
                        messages.format("&7valores do ranking agora.")
                ),
                false
        ));

        inv.setItem(CLOSE_SLOT, simpleItem(
                Material.BARRIER,
                messages.format("<gradient:#FF416C:#FF4B2B><bold>Fechar</bold></gradient>"),
                List.of(messages.format("&7Clique para fechar o menu.")),
                false
        ));

        player.openInventory(inv);
    }

    private void renderCurrencyPodium(Inventory inv, Player player, CurrencyInfo currency) {
        List<TopRanking.Entry> top = ranking.getTop(currency.id());
        double leaderAmount = top.isEmpty() ? 0.0 : top.get(0).amount();

        for (int i = 0; i < PODIUM_SLOTS.length; i++) {
            int pos = i + 1;
            if (i < top.size()) {
                inv.setItem(PODIUM_SLOTS[i], currencyHead(top.get(i), pos, currency, leaderAmount));
            } else {
                inv.setItem(PODIUM_SLOTS[i], emptyPodiumHead(pos));
            }
        }

        inv.setItem(SELF_SLOT, selfCurrencyHead(player, currency, top));
    }

    private void renderExternalPodium(Inventory inv, Player player, ExternalTopProvider provider) {
        List<ExternalTopProvider.TopEntry> top = provider.getTop(TopRanking.SIZE);
        long leaderScore = top.isEmpty() ? 0L : top.get(0).score();

        for (int i = 0; i < PODIUM_SLOTS.length; i++) {
            int pos = i + 1;
            if (i < top.size()) {
                inv.setItem(PODIUM_SLOTS[i], externalHead(top.get(i), pos, provider, leaderScore));
            } else {
                inv.setItem(PODIUM_SLOTS[i], emptyPodiumHead(pos));
            }
        }

        inv.setItem(SELF_SLOT, selfExternalHead(player, provider, top));
    }

    private ItemStack buildTabItem(Player player, Tab tab, boolean selected) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());

        if (tab instanceof CurrencyTab ct) {
            CurrencyInfo cur = ct.currency();
            List<TopRanking.Entry> top = ranking.getTop(cur.id());
            if (top.isEmpty()) {
                lore.add(messages.format(" &8▪ &7Líder: &8Ninguém ainda"));
            } else {
                TopRanking.Entry first = top.get(0);
                lore.add(messages.format(" &8▪ &7Líder: &6" + first.name() + " &8(&a" + MoneyFormat.format(first.amount()) + "&8)"));
            }
            double myBal = economy.getBalance(player.getUniqueId(), cur.id());
            int myRank = ranking.getRankOf(cur.id(), player.getUniqueId());
            lore.add(messages.format(" &8▪ &7Você: &f" + MoneyFormat.format(myBal) + (myRank > 0 ? " &8(&e#" + myRank + "&8)" : "")));
        } else if (tab instanceof ExternalTab et) {
            ExternalTopProvider prov = et.provider();
            List<ExternalTopProvider.TopEntry> top = prov.getTop(1);
            if (top.isEmpty()) {
                lore.add(messages.format(" &8▪ &7Líder: &8Ninguém ainda"));
            } else {
                ExternalTopProvider.TopEntry first = top.get(0);
                lore.add(messages.format(" &8▪ &7Líder: &6" + first.name() + " &8(&a" + MoneyFormat.format(first.score()) + "&8)"));
            }
            long myScore = prov.getScore(player.getUniqueId());
            int myRank = prov.getRank(player.getUniqueId());
            lore.add(messages.format(" &8▪ &7Você: &f" + MoneyFormat.format(myScore) + (myRank > 0 ? " &8(&e#" + myRank + "&8)" : "")));
        }

        lore.add(Component.empty());
        if (selected) {
            lore.add(messages.format("&a✔ Visualizando este ranking"));
        } else {
            lore.add(messages.format("&e▸ Clique para visualizar"));
        }

        String titlePrefix = selected ? "&6▸ " : "";
        return simpleItem(tab.icon(), messages.format(titlePrefix + tab.displayName()), lore, selected);
    }

    private ItemStack currencyHead(TopRanking.Entry entry, int pos, CurrencyInfo currency, double leaderAmount) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));
        meta.displayName(messages.format(positionTitle(pos, entry.name())));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(messages.format(" &8▪ &7Saldo: &a" + MoneyFormat.format(entry.amount()) + " " + currency.display()));
        if (pos == 1) {
            lore.add(messages.format(" &8▪ &6👑 Líder do servidor!"));
        } else if (leaderAmount > entry.amount()) {
            double diff = leaderAmount - entry.amount();
            lore.add(messages.format(" &8▪ &7Atrás do #1: &c-" + MoneyFormat.format(diff)));
        }
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private ItemStack externalHead(ExternalTopProvider.TopEntry entry, int pos, ExternalTopProvider provider, long leaderScore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));
        meta.displayName(messages.format(positionTitle(pos, entry.name())));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(messages.format(" &8▪ &7Total: &a" + MoneyFormat.format(entry.score()) + " &7" + provider.unitLabel()));
        if (pos == 1) {
            lore.add(messages.format(" &8▪ &6👑 Líder do servidor!"));
        } else if (leaderScore > entry.score()) {
            long diff = leaderScore - entry.score();
            lore.add(messages.format(" &8▪ &7Atrás do #1: &c-" + MoneyFormat.format(diff)));
        }
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private ItemStack emptyPodiumHead(int pos) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = head.getItemMeta();
        meta.displayName(messages.format("&8#" + pos + " &7• &7Vaga disponível"));
        meta.lore(List.of(
                Component.empty(),
                messages.format("&7Jogue para conquistar esta posição!")
        ));
        head.setItemMeta(meta);
        return head;
    }

    private ItemStack selfCurrencyHead(Player player, CurrencyInfo currency, List<TopRanking.Entry> top) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(messages.format("<gradient:#FF4E00:#FFD700><bold>Sua Posição</bold></gradient>"));

        double myBal = economy.getBalance(player.getUniqueId(), currency.id());
        int myRank = ranking.getRankOf(currency.id(), player.getUniqueId());
        String rankText = myRank > 0 ? "&e#" + myRank : "&7Sem ranking";

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(messages.format(" &8▪ &7Posição: " + rankText));
        lore.add(messages.format(" &8▪ &7Saldo: &a" + MoneyFormat.format(myBal) + " " + currency.display()));

        if (myRank == 1) {
            lore.add(messages.format(" &8▪ &6👑 Você é o líder!"));
        } else if (myRank > 1 && myRank <= top.size()) {
            double ahead = top.get(myRank - 2).amount() - myBal;
            if (ahead > 0) {
                lore.add(messages.format(" &8▪ &7P/ subir p/ #" + (myRank - 1) + ": &e+" + MoneyFormat.format(ahead)));
            }
        } else if (top.size() >= TopRanking.SIZE) {
            double tenth = top.get(TopRanking.SIZE - 1).amount() - myBal;
            if (tenth > 0) {
                lore.add(messages.format(" &8▪ &7P/ entrar no Top 10: &e+" + MoneyFormat.format(tenth)));
            }
        }

        lore.add(Component.empty());
        lore.add(messages.format("&7Resumo da Carteira:"));
        for (CurrencyInfo cur : registry.all()) {
            double bal = economy.getBalance(player.getUniqueId(), cur.id());
            int r = ranking.getRankOf(cur.id(), player.getUniqueId());
            lore.add(messages.format(" &8▪ &f" + cur.display() + "&7: &a" + MoneyFormat.format(bal) + (r > 0 ? " &8(&e#" + r + "&8)" : "")));
        }

        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private ItemStack selfExternalHead(Player player, ExternalTopProvider provider, List<ExternalTopProvider.TopEntry> top) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(messages.format("<gradient:#FF4E00:#FFD700><bold>Sua Posição</bold></gradient>"));

        long myScore = provider.getScore(player.getUniqueId());
        int myRank = provider.getRank(player.getUniqueId());
        String rankText = myRank > 0 ? "&e#" + myRank : "&7Sem ranking";

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(messages.format(" &8▪ &7Posição: " + rankText));
        lore.add(messages.format(" &8▪ &7Total: &a" + MoneyFormat.format(myScore) + " &7" + provider.unitLabel()));

        if (myRank == 1) {
            lore.add(messages.format(" &8▪ &6👑 Você é o líder!"));
        } else if (myRank > 1 && myRank <= top.size()) {
            long ahead = top.get(myRank - 2).score() - myScore;
            if (ahead > 0) {
                lore.add(messages.format(" &8▪ &7P/ subir p/ #" + (myRank - 1) + ": &e+" + MoneyFormat.format(ahead)));
            }
        } else if (top.size() >= TopRanking.SIZE) {
            long tenth = top.get(TopRanking.SIZE - 1).score() - myScore;
            if (tenth > 0) {
                lore.add(messages.format(" &8▪ &7P/ entrar no Top 10: &e+" + MoneyFormat.format(tenth)));
            }
        }

        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;

        int slot = event.getSlot();

        if (slot == CLOSE_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.8f);
            player.closeInventory();
            return;
        }

        if (slot == REFRESH_SLOT) {
            ranking.refresh();
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
            if (!holder.activeExternal) {
                CurrencyInfo cur = registry.get(holder.activeId);
                if (cur != null) openCurrency(player, cur);
            } else {
                ExternalTopProvider ext = findExternalProvider(holder.activeId);
                if (ext != null) openExternal(player, ext);
            }
            return;
        }

        Tab clicked = holder.tabSlots.get(slot);
        if (clicked != null) {
            boolean sameTab = (clicked instanceof ExternalTab) == holder.activeExternal
                    && clicked.id().equalsIgnoreCase(holder.activeId);
            if (!sameTab) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                openTab(player, clicked);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private List<Tab> collectTabs() {
        List<Tab> tabs = new ArrayList<>();
        for (CurrencyInfo cur : registry.all()) {
            tabs.add(new CurrencyTab(cur));
        }
        for (ExternalTopProvider ext : getExternalProviders()) {
            tabs.add(new ExternalTab(ext));
        }
        return tabs;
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
        for (ExternalTopProvider provider : getExternalProviders()) {
            if (provider.id().equalsIgnoreCase(id)) return provider;
        }
        return null;
    }

    private int[] pickTabSlots(int count) {
        int safe = Math.min(count, 9);
        return switch (safe) {
            case 0 -> new int[0];
            case 1 -> new int[]{4};
            case 2 -> new int[]{3, 5};
            case 3 -> new int[]{2, 4, 6};
            case 4 -> new int[]{1, 3, 5, 7};
            case 5 -> new int[]{2, 3, 4, 5, 6};
            case 6 -> new int[]{1, 2, 3, 5, 6, 7};
            case 7 -> new int[]{1, 2, 3, 4, 5, 6, 7};
            case 8 -> new int[]{0, 1, 2, 3, 5, 6, 7, 8};
            default -> new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8};
        };
    }

    private ItemStack simpleItem(Material material, Component name, List<Component> lore, boolean glow) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        if (!lore.isEmpty()) {
            meta.lore(lore);
        }
        if (glow) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private String positionTitle(int pos, String playerName) {
        return switch (pos) {
            case 1 -> "<gradient:#FFD700:#FF8C00><bold>1º Lugar</bold></gradient> &8• &f" + playerName;
            case 2 -> "<gradient:#E0E0E0:#A8A8A8><bold>2º Lugar</bold></gradient> &8• &f" + playerName;
            case 3 -> "<gradient:#CD7F32:#FFAA00><bold>3º Lugar</bold></gradient> &8• &f" + playerName;
            default -> "&e" + pos + "º Lugar &8• &f" + playerName;
        };
    }
}
