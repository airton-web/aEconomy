package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

// Cria e lê o ITEM do cheque.
// O item só guarda o CÓDIGO do cheque. O valor e a moeda de verdade ficam no banco.
public class ChequeItems {

    private final NamespacedKey idKey;
    private final Messages messages;

    public ChequeItems(Plugin plugin, Messages messages) {
        this.idKey = new NamespacedKey(plugin, "cheque_id");
        this.messages = messages;
    }

    public ItemStack create(String chequeId, CurrencyInfo currency, double amount, String creatorName) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        String shown = MoneyFormat.format(amount);

        meta.displayName(messages.format(
                "<gradient:#F7971E:#FFD200>Cheque</gradient> &8» <gradient:#56AB2F:#A8E063>" + shown + "</gradient> " + currency.display()
        ));
        meta.lore(List.of(
                messages.format(""),
                messages.format("&7Valor: &a" + shown + " " + currency.display()),
                messages.format("&7Emitido por: &f" + creatorName),
                messages.format("&7Código: &8" + chequeId.substring(0, 8)),
                messages.format(""),
                messages.format("&eBotão direito para resgatar.")
        ));
        meta.addEnchant(Enchantment.SHARPNESS, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, chequeId);

        item.setItemMeta(meta);
        return item;
    }

    public String readId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }
}
