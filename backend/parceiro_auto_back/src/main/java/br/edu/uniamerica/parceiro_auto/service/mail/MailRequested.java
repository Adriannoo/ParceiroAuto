package br.edu.uniamerica.parceiro_auto.service.mail;

// Um e-mail pronto para sair depois do commit. Pode levar um codigo: o texto nunca aparece em log.
public record MailRequested(String email, String subject, String text) {

    @Override
    public String toString() {
        return "MailRequested[]";
    }
}
