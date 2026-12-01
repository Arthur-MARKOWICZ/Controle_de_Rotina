package com.controlerotina.tarefa.entity;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Vínculo validado entre tarefa e issue do GitHub: repo em minúsculas no formato da V30, número e id
 * maiores que zero e URL em {@code https://github.com/}. Único lugar com essas regras; usado pela
 * entidade e pelo UPDATE condicional da criação de issue.
 */
public record VinculoIssueGithub(String repo, int numero, String url, long issueId) {

    private static final Pattern REPO_GITHUB = Pattern.compile("^[a-z0-9._-]+/[a-z0-9._-]+$");
    private static final String PREFIXO_URL_GITHUB = "https://github.com/";

    /**
     * @throws IllegalArgumentException repo fora de {@code owner/nome}, número ou id menor que 1,
     *         ou URL fora de {@code https://github.com/}
     */
    public static VinculoIssueGithub validar(String repo, int numero, String url, long issueId) {
        String repoNormalizado = repo == null ? null : repo.trim().toLowerCase(Locale.ROOT);
        if (repoNormalizado == null || !REPO_GITHUB.matcher(repoNormalizado).matches()) {
            throw new IllegalArgumentException("Repositório GitHub inválido: " + repo);
        }
        if (numero < 1) {
            throw new IllegalArgumentException("Número de issue inválido: " + numero);
        }
        if (issueId < 1) {
            throw new IllegalArgumentException("Id de issue inválido: " + issueId);
        }
        if (url == null || !url.startsWith(PREFIXO_URL_GITHUB)) {
            throw new IllegalArgumentException("URL de issue inválida: " + url);
        }
        return new VinculoIssueGithub(repoNormalizado, numero, url, issueId);
    }
}
