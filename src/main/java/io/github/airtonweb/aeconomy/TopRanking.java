package io.github.airtonweb.aeconomy;

import org.bukkit.Bukkit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TopRanking {

    // Quantas posições o ranking tem
    public static final int SIZE = 10;

    // Uma linha do ranking: quem é, o nome e o valor.
    // (record = uma classe curta, só para guardar dados)
    public record Entry(UUID uuid, String name, double amount) {
    }

    private final EconomyManager economy;

    // A "foto" atual do ranking: moeda -> os primeiros colocados.
    // volatile: outras threads (como a do TAB) sempre enxergam a foto mais recente.
    private volatile Map<String, List<Entry>> snapshot = Map.of();

    // Nomes já descobertos (UUID -> nome), para não perguntar ao servidor toda vez.
    // Só é usado dentro do refresh(), que roda na thread principal.
    private final Map<UUID, String> nameCache = new HashMap<>();

    public TopRanking(EconomyManager economy) {
        this.economy = economy;
    }

    // Recalcula o ranking de TODAS as moedas. Roda na thread principal.
    public void refresh() {
        Map<String, List<Entry>> result = new HashMap<>();

        for (String currency : economy.getCurrencies()) {
            result.put(currency, buildTop(currency));
        }

        // Troca a foto antiga pela nova de uma vez só
        snapshot = result;
    }

    // Monta o top de uma moeda
    private List<Entry> buildTop(String currency) {
        List<Map.Entry<UUID, Double>> sorted =
                new ArrayList<>(economy.getAllBalances(currency).entrySet());

        // Do maior para o menor saldo
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        List<Entry> top = new ArrayList<>();
        for (Map.Entry<UUID, Double> row : sorted) {
            if (top.size() >= SIZE) {
                break;
            }
            if (row.getValue() <= 0) {
                continue;   // quem tem 0 não entra no ranking
            }
            top.add(new Entry(row.getKey(), resolveName(row.getKey()), row.getValue()));
        }

        return Collections.unmodifiableList(top);
    }

    // Descobre o nome do jogador pelo UUID (funciona para quem já entrou no servidor)
    private String resolveName(UUID uuid) {
        // 1) Já descobrimos antes? Usa o nome guardado.
        String cached = nameCache.get(uuid);
        if (cached != null) {
            return cached;
        }

        // 2) Pergunta ao servidor (só acontece uma vez por jogador)
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        if (name == null) {
            // Plano B: começo do UUID. Não guarda, para tentar de novo na próxima vez.
            return uuid.toString().substring(0, 8);
        }

        nameCache.put(uuid, name);
        return name;
    }

    // Soma dos saldos dos 10 primeiros, calculada AGORA.
    // (Não usa a "foto" do ranking, que pode ter até 5 minutos.)
    public double topSum(String currency) {
        List<Double> values = new ArrayList<>(economy.getAllBalances(currency).values());

        // Do maior para o menor
        values.sort(Collections.reverseOrder());

        double sum = 0;
        int count = Math.min(SIZE, values.size());
        for (int i = 0; i < count; i++) {
            if (values.get(i) <= 0) {
                break;   // daqui para a frente só há saldos zerados
            }
            sum += values.get(i);
        }
        return sum;
    }

    // Todo o top de uma moeda (lista vazia se não existir)
    public List<Entry> getTop(String currency) {
        return snapshot.getOrDefault(currency, List.of());
    }

    // Uma posição específica (1 a 10). Devolve null se não houver ninguém ali.
    public Entry getPosition(String currency, int position) {
        List<Entry> top = getTop(currency);
        if (position < 1 || position > top.size()) {
            return null;
        }
        return top.get(position - 1);
    }

    // Posição real do jogador em uma moeda (0 se saldo <= 0)
    public int getRankOf(String currency, UUID uuid) {
        double target = economy.getBalance(uuid, currency);
        if (target <= 0) {
            return 0;
        }
        int rank = 1;
        for (double value : economy.getAllBalances(currency).values()) {
            if (value > target) {
                rank++;
            }
        }
        return rank;
    }
}
