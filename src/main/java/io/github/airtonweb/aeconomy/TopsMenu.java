package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TopsMenu implements Listener {

    private static final int MAIN_SIZE = 27;
    private static final int DETAIL_SIZE = 45;
    private static final int[] POSITION_SLOTS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};
    private static final int REFRESH_SLOT = 36;
    private static final int SELF_SLOT = 40;
    private static final int BACK_SLOT = 44;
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
        private final Map<Integer, String> currencySlots = new HashMap<>();
        private Inventory inventory;

        private MenuHolder(String currencyId) {
            this.currencyId = currencyId;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void openMain(Player player) {
        MenuHolder holder = new MenuHolder(null);
        Inventory inventory = Bukkit.createInventory(holder, MAIN_SIZE, messages.get("menu.main-title"));
        holder.inventory = inventory;

        fill(inventory);

        List<CurrencyInfo> currencies = new ArrayList<>(registry.all());
        int count = Math.min(currencies.size(), 9);
        int start = 9 + (9 - count) / 2;

        for (int i = 0; i < count; i++) {
            CurrencyInfo currency = currencies.get(i);
            int slot = start + i;
            inventory.setItem(slot, currencyItem(player, currency));
            holder.currencySlots.put(slot, currency.id());
        }

        player.openInventory(inventory);
    }

    public void openCurrency(Player player, CurrencyInfo currency) {
        MenuHolder holder = new MenuHolder(currency.id());
        Inventory inventory = Bukkit.createInventory(
                holder,
                DETAIL_SIZE,
                messages.get("menu.currency-title", "size", String.valueOf(TopRanking.SIZE), "currency", currency.display())
        );
        holder.inventory = inventory;

        fill(inventory);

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

        inventory.setItem(REFRESH_SLOT, item(
                Material.SUNFLOWER,
                messages.get("menu.refresh-name"),
                List.of(messages.get("menu.refresh-lore"))
        ));
        inventory.setItem(SELF_SLOT, selfHead(player, currency));
        inventory.setItem(BACK_SLOT, item(
                Material.ARROW,
                messages.get("menu.back-name"),
                List.of(messages.get("menu.back-lore"))
        ));

        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;

        int slot = event.getSlot();

        if (holder.currencyId == null) {
            String id = holder.currencySlots.get(slot);
            if (id == null) return;
            CurrencyInfo currency = registry.get(id);
            if (currency != null) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                openCurrency(player, currency);
            }
        } else if (slot == BACK_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f);
            openMain(player);
        } else if (slot == REFRESH_SLOT) {
            CurrencyInfo currency = registry.get(holder.currencyId);
            if (currency != null) {
                ranking.refresh();
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
                openCurrency(player, currency);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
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

    private void fill(Inventory inventory) {
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }
    }

    private String positionTag(int position) {
        return switch (position) {
            case 1 -> "<gradient:#F7971E:#FFD200>#1</gradient>";
            case 2 -> "<gradient:#D7D2CC:#304352>#2</gradient>";
            case 3 -> "<gradient:#D1913C:#B06AB3>#3</gradient>";
            default -> "&e#" + position;
        };
    }
}
