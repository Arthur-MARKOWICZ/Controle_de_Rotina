package com.controlerotina.calendario.dto;

import java.time.Instant;
import java.time.format.DateTimeFormatter;

import org.jspecify.annotations.Nullable;

import com.controlerotina.calendario.entity.IcalFeed;

public record IcalFeedResponse(
        boolean ativo,
        @Nullable String inicioDia,
        @Nullable Instant criadoEm
) {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    public static IcalFeedResponse from(IcalFeed feed) {
        String inicioDia = feed.getInicioDia() == null ? null : HORA.format(feed.getInicioDia());
        return new IcalFeedResponse(true, inicioDia, feed.getCreatedAt());
    }

    public static IcalFeedResponse inativo() {
        return new IcalFeedResponse(false, null, null);
    }
}
