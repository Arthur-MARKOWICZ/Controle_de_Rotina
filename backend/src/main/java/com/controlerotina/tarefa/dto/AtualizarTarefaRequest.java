package com.controlerotina.tarefa.dto;

import org.jspecify.annotations.Nullable;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.Recorrencia;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.validation.DuracaoMinutosValida;

import jakarta.validation.constraints.Size;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

@JsonDeserialize(using = AtualizarTarefaRequest.Deserializer.class)
public record AtualizarTarefaRequest(
        @Size(max = 120)
        String titulo,

        @Size(max = 2000)
        String descricao,

        Prioridade prioridade,

        Instant prazo,

        StatusTarefa status,

        @DuracaoMinutosValida
        Integer duracaoMinutos,

        @Nullable
        UUID projetoId,

        @Schema(hidden = true)
        boolean projetoIdPresente,

        @Nullable
        List<UUID> tagIds,

        @Schema(hidden = true)
        boolean tagIdsPresente,

        @Nullable
        List<UUID> objetivoIds,

        @Schema(hidden = true)
        boolean objetivoIdsPresente,

        @Nullable
        Recorrencia recorrencia,

        @Schema(hidden = true)
        boolean recorrenciaPresente,

        Boolean recorrenciaCopiarSubtarefas,

        Boolean proximaOcorrencia
) {
    public AtualizarTarefaRequest {
        if (titulo != null) {
            titulo = titulo.trim();
        }
        if (descricao != null) {
            descricao = descricao.trim();
        }
    }

    public static class Deserializer extends ValueDeserializer<AtualizarTarefaRequest> {

        @Override
        public AtualizarTarefaRequest deserialize(JsonParser p, DeserializationContext ctxt)
                throws JacksonException {
            JsonNode node = p.readValueAsTree();
            boolean projetoIdPresente = node.has("projetoId");
            UUID projetoId = null;
            if (projetoIdPresente && !node.get("projetoId").isNull()) {
                projetoId = UUID.fromString(node.get("projetoId").asString());
            }
            boolean tagIdsPresente = node.has("tagIds");
            List<UUID> tagIds = null;
            if (tagIdsPresente) {
                tagIds = uuids(node.get("tagIds"));
            }
            boolean objetivoIdsPresente = node.has("objetivoIds");
            List<UUID> objetivoIds = null;
            if (objetivoIdsPresente) {
                objetivoIds = uuids(node.get("objetivoIds"));
            }
            return new AtualizarTarefaRequest(
                    texto(node, "titulo"),
                    texto(node, "descricao"),
                    enumOuNulo(ctxt, node, "prioridade", Prioridade.class),
                    instantOuNulo(node, "prazo"),
                    enumOuNulo(ctxt, node, "status", StatusTarefa.class),
                    inteiroOuNulo(node, "duracaoMinutos"),
                    projetoId,
                    projetoIdPresente,
                    tagIds,
                    tagIdsPresente,
                    objetivoIds,
                    objetivoIdsPresente,
                    enumOuNulo(ctxt, node, "recorrencia", Recorrencia.class),
                    node.has("recorrencia"),
                    booleanoOuNulo(node, "recorrenciaCopiarSubtarefas"),
                    booleanoOuNulo(node, "proximaOcorrencia")
            );
        }

        private static List<UUID> uuids(JsonNode valor) {
            if (valor == null || valor.isNull()) {
                return List.of();
            }
            List<UUID> ids = new ArrayList<>();
            for (JsonNode item : valor) {
                if (item != null && !item.isNull()) {
                    ids.add(UUID.fromString(item.asString()));
                }
            }
            return ids;
        }

        private static String texto(JsonNode node, String campo) {
            JsonNode valor = node.get(campo);
            if (valor == null || valor.isNull()) {
                return null;
            }
            return valor.asString();
        }

        private static Integer inteiroOuNulo(JsonNode node, String campo) {
            JsonNode valor = node.get(campo);
            if (valor == null || valor.isNull()) {
                return null;
            }
            return valor.asInt();
        }

        private static Boolean booleanoOuNulo(JsonNode node, String campo) {
            JsonNode valor = node.get(campo);
            if (valor == null || valor.isNull()) {
                return null;
            }
            return valor.asBoolean();
        }

        private static Instant instantOuNulo(JsonNode node, String campo) {
            JsonNode valor = node.get(campo);
            if (valor == null || valor.isNull()) {
                return null;
            }
            return Instant.parse(valor.asString());
        }

        private static <E extends Enum<E>> E enumOuNulo(
                DeserializationContext ctxt, JsonNode node, String campo, Class<E> tipo) {
            JsonNode valor = node.get(campo);
            if (valor == null || valor.isNull()) {
                return null;
            }
            try {
                return Enum.valueOf(tipo, valor.asString());
            } catch (IllegalArgumentException e) {
                // sem isto o valor desconhecido vira 500 em vez de 400
                throw ctxt.weirdStringException(valor.asString(), tipo, "valor desconhecido");
            }
        }
    }
}
