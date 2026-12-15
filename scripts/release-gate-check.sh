#!/usr/bin/env bash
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
renamed=$(first_hit 'MEMBER_RENAMED owner=')
probe=$(first_hit 'UNIMUTE_MEMBER_PROBE ok side=')
ref_error=$(first_hit 'NoSuchFieldError')
if [ -z "$ref_error" ]; then
    ref_error=$(first_hit 'NoSuchMethodError')
fi
if [ -n "$ref_error" ]; then
    emit p5-readback FAIL "引用没跟着改：$ref_error"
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
fq=$(first_hit '@com.llamalad7.mixinextras.')
inject_classes=$(grep -a -o 'injection applied=[0-9]* located=[0-9]* refused=[0-9]* classes=[0-9]*' "$index" 2>/dev/null | tail -1)
unobservable=0
case "$inject_classes" in
    *'classes=0') unobservable=1 ;;
esac
debt=$(first_hit 'MIXIN_INJECTOR_UNSUPPORTED')
if [ -n "$fq" ]; then
    emit mixinextras PASS "$fq"
elif [ "$unobservable" = "1" ]; then
    emit mixinextras ABSENT "注入面不可观测（$inject_classes）；转换面行=${debt:-无}"
elif [ -n "$debt" ]; then
    emit mixinextras FAIL "该族在批里（$debt）却没有任何注入面带码行——静默少做"
else
    emit mixinextras ABSENT "本次装载集合里没有 MixinExtras 制品"
fi

# ---------- 3. 嵌套模块当提供者 ----------
# 证据：来源标识必须**同时**带外层制品名与内层模块名（`<外层>.jar!/<模块>.jar`，NestedModules 的嵌套条目命名）。
# 上一版这里是 `grep -m1 -E 'jar!/'`：任意一行含 `!/` 就 PASS —— 与「嵌套模块当提供者」毫无关系，
# 而 mixinextras / twelvemonkeys / Registrate 都带 `!/` 行，于是这一项**无论实际怎样都是绿的**（XKX-109）。
# 现在要求两段都在同一行、且内层是 fabric-api 家族的模块名；一行 `!/` 但拼不成这个形状 → ABSENT 并把那行贴出来。
nested_pat='[A-Za-z0-9._+~-]+\.jar!/fabric-api[a-z0-9._+~-]*\.jar'
nested_src=$(grep -a -m1 -E "$nested_pat" "$index" 2>/dev/null | cut -c1-240)
any_nested=$(grep -a -m1 -E '\.jar!/[^ ]+\.jar' "$index" 2>/dev/null | cut -c1-240)
nested=$(first_hit 'fabric-api-base.jar')
no_provider=$(first_hit '没有任何制品提供 fabric-api-base')
if [ -n "$no_provider" ]; then
    emit nest-provider FAIL "$no_provider"
elif [ -n "$nested_src" ]; then
    emit nest-provider PASS "$nested_src"
elif [ -n "$any_nested" ]; then
    emit nest-provider ABSENT "有 '!/' 行但没有『外层.jar!/fabric-api-*.jar』这个形状（不许拿任意 '!/' 行当通过）：$any_nested"
elif [ -n "$nested" ]; then
    emit nest-provider ABSENT "见到 fabric-api-base 但没有带 '!/' 的来源标识：$nested"
else
    emit nest-provider ABSENT "装载集合里没有 fabric-api-*.jar（本次跳过）"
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
