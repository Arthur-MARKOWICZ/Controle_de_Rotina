package com.controlerotina.projeto.dto;

import org.jspecify.annotations.Nullable;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.exc.MismatchedInputException;

@JsonDeserialize(using = AtualizarProjetoRequest.Deserializer.class)
public record AtualizarProjetoRequest(
        @Size(min = 1, max = 80)
        String nome,

        @Size(max = 500)
        String descricao,

        @Nullable
        List<UUID> tagIds,

        @Schema(hidden = true)
        boolean tagIdsPresente,

        @Nullable
        List<UUID> objetivoIds,

        @Schema(hidden = true)
        boolean objetivoIdsPresente,

        /** Repo do GitHub: ausente não mexe, {@code null} desliga, valor liga (id vindo da listagem). */
        @Nullable
        @Positive
        Long githubRepoId,

        @Schema(hidden = true)
        boolean githubRepoIdPresente,

        /** Criar tarefa ao abrir issue: ausente (ou {@code null}) não mexe. Exige repo ligado. */
        @Nullable
        Boolean githubCriarTarefaAuto,

        /** Criar issue ao criar tarefa: ausente (ou {@code null}) não mexe. Exige repo ligado e permissão. */
        @Nullable
        Boolean githubCriarIssueAuto,

        /**
         * Confirmação de exposição em repo público ao ligar {@code githubCriarIssueAuto}.
         * Só no pedido; não é persistido nem volta na resposta.
         */
        @Nullable
        Boolean githubCriarIssueAutoAckPublico,

        /** Algum campo {@code github*} veio no pedido, mesmo {@code null}: agente MCP não pode mandar. */
        @Schema(hidden = true)
        boolean githubPresente
) {
    public AtualizarProjetoRequest(
            String nome,
            String descricao,
            @Nullable List<UUID> tagIds,
            boolean tagIdsPresente,
            @Nullable List<UUID> objetivoIds,
            boolean objetivoIdsPresente,
            @Nullable Long githubRepoId,
            boolean githubRepoIdPresente,
            @Nullable Boolean githubCriarTarefaAuto,
            @Nullable Boolean githubCriarIssueAuto,
            @Nullable Boolean githubCriarIssueAutoAckPublico
    ) {
        this(nome, descricao, tagIds, tagIdsPresente, objetivoIds, objetivoIdsPresente,
                githubRepoId, githubRepoIdPresente, githubCriarTarefaAuto, githubCriarIssueAuto,
                githubCriarIssueAutoAckPublico,
                githubRepoIdPresente || githubCriarTarefaAuto != null || githubCriarIssueAuto != null
                        || githubCriarIssueAutoAckPublico != null);
    }

    public AtualizarProjetoRequest(
            String nome,
            String descricao,
            @Nullable List<UUID> tagIds,
            boolean tagIdsPresente,
            @Nullable List<UUID> objetivoIds,
            boolean objetivoIdsPresente,
            @Nullable Long githubRepoId,
            boolean githubRepoIdPresente,
            @Nullable Boolean githubCriarTarefaAuto,
            @Nullable Boolean githubCriarIssueAuto
    ) {
        this(nome, descricao, tagIds, tagIdsPresente, objetivoIds, objetivoIdsPresente,
                githubRepoId, githubRepoIdPresente, githubCriarTarefaAuto, githubCriarIssueAuto, null);
    }

    public AtualizarProjetoRequest(
            String nome,
            String descricao,
            @Nullable List<UUID> tagIds,
            boolean tagIdsPresente,
            @Nullable List<UUID> objetivoIds,
            boolean objetivoIdsPresente,
            @Nullable Long githubRepoId,
            boolean githubRepoIdPresente
    ) {
        this(nome, descricao, tagIds, tagIdsPresente, objetivoIds, objetivoIdsPresente,
                githubRepoId, githubRepoIdPresente, null, null, null);
    }

    public AtualizarProjetoRequest(
            String nome,
            String descricao,
            @Nullable List<UUID> tagIds,
            boolean tagIdsPresente,
            @Nullable List<UUID> objetivoIds,
            boolean objetivoIdsPresente
    ) {
        this(nome, descricao, tagIds, tagIdsPresente, objetivoIds, objetivoIdsPresente, null, false, null, null);
    }

    public AtualizarProjetoRequest {
        if (nome != null) {
            nome = nome.trim();
        }
        if (descricao != null) {
            descricao = descricao.trim();
        }
    }

    public static class Deserializer extends ValueDeserializer<AtualizarProjetoRequest> {

        @Override
        public AtualizarProjetoRequest deserialize(JsonParser p, DeserializationContext ctxt)
                throws JacksonException {
            JsonNode node = p.readValueAsTree();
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
            boolean githubRepoIdPresente = node.has("githubRepoId");
            return new AtualizarProjetoRequest(
                    texto(node, "nome"),
                    texto(node, "descricao"),
                    tagIds,
                    tagIdsPresente,
                    objetivoIds,
                    objetivoIdsPresente,
                    githubRepoIdPresente ? repoId(node.get("githubRepoId"), ctxt) : null,
                    githubRepoIdPresente,
                    booleano(node, "githubCriarTarefaAuto", ctxt),
                    booleano(node, "githubCriarIssueAuto", ctxt),
                    booleano(node, "githubCriarIssueAutoAckPublico", ctxt),
                    node.propertyNames().stream().anyMatch(campo -> campo.startsWith("github"))
            );
        }

        private static Boolean booleano(JsonNode node, String campo, DeserializationContext ctxt) {
            JsonNode valor = node.get(campo);
            if (valor == null || valor.isNull()) {
                return null;
            }
            if (!valor.isBoolean()) {
                throw MismatchedInputException.from(ctxt.getParser(), Boolean.class, campo + " deve ser true ou false");
            }
            return valor.booleanValue();
        }

        private static Long repoId(JsonNode valor, DeserializationContext ctxt) {
            if (valor == null || valor.isNull()) {
                return null;
            }
            if (!valor.isIntegralNumber() || !valor.canConvertToLong()) {
                throw MismatchedInputException.from(ctxt.getParser(), Long.class, "githubRepoId deve ser um número inteiro");
            }
            return valor.longValue();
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
    }
}
