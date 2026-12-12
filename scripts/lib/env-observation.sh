#!/usr/bin/env bash
# 环境观测码（environment observation codes）：验收侧的口径分界线。
#
# 这类码回答的是「**运行环境**长什么样」——例如「这份制品所在目录能不能看出属于哪个游戏实例」——
# 与制品声明的注册项、Mixin、依赖**无关**。它们由产品作为观测行（`Plan.notes` / `LoadReport`
# 的 OBSERVATION 明细）产出，本来就不在缺口账里。
#
# 但在验收侧它们曾经混进「每件制品首条码」：CI 语料是 `corpus1201/<分组>/<jar>`，
# 没有 `mods/` 或 `versions/` 祖先，于是**每一件**都会带一行 `INSTANCE_NONE`，
# 于是首条码统计里全是环境噪声，读起来像「一堆制品有缺口」。
#
# 规矩（2026-12-12 主导者定）：
#   1. 环境观测码**不得**出现在 `first-code` / `first-gap` 里；
#   2. 环境观测码**不得**计入 `gap-lines`；
#   3. 环境行的件数是 **0 权重**：它的变化不许让任何比率（plan_rate / load_rate）动一点。
#      判据是「同一批件，加了/去了环境行，比率完全相同」。
#
# 用法：`source scripts/lib/env-observation.sh` 后调 `is_env_observation_code <code>`，
# 命中返回 0。只列出**已定因**的家族，不要在这里做宽泛前缀匹配——宽泛匹配会把真实缺口也吞掉。

is_env_observation_code() {
  case "${1:-}" in
    INSTANCE_NONE|INSTANCE_ROOT|INSTANCE_EVIDENCE_UNREADABLE|INSTANCE_AMBIGUOUS)
      return 0
      ;;
    *)
      return 1
      ;;
  esac
}

# 一行里取第一个环境观测码（没有就空）：给「把环境行挪到单独一栏」的调用方用。
env_observation_code_of() {
  local line=${1:-} code
  code=$(printf '%s' "$line" | sed -n 's/^refusal [A-Z_]*\/\([A-Za-z0-9_]*\).*/\1/p')
  if is_env_observation_code "$code"; then
    printf '%s' "$code"
  fi
}
