package com.controlerotina.config.ratelimit;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.util.AntPathMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> LIMITADOS = Set.of(
            "/auth/login", "/usuarios", "/auth/senha/esqueci", "/auth/senha/redefinir",
            "/auth/email/confirmar", "/auth/dispositivo/codigo");
    private static final String TOKEN = "/auth/dispositivo/token";
    private static final String CONSULTA = "/auth/dispositivo/autorizacoes/{userCode}";
    private static final List<String> DECISOES = List.of(CONSULTA + "/aprovar", CONSULTA + "/negar");
    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    /** Piso dos baldes de token e de consulta/decisao: 2 agentes por NAT (24/min) e uso humano cabem. */
    private static final int LIMITE_DISPOSITIVO = 30;

    private enum Balde { LOGIN, TOKEN, DECISAO }
    private static final JsonMapper PROBLEM_JSON = JsonMapper.builder().build();
    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);
    private static final long INTERVALO_AVISO_MILLIS = 60_000;
    // IPv4 curto ("172.16") e aceito por InetAddress.ofLiteral; aqui exige 4 octetos
    private static final Pattern IPV4 = Pattern.compile("[0-9]{1,3}(\\.[0-9]{1,3}){3}");
    private static final Pattern PREFIXO = Pattern.compile("[0-9]{1,3}");

    private final RateLimitProperties properties;
    private final EnumMap<Balde, IpRateLimiter> limiters = new EnumMap<>(Balde.class);
    private final List<IpAddressMatcher> proxiesConfiaveis;
    private final Clock clock;
    private final AtomicLong ultimoAviso;

    public AuthRateLimitFilter(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.ultimoAviso = new AtomicLong(clock.millis() - INTERVALO_AVISO_MILLIS);
        // valor invalido em trusted-proxies derruba a inicializacao (IllegalArgumentException), so com o limite habilitado
        this.proxiesConfiaveis = properties.enabled()
                ? properties.trustedProxies().stream().map(AuthRateLimitFilter::cidr).toList()
                : List.of();
        int login = Math.max(properties.requestsPerMinute(), 1);
        limiters.put(Balde.LOGIN, new IpRateLimiter(login, Duration.ofMinutes(1), clock));
        limiters.put(Balde.TOKEN, new IpRateLimiter(Math.max(login, LIMITE_DISPOSITIVO), Duration.ofMinutes(1), clock));
        limiters.put(Balde.DECISAO, new IpRateLimiter(Math.max(login, LIMITE_DISPOSITIVO), Duration.ofMinutes(1), clock));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.enabled()) {
            return true;
        }
        return balde(request) == null;
    }

    private static Balde balde(HttpServletRequest request) {
        String path = request.getServletPath();
        if (HttpMethod.GET.matches(request.getMethod())) {
            return MATCHER.match(CONSULTA, path) ? Balde.DECISAO : null;
        }
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return null;
        }
        if (TOKEN.equals(path)) {
            return Balde.TOKEN;
        }
        if (LIMITADOS.contains(path)) {
            return Balde.LOGIN;
        }
        return DECISOES.stream().anyMatch(p -> MATCHER.match(p, path)) ? Balde.DECISAO : null;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!limiters.get(balde(request)).tryAcquire(clientIp(request))) {
            writeTooManyRequests(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** X-Real-IP so vale se a conexao vem de loopback ou de trusted-proxies (Nginx do projeto) e for IP literal; X-Forwarded-For e forjavel e nao e usado. */
    private String clientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        InetAddress remote = literal(remoteAddr);
        String realIp = request.getHeader("X-Real-IP");
        if (remote != null && realIp != null) {
            InetAddress real = literal(realIp.trim());
            if (real != null) {
                if (proxyLocal(remote)) {
                    return chave(real);
                }
                avisarXRealIpDePeerNaoConfiavel(remote);
            }
        }
        return remote != null ? chave(remote) : (remoteAddr != null ? remoteAddr : "desconhecido");
    }

    /** No maximo 1 WARN por minuto; loga so o peer canonico, nunca o valor do cabecalho. */
    private void avisarXRealIpDePeerNaoConfiavel(InetAddress remote) {
        long ultimo = ultimoAviso.get();
        long now = clock.millis();
        if ((now < ultimo || now - ultimo >= INTERVALO_AVISO_MILLIS) && ultimoAviso.compareAndSet(ultimo, now)) {
            log.warn("X-Real-IP ignorado: conexao de peer fora de app.rate-limit.trusted-proxies ({})", chave(remote));
        }
    }

    private static InetAddress literal(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return InetAddress.ofLiteral(texto);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Chave canonica: sem zona IPv6 e IPv6 reduzido ao /64. */
    private static String chave(InetAddress addr) {
        byte[] b = addr.getAddress();
        // IPv4-mapeado vira Inet4Address no JDK; aqui so IPv6 puro: os 64 bits iniciais
        return b.length == 16 ? HexFormat.of().formatHex(b, 0, 8) + "/64" : addr.getHostAddress();
    }

    private boolean proxyLocal(InetAddress addr) {
        return addr.isLoopbackAddress() || proxiesConfiaveis.stream().anyMatch(c -> c.matches(addr.getHostAddress().replaceFirst("%.*$", "")));
    }

    /** Pre-valida o CIDR (4 octetos no IPv4, prefixo 1..max, sem /0) e delega o casamento ao Spring Security. */
    private static IpAddressMatcher cidr(String texto) {
        String[] partes = texto.trim().split("/", -1);
        boolean ipv6 = partes.length == 2 && partes[0].contains(":");
        InetAddress addr = partes.length == 2 && (ipv6 || IPV4.matcher(partes[0]).matches()) ? literal(partes[0]) : null;
        if (addr == null || !PREFIXO.matcher(partes[1]).matches()) {
            throw new IllegalArgumentException("app.rate-limit.trusted-proxies invalido (esperado CIDR): " + texto);
        }
        int max = addr.getAddress().length * 8;
        int prefixo = Integer.parseInt(partes[1]);
        if (prefixo < 1 || prefixo > max) {
            throw new IllegalArgumentException("app.rate-limit.trusted-proxies invalido (prefixo 1.." + max + "): " + texto);
        }
        return new IpAddressMatcher(texto.trim());
    }

    private static void writeTooManyRequests(HttpServletResponse response) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        problem.setTitle("Muitas tentativas");
        problem.setDetail("Limite de tentativas excedido. Aguarde um minuto e tente novamente.");
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        PROBLEM_JSON.writeValue(response.getOutputStream(), problem);
    }
}
