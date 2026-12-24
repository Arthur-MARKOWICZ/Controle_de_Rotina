package com.controlerotina.capacidade.service;

import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.dto.JanelaHorarioItem;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.entity.JanelaHorario;
import com.controlerotina.capacidade.repository.JanelaHorarioRepository;
import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.shared.exception.JanelaHorarioInvalidaException;
import com.controlerotina.usuario.repository.UsuarioRepository;

@Service
public class JanelaHorarioService {

    static final int MAXIMO_POR_DIA = 6;
    static final int DURACAO_MINIMA_MINUTOS = 30;

    private static final Comparator<JanelaHorarioItem> ORDEM =
            Comparator.comparing(JanelaHorarioItem::diaSemana).thenComparing(JanelaHorarioItem::inicio);

    private final JanelaHorarioRepository janelaHorarioRepository;
    private final UsuarioRepository usuarioRepository;
    private final PropostaGeracaoService propostaGeracaoService;

    public JanelaHorarioService(
            JanelaHorarioRepository janelaHorarioRepository,
            UsuarioRepository usuarioRepository,
            PropostaGeracaoService propostaGeracaoService
    ) {
        this.janelaHorarioRepository = janelaHorarioRepository;
        this.usuarioRepository = usuarioRepository;
        this.propostaGeracaoService = propostaGeracaoService;
    }

    @Transactional(readOnly = true)
    public List<JanelaHorarioItem> listar(UUID usuarioId) {
        return janelaHorarioRepository.findByUsuarioId(usuarioId).stream()
                .map(JanelaHorarioItem::from)
                .sorted(ORDEM)
                .toList();
    }

    /** Apaga e regrava a semana inteira; a trava no usuário impede que dois PUT se somem. */
    @Transactional
    public List<JanelaHorarioItem> substituir(UUID usuarioId, List<JanelaHorarioItem> janelas) {
        List<JanelaHorarioItem> novas = validar(janelas);
        usuarioRepository.findByIdForUpdate(usuarioId);

        List<JanelaHorario> atuais = janelaHorarioRepository.findByUsuarioId(usuarioId);
        Map<DiaSemana, Set<JanelaHorarioItem>> antes = porDia(atuais.stream().map(JanelaHorarioItem::from).toList());
        janelaHorarioRepository.deleteAll(atuais);
        janelaHorarioRepository.saveAll(novas.stream()
                .map(j -> new JanelaHorario(UUID.randomUUID(), usuarioId, j.diaSemana(), j.inicio(), j.fim()))
                .toList());
        janelaHorarioRepository.flush();

        Map<DiaSemana, Set<JanelaHorarioItem>> depois = porDia(novas);
        Set<DiaSemana> mudados = Arrays.stream(DiaSemana.values())
                .filter(dia -> !antes.getOrDefault(dia, Set.of()).equals(depois.getOrDefault(dia, Set.of())))
                .collect(Collectors.toSet());
        propostaGeracaoService.gerarParaDiasSemanaAprovados(usuarioId, mudados);
        return novas;
    }

    private static Map<DiaSemana, Set<JanelaHorarioItem>> porDia(List<JanelaHorarioItem> janelas) {
        return janelas.stream()
                .collect(Collectors.groupingBy(JanelaHorarioItem::diaSemana, Collectors.toSet()));
    }

    /** @return as janelas ordenadas por dia e início. */
    private static List<JanelaHorarioItem> validar(List<JanelaHorarioItem> janelas) {
        if (janelas.stream().anyMatch(j -> j == null
                || j.diaSemana() == null || j.inicio() == null || j.fim() == null)) {
            throw new JanelaHorarioInvalidaException("Informe o dia, o início e o fim de cada janela.");
        }
        if (janelas.stream().anyMatch(
                j -> Duration.between(j.inicio(), j.fim()).toMinutes() < DURACAO_MINIMA_MINUTOS)) {
            throw new JanelaHorarioInvalidaException(
                    "O fim precisa ser pelo menos " + DURACAO_MINIMA_MINUTOS + " minutos depois do início.");
        }
        List<JanelaHorarioItem> ordenadas = janelas.stream().sorted(ORDEM).toList();
        int noDia = 1;
        for (int i = 1; i < ordenadas.size(); i++) {
            JanelaHorarioItem anterior = ordenadas.get(i - 1);
            JanelaHorarioItem atual = ordenadas.get(i);
            noDia = atual.diaSemana() == anterior.diaSemana() ? noDia + 1 : 1;
            if (noDia > MAXIMO_POR_DIA) {
                throw new JanelaHorarioInvalidaException("Máximo de " + MAXIMO_POR_DIA + " janelas por dia.");
            }
            if (noDia > 1 && atual.inicio().isBefore(anterior.fim())) {
                throw new JanelaHorarioInvalidaException("Há janelas sobrepostas no mesmo dia.");
            }
        }
        return ordenadas;
    }
}
