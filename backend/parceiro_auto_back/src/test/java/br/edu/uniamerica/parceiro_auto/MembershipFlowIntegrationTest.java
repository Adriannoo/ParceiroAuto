package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.repository.CompanyInviteRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Papeis por empresa, convites por e-mail e recuperacao de acesso pelo dono, pela rota real.
class MembershipFlowIntegrationTest extends AccountTestSupport {

    @Autowired CompanyInviteRepository invites;

    @Test
    void inviteByEmailForSomeoneWithoutAccountShowsUpAfterRegistering() throws Exception {
        User owner = user(true);
        Company shop = company("Mercado Bom", owner, UserCompanyRole.OWNER);
        String email = "contador-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";

        var created = send(post("/api/companies/%d/invites".formatted(shop.getId())),
                "{\"email\":\"%s\",\"role\":\"manager\"}".formatted(email.toUpperCase()), owner)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dados.email").value(email))
                .andExpect(jsonPath("$.dados.role").value("MANAGER"));
        verify(mailer, timeout(5000)).send(eq(email), contains("convidado"), any());
        send(post("/api/companies/%d/invites".formatted(shop.getId())),
                "{\"email\":\"%s\",\"role\":\"VIEWER\"}".formatted(email), owner).andExpect(status().isConflict());

        // A pessoa se cadastra depois com o mesmo e-mail e encontra o convite.
        User accountant = users.saveAndFlush(newUser(email, true));
        Number inviteId = JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.dados.id");
        send(get("/api/users/me/invites"), null, accountant)
                .andExpect(jsonPath("$.dados", hasSize(1)))
                .andExpect(jsonPath("$.dados[0].companyName").value("Mercado Bom"))
                .andExpect(jsonPath("$.dados[0].invitedBy").value("Pessoa"));
        // Outra pessoa nao aceita o convite alheio.
        send(post("/api/users/me/invites/%d/accept".formatted(inviteId.longValue())), null, user(true))
                .andExpect(status().isNotFound());

        send(post("/api/users/me/invites/%d/accept".formatted(inviteId.longValue())), null, accountant).andExpect(status().isOk());
        send(get("/api/companies/roles"), null, accountant)
                .andExpect(jsonPath("$.dados[0].companyId").value(shop.getId()))
                .andExpect(jsonPath("$.dados[0].role").value("MANAGER"));
        send(get("/api/companies/%d/members".formatted(shop.getId())), null, accountant)
                .andExpect(jsonPath("$.dados.myRole").value("MANAGER"))
                .andExpect(jsonPath("$.dados.members", hasSize(2)))
                .andExpect(jsonPath("$.dados.invites", hasSize(0)));
        // Quem ja participa nao recebe convite de novo.
        send(post("/api/companies/%d/invites".formatted(shop.getId())),
                "{\"email\":\"%s\",\"role\":\"VIEWER\"}".formatted(email), owner).andExpect(status().isConflict());
    }

