#!/usr/bin/env bash
# 出图闸门：全局串行（4GB 机器，两个 Gradle 同时跑必 OOM）
# 用法: tools/shot.sh [--tests "com.focus.app.shot.ShotsTest"]
set -o pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2
GRADLE=/home/user/.toolchain/gradle-8.7/bin/gradle
FILTER="${1:-}"
if [ -n "$FILTER" ]; then ARG=(--tests "$FILTER"); else ARG=(); fi
exec flock -w 1800 /tmp/focusapp-build.lock \
  env JAVA_HOME=$JAVA_HOME $GRADLE :app:testDebugUnitTest "${ARG[@]}" -q --offline 2>/dev/null || \
  flock -w 1800 /tmp/focusapp-build.lock \
  env JAVA_HOME=$JAVA_HOME $GRADLE :app:testDebugUnitTest "${ARG[@]}" -q
