#!/usr/bin/env bash
# 原版客户端 jar 的 **mojmap 命名投影**：唯一产出方与唯一入口。
#
# 为什么需要它：`AccessTransformerSurfaceMain`（AT / 补丁承载面）与 `--vanilla` 的第一条判据是
# 「客户端 jar 的类名与映射表的第一列是同一个命名空间」。Mojang 发的 `client.jar` 是混淆名（`a.class`），
# 表（`official-mojmap-intermediary-*.tiny`）与 AT 配置写的都是 mojmap。喂错那一份时这一步会带
# `HOST_INDEX_PROVENANCE_MISMATCH` 拒（实测 `matched=11/8254 ratio=0.0013`），而**拒得对**：
# 喂混淆字节进去，每一条 AT 都会变成「字节里没有」的假缺口——那不是缺数据，是拿两套名字比大小。
#
# 机械不新造：调 `dev.unimute.preflight.host.HostIndexJarMain` 的 `mojmap` 分支，也就是
# `HostIndexJarBuilder` 那套「按内容寻址 + provenance」的投影（1.20.1 的索引一直在用同一条路径）。
# 换名只做一次、只在这里做：另写一个重映射器就等于第二份判据，两份判据迟早给出两个答案。
#
# **产物形态（硬边界，别越界使用）**
#   * `index.kind=SKELETON`：只有类名、父类、成员 name+descriptor 与 access 位，**方法体一个字节都没有**。
#   * 它**不是**可运行宿主：不许 `defineClass`（JVM 会对「非 native 非 abstract 却没有 Code」的方法报
#     `ClassFormatError`，且报的是它引用的那个类，看起来像「被测类坏了」）。
#   * 它**不是** `client-1.21.1-official.jar`：不许改名成那个名字冒充真客户端 jar，也不许当反射宿主
#     （反射枚举成员要带代码的真客户端 jar）。名字只能是内容寻址的 `client-mojmap-<sha8>.jar`。
#   * 它够用的唯一理由是**消费者只读上面这几样事实**：`AccessTransformerSurfaceMain.readJar` 用
#     `SKIP_CODE|SKIP_DEBUG|SKIP_FRAMES`。实测：5.8MB 投影与 27MB 真 mojmap jar 产出的承载面表**逐字节相同**。
#
# 用法：
#   bash scripts/mojmap-client-jar.sh --client <client.jar> --mojmap-text <client-mappings.txt> \
#        --out <目录> [--expect-proguard-sha256 <sha256>]
#
# 输入（都可复算）：`scripts/fetch-mojang-inputs.sh --require 1.21.1/mojmap` 落下的
#   `build/mojang-inputs/artifacts/1.21.1/client.jar` 与 `…/client-mappings.txt`。
#
# 产物：`<out>/client-mojmap-<sha8>.jar` + 旁挂 `<产物名>.unmapped-members.txt`
#       + `<out>/mojmap-client-jar.env`（同一行自证的可 source 版本）
#
# 自证行（一行，可 grep）：
#   MOJMAP_CLIENT_JAR jar=<名> sha256=<全量> classes=<n> namespace=mojmap \
#       mapping.sha256=<表的 sha256> mapping.table=<表名> generator.class.sha256=<指纹>
#
# 七键缺一即带码失败——`source.jar.sha256` 与 `mapping.table.sha256` 是分辨「表里本来就缺这一行」
# 与「我们生成时写漏了」的唯一凭据，只印在 stdout 不算数，必须在 jar 自己的 provenance 里。
#
# 退出码：0 产出且七键齐 + 名字与内容一致；2 用法/输入缺失；3 生成失败；4 provenance 不齐或对不上。
set -uo pipefail

CLIENT=""; MOJMAP_TEXT=""; OUT=""; EXPECT_PROGUARD=""; EXPECT_GIVEN=0
usage() {
  echo "用法: mojmap-client-jar.sh --client <client.jar> --mojmap-text <client-mappings.txt> --out <dir> [--expect-proguard-sha256 <sha256>]" >&2
  exit 2
}
while [ $# -gt 0 ]; do
  case "$1" in
    --client) CLIENT=${2:-}; shift 2 ;;
    --mojmap-text) MOJMAP_TEXT=${2:-}; shift 2 ;;
    --out) OUT=${2:-}; shift 2 ;;
    --expect-proguard-sha256) EXPECT_PROGUARD=${2:-}; EXPECT_GIVEN=1; shift 2 ;;
    -h|--help) usage ;;
    *) echo "不认识的参数: $1" >&2; usage ;;
  esac
