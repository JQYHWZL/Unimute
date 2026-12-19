#!/usr/bin/env bash
# 场景组 4：并发 / 重入。
#
# 玩家侧的形态：连点两次启动、启动器被杀后立刻重开、两套实例共用一个游戏目录。
# 判据：每一次都必须自己给出判决行，且**互不污染**（不许「两个进程都跑完了，但结论互相覆盖」）。
#
# 这里用 `-Dunimute.repoRoot=<仓库>` 把 cwd 挪到临时目录：真玩家的工作目录就是游戏目录，
# 而 `unimute.repoRoot` 是产品自己认的仓库根开关（Versions.repositoryRoot 的第一判据）。
# 这样「报告/产物写到 cwd」这类副作用全部落在临时目录里，不脏用户的工作树。
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-04-concurrency}
rob_init

BASE_ARGS=(--mappings "$(native_path "$ROB_MAPPINGS")" --libraries "$(native_path "$ROB_LIBRARIES")"
           --version-json "$(native_path "$ROB_VERSION_JSON")")
HOST=$(native_path "$ROB_HOST")
JAR=$(native_path "$ROB_BASELINE_JAR")
REPO_PROP=(-Dunimute.repoRoot="$(native_path "$ROB_REPO")")

# --- 4.1 同一份制品被两个进程同时加载。
rob_case_dir two-processes
mkdir -p "$ROB_CASE_DIR/a" "$ROB_CASE_DIR/b"
started=$SECONDS
( cd "$ROB_CASE_DIR/a" && timeout "$ROB_TIMEOUT" "$ROB_JAVA" "${REPO_PROP[@]}" "@$(native_path "$ROB_CP_ARGS")" \
    dev.unimute.host.LoaderMain "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$JAR" ) \
    > "$ROB_CASE_DIR/a.stdout" 2> "$ROB_CASE_DIR/a.stderr" &
pa=$!
( cd "$ROB_CASE_DIR/b" && timeout "$ROB_TIMEOUT" "$ROB_JAVA" "${REPO_PROP[@]}" "@$(native_path "$ROB_CP_ARGS")" \
    dev.unimute.host.LoaderMain "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$JAR" ) \
    > "$ROB_CASE_DIR/b.stdout" 2> "$ROB_CASE_DIR/b.stderr" &
pb=$!
wait $pa; ROB_EXIT=$?
rob_verdict a
a_outcome=$ROB_OUTCOME a_judge=$ROB_JUDGEMENT a_crash=$ROB_CRASH a_exit=$ROB_EXIT
wait $pb; ROB_EXIT=$?
rob_verdict b
ROB_SECONDS=$(( SECONDS - started ))
# 两栏都必须是判决行；任一边崩了就是并发下的崩溃。
if [ "$a_outcome" = CRASH ] || [ "$ROB_OUTCOME" = CRASH ]; then
    ROB_OUTCOME=CRASH
elif [ "$a_outcome" = PASS_GAPS ] && [ "$ROB_OUTCOME" = PASS_GAPS ]; then
    ROB_OUTCOME=PASS_GAPS
else
    ROB_OUTCOME=$ROB_OUTCOME
fi
ROB_JUDGEMENT="A: $a_judge / B: $ROB_JUDGEMENT"
ROB_EXIT="A=$a_exit,B=$ROB_EXIT"
rob_row concurrency-two-processes "两边都 PASS 且 gaps=4（不许崩、不许互相污染）" "同一件制品，两个进程同时加载"

# --- 4.2 同一个工作目录里连续启动两次（第一次的产物还在盘上）。
rob_case_dir rerun-same-dir
cd "$ROB_CASE_DIR" || exit 3
ROB_EXIT=""
first=$("$ROB_JAVA" "${REPO_PROP[@]}" "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain \
    "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$JAR" 2>&1 | grep -a -m1 -E '^(PASS|REFUSED)' || true)
second=$("$ROB_JAVA" "${REPO_PROP[@]}" "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain \
    "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$JAR" 2>&1 | grep -a -m1 -E '^(PASS|REFUSED)' || true)
files=$(find "$ROB_CASE_DIR" -type f | wc -l | tr -d ' ')
ROB_OUTCOME=$([ -n "$first" ] && [ -n "$second" ] && [ "$first" = "$second" ] && echo PASS_GAPS || echo NORUN)
ROB_JUDGEMENT="第一次: ${first:-<none>} / 第二次: ${second:-<none>}"
ROB_EXIT=-
ROB_SECONDS=-
ROB_CRASH=no
rob_row concurrency-rerun-same-dir "两次判决相同" "同一 cwd 连跑两次（第一次留下的文件 $files 个）"

# --- 4.3 报告文件已存在且只读。
#      `unimute-report.json` 只在**进世界前后**由引导/启动界面读写（BootFailure / SplashMods / BootProgress），
#      判定面（LoaderMain）不写它。要在本机验「写不进报告」就得真的拉起 MC，本轮不做，
#      所以这里照实记「未取到」，不拿只读 dump 文件冒充它（那是另一条，见 03-interrupt）。
rob_skip_row concurrency-report-readonly "USAGE 或拒绝（不许崩）" \
    "unimute-report.json 的写点在装载面，判定面不写；本机不拉 MC，故未取到（读点在 boot/ui/SplashMods）"

printf 'stage %s done\n' "$ROB_STAGE"
