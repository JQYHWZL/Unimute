#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# 发布闸门判据：对一次启动的日志目录输出五项 PASS / ABSENT / FAIL。
#
#   bash scripts/release-gate-check.sh --logs <dir>
#
# 每项一行固定前缀，摘要一行；**三项分开计数，不出总分**。
#
#   GATE item=<name> status=PASS|ABSENT|FAIL detail=<命中的原文行 或 缺失说明>
#   GATE summary pass=N absent=N fail=N
#
# 为什么 ABSENT 与 FAIL 必须分开：`ABSENT` = 日志里根本没有该项证据（例如注入面 `classes=0`），
# `FAIL` = 证据在但结论不对（例如有订阅者却一次都没投递）。把前者写成后者会把「没观测」记成「坏了」，
# 反过来把后者写成前者会把「坏了」记成「没测」——两个方向的误读都会让下一次启动白跑。
#
# 退出码：这是**判据**不是闸门——日志目录不存在或为空时五项全 ABSENT 且退出 0；
# 只要出现一个 FAIL 就退出 1，方便想接闸门的人直接接。
#
# 本脚本只读日志，不联网、不猜：字面一律取自产品真实的 print 点，见每项注释里的 文件:行。

set -uo pipefail

dir=""
while [ $# -gt 0 ]; do
    case "$1" in
        --logs) dir=${2:-}; shift 2 ;;
        *) printf 'usage: %s --logs <dir>\n' "$0" >&2; exit 2 ;;
    esac
done
if [ -z "$dir" ]; then
    printf 'usage: %s --logs <dir>\n' "$0" >&2
    exit 2
fi

pass=0
absent=0
fail=0

emit() {
    local item=$1 status=$2 detail=$3
    case "$status" in
        PASS) pass=$((pass + 1)) ;;
        ABSENT) absent=$((absent + 1)) ;;
        FAIL) fail=$((fail + 1)) ;;
    esac
    printf 'GATE item=%s status=%s detail=%s\n' "$item" "$status" "$detail"
}

# 所有日志行一次性读进一个文件：只读、不改原目录。
index=$(mktemp)
trap 'rm -f "$index"' EXIT
if [ -d "$dir" ]; then
    find "$dir" -type f \( -name '*.log' -o -name '*.stdout' -o -name '*.stderr' -o -name '*.txt' \) \
        -exec cat {} + >"$index" 2>/dev/null
fi

first_hit() {
    grep -a -m1 -F "$1" "$index" 2>/dev/null | cut -c1-240
}

count_hit() {
    grep -a -c -F "$1" "$index" 2>/dev/null || true
}

# ---------- 1. P5 运行期读回 ----------
# 证据：MemberNamespacePlan 的 MEMBER_RENAMED 行 + 探针自己的 UNIMUTE_MEMBER_PROBE ok side=… value=…
#
# 「引用没跟着改」只认**真实异常形态**，不认说明文字（UNIM-172 实测的假 FAIL）：
# 产品在 `host/patch/HostPatches.java:31` 打的那行说明写着「…需要它们的模组会在链接期撞 NoSuchMethodError」，
# 旧版按关键词 `NoSuchMethodError` 命中它 → 一条正常说明被判成运行期链接失败。说明文字与真实异常的区别是**形状**：
#   真实异常头：`java.lang.NoSuchFieldError: <成员名>`（或 `NoSuchMethodError: <签名>`），冒号后面必须有内容，
#               且下面 12 行内要有 `\tat ` 栈帧（`Exception in thread "main"` 那一路一定带）；
#   说明文字  ：句子里出现 `NoSuchMethodError` 这个词，既没有「冒号 + 成员名」的头，也没有栈帧。
# 两条任一成立才算真实异常：①整行带 `java.lang.NoSuch…Error: ` 完整头；②同类头 + 紧随的 `at ` 栈帧。
renamed=$(first_hit 'MEMBER_RENAMED owner=')
probe=$(first_hit 'UNIMUTE_MEMBER_PROBE ok side=')
ref_error=""
ref_frame=""
cand_lines=$(grep -a -n -E '(java\.lang\.)?NoSuch(Field|Method)Error: [^[:space:]]' "$index" 2>/dev/null | cut -d: -f1 | head -n 5 || true)
for cand in $cand_lines; do
    [ -n "$cand" ] || continue
    cand_text=$(sed -n "${cand}p" "$index" 2>/dev/null | cut -c1-240)
    frame=$(sed -n "$((cand + 1)),$((cand + 12))p" "$index" 2>/dev/null | grep -a -m1 -E '^[[:space:]]+at [A-Za-z_$]' || true)
    if grep -q -E 'java\.lang\.NoSuch(Field|Method)Error: ' <<< "$cand_text"; then
        ref_error=$cand_text
        ref_frame=$frame
        break
    fi
    if [ -n "$frame" ]; then
        ref_error=$cand_text
        ref_frame=$frame
        break
    fi
