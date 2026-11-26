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
        boolean githubRepoIdPresente
) {
    public AtualizarProjetoRequest(
            String nome,
            String descricao,
            @Nullable List<UUID> tagIds,
            boolean tagIdsPresente,
            @Nullable List<UUID> objetivoIds,
            boolean objetivoIdsPresente
    ) {
        this(nome, descricao, tagIds, tagIdsPresente, objetivoIds, objetivoIdsPresente, null, false);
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
                    githubRepoIdPresente
            );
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