    @Test
    void viewerReadsButCannotWriteAndEditorCannotManageTheCompany() throws Exception {
        User owner = user(true);
        User viewer = user(true);
        User editor = user(true);
        Company shop = company("Loja Papel", owner, UserCompanyRole.OWNER);
        link(shop, viewer, UserCompanyRole.VIEWER);
        link(shop, editor, UserCompanyRole.MANAGER);
        String category = "{\"name\":\"Fretes\",\"type\":\"SAIDA\"}";

        send(get("/api/transaction-categories/company/%d".formatted(shop.getId())), null, viewer).andExpect(status().isOk());
        send(post("/api/transaction-categories/company/%d".formatted(shop.getId())), category, viewer)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("só para consulta")));
        send(post("/api/transaction-categories/company/%d".formatted(shop.getId())), category, editor).andExpect(status().isCreated());

        send(delete("/api/companies/%d".formatted(shop.getId())), null, editor).andExpect(status().isForbidden());
        send(put("/api/companies/%d".formatted(shop.getId())), "{}", viewer).andExpect(status().isBadRequest());
        send(post("/api/companies/%d/invites".formatted(shop.getId())),
                "{\"email\":\"x@example.com\",\"role\":\"VIEWER\"}", editor).andExpect(status().isForbidden());
        send(get("/api/companies/%d/members".formatted(shop.getId())), null, user(true)).andExpect(status().isForbidden());
    }

    @Test
    void ownerChangesRolesButTheCompanyNeverLosesItsLastOwner() throws Exception {
        User owner = user(true);
        User member = user(true);
        Company shop = company("Bazar Azul", owner, UserCompanyRole.OWNER);
        link(shop, member, UserCompanyRole.VIEWER);
        String url = "/api/companies/%d/members/".formatted(shop.getId());

        send(patch(url + owner.getId()), "{\"role\":\"VIEWER\"}", owner)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("pelo menos um dono")));
        send(delete(url + owner.getId()), null, owner).andExpect(status().isConflict());
        send(patch(url + member.getId()), "{\"role\":\"CHEFE\"}", owner).andExpect(status().isBadRequest());
        send(patch(url + member.getId()), "{\"role\":\"INVESTMENT_MANAGER\"}", owner).andExpect(status().isBadRequest());
        send(patch(url + member.getId()), "{\"role\":\"OWNER\"}", owner).andExpect(status().isOk());

        // Com dois donos, o primeiro pode deixar de ser dono e depois sair sozinho.
        send(patch(url + owner.getId()), "{\"role\":\"MANAGER\"}", owner).andExpect(status().isOk());
        send(delete(url + owner.getId()), null, owner).andExpect(status().isNoContent());
        assertThat(memberships.existsByCompany_IdAndUser_Id(shop.getId(), owner.getId())).isFalse();
        send(delete(url + 999_999), null, member).andExpect(status().isNotFound());
    }

    @Test
    void guestLeavesAloneAndOwnerRemovesOthers() throws Exception {
        User owner = user(true);
        User guest = user(true);
        User other = user(true);
        Company shop = company("Sorveteria Lua", owner, UserCompanyRole.OWNER);
        link(shop, guest, UserCompanyRole.VIEWER);
        link(shop, other, UserCompanyRole.MANAGER);
        String url = "/api/companies/%d/members/".formatted(shop.getId());

        send(delete(url + other.getId()), null, guest).andExpect(status().isForbidden());
        send(delete(url + guest.getId()), null, guest).andExpect(status().isNoContent());
        send(delete(url + other.getId()), null, owner).andExpect(status().isNoContent());
        assertThat(memberships.findByCompanyOrderById(shop)).hasSize(1);
    }

    @Test
    void ownerCancelsInvitesAndInviteeDeclines() throws Exception {
        User owner = user(true);
        User invitee = user(true);
        Company shop = company("Papelaria Sete", owner, UserCompanyRole.OWNER);
        String url = "/api/companies/%d/invites".formatted(shop.getId());

        Number first = id(send(post(url), "{\"email\":\"%s\",\"role\":\"VIEWER\"}".formatted(invitee.getLogin()), owner));
        send(get("/api/companies/%d/members".formatted(shop.getId())), null, owner)
                .andExpect(jsonPath("$.dados.invites", hasSize(1)));
        send(delete("/api/users/me/invites/" + first), null, invitee).andExpect(status().isNoContent());
        assertThat(invites.findById(first.longValue())).isEmpty();

        Number second = id(send(post(url), "{\"email\":\"%s\",\"role\":\"OWNER\"}".formatted(invitee.getLogin()), owner));
        send(delete(url + "/" + second), null, owner).andExpect(status().isNoContent());
        send(delete(url + "/" + second), null, owner).andExpect(status().isNotFound());
        send(delete("/api/users/me/invites/" + second), null, invitee).andExpect(status().isNotFound());
    }

    @Test
    void ownerRecoversTheAccessOfAMemberWhoLostTheEmail() throws Exception {
        User owner = user(true);
        User member = user(true);
        Company shop = company("Auto Peças Rio", owner, UserCompanyRole.OWNER);
        link(shop, member, UserCompanyRole.MANAGER);
        String newEmail = "recuperada-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String url = "/api/companies/%d/members/%d/recover-access".formatted(shop.getId(), member.getId());

        send(post("/api/companies/%d/members/%d/recover-access".formatted(shop.getId(), owner.getId())),
                "{\"newEmail\":\"%s\"}".formatted(newEmail), owner).andExpect(status().isBadRequest());
        send(post(url), "{\"newEmail\":\"%s\"}".formatted(owner.getLogin()), owner).andExpect(status().isConflict());
        send(post(url), "{\"newEmail\":\"%s\"}".formatted(newEmail), member).andExpect(status().isForbidden());
        send(post(url), "{\"newEmail\":\"%s\"}".formatted(newEmail), owner).andExpect(status().isAccepted());
        verify(mailer, timeout(5000)).send(eq(member.getLogin()), contains("Pedido para trocar"), any());
        String code = MailCodes.lastCode(mailer, newEmail);
        // Pedido repetido dentro de 1 minuto e recusado com mensagem clara.
        send(post(url), "{\"newEmail\":\"%s\"}".formatted(newEmail), owner).andExpect(status().isConflict());

        // "Esqueci a senha" com o e-mail antigo nao cancela a recuperacao pendente.
        postJson("/api/users/password-reset", "{\"login\":\"%s\"}".formatted(member.getLogin()), null).andExpect(status().isAccepted());

        postJson("/api/users/password-reset/confirm", resetJson(newEmail, code, NEW_PASSWORD), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.user.login").value(newEmail));
        login(newEmail, NEW_PASSWORD).andExpect(status().isOk());
        login(member.getLogin(), PASSWORD).andExpect(status().isUnauthorized());
        assertThat(memberships.existsByCompany_IdAndUser_Id(shop.getId(), member.getId())).isTrue();
    }

    @Test
    void ownerCannotRecoverAMemberWhoAlsoBelongsToCompaniesTheOwnerDoesNotOwn() throws Exception {
        User owner = user(true);
        User member = user(true);
        User stranger = user(true);
        Company shop = company("Floricultura Ipê", owner, UserCompanyRole.OWNER);
        link(shop, member, UserCompanyRole.VIEWER);
        company("Empresa Alheia", stranger, UserCompanyRole.OWNER);
        Company foreign = companies.findAll().stream().filter(c -> "Empresa Alheia".equals(c.getTradeName())).findFirst().orElseThrow();
        link(foreign, member, UserCompanyRole.MANAGER);

        send(post("/api/companies/%d/members/%d/recover-access".formatted(shop.getId(), member.getId())),
                "{\"newEmail\":\"qualquer@example.com\"}", owner)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("não são suas")));
    }

    @Test
    void memberWhoStillHasThePasswordCancelsTheRecoveryByLoggingIn() throws Exception {
        User owner = user(true);
        User member = user(true);
        Company shop = company("Café Norte", owner, UserCompanyRole.OWNER);
        link(shop, member, UserCompanyRole.VIEWER);
        String newEmail = "tentativa-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";

        send(post("/api/companies/%d/members/%d/recover-access".formatted(shop.getId(), member.getId())),
                "{\"newEmail\":\"%s\"}".formatted(newEmail), owner).andExpect(status().isAccepted());
        String code = MailCodes.lastCode(mailer, newEmail);
        login(member.getLogin(), PASSWORD).andExpect(status().isOk());

        postJson("/api/users/password-reset/confirm", resetJson(newEmail, code, NEW_PASSWORD), null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletingTheCompanyAlsoDropsItsInvites() throws Exception {
        User owner = user(true);
        Company shop = company("Temporária", owner, UserCompanyRole.OWNER);
        send(post("/api/companies/%d/invites".formatted(shop.getId())),
                "{\"email\":\"alguem@example.com\",\"role\":\"VIEWER\"}", owner).andExpect(status().isCreated());

        send(delete("/api/companies/%d".formatted(shop.getId())), null, owner).andExpect(status().isOk());
        assertThat(invites.findAll()).noneMatch(i -> i.getCompany().getId().equals(shop.getId()));
    }

    @Test
    void invitesRefuseOddRolesAndStopAtTwentyPending() throws Exception {
        User owner = user(true);
        Company shop = company("Distribuidora Vinte", owner, UserCompanyRole.OWNER);
        String url = "/api/companies/%d/invites".formatted(shop.getId());

        send(post(url), "{\"email\":\"a@example.com\",\"role\":\"INVESTMENT_MANAGER\"}", owner).andExpect(status().isBadRequest());
        for (int i = 0; i < 20; i++) {
            send(post(url), "{\"email\":\"convite%d@example.com\",\"role\":\"VIEWER\"}".formatted(i), owner)
                    .andExpect(status().isCreated());
        }
        send(post(url), "{\"email\":\"convite20@example.com\",\"role\":\"VIEWER\"}", owner)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("Limite de 20")));
    }

    @Test
    void ownerRemovesAnotherOwnerAndKeepsOwnerRoleWhenPromotingAgain() throws Exception {
        User first = user(true);
        User second = user(true);
        User third = user(true);
        Company shop = company("Gráfica Três", first, UserCompanyRole.OWNER);
        link(shop, second, UserCompanyRole.OWNER);
        link(shop, third, UserCompanyRole.VIEWER);
        String url = "/api/companies/%d/members/".formatted(shop.getId());

        send(patch(url + second.getId()), "{\"role\":\"OWNER\"}", first).andExpect(status().isOk());
        send(patch(url + third.getId()), "{\"role\":\"MANAGER\"}", first).andExpect(status().isOk());
        send(delete(url + second.getId()), null, first).andExpect(status().isNoContent());
        assertThat(memberships.findByCompanyOrderById(shop)).hasSize(2);
    }

    @Test
    void ownerCannotRecoverAMemberOfACompanyWhereTheOwnerIsOnlyAGuest() throws Exception {
        User owner = user(true);
        User member = user(true);
        User stranger = user(true);
        Company shop = company("Mercearia Uno", owner, UserCompanyRole.OWNER);
        link(shop, member, UserCompanyRole.VIEWER);
        Company other = company("Mercearia Dois", stranger, UserCompanyRole.OWNER);
        link(other, member, UserCompanyRole.VIEWER);
        link(other, owner, UserCompanyRole.VIEWER);

        send(post("/api/companies/%d/members/%d/recover-access".formatted(shop.getId(), member.getId())),
                "{\"newEmail\":\"x@example.com\"}", owner).andExpect(status().isForbidden());
    }

    @Test
    void inviteFromSomeoneWhoDeletedTheAccountStillShowsWithoutTheName() throws Exception {
        User first = user(true);
        User second = user(true);
        User invitee = user(true);
        Company shop = company("Ateliê Dois", first, UserCompanyRole.OWNER);
        link(shop, second, UserCompanyRole.OWNER);
        send(post("/api/companies/%d/invites".formatted(shop.getId())),
                "{\"email\":\"%s\",\"role\":\"VIEWER\"}".formatted(invitee.getLogin()), first).andExpect(status().isCreated());

        postJson("/api/users/me/delete", "{\"currentPassword\":\"%s\"}".formatted(PASSWORD), jwt.generateToken(first))
                .andExpect(status().isNoContent());

        send(get("/api/users/me/invites"), null, invitee)
                .andExpect(jsonPath("$.dados[0].companyName").value("Ateliê Dois"))
                .andExpect(jsonPath("$.dados[0].invitedBy").doesNotExist());
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                               String body, User as) throws Exception {
        request.header("Authorization", "Bearer " + jwt.generateToken(users.findById(as.getId()).orElseThrow()));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }

    private static Number id(ResultActions created) throws Exception {
        return JsonPath.read(created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.dados.id");
    }
}
