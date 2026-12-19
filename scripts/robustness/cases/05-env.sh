#!/usr/bin/env bash
# 场景组 5：配置 / 环境异常。玩家不会按我们的假设配置机器。
#
#   - 内存极小（启动器把 -Xmx 设成 64m）
#   - 非英文语言环境（中文/日文/土耳其，最后这个专治 i/I 大小写折叠）
#   - JAVA_HOME 指向不存在的目录
#   - 系统时间被改到 1970
#
# 期望不是「都得通过」，而是**说清楚**：容量不够就该说容量不够（而不是报「加载器内部缺陷」），
# 语言环境变了判决不该变，缺 JAVA_HOME 不该影响已经在跑的 JVM。
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-05-env}
rob_init

BASE_ARGS=(--mappings "$(native_path "$ROB_MAPPINGS")" --libraries "$(native_path "$ROB_LIBRARIES")"
           --version-json "$(native_path "$ROB_VERSION_JSON")")
HOST=$(native_path "$ROB_HOST")

# --- 5.1 堆极小。真实现场：低配机 + 启动器给的 -Xmx1G 以下。
rob_case_dir heap-64m
ROB_JVM_OPTS=(-Xmx64m)
rob_loader heap-64m "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_BASELINE_JAR")"
ROB_JVM_OPTS=()
rob_row env-heap-64m "REFUSED/明文「内存不足」（不许记成内部缺陷）" "-Xmx64m 装载真实制品"

rob_case_dir heap-16m
ROB_JVM_OPTS=(-Xmx16m)
rob_loader heap-16m "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_BASELINE_JAR")"
ROB_JVM_OPTS=()
rob_row env-heap-16m "REFUSED/明文「内存不足」（不许挂住）" "-Xmx16m 装载真实制品"

# --- 5.2 语言环境。判决不能跟着 locale 变。
#      tr-TR 是经典陷阱：`"I".toLowerCase()` 在土耳其语环境里变成 ı（无点 i），
#      拿它做码表/大小写归一的地方会在这台机器上唯独失败。
for loc in "zh:CN" "ja:JP" "tr:TR"; do
    lang=${loc%%:*}; country=${loc##*:}
    rob_case_dir "locale-$lang-$country"
    ROB_JVM_OPTS=(-Duser.language="$lang" -Duser.country="$country" -Duser.variant=)
    rob_loader "locale-$lang" "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_BASELINE_JAR")"
    ROB_JVM_OPTS=()
    rob_row "env-locale-$lang-$country" "PASS 且 gaps=4（与基线同）" "user.language=$lang user.country=$country"
done

# --- 5.3 JAVA_HOME 指向不存在的目录。已经在跑的 JVM 不该受影响；
#      它拷问的是「我们有没有在读这个变量去拼自己的路径」。
rob_case_dir java-home-missing
JAVA_HOME=/nonexistent/java-dir PATH="/usr/bin:/bin:$(dirname "$(command -v java)")" \
    rob_loader java-home-missing "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_BASELINE_JAR")"
rob_row env-java-home-missing "PASS 且 gaps=4（与基线同）" "JAVA_HOME=/nonexistent/java-dir"

# --- 5.4 系统时间被改到 1970。本机改系统时钟要管理员权限，而且会污染整机（构建缓存、日志、
#      证书校验都按时间走），代价远大于收益——所以这一格照实记未取到，
#      不用 -Duser.timezone 之类冒充（那改的是时区，不是时钟）。
rob_skip_row env-clock-1970 "判决不受墙上时钟影响（PASS 且 gaps=4）" \
    "改系统时钟需要管理员且会污染整机；未取到（时区不能代替时钟）"

printf 'stage %s done\n' "$ROB_STAGE"
