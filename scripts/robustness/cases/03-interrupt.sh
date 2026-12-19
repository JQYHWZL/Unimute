#!/usr/bin/env bash
# 场景组 3：中途打断。玩家关窗口、任务管理器结束进程、拔盘、磁盘满。
#
# 这一组判的不是「被杀的进程有没有判决行」——被 SIGKILL 的进程本来就不会有。
# 判的是两件事：
#   ① 被杀掉的那次，进程真的死了（不挂后台、不吐 `Exception in thread "main"`）；
#   ② 紧接着重跑一次必须**正常**：没有留下让下一次启动崩坏的状态（半截文件、坏报告、锁）。
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-03-interrupt}
rob_init

BASE_ARGS=(--mappings "$(native_path "$ROB_MAPPINGS")" --libraries "$(native_path "$ROB_LIBRARIES")"
           --version-json "$(native_path "$ROB_VERSION_JSON")")
HOST=$(native_path "$ROB_HOST")

# 一批**互不相同**的真实制品：单次装载要几十秒，足够在中途下手。
# 两条都踩过：拿同一件的 N 份副本会先撞 MOD_ID_DUPLICATE 秒退；拿最小那几件会在十几秒内判完。
# 两种情形都让「中途打断」根本没发生，而结果看起来一样。这里取语料里**最大**的 4 件。
stage_batch() {
    local dir=$1
    mkdir -p "$dir"
    if [ -n "${ROB_BATCH_DIR:-}" ] && [ -d "$ROB_BATCH_DIR" ]; then
        local i=0 jar
        while IFS= read -r jar; do
            i=$(( i + 1 ))
            [ "$i" -le 4 ] || break
            cp "$jar" "$dir/"
        done < <(find "$ROB_BATCH_DIR" -maxdepth 1 -type f -name '*.jar' -printf '%s	%p
' 2>/dev/null | sort -rn | cut -f2-)
        [ "$i" -gt 1 ] || { echo "ROB_BATCH_DIR 里没有 jar：$ROB_BATCH_DIR" >&2; return 3; }
    else
        echo "未给 ROB_BATCH_DIR（真实语料根），本条用基线制品的 6 份副本，会先撞 MOD_ID_DUPLICATE" >&2
        local i
        for i in 1 2 3 4 5 6; do rob_copy_baseline "$dir/mod-$i.jar"; done
    fi
}

# --- 3.1 强杀（任务管理器「结束任务」/ SIGKILL）：装载到一半直接砍掉。
rob_case_dir kill-hard
stage_batch "$ROB_CASE_DIR/batch"
JARS=(); while IFS= read -r f; do JARS+=("$(native_path "$f")"); done < <(find "$ROB_CASE_DIR/batch" -name '*.jar' | sort)
cd "$ROB_REPO" || exit 3
started=$SECONDS
"$ROB_JAVA" "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain \
    "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "${JARS[@]}" \
    > "$ROB_CASE_DIR/kill-hard.stdout" 2> "$ROB_CASE_DIR/kill-hard.stderr" &
pid=$!
sleep 12
kill -9 "$pid" 2>/dev/null
wait "$pid" 2>/dev/null
ROB_EXIT=$?
ROB_SECONDS=$(( SECONDS - started ))
rob_verdict kill-hard
# 被杀之后进程必须真的没了：还在跑就是「挂了 15 分钟」那类事故。
still=no
if kill -0 "$pid" 2>/dev/null; then still=yes; fi
rob_row interrupt-kill-hard "KILLED，且进程确实结束" "装载 12 秒后 SIGKILL；被杀进程不参与判决统计（残留进程=$still）"

# 重跑：被打断的那次不许留下让下一次崩坏的状态。
rob_loader after-kill "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_BASELINE_JAR")"
rob_row interrupt-after-kill "PASS 且 gaps 与基线同（4）" "强杀之后紧接着重跑一次"

# --- 3.2 Ctrl+C（SIGINT）：MSYS 到 Windows 原生进程的信号投递不一定成立，
#      成立则退出码应为 130；不成立也照实记（不许把「没送到」写成「产品扛住了」）。
rob_case_dir ctrl-c
stage_batch "$ROB_CASE_DIR/batch"
JARS2=(); while IFS= read -r f; do JARS2+=("$(native_path "$f")"); done < <(find "$ROB_CASE_DIR/batch" -name '*.jar' | sort)
started=$SECONDS
"$ROB_JAVA" "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain \
    "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "${JARS2[@]}" \
    > "$ROB_CASE_DIR/ctrl-c.stdout" 2> "$ROB_CASE_DIR/ctrl-c.stderr" &
