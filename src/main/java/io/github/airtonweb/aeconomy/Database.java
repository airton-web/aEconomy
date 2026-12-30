package io.github.airtonweb.aeconomy;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Database {

    // Um cheque como está guardado no banco
    public record ChequeRow(String id, String currency, double amount, boolean redeemed) {
    }

    // "Um trabalho que pode dar erro de SQL e devolve um resultado".
    // Serve para passar um bloco de código para o inTransaction (mais abaixo).
    @FunctionalInterface
    private interface SqlWork<T> {
        T run() throws SQLException;
    }

    private final String url;
    private Connection connection;

    public Database(File file) {
        this.url = "jdbc:sqlite:" + file.getAbsolutePath();
    }

    // Abre o banco e cria as tabelas, se ainda não existirem
    public synchronized void connect() throws SQLException {
        connection = DriverManager.getConnection(url);

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA busy_timeout=5000");

            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS balances ("
                            + "uuid TEXT NOT NULL, "
                            + "currency TEXT NOT NULL, "
                            + "amount REAL NOT NULL, "
                            + "PRIMARY KEY (uuid, currency))");

            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS cheques ("
                            + "id TEXT PRIMARY KEY, "
                            + "currency TEXT NOT NULL, "
                            + "amount REAL NOT NULL, "
                            + "creator TEXT NOT NULL, "
                            + "created_at INTEGER NOT NULL, "
                            + "redeemed INTEGER NOT NULL DEFAULT 0, "
                            + "redeemed_by TEXT, "
                            + "redeemed_at INTEGER)");
        }
    }

    // ---------------------------------------------------------------
    // Saldos
    // ---------------------------------------------------------------

    // Lê todos os saldos: moeda -> (jogador -> saldo)
    public synchronized Map<String, Map<UUID, Double>> loadAll() throws SQLException {
        Map<String, Map<UUID, Double>> result = new HashMap<>();

        String sql = "SELECT uuid, currency, amount FROM balances";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {

            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                String currency = rs.getString("currency");
                double amount = rs.getDouble("amount");

                result.computeIfAbsent(currency, key -> new HashMap<>()).put(uuid, amount);
            }
        }
        return result;
    }

    // Salva (ou atualiza) o saldo de um jogador em uma moeda
    public synchronized void save(UUID uuid, String currency, double amount) throws SQLException {
        upsert(uuid, currency, amount);
    }

    // Salva os saldos de DOIS jogadores numa única transação: tudo ou nada
    public synchronized void saveTransfer(String currency,
                                          UUID from, double fromAmount,
                                          UUID to, double toAmount) throws SQLException {
        inTransaction(() -> {
            upsert(from, currency, fromAmount);
            upsert(to, currency, toAmount);
            return null;
        });
    }

    // ---------------------------------------------------------------
    // Cheques
    // ---------------------------------------------------------------

    // Registra um cheque SEM mexer em saldo nenhum (cheque dado por um administrador)
    public synchronized void createCheque(String id, String currency, double amount, String creator)
            throws SQLException {
        insertCheque(id, currency, amount, creator);
    }

    // Registra o cheque E desconta o valor do saldo de quem o criou, tudo ou nada
    public synchronized void createChequeAndDebit(String id, String currency, double amount,
                                                  UUID owner, double ownerNewBalance) throws SQLException {
        inTransaction(() -> {
            insertCheque(id, currency, amount, owner.toString());
            upsert(owner, currency, ownerNewBalance);
            return null;
        });
    }

    // Procura um cheque pelo código. Devolve null se não existir.
    public synchronized ChequeRow findCheque(String id) throws SQLException {
        String sql = "SELECT currency, amount, redeemed FROM cheques WHERE id = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);

            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new ChequeRow(id, rs.getString("currency"), rs.getDouble("amount"),
                        rs.getInt("redeemed") == 1);
            }
        }
    }

    // Marca o cheque como resgatado E credita o saldo do jogador, tudo ou nada.
    // Devolve false se o cheque já tinha sido resgatado (ou não existe).
    public synchronized boolean redeemCheque(String id, UUID player, String currency,
                                             double playerNewBalance) throws SQLException {
        return inTransaction(() -> {
            // "AND redeemed = 0": só muda se AINDA não foi resgatado
            String sql = "UPDATE cheques SET redeemed = 1, redeemed_by = ?, redeemed_at = ? "
                    + "WHERE id = ? AND redeemed = 0";

            int changed;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, player.toString());
                statement.setLong(2, System.currentTimeMillis());
                statement.setString(3, id);
                changed = statement.executeUpdate();
            }

            if (changed == 0) {
                return false;   // já resgatado: não credita nada
            }

            upsert(player, currency, playerNewBalance);
            return true;
        });
    }

    // ---------------------------------------------------------------
    // Ajudantes internos
    // ---------------------------------------------------------------

    // Insere; se já existe, atualiza
    private void upsert(UUID uuid, String currency, double amount) throws SQLException {
        String sql = "INSERT INTO balances (uuid, currency, amount) VALUES (?, ?, ?) "
                + "ON CONFLICT(uuid, currency) DO UPDATE SET amount = excluded.amount";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, currency);
            statement.setDouble(3, amount);
            statement.executeUpdate();
        }
    }

    private void insertCheque(String id, String currency, double amount, String creator) throws SQLException {
        String sql = "INSERT INTO cheques (id, currency, amount, creator, created_at, redeemed) "
                + "VALUES (?, ?, ?, ?, ?, 0)";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            statement.setString(2, currency);
            statement.setDouble(3, amount);
            statement.setString(4, creator);
            statement.setLong(5, System.currentTimeMillis());
            statement.executeUpdate();
        }
    }

    // Executa um bloco de código numa TRANSAÇÃO: ou tudo dá certo (commit),
    // ou, se algo falhar, tudo é desfeito (rollback).
    private <T> T inTransaction(SqlWork<T> work) throws SQLException {
        boolean previousAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);   // agora nada vale até o commit()

        try {
            T result = work.run();
            connection.commit();           // confirma tudo de uma vez
            return result;
        } catch (SQLException | RuntimeException e) {
            connection.rollback();         // algo deu errado: desfaz tudo
            throw e;
        } finally {
            connection.setAutoCommit(previousAutoCommit);
        }
    }

    // Fecha a conexão
    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                // ao desligar, não há mais o que fazer com o erro
            }
        }
    }
}