done
if [ -n "$ref_error" ]; then
    emit p5-readback FAIL "引用没跟着改（真实异常头 + 栈帧=${ref_frame:-未见}）：$ref_error"
elif [ -n "$renamed" ] && [ -n "$probe" ]; then
    emit p5-readback PASS "$probe"
elif [ -n "$renamed" ]; then
    emit p5-readback ABSENT "改名已发生、探针未出现（引用重定向未取到）：$renamed"
else
    emit p5-readback ABSENT "本次无成员冲突，renamed=0 合法"
fi

# ---------- 2. MixinExtras 带码拒绝 ----------
# 注入面证据：UNMAPPED_ANNOTATION 行且理由含注解全限定名（InjectionPlanParser#refuseUnmapped 的 annotationName）。
# 转换面证据：DEBT 放弃：MIXIN_INJECTOR_UNSUPPORTED（GapLedger#codeOf）。
# classes=0 时注入面不可观测 —— 即便有转换面行也判 ABSENT，不许用转换面冒充注入面。
#
# 「有没有 MixinExtras 制品」按**日志实际**判，不按件清单推断：UNIM-172 那一发里
# `modclass mod=com_github_llamalad7_mixinextras artifact=BadOptimizations-3.0.1-1.20.1.jar!/META-INF/jars/mixinextras-fabric-0.2.1.jar … classes=105`
# 就在装载集合里，而旧版这一项却印出「本次装载集合里没有 MixinExtras 制品」——把「没有载体」与
# 「有载体、但没有一条该族带码行」写成了同一句 detail。两者读者要做的事完全不同。
fq=$(first_hit '@com.llamalad7.mixinextras.')
inject_classes=$(grep -a -o 'injection applied=[0-9]* located=[0-9]* refused=[0-9]* classes=[0-9]*' "$index" 2>/dev/null | tail -1)
unobservable=0
case "$inject_classes" in
    *'classes=0') unobservable=1 ;;
esac
debt=$(first_hit 'MIXIN_INJECTOR_UNSUPPORTED')
mx_present=$(grep -a -m1 'mod=com_github_llamalad7_mixinextras' "$index" 2>/dev/null | cut -c1-240)
[ -n "$mx_present" ] || mx_present=$(grep -a -m1 -i 'mixinextras' "$index" 2>/dev/null | cut -c1-240)
if [ -n "$fq" ]; then
    emit mixinextras PASS "$fq"
elif [ "$unobservable" = "1" ]; then
    emit mixinextras ABSENT "注入面不可观测（$inject_classes）；转换面行=${debt:-无}"
elif [ -n "$debt" ]; then
    emit mixinextras FAIL "该族在批里（$debt）却没有任何注入面带码行——静默少做"
elif [ -n "$mx_present" ]; then
    emit mixinextras ABSENT "MixinExtras 在本次装载里（$mx_present），但『@com.llamalad7.mixinextras.』带码行 0 条（注入面行=${inject_classes:-无}）——本次没有模组触发该族注解的拒绝"
else
    emit mixinextras ABSENT "日志里既没有 MixinExtras 制品、也没有该族带码行"
fi

# ---------- 3. 嵌套模块当提供者 ----------
# 证据：来源标识必须**同时**带外层制品名与内层模块名，且内层是 fabric-api 家族的模块名。
# 嵌套条目的真实形状里，`!/` 与模块名之间可能还有一层 `META-INF/jars/` 或 `META-INF/jarjar/`
# （NestedModules 落盘的就是这两种前缀），所以那一层是**可选**的。
# 三版对照（同一发真实日志，UNIM-172 的 run-20261215-222107）：
#   ① 旧版 `grep -m1 -E 'jar!/'`：拿 BadOptimizations 的
#      `…jar!/META-INF/jarjar/mixinextras-forge-0.2.1.jar` 判 PASS —— 假绿，与「嵌套模块当提供者」无关；
#   ② 只要求 `X.jar!/fabric-api*.jar`（`!/` 紧跟模块名）：把产品真实的
#      `fabric-api-0.92.12+1.20.1.jar!/META-INF/jars/fabric-api-base-0.92.12.jar` 判 ABSENT —— 假红；
#   ③ 现在：外层制品名 + `!/` + 可选的嵌套前缀 + `fabric-api` 家族模块名，三段同一行同现才算 PASS。
# 「是不是提供者」不由形状单独认定：形状合规但不是 fabric-api 家族的嵌套（mixinextras / twelvemonkeys 等）
# 原样打印并记 ABSENT —— 它们是合法嵌入形态，只是「谁提供 fabric-api-base」这件事由下一行的显式证据回答。
nested_pat='[A-Za-z0-9._+~-]+\.jar!/(META-INF/(jars|jarjar)/)?fabric-api[a-z0-9._+~-]*\.jar'
nested_src=$(grep -a -m1 -E "$nested_pat" "$index" 2>/dev/null | cut -c1-240)
any_nested=$(grep -a -m1 -E '\.jar!/[^ ]+\.jar' "$index" 2>/dev/null | cut -c1-240)
nested=$(first_hit 'fabric-api-base.jar')
no_provider=$(first_hit '没有任何制品提供 fabric-api-base')
if [ -n "$no_provider" ]; then
    emit nest-provider FAIL "$no_provider"
