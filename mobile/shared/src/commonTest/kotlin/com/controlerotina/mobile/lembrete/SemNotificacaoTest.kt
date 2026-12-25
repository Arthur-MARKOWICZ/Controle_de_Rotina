package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.DestinoLembrete
import com.controlerotina.mobile.dominio.Notificacao
import com.controlerotina.mobile.dominio.TipoLembrete
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.time.Instant

class SemNotificacaoTest {
    private val agora = Instant.parse("2026-12-25T12:00:00Z")

    @Test
    fun naoConcedeNemAgendaNada() = runTest {
        assertFalse(SemNotificacao.permitido())
        assertFalse(SemNotificacao.concedida())
        assertFalse(SemNotificacao.solicitar())
        SemNotificacao.exibir(Notificacao(TipoLembrete.RESUMO, "t", "c", DestinoLembrete.PLANO))
        SemNotificacao.limparTodas()
        SemNotificacao.agendar(TipoLembrete.RESUMO, agora)
        SemNotificacao.cancelar(TipoLembrete.RESUMO)
        SemNotificacao.cancelarTodos()
        SemNotificacao.agendar(LocalTime(8, 0), agora)
        SemNotificacao.cancelar(LocalTime(8, 0))
        SemNotificacao.agendar("h1", agora)
        SemNotificacao.cancelar("h1")
        SemNotificacao.agendarDiario(agora)
        SemNotificacao.cancelarDiario()
        SemNotificacao.abrirConfiguracoes()
    }
}
