package com.controlerotina.integracao.slack.client;

/** Resultado do {@code oauth.v2.access}. */
public record AcessoSlack(String botToken, String teamId, String slackUserId) {

    @Override
    public String toString() {
        return "AcessoSlack[botToken=***, teamId=" + teamId + ", slackUserId=" + slackUserId + "]";
    }
}
