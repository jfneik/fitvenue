# 下载阶段：MinIO 社区版已归档，使用 GitHub Releases 官方二进制。
# 当前仅拉取 linux/amd64，非 amd64 主机需自行调整；
# 网络受限时的手动放置方式见 docs/deploy.md。
FROM alpine:3.20 AS downloader
ARG MINIO_VERSION=RELEASE.2025-09-07T16-13-09Z
RUN apk add --no-cache curl ca-certificates \
    && curl -fsSL -o /minio \
       "https://github.com/minio/minio/releases/download/${MINIO_VERSION}/minio.linux-amd64.${MINIO_VERSION}" \
    && chmod +x /minio

FROM scratch
COPY --from=downloader /minio /usr/bin/minio

EXPOSE 9000 9001
ENTRYPOINT ["/usr/bin/minio"]
CMD ["server", "/data", "--console-address", ":9001"]
