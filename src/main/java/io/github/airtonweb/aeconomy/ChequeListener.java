package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class ChequeListener implements Listener {

    private final EconomyManager economy;
    private final CurrencyRegistry registry;
    private final ChequeItems items;
    private final Messages messages;

    public ChequeListener(EconomyManager economy, CurrencyRegistry registry, ChequeItems items, Messages messages) {
        this.economy = economy;
        this.registry = registry;
        this.items = items;
        this.messages = messages;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        String chequeId = items.readId(item);
        if (chequeId == null) return;

        event.setCancelled(true);

        Player player = event.getPlayer();
        RedeemResult result = economy.redeemCheque(chequeId, player.getUniqueId());

        if (result.status() == RedeemStatus.OK) {
            removeOne(player, item);
            CurrencyInfo currency = registry.get(result.currency());
            String shown = MoneyFormat.format(result.amount());
            double balance = economy.getBalance(player.getUniqueId(), result.currency());

            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
            player.sendActionBar(messages.format(
                    "<gradient:#56AB2F:#A8E063>+" + shown + "</gradient> " + currency.display()));
            messages.send(player, "cheque.redeemed",
                    "amount", shown,
                    "currency", currency.display(),
                    "balance", MoneyFormat.format(balance));

        } else if (result.status() == RedeemStatus.ALREADY_REDEEMED) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            messages.send(player, "cheque.already-redeemed");
        } else if (result.status() == RedeemStatus.INVALID) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            messages.send(player, "cheque.invalid");
        } else if (result.status() == RedeemStatus.UNKNOWN_CURRENCY) {
            messages.send(player, "cheque.unknown-currency");
        } else {
            messages.send(player, "cheque.redeem-error");
        }
    }

    private void removeOne(Player player, ItemStack item) {
        int amount = item.getAmount();
        if (amount <= 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            item.setAmount(amount - 1);
        }
    }
}
