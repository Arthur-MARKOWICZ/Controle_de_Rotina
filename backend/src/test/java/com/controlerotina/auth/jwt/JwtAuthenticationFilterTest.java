package com.controlerotina.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.service.AccessTokenRevogacaoService;
import com.controlerotina.usuario.repository.UsuarioRepository;

import jakarta.servlet.FilterChain;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final UUID USUARIO_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant EXPIRA = Instant.parse("2026-10-29T12:15:00Z");

    @Mock
    JwtService jwtService;

    @Mock
    AccessTokenRevogacaoService accessTokenRevogacaoService;

    @Mock
    UsuarioRepository usuarioRepository;

    private JwtAuthenticationFilter filter;
    private AtomicInteger chainCalls;
    private FilterChain countingChain;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(jwtService, accessTokenRevogacaoService, usuarioRepository);
        chainCalls = new AtomicInteger();
        countingChain = (request, response) -> chainCalls.incrementAndGet();
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deveAutenticarQuandoTokenValido() throws Exception {
        when(jwtService.extrairClaims("jwt-ok")).thenReturn(Optional.of(claims()));
        when(accessTokenRevogacaoService.estaRevogado("jti-1")).thenReturn(false);
        when(usuarioRepository.existsById(USUARIO_ID)).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-ok");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_CONTA_EXCLUIDA)).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(USUARIO_ID);
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarQuandoNaoHaHeaderAuthorization() throws Exception {
        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(jwtService, never()).extrairClaims(anyString());
        verify(usuarioRepository, never()).existsById(any());
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarQuandoBearerMalformado() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(jwtService, never()).extrairClaims(anyString());
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarQuandoEsquemaNaoEBearer() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Basic abc");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(jwtService, never()).extrairClaims(anyString());
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarQuandoTokenExpirado() throws Exception {
        when(jwtService.extrairClaims("jwt-expirado")).thenReturn(Optional.empty());

        filter.doFilter(comBearer("jwt-expirado"), new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(accessTokenRevogacaoService, never()).estaRevogado(anyString());
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarQuandoAssinaturaInvalida() throws Exception {
        when(jwtService.extrairClaims("jwt-assinatura")).thenReturn(Optional.empty());

        filter.doFilter(comBearer("jwt-assinatura"), new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarQuandoTokenRevogado() throws Exception {
        when(jwtService.extrairClaims("jwt-revogado")).thenReturn(Optional.of(claims()));
        when(accessTokenRevogacaoService.estaRevogado("jti-1")).thenReturn(true);

        filter.doFilter(comBearer("jwt-revogado"), new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveSobrescreverAutenticacaoJaPresente() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ja-autenticado", null)
        );

        filter.doFilter(comBearer("jwt-ok"), new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isEqualTo("ja-autenticado");
        verify(jwtService, never()).extrairClaims(anyString());
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void naoDeveAutenticarEDeveMarcarContaExcluidaQuandoUsuarioNaoExisteMais() throws Exception {
        when(jwtService.extrairClaims("jwt-orfao")).thenReturn(Optional.of(claims()));
        when(accessTokenRevogacaoService.estaRevogado("jti-1")).thenReturn(false);
        when(usuarioRepository.existsById(USUARIO_ID)).thenReturn(false);
        MockHttpServletRequest request = comBearer("jwt-orfao");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_CONTA_EXCLUIDA)).isEqualTo(Boolean.TRUE);
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void tokenRevogadoNaoDeveConsultarUsuarioNemMarcarContaExcluida() throws Exception {
        when(jwtService.extrairClaims("jwt-revogado")).thenReturn(Optional.of(claims()));
        when(accessTokenRevogacaoService.estaRevogado("jti-1")).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-revogado");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        verify(usuarioRepository, never()).existsById(any());
        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_CONTA_EXCLUIDA)).isNull();
    }

    @Test
    void tokenExpiradoNaoDeveMarcarContaExcluida() throws Exception {
        when(jwtService.extrairClaims("jwt-expirado")).thenReturn(Optional.empty());
        MockHttpServletRequest request = comBearer("jwt-expirado");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        verify(usuarioRepository, never()).existsById(any());
        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_CONTA_EXCLUIDA)).isNull();
    }

    // ---------- allowlist do agente MCP ----------

    private MockHttpServletResponse comoAgente(String metodo, String path) throws Exception {
        when(jwtService.extrairClaims("jwt-mcp")).thenReturn(Optional.of(claimsMcp()));
        when(accessTokenRevogacaoService.estaRevogado("jti-mcp")).thenReturn(false);
        when(usuarioRepository.existsById(USUARIO_ID)).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-mcp");
        request.setMethod(metodo);
        request.setServletPath(path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, countingChain);
        return response;
    }

    @ParameterizedTest
    @CsvSource({"GET,/tarefas", "POST,/tarefas", "POST,/tarefas/lote", "GET,/tarefas/abc", "PATCH,/tarefas/abc",
            "GET,/capacidades/resolvida", "POST,/capacidades/overrides",
            "GET,/planos", "POST,/planos/gerar", "POST,/planos/p1/blocos", "DELETE,/planos/p1/blocos/b1", "POST,/planos/p1/aprovar",
            "GET,/execucoes", "POST,/execucoes/iniciar", "POST,/execucoes/e1/concluir", "POST,/execucoes/e1/abortar",
            "GET,/historico/dia", "GET,/historico/semana", "GET,/me", "POST,/auth/refresh", "POST,/auth/logout",
            "GET,/habitos",
            "POST,/habitos",
            "GET,/habitos/7f000000-0000-0000-0000-000000000001",
            "PATCH,/habitos/7f000000-0000-0000-0000-000000000001",
            "GET,/habitos/do-dia",
            "POST,/habitos/7f000000-0000-0000-0000-000000000001/pausar",
            "POST,/habitos/7f000000-0000-0000-0000-000000000001/reativar",
            "POST,/habitos/7f000000-0000-0000-0000-000000000001/concluir-direto",
            "POST,/habitos/7f000000-0000-0000-0000-000000000001/metrica/lancamentos",
            "PUT,/habitos/7f000000-0000-0000-0000-000000000001/metrica/dia",
            "GET,/habitos/7f000000-0000-0000-0000-000000000001/historico",
            "GET,/decidir",
            "POST,/decidir",
            "GET,/decidir/7f000000-0000-0000-0000-000000000001",
            "PATCH,/decidir/7f000000-0000-0000-0000-000000000001",
            "POST,/decidir/7f000000-0000-0000-0000-000000000001/promover",
            "GET,/projetos",
            "POST,/projetos",
            "GET,/projetos/7f000000-0000-0000-0000-000000000001",
            "PATCH,/projetos/7f000000-0000-0000-0000-000000000001",
            "POST,/projetos/7f000000-0000-0000-0000-000000000001/arquivar",
            "POST,/projetos/7f000000-0000-0000-0000-000000000001/reativar",
            "GET,/objetivos",
            "POST,/objetivos",
            "GET,/objetivos/7f000000-0000-0000-0000-000000000001",
            "PATCH,/objetivos/7f000000-0000-0000-0000-000000000001",
            "POST,/objetivos/7f000000-0000-0000-0000-000000000001/concluir",
            "POST,/objetivos/7f000000-0000-0000-0000-000000000001/arquivar",
            "POST,/objetivos/7f000000-0000-0000-0000-000000000001/reabrir",
            "GET,/objetivos/7f000000-0000-0000-0000-000000000001/itens",
            "GET,/objetivos/7f000000-0000-0000-0000-000000000001/evolucao",
            "GET,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos",
            "POST,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos",
            "PATCH,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos/7f000000-0000-0000-0000-000000000002",
            "GET,/tags",
            "POST,/tags",
            "PATCH,/tags/7f000000-0000-0000-0000-000000000001"})
    void agenteMcpDeveAcessarRotasDaAllowlist(String metodo, String path) throws Exception {
        MockHttpServletResponse response = comoAgente(metodo, path);

        assertThat(response.getStatus()).isNotEqualTo(403);
        assertThat(chainCalls.get()).isEqualTo(1);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(USUARIO_ID);
    }

    @ParameterizedTest
    @CsvSource({"POST,/tarefas/abc/github-issue", "GET,/tarefas/abc/github-issue/previa", "DELETE,/tarefas/abc/github-issue",
            "POST,/tarefas/lote/previa-exclusao",
            "DELETE,/tarefas/abc", "POST,/tarefas/abc/iniciar", "POST,/tarefas/abc/restore", "PUT,/tarefas/ordem",
            "DELETE,/capacidades/overrides", "PATCH,/planos/p1", "DELETE,/execucoes/e1", "POST,/historico/dia",
            "PUT,/me", "DELETE,/me", "GET,/me/export", "POST,/usuarios", "GET,/integracoes/github",
            "POST,/auth/dispositivo/autorizacoes/WDJB-MJHT/aprovar", "GET,/auth/dispositivo/agentes",
            "DELETE,/auth/dispositivo/agentes/abc", "GET,/tarefasx", "POST,/me", "GET,/auth/refresh", "GET,/",
            "DELETE,/habitos/7f000000-0000-0000-0000-000000000001",
            "DELETE,/decidir/7f000000-0000-0000-0000-000000000001",
            "DELETE,/tags/7f000000-0000-0000-0000-000000000001",
            "DELETE,/projetos/7f000000-0000-0000-0000-000000000001",
            "DELETE,/objetivos/7f000000-0000-0000-0000-000000000001",
            "POST,/habitos/7f000000-0000-0000-0000-000000000001/restore",
            "PUT,/habitos/ordem",
            "PUT,/projetos/ordem",
            "POST,/habitos/7f000000-0000-0000-0000-000000000001/iniciar",
            "GET,/habitos/panorama",
            "GET,/habitos/7f000000-0000-0000-0000-000000000001/metrica/historico",
            "GET,/projetos/reservas",
            "GET,/projetos/7f000000-0000-0000-0000-000000000001/reservas",
            "POST,/projetos/7f000000-0000-0000-0000-000000000001/reservas",
            "PATCH,/projetos/7f000000-0000-0000-0000-000000000001/reservas/7f000000-0000-0000-0000-000000000002",
            "DELETE,/projetos/7f000000-0000-0000-0000-000000000001/reservas/7f000000-0000-0000-0000-000000000002",
            "GET,/projetos/7f000000-0000-0000-0000-000000000001/esperas",
            "POST,/projetos/7f000000-0000-0000-0000-000000000001/esperas",
            "DELETE,/projetos/7f000000-0000-0000-0000-000000000001/esperas/7f000000-0000-0000-0000-000000000002",
            "DELETE,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos/7f000000-0000-0000-0000-000000000002",
            "PUT,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos/7f000000-0000-0000-0000-000000000002",
            "GET,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos/7f000000-0000-0000-0000-000000000002",
            "PATCH,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos",
            "PATCH,/objetivos/7f000000-0000-0000-0000-000000000001/lancamentos/abc",
            "GET,/objetivos/abc/itens",
            "GET,/objetivos/abc/lancamentos",
            "POST,/objetivos/7f000000-0000-0000-0000-000000000001/itens",
            "POST,/objetivos/lote",
            "GET,/tags/7f000000-0000-0000-0000-000000000001"})
    void agenteMcpForaDaAllowlistDeveReceber403SemChamarOControlador(String metodo, String path) throws Exception {
        MockHttpServletResponse response = comoAgente(metodo, path);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains("\"title\":\"Agente sem permissão\"");
        assertThat(chainCalls.get()).isZero();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"POST,/tarefas/abc/github-issue", "GET,/tarefas/abc/github-issue/previa", "DELETE,/tarefas/abc",
            "PUT,/me", "DELETE,/me", "GET,/projetos", "GET,/auth/dispositivo/agentes",
            "POST,/auth/dispositivo/autorizacoes/WDJB-MJHT/aprovar"})
    void tokenWebNaoDeveSerRestringidoPelaAllowlist(String metodo, String path) throws Exception {
        when(jwtService.extrairClaims("jwt-ok")).thenReturn(Optional.of(claims()));
        when(accessTokenRevogacaoService.estaRevogado("jti-1")).thenReturn(false);
        when(usuarioRepository.existsById(USUARIO_ID)).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-ok");
        request.setMethod(metodo);
        request.setServletPath(path);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, countingChain);

        assertThat(response.getStatus()).isNotEqualTo(403);
        assertThat(chainCalls.get()).isEqualTo(1);
    }

    @Test
    void tokenMcpRevogadoDeveContinuarNaoAutenticadoEmVezDe403() throws Exception {
        when(jwtService.extrairClaims("jwt-mcp")).thenReturn(Optional.of(claimsMcp()));
        when(accessTokenRevogacaoService.estaRevogado("jti-mcp")).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-mcp");
        request.setMethod("PUT");
        request.setServletPath("/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, countingChain);

        assertThat(response.getStatus()).isNotEqualTo(403);
        assertThat(chainCalls.get()).isEqualTo(1);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    // ---------- marca de requisição de agente ----------

    @Test
    void deveMarcarRequisicaoDeAgenteNaRotaPermitida() throws Exception {
        when(jwtService.extrairClaims("jwt-mcp")).thenReturn(Optional.of(claimsMcp()));
        when(usuarioRepository.existsById(USUARIO_ID)).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-mcp");
        request.setMethod("GET");
        request.setServletPath("/me");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_AGENTE)).isEqualTo(Boolean.TRUE);
    }

    @Test
    void naoDeveMarcarRequisicaoWebComoAgente() throws Exception {
        when(jwtService.extrairClaims("jwt-ok")).thenReturn(Optional.of(claims()));
        when(usuarioRepository.existsById(USUARIO_ID)).thenReturn(true);
        MockHttpServletRequest request = comBearer("jwt-ok");

        filter.doFilter(request, new MockHttpServletResponse(), countingChain);

        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_AGENTE)).isNull();
    }

    private static JwtService.AccessClaims claimsMcp() {
        return new JwtService.AccessClaims(USUARIO_ID, "jti-mcp", EXPIRA, OrigemSessao.MCP);
    }

    private static JwtService.AccessClaims claims() {
        return new JwtService.AccessClaims(USUARIO_ID, "jti-1", EXPIRA);
    }

    private static MockHttpServletRequest comBearer(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return request;
    }
}
