#!/usr/bin/env bash
# tools/gradlew_retry.sh — 有限重试的 Gradle 调用 wrapper。
#
# 背景：CI runner 上偶发仓库瞬时不可用（插件 / 依赖解析失败、502/503、连接重置、
# 读超时），这类失败与代码无关，间隔重跑即可恢复。main shots run 50508866144
# static job 首次即因 `org.jetbrains.kotlin.plugin.compose:2.5.0` 插件仓库瞬时
# 解析失败而红（非编译 / 测试失败）。本 wrapper 只对「网络 / 仓库解析类」失败重试，
# 编译错误、单测 / androidTest 失败等确定性失败立即退出，不浪费 CI 额度。
#
# 用法:
#   bash tools/gradlew_retry.sh <gradle 任务及参数...>
# 例:
#   bash tools/gradlew_retry.sh :app:assembleDebug --no-daemon --stacktrace
#
# 可调环境变量:
#   GRADLE_RETRY_MAX_ATTEMPTS  最大尝试次数（含首次），默认 3
#   GRADLE_RETRY_BACKOFF_1     第 1 次失败后退避秒数，默认 10
#   GRADLE_RETRY_BACKOFF_2     第 2 次失败后退避秒数，默认 30

set -uo pipefail

MAX_ATTEMPTS="${GRADLE_RETRY_MAX_ATTEMPTS:-3}"
BACKOFF_1="${GRADLE_RETRY_BACKOFF_1:-10}"
BACKOFF_2="${GRADLE_RETRY_BACKOFF_2:-30}"

# 仅在命中以下「瞬时网络 / 仓库解析」指纹时重试。指纹取自 Gradle 典型报错：
#   Could not resolve org.jetbrains.kotlin.plugin.compose:...:2.5.0.
#   Could not GET 'https://...'. Received status code 502 from server: Bad Gateway
#   Could not download ... / Could not transfer ...
#   Connection reset / Connection timed out / Read timed out / Unknown host
# 编译失败、断言失败、测试失败等确定性错误不在此列，立即退出。
TRANSIENT_PATTERNS=(
  "Could not resolve"
  "Could not GET"
  "Could not download"
  "Could not transfer"
  "Connection reset"
  "Connection timed out"
  "Read timed out"
  "Unknown host"
  "Plugin \[id:"
  "502 Bad Gateway"
  "503 Service Unavailable"
  "504 Gateway Timeout"
  "timed out"
)

is_transient_failure() {
  local log="$1" pattern
  for pattern in "${TRANSIENT_PATTERNS[@]}"; do
    if grep -Eq -- "$pattern" "$log"; then
      return 0
    fi
  done
  return 1
}

attempt=0
while true; do
  attempt=$((attempt + 1))
  log_file="$(mktemp -t gradlew-retry.XXXXXX.log)"
  echo "[gradlew-retry] attempt ${attempt}/${MAX_ATTEMPTS}: ./gradlew $*"

  ./gradlew "$@" 2>&1 | tee "$log_file"
  rc=${PIPESTATUS[0]}

  if [ "$rc" -eq 0 ]; then
    rm -f "$log_file"
    exit 0
  fi

  echo "[gradlew-retry] gradlew exit=${rc} (attempt ${attempt})"

  if [ "$attempt" -ge "$MAX_ATTEMPTS" ]; then
    echo "[gradlew-retry] 已达最大重试次数 ${MAX_ATTEMPTS}，不再重试（日志保留: ${log_file}）"
    exit "$rc"
  fi

  if ! is_transient_failure "$log_file"; then
    echo "[gradlew-retry] 失败非瞬时网络 / 仓库解析类，立即退出（不重试）。日志: ${log_file}"
    exit "$rc"
  fi

  wait_sec="$BACKOFF_1"
  if [ "$attempt" -ge 2 ]; then
    wait_sec="$BACKOFF_2"
  fi
  echo "[gradlew-retry] 命中瞬时失败指纹，等待 ${wait_sec}s 后重试..."
  sleep "$wait_sec"
  rm -f "$log_file"
done
