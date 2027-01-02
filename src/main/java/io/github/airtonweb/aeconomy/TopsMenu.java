package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.ExternalTopProvider;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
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

    private static final int MAIN_SIZE = 45;
    private static final int DETAIL_SIZE = 45;
    // Pódio estilizado: #1 no topo central (13), #2 e #3 abaixo (21, 23), #4-#10 na fileira inferior (28-34)
    private static final int[] POSITION_SLOTS = {13, 21, 23, 28, 29, 30, 31, 32, 33, 34};
    private static final int[] CURRENCY_ROW = {11, 13, 15, 10, 12, 14, 16};
    private static final int[] EXTERNAL_ROW = {29, 31, 33, 28, 30, 32, 34};
    private static final int MAIN_PROFILE_SLOT = 4;
    private static final int REFRESH_SLOT = 38;
    private static final int SELF_SLOT = 40;
    private static final int BACK_SLOT = 42;
    private static final int PREVIEW_SIZE = 3;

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

    private static class MenuHolder implements InventoryHolder {
        private final String currencyId;
        private final String externalId;
        private final Map<Integer, String> currencySlots = new HashMap<>();
        private final Map<Integer, String> externalSlots = new HashMap<>();
        private Inventory inventory;

        private MenuHolder(String currencyId, String externalId) {
            this.currencyId = currencyId;
            this.externalId = externalId;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void openMain(Player player) {
        MenuHolder holder = new MenuHolder(null, null);
        Inventory inventory = Bukkit.createInventory(holder, MAIN_SIZE, messages.get("menu.main-title"));
        holder.inventory = inventory;

        fillStyled(inventory, 5);

        // Slot 4: Resumo da carteira do jogador (estilo scoreboard)
        inventory.setItem(MAIN_PROFILE_SLOT, buildWalletSummaryHead(player));

        List<CurrencyInfo> currencies = new ArrayList<>(registry.all());
        List<ExternalTopProvider> externals = getExternalProviders();

        // Linha 2: Moedas do aEconomy (Coins, Tokens, Cash...)
        int[] curSlots = pickCenteredSlots(10, currencies.size(), CURRENCY_ROW);
        for (int i = 0; i < curSlots.length; i++) {
            CurrencyInfo currency = currencies.get(i);
            inventory.setItem(curSlots[i], currencyItem(player, currency));
            holder.currencySlots.put(curSlots[i], currency.id());
        }

        // Linha 4: Rankings Extras (Farm, Lenhas, Tempo Online...)
        int[] extSlots = pickCenteredSlots(28, externals.size(), EXTERNAL_ROW);
        for (int i = 0; i < extSlots.length; i++) {
            ExternalTopProvider provider = externals.get(i);
            inventory.setItem(extSlots[i], externalItem(player, provider));
            holder.externalSlots.put(extSlots[i], provider.id());
        }

        player.openInventory(inventory);
    }

    private int[] pickCenteredSlots(int rowStart, int count, int[] presets) {
        int safe = Math.min(count, 7);
        if (safe <= 0) return new int[0];
        if (safe == 1) return new int[]{rowStart + 3};
        if (safe == 2) return new int[]{rowStart + 2, rowStart + 4};
        if (safe == 3) return new int[]{presets[0], presets[1], presets[2]};
        int[] out = new int[safe];
        int start = rowStart + (7 - safe) / 2;
        for (int i = 0; i < safe; i++) out[i] = start + i;
        return out;
    }

    private ItemStack buildWalletSummaryHead(Player player) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(messages.format("<gradient:#FF4E00:#FFD700><bold>Sua Carteira</bold></gradient>"));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        for (CurrencyInfo cur : registry.all()) {
            double bal = economy.getBalance(player.getUniqueId(), cur.id());
            int rank = ranking.getRankOf(cur.id(), player.getUniqueId());
            String rankSuffix = rank > 0 ? " &8(&e#" + rank + "&8)" : "";
            lore.add(messages.format(" &8▪ &f" + cur.display() + "&7: &a" + MoneyFormat.format(bal) + rankSuffix));
        }
        lore.add(Component.empty());
        lore.add(messages.format("&7Clique em qualquer categoria abaixo"));
        lore.add(messages.format("&7para ver o Top 10 completo!"));
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    public void openCurrency(Player player, CurrencyInfo currency) {
        MenuHolder holder = new MenuHolder(currency.id(), null);
        Inventory inventory = Bukkit.createInventory(
                holder,
                DETAIL_SIZE,
                messages.get("menu.currency-title", "size", String.valueOf(TopRanking.SIZE), "currency", currency.display())
        );
        holder.inventory = inventory;

        fillStyled(inventory, 5);

        List<TopRanking.Entry> top = ranking.getTop(currency.id());
        double topSum = 0;
        for (TopRanking.Entry e : top) topSum += e.amount();

        for (int i = 0; i < POSITION_SLOTS.length; i++) {
            if (i < top.size()) {
                inventory.setItem(POSITION_SLOTS[i], head(top.get(i), i + 1, currency, topSum));
            } else {
                inventory.setItem(POSITION_SLOTS[i], item(
                        Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        messages.get("menu.empty-slot", "pos", String.valueOf(i + 1)),
                        List.of()
                ));
            }
        }

        addFooterButtons(inventory, selfHead(player, currency));
        player.openInventory(inventory);
    }

    public void openExternal(Player player, ExternalTopProvider provider) {
        MenuHolder holder = new MenuHolder(null, provider.id());
        Inventory inventory = Bukkit.createInventory(
                holder,
                DETAIL_SIZE,
                messages.get("menu.currency-title", "size", String.valueOf(TopRanking.SIZE), "currency", provider.displayName())
        );
        holder.inventory = inventory;

        fillStyled(inventory, 5);

        List<ExternalTopProvider.TopEntry> top = provider.getTop(TopRanking.SIZE);
        long topSum = 0;
        for (ExternalTopProvider.TopEntry e : top) topSum += e.score();

        for (int i = 0; i < POSITION_SLOTS.length; i++) {
            if (i < top.size()) {
                inventory.setItem(POSITION_SLOTS[i], externalHead(top.get(i), i + 1, provider, topSum));
            } else {
                inventory.setItem(POSITION_SLOTS[i], item(
                        Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        messages.get("menu.empty-slot", "pos", String.valueOf(i + 1)),
                        List.of()
                ));
            }
        }

        addFooterButtons(inventory, externalSelfHead(player, provider));
        player.openInventory(inventory);
    }

    private void addFooterButtons(Inventory inventory, ItemStack selfItem) {
        inventory.setItem(REFRESH_SLOT, item(
                Material.SUNFLOWER,
                messages.get("menu.refresh-name"),
                List.of(messages.get("menu.refresh-lore"))
        ));
        inventory.setItem(SELF_SLOT, selfItem);
        inventory.setItem(BACK_SLOT, item(
                Material.ARROW,
                messages.get("menu.back-name"),
                List.of(messages.get("menu.back-lore"))
        ));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;

        int slot = event.getSlot();

        if (holder.currencyId == null && holder.externalId == null) {
            String currencyId = holder.currencySlots.get(slot);
            if (currencyId != null) {
                CurrencyInfo currency = registry.get(currencyId);
                if (currency != null) {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                    openCurrency(player, currency);
                }
                return;
            }
            String externalId = holder.externalSlots.get(slot);
            if (externalId != null) {
                ExternalTopProvider provider = findExternalProvider(externalId);
                if (provider != null) {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                    openExternal(player, provider);
                }
            }
        } else if (slot == BACK_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f);
            openMain(player);
        } else if (slot == REFRESH_SLOT) {
            if (holder.currencyId != null) {
                CurrencyInfo currency = registry.get(holder.currencyId);
                if (currency != null) {
                    ranking.refresh();
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
                    openCurrency(player, currency);
                }
            } else if (holder.externalId != null) {
                ExternalTopProvider provider = findExternalProvider(holder.externalId);
                if (provider != null) {
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
                    openExternal(player, provider);
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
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

    private ItemStack currencyItem(Player player, CurrencyInfo currency) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());

        List<TopRanking.Entry> top = ranking.getTop(currency.id());
        if (top.isEmpty()) {
            lore.add(messages.get("menu.empty-ranking"));
        } else {
            int shown = Math.min(PREVIEW_SIZE, top.size());
            for (int i = 0; i < shown; i++) {
                TopRanking.Entry entry = top.get(i);
                lore.add(messages.get("menu.preview-entry",
                        "pos_tag", positionTag(i + 1),
                        "player", entry.name(),
                        "amount", MoneyFormat.format(entry.amount())));
            }
        }

        double myBalance = economy.getBalance(player.getUniqueId(), currency.id());
        int myRank = ranking.getRankOf(currency.id(), player.getUniqueId());
        lore.add(Component.empty());
        lore.add(messages.get("menu.your-balance", "amount", MoneyFormat.format(myBalance)));
        lore.add(messages.get("menu.your-rank", "rank", myRank > 0 ? "#" + myRank : "-"));
        lore.add(Component.empty());
        lore.add(messages.get("menu.click-to-open", "size", String.valueOf(TopRanking.SIZE)));

        return item(currency.icon(), messages.format(currency.display()), lore);
    }

    private ItemStack externalItem(Player player, ExternalTopProvider provider) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());

        List<ExternalTopProvider.TopEntry> top = provider.getTop(PREVIEW_SIZE);
        if (top.isEmpty()) {
            lore.add(messages.get("menu.empty-ranking"));
        } else {
            for (int i = 0; i < top.size(); i++) {
                ExternalTopProvider.TopEntry entry = top.get(i);
                lore.add(messages.get("menu.preview-entry",
                        "pos_tag", positionTag(i + 1),
                        "player", entry.name(),
                        "amount", MoneyFormat.format(entry.score())));
            }
        }

        long myScore = provider.getScore(player.getUniqueId());
        int myRank = provider.getRank(player.getUniqueId());
        lore.add(Component.empty());
        lore.add(messages.get("menu.your-score",
                "amount", MoneyFormat.format(myScore),
                "unit", provider.unitLabel()));
        lore.add(messages.get("menu.your-rank", "rank", myRank > 0 ? "#" + myRank : "-"));
        lore.add(Component.empty());
        lore.add(messages.get("menu.click-to-open", "size", String.valueOf(TopRanking.SIZE)));

        return item(provider.icon(), messages.format(provider.displayName()), lore);
    }

    private ItemStack head(TopRanking.Entry entry, int position, CurrencyInfo currency, double topSum) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));
        meta.displayName(messages.get("menu.head-name",
                "pos_tag", positionTag(position),
                "player", entry.name()));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(messages.get("menu.head-balance",
                "amount", MoneyFormat.format(entry.amount()),
                "currency", currency.display()));
        if (topSum > 0) {
            int pct = (int) Math.round((entry.amount() / topSum) * 100.0);
            lore.add(messages.get("menu.head-share",
                    "size", String.valueOf(TopRanking.SIZE),
                    "percent", String.valueOf(pct)));
        }
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    private ItemStack externalHead(ExternalTopProvider.TopEntry entry, int position,
                                   ExternalTopProvider provider, long topSum) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));
        meta.displayName(messages.get("menu.head-name",
                "pos_tag", positionTag(position),
                "player", entry.name()));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(messages.get("menu.head-score",
                "amount", MoneyFormat.format(entry.score()),
                "unit", provider.unitLabel()));
        if (topSum > 0) {
            int pct = (int) Math.round((entry.score() / (double) topSum) * 100.0);
            lore.add(messages.get("menu.head-share",
                    "size", String.valueOf(TopRanking.SIZE),
                    "percent", String.valueOf(pct)));
        }
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    private ItemStack selfHead(Player player, CurrencyInfo currency) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(messages.get("menu.self-title"));

        double balance = economy.getBalance(player.getUniqueId(), currency.id());
        int rank = ranking.getRankOf(currency.id(), player.getUniqueId());
        String rankText = rank > 0 ? "#" + rank : messages.raw("menu.no-rank");
        meta.lore(List.of(
                Component.empty(),
                messages.get("menu.self-balance", "amount", MoneyFormat.format(balance), "currency", currency.display()),
                messages.get("menu.self-rank", "rank", rankText)
        ));

        item.setItemMeta(meta);
        return item;
    }

    private ItemStack externalSelfHead(Player player, ExternalTopProvider provider) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(messages.get("menu.self-title"));

        long score = provider.getScore(player.getUniqueId());
        int rank = provider.getRank(player.getUniqueId());
        String rankText = rank > 0 ? "#" + rank : messages.raw("menu.no-rank");
        meta.lore(List.of(
                Component.empty(),
                messages.get("menu.self-score", "amount", MoneyFormat.format(score), "unit", provider.unitLabel()),
                messages.get("menu.self-rank", "rank", rankText)
        ));

        item.setItemMeta(meta);
        return item;
    }

    private ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        if (!lore.isEmpty()) {
            meta.lore(lore);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private void fillStyled(Inventory inventory, int rows) {
        ItemStack border = item(Material.BLACK_STAINED_GLASS_PANE, Component.empty(), List.of());
        ItemStack inner = item(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of());
        int size = rows * 9;
        for (int slot = 0; slot < size; slot++) {
            int r = slot / 9, c = slot % 9;
            inventory.setItem(slot, (r == 0 || r == rows - 1 || c == 0 || c == 8) ? border : inner);
        }
    }

    private String positionTag(int position) {
        return switch (position) {
            case 1 -> "<gradient:#FF4E00:#FFD700><bold>★ #1</bold></gradient>";
            case 2 -> "<gradient:#D7D2CC:#FFFFFF><bold>◆ #2</bold></gradient>";
            case 3 -> "<gradient:#D1913C:#FFAA00><bold>◆ #3</bold></gradient>";
            default -> "&e#" + position;
        };
    }
}
