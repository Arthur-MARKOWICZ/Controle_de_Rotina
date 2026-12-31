package com.controlerotina.objetivo.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.entity.StatusObjetivo;

public final class ObjetivoSpecs {

    private ObjetivoSpecs() {
    }

    public static Specification<Objetivo> doUsuario(UUID usuarioId) {
        return (root, query, cb) -> cb.equal(root.get("usuarioId"), usuarioId);
    }

    public static Specification<Objetivo> comStatus(Collection<StatusObjetivo> status) {
        return (root, query, cb) -> root.get("status").in(status);
    }

    public static Specification<Objetivo> semPeriodo() {
        return (root, query, cb) -> cb.and(cb.isNull(root.get("inicio")), cb.isNull(root.get("prazo")));
    }

    /**
     * Metas cujo período toca o ano. Sem início, o período começa no mais cedo entre a criação e o prazo;
     * sem prazo, termina no encerramento ou segue aberto. Metas sem nenhuma das datas ficam de fora.
     * Os instantes são comparados com a virada do ano em BRT.
     */
    public static Specification<Objetivo> tocaAno(int ano) {
        LocalDate primeiro = LocalDate.of(ano, 1, 1);
        LocalDate ultimo = LocalDate.of(ano, 12, 31);
        Instant viradaInicial = primeiro.atStartOfDay(PeriodoBRT.ZONE).toInstant();
        Instant viradaFinal = ultimo.plusDays(1).atStartOfDay(PeriodoBRT.ZONE).toInstant();
        return (root, query, cb) -> {
            Path<LocalDate> inicio = root.get("inicio");
            Path<LocalDate> prazo = root.get("prazo");
            Predicate comecouAteOAno = cb.or(
                    cb.lessThanOrEqualTo(inicio, ultimo),
                    cb.and(cb.isNull(inicio), cb.or(
                            cb.lessThan(root.<Instant>get("createdAt"), viradaFinal),
                            cb.lessThanOrEqualTo(prazo, ultimo))));
            Predicate naoTerminouAntes = cb.or(
                    cb.greaterThanOrEqualTo(prazo, primeiro),
                    cb.and(cb.isNull(prazo), cb.or(
                            cb.isNull(root.get("encerradoEm")),
                            cb.greaterThanOrEqualTo(root.<Instant>get("encerradoEm"), viradaInicial))));
            Predicate comAlgumaData = cb.or(cb.isNotNull(inicio), cb.isNotNull(prazo));
            return cb.and(comecouAteOAno, naoTerminouAntes, comAlgumaData);
        };
    }
}
