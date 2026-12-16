package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.QuickEntryDraftDTO;
import br.edu.uniamerica.parceiro_auto.service.QuickEntry;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod.CARTAO;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod.DINHEIRO;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod.PIX;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.ENTRADA;
import static br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType.SAIDA;
import static org.assertj.core.api.Assertions.assertThat;

class QuickEntryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    private final List<QuickEntry.Account> accounts = List.of(
            new QuickEntry.Account(1L, "Itaú Unibanco", false), new QuickEntry.Account(2L, "Sicoob", true));

    private final List<QuickEntry.Past> history = List.of(
            new QuickEntry.Past("Gasolina posto", SAIDA, 10L, "Combustível", 1L, CARTAO),
            new QuickEntry.Past("Venda balcão", ENTRADA, 20L, "Vendas", 2L, PIX),
            new QuickEntry.Past("Gasolina", SAIDA, 11L, "Carro", 2L, PIX),
            new QuickEntry.Past("Gasolina moto", SAIDA, 10L, "Combustível", 2L, PIX));

    @Test
    void fillsCategoryAccountAndMethodFromTheMostCommonPastEntry() {
        QuickEntryDraftDTO draft = parse("gasolina 120 ontem");

        assertThat(draft.description()).isEqualTo("Gasolina");
        assertThat(draft.value()).isEqualByComparingTo("120");
        assertThat(draft.date()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(draft.type()).isEqualTo(SAIDA);
        assertThat(draft.transactionCategoryId()).isEqualTo(10L);
        assertThat(draft.categoryName()).isEqualTo("Combustível");
        assertThat(draft.bankAccountId()).isEqualTo(1L);
        assertThat(draft.method()).isEqualTo(CARTAO);
        assertThat(draft.missing()).isEmpty();
    }

    @Test
    void wordsInTheTextWinOverTheHistory() {
        QuickEntryDraftDTO draft = parse("recebi 1.500,00 venda dia 5 dinheiro no sicoob");

        assertThat(draft.type()).isEqualTo(ENTRADA);
        assertThat(draft.value()).isEqualByComparingTo("1500.00");
        assertThat(draft.date()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(draft.method()).isEqualTo(DINHEIRO);
        assertThat(draft.bankAccountId()).isEqualTo(2L);
        assertThat(draft.description()).isEqualTo("Venda");
        assertThat(draft.transactionCategoryId()).isEqualTo(20L);
    }

    @Test
    void plusSignMeansEntryAndUnknownWordsAskForACategory() {
        QuickEntryDraftDTO draft = parse("+300 cliente novo 10/12/26");

        assertThat(draft.type()).isEqualTo(ENTRADA);
        assertThat(draft.date()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(draft.description()).isEqualTo("Cliente novo");
        assertThat(draft.bankAccountId()).isEqualTo(2L);
        assertThat(draft.method()).isEqualTo(PIX);
        assertThat(draft.missing()).containsExactly("categoria");
    }

    @Test
    void minusSignMeansExpenseAndPastOfOtherTypeIsNotUsed() {
        QuickEntryDraftDTO draft = parse("-50 venda cancelada 10/11/2026");

        assertThat(draft.type()).isEqualTo(SAIDA);
        assertThat(draft.date()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(draft.transactionCategoryId()).isNull();
        assertThat(draft.missing()).containsExactly("categoria");
    }

    @Test
    void listsWhatIsMissing() {
        assertThat(parse("luz").missing()).containsExactly("valor", "categoria");
        assertThat(QuickEntry.parse("de 120 no", TODAY, List.of(), history).missing())
                .containsExactly("descricao", "categoria", "conta");
        assertThat(QuickEntry.parse("luz 10", TODAY, List.of(new QuickEntry.Account(3L, "Caixa", false)), history)
                .bankAccountId()).isEqualTo(3L);
    }

    @Test
    void wordsThatLookLikeDatesOrValuesButAreNotStayInTheDescription() {
        QuickEntryDraftDTO draft = parse("anteontem 31/02 dia 40 cafe 5 hoje paguei pix 7 cartao");

        assertThat(draft.date()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(draft.value()).isEqualByComparingTo("40");
        assertThat(draft.type()).isEqualTo(SAIDA);
        assertThat(draft.method()).isEqualTo(PIX);
        assertThat(draft.description()).isEqualTo("31/02 dia cafe 5 hoje 7 cartao");
    }

    @Test
    void dayAfterDiaMustBeAValidDayOfTheMonth() {
        assertThat(parse("aluguel 800 dia x").date()).isEqualTo(TODAY);
        assertThat(parse("aluguel 800 dia").date()).isEqualTo(TODAY);
        assertThat(parse("dia 40 luz 10").date()).isEqualTo(TODAY);
        assertThat(parse("31/02 luz 10").date()).isEqualTo(TODAY);
    }

    private QuickEntryDraftDTO parse(String text) {
        return QuickEntry.parse(text, TODAY, accounts, history);
    }
}
