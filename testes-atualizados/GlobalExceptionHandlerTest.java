package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.BankAccount;
import br.edu.uniamerica.parceiro_auto.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void returns409WhenTheSameRecordWasChangedConcurrently() {
        // Arrange
        var ex = new ObjectOptimisticLockingFailureException(BankAccount.class, 1L);

        // Act
        var response = handler.handleConcurrentUpdate(ex);

        // Assert
        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().mensagem()).contains("alterados por outra operacao");
        assertThat(response.getBody().dados()).isNull();
    }
}
