package com.controlerotina.mobile.api

import kotlinx.serialization.Serializable

// Modelos do formulário de hábito (H-06): criar, editar, excluir e os seletores de tag/objetivo.
// Espelham `HabitoResponse`, `CriarHabitoRequest`, `TagResponse` e `ObjetivoResponse` do contrato.

@Serializable
enum class StatusHabito { ATIVO, PAUSADO }

@Serializable
enum class StatusObjetivo { ATIVO, CONCLUIDO, ARQUIVADO }

@Serializable
data class TagResumo(val id: String, val nome: String, val cor: String)

@Serializable
data class ObjetivoResumo(val id: String, val titulo: String, val status: StatusObjetivo)

/** Hábito completo (`GET/POST/PATCH /habitos`), com o que o formulário precisa para editar. */
@Serializable
data class Habito(
    val id: String,
    val titulo: String,
    val tipo: TipoHabito,
    val status: StatusHabito,
    val diasSemana: List<DiaSemana> = emptyList(),
    val descricao: String? = null,
    val duracaoMinutos: Int? = null,
    val unidade: String? = null,
    val metaDiaria: Int? = null,
    val horarioPreferencial: String? = null,
    val lembretesMinutosAntes: List<Int> = emptyList(),
    val tags: List<TagResumo> = emptyList(),
    val objetivos: List<ObjetivoResumo> = emptyList(),
)

@Serializable
data class Tag(val id: String, val nome: String, val cor: String)

@Serializable
data class Objetivo(val id: String, val titulo: String, val status: StatusObjetivo)

/** `POST /habitos`. Sem valores padrão em campos obrigatórios: `encodeDefaults` é falso e eles sumiriam do JSON. */
@Serializable
data class CriarHabitoRequest(
    val titulo: String,
    val tipo: TipoHabito,
    val diasSemana: List<DiaSemana>,
    val lembretesMinutosAntes: List<Int>,
    val tagIds: List<String>,
    val objetivoIds: List<String>,
    val descricao: String? = null,
    val duracaoMinutos: Int? = null,
    val unidade: String? = null,
    val metaDiaria: Int? = null,
    val horarioPreferencial: String? = null,
)
