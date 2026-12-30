package io.github.airtonweb.aeconomy;

// O resultado de um resgate: o que aconteceu, e (se deu certo) qual moeda e quanto.
public record RedeemResult(RedeemStatus status, String currency, double amount) {

    // Atalho para os resultados de falha, que não têm moeda nem valor
    public static RedeemResult failure(RedeemStatus status) {
        return new RedeemResult(status, null, 0);
    }
}
