#!/usr/bin/env bash
# 判决 → 判定面词表（PLAN_* / REFUSED_* / NOT_*）的唯一映射，外加它的反例自测。
#
# 为什么抽成一份 lib：`judge-corpus.sh` 与将来的合并/复算入口都要用同一条映射；
# 各写一份的后果不是「两个数不一样」，而是同一个码在两份报表里各有一个归类，
# 而读表的人只能看见两个互相矛盾的数字（2026-12-20 就是这条：同一批件，
# 结构性依赖被清空码之后落进 `MOD_DEFECT` 的兜底分支，7 件「安装侧缺件」被记成模组缺陷）。
#
# shellcheck shell=bash

# 判决 → 词表。第 6 个入参是 `structural` 列（依赖件不在本次装载集合里的那件依赖 id）。
#
# **空码不许兜底成「模组缺陷」**：`first-code` 会被两处挪走——环境观测码（INSTANCE_*，
# 见 `lib/env-observation.sh`）与结构性依赖码（见 `structural_dep_of_log`）。挪走之后
# `bucket` 仍然是产品在判决行上盖的那个桶，于是 `case "$code" in *)` 会把「我们没分类」
# 读成「模组的其它缺陷」。这两种情形都不是模组写坏：
#   * 结构性依赖（缺的是一件普通模组的 id）→ 安装侧缺件，记 `REFUSED_MOD_DEPENDENCY`；
#   * 其它空码（环境观测等）              → 归因没算出来，按「指不出上游就记我方债」记 `REFUSED_OURS`。
# 「码 → 谁的账」的唯一判据：读 `rules/code-owners.tsv`，与 `scripts/lib/attribution.py` 是同一张表。
# 两遍扫描（先精确码、后 prefix:），所以表里行的先后不影响结果；表坏了（读不到）就让 awk 报非零，
# 调用方拿到空 owner —— 那时 classify 会落到 `REFUSED_MOD_DEFECT`，与「表里没这个码」同一结局，
# 不会把「读不到表」静默算成「非我方」。
JUDGE_CLASSIFY_TABLE="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/rules/code-owners.tsv"

code_owner() { # $1 code → owner（空串表示表里没有这个码）
    [ -n "${1:-}" ] || { printf ''; return; }
    local table=$JUDGE_CLASSIFY_TABLE exact prefix
    exact=$(awk -F'	' -v code="$1" '/^#/ || NF < 3 || $1 == "match" { next } $1 !~ /^prefix:/ && $1 == code { print $2; exit }' "$table")
    if [ -n "$exact" ]; then printf '%s' "$exact"; return; fi
    prefix=$(awk -F'	' -v code="$1" '/^#/ || NF < 3 || $1 == "match" { next } $1 ~ /^prefix:/ { p = substr($1, 8); if (index(code, p) == 1) { print $2; exit } }' "$table")
    printf '%s' "$prefix"
}

classify() { # $1 verdict-line $2 bucket $3 code $4 gaps $5 surface [$6 structural]
  local verdict=$1 bucket=$2 code=$3 gaps=$4 surface=${5:-evaluated} structural=${6:-}
  case "$verdict" in
    "") printf 'NOT_RUN' ;;
    PASS*)
      if [ "${gaps:-0}" -gt 0 ] 2>/dev/null; then printf 'PLAN_PARTIAL'
      elif [ "$surface" = "skipped" ]; then printf 'NOT_MEASURED'
      else printf 'PLAN_OK'; fi ;;
    *)
      case "$bucket" in
        MOD_CONFLICT) printf 'REFUSED_MOD_CONFLICT' ;;
        # 环境缺件（第四档，CLS-001 / DEC-2001）：安装侧事实，**不进通过率分子**——
        # 分子只有 PLAN_OK（`plan.ok.<label>` 直接数 PLAN_OK 行），所以这里必须是一个 REFUSED_* 词，
        # 不能落进 PASS 那一支，也不能折进 REFUSED_OURS（那是我们的债，对玩家说的话不同）。
        ENVIRONMENT) printf 'REFUSED_ENV' ;;
        MOD_DEFECT)
          # 「这个码算谁的」只有一份判据：`rules/code-owners.tsv`（与 python 侧 `attribution.py` 同一张表）。
          # 此前这里是五枚码的硬编码 `case`，与 `scripts/mod-matrix-summary.py` 的两套前缀表各写一份。
          local owner
          owner=$(code_owner "$code")
          if [ "$owner" = "MOD_DEPENDENCY" ]; then printf 'REFUSED_MOD_DEPENDENCY'
          elif [ -z "$code" ]; then
            if [ -n "$structural" ]; then printf 'REFUSED_MOD_DEPENDENCY'
            else printf 'REFUSED_OURS'; fi
          else printf 'REFUSED_MOD_DEFECT'; fi ;;
        *) printf 'REFUSED_OURS' ;;
      esac ;;
  esac
}

