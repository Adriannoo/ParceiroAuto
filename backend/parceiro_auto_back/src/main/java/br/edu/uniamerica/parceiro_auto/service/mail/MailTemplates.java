package br.edu.uniamerica.parceiro_auto.service.mail;

import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;

import java.time.Duration;

// Textos fixos dos e-mails. Nenhum leva nome, empresa ou outro texto digitado por usuarios.
public final class MailTemplates {

    private static final String SIGNATURE = "\n\nParceiro Auto";

    private MailTemplates() {
    }

    public static MailRequested code(String email, CodePurpose purpose, String code) {
        String validity = describe(purpose.validity());
        return switch (purpose) {
            case CONFIRM_EMAIL -> new MailRequested(email, code + " é o seu código do Parceiro Auto",
                    "Olá!\n\nSeu código para confirmar o e-mail no Parceiro Auto é:\n\n" + code
                            + "\n\nEle vale por " + validity + ". Se você não pediu este cadastro, ignore esta mensagem." + SIGNATURE);
            case RESET_PASSWORD -> new MailRequested(email, code + " é o código para criar uma senha nova",
                    "Olá!\n\nUse o código abaixo para criar uma senha nova no Parceiro Auto:\n\n" + code
                            + "\n\nEle vale por " + validity + ". Se você não pediu, ignore: sua senha continua a mesma." + SIGNATURE);
            case LOGIN -> new MailRequested(email, code + " é o seu código para entrar no Parceiro Auto",
                    "Olá!\n\nUse o código abaixo para entrar no Parceiro Auto sem a senha:\n\n" + code
                            + "\n\nEle vale por " + validity + ". Se não foi você, ignore: ninguém entra sem este código." + SIGNATURE);
            case CHANGE_EMAIL -> new MailRequested(email, code + " confirma o seu novo e-mail no Parceiro Auto",
                    "Olá!\n\nPara este endereço passar a ser o seu e-mail de acesso ao Parceiro Auto, use o código:\n\n" + code
                            + "\n\nEle vale por " + validity + ". Se você não pediu, ignore esta mensagem." + SIGNATURE);
            case OWNER_RECOVERY -> new MailRequested(email, code + " é o código para recuperar o seu acesso ao Parceiro Auto",
                    "Olá!\n\nO dono de uma empresa em que você participa no Parceiro Auto pediu para este endereço"
                            + " passar a ser o seu e-mail de acesso.\n\nAbra o Parceiro Auto, toque em \"Esqueci a senha\","
                            + " use este e-mail e o código abaixo para criar uma senha nova:\n\n" + code
                            + "\n\nEle vale por " + validity + ". Se você não esperava por isso, ignore esta mensagem." + SIGNATURE);
        };
    }

    public static MailRequested passwordChanged(String email) {
        return new MailRequested(email, "Sua senha do Parceiro Auto foi trocada",
                "Olá!\n\nA senha da sua conta no Parceiro Auto acabou de ser trocada, e os outros aparelhos"
                        + " conectados foram desconectados.\n\nSe não foi você, toque em \"Esqueci a senha\" na tela"
                        + " de entrada agora mesmo." + SIGNATURE);
    }

    public static MailRequested emailChanged(String oldEmail) {
        return new MailRequested(oldEmail, "O e-mail da sua conta no Parceiro Auto foi trocado",
                "Olá!\n\nEste endereço deixou de ser o e-mail de acesso da sua conta no Parceiro Auto."
                        + "\n\nSe não foi você, fale com o dono da empresa em que você participa." + SIGNATURE);
    }

    public static MailRequested ownerRecoveryRequested(String oldEmail) {
        return new MailRequested(oldEmail, "Pedido para trocar o e-mail da sua conta no Parceiro Auto",
                "Olá!\n\nO dono de uma empresa em que você participa pediu para trocar o e-mail de acesso"
                        + " da sua conta no Parceiro Auto.\n\nSe você ainda usa este e-mail e não pediu isso,"
                        + " basta entrar no Parceiro Auto com a sua senha: o pedido é cancelado." + SIGNATURE);
    }

    public static MailRequested invite(String email) {
        return new MailRequested(email, "Você foi convidado para uma empresa no Parceiro Auto",
                "Olá!\n\nVocê recebeu um convite para participar de uma empresa no Parceiro Auto."
                        + "\n\nEntre (ou cadastre-se) com este e-mail para ver o convite e aceitar." + SIGNATURE);
    }

    private static String describe(Duration validity) {
        return validity.toHours() >= 1 ? validity.toHours() + " horas" : validity.toMinutes() + " minutos";
    }
}
