package br.edu.uniamerica.parceiro_auto.service.mail;

// Um codigo novo foi gerado e salvo. O codigo so existe neste evento, em memoria, ate o envio.
public record VerificationCodeIssued(String email, String code, int validMinutes) {

    @Override
    public String toString() {
        return "VerificationCodeIssued[validMinutes=" + validMinutes + "]";
    }
}
