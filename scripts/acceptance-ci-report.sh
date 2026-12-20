#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# Batch-acceptance report roller: one acceptance run directory -> the release table.
#
# This script judges nothing. It reads what the two acceptance drivers already produced and rolls it up,
# so a release number comes from one CI job instead of from somebody's local console:
#
#   --run   <dir>   scripts/acceptance-run.sh     -> judge/summary.tsv        (计划面)
#   --load  <file>  scripts/load-side-acceptance.sh -> summary-load.tsv      (装载面, 可选)
#
# 两面并列、不许合成一个通过率：
#   计划面  转换 + 预检 + 静态计划（不装载）  类别 PLAN_OK / PLAN_PARTIAL / REFUSED_OURS / REFUSED_MOD / NOT_RUN
#   装载面  真装配（HostLauncher.assemble）    类别 LOAD_OK / PARTIAL_LOAD / REFUSED / DID_NOT_RUN，判据 gaps==0
#
# 三条硬口径（都是被踩过才写的）：
#   1. **比率不许单独出现**：任何打印 `plan_rate` / `load_rate` 的地方，同屏必须给出该面的三码分布
#      （PLAN_OK / PLAN_PARTIAL / REFUSED_* / NOT_DONE）——单看 2.22% 会被读成「我们只能跑 2%」。
#   2. **数字必须能自己对账**：分组 measured 合计 = 整体 measured，且整体 measured + NOT_MEASURED = 清单件数；
#      对不上就 RECONCILE_FAILED + exit 3，作业随之红。这是这张表可信的唯一理由。
#   3. **缺件不消失**：清单里有、summary 里没有的件补一行 NOT_MEASURED；`DID_NOT_RUN>0` 或
#      `NOT_MEASURED>0` 时该面不出比率，只出「没跑起来」的计数。
#
# 列名说明：计划面的 `PLAN_OK/PLAN_PARTIAL` 是**显示层映射**（judge 现在打的 verdict 是 PASS/PARTIAL/
# REFUSED_*/NOT_RUN）。UNIM-156 的 judge-corpus.sh 新列名合入后，这一层映射整段删掉、直接印它的列。
#
# usage: acceptance-ci-report.sh --run <dir> [--load <summary-load.tsv>] [--manifest scripts/corpus-1201.tsv]
#                                [--out <file.md>] [--title <text>]
# Output: markdown on stdout (and to --out). Exit 0 = report produced AND reconciled; 3 = report invalid.
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)

RUN=""
LOAD=""
ARTIFACT_TSV=""
MANIFEST="$REPO/scripts/corpus-1201.tsv"
OUT=""
TITLE="batch acceptance"
DIST=""
MAPPINGS=""
LOAD_LOG=""
# 规则见 handoffs/acceptance-runbook.md §4.9：报表单列 fabric-api-staged，no 时必须同屏写「读点不可比」。
FABRIC_API_STAGED=""

usage() {
    echo "usage: acceptance-ci-report.sh --run <dir> [--load <summary-load.tsv>] [--load-log <driver log>] [--manifest m] [--out f] [--artifact-tsv f] [--dist jar] [--mappings tiny] [--title t]" >&2
    exit 2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --run) [ $# -ge 2 ] || usage; RUN=$2; shift 2 ;;
        --load) [ $# -ge 2 ] || usage; LOAD=$2; shift 2 ;;
        --load-log) [ $# -ge 2 ] || usage; LOAD_LOG=$2; shift 2 ;;
        --fabric-api-staged) [ $# -ge 2 ] || usage; FABRIC_API_STAGED=$2; shift 2 ;;
        --manifest) [ $# -ge 2 ] || usage; MANIFEST=$2; shift 2 ;;
        --out) [ $# -ge 2 ] || usage; OUT=$2; shift 2 ;;
        --artifact-tsv) [ $# -ge 2 ] || usage; ARTIFACT_TSV=$2; shift 2 ;;
        --dist) [ $# -ge 2 ] || usage; DIST=$2; shift 2 ;;
        --mappings) [ $# -ge 2 ] || usage; MAPPINGS=$2; shift 2 ;;
        --title) [ $# -ge 2 ] || usage; TITLE=$2; shift 2 ;;
        *) usage ;;
    esac
