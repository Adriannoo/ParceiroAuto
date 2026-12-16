package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementItemDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementItemDTO.Status;
import br.edu.uniamerica.parceiro_auto.service.QuickEntry;
import br.edu.uniamerica.parceiro_auto.service.Statement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod.CARTAO;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod.PIX;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.ENTRADA;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.SAIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class StatementTest {

    @Test
    void readsOfxWithOpenAndClosedTags() {
        String ofx = """
                OFXHEADER:100
                <BANKTRANLIST>
                <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261205120000[-3:BRT]<TRNAMT>-120.00<MEMO>PIX ENVIADO POSTO SHELL</STMTTRN>
                <STMTTRN>
                  <DTPOSTED>20261206</DTPOSTED>
                  <TRNAMT>350,00</TRNAMT>
                  <NAME>Venda cliente</NAME>
                </STMTTRN>
                <STMTTRN><DTPOSTED>2026<TRNAMT>10.00</STMTTRN>
                <STMTTRN><DTPOSTED>20261399<TRNAMT>10.00</STMTTRN>
                <STMTTRN><DTPOSTED>20261207<TRNAMT>5.00<MEMO></STMTTRN>
                """;

        assertThat(Statement.parse(ofx)).extracting(Statement.Line::date, Statement.Line::description)
                .containsExactly(tuple(LocalDate.of(2026, 12, 5), "PIX ENVIADO POSTO SHELL"),
                        tuple(LocalDate.of(2026, 12, 6), "Venda cliente"),
                        tuple(LocalDate.of(2026, 12, 7), "Sem descricao"));
    }

    @Test
    void readsTextLinesAndSkipsHeadersZerosAndInvalidDates() {
        String text = """
                Data;Descrição;Valor
                05/12/2026;PIX ENVIADO POSTO SHELL;-120,00
                2026-12-06,Venda,350.00
                "07/12/2026";"Tarifa";"0,00"
                32/12/2026;Errada;10,00
                2026-13-01;Errada;10,00
                """;

        assertThat(Statement.parse(text)).extracting(Statement.Line::description, Statement.Line::value)
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(tuple("PIX ENVIADO POSTO SHELL", new BigDecimal("-120.00")),
                        tuple("Venda", new BigDecimal("350.00")));
    }

    @Test
    void matchesExistingTransactionsOnceAndSuggestsCategoriesForTheRest() {
        var lines = List.of(
                line("2026-12-05", "PIX ENVIADO POSTO SHELL", "-120.00"),
                line("2026-12-06", "POSTO SHELL", "-120.00"),
                line("2026-12-06", "Venda balcao", "350.00"),
                line("2026-12-06", "Venda devolvida", "-30.00"),
                line("2026-12-20", "Mercado", "-80.00"));
        var existing = List.of(
                new Statement.Existing(1L, LocalDate.of(2026, 12, 4), SAIDA, new BigDecimal("120")),
                new Statement.Existing(2L, LocalDate.of(2026, 12, 10), SAIDA, new BigDecimal("80")));
        var history = List.of(
                new QuickEntry.Past("Posto de gasolina", SAIDA, 10L, "Combustível", 1L, CARTAO),
                new QuickEntry.Past("Venda balcão", ENTRADA, 20L, "Vendas", 1L, PIX));

        List<StatementItemDTO> items = Statement.match(lines, existing, history);

        assertThat(items).extracting(StatementItemDTO::status, StatementItemDTO::transactionId,
                        StatementItemDTO::transactionCategoryId, StatementItemDTO::method)
                .containsExactly(
                        tuple(Status.ENCONTRADO, 1L, null, null),
                        tuple(Status.NOVO, null, 10L, CARTAO),
                        tuple(Status.NOVO, null, 20L, PIX),
                        tuple(Status.NOVO, null, null, PIX),
                        tuple(Status.NOVO, null, null, PIX));
    }

    private static Statement.Line line(String date, String description, String value) {
        return new Statement.Line(LocalDate.parse(date), description, new BigDecimal(value));
    }
}
