#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# `scripts/verify-notes-sha.sh`（说明里的 sha 必须能在 SHA256SUMS 里 grep 到）与
# `scripts/dist-release.sh` 的「SHA256SUMS 在同一次打包里写出」两条判据的夹具。
#
# 为什么两个方向都要有：
#   只断言「对的输入是绿的」证明不了这条判据会红；只断言「问错的那一行确实能被 sha256sum -c 认」
#   又给了反方向的错觉。所以这里把两个方向都钉死：
#     ① 说明里改一个字符 → 必红（并且要把改坏的那个串打印出来）；
#     ② SHA256SUMS 少一行、说明不改 → 也必红。② 是这条判据存在的理由：缺一行的校验和文件
#        在 `sha256sum -c` 下**照样全 OK**（剩下一行格式合法、文件也对），于是「只校验校验和自己」
#        的写法在 ② 上会过——D 用例把这件事直接量出来，而不是写在注释里。
#
# 用法：bash scripts/tests/release-notes-sums.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
VERIFY="$REPO/scripts/verify-notes-sha.sh"
CHECKSUMS="$REPO/scripts/checksums.sh"
DIST="$REPO/scripts/dist-release.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

FAILED=0
CASES=0
PASSED=0

pass() { echo "PASS  $1"; CASES=$((CASES + 1)); PASSED=$((PASSED + 1)); }
fail() { echo "FAIL  $1"; CASES=$((CASES + 1)); FAILED=$((FAILED + 1)); }

# —— 合成一份发布目录：三个发布件 + 由 checksums.sh 生成的 SHA256SUMS ——
rel="$WORK/rel"
mkdir -p "$rel"
printf 'fake loader jar\n' >"$rel/unimute-loader.jar"
printf 'fake libs zip\n' >"$rel/unimute-libs-0.0.0-fixture.zip"
printf '{ "version": "0.0.0-fixture" }\n' >"$rel/build-manifest.json"

out=$(bash "$CHECKSUMS" --dir "$rel" 2>&1)
rc=$?
if [ "$rc" -eq 0 ] && grep -q 'CHECKSUMS wrote=' <<< "$out"; then
    pass "A checksums 生成 SHA256SUMS"
else
    fail "A checksums 生成失败 rc=$rc 原文=$out"
fi

n=$(grep -cE '^[0-9a-f]{64}  ' "$rel/SHA256SUMS" || true)
if [ "$n" -eq 3 ]; then
    pass "A SHA256SUMS 三行（loader jar + libs zip + manifest）"
else
    fail "A SHA256SUMS 行数=$n，应为 3"
fi

jar_sha=$(grep -E '  unimute-loader\.jar$' "$rel/SHA256SUMS" | cut -d' ' -f1)
libs_sha=$(grep -E '  unimute-libs-.*\.zip$' "$rel/SHA256SUMS" | cut -d' ' -f1)
if [ -n "${jar_sha:-}" ] && [ -n "${libs_sha:-}" ]; then
    pass "A 取得到 jar 与 libs 的 sha256"
else
    fail "A 取不出 jar/libs 的 sha256（jar=${jar_sha:-<空>} libs=${libs_sha:-<空>}）"
fi

# —— 说明文件（与发布件同目录，和 dist-release 之后的布局一样）——
notes="$rel/RELEASE-NOTES-0.0.0-fixture.md"
{
    echo "# Unimute 0.0.0-fixture 发布说明"
    echo ""
    echo "- \`unimute-loader.jar\` sha256 \`$jar_sha\`"
    echo "- \`unimute-libs\` sha256 \`$libs_sha\`"
} >"$notes"

# —— B 两侧一致 → 绿（--sums 不给，走「同目录 SHA256SUMS」这个默认）——
out=$(bash "$VERIFY" --root "$rel" --notes "$notes" --sums "$rel/SHA256SUMS" 2>&1)
rc=$?
ok_line=$(grep -m1 'NOTES_SHA ok notes=2 ' <<< "$out")
if [ "$rc" -eq 0 ] && [ -n "$ok_line" ]; then
    pass "B 发布文档里的两个 sha 都命中：$ok_line（同目录 default 由 N1 覆盖）"
else
    fail "B 期望 rc=0 且 notes=2，实际 rc=$rc 原文=$out"
fi

# —— C ①：说明里改一个字符 → 必红，且打印那个串 ——
first=${jar_sha:0:1}
rest=${jar_sha:1}
if [ "$first" = "a" ]; then mutated="b$rest"; else mutated="a$rest"; fi
bad="$WORK/notes-one-char.md"
sed "s/$jar_sha/$mutated/" "$notes" >"$bad"
if grep -q "$mutated" "$bad"; then
    pass "C 夹具自己先核：改坏的串确实写进了说明"