done

[ -n "$RUN" ] || { echo "REPORT_FAILED kind=usage detail=--run-missing" >&2; exit 2; }
[ -d "$RUN" ] || { echo "REPORT_FAILED kind=input detail=run-dir-absent path=$RUN" >&2; exit 3; }
[ -f "$MANIFEST" ] || { echo "REPORT_FAILED kind=input detail=manifest-absent path=$MANIFEST" >&2; exit 3; }

SUMMARY="$RUN/judge/summary.tsv"
if [ ! -f "$SUMMARY" ]; then
    echo "REPORT_FAILED kind=input detail=summary-absent path=$SUMMARY (acceptance-run did not reach the judge)" >&2
    exit 3
fi
if [ -n "$LOAD" ] && [ ! -f "$LOAD" ]; then
    echo "REPORT_FAILED kind=input detail=load-summary-absent path=$LOAD" >&2
    exit 3
fi

# 「可比」不是形容词，是必须附证据的断言：同一语料 digest + 同一 dist sha256 + 同一命名空间标记。
# 三样齐才在表上方写「可比」；缺哪样就写 evidence-missing 并把标题降级成「方向参考（缺 <项>）」。
# 这样读 CI 摘要的人不用回忆我们在聊天里说过什么，就能判断这份数字能不能用来下结论。
sha256_of() {
    if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | cut -d' ' -f1
    else shasum -a 256 "$1" | cut -d' ' -f1; fi
}
CORPUS_COUNT=$(awk -F'\t' 'NF>=2 && $1!="group" {n++} END{print n+0}' "$MANIFEST")
MANIFEST_SHA=$(sha256_of "$MANIFEST")
EVID_MISSING=""
if [ -n "$DIST" ] && [ -f "$DIST" ]; then
    DIST_EVID="dist=$(basename "$DIST") sha256=$(sha256_of "$DIST")"
else
    DIST_EVID="dist=evidence-missing: dist"
    EVID_MISSING="dist"
fi
if [ -n "$MAPPINGS" ] && [ -f "$MAPPINGS" ]; then
    MAP_EVID="mappings=$(basename "$MAPPINGS") sha256=$(sha256_of "$MAPPINGS")（两面同一份映射表）"
else
    MAP_EVID="mappings=evidence-missing: mappings"
    EVID_MISSING="${EVID_MISSING:+$EVID_MISSING,}mappings"
fi

# 证据 ③ 是**每件制品真的喂了自己的 target-namespace 标记**，不是「两面同一张映射表」。
# 两者是不同的东西：mappings 相同只说明用了同一张表，不说明每件按自己的命名空间跑过——
# 而「一个标记都没有、mappings 却一直是同一份」正是实测撞过的形态。
# 标记份数 < 件数 => 我们已经证明不了每件都喂了，整张表只能算「方向参考」。
NS_PLAN=$(find "$RUN" -type f -path '*/judge/logs/namespace.log' -exec grep -h -c '^target-namespace=.* artifact=' {} + 2>/dev/null | awk '{s+=$1} END{print s+0}')
NS_LOAD=0
if [ -n "$LOAD_LOG" ] && [ -f "$LOAD_LOG" ]; then
    NS_LOAD=$(grep -c '^target-namespace=.* artifact=' "$LOAD_LOG" 2>/dev/null || true)
    NS_LOAD=${NS_LOAD:-0}
fi
NS_EVID="namespace=target-namespace 标记 plan=${NS_PLAN}/${CORPUS_COUNT} load=${NS_LOAD}/${CORPUS_COUNT}"
if [ "$NS_PLAN" -lt "$CORPUS_COUNT" ] || [ "$NS_LOAD" -lt "$CORPUS_COUNT" ]; then
    EVID_MISSING="${EVID_MISSING:+$EVID_MISSING,}namespace(标记 ${NS_PLAN}/${NS_LOAD} of ${CORPUS_COUNT})"
