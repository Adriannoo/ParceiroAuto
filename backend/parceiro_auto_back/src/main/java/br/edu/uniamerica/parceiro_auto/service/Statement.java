package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementItemDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementItemDTO.Status;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Calculo puro do extrato que se encaixa: le OFX ou linhas "data;descricao;valor", casa cada
// linha com um lancamento ja feito (mesmo tipo, mesmo valor, ate 2 dias de diferenca) e sugere
// categoria para as que faltam.
public final class Statement {

    static final int MAX_LINES = 1000;
    static final int DAY_TOLERANCE = 2;

    private static final Pattern OFX_BLOCK = Pattern.compile("<STMTTRN>(.*?)</STMTTRN>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TEXT_LINE = Pattern.compile(
            "^\\s*(\\d{2}/\\d{2}/\\d{4}|\\d{4}-\\d{2}-\\d{2})[;,\\t ]+(.+?)[;,\\t ]+([+-]?\\s?(?:R\\$\\s?)?[+-]?\\d[\\d.,]*)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter OFX_DATE = DateTimeFormatter.ofPattern("uuuuMMdd");

    // value tem sinal: negativo e saida.
    public record Line(LocalDate date, String description, BigDecimal value) {}

    public record Existing(Long id, LocalDate date, TransactionType type, BigDecimal value) {}

    private Statement() {
    }

    public static List<Line> parse(String text) {
        List<Line> lines = OFX_BLOCK.matcher(text).find() ? parseOfx(text) : parseText(text);
        return lines.stream().limit(MAX_LINES).toList();
    }

    public static List<StatementItemDTO> match(List<Line> lines, List<Existing> existing, List<QuickEntry.Past> history) {
        Set<Long> used = new HashSet<>();
        List<StatementItemDTO> items = new ArrayList<>();
        for (Line line : lines) {
            TransactionType type = line.value().signum() < 0 ? TransactionType.SAIDA : TransactionType.ENTRADA;
            BigDecimal value = line.value().abs();
            Optional<Existing> found = existing.stream()
                    .filter(e -> !used.contains(e.id()) && e.type() == type && e.value().compareTo(value) == 0)
                    .filter(e -> distance(e.date(), line.date()) <= DAY_TOLERANCE)
                    .min(Comparator.comparingLong(e -> distance(e.date(), line.date())));
            if (found.isPresent()) {
                used.add(found.get().id());
                items.add(new StatementItemDTO(line.date(), line.description(), type, value, Status.ENCONTRADO,
                        found.get().id(), null, null, null));
            } else {
                Optional<QuickEntry.Past> past = QuickEntry.suggest(line.description(), history)
                        .filter(p -> p.type() == type);
                items.add(new StatementItemDTO(line.date(), line.description(), type, value, Status.NOVO, null,
                        past.map(QuickEntry.Past::categoryId).orElse(null),
                        past.map(QuickEntry.Past::categoryName).orElse(null),
                        past.map(QuickEntry.Past::method).orElse(TransactionMethod.PIX)));
            }
        }
        return items;
    }

    private static long distance(LocalDate a, LocalDate b) {
        return Math.abs(ChronoUnit.DAYS.between(a, b));
    }

    private static List<Line> parseOfx(String text) {
        List<Line> lines = new ArrayList<>();
        Matcher block = OFX_BLOCK.matcher(text);
        while (block.find()) {
            String body = block.group(1);
            Optional<String> date = tag(body, "DTPOSTED");
            Optional<BigDecimal> value = tag(body, "TRNAMT").flatMap(BrText::parseMoney);
            String description = tag(body, "MEMO").or(() -> tag(body, "NAME")).orElse("Sem descricao");
            Optional<LocalDate> parsed = date.filter(d -> d.length() >= 8)
                    .flatMap(d -> parseDate(d.substring(0, 8), OFX_DATE));
            if (parsed.isPresent() && value.isPresent()) {
                lines.add(new Line(parsed.get(), description, value.get()));
            }
        }
        return lines;
    }

    // Em OFX a tag pode vir fechada (<MEMO>x</MEMO>) ou aberta ate o fim da linha (<MEMO>x).
    private static Optional<String> tag(String body, String name) {
        Matcher m = Pattern.compile("<" + name + ">([^<\\r\\n]*)", Pattern.CASE_INSENSITIVE).matcher(body);
        return m.find() && !m.group(1).isBlank() ? Optional.of(m.group(1).trim()) : Optional.empty();
    }

    private static List<Line> parseText(String text) {
        List<Line> lines = new ArrayList<>();
        for (String raw : text.split("\\R")) {
            Matcher m = TEXT_LINE.matcher(raw.replace("\"", ""));
            if (!m.matches()) {
                continue;
            }
            String date = m.group(1);
            Optional<LocalDate> parsed = date.contains("/") ? parseDate(date, BR)
                    : parseDate(date, DateTimeFormatter.ISO_LOCAL_DATE);
            Optional<BigDecimal> value = BrText.parseMoney(m.group(3));
            if (parsed.isPresent() && value.isPresent() && value.get().signum() != 0) {
                lines.add(new Line(parsed.get(), m.group(2).trim(), value.get()));
            }
        }
        return lines;
    }

    private static Optional<LocalDate> parseDate(String value, DateTimeFormatter format) {
        try {
            return Optional.of(LocalDate.parse(value, format));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
