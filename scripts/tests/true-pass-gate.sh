#!/usr/bin/env bash
# check-true-pass.py 自检 + 端到端反例（确认真实 CLI 退出码与原因码，不只测函数返回值）。
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
CHECK="$ROOT/docs/acceptance/check-true-pass.py"

python3 "$CHECK" --self-test >/dev/null
echo "PASS true-pass-selftest-18-cases"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

GOOD='PASS a.jar mods=a
artifact mod=a gaps=0 refused=0 surface=evaluated file=a.jar
mod a gaps=0
executed a@main com.example.A#onInitialize()V
verdict FULLY_EFFECTIVE gaps=0'

check_rc_and_reason() {
    local label="$1" expected_rc="$2" needle="$3" text="$4"
    printf '%s\n' "$text" > "$WORK/log.txt"
    set +e
    out=$(python3 "$CHECK" --log "$WORK/log.txt" --exit 0 --artifact a.jar 2>&1)
    rc=$?
    set -e
    if [ "$rc" -ne "$expected_rc" ]; then
        echo "FAIL $label expected rc=$expected_rc got=$rc out=$out" >&2
        exit 1
    fi
    if [ -n "$needle" ] && [[ "$out" != *"$needle"* ]]; then
        echo "FAIL $label missing reason=$needle out=$out" >&2
        exit 1
    fi
    echo "PASS $label"
}

check_rc_and_reason "positive-clean-log" 0 "TRUE_PASS artifact=a.jar" "$GOOD"
check_rc_and_reason "negative-artifact-refused-4" 1 "ARTIFACT_REFUSED_POSITIVE" "${GOOD/refused=0/refused=4}"
check_rc_and_reason "negative-surface-skipped" 1 "SURFACE_SKIPPED" "${GOOD/surface=evaluated/surface=skipped}"
check_rc_and_reason "negative-mod-row-missing" 1 "MOD_ROW_MISSING" "${GOOD/$'\n'mod a gaps=0/}"
check_rc_and_reason "negative-debt-line" 1 "DEBT_PRESENT" "$GOOD"$'\nDEBT 放弃：MIXIN 模组=a detail=x'
check_rc_and_reason "negative-file-substring" 1 "NO_GAPS_LINE" "${GOOD/file=a.jar/file=xa.jar}"
