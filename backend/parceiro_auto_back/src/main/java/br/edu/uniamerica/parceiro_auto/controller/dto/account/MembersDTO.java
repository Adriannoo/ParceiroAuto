package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import java.util.List;

// Membros da empresa e o papel de quem esta vendo. Convites pendentes so aparecem para o dono.
public record MembersDTO(String myRole, List<MemberDTO> members, List<InviteDTO> invites) {
}
