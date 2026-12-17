package br.edu.uniamerica.parceiro_auto.entity.enums;

import java.time.Duration;

// Para que serve o codigo de 6 digitos. A recuperacao pelo dono vale mais tempo, porque depende
// de o dono avisar a pessoa; os outros sao pedidos pela propria pessoa, na hora.
public enum CodePurpose {
    CONFIRM_EMAIL(Duration.ofMinutes(10)),
    RESET_PASSWORD(Duration.ofMinutes(10)),
    LOGIN(Duration.ofMinutes(10)),
    CHANGE_EMAIL(Duration.ofMinutes(10)),
    OWNER_RECOVERY(Duration.ofHours(24));

    private final Duration validity;

    CodePurpose(Duration validity) {
        this.validity = validity;
    }

    public Duration validity() {
        return validity;
    }
}
