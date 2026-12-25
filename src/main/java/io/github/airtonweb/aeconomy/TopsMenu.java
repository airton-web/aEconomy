package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TopsMenu implements Listener {

    // Converte textos com códigos § (cores antigas) para o formato novo do Paper
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    // Menu principal: 3 linhas (3 x 9 slots)
    private static final int MAIN_SIZE = 27;

    // Tela de uma moeda: 4 linhas (4 x 9 slots)
    private static final int DETAIL_SIZE = 36;

    // Em qual slot fica cada posição do ranking (1º, 2º, ... 10º)
    private static final int[] POSITION_SLOTS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};

    // Onde fica o botão "Voltar"
    private static final int BACK_SLOT = 31;

    // Quantos jogadores aparecem na descrição de cada moeda no menu principal
    private static final int PREVIEW_SIZE = 3;

    private final TopRanking ranking;
    private final CurrencyRegistry registry;

    public TopsMenu(TopRanking ranking, CurrencyRegistry registry) {
        this.ranking = ranking;
        this.registry = registry;
    }

    // "Dono" do inventário: é assim que reconhecemos os NOSSOS menus.
    private static class MenuHolder implements InventoryHolder {

        // null = menu principal; senão, o ID da moeda que está sendo mostrada
        private final String currencyId;

        // Só no menu principal: slot -> ID da moeda que está ali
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

    // ---------------------------------------------------------------
    // Abrir os menus
    // ---------------------------------------------------------------

    // Menu principal: um item por moeda
    public void openMain(Player player) {
        MenuHolder holder = new MenuHolder(null);
        Inventory inventory = Bukkit.createInventory(holder, MAIN_SIZE, LEGACY.deserialize("§6§lTOPS"));
        holder.inventory = inventory;

        fill(inventory);

        List<CurrencyInfo> currencies = new ArrayList<>(registry.all());

        // Cabem 9 moedas na linha do meio. Centraliza as que houver.
        int count = Math.min(currencies.size(), 9);
        int start = 9 + (9 - count) / 2;

        for (int i = 0; i < count; i++) {
            CurrencyInfo currency = currencies.get(i);
            int slot = start + i;

            inventory.setItem(slot, currencyItem(currency));
            holder.currencySlots.put(slot, currency.id());
        }

        player.openInventory(inventory);
    }

    // Tela de uma moeda: o top 10 em cabeças
    public void openCurrency(Player player, CurrencyInfo currency) {
        MenuHolder holder = new MenuHolder(currency.id());
        Inventory inventory = Bukkit.createInventory(holder, DETAIL_SIZE,
                LEGACY.deserialize("§6§lTOP " + TopRanking.SIZE + " §8» " + currency.display()));
        holder.inventory = inventory;

        fill(inventory);

        List<TopRanking.Entry> top = ranking.getTop(currency.id());

        for (int i = 0; i < POSITION_SLOTS.length; i++) {
            if (i < top.size()) {
                inventory.setItem(POSITION_SLOTS[i], head(top.get(i), i + 1, currency));
            } else {
                // Posição sem ninguém
                inventory.setItem(POSITION_SLOTS[i],
                        item(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "§7" + (i + 1) + "º §8- vago", List.of()));
            }
        }

        inventory.setItem(BACK_SLOT,
                item(Material.ARROW, "§cVoltar", List.of("§7Voltar para a lista de moedas")));

        player.openInventory(inventory);
    }

    // ---------------------------------------------------------------
    // Eventos: o que fazer quando o jogador clica
    // ---------------------------------------------------------------

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        // Só nos interessa se o inventário aberto for um dos nossos menus.
        // (Se for, "holder" já fica pronto para usar logo abaixo.)
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }

        // Ninguém pode pegar, mover ou colocar itens nos menus
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        // Só vale o clique dentro do menu (não no inventário do jogador, embaixo)
        if (event.getClickedInventory() != event.getInventory()) {
            return;
        }

        int slot = event.getSlot();

        if (holder.currencyId == null) {
            // Menu principal: clicou em uma moeda?
            String id = holder.currencySlots.get(slot);
            if (id == null) {
                return;   // clicou no vidro
            }

            CurrencyInfo currency = registry.get(id);
            if (currency != null) {
                openCurrency(player, currency);
            }

        } else if (slot == BACK_SLOT) {
            // Tela de uma moeda: clicou em "Voltar"
            openMain(player);
        }
    }

    // Arrastar itens também é uma forma de mexer no menu: bloqueia
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    // ---------------------------------------------------------------
    // Montar os itens
    // ---------------------------------------------------------------

    // O item de uma moeda no menu principal
    private ItemStack currencyItem(CurrencyInfo currency) {
        List<String> lore = new ArrayList<>();
        lore.add("");

        List<TopRanking.Entry> top = ranking.getTop(currency.id());
        if (top.isEmpty()) {
            lore.add("§7Ninguém no ranking ainda.");
        } else {
            int shown = Math.min(PREVIEW_SIZE, top.size());
            for (int i = 0; i < shown; i++) {
                TopRanking.Entry entry = top.get(i);
                lore.add("§e" + (i + 1) + "º §f" + entry.name()
                        + " §7- §a" + MoneyFormat.format(entry.amount()));
            }
        }

        lore.add("");
        lore.add("§eClique para ver o top " + TopRanking.SIZE);

        return item(currency.icon(), currency.display(), lore);
    }

    // A cabeça de um jogador do ranking
    private ItemStack head(TopRanking.Entry entry, int position, CurrencyInfo currency) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();

        // Faz a cabeça mostrar a skin desse jogador
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));

        meta.displayName(noItalic(positionColor(position) + position + "º §f" + entry.name()));

        List<Component> lore = new ArrayList<>();
        lore.add(noItalic("§7Saldo: §a" + MoneyFormat.format(entry.amount()) + " " + currency.display()));
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    // Um item simples, com nome e descrição
    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(noItalic(name));

        if (!lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(noItalic(line));
            }
            meta.lore(lines);
        }

        item.setItemMeta(meta);
        return item;
    }

    // Preenche o inventário todo com vidro cinza (os itens reais vêm por cima)
    private void fill(Inventory inventory) {
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }
    }

    // Nomes de itens aparecem em itálico por padrão: isto tira o itálico
    private Component noItalic(String legacyText) {
        return LEGACY.deserialize(legacyText).decoration(TextDecoration.ITALIC, false);
    }

    // Cor do número da posição: ouro, prata, bronze e as demais
    private String positionColor(int position) {
        if (position == 1) {
            return "§6§l";
        }
        if (position == 2) {
            return "§7§l";
        }
        if (position == 3) {
            return "§c§l";
        }
        return "§e";
    }
}
