#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# 用户视角健壮性检查的公共层：**只跑产品、只读结论，不改产品代码**。
#
# 口径（与 scripts/lib/verdict.sh 同一条，这里是它在本目录的落地）：
#   一次运行必须三样同看——退出码 / stdout 判决行 / 有没有 `Exception in thread "main"`。
#   `EXIT_REFUSED`(1) 与 JVM 未捕获崩溃的默认退出码**都是 1**，只看退出码永远分不清
#   「带码拒绝」和「我们崩了」。**没有判决行一律记「没跑起来」，不许记成「被拒绝」。**
#
# 这里比 verdict.sh 多一档：`USAGE`（退出码 2 = 参数错）。参数错按产品自己写定的语义**不是判决**，
# 所以它既不算 REFUSED，也不算「没跑起来」——但它必须有一个人能读懂的行（`错误: …`），
# 一个字的提示都没有的 exit=2 仍然是「没跑起来」。
#
# 三档之外还有两档，都不参与「拒绝/崩溃」统计，但必须单独记账：
#   KILLED  到点被杀 / 被信号打断（只证明它当时还活着）
#   NORUN   退出码既不是 0/1/2 也没有判决行
#
# 依赖：bash、coreutils（timeout/find/sort）、python（造畸形制品）。**不用 rg**（本机没有）。
set -uo pipefail

# ---------------------------------------------------------------- 输入：产品与语料
# 全部可用环境变量覆盖；run-all.sh 会把它们的实际取值与指纹写进 results.txt 抬头。
ROB_HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
ROB_REPO=$(cd "$ROB_HERE/../.." && pwd)
ROB_WORK=${ROB_WORK:-}
ROB_JAVA=${ROB_JAVA:-java}
ROB_TIMEOUT=${ROB_TIMEOUT:-300}
ROB_DIST=${ROB_DIST:-$ROB_REPO/build/loader-dist}
# 三件外部输入**没有指向本机目录的默认值**：变量没给就由 rob_init 当场停下（拒绝行点名变量）。
# 此前这三行是 `D:/Minecraft/meta/...` 与 `$HOME/.capy/work/corpus1201/...`，于是「脚本跑通」
# 与「这台机器上碰巧有那些文件」分不开——而缺输入时每个场景都 exit=2，那份分布和「全部被拒」一模一样。
ROB_HOST=${ROB_HOST:-}
ROB_LIBRARIES=${ROB_LIBRARIES:-}
# meta 根（含 versions/ 与 natives/）：只有 06-boot 造最小 meta 时需要，所以由那个场景自己解析。
ROB_META=${ROB_META:-}
ROB_MAPPINGS=${ROB_MAPPINGS:-$ROB_REPO/libs/maps/official-mojmap-intermediary-d725f882.tiny}
ROB_VERSION_JSON=${ROB_VERSION_JSON:-$ROB_REPO/libs/version-json/1.20.1-47.4.28.json}
# 一件已知能过的真实制品（基线）：场景里的「不该受影响的对照」都从它派生。必须由变量给。
ROB_BASELINE_JAR=${ROB_BASELINE_JAR:-}
# 真实语料根：中途打断要一批**互不相同**的模组才打得断（同一件 6 份副本会先撞 id 冲突秒退）。
# 缺省取基线那件所在的目录（同一次语料下载的落点），仍可由 ROB_BATCH_DIR 覆盖。
ROB_BATCH_DIR=${ROB_BATCH_DIR:-}

. "$ROB_HERE/../lib/inputs.sh"

# java 是原生程序：MSYS 的 /c/... 它认不出来（报成「jar 不存在」，读起来像制品坏了）。
native_path() {
    if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s' "$1"; fi
}

