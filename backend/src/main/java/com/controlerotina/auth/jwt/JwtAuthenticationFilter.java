package com.controlerotina.auth.jwt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.util.AntPathMatcher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.service.AccessTokenRevogacaoService;
import com.controlerotina.usuario.repository.UsuarioRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * Marcado no request quando o JWT é válido mas a conta não existe mais. O entry point do
     * {@code SecurityConfig} lê o atributo para responder 401 "Conta excluída".
     */
    public static final String ATRIBUTO_CONTA_EXCLUIDA = JwtAuthenticationFilter.class.getName() + ".contaExcluida";

    /** `title` do 401 de conta excluída: os clientes (web, Android, MCP) comparam com este texto exato. */
    public static final String TITULO_CONTA_EXCLUIDA = "Conta excluída";

    public static final String DETALHE_CONTA_EXCLUIDA = "Esta conta foi excluída.";

    /** `title` do 403 de agente MCP fora da allowlist. */
    public static final String TITULO_AGENTE_SEM_PERMISSAO = "Agente sem permissão";

    /** Marcado no request autenticado com token {@code origem=MCP}; controllers aplicam restrições extras. */
    public static final String ATRIBUTO_AGENTE = "com.controlerotina.auth.agente";

    /** Id das rotas de rotina: só UUID, para {@code /projetos/reservas} e {@code /habitos/panorama} ficarem de fora. */
    private static final String UUID_REGEX = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    private static final String ID = "/{id:" + UUID_REGEX + "}";

    /** Método + caminho que {@code mcp/src/api-client.ts} chama (design D10); nada de github-issue nem DELETE de tarefa. */
    private static final List<String[]> ROTAS_AGENTE = List.of(
            new String[] {"GET", "/me"},
            new String[] {"POST", "/auth/refresh"}, new String[] {"POST", "/auth/logout"},
            new String[] {"GET", "/tarefas"}, new String[] {"POST", "/tarefas"},
            new String[] {"POST", "/tarefas/lote"},
            new String[] {"GET", "/tarefas/{id}"}, new String[] {"PATCH", "/tarefas/{id}"},
            new String[] {"GET", "/capacidades/resolvida"}, new String[] {"POST", "/capacidades/overrides"},
            new String[] {"GET", "/planos"}, new String[] {"POST", "/planos/gerar"},
            new String[] {"POST", "/planos/{id}/blocos"}, new String[] {"DELETE", "/planos/{id}/blocos/{blocoId}"},
            new String[] {"POST", "/planos/{id}/aprovar"},
            new String[] {"GET", "/execucoes"}, new String[] {"POST", "/execucoes/iniciar"},
            new String[] {"POST", "/execucoes/{id}/concluir"}, new String[] {"POST", "/execucoes/{id}/abortar"},
            new String[] {"GET", "/historico/dia"}, new String[] {"GET", "/historico/semana"},
            new String[] {"GET", "/habitos"}, new String[] {"POST", "/habitos"}, new String[] {"GET", "/habitos/do-dia"},
            new String[] {"GET", "/habitos" + ID}, new String[] {"PATCH", "/habitos" + ID},
            new String[] {"POST", "/habitos" + ID + "/pausar"}, new String[] {"POST", "/habitos" + ID + "/reativar"},
            new String[] {"POST", "/habitos" + ID + "/concluir-direto"},
            new String[] {"POST", "/habitos" + ID + "/metrica/lancamentos"},
            new String[] {"PUT", "/habitos" + ID + "/metrica/dia"}, new String[] {"GET", "/habitos" + ID + "/historico"},
            new String[] {"GET", "/decidir"}, new String[] {"POST", "/decidir"},
            new String[] {"GET", "/decidir" + ID}, new String[] {"PATCH", "/decidir" + ID},
            new String[] {"POST", "/decidir" + ID + "/promover"},
            new String[] {"GET", "/projetos"}, new String[] {"POST", "/projetos"},
            new String[] {"GET", "/projetos" + ID}, new String[] {"PATCH", "/projetos" + ID},
            new String[] {"POST", "/projetos" + ID + "/arquivar"}, new String[] {"POST", "/projetos" + ID + "/reativar"},
            new String[] {"GET", "/objetivos"}, new String[] {"POST", "/objetivos"},
            new String[] {"GET", "/objetivos" + ID}, new String[] {"PATCH", "/objetivos" + ID},
            new String[] {"POST", "/objetivos" + ID + "/concluir"}, new String[] {"POST", "/objetivos" + ID + "/arquivar"},
            new String[] {"POST", "/objetivos" + ID + "/reabrir"},
            new String[] {"GET", "/objetivos" + ID + "/itens"}, new String[] {"GET", "/objetivos" + ID + "/evolucao"},
            new String[] {"GET", "/objetivos" + ID + "/lancamentos"}, new String[] {"POST", "/objetivos" + ID + "/lancamentos"},
            new String[] {"PATCH", "/objetivos" + ID + "/lancamentos/{lancamentoId:" + UUID_REGEX + "}"},
            new String[] {"GET", "/tags"}, new String[] {"POST", "/tags"}, new String[] {"PATCH", "/tags" + ID});
    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final JsonMapper PROBLEM_JSON = JsonMapper.builder().build();

    private final JwtService jwtService;
    private final AccessTokenRevogacaoService accessTokenRevogacaoService;
    private final UsuarioRepository usuarioRepository;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            AccessTokenRevogacaoService accessTokenRevogacaoService,
            UsuarioRepository usuarioRepository
    ) {
        this.jwtService = jwtService;
        this.accessTokenRevogacaoService = accessTokenRevogacaoService;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        AtomicBoolean negarAgente = new AtomicBoolean();
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith(BEARER_PREFIX)) {
                String token = header.substring(BEARER_PREFIX.length()).trim();
                jwtService.extrairClaims(token).ifPresent(claims -> {
                    if (accessTokenRevogacaoService.estaRevogado(claims.jti())) {
                        return;
                    }
                    // Um JWT nosso só existe para um usuário que já existiu: sub ausente = conta excluída.
                    if (!usuarioRepository.existsById(claims.usuarioId())) {
                        request.setAttribute(ATRIBUTO_CONTA_EXCLUIDA, Boolean.TRUE);
                        return;
                    }
                    if (claims.origem() == OrigemSessao.MCP && !agentePermitido(request)) {
                        negarAgente.set(true);
                        return;
                    }
                    if (claims.origem() == OrigemSessao.MCP) {
                        request.setAttribute(ATRIBUTO_AGENTE, Boolean.TRUE);
                    }
                    var authentication = new UsernamePasswordAuthenticationToken(
                            claims.usuarioId(),
                            null,
                            List.of()
                    );
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                });
            }
        }
        if (negarAgente.get()) {
            ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
            problem.setTitle(TITULO_AGENTE_SEM_PERMISSAO);
            problem.setDetail("Sessões de agente MCP não acessam esta rota (sem excluir itens, integrações como GitHub ou mudanças na conta).");
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            PROBLEM_JSON.writeValue(response.getOutputStream(), problem);
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** Allowlist do agente MCP (design D10); tudo fora dela é 403. */
    static boolean agentePermitido(HttpServletRequest request) {
        String path = request.getServletPath();
        String method = request.getMethod();
        return ROTAS_AGENTE.stream().anyMatch(r -> r[0].equals(method) && MATCHER.match(r[1], path));
    }
}
