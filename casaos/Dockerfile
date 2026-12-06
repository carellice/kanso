# Server di sync di Kanso: un solo file Node, senza dipendenze. Salva la configurazione in /data.
FROM node:24-alpine
WORKDIR /app
COPY server.js ./
ENV NODE_ENV=production DATA_DIR=/data PORT=8790
VOLUME /data
USER node
HEALTHCHECK --interval=60s --timeout=5s --start-period=10s CMD wget -qO- "http://127.0.0.1:${PORT}/health" >/dev/null || exit 1
CMD ["node", "server.js"]
