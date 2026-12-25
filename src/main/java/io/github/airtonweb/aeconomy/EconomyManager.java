package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

public class EconomyManager implements Economy {

    // moeda -> (jogador -> saldo): a "cópia rápida" na memória.
    // ConcurrentHashMap: seguro para ler de outras threads (como a do TAB).
    private final Map<String, Map<UUID, Double>> balances = new ConcurrentHashMap<>();

    private final Database database;
    private final CurrencyRegistry registry;
    private final Logger logger;

    public EconomyManager(Database database, CurrencyRegistry registry, Logger logger) {
        this.database = database;
        this.registry = registry;
        this.logger = logger;
    }

    // Chamado ao ligar o plugin: traz os saldos do banco para a memória
    public void load() throws SQLException {
        for (Map.Entry<String, Map<UUID, Double>> entry : database.loadAll().entrySet()) {
            balances.put(entry.getKey(), new ConcurrentHashMap<>(entry.getValue()));
        }
    }

    @Override
    public double getBalance(UUID playerId, String currency) {
        Map<UUID, Double> currencyBalances = balances.get(currency);
        if (currencyBalances == null) {
            return 0.0;   // ninguém tem saldo dessa moeda ainda
        }
        return currencyBalances.getOrDefault(playerId, 0.0);
    }

    @Override
    public void addBalance(UUID playerId, String currency, double amount) {
        if (!registry.exists(currency)) {
            logger.warning("addBalance ignorado: a moeda '" + currency + "' não existe no config.yml.");
            return;
        }

        Map<UUID, Double> currencyBalances =
                balances.computeIfAbsent(currency, key -> new ConcurrentHashMap<>());

        double newAmount = currencyBalances.getOrDefault(playerId, 0.0) + amount;
        currencyBalances.put(playerId, newAmount);

        // Grava no banco
        try {
            database.save(playerId, currency, newAmount);
        } catch (SQLException e) {
            logger.severe("Erro ao salvar o saldo de " + playerId + ": " + e.getMessage());
        }
    }

    @Override
    public boolean setBalance(UUID playerId, String currency, double amount) {
        if (!registry.exists(currency) || !isValid(amount)) {
            return false;
        }
        return store(playerId, currency, amount);
    }

    @Override
    public boolean removeBalance(UUID playerId, String currency, double amount) {
        if (!registry.exists(currency) || !isValid(amount) || amount == 0) {
            return false;
        }

        double current = getBalance(playerId, currency);
        if (current < amount) {
            return false;   // saldo insuficiente
        }
        return store(playerId, currency, current - amount);
    }

    @Override
    public boolean transfer(UUID from, UUID to, String currency, double amount) {
        // Moeda inexistente, valor inválido, zero, ou enviar para si mesmo: recusa
        if (!registry.exists(currency) || from.equals(to) || !isValid(amount) || amount == 0) {
            return false;
        }

        double fromBalance = getBalance(from, currency);
        if (fromBalance < amount) {
            return false;   // saldo insuficiente
        }

        double newFrom = fromBalance - amount;
        double newTo = getBalance(to, currency) + amount;

        // Grava os dois lados no banco, de uma vez (tudo ou nada)
        try {
            database.saveTransfer(currency, from, newFrom, to, newTo);
        } catch (SQLException e) {
            logger.severe("Erro na transferência de " + from + " para " + to + ": " + e.getMessage());
            return false;
        }

        // Só depois de gravar com sucesso, atualiza a memória
        Map<UUID, Double> currencyBalances =
                balances.computeIfAbsent(currency, key -> new ConcurrentHashMap<>());
        currencyBalances.put(from, newFrom);
        currencyBalances.put(to, newTo);
        return true;
    }

    // As moedas OFICIAIS (as do config.yml), na ordem do arquivo
    @Override
    public Set<String> getCurrencies() {
        // Devolve uma CÓPIA, para quem chama não mexer na lista por dentro
        return new LinkedHashSet<>(registry.ids());
    }

    // Todos os saldos de uma moeda (jogador -> saldo), em uma CÓPIA.
    // Usado pelo ranking. Não faz parte da API pública.
    public Map<UUID, Double> getAllBalances(String currency) {
        Map<UUID, Double> currencyBalances = balances.get(currency);
        if (currencyBalances == null) {
            return new HashMap<>();
        }
        return new HashMap<>(currencyBalances);
    }

    // Número válido: nem NaN, nem infinito, nem negativo
    private boolean isValid(double amount) {
        return !Double.isNaN(amount) && !Double.isInfinite(amount) && amount >= 0;
    }

    // Grava no banco PRIMEIRO; só altera a memória se deu certo
    private boolean store(UUID playerId, String currency, double newAmount) {
        try {
            database.save(playerId, currency, newAmount);
        } catch (SQLException e) {
            logger.severe("Erro ao salvar o saldo de " + playerId + ": " + e.getMessage());
            return false;
        }

        balances.computeIfAbsent(currency, key -> new ConcurrentHashMap<>()).put(playerId, newAmount);
        return true;
    }
}