# ---------------------------------------------------------------- 一次性自检
# 任何一条输入缺失都在**跑第一个场景之前**停下：否则每个场景都 exit=2，
# 那份分布与「全部被拒」一模一样（真实事故，见 AGENTS.md「没有判决行一律记没跑起来」）。
rob_init() {
    local missing=0
    # 三件外部输入先定位：没给就带码停下（`INPUT_MISSING` 由 inputs.sh 打，`ROB_INIT_FAILED` 说明
    # 这是「跑不起来」而不是「产品被拒」——两件事在日志里长得一样，这里分开写）。
    ROB_HOST=$(unimute_input ROB_HOST ""         "指到 1.20.1 客户端 jar（scripts/fetch-mojang-inputs.sh 生成的那份）" file)         || { echo "ROB_INIT_FAILED input-missing ROB_HOST" >&2; exit 3; }
    ROB_LIBRARIES=$(unimute_input ROB_LIBRARIES "" "指到 1.20.1 库树根" dir)         || { echo "ROB_INIT_FAILED input-missing ROB_LIBRARIES" >&2; exit 3; }
    ROB_BASELINE_JAR=$(unimute_input ROB_BASELINE_JAR ""         "指到一件已知能过的真实制品（对照组基线）" file)         || { echo "ROB_INIT_FAILED input-missing ROB_BASELINE_JAR" >&2; exit 3; }
    ROB_BATCH_DIR=${ROB_BATCH_DIR:-$(dirname "$ROB_BASELINE_JAR")}
    [ -f "$ROB_DIST/unimute-loader.jar" ] || { echo "ROB_INIT_FAILED dist-absent $ROB_DIST（用 --dist 指到 loader-dist）" >&2; missing=1; }
    [ -f "$ROB_DIST/classpath.txt" ] || { echo "ROB_INIT_FAILED dist-incomplete $ROB_DIST/classpath.txt" >&2; missing=1; }
    [ -f "$ROB_MAPPINGS" ] || { echo "ROB_INIT_FAILED mappings-absent $ROB_MAPPINGS" >&2; missing=1; }
    [ -f "$ROB_VERSION_JSON" ] || { echo "ROB_INIT_FAILED version-json-absent $ROB_VERSION_JSON" >&2; missing=1; }
    [ -d "$ROB_BATCH_DIR" ] || { echo "ROB_INIT_FAILED batch-dir-absent $ROB_BATCH_DIR" >&2; missing=1; }
    [ "$missing" = 0 ] || exit 3
    command -v "$ROB_JAVA" >/dev/null 2>&1 || { echo "ROB_INIT_FAILED java-absent $ROB_JAVA" >&2; exit 3; }

    ROB_WORK=${ROB_WORK:-$(mktemp -d "${TMPDIR:-/tmp}/unimute-robustness.XXXXXX")}
    mkdir -p "$ROB_WORK" || exit 3
    ROB_RESULTS=${ROB_RESULTS:-$ROB_WORK/results.tsv}

    # classpath 走 @argfile：真实库根（meta/libraries 几百个 jar）拼出来远超 Windows argv 上限，
    # 超了的样子是 `Argument list too long` / `could not open …args`——两类都读起来像「主类找不到」。
    ROB_CP_ARGS="$ROB_WORK/classpath.args"
    if [ ! -f "$ROB_CP_ARGS" ]; then
        local cp sep
        sep=':'
        case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=';' ;; esac
        cp="$(native_path "$ROB_DIST")/unimute-loader.jar"
        local entry
        while IFS= read -r entry; do
            [ -n "$entry" ] || continue
            case "$entry" in /*|[A-Za-z]:*) ;; *) entry="$ROB_DIST/$entry" ;; esac
            cp="$cp$sep$(native_path "$entry")"
        done < "$ROB_DIST/classpath.txt"
        while IFS= read -r entry; do
            [ -n "$entry" ] && cp="$cp$sep$(native_path "$entry")"
        done < <(find "$ROB_LIBRARIES" -name '*.jar' | sort)
        # 日志编码固定 UTF-8：不指定时 System.out 按控制台代码页（本机 GBK）编码，
        # 我们按 UTF-8 读，于是「产品写坏了」与「我们解错了」长得一模一样。
        {
            printf -- '-Dfile.encoding=UTF-8\n-Dstdout.encoding=UTF-8\n-Dstderr.encoding=UTF-8\n'
            printf -- '-cp\n"%s"\n' "$cp"
        } > "$ROB_CP_ARGS"
    fi
    ROB_CLASSCHECK="$ROB_WORK/classpath-selfcheck"
    if [ ! -f "$ROB_CLASSCHECK" ]; then
        # 先自证这条 classpath 起得来：无参数跑必然退出 2（参数错）。不是 2 就是命令行写错了。
        "$ROB_JAVA" "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain \
            > "$ROB_WORK/selfcheck.stdout" 2> "$ROB_WORK/selfcheck.stderr"
        local rc=$?
        if [ "$rc" != 2 ]; then
            echo "ROB_INIT_FAILED classpath-unresolved exit=$rc detail=$(head -n1 "$ROB_WORK/selfcheck.stderr")" >&2
            exit 3
        fi
        : > "$ROB_CLASSCHECK"
    fi
}

# ---------------------------------------------------------------- 运行一次产品
# rob_loader <tag> <args…>   —— 参数原样跟在类名后面；宿主 jar 由调用方给（场景要能换它）。
# 落 $ROB_CASE_DIR/<tag>.stdout|.stderr，把退出码放进 ROB_EXIT。
ROB_JVM_OPTS=()
rob_loader() {
    local tag=$1; shift
    local cwd=${ROB_CWD:-$ROB_REPO}
    local started=$SECONDS
    ( cd "$cwd" && timeout "$ROB_TIMEOUT" "$ROB_JAVA" ${ROB_JVM_OPTS[@]+"${ROB_JVM_OPTS[@]}"} \
        "@$(native_path "$ROB_CP_ARGS")" dev.unimute.host.LoaderMain "$@" ) \
        > "$ROB_CASE_DIR/$tag.stdout" 2> "$ROB_CASE_DIR/$tag.stderr"
    ROB_EXIT=$?
    ROB_SECONDS=$(( SECONDS - started ))
    rob_verdict "$tag"
}

# 引导侧（BootMain）一次运行：启动器/环境类场景用它。判据与主路径相同，只是主类不同。
rob_boot() {
    local tag=$1; shift
    local cwd=${ROB_CWD:-$ROB_REPO}
    local started=$SECONDS
    ( cd "$cwd" && timeout "$ROB_TIMEOUT" "$ROB_JAVA" ${ROB_JVM_OPTS[@]+"${ROB_JVM_OPTS[@]}"} \
        "@$(native_path "$ROB_CP_ARGS")" dev.unimute.boot.BootMain "$@" ) \
        > "$ROB_CASE_DIR/$tag.stdout" 2> "$ROB_CASE_DIR/$tag.stderr"
    ROB_EXIT=$?
    ROB_SECONDS=$(( SECONDS - started ))
    rob_verdict "$tag"
}

# 判一次运行的结论（只读它自己那两份流，不猜）。
rob_verdict() {
    local tag=$1 out="$ROB_CASE_DIR/$1.stdout" err="$ROB_CASE_DIR/$1.stderr"
    ROB_JUDGEMENT=""
    ROB_CRASH=no
    ROB_GAPS=""
    # 崩溃标记有两型：JVM 未捕获（`Exception in thread "main"`）与产品自报的内部缺陷行。
    # 「有 Exception 就算崩」是既定判据，与退出码无关。
    if grep -aq -E 'Exception in thread "main"|ERROR 加载器自身崩溃' "$out" "$err" 2>/dev/null; then
        ROB_CRASH=yes
    fi
    ROB_JUDGEMENT=$(grep -a -m1 -E '^(PASS|REFUSED)' "$out" 2>/dev/null || true)
    if [ -z "$ROB_JUDGEMENT" ]; then
        ROB_JUDGEMENT=$(grep -a -m1 -E '(^|[[:space:]])refusal [A-Za-z_]+/[A-Za-z0-9_]+' "$out" 2>/dev/null || true)
    fi
    if [ -z "$ROB_JUDGEMENT" ]; then
        ROB_JUDGEMENT=$(grep -a -m1 -E 'UNIMUTE_LAUNCH_REFUSED[[:space:]]+code=|^STOP_GOAL ' "$out" "$err" 2>/dev/null | head -n1 || true)
    fi
    ROB_GAPS=$(grep -a -m1 '^artifact ' "$out" 2>/dev/null | sed -n 's/.*gaps=\([0-9]\+\).*/\1/p' | head -n1)

    if [ "$ROB_CRASH" = yes ]; then
        ROB_OUTCOME=CRASH
    elif [ "$ROB_EXIT" = 124 ] || [ "$ROB_EXIT" = 137 ] || [ "$ROB_EXIT" = 130 ] || [ "$ROB_EXIT" = 143 ]; then
        # 被杀的进程**没有跑完**：它前面打出来的 PASS 只覆盖了已处理的那几件，
        # 拿它当判决就是把「跑到一半被打断」记成「通过」。退出码优先于判决行。
        ROB_OUTCOME=KILLED
    elif grep -q '^REFUSED' <<< "$ROB_JUDGEMENT"|| grep -q 'refusal ' <<< "$ROB_JUDGEMENT"; then
        ROB_OUTCOME=REFUSED
    elif grep -q '^PASS' <<< "$ROB_JUDGEMENT"; then
        if [ -n "$ROB_GAPS" ] && [ "$ROB_GAPS" -gt 0 ] 2>/dev/null; then
            ROB_OUTCOME=PASS_GAPS
        else
            ROB_OUTCOME=PASS
        fi
    elif [ "$ROB_EXIT" = 2 ]; then
        # 参数错不是判决，但它必须说得清：一行 message 都没有就是「没跑起来」。
        # 参数错的提示行有两家写法：LoaderMain 打「错误: …」，BootMain 打「USAGE: …」。
        if grep -aq -E '(错误|USAGE|usage|用法)' "$err" "$out" 2>/dev/null; then
            ROB_OUTCOME=USAGE
        else
            ROB_OUTCOME=NORUN
        fi
    else
        ROB_OUTCOME=NORUN
    fi
}

