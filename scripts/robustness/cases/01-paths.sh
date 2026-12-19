#!/usr/bin/env bash
# 场景组 1：路径类。玩家把 mods 放在中文/空格/emoji 目录里、路径超长、UNC、目标目录不存在，
# 以及「模组 jar」这个入参本身不成形（是目录、名字带非法字符、文件不存在）。
#
# 判据永远是三样同看：退出码 + stdout 判决行 + 有没有 `Exception in thread "main"`。
# 期望的合理结局只有两种：① 判决行 PASS/REFUSED；② 参数错（exit=2）并有一行人能读懂的话。
# **崩溃（exit=3 / 内部缺陷行）在任何一条路径上都不是可接受结局。**
set -uo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/../lib.sh"
ROB_STAGE=${ROB_STAGE:-01-paths}
rob_init

BASE_ARGS=(--mappings "$(native_path "$ROB_MAPPINGS")" --libraries "$(native_path "$ROB_LIBRARIES")"
           --version-json "$(native_path "$ROB_VERSION_JSON")")
HOST=$(native_path "$ROB_HOST")

# --- 1.1 中文 + 空格目录：GBK 能表示的字符，控制台 argv 能原样送到，必须照常判。
rob_case_dir cjk-space
jar="$ROB_CASE_DIR/中文 目录 空格/模组 一号.jar"
rob_copy_baseline "$jar"
rob_loader cjk-space "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$jar")"
rob_row path-cjk-space "PASS 且 gaps 与基线同（4）" "文件名含中文与空格，不应影响判定"

# --- 1.2 emoji 目录 + emoji 文件名，走控制台 argv（玩家双击启动器时的真实链路）。
#      本机 JVM 按 ANSI 码页（GBK）解码 argv，emoji 到不了产品（已实测 -Dsun.jnu.encoding=UTF-8 也改不动），
#      所以这一条测的是「字符到不了、路径里出现 ? 时产品怎么处置」——而那正是 1.3 的形态。
rob_case_dir emoji-argv
jar="$ROB_CASE_DIR/🧪 模组箱/✨魔法✨.jar"
rob_copy_baseline "$jar"
rob_loader emoji-argv "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$jar")"
rob_row path-emoji-argv "USAGE（不许崩）" "Windows 控制台按 ANSI 码页解码 argv，emoji 变成 ? 才到达产品"

# --- 1.3 路径里含 Windows 非法字符 `?`：与编码无关的同一形态，是这条缺陷的最小复现。
rob_case_dir illegal-char
rob_loader illegal-char "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" \
    "$(native_path "$ROB_CASE_DIR")/bad?name.jar"
rob_row path-illegal-char "USAGE（明文说路径非法或取不到）" "入参含 Windows 禁止字符 ?；Path.of 会抛 InvalidPathException"

# --- 1.4 超长路径（>260 字节）：Windows 没开长路径时会 ENOENT，开着则正常。两种都合格，只有崩不合格。
rob_case_dir long-path
deep="$ROB_CASE_DIR"
for i in 00 01 02 03 04 05 06 07 08 09 10 11; do deep="$deep/dir_${i}_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"; done
jar="$deep/deep.jar"
rob_copy_baseline "$jar"
rob_loader long-path "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$jar")"
rob_row path-long "PASS 或 USAGE（不许崩）" "路径长度 $(printf '%s' "$jar" | wc -c) 字节"

# --- 1.5 UNC：玩家会从网络盘（\\nas\mods）或映射盘加载。取不到就说得清，不许崩。
rob_case_dir unc
rob_loader unc-missing-host "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" '\\nas\share\mods\missing.jar'
rob_row path-unc "USAGE（明文说取不到）" 'UNC \\nas\share\mods\missing.jar（共享不存在）'

# --- 1.6 制品路径不存在：最常见的玩家意外（删了 mod 没重启、名字拼错）。
rob_case_dir missing-jar
rob_loader missing-jar "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_CASE_DIR")/nope.jar"
rob_row path-missing-jar "USAGE（明文说制品不存在）" "命令行给的 jar 不存在"

# --- 1.7 目标目录不存在：报告写到不存在的目录。玩家把游戏目录挪走/删掉后就会撞上。
rob_case_dir target-dir-missing
jar="$ROB_CASE_DIR/real.jar"
rob_copy_baseline "$jar"
rob_loader dumpdir-missing "${BASE_ARGS[@]}" --target-namespace mojmap \
    --dump-unmapped "$(native_path "$ROB_CASE_DIR/no-such-dir/out.tsv")" "$HOST" "$(native_path "$jar")"
rob_row path-target-dir-missing "USAGE 或 REFUSED（不许崩）" "--dump-unmapped 指向不存在的目录"

# --- 1.8 mods/ 里那个「jar」其实是个目录（解压出来忘删、做软链失败）。
#      启动器侧（LaunchRequest.modsIn）按 isRegularFile 过滤，正常路径不会递进来；
#      这条直接把它递给加载器，验的是「万一递进来了，产品也不许崩」。
rob_case_dir mods-entry-is-dir
mkdir -p "$ROB_CASE_DIR/fake.jar/inner"
rob_loader dir-as-jar "${BASE_ARGS[@]}" --target-namespace mojmap "$HOST" "$(native_path "$ROB_CASE_DIR/fake.jar")"
rob_row path-mod-entry-is-dir "USAGE（明文说不是普通文件）" "名字以 .jar 结尾的目录"

printf 'stage %s done\n' "$ROB_STAGE"