pid=$!
sleep 10
kill -INT "$pid" 2>/dev/null
sigint_delivered=yes
sleep 5
if kill -0 "$pid" 2>/dev/null; then
    sigint_delivered=no
    kill -9 "$pid" 2>/dev/null
fi
wait "$pid" 2>/dev/null
ROB_EXIT=$?
ROB_SECONDS=$(( SECONDS - started ))
rob_verdict ctrl-c
if [ "$sigint_delivered" = yes ] && [ -s "$ROB_CASE_DIR/ctrl-c.stdout" ]; then
    rob_row interrupt-ctrl-c "KILLED（exit=130）或正常判决" "SIGINT 已送达"
else
    rob_row interrupt-ctrl-c "KILLED（SIGINT 未送达，已改强杀）" "MSYS 到 Windows 原生进程的 SIGINT 投递未成立：本机未取到真实 Ctrl+C"
fi

# --- 3.3 装载过程中把 jar 删掉 / 换掉：Windows 对已打开的 jar 会拒绝删除与改名，
#      所以先试，按实际结果记（不许把「系统不让删」写成「产品扛住了」）。
rob_case_dir jar-vanish
stage_batch "$ROB_CASE_DIR/batch"
JARS3=(); while IFS= read -r f; do JARS3+=("$(native_path "$f")"); done < <(find "$ROB_CASE_DIR/batch" -name '*.jar' | sort)
started=$SECONDS
"$ROB_JAVA" "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain \
    "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "${JARS3[@]}" \
    > "$ROB_CASE_DIR/jar-vanish.stdout" 2> "$ROB_CASE_DIR/jar-vanish.stderr" &
pid=$!
sleep 8
vanish=no
last=$(( ${#JARS3[@]} - 1 ))
prev=$(( last - 1 ))
rm -f "${JARS3[$last]}" 2>/dev/null && vanish=yes
mv "${JARS3[$prev]}" "${JARS3[$prev]}.moved" 2>/dev/null && vanish=yes
wait "$pid" 2>/dev/null
ROB_EXIT=$?
ROB_SECONDS=$(( SECONDS - started ))
rob_verdict jar-vanish
if [ "$vanish" = yes ]; then
    rob_row interrupt-jar-vanish "PASS / REFUSED / KILLED（不许崩）" "装载中删除或改名 jar（已生效）"
else
    rob_row interrupt-jar-vanish "PASS / REFUSED（不许崩）" "Windows 拒绝删除/改名已打开的 jar：本条实际只是「并发占用下照常判完」"
fi

# --- 3.4 写报告时目标不可写：
#      (a) 目标父目录不存在 —— 见 01-paths；
#      (b) 目标是一个已存在的只读文件；
#      (c) 目标是一个目录（写不进去）。
#      「磁盘真的写满（ENOSPC）」在本机无法安全构造：没有配额盘也没有 tmpfs，
#      用一张 VHD/内存盘要管理员权限且会动整机配置。这一格记**未取到**，不拿 (b)(c) 冒充它。
rob_case_dir unwritable
jar="$ROB_CASE_DIR/real.jar"
rob_copy_baseline "$jar"
: > "$ROB_CASE_DIR/readonly.tsv"
chmod 444 "$ROB_CASE_DIR/readonly.tsv" 2>/dev/null || true
rob_loader readonly-file "${BASE_ARGS[@]}" --target-namespace mojmap \
    --dump-unmapped "$(native_path "$ROB_CASE_DIR/readonly.tsv")" "$HOST" "$(native_path "$jar")"
rob_row interrupt-dump-readonly "USAGE 或 REFUSED（不许崩）" "--dump-unmapped 指向只读文件"

mkdir -p "$ROB_CASE_DIR/dir-target"
rob_loader dir-target "${BASE_ARGS[@]}" --target-namespace mojmap \
    --dump-unmapped "$(native_path "$ROB_CASE_DIR/dir-target")" "$HOST" "$(native_path "$jar")"
rob_row interrupt-dump-is-dir "USAGE 或 REFUSED（不许崩）" "--dump-unmapped 指向一个目录"

rob_skip_row interrupt-disk-full "USAGE 或 REFUSED（不许崩）"     "本机没有配额盘/tmpfs；构造 ENOSPC 需要管理员改整机配置，故未取到（不用只读文件冒充）"

printf 'stage %s done\n' "$ROB_STAGE"
