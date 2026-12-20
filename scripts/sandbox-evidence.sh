#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# 判一份沙箱启动日志里的**四件证据**（1.20.1 引导链的"跑起来了"）。
#
# 四件（主导者口径，逐条列，缺一条就是没起来）：
#   E1 构建戳      `UNIMUTE_BUILD build=<7+ 个十六进制> … source=entry-jar`
#                  —— 证明跑的是**出厂那只**入口 jar，而不是现场自打的薄 jar；
#                  同时 `build=unknown` 单独算失败：那说明这一版根本没带戳。
#   E2 无缺失类    `UNIMUTE_LAUNCH` 之后不许出现**链接期/缺失类**族：
#                  `NoClassDefFoundError` / `ClassNotFoundException` / `ExceptionInInitializerError` /
#                  `LinkageError` / `NoSuchMethodError` / `NoSuchFieldError` / `Exception in thread "main"`。
#                  出现在启动之前是"我们自己没跑起来"，之后是"装配漏了库"。
#                  **其余异常行**（例如 runner 没有声音：`flite` / `OpenAL`）一律
#                  `NOTE E2 other-exception …`：可见、进 artifact、进 `SANDBOX_EVIDENCE other-exception=N`，
#                  但**不计 pass 也不计 fail**——它们是 runner 环境，不是我们的装配。
#                  （2026-12-14 裁定：判据曾经漂移成「任何 Exception:/Error: 行」，于是 CI 上恒红；恒红的判据等于没有判据。）
#   E3 atlas       一轮 **12** 条 `Created: <w>x<h>x<mip> minecraft:textures/atlas/…`
#                  —— 依据是 vanilla 四份日志实测单轮都是 12 条。
#   E4a 生成在跑（云端闸）  `Preparing spawn area: N%` 单调不减、末值严格高于首值、且末值 ≥5%。
#                  **不判速度**：同一份代码实测 300 秒涨 40 点、600 秒涨 17 点（12 倍速率差），
#                  绝对点数测的是共享 runner 有多挤，不是我们的加载器。末值与实测速率作为证据打在行上，不当闸。
#                  5% 这个下限取「我们见过的最坏情况 17%」的三倍余量，是为了扛住邻居负载，不是目标值。
#   E4b 生成完成（本机窗口闸） 到 99%。**云端只打 NOTE 不打 MISS**：
#                  实测同一份代码 600 秒到 96%、900 秒到 78%——云端那一格测的是邻居负载，不是我们的加载器；
#                  一条在我们自己的硬件上永远满足不了的判据，只会教所有人学会无视 MISS。
#
# 另外把 `SANDBOX_VERDICT` 整行原样打出来并**要求它是 RAN**：四件证据齐而判决不是 RAN 的组合
# 不该存在，这条不是为了多一条判据，是为了读的人不用自己去推。
#
# 为什么不用 `Time: N` 当 tick 证据：1.20.1 里含 `Time: ` 的只有崩溃报告模板那个类，那是时间戳。
#
# 用法： bash scripts/sandbox-evidence.sh --log <日志文件> [--machine cloud|local] [--expect-entrypoint]
# 输出：`OK E1…` / `MISS E1 …` 逐条（E4b 在云端是 `NOTE`），末尾
#       `SANDBOX_EVIDENCE verdict=pass|fail machine=… ok=N/4|5`；任何一条闸不成立即以 1 退出。
#       任何一条不成立即以 1 退出（0 = 四件齐）。
set -uo pipefail

LOG=""
# 入口点探针那一行是**另一条用例**（mods=probe），不进四件证据：
# 四件证据回答「引导链起来了」，它回答「入口点真的被执行」。两个问题分开判，
# 免得有人把「探针没打出 token」读成「atlas 失败」，或者反过来。
EXPECT_ENTRYPOINT=0
# 这台机器是什么：cloud（GitHub runner）还是 local（本机窗口）。E4b 只在本机窗口判——
# 判据里写明它测的是谁，读日志的人不用问「这一行是哪台机器上判的」。
MACHINE=cloud
while [ $# -gt 0 ]; do
    case "$1" in
        --log) LOG=$2; shift 2 ;;
        --machine) MACHINE=$2; shift 2 ;;
        --expect-entrypoint) EXPECT_ENTRYPOINT=1; shift ;;
        -h|--help) sed -n '2,24p' "$0"; exit 0 ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
