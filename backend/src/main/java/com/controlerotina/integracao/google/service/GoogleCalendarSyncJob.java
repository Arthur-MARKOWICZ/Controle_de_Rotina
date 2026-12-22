package com.controlerotina.integracao.google.service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** Rede de segurança (design D9): reconcilia todas as conexões ATIVA, uma por vez. Ignora REVOGADA. */
@Component
public class GoogleCalendarSyncJob {

    private static final Logger log = LoggerFactory.getLogger(GoogleCalendarSyncJob.class);

    private final GoogleCalendarProperties properties;
    private final GoogleCalendarConexaoRepository repository;
    private final GoogleCalendarSyncService sync;
    private final Duration pausa;
    private final Counter falhas;

    @Autowired
    public GoogleCalendarSyncJob(GoogleCalendarProperties properties, GoogleCalendarConexaoRepository repository,
            GoogleCalendarSyncService sync, MeterRegistry meterRegistry) {
        this(properties, repository, sync, Duration.ofMillis(200), meterRegistry);
    }

    GoogleCalendarSyncJob(GoogleCalendarProperties properties, GoogleCalendarConexaoRepository repository,
            GoogleCalendarSyncService sync, Duration pausa, MeterRegistry meterRegistry) {
        this.properties = properties;
        this.repository = repository;
        this.sync = sync;
        this.pausa = pausa;
        this.falhas = meterRegistry.counter("rotina.job.falhas", "job", "google-calendar-sync");
    }

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    public void sincronizarTodas() {
        if (!properties.disponivel()) {
            return;
        }
        try {
            for (GoogleCalendarConexao conexao : repository.findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle.ATIVA)) {
                try {
                    sync.sincronizar(conexao.getUsuarioId());
                } catch (RuntimeException e) {
                    falhas.increment();
                    log.warn("Falha ao sincronizar uma conexão do Google Calendar: {}", e.getClass().getSimpleName());
                }
                pausar();
            }
        } catch (RuntimeException e) {
            falhas.increment();
            log.warn("Falha ao listar as conexões do Google Calendar: {}", e.getClass().getSimpleName());
        }
    }

    private void pausar() {
        if (pausa.isZero()) {
            return;
        }
        try {
            Thread.sleep(pausa);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
