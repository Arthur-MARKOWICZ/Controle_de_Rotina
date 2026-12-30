package com.controlerotina.marco.job;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.marco.service.MarcoConcessaoService;
import com.controlerotina.shared.lock.PostgresAdvisoryLock;
import com.controlerotina.usuario.repository.UsuarioRepository;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** Verifica os marcos de todos os usuários, às 04:00. Rodada perdida se corrige na seguinte. */
@Component
public class MarcoJob {

    static final long LOCK_MARCOS = 419_218_009L;

    private static final Logger log = LoggerFactory.getLogger(MarcoJob.class);

    private final UsuarioRepository usuarios;
    private final MarcoConcessaoService concessao;
    private final PostgresAdvisoryLock lock;
    private final Counter falhas;

    public MarcoJob(UsuarioRepository usuarios, MarcoConcessaoService concessao, PostgresAdvisoryLock lock,
            MeterRegistry meterRegistry) {
        this.usuarios = usuarios;
        this.concessao = concessao;
        this.lock = lock;
        this.falhas = meterRegistry.counter("rotina.job.falhas", "job", "marcos");
    }

    // shortcut: percorre todos os usuários e todo o histórico; paginar quando a rodada passar de alguns minutos.
    @Scheduled(cron = "0 0 4 * * *", zone = PeriodoBRT.ZONE_ID)
    public void verificarMarcos() {
        lock.tryWithLock(LOCK_MARCOS, () -> usuarios.listarIds().forEach(this::verificar));
    }

    private void verificar(UUID usuarioId) {
        try {
            concessao.verificar(usuarioId);
        } catch (Exception e) {
            falhas.increment();
            // Só o tipo: a mensagem da exceção pode carregar conteúdo do usuário.
            log.error("Falha ao verificar marcos do usuario {}: {}", usuarioId, e.getClass().getSimpleName());
        }
    }
}
