package com.controlerotina.usuario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.controlerotina.auth.service.EmailVerificacaoService;
import com.controlerotina.auth.service.RefreshTokenService;
import com.controlerotina.calendario.service.IcalFeedService;
import com.controlerotina.capacidade.service.CapacidadeSemanalService;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;
import com.controlerotina.shared.exception.EmailJaCadastradoException;
import com.controlerotina.usuario.dto.AtualizarMeRequest;
import com.controlerotina.usuario.dto.CadastroUsuarioRequest;
import com.controlerotina.usuario.dto.ExcluirContaRequest;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    private static final Instant AGORA = Instant.parse("2026-10-29T15:30:00Z");

    @Mock
    private IcalFeedService icalFeedService;
    @Mock
    UsuarioRepository usuarioRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    CapacidadeSemanalService capacidadeSemanalService;

    @Mock
    RefreshTokenService refreshTokenService;

    @Mock
    EmailVerificacaoService emailVerificacaoService;

    private UsuarioService usuarioService;
    private final List<Object> eventos = new ArrayList<>();

    @BeforeEach
    void setUp() {
        usuarioService = new UsuarioService(
                usuarioRepository,
                passwordEncoder,
                capacidadeSemanalService,
                Clock.fixed(AGORA, ZoneOffset.UTC),
                eventos::add,
                refreshTokenService,
                icalFeedService,
                emailVerificacaoService
        );
    }

    @Test
    void cadastrarDeveGravarCreatedAtEUpdatedAtComClock() {
        when(usuarioRepository.existsByEmail("ana@email.com")).thenReturn(false);
        when(passwordEncoder.encode("Senha@123")).thenReturn("hash");
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        usuarioService.cadastrar(new CadastroUsuarioRequest("Ana", "ana@email.com", "Senha@123"));

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(captor.capture());
        Usuario salvo = captor.getValue();

        assertThat(salvo.getCreatedAt()).isEqualTo(AGORA);
        assertThat(salvo.getUpdatedAt()).isEqualTo(AGORA);
    }

    @Test
    void atualizarMeDeveGravarUpdatedAtComClock() {
        UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Instant criadoEm = Instant.parse("2026-01-01T00:00:00Z");
        Usuario existente = new Usuario(id, "ana@email.com", "hash-atual", "Ana", criadoEm, criadoEm);

        when(usuarioRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existente));
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);

        usuarioService.atualizarMe(id, new AtualizarMeRequest("Senha@123", "Ana Silva", null, null));

        assertThat(existente.getUpdatedAt()).isEqualTo(AGORA);
        assertThat(existente.getCreatedAt()).isEqualTo(criadoEm);
        assertThat(existente.getNome()).isEqualTo("Ana Silva");
    }

    @Test
    void cadastrarDeveRejeitarEmailDuplicadoSemSalvar() {
        when(usuarioRepository.existsByEmail("ana@email.com")).thenReturn(true);

        assertThatThrownBy(() -> usuarioService.cadastrar(
                new CadastroUsuarioRequest("Ana", "Ana@email.com", "Senha@123")))
                .isInstanceOf(EmailJaCadastradoException.class)
                .satisfies(ex -> {
                    EmailJaCadastradoException erro = (EmailJaCadastradoException) ex;
                    assertThat(erro.getStatusCode().value()).isEqualTo(409);
                    assertThat(erro.getBody().getTitle()).isEqualTo("Email já cadastrado");
                    assertThat(erro.getBody().getProperties()).containsEntry("email", "ana@email.com");
                });
        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void atualizarMeDeveRejeitarSenhaAtualIncorretaSemAlterarNome() {
        UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Usuario existente = new Usuario(id, "ana@email.com", "hash-atual", "Ana", AGORA, AGORA);
        when(usuarioRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existente));
        when(passwordEncoder.matches("errada", "hash-atual")).thenReturn(false);

        assertThatThrownBy(() -> usuarioService.atualizarMe(
                id, new AtualizarMeRequest("errada", "Novo Nome", null, null)))
                .isInstanceOf(CredenciaisInvalidasException.class);
        assertThat(existente.getNome()).isEqualTo("Ana");
        assertThat(existente.getUpdatedAt()).isEqualTo(AGORA);
    }

    @Test
    void atualizarMeDeveRejeitarEmailDeOutroUsuario() {
        UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Usuario existente = new Usuario(id, "ana@email.com", "hash-atual", "Ana", AGORA, AGORA);
        when(usuarioRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existente));
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);
        when(usuarioRepository.existsByEmail("outro@email.com")).thenReturn(true);

        assertThatThrownBy(() -> usuarioService.atualizarMe(
                id, new AtualizarMeRequest("Senha@123", null, "outro@email.com", null)))
                .isInstanceOf(EmailJaCadastradoException.class);
        assertThat(existente.getEmail()).isEqualTo("ana@email.com");
    }

    @Test
    void buscarMeDeveRejeitarUsuarioInexistente() {
        UUID id = UUID.fromString("33333333-3333-3333-3333-333333333333");
        when(usuarioRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usuarioService.buscarMe(id))
                .isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void cadastrarDeveNormalizarEmailENome() {
        when(usuarioRepository.existsByEmail("ana@email.com")).thenReturn(false);
        when(passwordEncoder.encode("Senha@123")).thenReturn("hash");
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = usuarioService.cadastrar(
                new CadastroUsuarioRequest("  Ana  ", "  Ana@Email.com  ", "Senha@123"));

        assertThat(response.email()).isEqualTo("ana@email.com");
        assertThat(response.nome()).isEqualTo("Ana");
    }

    @Test
    void cadastrarDeveCriarCapacidadePadraoParaONovoUsuario() {
        when(usuarioRepository.existsByEmail("ana@email.com")).thenReturn(false);
        when(passwordEncoder.encode("Senha@123")).thenReturn("hash");
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        var resposta = usuarioService.cadastrar(new CadastroUsuarioRequest("Ana", "ana@email.com", "Senha@123"));

        verify(capacidadeSemanalService).criarPadraoInicial(resposta.id());
    }

    @Test
    void cadastrarComEmailDuplicadoNaoDeveCriarCapacidadePadrao() {
        when(usuarioRepository.existsByEmail("ana@email.com")).thenReturn(true);

        assertThatThrownBy(() -> usuarioService.cadastrar(
                new CadastroUsuarioRequest("Ana", "ana@email.com", "Senha@123")))
                .isInstanceOf(EmailJaCadastradoException.class);
        verify(capacidadeSemanalService, never()).criarPadraoInicial(any());
    }

    private static final UUID ID_EXCLUSAO = UUID.fromString("44444444-4444-4444-4444-444444444444");

    private Usuario usuarioParaExcluir() {
        Usuario existente = new Usuario(ID_EXCLUSAO, "ana@email.com", "hash-atual", "Ana", AGORA, AGORA);
        when(usuarioRepository.findById(ID_EXCLUSAO)).thenReturn(Optional.of(existente));
        return existente;
    }

    @Test
    void excluirContaDeveApagarQuandoSenhaCorreta() {
        usuarioParaExcluir();
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);
        when(usuarioRepository.excluirPorId(ID_EXCLUSAO)).thenReturn(1);

        usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest("Senha@123"));

        verify(usuarioRepository).excluirPorId(ID_EXCLUSAO);
        assertThat(eventos).containsExactly(new ContaExcluindoEvent(ID_EXCLUSAO));
    }

    @Test
    void excluirContaComSenhaErradaNaoDeveApagarNada() {
        usuarioParaExcluir();
        when(passwordEncoder.matches("errada", "hash-atual")).thenReturn(false);

        assertThatThrownBy(() -> usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest("errada")))
                .isInstanceOf(CredenciaisInvalidasException.class);
        verify(usuarioRepository, never()).excluirPorId(any());
        assertThat(eventos).isEmpty();
    }

    @Test
    void excluirContaComSenhaEmBrancoNaoDeveConsultarHashNemApagar() {
        usuarioParaExcluir();

        assertThatThrownBy(() -> usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest("  ")))
                .isInstanceOf(CredenciaisInvalidasException.class);
        verify(passwordEncoder, never()).matches(any(), anyString());
        verify(usuarioRepository, never()).excluirPorId(any());
    }

    @Test
    void excluirContaComSenhaNulaNaoDeveApagar() {
        usuarioParaExcluir();

        assertThatThrownBy(() -> usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest(null)))
                .isInstanceOf(CredenciaisInvalidasException.class);
        verify(usuarioRepository, never()).excluirPorId(any());
    }

    @Test
    void excluirContaDeUsuarioInexistenteDeveFalharSemApagar() {
        when(usuarioRepository.findById(ID_EXCLUSAO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest("Senha@123")))
                .isInstanceOf(CredenciaisInvalidasException.class);
        verify(usuarioRepository, never()).excluirPorId(any());
    }

    @Test
    void excluirContaJaApagadaPorChamadaConcorrenteDeveFalhar() {
        usuarioParaExcluir();
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);
        when(usuarioRepository.excluirPorId(ID_EXCLUSAO)).thenReturn(0);

        assertThatThrownBy(() -> usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest("Senha@123")))
                .isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void excluirContaDevePropagarFalhaDoBancoSemEngolir() {
        usuarioParaExcluir();
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);
        when(usuarioRepository.excluirPorId(ID_EXCLUSAO))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("fk"));

        assertThatThrownBy(() -> usuarioService.excluirConta(ID_EXCLUSAO, new ExcluirContaRequest("Senha@123")))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void atualizarMeDeveRevogarSessoesAoTrocarASenha() {
        UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Usuario existente = new Usuario(id, "ana@email.com", "hash-atual", "Ana", AGORA, AGORA);
        when(usuarioRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existente));
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);
        when(passwordEncoder.encode("Nova@1234")).thenReturn("hash-novo");

        usuarioService.atualizarMe(id, new AtualizarMeRequest("Senha@123", null, null, "Nova@1234"));

        assertThat(existente.getSenhaHash()).isEqualTo("hash-novo");
        verify(refreshTokenService).revogarTodos(id);
        verify(icalFeedService).desativar(id);
    }

    @Test
    void atualizarMeNaoDeveRevogarSessoesAoTrocarSoONome() {
        UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Usuario existente = new Usuario(id, "ana@email.com", "hash-atual", "Ana", AGORA, AGORA);
        when(usuarioRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existente));
        when(passwordEncoder.matches("Senha@123", "hash-atual")).thenReturn(true);

        usuarioService.atualizarMe(id, new AtualizarMeRequest("Senha@123", "Ana Silva", null, null));

        verify(refreshTokenService, never()).revogarTodos(any());
        verify(icalFeedService, never()).desativar(any());
    }

    @Test
    void atualizarMeNaoDeveRevogarSessoesComSenhaAtualErrada() {
        UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Usuario existente = new Usuario(id, "ana@email.com", "hash-atual", "Ana", AGORA, AGORA);
        when(usuarioRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existente));
        when(passwordEncoder.matches("errada", "hash-atual")).thenReturn(false);

        assertThatThrownBy(() -> usuarioService.atualizarMe(
                id, new AtualizarMeRequest("errada", null, null, "Nova@1234")))
                .isInstanceOf(CredenciaisInvalidasException.class);

        verify(refreshTokenService, never()).revogarTodos(any());
        verify(icalFeedService, never()).desativar(any());
        assertThat(existente.getSenhaHash()).isEqualTo("hash-atual");
    }
}
