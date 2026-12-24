package com.controlerotina.calendario;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.controlerotina.historico.PeriodoBRT;

/** iCalendar (RFC 5545) mínimo: só {@code VEVENT}s, horários em UTC. */
public final class IcalGerador {

    private static final DateTimeFormatter UTC =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final int OCTETOS_POR_LINHA = 75;

    private IcalGerador() {
    }

    public record Bloco(UUID id, String titulo, int duracaoMinutos, LocalTime horaInicio, boolean foraDaJanela) {

        public Bloco(UUID id, String titulo, int duracaoMinutos) {
            this(id, titulo, duracaoMinutos, null, false);
        }
    }

    /** {@code data} preenchida = dia inteiro; senão, {@code inicio} e {@code fim}. */
    public record Evento(String uid, String titulo, LocalDate data, Instant inicio, Instant fim) {

        public static Evento comHorario(String uid, String titulo, Instant inicio, Instant fim) {
            return new Evento(uid, titulo, null, inicio, fim);
        }
    }

    /**
     * Bloco com horário sai nele; o que não coube na janela fica fora. Os demais: sem {@code inicioDia},
     * dia inteiro; com ele, empilhados na ordem recebida (horário BRT).
     */
    public static List<Evento> eventosDoDia(LocalDate data, LocalTime inicioDia, List<Bloco> blocos) {
        List<Evento> eventos = new ArrayList<>();
        Instant inicio = inicioDia == null ? null : data.atTime(inicioDia).atZone(PeriodoBRT.ZONE).toInstant();
        for (Bloco bloco : blocos) {
            if (bloco.foraDaJanela()) {
                continue;
            }
            String uid = "bloco-" + bloco.id() + "@controle-rotina";
            if (bloco.horaInicio() != null) {
                Instant comeco = data.atTime(bloco.horaInicio()).atZone(PeriodoBRT.ZONE).toInstant();
                eventos.add(Evento.comHorario(
                        uid, bloco.titulo(), comeco, comeco.plusSeconds(bloco.duracaoMinutos() * 60L)));
            } else if (inicio == null) {
                String titulo = bloco.titulo() + " (" + bloco.duracaoMinutos() + " min)";
                eventos.add(new Evento(uid, titulo, data, null, null));
            } else {
                Instant fim = inicio.plusSeconds(bloco.duracaoMinutos() * 60L);
                eventos.add(Evento.comHorario(uid, bloco.titulo(), inicio, fim));
                inicio = fim;
            }
        }
        return eventos;
    }

    public static String gerar(List<Evento> eventos, Instant agora) {
        StringBuilder ics = new StringBuilder();
        linha(ics, "BEGIN:VCALENDAR");
        linha(ics, "VERSION:2.0");
        linha(ics, "PRODID:-//Controle Rotina//Feed iCal//PT-BR");
        for (Evento evento : eventos) {
            linha(ics, "BEGIN:VEVENT");
            linha(ics, "UID:" + evento.uid());
            linha(ics, "DTSTAMP:" + UTC.format(agora));
            if (evento.data() != null) {
                linha(ics, "DTSTART;VALUE=DATE:" + DateTimeFormatter.BASIC_ISO_DATE.format(evento.data()));
            } else {
                linha(ics, "DTSTART:" + UTC.format(evento.inicio()));
                linha(ics, "DTEND:" + UTC.format(evento.fim()));
            }
            linha(ics, "SUMMARY:" + escapar(evento.titulo()));
            linha(ics, "END:VEVENT");
        }
        linha(ics, "END:VCALENDAR");
        return ics.toString();
    }

    private static String escapar(String texto) {
        return texto.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replaceAll("\r\n|\r|\n", "\\\\n")
                .replaceAll("[\\p{Cntrl}&&[^\t]]", "");
    }

    /** Dobra em até 75 octetos UTF-8 sem partir um caractere; a continuação começa com espaço. */
    private static void linha(StringBuilder ics, String conteudo) {
        int octetos = 0;
        for (int i = 0; i < conteudo.length(); ) {
            int ponto = conteudo.codePointAt(i);
            int tamanho = ponto < 0x80 ? 1 : ponto < 0x800 ? 2 : ponto < 0x10000 ? 3 : 4;
            if (octetos + tamanho > OCTETOS_POR_LINHA) {
                ics.append("\r\n ");
                octetos = 1;
            }
            ics.appendCodePoint(ponto);
            octetos += tamanho;
            i += Character.charCount(ponto);
        }
        ics.append("\r\n");
    }
}
