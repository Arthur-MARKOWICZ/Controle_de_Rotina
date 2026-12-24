package com.controlerotina.capacidade.dto;

import java.time.LocalTime;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.entity.JanelaHorario;
import com.fasterxml.jackson.annotation.JsonFormat;

import jakarta.validation.constraints.NotNull;

public record JanelaHorarioItem(
        @NotNull DiaSemana diaSemana,
        @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
        @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim
) {
    public static JanelaHorarioItem from(JanelaHorario janela) {
        return new JanelaHorarioItem(janela.getDiaSemana(), janela.getInicio(), janela.getFim());
    }
}
