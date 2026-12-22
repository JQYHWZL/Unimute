#!/usr/bin/env bash
# 一次启动的判决归因**唯一落点**：退出码 + stdout 判决行 + 未捕获崩溃，三项同看。
#
# 为什么必须在这里，而不是每个脚本各写一遍：
#
#   `EXIT_REFUSED`（拒绝）与 JVM 未捕获崩溃的默认退出码**都是 1**。只看退出码，脚本必然把
#   「我们/模组崩了」记成「按条款拒绝」——真实事故：真实 Forge 制品让加载器 EXIT=3，而外部脚本
#   把它读成「模组被拒绝」，结论完全相反。所以归因的第一判据是 **stdout 里的判决行**，
#   退出码只是佐证；一条判决行都没有的时候，结论是「没跑起来」，**不是「被拒绝」**。
#
# 判决行（stdout，逐条原样；取自 LoaderMain / BootMain / UnimuteEntry 的产出点）：
#
#   PASS                     计划/装载通过（`PASS <制品> mods=…` 是逐件形态，同样算判决行）
#   UNIMUTE_PROGRESS outcome=success … handover=<screen>   接缝把客户端交给了我们（见 RAN_HANDOVER）
#   REFUSED                  拒绝（其下逐条 `refusal <类别>/<码> code=… clause=… subject=… reason=… detail=…`）
#   refusal <类别>/<码> code=<码> …   单条拒绝明细；它自己就够定性
#   UNIMUTE_LAUNCH_REFUSED code=<码>   引导链在进加载器之前按条款拒绝
#
# 退出码语义（加载器侧，LoaderMain / BootMain 共用）：
#
#   0  计划（放行，未执行）/ 正常结束
#   1  按条款拒绝
#   2  参数错（用法、路径、命名空间这类，不是判决）
#   3  加载器自身崩溃（未捕获异常、装配层自检失败）
#   4  脚本到点杀了子进程（超时，只证明它当时还活着）
#   5  子进程退出但没有任何判决行（「没判决」不是「被拒绝」）
#   6  到达 `--stop-when` 目标后我们主动停（判决 goal：走到了那一步，其后未观察）
#
# 用法：
#   . "$HERE/lib/verdict.sh"
#   fields=$(unimute_verdict "$LOG" "$CODE")     # verdict=… judgement=… refusal=… crash=… run_evidence=…
#   unimute_verdict_report "$LOG" "$CODE" "$RECIPE" "$STDERR_LOG"
set -uo pipefail

