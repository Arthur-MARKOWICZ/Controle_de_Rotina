package com.controlerotina.planner.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.entity.JanelaHorario;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.motor.PosicionadorJanelas;
import com.controlerotina.planner.motor.PosicionadorJanelas.Trecho;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;

/** Ponte entre as entidades e o {@link PosicionadorJanelas}. */
final class BlocosNasJanelas {

    private BlocosNasJanelas() {
    }

    static List<Trecho> janelasDoDia(List<JanelaHorario> janelas, LocalDate data) {
        DiaSemana dia = DiaSemana.de(data);
        return janelas.stream()
                .filter(j -> j.getDiaSemana() == dia)
                .map(j -> new Trecho(j.getInicio(), j.getFim()))
                .toList();
    }

    /** Blocos já feitos do plano vigente do dia: o aceite de uma proposta os preserva. */
    static List<BlocoPlano> concluidos(
            PlanoRepository planoRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            ExecucaoRepository execucaoRepository,
            UUID usuarioId,
            LocalDate data
    ) {
        return planoRepository
                .findFirstByUsuarioIdAndDataAndStatusOrderByVersaoDesc(usuarioId, data, StatusPlano.APROVADO)
                .map(p -> blocoPlanoRepository.findByPlanoIdOrderByOrdemAsc(p.getId()).stream()
                        .filter(b -> execucaoRepository.findByBlocoPlanoId(b.getId())
                                .filter(e -> e.getStatus() == StatusExecucao.CONCLUIDO)
                                .isPresent())
                        .toList())
                .orElse(List.of());
    }

    /** Bloco de proposta com a mesma origem de um concluído: o aceite o apaga, então não ganha horário. */
    static boolean repete(BlocoPlano bloco, List<BlocoPlano> concluidos) {
        return concluidos.stream().anyMatch(c -> bloco.getTarefaId() != null
                ? bloco.getTarefaId().equals(c.getTarefaId())
                : bloco.getHabitoId().equals(c.getHabitoId()));
    }

    static List<Trecho> ocupados(List<BlocoPlano> blocos) {
        return blocos.stream()
                .filter(b -> b.getHoraInicio() != null)
                .map(b -> new Trecho(b.getHoraInicio(), b.getHoraInicio().plusMinutes(b.getDuracaoMinutos())))
                .toList();
    }

    /** Horários tomados num rascunho: os dele e os dos concluídos, que o aceite traz. */
    static List<Trecho> ocupados(List<BlocoPlano> rascunho, List<BlocoPlano> concluidos) {
        return ocupados(Stream.concat(rascunho.stream(), concluidos.stream()).toList());
    }

    /** Em dia sem janela não mexe em nada. */
    static void posicionar(List<Trecho> janelas, List<Trecho> ocupados, List<BlocoPlano> alvos) {
        if (janelas.isEmpty()) {
            return;
        }
        var inicios = PosicionadorJanelas.posicionar(
                janelas, ocupados, alvos.stream().map(BlocoPlano::getDuracaoMinutos).toList());
        for (int i = 0; i < alvos.size(); i++) {
            alvos.get(i).posicionar(inicios.get(i));
        }
    }
}
