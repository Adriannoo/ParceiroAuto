package br.edu.uniamerica.parceiro_auto.controller.dto.planning;

import java.util.List;

// read: linhas reconhecidas no texto. found: as que ja estavam lancadas.
public record StatementResultDTO(Long bankAccountId, int read, int found, List<StatementItemDTO> items) {}