# —— 证据计数：正则只在这里出现，调用方不许再写一份（两份判据迟早会漂）。
# 出生区进度：原版在中文 locale 下打全角冒号（U+FF1A），只写半角会把 76 行单调递增的进度判成 0，
# 于是成功启动与「没跑起来」长得一模一样。
UNIMUTE_SPAWN_RE='Preparing spawn area: *[0-9]+%|准备生成区域中[：:]? *[0-9]+%'
UNIMUTE_ATLAS_RE='Created: [0-9]+x[0-9]+x[0-9]+ minecraft:textures/atlas/'
UNIMUTE_LAG_RE="Can't keep up|无法跟上|后运行了"
# 游戏自己崩的证据：原版崩在渲染/服务端线程时**没有** `Exception in thread "main"`，
# 只留下 `#@!@# Game crashed!` 与 `crash-reports/crash-<日期>-…-client.txt`；
# `CHILD_CRASH_REPORT` 是 BootMain 那一档（两份流里没有异常行、但游戏目录留下了原版崩溃报告）。
UNIMUTE_GAME_CRASH_RE='#@!@# Game crashed!|crash-reports/crash-[0-9]{4}-[0-9]{2}-|CHILD_CRASH_REPORT'
# 拒绝行：优先级高于 PASS——没有任何路径在「决定放行」之后还打一条拒绝行，反过来 `--strict`
# 会在逐件 PASS 之后打 `REFUSED strict: …`，那才是判决。
# 判决行可能**带日志前缀**：经 `[STDOUT]`、时间戳或 `[main/ERROR]:` 转一手的日志里，
# 行首不再是判决词本身。2026-12-17 实测：同一份日志里明明有 `UNIMUTE_LAUNCH_REFUSED code=…`，
# 旧正则因为 `^` 锚定认不出来，于是一条**有判决行的拒绝**被记成 `UNKNOWN_STOP`（「没判决」）——
# 「没跑起来」与「有判决但没认出」是两件事，混起来就把我们的债记到环境头上。
# 只对三条机器形态放宽（`UNIMUTE_LAUNCH_REFUSED code=`、`refusal … code=<码>` 与旧的 `refusal <类别>/<码>`）；
# 裸 `REFUSED` 仍要求行首——它在别处出现的概率不为零，放宽会把普通文本读成判决。
#
# **兼容窗口**：`refusal <类别>/<码>` 这一支是契约 §3.1 收敛之前的旧形态。产品自 2026-12-21 起一律打
# `refusal <类别>/<码> code=<码> …`，但盘上的历史日志、别处脚本产出的日志仍可能是旧形态，所以两支并存。
# 删除条件与负责人：等 `scripts/**` 里再没有按旧形态写判据的地方（`judge-corpus.sh` 的
# `^refusal [A-Z_]*/` 两处、`env-observation.sh` 一处改完），由主导者裁定后连同这一处一起删。
UNIMUTE_REFUSAL_RE='(^|[[:space:]])UNIMUTE_LAUNCH_REFUSED[[:space:]]+code=|^REFUSED([[:space:]]|$)|(^|[[:space:]])refusal[[:space:]]+[A-Za-z_]+/[A-Za-z0-9_]+|(^|[[:space:]])refusal[[:space:]]+code=[A-Za-z0-9_]+'
UNIMUTE_PASS_RE='^PASS([[:space:]]|$)'
# 目标式停止的判决行（BootMain 在到达 --stop-when 目标时打出）：它是**一个判决**，不是「没判决」。
# 但它的含义窄：只证明「进世界 + 够数目的 END_CLIENT_TICK」，不证明此后的运行。
UNIMUTE_GOAL_RE='^STOP_GOAL '

# 命中行数（0 也算数，返回非零退出码是 grep 的约定，不是错）。
unimute_count() {
    local log=$1 pattern=$2 n
    n=$(grep -a -c -E "$pattern" "$log" 2>/dev/null)
    echo "${n:-0}"
}

unimute_atlas_lines() { unimute_count "$1" "$UNIMUTE_ATLAS_RE"; }
unimute_spawn_lines() { unimute_count "$1" "$UNIMUTE_SPAWN_RE"; }
unimute_lag_lines() { unimute_count "$1" "$UNIMUTE_LAG_RE"; }
unimute_progress_steps() { unimute_count "$1" 'UNIMUTE_PROGRESS'; }
unimute_step_lines() { unimute_count "$1" 'UNIMUTE_PROGRESS step=[A-Z_]+'; }
unimute_tick_lines() { unimute_count "$1" 'TICKPROBE'; }
unimute_goal_lines() { unimute_count "$1" "$UNIMUTE_GOAL_RE"; }
unimute_main_exceptions() { unimute_count "$1" 'Exception in thread "main"'; }
unimute_game_crash_lines() { unimute_count "$1" "$UNIMUTE_GAME_CRASH_RE"; }

# 「跑起来过」的正数自证：进度行、atlas、出生区，任一项非零就说明 JVM 真的进到过我们的引导链里。
unimute_run_evidence() {
    local log=$1
    echo $(( $(unimute_progress_steps "$log") + $(unimute_atlas_lines "$log") + $(unimute_spawn_lines "$log") ))
}

