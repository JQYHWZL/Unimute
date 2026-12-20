#!/usr/bin/env bash
# 绝对路径闸的自测：正例必须放、反例必须拦，且**每类各拦一条**。
#
# 为什么要有它：这道闸判的是字符串字面量与注释的边界。边界判错的两种后果都很贵——
# 把 javadoc 里的机器路径判红，人就会加白名单把整条规则关掉；把 `~/.unimute` 判红，
# 人就会去写 `Path.of(".")`，那正是这条规则要防的东西。所以正反例各三条，逐条数命中数。
#
# 用法：scripts/guards/tests/check-no-hardcoded-paths-test.sh
# 退出码：0 全部符合预期；1 有不符合；2 环境错。
set -uo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
GUARD="$HERE/../check-no-hardcoded-paths.py"
[ -f "$GUARD" ] || { echo "ABSPATH_TEST usage-error 找不到闸门：$GUARD" >&2; exit 2; }

WORK=$(mktemp -d 2>/dev/null) || { echo "ABSPATH_TEST usage-error mktemp 失败" >&2; exit 2; }
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/src/main/java" "$WORK/scripts"
# Git Bash 的 /tmp/... 交给 Windows 的 python.exe 会被读成 C:\tmp\...（实测：清单「不存在」），
# 所以交给 python 的路径一律先转成原生形态。
if command -v cygpath >/dev/null 2>&1; then
    WORK_NATIVE=$(cygpath -w "$WORK")
    GUARD_NATIVE=$(cygpath -w "$GUARD")
else
    WORK_NATIVE=$WORK
    GUARD_NATIVE=$GUARD
fi
SRC_NATIVE="$WORK_NATIVE/src/main/java"

failures=0
check() { # $1 说明, $2 期望（0/1）, $3 实际
    if [ "$2" != "$3" ]; then
        echo "ABSPATH_TEST FAIL $1：期望 exit=$2 实际 exit=$3"
        failures=$((failures + 1))
    else
        echo "ABSPATH_TEST ok $1 exit=$3"
    fi
}

# ---- 反例：三类各一条，必须每条都命中 --------------------------------------
cat > "$WORK/src/main/java/Bad.java" <<'JAVA'
package demo;

public final class Bad {
    /** 历史证据：{@code D:/Minecraft/meta/versions/1.20.1} 是当时的原版 jar 位置。 */
    static final String DRIVE = "C:/Users/someone/.minecraft/mods";
    static final String POSIX = "/usr/bin/open";
    static java.nio.file.Path home() {
        return java.nio.file.Path.of(System.getProperty("user.home"), ".capy", "work", "host-jar");
    }
}
JAVA

out=$(cd "$WORK" && python "$GUARD_NATIVE" --no-allowlist "$SRC_NATIVE" 2>&1)
code=$?
check "反例（盘符 + POSIX + user.home 拼开发机目录）" 1 "$code"
# 断言用 ASCII 记号（`Bad.java:6/7/9`），不用中文标签：中文在 GBK 终端里会被转码，
# 那会让这条自测变成「在别人机器上永远红」，而它本来的用途是判断闸门有没有误判。
for needle in "Bad.java:5:" "Bad.java:6:" "Bad.java:8:"; do
    if ! grep -qa "$needle" <<< "$out"; then
        echo "ABSPATH_TEST FAIL 反例没报「$needle」"
        failures=$((failures + 1))
    fi
done
# javadoc 里那条不许被算成依赖
if grep -qa "Bad.java:4:" <<< "$out"; then
    echo "ABSPATH_TEST FAIL 第 4 行是 javadoc，不该报"
    failures=$((failures + 1))
fi

# ---- 正例：注释、用户目录下自己的一格、类路径资源 --------------------------
cat > "$WORK/src/main/java/Bad.java" <<'JAVA'
package demo;

public final class Bad {
    /** 历史证据：{@code D:/Minecraft/meta/versions/1.20.1} 是当时的原版 jar 位置。 */
    static java.nio.file.Path cache() {
        return java.nio.file.Path.of(System.getProperty("user.home"), ".unimute", "cache", "loads");
    }

    static java.util.Optional<dev.unimute.paths.ShippedData.Loaded> rules(java.nio.file.Path root) {
        return dev.unimute.paths.ShippedData.read(java.nio.file.Path.of("rules", "compat-families.json"));
    }
}
JAVA

out=$(cd "$WORK" && python "$GUARD_NATIVE" --no-allowlist "$SRC_NATIVE" 2>&1)
code=$?
check "正例（javadoc + ~/.unimute + 类路径）" 0 "$code"

# ---- 脚本：`${VAR:-默认}` 放行，裸绝对路径拦 ---------------------------------
cat > "$WORK/scripts/ok.sh" <<'SH'
#!/usr/bin/env bash
MC_JAR=${MC_JAR:-D:/Minecraft/meta/versions/1.20.1/1.20.1.jar}
SH
out=$(cd "$WORK" && python "$GUARD_NATIVE" --no-allowlist "$SRC_NATIVE" 2>&1)
check "脚本可覆盖（\${VAR:-默认}）放行" 0 "$?"

cat > "$WORK/scripts/bad.sh" <<'SH'
#!/usr/bin/env bash
MC_JAR=D:/Minecraft/meta/versions/1.20.1/1.20.1.jar
SH
out=$(cd "$WORK" && python "$GUARD_NATIVE" --no-allowlist "$SRC_NATIVE" 2>&1)
code=$?
check "脚本裸绝对路径拦下" 1 "$code"
if ! grep -qa "bad.sh:2:" <<< "$out"; then
    echo "ABSPATH_TEST FAIL 脚本反例没被点名（期望 bad.sh:2:）"
    failures=$((failures + 1))
fi

if [ "$failures" -ne 0 ]; then
    echo "ABSPATH_TEST failed=$failures"
    exit 1
fi
echo "ABSPATH_TEST ok cases=4"
