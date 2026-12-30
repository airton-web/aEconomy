package io.github.airtonweb.aeconomy;

// Os resultados possíveis ao tentar resgatar um cheque
public enum RedeemStatus {
    OK,                 // resgatado com sucesso
    INVALID,            // o cheque não existe no banco (item falso)
    ALREADY_REDEEMED,   // o cheque já foi usado
    UNKNOWN_CURRENCY,   // a moeda do cheque não existe mais no config.yml
    ERROR               // erro no banco de dados
}
