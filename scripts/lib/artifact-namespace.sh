#!/usr/bin/env bash
# 「这件制品的目标名写在哪个命名空间」——**一处实现、两处消费**。
#
# 计划面（`scripts/judge-corpus.sh`）与装载面（`scripts/load-side-acceptance.sh`）都必须按**同一套规则**
# 逐件喂 `--target-namespace`，否则两面对同一件制品的判据基础不同，缺口码分布不可比。
# 两个脚本各写一份判断，迟早分叉；分叉的表现是「两面数字不同」，而那时没人分得清是判据不同还是制品不同。
#
# 输出一行：`<format> <namespace> <reason>`（调用方按空格切三列）。

# 只回答「命名空间」，不回答别的；格式名与理由用于日志与判据说明。
artifact_namespace() { # $1 jar
  local entries forge=0 neo=0 fabric=0
  entries=$(unzip -Z1 "$1" 2>/dev/null || true)
  grep -qx 'META-INF/mods.toml' <<< "$entries" && forge=1
  grep -qx 'META-INF/neoforge.mods.toml' <<< "$entries" && neo=1
  grep -qx 'fabric.mod.json' <<< "$entries" && fabric=1
  if [ "$fabric" = 1 ] && { [ "$forge" = 1 ] || [ "$neo" = 1 ]; }; then
    printf 'multi mojmap 跨平台描述符并存，按 Mojang 面走'
    return
  fi
  if [ "$neo" = 1 ]; then printf 'neoforge mojmap neoforge.mods.toml 在'; return; fi
  if [ "$forge" = 1 ]; then printf 'forge mojmap mods.toml 在'; return; fi
  if [ "$fabric" = 1 ]; then printf 'fabric intermediary 只有 fabric.mod.json'; return; fi
  printf 'none intermediary 没有描述符，按 intermediary 目标名处理'
}
