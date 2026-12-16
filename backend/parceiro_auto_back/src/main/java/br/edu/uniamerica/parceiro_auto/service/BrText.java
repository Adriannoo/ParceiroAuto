package br.edu.uniamerica.parceiro_auto.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

// Ajudantes puros para texto digitado pelo dono e linhas de extrato: sem acento, minusculo,
// e valor em reais escrito de varios jeitos (120, 120,50, 1.200,50, 1200.50, R$ -35,00).
public final class BrText {

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Set<String> NOISE = Set.of("pix", "ted", "doc", "compra", "pagamento", "pagto",
            "enviado", "enviada", "recebido", "recebida", "transferencia", "debito", "credito", "cartao", "boleto",
            "tarifa", "deb", "cred", "transf");
    private static final Pattern MONEY = Pattern.compile("^[+-]?(r\\$)?[+-]?\\d[\\d.,]*$");

    private BrText() {
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return ACCENTS.matcher(decomposed).replaceAll("").toLowerCase(Locale.ROOT).trim();
    }

    // Primeira palavra que diz o que foi o lancamento, sem acento: a chave para achar lancamentos
    // parecidos no historico. Pula palavras de extrato como "pix", "compra" e "enviado".
    public static String keyWord(String text) {
        for (String word : normalize(text).split("[^a-z0-9]+")) {
            if (word.length() >= 3 && !NOISE.contains(word) && !word.chars().allMatch(Character::isDigit)) {
                return word;
            }
        }
        return "";
    }

    public static Optional<BigDecimal> parseMoney(String raw) {
        String token = normalize(raw).replace(" ", "");
        if (!MONEY.matcher(token).matches()) {
            return Optional.empty();
        }
        boolean negative = token.contains("-");
        String digits = token.replace("r$", "").replace("+", "").replace("-", "");
        String plain;
        if (digits.contains(",")) {
            // Formato brasileiro: ponto separa milhar, virgula separa centavos.
            plain = digits.replace(".", "").replace(',', '.');
        } else {
            int dot = digits.lastIndexOf('.');
            boolean thousands = dot >= 0 && digits.length() - dot - 1 == 3;
            plain = thousands ? digits.replace(".", "") : digits;
        }
        if (plain.chars().filter(c -> c == '.').count() > 1 || plain.endsWith(".")) {
            return Optional.empty();
        }
        BigDecimal value = new BigDecimal(plain);
        return Optional.of(negative ? value.negate() : value);
    }
}
