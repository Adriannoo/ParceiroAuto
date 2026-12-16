package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.QuickEntryDraftDTO;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Calculo puro do lancamento de uma linha: "gasolina 120 ontem itau" vira um rascunho.
// Valor, data, tipo, metodo e conta saem das palavras; o que faltar vem do historico
// (o que o dono lancou antes com a mesma palavra-chave).
public final class QuickEntry {

    private static final Pattern DATE = Pattern.compile("^(\\d{1,2})/(\\d{1,2})(?:/(\\d{2}|\\d{4}))?$");
    private static final Pattern DAY_NUMBER = Pattern.compile("^\\d{1,2}$");
    private static final Set<String> IN = Set.of("recebi", "recebido", "entrada", "venda", "vendi", "receita");
    private static final Set<String> OUT = Set.of("paguei", "pago", "saida", "gastei", "compra", "comprei");
    private static final Set<String> FILLERS = Set.of("no", "na", "de", "do", "da", "em", "com", "pelo", "pela", "r$");
    private static final Map<String, TransactionMethod> METHODS = Map.of(
            "pix", TransactionMethod.PIX,
            "cartao", TransactionMethod.CARTAO,
            "credito", TransactionMethod.CARTAO,
            "debito", TransactionMethod.CARTAO,
            "dinheiro", TransactionMethod.DINHEIRO);

    public record Account(Long id, String bankName, boolean defaultAccount) {}

    public record Past(String description, TransactionType type, Long categoryId, String categoryName,
                       Long accountId, TransactionMethod method) {}

    private QuickEntry() {
    }

    public static QuickEntryDraftDTO parse(String text, LocalDate today, List<Account> accounts, List<Past> history) {
        String[] tokens = text.trim().split("\\s+");
        List<String> rest = new ArrayList<>();
        BigDecimal value = null;
        LocalDate date = null;
        TransactionType type = null;
        TransactionMethod method = null;
        Account account = null;

        for (int i = 0; i < tokens.length; i++) {
            String raw = tokens[i];
            String word = BrText.normalize(raw);
            Optional<LocalDate> namedDate = namedDate(word, today);
            if (date == null && namedDate.isPresent()) {
                date = namedDate.get();
            } else if (date == null && word.equals("dia") && i + 1 < tokens.length
                    && dayOfMonth(tokens[i + 1], today).isPresent()) {
                date = dayOfMonth(tokens[++i], today).get();
            } else if (date == null && slashDate(word, today).isPresent()) {
                date = slashDate(word, today).get();
            } else if (value == null && BrText.parseMoney(word).isPresent()) {
                BigDecimal parsed = BrText.parseMoney(word).get();
                value = parsed.abs();
                type = signedType(word, type);
            } else if (type == null && (IN.contains(word) || OUT.contains(word))) {
                type = IN.contains(word) ? TransactionType.ENTRADA : TransactionType.SAIDA;
            } else if (method == null && METHODS.containsKey(word)) {
                method = METHODS.get(word);
            } else if (account == null && accountByWord(word, accounts).isPresent()) {
                account = accountByWord(word, accounts).get();
            } else {
                rest.add(raw);
            }
        }

        String description = description(rest);
        Optional<Past> past = suggest(description, history);
        TransactionType finalType = type != null ? type : past.map(Past::type).orElse(TransactionType.SAIDA);
        Optional<Past> sameType = past.filter(p -> p.type() == finalType);
        Account finalAccount = account != null ? account : sameType
                .flatMap(p -> accounts.stream().filter(a -> a.id().equals(p.accountId())).findFirst())
                .orElseGet(() -> defaultAccount(accounts));
        TransactionMethod finalMethod = method != null ? method : sameType.map(Past::method).orElse(TransactionMethod.PIX);

        List<String> missing = new ArrayList<>();
        if (value == null) {
            missing.add("valor");
        }
        if (description.isEmpty()) {
            missing.add("descricao");
        }
        if (sameType.isEmpty()) {
            missing.add("categoria");
        }
        if (finalAccount == null) {
            missing.add("conta");
        }
        return new QuickEntryDraftDTO(description.isEmpty() ? null : description, value,
                date == null ? today : date, finalType, finalMethod,
                finalAccount == null ? null : finalAccount.id(), finalAccount == null ? null : finalAccount.bankName(),
                sameType.map(Past::categoryId).orElse(null), sameType.map(Past::categoryName).orElse(null),
                missing);
    }

    // O lancamento mais comum do historico com a mesma palavra-chave; empate fica com o mais recente.
    // O historico vem do mais recente para o mais antigo.
    public static Optional<Past> suggest(String description, List<Past> history) {
        String key = BrText.keyWord(description);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        Map<String, List<Past>> groups = new LinkedHashMap<>();
        history.stream()
                .filter(p -> BrText.keyWord(p.description()).equals(key))
                .forEach(p -> groups.computeIfAbsent(p.categoryId() + "|" + p.type(), k -> new ArrayList<>()).add(p));
        return groups.values().stream()
                .max(Comparator.comparingInt(List::size))
                .map(List::getFirst);
    }

    private static Optional<LocalDate> namedDate(String word, LocalDate today) {
        return switch (word) {
            case "hoje" -> Optional.of(today);
            case "ontem" -> Optional.of(today.minusDays(1));
            case "anteontem" -> Optional.of(today.minusDays(2));
            default -> Optional.empty();
        };
    }

    private static Optional<LocalDate> dayOfMonth(String raw, LocalDate today) {
        if (!DAY_NUMBER.matcher(raw).matches()) {
            return Optional.empty();
        }
        int day = Integer.parseInt(raw);
        return day >= 1 && day <= today.lengthOfMonth() ? Optional.of(today.withDayOfMonth(day)) : Optional.empty();
    }

    private static Optional<LocalDate> slashDate(String word, LocalDate today) {
        Matcher m = DATE.matcher(word);
        if (!m.matches()) {
            return Optional.empty();
        }
        int year = m.group(3) == null ? today.getYear()
                : m.group(3).length() == 2 ? 2000 + Integer.parseInt(m.group(3)) : Integer.parseInt(m.group(3));
        try {
            return Optional.of(LocalDate.of(year, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))));
        } catch (java.time.DateTimeException e) {
            return Optional.empty();
        }
    }

    private static TransactionType signedType(String word, TransactionType current) {
        if (word.startsWith("+")) {
            return TransactionType.ENTRADA;
        }
        if (word.startsWith("-")) {
            return TransactionType.SAIDA;
        }
        return current;
    }

    private static Optional<Account> accountByWord(String word, List<Account> accounts) {
        if (word.length() < 3) {
            return Optional.empty();
        }
        return accounts.stream()
                .filter(a -> Arrays.asList(BrText.normalize(a.bankName()).split("\\s+")).contains(word))
                .findFirst();
    }

    private static Account defaultAccount(List<Account> accounts) {
        return accounts.stream().filter(Account::defaultAccount).findFirst()
                .orElse(accounts.isEmpty() ? null : accounts.getFirst());
    }

    // Junta o que sobrou, sem preposicoes soltas nas pontas, com a primeira letra maiuscula.
    private static String description(List<String> words) {
        List<String> list = new ArrayList<>(words);
        while (!list.isEmpty() && FILLERS.contains(BrText.normalize(list.getFirst()))) {
            list.removeFirst();
        }
        while (!list.isEmpty() && FILLERS.contains(BrText.normalize(list.getLast()))) {
            list.removeLast();
        }
        String joined = String.join(" ", list);
        return joined.isEmpty() ? "" : Character.toUpperCase(joined.charAt(0)) + joined.substring(1);
    }
}
