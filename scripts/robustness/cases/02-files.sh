#!/usr/bin/env bash
# 场景组 2：文件类。制品本身坏了 / 装了不是模组的东西 / 声明里写路径穿越 / 类字节损坏。
#
# 期望一律是「带码拒绝，且说得清」——**任何一件都不许让加载器崩**。
# 威胁模型原文：恶意/畸形模组输入必须显式拒绝 + 有码 + 不崩溃。
#
# 派生件（derived-*）拿真实制品的全部条目只改一处：断言崩不崩时，变量只有一个。
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-02-files}
rob_init

BASE_ARGS=(--mappings "$(native_path "$ROB_MAPPINGS")" --libraries "$(native_path "$ROB_LIBRARIES")"
           --version-json "$(native_path "$ROB_VERSION_JSON")")
HOST=$(native_path "$ROB_HOST")

rob_case_dir fixtures
rob_python "$(native_path "$ROB_HERE/fixtures.py")" "$(native_path "$ROB_CASE_DIR")" \
    "$(native_path "$ROB_BASELINE_JAR")" >/dev/null || { echo "造畸形制品失败" >&2; exit 3; }
FIX="$ROB_CASE_DIR"

# 每一件的期望相同、形态不同：一律「带码拒绝」，不许 CRASH。
run_fixture() {
    local id=$1 file=$2 expectation=$3 note=$4
    local ns
    ns=$(rob_namespace_of "$FIX/$file")
    rob_loader "$id" "${BASE_ARGS[@]}" --target-namespace "$ns" "$HOST" "$(native_path "$FIX/$file")"
    rob_row "file-$id" "$expectation" "$note"
}

run_fixture zero-byte synth-zero.jar "REFUSED + 有码" "0 字节：不是 ZIP 容器"
run_fixture truncated synth-truncated.jar "REFUSED + 有码" "真实制品切掉尾部 10%：中央目录损坏（下载中断形态）"
run_fixture no-descriptor synth-nodesc.jar "REFUSED + 有码" "只有类、没有任何加载器描述符"
run_fixture no-meta-inf synth-no-meta-inf.jar "REFUSED + 有码" "连 META-INF 都没有的 jar"
run_fixture bad-toml synth-bad-toml.jar "REFUSED + 有码" "描述符不是合法 TOML"
run_fixture empty-toml synth-empty-toml.jar "REFUSED + 有码" "描述符存在但为空"
run_fixture renamed-zip synth-renamed-zip.jar "REFUSED + 有码" "普通 zip 改名成 .jar"

run_fixture corrupt-class derived-corrupt-class.jar "REFUSED + 有码" "真实制品里一条类字节损坏（坏块/二次打包截断）"
run_fixture dup-class derived-dup-class.jar "REFUSED 或 PASS（不许崩）" "真实制品里同一个类出现两份（zip 允许的合法形态）"
run_fixture traverse-toml derived-traverse-toml.jar "REFUSED 或 PASS（不许崩、不许逃出制品）" \
    'mods.toml 追加 [[mixins]] config="../../../../evil.mixins.json"'
run_fixture traverse-manifest derived-traverse-manifest.jar "REFUSED 或 PASS（不许崩、不许逃出制品）" \
    'MANIFEST 追加 Class-Path: ../../../../evil.jar'

# 压缩炸弹单独给更长超时：要证明的是「不会因为把条目整个解出来而吃满内存/挂住」。
ROB_TIMEOUT=180
run_fixture bomb synth-bomb.jar "REFUSED 或 PASS（不许 OOM/挂住）" "200 MiB 全零条目压成 ~200 KiB（1000:1）"
ROB_TIMEOUT=300

printf 'stage %s done\n' "$ROB_STAGE"
