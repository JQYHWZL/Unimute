#!/usr/bin/env bash
# 基线：一件真实且已知能走的制品。所有「不该受影响」的对照都拿它比。
# 它的判决恒为 PASS + gaps=4（Jade 在判定面上的既有缺口），**不是零缺口**——
# 所以别处的 PASS 也要按 gaps 读数比，不许把「通过了」写成「干净」。
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-00-baseline}
rob_init

rob_case_dir jade
rob_loader jade --mappings "$(native_path "$ROB_MAPPINGS")" --libraries "$(native_path "$ROB_LIBRARIES")" \
    --version-json "$(native_path "$ROB_VERSION_JSON")" --target-namespace mojmap \
    "$(native_path "$ROB_HOST")" "$(native_path "$ROB_BASELINE_JAR")"
rob_row baseline-jade "PASS + gaps=4" "真实 Forge 制品，本机可复现的对照"

printf 'stage %s done\n' "$ROB_STAGE"
