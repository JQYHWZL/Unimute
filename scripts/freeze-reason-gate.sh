#!/usr/bin/env bash
# freeze 作业的唯一入口：把「重算理由」当成一次有码的输入校验，而不是等 freezeContract 抛栈。
#
# 事故（ci run 51088096705，2026-12-22，review/arch-audit）：dispatch 传进来的
# `arch-audit round3: merges + freeze` 不合格，作业死在
# `java.lang.IllegalArgumentException: 重算理由不合格，拒绝重算: [...]`。判据本身是对的
# （无信息理由不许重算），错的只是**它怎么说**：日志里既没有码，也没告诉下发的人该填成什么样，
# 读日志的人只能从栈里猜「是不是我哪里写漏了」。
#
# 判据只有一份：`ContractFreezer#reasonProblems`（`build.gradle` 的 `freezeContract` 调它）。
# 本脚本**不重写规则**——多一份「什么算合格理由」的实现，就会出现「CI 放行、freezeContract 照拒」
# 或者反过来，而两处各说各话时读日志的人无法分辨哪一个是真的。这里只做两件事：
#
#   ① 空/空白理由在启动 gradle **之前**就带码拒绝：省掉一次编译，也不留一段栈；
#   ② 把权威判据自己吐出来的那几句归类成码，把「要填什么」印出来；其余失败**原样透出** exit 码
#      （不许被这个分类器吞成「理由问题」，那会把一次编译失败伪装成一次输入不合格）。
#
# 空串（根本没传 reason）不归这里管：freeze 作业的 `if:` 已经跳过它，那是「没有 freeze 意图」。
# 空白串会进到这个脚本——它**等于没填**，所以必须带码失败。理由里不许有默认值：
# 写死在文件里的不是理由，是文本；而一个「会静默通过的默认值」等于把这道门禁关掉。
set -uo pipefail

FREEZE_REASON_MISSING_CODE=FREEZE_REASON_MISSING
FREEZE_REASON_INVALID_CODE=FREEZE_REASON_INVALID

# 「要填什么」只有这一处文案：判据改了理由格式，改这里；两处各写一份就又回到今天这个病。
freeze_reason_recipe() {
  cat <<'RECIPE'
要填的是一条**能被人复核**的理由，四条同时满足（判据：dev.unimute.contract.ContractFreezer#reasonProblems）：
  1. 至少 20 个字符；
  2. 写出增删改数量，例如「新增 3 项、变更 1 项、移除 0 项」；
  3. 点名至少一个受影响的契约条款（CLS-NNN），且该条款真的在 ClauseRegistry 里；
  4. 不含「例行更新」「常规维护」这类无信息措辞。
照着下发（把 ref 换成要重算的那条分支）：
  gh workflow run ci.yml -f ref=<分支> -f reason="新增 2 项（contracts/compat.json、records/x.json）、变更 1 项（docs/loader-cli-contract.md）、移除 0 项；影响 CLS-012 的拒绝面"
RECIPE
}

# $1 = 理由。空/纯空白返回 0（＝没填）。
freeze_reason_blank() {
  case "$(printf '%s' "${1-}" | tr -d '[:space:]')" in
    '') return 0 ;;
    *) return 1 ;;
  esac
}

# 日志的「可读视图」：判据的原话是中文，而 JDK 在 Windows 上按**平台代码页**（GBK）写 stderr，
# 在 CI 上按 UTF-8。按字节 grep 只在其中一种上成立——2026-12-22 在本机实测：同一条不合格理由
# 落到 rc 1 而不是 rc 3，码和「要填什么」都没出来，与这次要治的形态一模一样。
# 所以先按 UTF-8 直读，不行再把整段按 GBK 转一次。
freeze_reason_log_view() { # $1 = 原始日志 → 打印可读的那一版
  local log=${1-} converted
  if grep -qE '重算理由不合格|重算冻结清单必须给出理由' <<< "$log"; then
    printf '%s' "$log"
    return 0
  fi
  if command -v iconv >/dev/null 2>&1; then
    converted=$(printf '%s' "$log" | iconv -f GBK -t UTF-8 2>/dev/null) || converted=""
    if [ -n "$converted" ] && grep -qE '重算理由不合格|重算冻结清单必须给出理由' <<< "$converted"; then
      printf '%s' "$converted"
      return 0
    fi
  fi
  printf '%s' "$log"
}

