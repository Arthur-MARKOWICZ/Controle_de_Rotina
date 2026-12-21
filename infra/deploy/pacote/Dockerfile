# Pacote de deploy: só arquivos. Contexto = diretório de staging montado por publicar-ghcr.sh
# (compose.yaml, VERSION, VERSION_FULL, IMAGENS.lock, registrar-versao.sh, rollback.sh, deploy-hook.sh).
FROM scratch
LABEL org.opencontainers.image.source=https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina
COPY compose.yaml VERSION VERSION_FULL IMAGENS.lock registrar-versao.sh rollback.sh deploy-hook.sh /
# `docker create` exige um comando mesmo em imagem scratch; nunca é executado.
CMD ["/deploy-hook.sh"]