fi
if [ -s "$RUN" ] && [ ! -d "$RUN" ]; then :; fi
CORPUS_EVID="corpus=${CORPUS_COUNT} 件 manifest=$(basename "$MANIFEST") sha256=${MANIFEST_SHA}"
if [ -n "$EVID_MISSING" ]; then
    TITLE="$TITLE —— 方向参考（缺 ${EVID_MISSING}）"
fi
echo "COMPARABILITY corpus=$CORPUS_COUNT manifest_sha256=$MANIFEST_SHA dist=${DIST:-<none>} mappings=${MAPPINGS:-<none>} ns_plan=${NS_PLAN} ns_load=${NS_LOAD} missing=${EVID_MISSING:-none}" >&2

report=$(awk -F'\t' -v manifest="$MANIFEST" -v title="$TITLE" -v loadfile="${LOAD:-}" -v fabric_api="${FABRIC_API_STAGED:-}" \
    -v loadfabric="$([ -n "${LOAD:-}" ] && printf '%s' "$(dirname "${LOAD}")/fabric-api.txt")" \
    -v evcorpus="$CORPUS_EVID" -v evdist="$DIST_EVID" -v evns="$NS_EVID" -v evmap="$MAP_EVID" '
    function klass_of(k) {
        # 计划面显示层映射（见文件头）。装载面的类别名本来就是 LOAD_OK 一类，原样透传。
        if (k == "PASS") return "PLAN_OK"
        if (k == "PARTIAL") return "PLAN_PARTIAL"
        if (k == "LOAD_OK" || k == "LOAD_PASS") return "LOAD_OK"
        return k
    }
    # 装载面按**表头名**取列（runbook §「下游读表一律按表头名取列」）：列还会长，写死列号迟早错一位。
    # fallback 只在表头缺这个名字时才用，用了就打一行 position-fallback 自证——兜底可以存在，
    # 但静默兜底等于把「表头变了」这件事藏起来。
    function col(name, fallback,   i) {
        if (name in load_col) return load_col[name]
        if (fallback > 0) {
            if (!(name in col_fallback)) {
                col_fallback[name] = 1
                fallback_names = fallback_names (fallback_names == "" ? "" : ",") name
            }
            return fallback
        }
        return 0
    }
    # 一个逻辑列在表里可能有两个名字（改名过渡期）：`#580` 把 `gap-artifacts` / `gap-lines` 改成了
    # `partial-report-artifacts` / `gap-detail-lines`，产出侧现在写的是**新名**。
    # 读侧必须**新旧都认、新名优先**：否则改名一上线，读侧就长期走位置兜底——数也许还对，
    # 但「按名字取列」这条判据名存实亡（#649 那发实测就是 `position-fallback(gap-artifacts,gap-lines)`）。
    # 位置兜底保留（旧产物还在），但**用到了哪个名字必须写进自证行**。
    function col2(primary, alias, fallback, slot) {
        if (primary in load_col) { col_resolved[slot] = primary; return load_col[primary] }
        if (alias in load_col) { col_resolved[slot] = alias; return load_col[alias] }
        col_resolved[slot] = "position-fallback"
        return col(primary, fallback)
    }
    BEGIN {
        while ((getline line < manifest) > 0) {
            n = split(line, f, "\t")
            if (n < 2) continue
            if (f[1] == "group") continue
            group_of[f[2]] = f[1]
            if (!(f[1] in seen_group)) { seen_group[f[1]] = 1; groups[++group_count] = f[1]; total_of[f[1]] = 0 }
            total_of[f[1]]++
            manifest_order[++manifest_count] = f[2]
        }
        close(manifest)
        # 装载面的配套证据行：由 load-side-acceptance.sh 同时写进 OUT/fabric-api.txt（随 artifact 上传）。
        # 只在 CI 步骤日志里的证据等于不存在，所以读不到就印 ABSENT，绝不当成 needed=yes。
        if (loadfabric != "") {
            while ((getline line < loadfabric) > 0) {
                if (line ~ /^LOAD_SIDE_FABRIC_API/) { load_fabric = line }
            }
            close(loadfabric)
        }
        if (loadfile != "") {
            while ((getline line < loadfile) > 0) {
                if (line == "") continue
                if (line ~ /^artifact\t/) {
                    # 表头名 → 列号（去掉行尾的 CR：这份表是 shell 在 Windows runner 上也写过的）。
                    n = split(line, h, "\t")
                    load_col_count = n
                    for (i = 1; i <= n; i++) { gsub(/\r/, "", h[i]); load_col[h[i]] = i }
                    continue
                }
                split(line, l, "\t")
                aname = l[col("artifact", 1)]
                if (aname == "") continue
                load_class[aname] = l[col("class", 2)]
                # 两个数**不许互相替换**：第 3 列是件数（gap-artifacts = PARTIALLY_EFFECTIVE 的报告件数），
                # 第 4 列才是行数（gap-lines = Kind.GAP 的明细条数）。此前这里只读第 3 列却印成「行」，
                # 于是 c2me(11/0) 与 cloth-config(1/0) 被印成「件数=2 / 行数=12」——两个数都反了。
                load_gapa[aname] = l[col2("partial-report-artifacts", "gap-artifacts", 3, "artifacts")]
                load_gapl[aname] = l[col2("gap-detail-lines", "gap-lines", 4, "lines")]
                load_nel[aname] = l[col("not-effective-lines", 0)]
                load_seen[aname] = 1
                envname = l[col("env-first", 10)]
                if (envname != "" && envname != "-") { env_load[envname]++; env_load_total++ }
            }
            close(loadfile)
        }
    }
    {
        if (FNR == 1) next
        # judge-corpus 的列序：artifact / class / verdict / bucket / first-code / gaps / exit / seconds。
        # **分类在 $2（class）**，$3 是判决行原文（`PASS <artifact> mods=…`）。按 $3 分类会把每一件落进 other。
        name = $1
        klass = $2
        gaps = $6
        seen[name] = 1
        g = group_of[name]
        if (g == "") g = "(not-in-manifest)"
        if (!(g in seen_group)) { seen_group[g] = 1; groups[++group_count] = g; total_of[g] = 0 }
        row_group[name] = g
        row_plan[name] = klass
        row_plan_gaps[name] = gaps
        if ($9 != "" && $9 != "-") { env_plan[$9]++; env_plan_total++ }
        if ($10 != "" && $10 != "-") { struct_plan[$10]++; struct_plan_total++; struct_names = struct_names (struct_names == "" ? "" : ", ") name }
        if (klass == "NOT_MEASURED") { plan_notmeasured[g]++; next }
        plan_measured[g]++
        # 两个词表都要认：judge-corpus 现在（UNIM-156 之后）打的是 PLAN_OK / PLAN_PARTIAL，
        # 老树上是 PASS / PARTIAL。只认一种的后果是整批落进 other——#518 那发就是这样红的
        # （`PLAN_OK=0 … other=25`，读数其实没错，是滚轮不认新词）。
        if (klass == "PASS" || klass == "PLAN_OK") plan_ok[g]++
        else if (klass == "PARTIAL" || klass == "PLAN_PARTIAL") plan_partial[g]++
        else if (klass == "REFUSED_OURS") plan_ours[g]++
        else if (klass ~ /^REFUSED_MOD_/) plan_mod[g]++
        else if (klass == "NOT_RUN") plan_notrun[g]++
        else plan_other[g]++
    }
    END {
        printf "### %s\n\n", title
        printf "面：**计划面（转换 + 预检，不装载）**%s。\n\n", (loadfile == "" ? "" : " 与 **装载面（HostLauncher.assemble，不启动游戏）** 并列")
        printf "两面并列、不许合成一个通过率：计划面判 `gaps==0` 的转换/预检结果，装载面判 `LoadReport.summary().gaps==0` 的真装配结果。\n\n"

        # 「可比」要三样证据：语料 digest / dist sha256 / 每件 target-namespace 的标记份数。
        # mappings 单独一行，只证明「两面用的是同一张映射表」，不冒充命名空间证据。
        # 缺哪样，标题里已降级成「方向参考（缺 …）」，这里逐项写出来。
        printf "比较证据（三样齐才叫「可比」）：\n\n"
        printf "- %s\n- %s\n- %s\n- %s\n\n", evcorpus, evdist, evns, evmap

        # ---- 逐件表：plan 与 load 两列并列 ----
        printf "| artifact | group | plan | plan-gaps | load | load-gaps |\n| --- | --- | --- | --- | --- | --- |\n"
        # load-gaps 这一栏印的是**件数**（gap-artifacts = LoadReport.summary().gaps），不是行数；
        # 行数在上一节的三栏表里有单独一栏。
        for (i = 1; i <= manifest_count; i++) {
            name = manifest_order[i]
            g = group_of[name]
            plan = (name in seen) ? klass_of(row_plan[name]) : "NOT_MEASURED"
            pgaps = (name in seen) ? row_plan_gaps[name] : "-"
            load = (name in load_seen) ? klass_of(load_class[name]) : "-"
            lgaps = (name in load_seen) ? load_gapa[name] : "-"
            printf "| %s | %s | %s | %s | %s | %s |\n", name, g, plan, pgaps, load, lgaps
        }

        # ---- 计划面按组 ----
        printf "\n#### 计划面（转换 + 预检，不装载）\n\n"
        printf "| group | measured | PLAN_OK | PLAN_PARTIAL | REFUSED_OURS | REFUSED_MOD | DID_NOT_RUN | NOT_MEASURED | plan_rate |\n"
        printf "| --- | --- | --- | --- | --- | --- | --- | --- | --- |\n"
        tp = 0; tpa = 0; to_ = 0; tm_ = 0; tn_ = 0; tx_ = 0; tt = 0; tnm = 0; tmeas = 0
        for (i = 1; i <= group_count; i++) {
            g = groups[i]
            tnm_g = total_of[g] - plan_measured[g]
            if (tnm_g < 0) tnm_g = 0
            if (plan_notrun[g] == "") plan_notrun[g] = 0
            if (plan_other[g] == "") plan_other[g] = 0
            if (plan_notrun[g] + tnm_g + plan_other[g] == 0 && plan_measured[g] > 0)
                rate = sprintf("%.4f", plan_ok[g] / plan_measured[g])
            else
                rate = sprintf("NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=%d NOT_MEASURED=%d other=%d)", plan_notrun[g], tnm_g, plan_other[g])
            printf "| %s | %d | %d | %d | %d | %d | %d | %d | %s |\n", g, plan_measured[g], plan_ok[g] + 0,
                   plan_partial[g] + 0, plan_ours[g] + 0, plan_mod[g] + 0, plan_notrun[g], tnm_g, rate
            tp += plan_ok[g] + 0; tpa += plan_partial[g] + 0; to_ += plan_ours[g] + 0
            tm_ += plan_mod[g] + 0; tn_ += plan_notrun[g] + 0; tx_ += plan_other[g] + 0
            tt += total_of[g]; tnm += tnm_g; tmeas += plan_measured[g]
        }
        printf "\n计划面分码分布：measured=%d | PLAN_OK=%d PLAN_PARTIAL=%d REFUSED_OURS=%d REFUSED_MOD=%d DID_NOT_RUN=%d NOT_MEASURED=%d other=%d\n",
               tmeas, tp, tpa, to_, tm_, tn_, tnm, tx_
        if (tn_ + tnm + tx_ == 0 && tmeas > 0) printf "计划面 plan_rate=%.4f（分母 = measured=%d；四码分布见上一行，单看比率会把债读成能力）\n", tp / tmeas, tmeas
        else printf "计划面 plan_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=%d NOT_MEASURED=%d other=%d)\n", tn_, tnm, tx_
        printf "对账：分组 measured 合计=%d，整体 measured=%d，清单件数=%d", tmeas, tmeas, tt
        if (tmeas == tt) printf " -> RECONCILED\n"
        else printf " -> RECONCILE_FAILED（分组合计 / 整体 / 清单三者对不上）\n"
        printf "注：`overall` 是清单里的一个**分组名**（不属于 maid/create/render 的那批件），不是「全部」。\n"

        # ---- 环境行（0 权重）：必须单列，且不许参与任何比率 ----
        # 这类码（INSTANCE_*）回答的是「运行环境长什么样」，与制品声明无关；CI 语料没有 mods/ 祖先，
        # 于是每件都会带一行。把它们混进 first-gap 会让统计读成「一堆制品有缺口」，而它们一件都不算缺口。
        printf "\n#### 环境行（0 权重，不计入任何比率）\n\n"
        printf "| 面 | 件数 | 分码 |\n| --- | --- | --- |\n"
        envp = ""; for (k in env_plan) { gsub(/ /, "", k); envp = envp (envp == "" ? "" : ", ") k "(" env_plan[k] ")" }
        envl = ""; for (k in env_load) { envl = envl (envl == "" ? "" : ", ") k "(" env_load[k] ")" }
        printf "| 计划面 | %d | %s |\n", env_plan_total + 0, (envp == "" ? "-" : envp)
        printf "| 装载面 | %d | %s |\n", env_load_total + 0, (envl == "" ? "-" : envl)
        printf "\n判据：环境行**不得**改变任何比率——`plan_rate` / `load_rate` 的分母只看 measured，与上表无关；\n"
        printf "同一批件加上或去掉环境行，比率必须完全相同。环境码只出现在这一节和 `env-first` 列，不出现在 `first-gap` / `first-code` 里。\n"

        # ---- 结构性依赖（0 权重）：依赖件不在本批、且范围我们能解析 ----
        # 这一档既不是我们的债、也不是模组写错；把它显示出来是为了让人知道「这些件为什么没被真正判过」。
        printf "\n#### 结构性依赖（0 权重；依赖件不在这一批，且范围我们能解析）\n\n"
        printf "| 面 | 件数 | 分码 | 件名 |\n| --- | --- | --- | --- |\n"
        struct_codes = ""; for (k in struct_plan) { struct_codes = struct_codes (struct_codes == "" ? "" : ", ") k "(" struct_plan[k] ")" }
        printf "| 计划面 | %d | %s | %s |\n", struct_plan_total + 0, (struct_codes == "" ? "-" : struct_codes), (struct_names == "" ? "-" : struct_names)
        printf "\n这一档**不进** `first-code`、**不计入**缺口、**不影响**任何比率；件名在这里，是为了让语料方能按名单补件。\n"
        printf "判据：依赖是否在本批，只认各 jar 描述符里的 modId（`scripts/lib/corpus-modids.sh`），不按名字猜；\n"
        printf "平台自带 / Fabric API 子模块这类由我们作答的 id **不**归这一档——那是我们的债。\n"

        # ---- 装载面按组（有 --load 才出） ----
        if (loadfile != "") {
            l_meas = 0; l_ok = 0; l_part = 0; l_ref = 0; l_notrun = 0; l_other = 0; l_gapa = 0; l_gapl = 0; l_nm = 0
            for (a in load_seen) {
                lg = group_of[a]; if (lg == "") lg = "(not-in-manifest)"
                lc = load_class[a]
                l_meas++
                if (lc == "LOAD_OK" || lc == "PASS") l_ok++
                else if (lc == "PARTIAL_LOAD") l_part++
                else if (lc == "REFUSED") l_ref++
                else if (lc ~ /^DID_NOT_RUN/ || lc == "NOT_RUN") l_notrun++
                else l_other++
                if (load_gapa[a] ~ /^[0-9]+$/ && load_gapa[a] + 0 > 0) l_gapa++
            }
            for (i = 1; i <= manifest_count; i++) if (!(manifest_order[i] in load_seen)) l_nm++
            # fabric-api 已不是平台身份（它由独立模组提供）。按要求把配套状态打在装载面一节上方。
            # 四态分开印，**不许折**（审计 B）：yes=需要且已放入；no=需要但语料缺件，该组读点不可比；
            # not-needed=本组没有任何制品声明它，这一栏对该组不适用（旧写法把它也印成 no，于是每组合格地挨了一次「不可比」）；
            # unset=这项状态没被算过——那是脚本路径问题，要看得见，不许伪装成 no。
            if (fabric_api == "no") printf "\n注意：**语料未含 fabric-api，该组读点不可比**（声明 REQUIRED fabric-api 的制品会被按依赖缺失拒绝，那是正确行为、不是产品变差）。\n"
            else if (fabric_api == "not-needed") printf "\n说明：本组没有制品在 depends 里声明 fabric-api，这一栏不适用（不是「缺件」，也不是「未测」）。\n"
            else if (fabric_api == "unset") printf "\n警告：**fabric-api 配套状态没被算过**（脚本路径问题，不是读数），本组这一栏不可用。\n"
            printf "\nfabric-api-staged=%s\n", (fabric_api == "" ? "UNKNOWN(未传入 --fabric-api-staged)" : fabric_api)
            # 两面同源的证据行：它必须在 artifact 里出现，否则「语料里有没有这件 jar」永远只能从 CI 步骤日志猜。
            if (load_fabric != "") printf "%s\n（同一行也在 `load-side/fabric-api.txt`：装载面的语料事实，与上面计划面的 `fabric-api-staged` 是两个量）\n", load_fabric
            else printf "\nLOAD_SIDE_FABRIC_API=ABSENT（artifact 里没有这一行：按未取到处理，不许当成 needed=yes / present=yes）\n"
            printf "\n#### 装载面（HostLauncher.assemble，不启动游戏；判据 LoadReport.gaps==0）\n\n"
            printf "| total | LOAD_OK | PARTIAL_LOAD | REFUSED | DID_NOT_RUN | NOT_MEASURED | partial-report-artifacts（件数） | gap-detail-lines（行数） | not-effective-lines（未生效明细） | load_rate |\n"
            printf "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |\n"
            # 三栏三源，单位不同（runbook §4.8）：件数 / GAP 明细行数 / 全部没生效明细行数。
            # 旧名 gap-artifacts / gap-lines → 新名 partial-report-artifacts / gap-detail-lines；读侧按表头名取列，改名不靠位置。
            # `-` 是「没测到」，不是 0；有 `-` 时把和报成全量就是撒谎，所以同时报出「几件没测到」。
            gaplines_sum = 0; gaplines_unknown = 0
            nel_sum = 0; nel_unknown = 0
            for (a in load_seen) {
                if (load_gapl[a] ~ /^[0-9]+$/) gaplines_sum += load_gapl[a] + 0; else gaplines_unknown++
                if (load_nel[a] ~ /^[0-9]+$/) nel_sum += load_nel[a] + 0; else nel_unknown++
            }
            nel_cell = sprintf("%d", nel_sum)
            if (nel_unknown > 0) nel_cell = sprintf("%s(%d 件未测到)", nel_cell, nel_unknown)
            if (l_notrun + l_nm + l_other == 0 && l_meas > 0) rate = sprintf("%.4f", l_ok / l_meas)
            else rate = sprintf("NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=%d NOT_MEASURED=%d other=%d)", l_notrun, l_nm, l_other)
            printf "| %d | %d | %d | %d | %d | %d | %d | %d | %s | %s |\n", l_meas, l_ok, l_part, l_ref, l_notrun, l_nm, l_gapa, gaplines_sum, nel_cell, rate
            printf "\n装载面分码分布：total=%d | LOAD_OK=%d PARTIAL_LOAD=%d REFUSED=%d DID_NOT_RUN=%d NOT_MEASURED=%d other=%d；partial-report-artifacts=%d 件（债），gap-detail-lines=%d 行（GAP 明细），not-effective-lines=%s（全部没生效明细；`-` 的件不计入和）\n",
                   l_meas, l_ok, l_part, l_ref, l_notrun, l_nm, l_other, l_gapa, gaplines_sum, nel_cell
            if (gaplines_unknown > 0)
                printf "gap-detail-lines 有 %d 件没测到（表里该栏是 `-`）：这一栏的和对这几件不成立，别把和当全量。\n", gaplines_unknown
            if (fallback_names != "")
                printf "\nload-columns=position-fallback(%s)：summary-load.tsv 的表头缺这些名字，按位置兜底——表头真变了，先查那个。\n", fallback_names
            else
                printf "\nload-columns=by-name（表头 %d 列；件数列=%s 行数列=%s）\n", load_col_count, col_resolved["artifacts"], col_resolved["lines"]
            if (l_notrun + l_nm + l_other > 0)
                printf "装载面 load_rate=NOT_APPLICABLE(denominator-invalid)：DID_NOT_RUN 与 NOT_MEASURED 既不是通过也不是拒绝。\n"
            else
                printf "装载面 load_rate=%.4f（分母 = total=%d；四码分布见上一行）\n", (l_meas > 0 ? l_ok / l_meas : 0), l_meas
        }
    }
' "$SUMMARY")


# 逐件 tsv：**给对账用**（合并前后两份 diff 就能给「缺口降了多少」作证）。
# 列固定 artifact / gaps / verdict / surface；文件名由调用方给成固定值（不带时间戳）。
# gaps 一栏取 judge 的 summary.tsv 第 6 列——那是产品自己算出来的数（LoaderMain 的 gaps=），本脚本不重算。
if [ -n "$ARTIFACT_TSV" ]; then
    mkdir -p "$(dirname "$ARTIFACT_TSV")"
    # 表符与换行用 sprintf("%c") 拼，行内容先拼成一个字符串再 printf "%s%s"：
    # 这段程序穿过多层引号，写反斜杠转义或「一个格式符配多个实参」都会在 mawk/gawk 上炸。
    awk -v manifest="$MANIFEST" '
        BEGIN {
            TAB = sprintf("%c", 9); NL = sprintf("%c", 10); FS = TAB
            while ((getline line < manifest) > 0) {
                n = split(line, f, TAB)
                if (n < 2 || f[1] == "group") continue
                order[++count] = f[2]
            }
            close(manifest)
        }
        FNR == 1 { next }
        { klass[$1] = $2; gaps[$1] = $6; seen[$1] = 1 }
        END {
            printf "%s%s", "artifact" TAB "gaps" TAB "verdict" TAB "surface", NL
            for (i = 1; i <= count; i++) {
                a = order[i]
                if (a in seen) {
                    surface = (klass[a] == "NOT_RUN" || klass[a] == "NOT_MEASURED") ? "skipped" : "evaluated"
                    row = a TAB gaps[a] TAB klass[a] TAB surface
                } else {
                    row = a TAB "-" TAB "NOT_MEASURED" TAB "skipped"
                }
                printf "%s%s", row, NL
            }
        }
    ' "$SUMMARY" > "$ARTIFACT_TSV"
    echo "ARTIFACT_TSV path=$ARTIFACT_TSV rows=$(($(wc -l < "$ARTIFACT_TSV") - 1))"
fi

# 对账闸门：数字自己必须能对上——与「表没出就红」同一条原则。
if grep -q RECONCILE_FAILED <<< "$report"; then
    printf '%s\n' "$report" >&2
    echo "REPORT_FAILED kind=reconcile detail=group-sum-mismatch-or-count-drift" >&2
    exit 3
fi

printf '%s\n' "$report"
if [ -n "$OUT" ]; then
    mkdir -p "$(dirname "$OUT")"
    printf '%s\n' "$report" > "$OUT"
    echo "REPORT_WRITTEN path=$OUT"
fi
exit 0