done
[ -n "$CLIENT" ] && [ -n "$MOJMAP_TEXT" ] && [ -n "$OUT" ] || usage
for f in "$CLIENT" "$MOJMAP_TEXT"; do
  [ -f "$f" ] || { echo "MOJMAP_CLIENT_JAR_FAILED kind=input-absent file=$f" >&2; exit 2; }
done
CLASSES=${UNIMUTE_CLASSES:-build/classes/java/main}
DEPS=${UNIMUTE_DEPS:-}

mkdir -p "$OUT" || { echo "MOJMAP_CLIENT_JAR_FAILED kind=out-unwritable dir=$OUT" >&2; exit 2; }

sha() { sha256sum "$1" | cut -d' ' -f1 | sed 's/^\\//'; }

# Windows 上 `java` 不认 `/c/...`（会被读成 `C:\c\...`）：交给 java 的路径一律换成原生形态。
# 不让调用方操心这件事——上一个因此踩坑的脚本，症状是「产物没写出来但退出码是 0」。
if command -v cygpath >/dev/null 2>&1; then
  CLIENT_JAVA=$(cygpath -m "$CLIENT")
  MOJMAP_JAVA=$(cygpath -m "$MOJMAP_TEXT")
  OUT_JAVA=$(cygpath -m "$OUT")
else
  CLIENT_JAVA=$CLIENT; MOJMAP_JAVA=$MOJMAP_TEXT; OUT_JAVA=$OUT
fi

# classpath 分隔符按平台选：Windows 是 `;`，Linux/macOS 是 `:`。写成常量而不是硬编码，
# 因为这条链在本地（Windows）与 CI（Linux）上都要跑同一份脚本。
case "$(uname -s 2>/dev/null || echo unknown)" in
  MINGW*|MSYS*|CYGWIN*) SEP=';' ;;
  *) SEP=':' ;;
