package com.controlerotina.usuario.job;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.controlerotina.auth.email.EmailProperties;
import com.controlerotina.auth.email.EnviadorEmail;
import com.controlerotina.auth.email.ResumoDiario;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.planner.dto.OrigemBloco;
import com.controlerotina.planner.dto.PlanoResponse;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.service.PlanoConsultaService;
import com.controlerotina.shared.lock.PostgresAdvisoryLock;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

/** Resumo do dia por e-mail, às 07:00, para quem ligou a opção. */
@Component
public class ResumoEmailJob {

    static final long LOCK_RESUMO_EMAIL = 419_218_008L;

    private static final Logger log = LoggerFactory.getLogger(ResumoEmailJob.class);

    private final UsuarioRepository usuarios;
    private final TarefaRepository tarefas;
    private final PlanoConsultaService planos;
    private final EnviadorEmail enviador;
    private final EmailProperties email;
    private final PostgresAdvisoryLock lock;
    private final Clock clock;

    public ResumoEmailJob(
            UsuarioRepository usuarios,
            TarefaRepository tarefas,
            PlanoConsultaService planos,
            EnviadorEmail enviador,
            EmailProperties email,
            PostgresAdvisoryLock lock,
            Clock clock
    ) {
        this.usuarios = usuarios;
        this.tarefas = tarefas;
        this.planos = planos;
        this.enviador = enviador;
        this.email = email;
        this.lock = lock;
        this.clock = clock;
    }

    // shortcut: sem paginação nem controle de taxa do Resend; paginar e espaçar quando passar de dezenas de opt-ins.
    @Scheduled(cron = "0 0 7 * * *", zone = PeriodoBRT.ZONE_ID)
    public void enviarResumos() {
        if (!email.resendAtivo()) {
            return;
        }
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        lock.tryWithLock(LOCK_RESUMO_EMAIL, () -> usuarios.findByResumoEmailTrue()
                .forEach(usuario -> enviar(usuario, hoje)));
    }

    private void enviar(Usuario usuario, LocalDate hoje) {
        try {
            ResumoDiario resumo = montar(usuario, hoje);
            // Marcar antes de enviar garante no máximo uma mensagem por dia.
            // shortcut: falha transitória perde o dia; criar fila de reenvio se virar problema.
            if ((resumo.blocos().isEmpty() && resumo.atrasadas().isEmpty())
                    || usuarios.marcarResumoEmail(usuario.getId(), hoje) == 0) {
                return;
            }
            enviador.enviarResumoDiario(usuario.getEmail(), usuario.getNome(), resumo);
        } catch (Exception e) {
            // Só o tipo: a mensagem da exceção pode carregar o conteúdo do e-mail.
            log.error("Falha no resumo diário do usuario {}: {}", usuario.getId(), e.getClass().getSimpleName());
        }
    }

    private ResumoDiario montar(Usuario usuario, LocalDate hoje) {
        PlanoResponse plano = planos.buscarPorData(usuario.getId(), hoje, null).orElse(null);
        List<ResumoDiario.Bloco> blocos = plano == null ? List.of() : plano.blocos().stream()
                .map(b -> new ResumoDiario.Bloco(
                        b.origem() == OrigemBloco.HABITO ? b.habito().titulo() : b.tarefa().titulo(),
                        b.duracaoMinutos()))
                .toList();
        List<String> atrasadas = tarefas
                .findByUsuarioIdAndDeletedAtIsNullAndStatusIn(usuario.getId(), List.of(StatusTarefa.ATRASADA))
                .stream()
                .sorted(Comparator.comparing(Tarefa::getPrazo, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Tarefa::getTitulo)
                .toList();
        boolean aguardando = !blocos.isEmpty() && plano.status() == StatusPlano.RASCUNHO;
        return new ResumoDiario(hoje, aguardando, blocos, atrasadas);
    }
}
