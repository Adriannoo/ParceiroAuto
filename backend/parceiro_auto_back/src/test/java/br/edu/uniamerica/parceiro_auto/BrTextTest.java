package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.BrText;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;


import static org.assertj.core.api.Assertions.assertThat;

class BrTextTest {

    @Test
    void normalizesAccentsCaseAndNull() {
        assertThat(BrText.normalize(" Itaú Unibanco ")).isEqualTo("itau unibanco");
        assertThat(BrText.normalize(null)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"120,120", "'120,50',120.50", "'1.200,50',1200.50", "1200.50,1200.50", "1.200,1200",
            "'R$-35,00',-35.00", "'-R$ 35',-35", "+80,80"})
    void readsMoneyWrittenInManyWays(String raw, String expected) {
        assertThat(BrText.parseMoney(raw)).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1.2.3", "12.", "r$"})
    void rejectsWhatIsNotMoney(String raw) {
        assertThat(BrText.parseMoney(raw)).isEmpty();
    }

    @Test
    void keyWordSkipsBankStatementNoise() {
        assertThat(BrText.keyWord("PIX ENVIADO Posto Shell")).isEqualTo("posto");
        assertThat(BrText.keyWord("Gasolina")).isEqualTo("gasolina");
        assertThat(BrText.keyWord("12 de")).isEmpty();
    }
}