else
    fail "C 夹具没改成（$jar_sha → $mutated），这条断言等于没测"
fi
out=$(bash "$VERIFY" --root "$rel" --notes "$bad" --sums "$rel/SHA256SUMS" 2>&1)
rc=$?
miss_line=$(grep -m1 "NOTES_SHA_MISSING hash=$mutated " <<< "$out")
fail_line=$(grep -m1 'NOTES_SHA_FAILED kind=sha-not-in-sums' <<< "$out")
if [ "$rc" -eq 3 ] && [ -n "$miss_line" ]; then
    pass "C 说明改一个字符 → 红：$miss_line | $fail_line"
else
    fail "C 期望 rc=3 且打印 NOTES_SHA_MISSING hash=$mutated，实际 rc=$rc 原文=$out"
fi
if grep -q "NOTES_SHA hash=$libs_sha status=ok" <<< "$out"; then
    pass "C 只有改坏的那个串红，另一个串仍然 ok"
else
    fail "C 另一个串（libs）不该跟着红，实际原文=$out"
fi

# —— D ②：SHA256SUMS 删掉 jar 那一行、说明不改 → 必红 ——
# 同时量出「缺行对 sha256sum -c 不可见」：不量这一条，② 就只是注释里的一句话。
cpy="$WORK/copy"
cp -r "$rel" "$cpy"
grep -v '  unimute-loader\.jar$' "$rel/SHA256SUMS" >"$cpy/SHA256SUMS"
trimmed=$(grep -cE '^[0-9a-f]{64}  ' "$cpy/SHA256SUMS" || true)
if [ "$trimmed" -eq 2 ]; then
    pass "D 夹具自己先核：SHA256SUMS 只剩 2 行"
else
    fail "D 夹具没删掉那一行（剩 $trimmed 行）"
fi
out=$(bash "$CHECKSUMS" --dir "$cpy" --verify 2>&1)
rc=$?
if [ "$rc" -eq 0 ]; then
    pass "D 缺一行时 sha256sum -c 仍全 OK —— 所以必须由说明侧判据来挡"
else
    fail "D 期望缺行对 sha256sum -c 不可见（rc=0），实际 rc=$rc 原文=$out"
fi
out=$(bash "$VERIFY" --root "$rel" --notes "$notes" --sums "$cpy/SHA256SUMS" 2>&1)
rc=$?
miss_line=$(grep -m1 "NOTES_SHA_MISSING hash=$jar_sha " <<< "$out")
fail_line=$(grep -m1 'NOTES_SHA_FAILED kind=sha-not-in-sums' <<< "$out")
if [ "$rc" -eq 3 ] && [ -n "$miss_line" ]; then
    pass "D 删掉 jar 那一行、说明不改 → 红：$miss_line | $fail_line"
else
    fail "D 期望 rc=3 且打印 NOTES_SHA_MISSING hash=$jar_sha，实际 rc=$rc 原文=$out"
fi
if grep -q "NOTES_SHA hash=$libs_sha status=ok" <<< "$out"; then
    pass "D 只有被删掉的那一行红，剩下的串仍然 ok"
else
    fail "D 另一个串（libs）不该跟着红，实际原文=$out"
fi

# —— E 说明里一个 64 位串都没有 → 红（「没有可校验的东西」不许与「全都校验过」同形）——
nohash="$WORK/notes-no-hash.md"
printf '# 说明\n\n这一版没有写任何 sha。\n' >"$nohash"
out=$(bash "$VERIFY" --root "$rel" --notes "$nohash" --sums "$rel/SHA256SUMS" 2>&1)
rc=$?
if [ "$rc" -eq 3 ] && grep -q 'kind=no-hash-in-notes' <<< "$out"; then
    pass "E 说明里没有 64 位串 → 红"
else
    fail "E 期望 rc=3 且 kind=no-hash-in-notes，实际 rc=$rc 原文=$out"
fi

# —— F SHA256SUMS 不存在 → 红（不许把「没取到」当「没问题」）——
out=$(bash "$VERIFY" --root "$rel" --notes "$notes" --sums "$WORK/nonexistent/SHA256SUMS" 2>&1)
rc=$?
if [ "$rc" -eq 3 ] && grep -q 'kind=sums-missing' <<< "$out"; then
    pass "F SHA256SUMS 不存在 → 红"