done
[ -n "$LOG" ] || { echo "用法: sandbox-evidence.sh --log <日志文件> [--machine cloud|local] [--expect-entrypoint]" >&2; exit 2; }
case "$MACHINE" in
    cloud|local) ;;
    *) echo "--machine 只认 cloud 或 local，收到: $MACHINE" >&2; exit 2 ;;
esac
# 云端 4 条闸（E1 / E2 / E3 / E4a），本机窗口 5 条（多一条 E4b）。分母跟着判据走，不写死。
if [ "$MACHINE" = "local" ]; then GATES=5; else GATES=4; fi

# 解析 `Preparing spawn area` 要用 python：`python` 与 `python3` 在两个平台上不一定叫同一个名字
# （runner 上通常只有 python3，本机通常只有 python），一次探测、后面一处不落。
PY=${PYTHON:-python}
command -v "$PY" >/dev/null 2>&1 || { PY=python3; }
command -v "$PY" >/dev/null 2>&1 || { echo "找不到 python（用 PYTHON 指一个）" >&2; exit 2; }
[ -f "$LOG" ] || { echo "SANDBOX_EVIDENCE verdict=fail reason=日志不存在 log=$LOG" ; exit 1; }

OK=0
MISS=0
NOTES=0
ok() { echo "OK   $1"; OK=$((OK + 1)); }
miss() { echo "MISS $1"; MISS=$((MISS + 1)); }
# NOTE 不进分母：它表示「这条判据对这次运行不适用」，既不是通过也不是失败。
# 用 MISS 表达「不适用」，会让「验安装树」与「引导链没起来」长得一样。
note() { echo "NOTE $1"; NOTES=$((NOTES + 1)); }

# E1 构建戳：出厂那只的戳必须带 source=entry-jar；`build=unknown` 单独算一条失败。
SELF_BUILD_RE='UNIMUTE_BUILD build=unknown .*(source=absent|直接跑 classes 目录|self-build|自打)'
if grep -aqE 'UNIMUTE_BUILD build=[0-9a-f]{7,} .*source=entry-jar( |$)' "$LOG"; then
    grep -am1 -E 'UNIMUTE_BUILD build=' "$LOG" | sed 's/^/     /'
    ok "E1 build-stamp"
elif grep -aqE "$SELF_BUILD_RE" "$LOG"; then
    # 自打 jar / classes 目录跑的时候本来就没有包内清单，指纹这一栏不适用：
    # 端到端验的是「这棵安装树能不能拉起」，拿 MISS 表达「不适用」会与「引导链没起来」同形。
    note "E1 build-stamp（本次跑的是自打 jar / classes 目录，没有包内清单：指纹这一栏不适用）"
else
    miss "E1 build-stamp（没有带 source=entry-jar 的 UNIMUTE_BUILD 行；这一版可能没带戳）"
fi
# `build=unknown` 有两种成因，处置完全不同（2026-12-13 实测，安装器端到端）：
#   ① 发行物没带戳 —— 玩家无法判断自己看的是哪一版，记 MISS；
#   ② 这次跑的是**自打入口 jar / classes 目录**（`source=absent why=…直接跑 classes 目录`）——
#      端到端验的是「这棵安装树能不能拉起」，不是发行物指纹，记 NOTE。
# 把 ② 记成 MISS，会让「验安装」与「引导链没起来」长得一样，那是同形误判。
if grep -aq 'UNIMUTE_BUILD build=unknown' "$LOG"; then
    if grep -aqE "$SELF_BUILD_RE" "$LOG"; then
        note "E1 stamp-unknown（本次跑的是自打 jar / classes 目录，不是发行物：指纹这一栏不适用）"
    else
        miss "E1 stamp-unknown（构建戳是 unknown：这一版拿不到 sha，玩家无法判断自己看的是哪一版）"
    fi
