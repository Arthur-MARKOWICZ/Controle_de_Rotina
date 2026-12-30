package com.controlerotina.usuario.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.usuario.entity.Usuario;

import jakarta.persistence.LockModeType;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    boolean existsByEmail(String email);

    Optional<Usuario> findByEmail(String email);

    List<Usuario> findByResumoEmailTrue();

    @Query("select u.id from Usuario u")
    List<UUID> listarIds();

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Usuario u set u.resumoEmail = :ativo where u.id = :id")
    int alterarResumoEmail(@Param("id") UUID id, @Param("ativo") boolean ativo);

    /** Reserva o envio do dia: devolve 0 se desligado ou se o dia (ou um posterior) já foi reservado. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Usuario u
               set u.resumoEmailEnviadoEm = :dia
             where u.id = :id and u.resumoEmail = true
               and (u.resumoEmailEnviadoEm is null or u.resumoEmailEnviadoEm < :dia)
            """)
    int marcarResumoEmail(@Param("id") UUID id, @Param("dia") LocalDate dia);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.email = :email")
    Optional<Usuario> findByEmailForUpdate(@Param("email") String email);

    /**
     * Apaga o usuário e, pelo ON DELETE CASCADE do banco (V29), tudo que pertence a ele.
     * Não carrega entidades: a cascata é do banco, não do JPA. Exige transação ativa: as FKs
     * internas (adiáveis) só são checadas no commit, quando as duas pontas já foram apagadas.
     */
    default int excluirPorId(UUID id) {
        adiarConstraintsAdiaveis();
        return apagarLinhaUsuario(id);
    }

    @Modifying
    @Query(value = "SET CONSTRAINTS ALL DEFERRED", nativeQuery = true)
    void adiarConstraintsAdiaveis();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Usuario u where u.id = :id")
    int apagarLinhaUsuario(@Param("id") UUID id);
}
