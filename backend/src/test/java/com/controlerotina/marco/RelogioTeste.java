package com.controlerotina.marco;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Relógio parado que o teste move à mão. */
public class RelogioTeste extends Clock {

    public volatile Instant agora;

    public RelogioTeste(Instant agora) {
        this.agora = agora;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(agora, zone);
    }

    @Override
    public Instant instant() {
        return agora;
    }
}