# ---------------------------------------------------------------- 记账
# rob_row <id> <expectation> <note>
# 一行 = 一个场景。列固定，run-all.sh 直接把它拼成 table.txt / results.tsv。
# 判决行原文原样落列，不许截断成「PASS/REFUSED」这类我们自己的词（那是二次解释）。
rob_row() {
    local id=$1 expectation=$2 note=${3:-}
    local judgement=${ROB_JUDGEMENT:-<none>}
    judgement=${judgement//$'\t'/ }
    judgement=${judgement//$'\r'/}
    note=${note//$'\t'/ }
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
        "$ROB_STAGE" "$id" "$expectation" "$ROB_OUTCOME" "$ROB_EXIT" \
        "$judgement" "$ROB_CRASH" "${ROB_SECONDS:-0}" "$note" >> "$ROB_RESULTS"
    printf '  %-34s %-12s exit=%-3s crash=%-3s %s\n' "$id" "$ROB_OUTCOME" "$ROB_EXIT" "$ROB_CRASH" "$judgement"
}

# 没取到的场景单独记一行：**「未取到」不许冒充「通过」，也不许拿别的场景顶替**。
rob_skip_row() {
    local id=$1 expectation=$2 note=${3:-}
    note=${note//$'\t'/ }
    printf '%s\t%s\t%s\t%s\t-\t-\t-\t-\t%s\n' "$ROB_STAGE" "$id" "$expectation" "未取到" "$note" >> "$ROB_RESULTS"
    printf '  %-34s %-12s %s\n' "$id" "未取到" "$note"
}

# 场景目录：每个场景一个独立目录，跑前清掉上一次的同名目录（只删自己造的临时物）。
rob_case_dir() {
    local name=$1
    ROB_CASE_DIR="$ROB_WORK/$ROB_STAGE/$name"
    rm -rf "$ROB_CASE_DIR"
    mkdir -p "$ROB_CASE_DIR" || return 3
}

# 语料复制：所有「文件名/路径」场景都在副本上做，原件一个字节都不动。
rob_copy_baseline() {
    local target=$1
    mkdir -p "$(dirname "$target")" && cp "$ROB_BASELINE_JAR" "$target"
}

# 制品的目标名写在哪个命名空间：沿用判定面同一份判据（scripts/lib/artifact-namespace.sh），
# 两面各写一份判断迟早分叉，而分叉的表现是「同一件制品两面结论不同」。
rob_namespace_of() {
    local jar=$1 ns
    ns=$(bash "$ROB_REPO/scripts/lib/artifact-namespace.sh" "$jar" 2>/dev/null | cut -d' ' -f2)
    printf '%s' "${ns:-intermediary}"
}

rob_python() {
    PYTHONIOENCODING=utf-8 python "$@"
}
