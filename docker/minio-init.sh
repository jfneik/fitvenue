#!/usr/bin/env bash
# MinIO 桶初始化（容器版/宿主机版 MinIO 通用，endpoint 均为 127.0.0.1:9000）
# 依赖：宿主机 mc 客户端（PATH 中可直接调用，或用 MC 环境变量指定路径；安装见 docs/deploy.md），
# 或 docker compose --profile minio run --rm minio-init
set -e
MC=${MC:-mc}
MINIO_USER=${MINIO_ROOT_USER:-minioadmin}
MINIO_PASS=${MINIO_ROOT_PASSWORD:-minioadmin}
"$MC" alias set fitvenue http://127.0.0.1:9000 "$MINIO_USER" "$MINIO_PASS"
"$MC" mb --ignore-existing fitvenue/fitvenue
"$MC" anonymous set download fitvenue/fitvenue
echo "MinIO bucket [fitvenue] initialized"
