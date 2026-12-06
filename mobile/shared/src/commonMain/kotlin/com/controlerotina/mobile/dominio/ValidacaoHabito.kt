package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.Habito
import com.controlerotina.mobile.api.TipoHabito

/** Campos validáveis do formulário, na ordem em que aparecem na tela (e no `habitoForm.ts` web). */
enum class CampoHabito { TITULO, DESCRICAO, UNIDADE, META, DURACAO, DIAS, HORARIO }

/** O que o usuário digitou, como texto; conjuntos para que a ordem não conte (design D9). */
data class HabitoFormValores(
    val tipo: TipoHabito = TipoHabito.TEMPO,
    val titulo: String = "",
    val descricao: String = "",
    val duracao: String = "30",
    val unidade: String = "",
    val meta: String = "",
    val dias: Set<DiaSemana> = emptySet(),
    /** `HH:MM` ou vazio. */
    val horario: String = "",
    val lembretes: Set<Int> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val objetivoIds: Set<String> = emptySet(),
) {
    companion object {
        fun de(h: Habito) = HabitoFormValores(
            tipo = h.tipo,
            titulo = h.titulo,
            descricao = h.descricao.orEmpty(),
            duracao = (h.duracaoMinutos ?: 30).toString(),
            unidade = h.unidade.orEmpty(),
            meta = h.metaDiaria?.toString().orEmpty(),
            dias = h.diasSemana.toSet(),
            horario = h.horarioPreferencial?.take(5).orEmpty(),
            lembretes = h.lembretesMinutosAntes.toSet(),
            tagIds = h.tags.map { it.id }.toSet(),
            objetivoIds = h.objetivos.map { it.id }.toSet(),
        )
    }
}

data class ErroHabito(val campo: CampoHabito, val mensagem: String)

/** Mesmas regras e textos de `validarHabitoForm` (web); os limites são conferidos contra o contrato nos testes. */
object ValidacaoHabito {
    const val TITULO_MAX = 120
    const val DESCRICAO_MAX = 2000
    const val UNIDADE_MAX = 30
    const val META_MAX = 100_000
    const val DURACAO_MIN = 15

    val ANTECEDENCIAS_LEMBRETE = listOf(0, 5, 10)

    fun validar(v: HabitoFormValores): List<ErroHabito> = buildList {
        fun erro(campo: CampoHabito, mensagem: String) = add(ErroHabito(campo, mensagem))

        val titulo = v.titulo.trim()
        if (titulo.isEmpty()) erro(CampoHabito.TITULO, "Informe o título.")
        else if (titulo.length > TITULO_MAX) erro(CampoHabito.TITULO, "O título deve ter no máximo $TITULO_MAX caracteres.")

        if (v.descricao.trim().length > DESCRICAO_MAX) {
            erro(CampoHabito.DESCRICAO, "A descrição deve ter no máximo $DESCRICAO_MAX caracteres.")
        }

        if (v.tipo == TipoHabito.METRICA) {
            val unidade = v.unidade.trim()
            if (unidade.isEmpty()) erro(CampoHabito.UNIDADE, "Informe a unidade (ex.: páginas).")
            else if (unidade.length > UNIDADE_MAX) erro(CampoHabito.UNIDADE, "A unidade deve ter no máximo $UNIDADE_MAX caracteres.")
            val meta = v.meta.trim().toIntOrNull()
            if (meta == null || meta < 1 || meta > META_MAX) erro(CampoHabito.META, "Informe uma meta entre 1 e $META_MAX.")
        } else {
            val duracao = v.duracao.trim()
            val minutos = duracao.toIntOrNull()
            if (duracao.isEmpty()) erro(CampoHabito.DURACAO, "Informe a duração em minutos.")
            else if (minutos == null || minutos < DURACAO_MIN || minutos % 15 != 0) {
                erro(CampoHabito.DURACAO, "A duração deve ser no mínimo 15 minutos e múltiplo de 15.")
            }
        }

        if (v.dias.isEmpty()) erro(CampoHabito.DIAS, "Selecione pelo menos um dia da semana. Use os atalhos ou os dias.")

        if (v.horario.isNotEmpty() && !horarioValido(v.horario)) erro(CampoHabito.HORARIO, "Informe um horário válido.")
    }

    fun horarioValido(texto: String): Boolean {
        val m = Regex("""(\d{2}):(\d{2})""").matchEntire(texto) ?: return false
        return m.groupValues[1].toInt() in 0..23 && m.groupValues[2].toInt() in 0..59
    }
}

/** Valor que um campo mostra; erro some quando ele muda. */
fun HabitoFormValores.valorDe(campo: CampoHabito): Any = when (campo) {
    CampoHabito.TITULO -> titulo
    CampoHabito.DESCRICAO -> descricao
    CampoHabito.UNIDADE -> unidade
    CampoHabito.META -> meta
    CampoHabito.DURACAO -> duracao
    CampoHabito.DIAS -> dias
    CampoHabito.HORARIO -> horario
}

/** Dirty-check por conjunto: dias, tags, objetivos e lembretes em outra ordem não contam como alteração. */
fun formularioAlterado(inicial: HabitoFormValores, atual: HabitoFormValores): Boolean = inicial != atual

/** Atalhos de dias do formulário (iguais ao web). */
enum class AtalhoDias(val rotulo: String, val dias: Set<DiaSemana>) {
    TODOS("Todos os dias", DiaSemana.entries.toSet()),
    UTEIS("Dias úteis", DiaSemana.entries.take(5).toSet()),
    FIM_DE_SEMANA("Fins de semana", setOf(DiaSemana.SABADO, DiaSemana.DOMINGO)),
}

fun rotuloDia(d: DiaSemana) = when (d) {
    DiaSemana.SEGUNDA -> "Seg"
    DiaSemana.TERCA -> "Ter"
    DiaSemana.QUARTA -> "Qua"
    DiaSemana.QUINTA -> "Qui"
    DiaSemana.SEXTA -> "Sex"
    DiaSemana.SABADO -> "Sáb"
    DiaSemana.DOMINGO -> "Dom"
}

/** Digitação do horário: só dígitos, com os dois pontos inseridos sozinhos (`0730` → `07:30`). */
fun formatarHorarioDigitado(texto: String): String {
    val d = texto.filter(Char::isDigit).take(4)
    return if (d.length > 2) "${d.take(2)}:${d.drop(2)}" else d
}

fun rotuloAntecedencia(minutos: Int) = if (minutos == 0) "Na hora" else "$minutos min antes"