# 「接缝成功」的证据：`UNIMUTE_PROGRESS … outcome=success` 且 `handover=<screen>` 非空，
# 且没有 `Exception in thread "main"`，且 atlas>=12、出生区进度单调递增、main_exceptions=0（有这一行时为 0）。
# **这不是 RAN**：RAN 要求 stdout `^PASS` + 退出码 0，而接缝成功是「游戏起来了、我们交出了控制权」，
# 客户端本来就不会自己退出。两个事实折成一个词就是同词两义，所以单列 RAN_HANDOVER。
unimute_handover_ok() {
    local log=$1 progress handover atlas spawn_mono main_exc
    progress=$(grep -a -m1 -E 'UNIMUTE_PROGRESS .*outcome=success' "$log" 2>/dev/null || true)
    [ -n "$progress" ] || return 1
    handover=$(printf '%s' "$progress" | sed -n 's/.*handover=\([^ ]*\).*/\1/p')
    [ -n "$handover" ] || return 1
    grep -a -q 'Exception in thread "main"' "$log" 2>/dev/null && return 1
    main_exc=$(grep -a -m1 -o 'main_exceptions=[0-9]*' "$log" 2>/dev/null | sed -n 's/.*=\([0-9]*\)/\1/p')
    if [ -n "$main_exc" ] && [ "$main_exc" != "0" ]; then return 1; fi
    atlas=$(unimute_atlas_lines "$log")
    [ "${atlas:-0}" -ge 12 ] || return 1
    spawn_mono=$(grep -a -o -E "$UNIMUTE_SPAWN_RE" "$log" 2>/dev/null | grep -o -E '[0-9]+%' | tr -d '%'         | awk 'NR==1{prev=$1; n=1; next} { if ($1 < prev) bad=1; prev=$1; n++ } END { print (n>1 && bad==0) ? "monotonic" : "not-monotonic" }')
    [ "$spawn_mono" = "monotonic" ] || return 1
    printf '%s' "$handover"
}

# 判决行归类：refused / pass / goal / none。一条都没有就是 none —— 那一档的含义只有「没跑起来」。
# 次序 refused > pass > goal：`--strict` 会在逐件 PASS 之后再打 REFUSED，拒绝永远压过放行；
# goal 是「我们叫停时走到了哪一步」，它比 PASS 弱（没跑到自己收尾），所以排在 PASS 之后。
unimute_judgement() {
    local log=$1
    if grep -a -q -E "$UNIMUTE_REFUSAL_RE" "$log" 2>/dev/null; then
        echo refused
    elif grep -a -q -E "$UNIMUTE_PASS_RE" "$log" 2>/dev/null; then
        echo pass
    elif grep -a -q -E "$UNIMUTE_GOAL_RE" "$log" 2>/dev/null; then
        echo goal
    else
        echo none
    fi
}

# 拒绝码：优先逐条 `refusal … code=<码>`（契约 §3.1 的形态），其次引导链的
# `UNIMUTE_LAUNCH_REFUSED code=<码>`，最后才回落到旧形态 `refusal <类别>/<码>`。
#
# 顺序即判据：`code=` 是契约钉死的那一格，行头只是同一件事的另一个视角；旧形态排在最后，
# 于是一份新日志里两种形态并存时取到的一定是契约那一格。
unimute_refusal_code() {
    local log=$1 code
    # 取码同样允许日志前缀：`-o` 只取命中的那一段，`sed` 把前缀一并吃掉。
    code=$(grep -a -o -m1 -E 'refusal( [^ ]*)? code=[A-Za-z0-9_]+' "$log" 2>/dev/null \
        | sed -E 's/^refusal( [^ ]*)? code=//')
    if [ -z "${code:-}" ]; then
        code=$(grep -a -o -m1 -E 'refusal [A-Za-z_]+/[A-Za-z0-9_]+' "$log" 2>/dev/null | sed -E 's/.*refusal //')
    fi
    if [ -z "${code:-}" ]; then
        code=$(grep -a -o -m1 -E 'UNIMUTE_LAUNCH_REFUSED[[:space:]]+code=[A-Za-z0-9_]+' "$log" 2>/dev/null | sed -E 's/.*code=//')
    fi
    echo "${code:-none}"
}

# 崩溃来源：main（未捕获异常，两条流任一）/ game（原版崩溃报告）/ loader（BootMain 报的子 JVM 失败）/ none。
unimute_crash_source() {
    local log=$1
    if grep -a -q 'Exception in thread "main"' "$log" 2>/dev/null; then
        echo main
    elif grep -a -q -E "$UNIMUTE_GAME_CRASH_RE" "$log" 2>/dev/null; then
        echo game
    else
        echo none
    fi
}