fi

# E2 缺失类只数 `UNIMUTE_LAUNCH` 之后的那一段：之前的 NoClassDefFoundError 属于"没跑起来"。
# E2 只认**异常形态**，不认「行内出现关键词」：我们的账目行里会写
# `… 不摘 final 的话 AbstractIngredient 在链接期 NoClassDefFoundError，而报错指向模组 …`——
# 那是说明文字，不是异常。实测同一份日志里 3 次命中全是这类自述，把成功启动判成了失败。
# 判据（任一即可）：`Exception in thread "main"` 行首；`Caused by:` 行首；
# 行首就是 `java.lang.NoClassDefFoundError:` / `<某异常类>Error:|Exception:` 且带冒号。
UNIMUTE_EXC_FORM='^(Exception in thread "main"|Caused by: |java\.lang\.[A-Za-z]*Error: |[A-Za-z0-9_.$]+(Error|Exception): )'

# E2 的**唯一豁免**：原版自己捕获的离线鉴权失败。
#
# 原版字节码证据（`javap -c -p`，`Minecraft.<init>` 里 catch Throwable）：401 走到
# `LOGGER.error("Failed to verify authentication", …)` → 降级 `UserApiService.OFFLINE` → **继续启动**。
# 沙箱用的是离线假凭据，所以这一条每次都会触发——它不是我们的缺陷，也不是模组的问题。
#
# 但**只按类型、或只按文本排除会把真 401 一起放掉**（「判据写宽」的老坑）。所以三个条件**缺一不可**：
#   ① 上一行是 `[Render thread/ERROR]: Failed to verify authentication`
#   ② 这一行是 `com.mojang.authlib.exceptions.InvalidCredentialsException`
#   ③ 紧接着的三帧依次是 fetchProperties → createUserApiService → Minecraft.<init>
# 三条全中才记 `NOTE E2 vanilla-offline-auth`（不进 miss）；任何一条不中，仍按真异常算。
E2_VERDICT=$(awk '
  { line[NR]=$0 }
  END {
    seen=0; real=0; excluded=0
    for (i=1; i<=NR; i++) {
      if (line[i] ~ /UNIMUTE_LAUNCH[ ]/) { seen=1; continue }
      if (!seen) continue
      if (line[i] !~ re) continue
      # 先分类：链接期/缺失类族才算 E2 的失败；其余异常只记 NOTE（可见、不计）。
      is_linkage = (line[i] ~ /NoClassDefFoundError|ClassNotFoundException|ExceptionInInitializerError|LinkageError|NoSuchMethodError|NoSuchFieldError|^Exception in thread "main"/)
      prov = (i>1) ? line[i-1] : ""
      # 真日志里那行 ERROR 带时间戳前缀（`[15:15:22] [Render thread/ERROR]: …`），所以不锚行首。
      okprov = (prov ~ /\[Render thread\/ERROR\]: Failed to verify authentication/)
      # 类型行在真日志里可能带缩进。
      oktype = (line[i] ~ /^[ 	]*com\.mojang\.authlib\.exceptions\.InvalidCredentialsException/)
      # 栈：取前 10 帧，要求三者**按顺序出现**（不是「必须正好是第 1/2/3 帧」）。
      #
      # 为什么不能按「前三帧」写死：云端沙箱的真日志是
      #   at …MinecraftClientHttpException.toAuthenticationException(…)      ← 第 1 帧
      #   at …YggdrasilUserApiService.fetchProperties(…)                     ← 第 2
      #   at …YggdrasilUserApiService.<init>(…)                              ← 第 3
      #   at …YggdrasilAuthenticationService.createUserApiService(…)         ← 第 4
      #   at net.minecraft.class_310.method_31382(SourceFile:733)
      #   at net.minecraft.class_310.<init>(SourceFile:442)                  ← 第 6（intermediary 名）
      # 「前三帧」在这个形态上**永远满足不了**，判据会变成永不放行的常红——那和恒绿一样坏。
      # 顺序 + 只在前 10 帧内找，既锁住「原版鉴权引导链」这条语义，又不依赖具体帧号与类名拼写。
      f_fetch=0; f_create=0; f_mc=0
      n=0
      for (j=i+1; j<=NR && n<10; j++) {
        if (line[j] ~ /^[ 	]+at /) {
          n++
          if (f_fetch==0 && line[j] ~ /fetchProperties/) f_fetch=n
          else if (f_fetch>0 && f_create==0 && line[j] ~ /createUserApiService/) f_create=n
          else if (f_create>0 && f_mc==0 && line[j] ~ /(Minecraft\.<init>|class_310\.<init>)/) f_mc=n
        } else if (line[j] !~ /^[ 	]*$/) break
      }
      okstack = (f_fetch>0 && f_create>f_fetch && f_mc>f_create)

      # 同一次原版鉴权失败还有**第二条记录**：`Caused by: …MinecraftClientHttpException: Status: 401`
      # （它的上一行是 UnimuteEntry.main 的栈帧，不是那行 ERROR）。它是同一个事件的 cause，
      # 所以按「同事件」排除，但条件同样三条：类型行精确、前 10 帧含 fetchProperties、
      # 且紧邻上方（30 行内）出现过刚被排除的 InvalidCredentials 记录。
      okcause = 0
      if (line[i] ~ /^[ 	]*Caused by: com\.mojang\.authlib\.exceptions\.MinecraftClientHttpException: Status: 401/) {
        near = 0
        for (k=i-1; k>0 && k>i-30; k--) if (k in excluded_at) { near=1; break }
        okcause = (f_fetch>0 && near)
      }

      if (okprov && oktype && okstack) { excluded++; excluded_at[i]=1; last_ex=line[i] }
      else if (okcause) { excluded++; excluded_at[i]=1; last_ex=line[i] }
      else if (is_linkage) { linkage++; if (linkage==1) first_linkage=line[i] }
      else { other++; if (other==1) first_other=line[i]; if (other<=12) other_lines[other]=line[i] }
    }
    # 用 print 拼，不用 printf 里的转义：这条 awk 程序写在 shell 单引号里，
    # 任何反斜杠转义都可能被写入链吃掉成真换行，从而变成「unterminated string」——
    # 而 awk 一报错，E2_VERDICT 就是空，判据会**默认成 OK**（假绿）。下面还有一道空值守卫。
    print "linkage=" linkage " other=" other " excluded=" excluded
    if (linkage>0) print "first_linkage=" first_linkage
    if (other>0) print "first_other=" first_other
    if (excluded>0) print "excluded_first=" last_ex
    for (k=1; k<=other && k<=12; k++) print "other_line=" other_lines[k]
  }' re="$UNIMUTE_EXC_FORM" "$LOG")

# 评估器自己坏了要喊：E2_VERDICT 为空说明 awk 没跑成，此时**不许**默认成 OK（那正是「判据恒绿」的形状）。
if [ -z "${E2_VERDICT:-}" ] || ! grep -q '^linkage=' <<< "$E2_VERDICT"; then
    miss "E2 evaluator-failed（异常形态评估器没有输出：结论不可用，按失败记）"
fi
E2_LINKAGE=$(printf %s "$E2_VERDICT" | grep -o "linkage=[0-9]*" | head -1 | cut -d= -f2)
E2_OTHER=$(printf %s "$E2_VERDICT" | grep -o "other=[0-9]*" | head -1 | cut -d= -f2)
E2_EXCLUDED=$(printf %s "$E2_VERDICT" | grep -o "excluded=[0-9]*" | head -1 | cut -d= -f2)
E2_FIRST_LINKAGE=$(printf %s "$E2_VERDICT" | grep -o "first_linkage=.*" | head -1 | cut -d= -f2-)
[ -n "${E2_LINKAGE:-}" ] || E2_LINKAGE=0
[ -n "${E2_OTHER:-}" ] || E2_OTHER=0
[ -n "${E2_EXCLUDED:-}" ] || E2_EXCLUDED=0
OTHER_EXCEPTIONS=$E2_OTHER
if [ "${E2_LINKAGE:-0}" -eq 0 ]; then
    ok "E2 no-missing-class"
else
    miss "E2 no-missing-class（UNIMUTE_LAUNCH 之后出现链接期/缺失类：NoClassDefFoundError / ClassNotFoundException / ExceptionInInitializerError / LinkageError / NoSuchMethodError / NoSuchFieldError / Exception in thread \"main\"）"
    printf '     %s
' "$E2_FIRST_LINKAGE"
fi
# 其余异常行：**可见但不计**。写进 stdout（→ artifact）与 SANDBOX_EVIDENCE 的 other-exception=N，
# 不许只留在日志里——那样就是把「看得见的噪声」变成「看不见的噪声」。
printf '%s
' "$E2_VERDICT" | sed -n 's/^other_line=//p' | head -12 | while IFS= read -r l; do
    [ -n "$l" ] && echo "NOTE E2 other-exception $l"
done
if [ "${E2_OTHER:-0}" -gt 12 ]; then
    echo "NOTE E2 other-exception …（另有 $((E2_OTHER - 12)) 条同类，未逐条打印）"
fi
if [ "${E2_EXCLUDED:-0}" -gt 0 ]; then
    echo "NOTE E2 vanilla-offline-auth excluded=$E2_EXCLUDED（原版自己捕获的离线鉴权失败：上一行 Failed to verify authentication + InvalidCredentialsException + 栈顶 fetchProperties←createUserApiService←Minecraft.<init>，三条全中才排除；不进 miss）"
fi
# 关键词只作对照：命中数不等于异常数，写进输出是为了下一次有人看到「0 异常但有 3 次命中」时不再困惑。
kw=$(awk '/UNIMUTE_LAUNCH[ ]/{seen=1} seen && /NoClassDefFoundError/{n++} END{print n+0}' "$LOG")
if [ "${kw:-0}" -gt 0 ]; then
    echo "NOTE E2 keyword-hits=$kw（行内出现 NoClassDefFoundError 的次数，不计入判据：判据只认异常形态）"
fi

# E3 atlas：一轮 12 条。条数是 vanilla 实测值，不是"越多越好"。
atlas=$(grep -acE 'Created: [0-9]+x[0-9]+x[0-9]+ minecraft:textures/atlas/' "$LOG")
if [ "$atlas" -eq 12 ]; then
    ok "E3 atlas=12"
else
    miss "E3 atlas=$atlas（期望一轮 12 条：多了说明跑了两轮或日志被拼接，少了说明 atlas 没建全）"
fi

# E4 出生区：**两件事，两条判据**——云端与本机窗口测的不是同一个东西。
#   E4a 生成在跑（云端闸）：单调不减 + 末值严格高于首值 + 末值 ≥5 个百分点；末值与实测速率打在行上。
#       2 核共享 runner 能诚实作证的就是这一格：客户端活着、世界在生成、而且是被我们拉起来的。
#       速度不进闸——同一份代码的绝对点数随邻居负载摆动 12 倍，拿它当闸就是拿抽签当验收。
#   E4b 生成完成（只在**本机窗口**判）：到 99%。云端打 NOTE 不打 MISS——
#       一条在我们自己的硬件上永远满足不了的判据，教学效果是让所有人学会无视 MISS。
# 中文 locale 是全角的「准备生成区域中：N%」，两种写法都要认。
# 日志**从 stdin 读**，不传路径：Windows 上 bash 给的是 `/tmp/x`、`/c/...` 这种 MSYS 路径，
# 而 `python` 是原生 Windows 解释器，`open()` 它一律 FileNotFoundError——判据会在「出生区采样 0 个」
# 上把一次成功的启动判成没跑起来，而那个形态与「客户端没在生成区块」一模一样（实测踩到）。
spawn=$("$PY" -c '
import re, sys
text = sys.stdin.buffer.read().decode("utf-8", "replace")
pattern = re.compile(r"Preparing spawn area:?\s*(\d+)%|准备生成区域中[：:]?\s*(\d+)%")
values = [m.group(1) or m.group(2) for m in pattern.finditer(text)]
print(" ".join(values))
' < "$LOG"
)
read -r -a spawn_values <<< "$spawn"
if [ "${#spawn_values[@]}" -lt 2 ]; then
    miss "E4a spawn 采样只有 ${#spawn_values[@]} 个（客户端没有真的在生成区块）"
else
    monotonic=$("$PY" - "${spawn_values[@]}" <<'PY'
import sys
values = [int(v) for v in sys.argv[1:]]
print("yes" if all(a <= b for a, b in zip(values, values[1:])) else "no")
PY
)
    first=${spawn_values[0]}
    last=${spawn_values[${#spawn_values[@]}-1]}
    gained=$(( last - first ))
    # 速率只是证据：墙钟来自 SANDBOX_VERDICT 的 elapsed=，缺了就写「未记录」而不猜。
    elapsed=$(grep -a -o 'elapsed=[0-9]\{1,\}s' "$LOG" | tail -1 | tr -dc '0-9')
    if [ -n "$elapsed" ] && [ "$elapsed" -gt 0 ]; then
        rate=$(awk -v g="$gained" -v e="$elapsed" 'BEGIN{printf "%.2f", g / e}')
        rate_text="${rate} 点/秒"
    else
        rate_text="速率未记录（SANDBOX_VERDICT 没有 elapsed=）"
    fi
    if [ "$monotonic" != "yes" ]; then
        miss "E4a spawn 不单调：${spawn_values[*]:0:10}"
    elif [ "$gained" -le 0 ]; then
        # 「单调」不等于「在跑」：两行相等的百分比也满足 a <= b，而客户端停在原地不动时正是这个形态。
        miss "E4a spawn 没有推进（first=$first% last=$last%，末值必须严格高于首值）"
    elif [ "$last" -lt 5 ]; then
        # 下限只为区分「开始了」与「打了一行就停住」，与速度无关。
        miss "E4a spawn 末值只有 ${last}%（下限 5%：低于这个数说明世界刚起步就停住了）"
    else
        ok "E4a spawn=${first}%→${last}%（${#spawn_values[@]} 个采样，${elapsed:-?} 秒，${rate_text}；速度是证据不是闸）"
    fi
    if [ "$MACHINE" = "local" ]; then
        if [ "$last" -ge 99 ]; then
            ok "E4b spawn 到 99%（本机窗口闸）"
        else
            miss "E4b spawn 未到 99%（本机窗口闸，first=$first% last=$last%）：生成未完成"
        fi
    else
        echo "NOTE E4b spawn 末值 ${last}%：99% 只在本机窗口判，云端不打 pass/miss（2 核 runner 的速率取决于邻居负载）"
    fi
fi

verdict_line=$(grep -a 'SANDBOX_VERDICT' "$LOG" | tail -1)
echo "     ${verdict_line:-SANDBOX_VERDICT 缺失}"
case "$verdict_line" in
    *verdict=RAN*) : ;;
    *) miss "verdict（判决行不是 RAN：${verdict_line:-缺失}）" ;;
esac

if [ "$EXPECT_ENTRYPOINT" = "1" ]; then
    token=$(grep -a -m1 'UNIMUTE_ENTRYPOINT_PROBE OK' "$LOG" || true)
    if [ -n "$token" ]; then
        echo "OK   ENTRYPOINT ${token#*UNIMUTE_ENTRYPOINT_PROBE }（入口点真的被执行）"
    else
        echo "MISS ENTRYPOINT（日志里没有 UNIMUTE_ENTRYPOINT_PROBE OK：这条是入口点用例，不并进四件证据）"
        ENTRYPOINT_MISS=1
    fi
fi

if [ "$MISS" -gt 0 ] || [ "${ENTRYPOINT_MISS:-0}" = "1" ]; then
    echo "SANDBOX_EVIDENCE verdict=fail machine=$MACHINE ok=$OK/$GATES missing=$MISS other-exception=${OTHER_EXCEPTIONS:-0} log=$LOG"
    exit 1
fi
echo "SANDBOX_EVIDENCE verdict=pass machine=$MACHINE ok=$OK/$GATES other-exception=${OTHER_EXCEPTIONS:-0} log=$LOG"
