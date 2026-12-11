#!/usr/bin/env bash
# 将共享配置推送到 Nacos（OpenAPI）。Nacos 未开启鉴权（演示环境默认关闭）。
# 用法：bash push-config.sh [nacos地址，默认 127.0.0.1:8848]
set -e

NACOS=${1:-127.0.0.1:8848}
DIR="$(cd "$(dirname "$0")" && pwd)"

push_config() {
  local dataId=$1
  local file=$2
  echo ">>> 推送 ${dataId} ..."
  # 先读入变量再提交：Windows 原生 curl 不认 content@/f/... 形式的路径
  local content
  content=$(cat "${file}")
  # --fail：HTTP 非 2xx 时返回非零退出码，避免"假成功"
  curl -s --fail -X POST "http://${NACOS}/nacos/v1/cs/configs" \
    --data-urlencode "dataId=${dataId}" \
    --data-urlencode "group=DEFAULT_GROUP" \
    --data-urlencode "type=yaml" \
    --data-urlencode "content=${content}"
  echo ""
}

push_config "fitvenue-shared.yaml" "${DIR}/fitvenue-shared.yaml"

echo "完成。可访问 http://${NACOS}/nacos（nacos/nacos）查看配置列表。"
