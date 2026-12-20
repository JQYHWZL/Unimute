#!/usr/bin/env bash
# 把「运行期要读、但住在仓库里」的三张表放进产物根。
#
# 为什么要单独一件：这三张表由 `dev.unimute.paths.ShippedData` 从**类路径**读，
# 而类路径上的那一份只能由打包步骤放进去。此前它们只在仓库里：发行件读不到，
# 于是家族互斥、重叠面作用域、领域双权威在玩家机器上**整路不生效**，
# 日志里只留一行 `*-absent`——与「本次确实没有规则」同一句话。
#
# 判据：三份都要进产物；少一份就返回非零并点名。**空集合不是「没这一步」。**
ship_arbitration_data() { # $1 = 暂存目录（产物根），$2 = 仓库根
    local stage=$1 repo=$2 copied=0 missing=0 rel
    for rel in rules/compat-families.json rules/overlap-scope.json contracts/domain-ledgers.json; do
        if [ -f "$repo/$rel" ]; then
            mkdir -p "$stage/$(dirname "$rel")"
            cp "$repo/$rel" "$stage/$rel"
            copied=$((copied + 1))
        else
            missing=$((missing + 1))
            printf 'SHIP_DATA missing=%s —— 这张表没进产物：发行件里那一路判据会静默不生效\n' "$rel" >&2
        fi
    done
    printf 'SHIP_DATA arbitration copied=%s missing=%s paths=rules/compat-families.json,rules/overlap-scope.json,contracts/domain-ledgers.json\n' \
        "$copied" "$missing"
    [ "$missing" -eq 0 ]
}
