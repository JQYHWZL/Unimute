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
  # 名单必须与产出方逐条对齐：`convert/classification/InstanceLocator.java` 的 `observations.add(...)` 里
  # 出现的标签就是这些（INSTANCE_FROM_PATH / INSTANCE_ROOT / INSTANCE_NONE / INSTANCE_VERSION_UNRESOLVED /
  # INSTANCE_ONLY_ONE_VERSION / INSTANCE_MANY_VERSIONS / INSTANCE_LOADER）。
  # **故意不收** `INSTANCE_CACHE_UNREADABLE`：它由 `convert/NestedModules.java:204` 作为**缺陷**上报，
  # 收进来就是把一条真缺陷洗成环境噪声。前缀匹配同理不做——`INSTANCE_` 前缀下两种都有。
  case "${1:-}" in
    INSTANCE_NONE|INSTANCE_ROOT|INSTANCE_EVIDENCE_UNREADABLE|INSTANCE_AMBIGUOUS|\
    INSTANCE_FROM_PATH|INSTANCE_VERSION_UNRESOLVED|INSTANCE_ONLY_ONE_VERSION|INSTANCE_MANY_VERSIONS|\
    INSTANCE_LOADER)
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
  # 取码只认契约 §3.1 的 `code=` 那一格（行头只是同一个码的另一个视角）；旧的 `refusal <桶>/<码>`
  # 留作回落——盘上的历史日志仍是那个形态。
  code=$(printf '%s' "$line" | sed -n 's/.*refusal[[:space:]][^ ]*[[:space:]]code=\([A-Za-z0-9_]*\).*/\1/p')
  if [ -z "${code:-}" ]; then
    code=$(printf '%s' "$line" | sed -n 's/.*refusal[[:space:]]code=\([A-Za-z0-9_]*\).*/\1/p')
  fi
  if [ -z "${code:-}" ]; then
    code=$(printf '%s' "$line" | sed -n 's/.*refusal [A-Z_]*\/\([A-Za-z0-9_]*\).*/\1/p')
  fi
  if is_env_observation_code "$code"; then
    printf '%s' "$code"
  fi
}

# 「我方债」类拒绝码：含义是**我们没做到**，不是模组写错、也不是冲突。
# 2026-12-13 项目经理裁定：这类码一出现，归因必定是我方债——「我们没把全场的提供方算全」
# 不是模组的问题；「这个参数形态我们没实现」也不是。
# 所以验收侧**不许**把它们写成 REFUSED_BATCH（那个名字留给真冲突 / 真模组缺陷，即有可重算最小见证的那些），
# 而要写成 BATCH_OUR_DEBT + 码，含义是「整批降级为我方债」。
is_our_debt_refusal_code() {
  case "${1:-}" in
    DEPENDENCY_UNRESOLVABLE|DEPENDENCY_RANGE_UNPARSEABLE|ENTRYPOINT_ARGUMENT_UNSUPPORTED)
      return 0
      ;;
    MIXIN_SLICE_UNSUPPORTED|MIXIN_TARGET_INHERITED_UNSUPPORTED|MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT)
      return 0
      ;;
    *)
      return 1
      ;;
  esac
}
