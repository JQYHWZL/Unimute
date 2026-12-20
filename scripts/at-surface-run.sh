#!/usr/bin/env bash
# AT surface 的 CI 夹具：一次跑出「选了哪几张表 + 各档计数 + CARRIED 前后对比」。
#
# 为什么要有这个文件：这套读数以前是人手工起 JVM 跑的（CRW 22 之后设备上不许再跑），
# 而它本来就该是批次 CI 的常驻项——「三张表是不是同一版本」「CARRIED 是多少」每批都会变。
#
# 用法：
#   scripts/at-surface-run.sh --client <client.jar> --table <映射表目录> \
#                             --at <cfg 或含 cfg 的 jar> [--at <再来一个>] [--at a.jar,b.jar]
#                             \   # --at 可以重复给，也可以一次逗号并列；两种都累加
#                             --out <输出目录> [--patched <patched-client.jar>] [--version 1.21.1] [--dry-run]
#
# 三个输入各自是什么（必须与 CI 的产物对齐，指错一个读数就没有意义）：
#   --client  Mojang 官方客户端 jar（unpatched）：CI 由 scripts/fetch-mojang-inputs.sh 落盘（见其 :206/:287）。
#   --table   一套**同版本**的投影表目录，例如 libs/version-tables/1.21.1/maps/：
#             目录里必须有 official-mojmap-intermediary-*.tiny、mojmap-srg-*.tiny、srg-intermediary-*.tiny
#             三张（或它的 manifest.json 声明了这一组）。装配器只在**这个目录**里找配套表，跨目录找会混版。
#   --patched 补丁后的客户端（含 Forge patched 成员）。**没有它时读数是有偏的**：只在补丁后才存在的
#             成员会被记成 TARGET_ABSENT，那读的是「输入选错」而不是「我们没承载」。CI 当前只有
#             unpatched client.jar，所以不带 --patched 时本脚本会在输出里打 UNPATCHED_INPUT。
#
# 退出码：0 = 读数取到；1 = 输入/环境问题（并打出原因）；2 = 工具自身失败。
set -uo pipefail

die() { echo "AT_SURFACE_INPUT_ERROR $*" >&2; exit 1; }

client=""; table_dir=""; ats=""; out=""; patched=""; version=""; dry_run=0
while [ $# -gt 0 ]; do
  case "$1" in
    --client) client="${2:-}"; shift 2 ;;
    --table) table_dir="${2:-}"; shift 2 ;;
    --patched) patched="${2:-}"; shift 2 ;;
    --at) ats+="${ats:+,}${2:-}"; shift 2 ;;
    --out) out="${2:-}"; shift 2 ;;
    --version) version="${2:-}"; shift 2 ;;
    --dry-run) dry_run=1; shift ;;
    *) die "unknown argument: $1" ;;
  esac
done

[ -n "$client" ] || die "--client 必须给（Mojang 官方客户端 jar）"
[ -f "$client" ] || die "--client 不是文件：$client"
[ -n "$table_dir" ] || die "--table 必须给（一套同版本的投影表目录）"
[ -d "$table_dir" ] || die "--table 不是目录：$table_dir"
[ -n "$ats" ] || die "--at 至少要给一个（cfg 文件或含 cfg 的制品 jar）"
[ -n "$out" ] || die "--out 必须给（输出目录）"

if [ -z "$version" ]; then
  version="$(basename "$table_dir" | sed -n 's/^maps-//p')"
fi
[ -n "$version" ] || die "推不出版本：请显式给 --version（目录名不是 maps-<版本> 形态）"

# 表组自证：三张必须同目录到齐。缺一张就说明「这一组没配齐」，读数不要往下走——
# 拿着缺表的集合算 CARRIED，数字会像「我们没承载」，其实是我们没配齐。
tables=()
for prefix in official-mojmap-intermediary mojmap-srg srg-intermediary; do
  found="$(find "$table_dir" -maxdepth 1 -name "${prefix}-*.tiny" -type f | sort | head -1)"
  [ -n "$found" ] || die "PROJECTION_SET_INCOMPLETE missing=${prefix}- directory=${table_dir}"
  tables+=("$(basename "$found")")