# 这一档失败到底是不是「理由不合格」。$1 = 原始日志，$2 = 可读视图。
freeze_reason_is_rejection() {
  local log=${1-} view=${2-}
  if grep -qE '重算理由不合格|重算冻结清单必须给出理由' <<< "$view"; then
    return 0
  fi
  # 最后一道与字符集无关的记号：契约判据的拒绝只有一处，就是 `ContractFreezer.freeze` 抛
  # IllegalArgumentException（ContractFreezer.java:101）。两个记号都是 ASCII，两种代码页下字节相同。
  grep -qF 'IllegalArgumentException' <<< "$log" && grep -qF 'ContractFreezer.freeze(' <<< "$log"
}

# 把权威判据的失败归类成码。$1 = gradle 日志原文，$2 = gradle 的退出码。
# 返回：0 = 不算理由问题（调用方按 $2 透出）；3 = 理由不合格（已带码说明）。
freeze_reason_classify() {
  local log=${1-} rc=${2-1} reason=${CONTRACT_CHANGE_REASON-} view
  view=$(freeze_reason_log_view "$log")
  if ! freeze_reason_is_rejection "$log" "$view"; then
    return 0
  fi
  {
    echo "${FREEZE_REASON_INVALID_CODE} reason=\"${reason}\"（判据：ContractFreezer#reasonProblems，未重算任何清单）"
    # 权威判据自己的原话一行不删：它点名了「缺数量」还是「缺条款」，改写它就等于把证据换成我们的说法。
    # 但**被代码页吃掉的原话不许当成原话印**：Windows 上 gradle 转述子进程输出时会把不可映射的字节
    # 换成 U+FFFD，那时再把这行贴出来，读的人会把乱码当成「判据就是这么写的」。这种情况改印一句
    # 说明并指向日志文件——留痕，但不伪装成证据（2026-12-22 本机实测就是这个形态）。
    if grep -qF $'�' <<< "$view"; then
      echo "  （判据原话在本机的输出流里已被代码页吃掉（U+FFFD），完整原文见 build/gradle-attempt-1.log；下面的要求即它要的东西）"
    else
      grep -aE '重算理由|重算冻结清单|IllegalArgumentException' <<< "$view" | head -5 | sed 's/^/  /'
    fi
    freeze_reason_recipe
  } >&2
  return 3
}

# gradle 那一次怎么跑，只在这一处回答。`FREEZE_GRADLE_RUNNER` 存在只为让用例能在**不起 gradle**
# 的前提下验完整的出口（空理由 / 理由被拒 / 非理由类失败三档）；默认值就是唯一的生产调用方式，
# 用例里有一条断言默认值指向仓里真有的脚本，免得这个缝哪天指向一个不存在的路径。
freeze_reason_runner() {
  printf '%s' "${FREEZE_GRADLE_RUNNER:-bash scripts/gradle-with-retry.sh}"
}

freeze_reason_main() {
  local reason=${CONTRACT_CHANGE_REASON-} log rc
  if freeze_reason_blank "$reason"; then
    {
      echo "${FREEZE_REASON_MISSING_CODE}: freeze 作业拿到了空/空白理由（等于没填），拒绝重算，未启动 gradle。"
      freeze_reason_recipe
    } >&2
    return 2
  fi

  log=$($(freeze_reason_runner) \
    --max-workers=2 \
    -Dorg.gradle.jvmargs="-Xmx1500m -XX:MaxMetaspaceSize=512m" \
    freezeContract \
    -PcontractChangeReason="$reason" 2>&1)
  rc=$?
  printf '%s\n' "$log"

  if [ "$rc" -eq 0 ]; then
    echo "FREEZE_REASON_OK bytes=${#reason}"
    return 0
  fi

  freeze_reason_classify "$log" "$rc"
  local classified=$?
  [ "$classified" -eq 3 ] && return 3
  # 非理由类失败：原样透出 gradle 的退出码，一行都不改写。
  return "$rc"
}

if [ "${BASH_SOURCE[0]:-$0}" = "$0" ]; then
  freeze_reason_main "$@"
fi