else
    fail "F 期望 rc=3 且 kind=sums-missing，实际 rc=$rc 原文=$out"
fi

# —— N1 扫描范围只看「本发生成的那份说明」：入册文档与存档目录里放 64 位假串**不许**触发红 ——
# 理由是同源：发布文档里能出现的 sha 只有「本发产物」的；入册文档写的是某一次历史 build 的 sha256，
# 与本发 SHA256SUMS 天然不同源，每次换 head 必红。历史读数用 run id + head + artifact id 指认。
n1="$WORK/scope-notes"
mkdir -p "$n1/docs" "$n1/archive" "$n1/build/release"
fake=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
{
    echo "# 入册的发布说明"
    echo ""
    echo "- 历史产物 loader sha256 $fake（某次历史 build 的产物，与本发不同源）"
} >"$n1/docs/RELEASE-NOTES-0.0.0-fixture.md"
{
    echo "# 发布说明骨架"
    echo ""
    echo "- 历史读数 sha256 $fake"
} >"$n1/docs/release-notes-v1.md"
echo "- 当轮读数摘要 sha256 $fake（证据，不是发布件）" >"$n1/archive/reading.md"
{
    echo "# 本发生成的发布说明"
    echo ""
    echo "- loader sha256 $jar_sha"
} >"$n1/build/release/RELEASE-NOTES-0.0.0-fixture.md"
cp "$rel/SHA256SUMS" "$n1/build/release/SHA256SUMS"
out=$(bash "$VERIFY" --root "$n1" 2>&1)
rc=$?
if [ "$rc" -eq 0 ]; then
    pass "N1 入册文档与 handoffs 里的 64 位串不进扫描范围（rc=0）"
else
    fail "N1 期望 rc=0（入册文档与 handoffs 都不该被扫），实际 rc=$rc 原文=$out"
fi
if grep -q 'NOTES_SHA scope=build/release/RELEASE-NOTES-\*.md files=1' <<< "$out"; then
    pass "N1 输出里打出了 scope= 且只扫到 1 份（本发生成的那份）"
else
    fail "N1 scope 行不对（应为 build/release/RELEASE-NOTES-*.md files=1），实际原文=$out"
fi
if grep -q "$fake" <<< "$out"; then
    fail "N1 入册文档/handoffs 里那个假串被算进判据了：$out"
else
    pass "N1 那个假串没有出现在输出里"
fi

# —— N2 本发生成的那份说明里放一个假串 → 必须红 ——
n2="$WORK/scope-generated"
mkdir -p "$n2/build/release"
{
    echo "# 本发生成的发布说明"
    echo ""
    echo "- loader sha256 $jar_sha"
    echo "- 假串 $fake"
} >"$n2/build/release/RELEASE-NOTES-0.0.0-fixture.md"
cp "$rel/SHA256SUMS" "$n2/build/release/SHA256SUMS"
out=$(bash "$VERIFY" --root "$n2" 2>&1)
rc=$?
if [ "$rc" -eq 3 ] && grep -q "NOTES_SHA_MISSING hash=$fake" <<< "$out"; then
    pass "N2 本发生成的那份说明里的假串 → 红"
else
    fail "N2 期望 rc=3 且打印那个假串，实际 rc=$rc 原文=$out"
fi

# —— N3 同一份文件被 glob 与 --notes 各点一次 → 只能算 1 份 ——
# 这是 12-15 那发真实产物的形态：范围 glob 给绝对路径、release-notes.sh 的 --notes 给相对路径，
# 旧版按字符串去重，于是 `files=2`、`notes=4`（同一个文件与同样两个 sha 各数两遍）。
n3="$WORK/scope-dedupe"
mkdir -p "$n3/build/release"
{
    echo "# 本发生成的发布说明"
    echo ""
    echo "- loader sha256 $jar_sha"
} >"$n3/build/release/RELEASE-NOTES-0.0.0-fixture.md"
cp "$rel/SHA256SUMS" "$n3/build/release/SHA256SUMS"
out=$( cd "$n3" && bash "$VERIFY" --root "$n3" --notes build/release/RELEASE-NOTES-0.0.0-fixture.md 2>&1 )
rc=$?
if [ "$rc" -eq 0 ] && grep -q 'files=1' <<< "$out"; then
    pass "N3 glob 与 --notes 指向同一份 → 只算 1 份"
else
    fail "N3 期望 rc=0 且 files=1，实际 rc=$rc 原文=$out"
fi
if grep -q 'NOTES_SHA ok notes=1 ' <<< "$out"; then
    pass "N3 串也只数一遍（notes=1）"
