# aEconomy

A multi-currency economy plugin for Paper servers, with a public API for other plugins
(like [aSell](https://github.com/airton-web/aSell)).

> 🚧 Work in progress, created by [airton-web](https://github.com/airton-web)
> as part of my journey learning Java plugin development.

## Features

- Multiple currencies defined in `config.yml` (name, color, icon, transferable or not)
- Balances saved in a SQLite database
- Player-to-player transfers that are all-or-nothing (database transaction)
- Admin commands to give, remove and set balances
- Top 10 ranking per currency, refreshed every 5 minutes
- `/tops` opens an inventory menu: one item per currency, click to see the top 10 with player heads
- Cheques: physical paper items worth a currency amount. Players create them from their own balance; admins can give free ones, including a percentage of the top 10 total
- Short value format: `1.5K`, `2M`, `3B` ... up to `N` (10^30), for display and input
- PlaceholderAPI support (works with TAB scoreboards)
- A small API (`Economy`) that other plugins can use through Bukkit's `ServicesManager`

## Requirements

- Paper 1.21.x and Java 21
- [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) (optional)

## Configuration

Currencies are defined in `plugins/aEconomy/config.yml`:

```yaml
currencies:
  coins:
    name: "Coins"
    color: "&a"
    transferable: true
    icon: "GOLD_INGOT"
```

The first currency is the main one. To add a new currency, just add a new block and restart.

## Commands

| Command | Description | Permission |
|---|---|---|
| `/saldo` | Show all your balances | - |
| `/saldo <currency>` | Show one balance | - |
| `/saldo enviar <player> <currency> <amount>` | Send money to another player | `aeconomy.enviar` |
| `/saldo dar <player> <currency> <amount>` | Give money | `aeconomy.admin` |
| `/saldo remover <player> <currency> <amount>` | Remove money | `aeconomy.admin` |
| `/saldo setar <player> <currency> <amount>` | Set a balance | `aeconomy.admin` |
| `/moneytop [currency]` | Show the top 10 richest players in chat | - |
| `/tops` | Open the tops menu | - |
| `/cheque criar <currency> <amount>` | Create a cheque using your own balance | `aeconomy.cheque` |
| `/cheque dar <player> <currency> <amount>` | Give a free cheque. The amount can be `1B`, `2.5M` or a percentage like `15%` (of the sum of the top 10) | `aeconomy.admin` |

Amounts accept suffixes, like `1500`, `1.5k`, `2M` or `3B`.

## Cheques

A cheque is a paper item. Right-click it to redeem the money.

- The item only stores a unique code. The currency and the amount live in the database,
  so a forged or edited item is worthless.
- A cheque can only be redeemed once, even if the item was duplicated.
- Creating a cheque from your balance and redeeming it are single database transactions (all-or-nothing).
- Currencies with `transferable: false` cannot be turned into cheques by players.

## Placeholders

| Placeholder | Example |
|---|---|
| `%aeconomy_<currency>%` | `1500.00` |
| `%aeconomy_<currency>_short%` | `1.5K` |
| `%aeconomy_<currency>_short_<0-4>%` | `1.50K` (fixed decimals) |
| `%aeconomy_top_<currency>_<1-10>_name%` | Name of the player at that position |
| `%aeconomy_top_<currency>_<1-10>_value%` | Their balance, in short format |

## Using the API

```java
RegisteredServiceProvider<Economy> registration =
        getServer().getServicesManager().getRegistration(Economy.class);

if (registration != null) {
    Economy economy = registration.getProvider();
    economy.addBalance(player.getUniqueId(), "coins", 100);
}
```

Add `depend: [aEconomy]` to your `plugin.yml` so it loads first.

## Building

```
mvn clean package
```

The jar is created at `target/aEconomy.jar`.
