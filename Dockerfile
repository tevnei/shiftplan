FROM eclipse-temurin:21-jre-jammy@sha256:82f1bb6eea38a04669b8c8a2acd21112cf4048805e652729d5de7f62335cb31a

COPY VERSION /opt/VERSION
ADD server/build/distributions/server-*.tar /opt/
RUN set -eu; command -v curl; \
    set -- /opt/server-*; test "$#" = 1; \
    ln -s "/opt/server-$(tr -d '\r\n' < /opt/VERSION)" /opt/app; \
    test -x /opt/app/bin/server; \
    install -d -o 10001 -g 10001 -m 0750 /data

ENV SHIFTPLAN_DATABASE=/data/shiftplan.db SHIFTPLAN_PORT=8080
WORKDIR /opt/app
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=4s --start-period=20s --retries=3 \
    CMD curl -fsS --max-time 3 "http://127.0.0.1:${SHIFTPLAN_PORT}/health" || exit 1
ENTRYPOINT ["/opt/app/bin/server"]
