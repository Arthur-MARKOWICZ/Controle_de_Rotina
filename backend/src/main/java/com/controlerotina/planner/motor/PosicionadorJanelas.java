package com.controlerotina.planner.motor;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Dá horário a blocos já alocados: first-fit, na ordem recebida, nos espaços livres das janelas de um
 * dia. Janelas encostadas formam um só espaço. Nada cruza a meia-noite.
 */
public final class PosicionadorJanelas {

    private PosicionadorJanelas() {
    }

    public record Trecho(LocalTime inicio, LocalTime fim) {
    }

    /** @return o início de cada duração; {@code null} para a que não cabe inteira. */
    public static List<LocalTime> posicionar(List<Trecho> janelas, List<Trecho> ocupados, List<Integer> duracoes) {
        List<int[]> livres = livres(janelas, ocupados);
        List<LocalTime> inicios = new ArrayList<>();
        for (int duracao : duracoes) {
            LocalTime inicio = null;
            for (int[] livre : livres) {
                if (livre[1] - livre[0] >= duracao) {
                    inicio = hora(livre[0]);
                    livre[0] += duracao;
                    break;
                }
            }
            inicios.add(inicio);
        }
        return inicios;
    }

    /**
     * Reparte a duração nos espaços livres, em ordem, com cada parte de pelo menos o piso de um bloco.
     *
     * @return as partes, ou lista vazia se não há como.
     */
    public static List<Trecho> dividir(List<Trecho> janelas, List<Trecho> ocupados, int duracao) {
        int piso = MotorAlocacao.PISO_BLOCO_MINUTOS;
        if (duracao < 2 * piso) {
            return List.of();
        }
        List<int[]> livres = livres(janelas, ocupados).stream().filter(l -> l[1] - l[0] >= piso).toList();
        List<int[]> usados = new ArrayList<>();
        int vagas = duracao / piso;
        int soma = 0;
        for (int i = 0; i < livres.size() && soma < duracao; i++) {
            int[] livre = livres.get(i);
            // Só usa o espaço se, com ele e os maiores que ainda vêm, der para completar a duração.
            int alcance = soma + livre[1] - livre[0] + livres.subList(i + 1, livres.size()).stream()
                    .map(l -> l[1] - l[0])
                    .sorted(Collections.reverseOrder())
                    .limit(Math.max(0, vagas - usados.size() - 1))
                    .mapToInt(Integer::intValue)
                    .sum();
            if (usados.size() < vagas && alcance >= duracao) {
                usados.add(livre);
                soma += livre[1] - livre[0];
            }
        }
        if (soma < duracao) {
            return List.of();
        }
        List<Trecho> partes = new ArrayList<>();
        int resta = duracao;
        for (int i = 0; i < usados.size(); i++) {
            int[] livre = usados.get(i);
            // Guarda o piso das partes seguintes (90 + 60 livres, bloco de 100: 70 + 30).
            int parte = Math.min(livre[1] - livre[0], resta - piso * (usados.size() - i - 1));
            partes.add(new Trecho(hora(livre[0]), hora(livre[0] + parte)));
            resta -= parte;
        }
        return partes;
    }

    private static List<int[]> livres(List<Trecho> janelas, List<Trecho> ocupados) {
        List<int[]> livres = new ArrayList<>();
        for (Trecho janela : janelas.stream().sorted(Comparator.comparing(Trecho::inicio)).toList()) {
            int inicio = minutos(janela.inicio());
            int[] anterior = livres.isEmpty() ? null : livres.getLast();
            if (anterior != null && anterior[1] >= inicio) {
                anterior[1] = Math.max(anterior[1], minutos(janela.fim()));
            } else {
                livres.add(new int[] {inicio, minutos(janela.fim())});
            }
        }
        for (Trecho ocupado : ocupados) {
            int de = minutos(ocupado.inicio());
            int ate = minutos(ocupado.fim());
            List<int[]> restantes = new ArrayList<>();
            for (int[] livre : livres) {
                if (de > livre[0]) {
                    restantes.add(new int[] {livre[0], Math.min(livre[1], de)});
                }
                if (ate < livre[1]) {
                    restantes.add(new int[] {Math.max(livre[0], ate), livre[1]});
                }
            }
            livres = restantes;
        }
        return livres;
    }

    private static int minutos(LocalTime hora) {
        return hora.toSecondOfDay() / 60;
    }

    private static LocalTime hora(int minutos) {
        return LocalTime.ofSecondOfDay(minutos * 60L);
    }
}