else
    fail "N3 串被数了多遍：$out"
fi

# —— G SHA256SUMS 由 dist-release.sh 在同一次打包里写出（与 jar 同目录、三行、且与字节一致）——
# 走 `--artifact-from` 分支：不需要真编译，但会真跑 dist-release 的入口时间归一、构建戳、清单与校验和自检。
# dist-release 拒绝在脏树上打包（那是对的），所以脏树上这条只能跳过——跳过要打出来，不许装成通过。
case_g() {
    if [ -n "$(git -C "$REPO" status --porcelain 2>/dev/null)" ]; then
        echo "NOTE  G 工作树脏，跳过 dist-release 的 SHA256SUMS 生成取证（dist-release 自身拒绝在脏树上打包）"
        return 0
    fi
    epoch=$(git -C "$REPO" log -1 --format=%ct 2>/dev/null)
    jar_date=$(date -u -d "@$epoch" +%Y-%m-%dT%H:%M:%SZ 2>/dev/null) || jar_date=$(date -u -r "$epoch" +%Y-%m-%dT%H:%M:%SZ 2>/dev/null)
    if [ -z "${jar_date:-}" ]; then
        fail "G 取不到 jar_date（epoch=${epoch:-<空>}）"
        return 0
    fi
    g="$WORK/g"
    mkdir -p "$g/stage" "$g/in"
    printf 'time=%s\n' "$jar_date" >"$g/stage/unimute-build.properties"
    # `jar` 是原生进程：`--file /tmp/…` 会被读成相对路径、直接报「没有这个文件或目录」，
    # 于是这一格报「造不出假 loader jar」——那不是 jar 坏了，是这个入参没换形态。
    in_native=$g/in
    if command -v cygpath >/dev/null 2>&1; then in_native=$(cygpath -w "$g/in"); fi
    if ! ( cd "$g/stage" && jar --create --date="$jar_date" --file "$in_native/unimute-loader.jar" unimute-build.properties ) >/dev/null 2>&1; then
        fail "G 造不出假 loader jar（jar --create 失败）"
        return 0
    fi
    if ! ( cd "$g/stage" && jar --create --date="$jar_date" --file "$in_native/unimute-libs-0.0.0-fixture.zip" unimute-build.properties ) >/dev/null 2>&1; then
        fail "G 造不出假 libs zip"
        return 0
    fi
    out=$(SOURCE_DATE_EPOCH="$epoch" bash "$DIST" --artifact-from "$g/in" --out "$g/out" \
        --version 0.0.0-fixture --epoch "$epoch" --rebuilt-identical pending 2>&1)
    rc=$?
    if [ "$rc" -ne 0 ]; then
        fail "G dist-release 跑挂 rc=$rc 原文=$(printf '%s' "$out" | tail -n 3)"
        return 0
    fi
    sums_line=$(grep -m1 'DIST_SHA256SUMS ' <<< "$out")
    if [ -n "$sums_line" ] && grep -q 'files=3 ' <<< "$sums_line"; then
        pass "G 打完包就写出校验和：$sums_line"
    else
        fail "G 期望 DIST_SHA256SUMS … files=3，实际=${sums_line:-<无该行>}"
    fi
    if [ -f "$g/out/SHA256SUMS" ] && [ -f "$g/out/unimute-loader.jar" ]; then
        pass "G SHA256SUMS 与 jar 同目录"
    else
        fail "G $g/out 里缺少 SHA256SUMS 或 jar"
    fi
    n=$(grep -cE '^[0-9a-f]{64}  ' "$g/out/SHA256SUMS" 2>/dev/null || true)
    if [ "$n" -eq 3 ]; then
        pass "G 同一次打包产出的 SHA256SUMS 是三行"
    else
        fail "G 同一次打包产出的 SHA256SUMS 行数=$n，应为 3"
    fi
    out=$(bash "$CHECKSUMS" --dir "$g/out" --verify 2>&1)
    rc=$?
    if [ "$rc" -eq 0 ]; then
        pass "G 同一次打包产出的 SHA256SUMS 与产物字节一致"
    else
        fail "G 同一次打包产出的 SHA256SUMS 与产物对不上 rc=$rc 原文=$out"
    fi
}
case_g

if [ "$FAILED" -gt 0 ]; then
    echo "RELEASE_NOTES_SUMS TEST FAILED=$FAILED cases=$CASES passed=$PASSED"
    exit 1
fi
echo "RELEASE_NOTES_SUMS OK cases=$CASES passed=$PASSED"
