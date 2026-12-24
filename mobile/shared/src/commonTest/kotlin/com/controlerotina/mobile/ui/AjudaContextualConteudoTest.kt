package com.controlerotina.mobile.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AjudaContextualConteudoTest {

    @Test
    fun cadaSecaoTemResumoEDuasOuTresDicas() {
        secoesAjudaMobile().forEach { secao ->
            val conteudo = ajudaContextualPorSecao(secao)
            assertNotNull(conteudo)
            assertTrue(conteudo.resumo.isNotBlank())
            assertTrue(conteudo.dicas.size in 2..3)
        }
    }

    @Test
    fun secoesDasCincoAbasEstaoPresentes() {
        assertEquals(
            listOf("tarefas", "plano", "habitos", "projetos", "decidir"),
            secoesAjudaMobile().take(5),
        )
    }

    @Test
    fun secaoDesconhecidaDevolveNulo() {
        assertNull(ajudaContextualPorSecao("videos"))
    }

    @Test
    fun secaoVaziaDevolveNulo() {
        assertNull(ajudaContextualPorSecao(""))
    }

    @Test
    fun telaEmpilhadaMapeiaParaASecaoCerta() {
        assertEquals("tarefas", secaoAjudaDaTelaEmpilhada("Tarefa"))
        assertEquals("tarefas", secaoAjudaDaTelaEmpilhada("Subtarefa"))
        assertEquals("habitos", secaoAjudaDaTelaEmpilhada("Lembretes"))
        assertEquals("decidir", secaoAjudaDaTelaEmpilhada("Para decidir"))
        assertEquals("habitos", secaoAjudaDaTelaEmpilhada("Novo hábito"))
    }

    @Test
    fun tituloDesconhecidoNaoInventaSecao() {
        assertNull(secaoAjudaDaTelaEmpilhada("Calendário"))
    }

    @Test
    fun abaPlanoMapeiaParaSecaoPlano() {
        assertEquals("plano", secaoAjudaDaAba("Plano"))
        assertEquals("tarefas", secaoAjudaDaAba("Tarefas"))
        assertNull(secaoAjudaDaAba("Calendário"))
    }

    @Test
    fun demaisAbasMapeiamParaASecaoCorrespondente() {
        assertEquals("plano", secaoAjudaDaAba("Hoje"))
        assertEquals("habitos", secaoAjudaDaAba("Hábitos"))
        assertEquals("projetos", secaoAjudaDaAba("Projetos"))
        assertEquals("decidir", secaoAjudaDaAba("Decidir"))
    }

    @Test
    fun demaisTelasEmpilhadasMapeiamParaASecaoCorrespondente() {
        assertEquals("perfil", secaoAjudaDaTelaEmpilhada("Perfil"))
        assertEquals("sugestoes", secaoAjudaDaTelaEmpilhada("Sugestões do GitHub"))
        assertEquals("projetos", secaoAjudaDaTelaEmpilhada("Projeto"))
        assertEquals("decidir", secaoAjudaDaTelaEmpilhada("Decidido"))
        assertEquals("habitos", secaoAjudaDaTelaEmpilhada("Editar hábito"))
    }

    @Test
    fun planoCitaTempoDeFocoNoXp() {
        val plano = ajudaContextualPorSecao("plano")
        assertNotNull(plano)
        assertTrue(plano.dicas.any { it.contains("tempo de foco") })
    }
}