esac
# classpath 也是交给原生 `java` 的路径：同样要换形态，而且它是一串用 `$SEP` 连起来的路径，
# 只能逐条换（整串 `cygpath -w` 会得到一个不存在的目录，症状还是「类找不到」）。
native() {
  local rest=$1 out="" element
  while [ -n "$rest" ]; do
    case "$rest" in
      *"$SEP"*) element=${rest%%"$SEP"*}; rest=${rest#*"$SEP"} ;;
      *) element=$rest; rest="" ;;
    esac
    case "$element" in
      /*) if command -v cygpath >/dev/null 2>&1; then element=$(cygpath -w "$element"); fi ;;
    esac
    out="$out${out:+$SEP}$element"
  done
  printf '%s' "$out"
}
CP="$CLASSES${DEPS:+$SEP$DEPS}"
CP_JAVA=$(native "$CP")

java -Dstdout.encoding=UTF-8 -Xmx2g -cp "$CP_JAVA" \
  dev.unimute.preflight.host.HostIndexJarMain \
  "$CLIENT_JAVA" mojmap "$MOJMAP_JAVA" "$OUT_JAVA" > "$OUT/mojmap-client-jar.log" 2>&1
status=$?
if [ $status -ne 0 ]; then
  echo "MOJMAP_CLIENT_JAR_FAILED kind=producer-refused exit=$status" >&2
  tail -20 "$OUT/mojmap-client-jar.log" >&2
  exit 3
fi

jar=$(sed -n 's/^jar=//p' "$OUT/mojmap-client-jar.log" | tail -1)
[ -n "$jar" ] && [ -f "$jar" ] || jar=$(ls -t "$OUT"/client-mojmap-*.jar 2>/dev/null | head -1)
[ -n "$jar" ] && [ -f "$jar" ] || { echo "MOJMAP_CLIENT_JAR_FAILED kind=product-absent dir=$OUT" >&2; exit 3; }

prov() { unzip -p "$jar" META-INF/unimute-host-index.properties 2>/dev/null | sed -n "s/^$1=//p" | head -n1; }

# 七键：少任何一个，消费方就分不清「表缺行」与「我们写漏」，所以这里一条一条点出来，不做「有没有一个空值」的含糊判断。
missing=""
for key in source.jar.sha256 source.classes namespace mapping.namespace mapping.table mapping.table.sha256 generator.class.sha256; do
  value=$(prov "$key")
  [ -n "$value" ] || missing="$missing $key"
done
if [ -n "$missing" ]; then
  echo "MOJMAP_CLIENT_JAR_FAILED kind=provenance-missing keys=$missing jar=$(basename "$jar")" >&2
  echo "  产物没有自证它是「哪份字节 + 哪张表 + 哪个生成器」产出的：这三样缺一件，下游判不出「表里本来就缺这一行」" >&2
  echo "  与「我们生成时写漏了」，两种解释指向完全不同的修法。" >&2
  exit 4
fi

namespace=$(prov namespace)
mapping_namespace=$(prov mapping.namespace)
mapping_table=$(prov mapping.table)
mapping_sha=$(prov mapping.table.sha256)
source_sha=$(prov source.jar.sha256)
source_classes=$(prov source.classes)
generator_sha=$(prov generator.class.sha256)

if [ "$namespace" != "mojmap" ] || [ "$mapping_namespace" != "mojmap" ]; then
  echo "MOJMAP_CLIENT_JAR_FAILED kind=namespace product=$namespace table=$mapping_namespace expected=mojmap" >&2
  exit 4
fi
case "$source_classes" in
  ''|*[!0-9]*) echo "MOJMAP_CLIENT_JAR_FAILED kind=class-count-nonnumeric value=$source_classes" >&2; exit 4 ;;
  0) echo "MOJMAP_CLIENT_JAR_FAILED kind=class-count-zero jar=$(basename "$jar")" >&2; exit 4 ;;
esac

# 名字与内容必须一致：内容寻址的全部意义就在这一条，写不出来就等于这个文件名在撒谎。
jar_sha=$(sha "$jar")
jar_sha8=$(printf '%s' "$jar_sha" | cut -c1-8)
case "$(basename "$jar")" in
  *-"$jar_sha8".jar) : ;;
  *) echo "MOJMAP_CLIENT_JAR_FAILED kind=name-content-drift jar=$(basename "$jar") sha8=$jar_sha8" >&2; exit 4 ;;
esac

# 独立数一遍 .class 条目：`source.classes` 是生成器自己记账的数，这里是从 zip 目录数出来的另一个数。
# 两个数相等才敢说「收全了」；只报一个数，等于自己给自己作证。
entries=$(unzip -Z1 "$jar" 2>/dev/null | grep -c '\.class$' || true)
if [ "$entries" != "$source_classes" ]; then
  echo "MOJMAP_CLIENT_JAR_FAILED kind=class-count-diverged provenance=$source_classes entries=$entries jar=$(basename "$jar")" >&2
  exit 4
fi

# 与表自述对撞：生成这份 jar 用的 proguard 文本，必须就是下游那张表自己声明的同一份。
# 给了 `--expect-proguard-sha256` 却给了个空值（例如表旁边的 `.properties` 里根本没这个键），
# 等于把这道对撞**静默关掉**——所以这一档要拒绝，不许「没值就当核过了」。
if [ "$EXPECT_GIVEN" -eq 1 ] && [ -z "$EXPECT_PROGUARD" ]; then
  echo "MOJMAP_CLIENT_JAR_FAILED kind=expect-proguard-absent（给了 --expect-proguard-sha256 但值是空的：表自述里没有 source.proguard.sha256）" >&2
  exit 2
fi
if [ -n "$EXPECT_PROGUARD" ] && [ "$EXPECT_PROGUARD" != "$mapping_sha" ]; then
  echo "MOJMAP_CLIENT_JAR_FAILED kind=mapping-source-diverged jar.mapping.table.sha256=$mapping_sha table.source.proguard.sha256=$EXPECT_PROGUARD" >&2
  echo "  jar 的成员名与下游的表不是同一份 proguard 文本改出来的：拿它当基准，AT 判据会成片得出「字节里没有」。" >&2
  exit 4
fi

echo "MOJMAP_CLIENT_JAR jar=$(basename "$jar") sha256=$jar_sha classes=$source_classes namespace=mojmap mapping.sha256=$mapping_sha mapping.table=$mapping_table generator.class.sha256=$generator_sha"
echo "MOJMAP_CLIENT_JAR note=index.kind=SKELETON 不是可运行宿主（无方法体）：不许 defineClass、不许当反射宿主、不许改名冒充 client-*-official.jar"
{
  echo "MOJMAP_CLIENT_JAR_JAR=$(basename "$jar")"
  echo "MOJMAP_CLIENT_JAR_PATH=$jar"
  echo "MOJMAP_CLIENT_JAR_SHA256=$jar_sha"
  echo "MOJMAP_CLIENT_JAR_CLASSES=$source_classes"
  echo "MOJMAP_CLIENT_JAR_MAPPING_SHA256=$mapping_sha"
} > "$OUT/mojmap-client-jar.env"