# 一次启动的判决。输出一行 key=value，供调用方直接读，不再自己判。
unimute_verdict() {
    local log=$1 exit_code=$2 judgement crash refusal evidence verdict
    judgement=$(unimute_judgement "$log")
    crash=$(unimute_crash_source "$log")
    refusal=$(unimute_refusal_code "$log")
    evidence=$(unimute_run_evidence "$log")
    if [ "$judgement" = refused ]; then
        # 判决行说拒绝，退出码是几都不改这个结论。
        verdict=REFUSED
    elif [ "$crash" != none ]; then
        # 崩了，且没有拒绝判决行：这是「没跑起来（或跑到一半没了）」，不是「被拒绝」。
        verdict=CRASHED
    elif [ "$judgement" = pass ]; then
        case "$exit_code" in
            0) verdict=RAN ;;
            3) verdict=CRASHED; crash=loader ;;
            4) verdict=TIMED_OUT ;;
            5) verdict=NO_DECISION ;;
            *) verdict=UNKNOWN_STOP ;;
        esac
    elif [ "$judgement" = goal ]; then
        # 我们自己叫停（到达 --stop-when 目标）。走到那一步就是结论：不因为「没跑到自己收尾」降级，
        # 也不新增判决词——区分靠 judgement=goal 与 stop=goal 两个字段，多一个词就多一处翻译。
        verdict=RAN_HANDOVER
    elif [ "$exit_code" = 2 ]; then
        # 参数错是我们自己这一侧的判决（用法/路径），不是制品被拒。
        verdict=USAGE
    elif [ "$evidence" -gt 0 ]; then
        # 接缝成功与「跑到一半停住」形态相同（都有进度/atlas），差别只在 handover 是否交出控制权。
        if [ -n "$(unimute_handover_ok "$log")" ]; then verdict=RAN_HANDOVER; else verdict=UNKNOWN_STOP; fi
    else
        verdict=DID_NOT_RUN
    fi
    echo "verdict=$verdict judgement=$judgement refusal=$refusal crash=$crash run_evidence=$evidence"
}

# 未判决/崩溃的自证：命令行、退出码、stderr 首行**原样**打出来。
# 这一档存在的理由：classpath 写错时 13 件制品全部 exit=1 且零 refusal 行，
# 那个分布与「13 件全部被拒」一模一样；只有把命令行与 stderr 摆出来才分得清。
unimute_no_judgement_report() {
    local log=$1 exit_code=$2 recipe=${3:-} stderr_file=${4:-} judgement crash headline first_err
    judgement=$(unimute_judgement "$log")
    crash=$(unimute_crash_source "$log")
    case "$judgement" in
        refused)
            headline=$(grep -a -m1 -E "$UNIMUTE_REFUSAL_RE" "$log" 2>/dev/null)
            echo "JUDGEMENT refused 判决行=${headline}"
            return 0
            ;;
        pass)
            headline=$(grep -a -m1 -E "$UNIMUTE_PASS_RE" "$log" 2>/dev/null)
            echo "JUDGEMENT pass 判决行=${headline}"
            return 0
            ;;
        goal)
            headline=$(grep -a -m1 -E "$UNIMUTE_GOAL_RE" "$log" 2>/dev/null)
            echo "JUDGEMENT goal 判决行=${headline}（走到了目标那一步；停点之后未观察）"
            return 0
            ;;
    esac
    # 走到这里 = 一条判决行都没有。**没跑起来**，不是被拒绝。
    if [ "$crash" = none ]; then
        echo "NO_JUDGEMENT 没跑起来（stdout 里没有 PASS/REFUSED/refusal 判决行；这不是「被拒绝」，也不是「通过」）"
    else
        first_err=$(grep -a -m1 'Exception in thread "main"' "$log" 2>/dev/null)
        echo "NO_JUDGEMENT 没跑起来（没有判决行）且崩了 crash_source=${crash}；异常首行=${first_err:-none}"
    fi
    echo "  command: $( [ -n "${recipe:-}" ] && [ -f "$recipe" ] && head -1 "$recipe" || echo '（未记录）')"
    echo "  exit:    ${exit_code}"
    echo "  stderr:  $(unimute_first_stderr_line "$stderr_file")"
}

# stderr 首行原样（空文件或没有文件时明确写「空」，不写成空串让人以为缺字段）。
unimute_first_stderr_line() {
    local file=${1:-} line
    if [ -z "$file" ] || [ ! -f "$file" ]; then
        echo '（未单列捕获）'
        return 0
    fi
    line=$(grep -a -m1 -v '^[[:space:]]*$' "$file" 2>/dev/null)
    echo "${line:-（空）}"
}
