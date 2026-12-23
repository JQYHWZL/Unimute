#!/usr/bin/env bash
# 场景组 6：启动器侧（BootMain）的环境异常。
#
# 不拉 MC，只走「读 meta → 拼计划 → 拒绝或产计划」这条路，所以它验的是**拒绝得清不清楚**。
#
# 本机 meta 里只有 Forge 系 profile（`1.20.1-47.4.28`），而我们会先按唯一主导原则把第三方
# 加载器 profile 拒掉（`BOOT_LOADER_PROFILE_REFUSED`），于是后面那些闸门根本走不到。
# 为了让每道闸都能被真正踩到，这里在临时目录里**造一份最小 meta**：把真实 profile 的 json 改成
# 原版入口，逐个补上 natives/assets/version jar。造的是夹具，不动用户的 meta，也不改产品。
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-06-boot}
rob_init

# meta 根（含 versions/ 与 natives/）：**由环境变量给**，本机路径不是默认值。
# 此前这一行是 `native_path 'D:/Minecraft/meta'`，下面造夹具时另有三处直接写死同一个根——
# 于是这个场景在任何没有那台机器 meta 的环境里都以「文件找不到」收场，而它要验的是「拒绝得清不清楚」。
ROB_META=$(unimute_input ROB_META "" \
    "指到 1.20.1 的 meta 根（含 versions/1.20.1-47.4.28/ 与 natives/1.20.1-47.4.28/）" dir) || exit 3
META=$(native_path "$ROB_META")
VERSION_ID=1.20.1
# 造最小 meta 时借用的三件都在同一个根下：路径按 ROB_META 算，不另写绝对路径。
BORROW_VERSION=1.20.1-47.4.28
JAVAEXE=$(native_path "$(command -v "$ROB_JAVA")")

# 最小 meta：版本 json（原版入口）+ version jar + 一个本地库 + 空 assets/java_versions。
make_fake_meta() {
    local root=$1 native_root
    native_root=$(native_path "$root")
    mkdir -p "$root/versions/$VERSION_ID" "$root/natives/$VERSION_ID" "$root/assets/indexes" "$root/java_versions"
    rob_python - "$native_root" "$VERSION_ID" \
        "$(native_path "$ROB_META/versions/$BORROW_VERSION/$BORROW_VERSION.json")" <<'PY' || return 3
import json, os, pathlib, sys
root, vid, src = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
manifest = json.loads(src.read_text(encoding="utf-8"))
manifest["id"] = vid
manifest["mainClass"] = "net.minecraft.client.main.Main"
manifest.pop("inheritsFrom", None)
out = pathlib.Path(root) / "versions" / vid / (vid + ".json")
out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
PY
    cp "$ROB_META/versions/$BORROW_VERSION/$BORROW_VERSION.jar" "$root/versions/$VERSION_ID/$VERSION_ID.jar"
    cp "$(find "$ROB_META/natives/$BORROW_VERSION" -type f | head -n1)" "$root/natives/$VERSION_ID/" 2>/dev/null \
        || echo "夹具注意：真实 natives 目录里没有文件可借" >&2
}

# --- 6.1 玩家把第三方加载器 profile 当启动目标：按唯一主导原则必须拒，并说清为什么。
rob_case_dir forge-profile
mkdir -p "$ROB_CASE_DIR/game"
rob_boot forge-profile plan --meta "$META" --version 1.20.1-47.4.28 --game-dir "$(native_path "$ROB_CASE_DIR/game")"
rob_row boot-third-party-profile "REFUSED + BOOT_LOADER_PROFILE_REFUSED" "真实 meta：选中的版本 mainClass 是 Forge 的 bootstrap"

# --- 6.2 meta 根不存在（玩家把启动器指向别的盘）。
rob_case_dir meta-missing
rob_boot meta-missing plan --meta "$(native_path "$ROB_CASE_DIR/no-meta")" --version "$VERSION_ID" \
    --game-dir "$(native_path "$ROB_CASE_DIR")"
rob_row boot-meta-missing "REFUSED + VERSION_JSON_MISSING" "--meta 指向不存在的目录"

# --- 6.3 最小 meta 但没有任何 java 运行时（meta/java_versions 空、也不给 --java）。
rob_case_dir no-java-runtime
make_fake_meta "$ROB_CASE_DIR/meta" || exit 3
rob_boot no-java-runtime plan --meta "$(native_path "$ROB_CASE_DIR/meta")" --version "$VERSION_ID" \
    --game-dir "$(native_path "$ROB_CASE_DIR")"
rob_row boot-no-java-runtime "REFUSED + JAVA_RUNTIME_MISSING" "meta/java_versions 为空，且未给 --java"

# --- 6.4 游戏目录不存在（玩家删了目录 / 盘没挂上）。
rob_case_dir game-dir-missing
make_fake_meta "$ROB_CASE_DIR/meta" || exit 3
rob_boot game-dir-missing plan --meta "$(native_path "$ROB_CASE_DIR/meta")" --version "$VERSION_ID" \
    --java "$JAVAEXE" --game-dir "$(native_path "$ROB_CASE_DIR/not-here")"
rob_row boot-game-dir-missing "REFUSED + GAME_DIRECTORY_MISSING" "--game-dir 指向不存在的目录"

# --- 6.5 库不全（玩家只拷了版本 json 没拷 libraries）：必须报缺多少件，不是崩。
rob_case_dir libraries-missing
make_fake_meta "$ROB_CASE_DIR/meta" || exit 3
mkdir -p "$ROB_CASE_DIR/game"
rob_boot libraries-missing plan --meta "$(native_path "$ROB_CASE_DIR/meta")" --version "$VERSION_ID" \
    --java "$JAVAEXE" --game-dir "$(native_path "$ROB_CASE_DIR/game")"
rob_row boot-libraries-missing "REFUSED + LIBRARY_JAR_MISSING（带件数）" "meta/libraries 一个 jar 都没有"

# --- 6.6 不成形的选项值：必须记用法错误，不许抛异常（这一档 BootMain 处理得对，
#      与 LoaderMain 的 path-illegal-char 是同一种输入、两种结局——对比着看）。
rob_case_dir illegal-option-value
make_fake_meta "$ROB_CASE_DIR/meta" || exit 3
rob_boot illegal-option-value plan --meta "$(native_path "$ROB_CASE_DIR/meta")" --version "$VERSION_ID" \
    --java "$JAVAEXE" --game-dir 'C:/tmp/a|b'
rob_row boot-illegal-option-value "USAGE + 明文（不许 Exception in thread main）" "--game-dir 含 Windows 禁止字符 |"

# --- 6.7 JAVA_HOME 指向不存在的目录：引导从 meta 挑 java，不该被它带偏。
rob_case_dir java-home-missing
make_fake_meta "$ROB_CASE_DIR/meta" || exit 3
mkdir -p "$ROB_CASE_DIR/game"
JAVA_HOME=/nonexistent/java-dir rob_boot java-home-missing plan \
    --meta "$(native_path "$ROB_CASE_DIR/meta")" --version "$VERSION_ID" --java "$JAVAEXE" \
    --game-dir "$(native_path "$ROB_CASE_DIR/game")"
rob_row boot-java-home-missing "与 boot-libraries-missing 同结论" "JAVA_HOME=/nonexistent/java-dir"

printf 'stage %s done\n' "$ROB_STAGE"
