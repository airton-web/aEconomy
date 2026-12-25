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

Amounts accept suffixes, like `1500`, `1.5k`, `2M` or `3B`.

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