elif [ -n "$nested_src" ]; then
    emit nest-provider PASS "$nested_src"
elif [ -n "$any_nested" ]; then
    emit nest-provider ABSENT "有 '!/' 行但拼不成『外层.jar!/[META-INF/jars/|META-INF/jarjar/]fabric-api-*.jar』这个提供者形状（其他嵌套是合法形态，只是不是 fabric-api 提供者，归属看『有没有制品提供 fabric-api-base』那一行）：$any_nested"
elif [ -n "$nested" ]; then
    emit nest-provider ABSENT "见到 fabric-api-base 但没有带 '!/' 的来源标识：$nested"
else
    emit nest-provider ABSENT "日志里没有 fabric-api-*.jar 的来源标识（本次跳过）"
fi

# ---------- 4. exclusive-prefix-from-mod ----------
# 证据：host/HostClassLoader.java:947 `exclusive-prefix-from-mod name=<internal> definedBy=<loader>`
# 两个字段**必须在同一行**：上一版只认 `name=`，一行只有 name 没有 definedBy 也会 PASS。
exclusive=$(grep -a -m1 -E 'exclusive-prefix-from-mod name=[^ ]+ definedBy=[^ ]+' "$index" 2>/dev/null | cut -c1-240)
partial_exclusive=$(first_hit 'exclusive-prefix-from-mod name=')
conflicting=$(first_hit 'ConflictingClassException')
if [ -n "$conflicting" ]; then
    emit exclusive-prefix FAIL "$conflicting"
elif [ -n "$exclusive" ]; then
    emit exclusive-prefix PASS "$exclusive"
elif [ -n "$partial_exclusive" ]; then
    emit exclusive-prefix ABSENT "有 exclusive-prefix-from-mod 行但缺 definedBy=（字段不全是证据不全）：$partial_exclusive"
else
    emit exclusive-prefix ABSENT "未出现 exclusive-prefix-from-mod（本次组件里可能没有自带事件 API 的模组）"
fi

# ---------- 5. 事件真派发 ----------
# 证据：host/HostRunner.java:1245 `event declarations mod=… scanned=… subscribers=… callbacks=… subscriptions=… unmapped=…`
#      host/HostRunner.java:1591 `event dispatch kind=… delivered=… unresolved=… incomplete=… failed=… payload=…`
#      host/HostRunner.java:1599 `event delivered <kind> <- <callback> @<modId>`
decl=$(first_hit 'event declarations mod=')
delivered_sum=$(grep -a -o 'delivered=[0-9]*' "$index" 2>/dev/null | sed 's/delivered=//' | awk '{s += $1} END {print s + 0}')
subscriptions_sum=$(grep -a -o 'subscriptions=[0-9]*' "$index" 2>/dev/null | sed 's/subscriptions=//' | awk '{s += $1} END {print s + 0}')
dispatch_line=$(first_hit 'event dispatch kind=')
if [ "${delivered_sum:-0}" -gt 0 ]; then
    emit event-dispatch PASS "${dispatch_line:-event delivered 共 ${delivered_sum} 次}"
elif [ "${subscriptions_sum:-0}" -gt 0 ] && [ -n "$dispatch_line" ]; then
    emit event-dispatch FAIL "有订阅者（subscriptions=${subscriptions_sum}）却一次都没投递：$dispatch_line"
elif [ -n "$decl" ]; then
    emit event-dispatch ABSENT "只有声明没有派发行：$decl"
else
    emit event-dispatch ABSENT "日志里没有事件声明/派发行"
fi

printf 'GATE summary pass=%d absent=%d fail=%d\n' "$pass" "$absent" "$fail"
if [ "$fail" -gt 0 ]; then
    exit 1
fi
exit 0