# 自测：每次跑判定面都先验一遍映射，正例与反例成对。
# 反例存在的理由：把「空码 → REFUSED_MOD_DEPENDENCY」写成无条件，等于把任何没分类的
# 模组缺陷都洗成非我方问题；把「空码 → REFUSED_MOD_DEFECT」写成兜底，就是本轮这 7 件的错。
judge_classify_self_test() {
  local failures=0 cases=0 got want name
  _expect() { # $1 name, $2 want, rest = classify args
    local tag=$1 expected=$2
    shift 2
    cases=$((cases + 1))
    got=$(classify "$@")
    if [ "$got" != "$expected" ]; then
      echo "JUDGE_CLASSIFY_SELFTEST_FAIL case=$tag want=$expected got=$got" >&2
      failures=$((failures + 1))
    fi
  }
  # 没有判决行 = 没跑起来，不是被拒绝。
  _expect no-verdict NOT_RUN "" "" "" 0 evaluated ""
  # 干净件与带债件。
  _expect plan-ok PLAN_OK "PASS" "" "" 0 evaluated ""
  _expect plan-partial PLAN_PARTIAL "PASS" "" "" 7 evaluated ""
  # 注入面没评估过：不进分子，也不并进 NOT_RUN。
  _expect not-measured NOT_MEASURED "PASS" "" "" 0 skipped ""
  # 依赖缺件（码还在 first-code 里）。
  _expect dep-code-kept REFUSED_MOD_DEPENDENCY "REFUSED" "MOD_DEFECT" "DEPENDENCY_MISSING" 0 evaluated ""
  # 结构性依赖：码被挪走 + structural 列有值 → 仍是缺件，不许变模组缺陷。
  _expect structural-blank-code REFUSED_MOD_DEPENDENCY "REFUSED" "MOD_DEFECT" "" 0 evaluated "sodium"
  # 环境观测码被挪走（structural 为空）→ 归因没算出来，记我方债。
  _expect env-blank-code REFUSED_OURS "REFUSED" "MOD_DEFECT" "" 0 evaluated ""
  # 真正的模组缺陷：码在、且不属于依赖族。
  _expect real-mod-defect REFUSED_MOD_DEFECT "REFUSED" "MOD_DEFECT" "MIXIN_REQUIRE_COUNT_UNMET" 0 evaluated ""
  # 第四档：环境缺件自成一词，**既不算通过**（不是 PLAN_OK）、也不并进我方债。
  _expect env-bucket REFUSED_ENV "REFUSED" "ENVIRONMENT" "DEPENDENCY_MISSING" 0 evaluated ""
  # 反例：同一个缺依赖事件若被产品记进 MOD_CONFLICT，那是产品那边归错了，不许被这一层洗成环境缺件。
  _expect env-only-from-its-own-bucket REFUSED_MOD_CONFLICT "REFUSED" "MOD_CONFLICT" "DEPENDENCY_MISSING" 0 evaluated ""
  # 冲突与加载器侧。
  _expect conflict REFUSED_MOD_CONFLICT "REFUSED" "MOD_CONFLICT" "MOD_ID_DUPLICATE" 0 evaluated ""
  _expect ours REFUSED_OURS "REFUSED" "LOADER_DEFECT" "MIXIN_TARGET_MEMBER_UNRESOLVED" 0 evaluated ""
  unset -f _expect
  if [ "$failures" -ne 0 ]; then
    echo "JUDGE_CLASSIFY_SELFTEST failed cases=$failures" >&2
    return 1
  fi
  echo "JUDGE_CLASSIFY_SELFTEST ok cases=$cases"
  return 0
}