done
echo "AT_TABLES version=${version} tables=${tables[0]},${tables[1]},${tables[2]}"

if [ -z "$patched" ]; then
  echo "UNPATCHED_INPUT 只给了 unpatched client（$client）：只在补丁后才存在的成员会被记成 TARGET_ABSENT，"
  echo "UNPATCHED_INPUT 这一档读数应读作上界，不许当作「我们没承载」的结论。"
fi

at_args=()
IFS=',' read -r -a at_list <<< "$ats"
for one in "${at_list[@]}"; do
  [ -f "$one" ] || die "--at 指向的文件不存在：$one"
  at_args+=(--at "$one")
done

mkdir -p "$out"
# `--table` 收的是**一张表**（`official-mojmap-intermediary-*.tiny`），不是目录：
# 承载面这一侧由 `ModProjectionTables.assemble` 在**同一目录**里找配套的 mojmap-srg / srg-intermediary。
# 传目录会被 `MappingLibrary.classify` 判成「表不存在」——实测 `REFUSED MAPPING_TABLE_ABSENT: libs/maps 不存在`，
# 而那句读起来像路径写错了，实际上路径是对的、形态不对。上面那段 `AT_TABLES` 的三张同目录自证仍然有效。
cmd=(java -cp "${AT_SURFACE_CLASSPATH:?请给 AT_SURFACE_CLASSPATH（CI 里是 loader-dist 的 classpath）}"
     dev.unimute.preflight.host.AccessTransformerSurfaceMain
     --version "$version" --client "$client" --table "$table_dir/${tables[0]}" --out "$out" "${at_args[@]}")
if [ -n "$patched" ]; then
  [ -f "$patched" ] || die "--patched 不是文件：$patched"
  cmd+=(--patched "$patched")
fi

printf 'AT_SURFACE_CMD %s\n' "${cmd[*]}"
if [ "$dry_run" -eq 1 ]; then
  echo "AT_SURFACE_DRY_RUN 只打了命令行，没有执行（拿去核对参数指向对不对）"
  exit 0
fi

log="$out/at-surface.log"
# 退出码先取下来再判：写 `if ! cmd; then echo "… exit=$?"` 时 `$?` 是**取反之后**的状态（恒 0），
# 判决行于是说 `exit=0` 而进程其实失败了——这类「判决行与事实不符」正是本项目反复记过的那种坏法。
"${cmd[@]}" >"$log" 2>&1
status=$?
if [ "$status" -ne 0 ]; then
  echo "AT_SURFACE_FAILED exit=$status log=$log" >&2
  grep -E "PROJECTION_SET_INCOMPLETE|PROJECTION_SET_AMBIGUOUS|TABLE_GAP|Exception" "$log" >&2 || true
  exit 2
fi

# 三行可判读原文：选中的表（上面已打）、各档计数、缺表原文。
grep -E '^at-surface' "$log" || echo "at-surface summary=<absent>（工具没打汇总行，读数未取到）"
grep -E 'CARRIED|TABLE_GAP' "$log" || true
grep -E "PROJECTION_SET_INCOMPLETE|PROJECTION_SET_AMBIGUOUS" "$log" || true
# 「跑成功了」与「量到了东西」是两件事：`at.lines=0` 说明**没有一条规则进来**
# （2026-12-19 实测：调用方给了两个 `--at`，而本脚本每次覆盖而非累加，于是只剩语料 jar，
# 内置那份 457 行的 cfg 被丢掉，读数 rows=0 —— 那一发是绿的，却什么都没量）。
reading=$(grep -oE 'at\.lines=[0-9]+' "$log" | head -1 | cut -d= -f2)
[ -n "$reading" ] || { echo "AT_SURFACE_FAILED kind=no-at-lines（工具没打 at.lines：读数不可判）" >&2; exit 2; }
if [ "$reading" -eq 0 ]; then
  echo "AT_SURFACE_EMPTY_READING at.lines=0（一条 AT 规则都没进来：先核 --at 指向的文件里到底有没有规则）" >&2
  exit 2
fi
echo "AT_SURFACE_OK out=$out log=$log at.lines=$reading"
