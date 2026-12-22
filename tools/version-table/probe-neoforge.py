#!/usr/bin/env python3
"""NeoForge「编号 ↔ Minecraft 版本」对照表的**可达性台账**：只记取到了什么、没取到什么，不写任何对照数字。

为什么要这份台账
================
加载器身份求值（`[21.1,)` 这类依赖区间要拿一个 MC 版本去比）需要「neoforge 21.1 对应 1.21.1」这张表。
这张表的唯一合法来源是官方发布物；官方 maven 取不到时**不填数字**（`libs/version-tables/loader-versions.json`
的 `sources.neoforge` 已经按这条走）。但「取不到」这件事此前只散在几段文字里，没有人能复算：
换一台机器、换一天，谁也不知道那次的结论还算不算数。

所以这里把「探哪些通道、每个通道回什么、什么时候探的」变成一份**可复算的产物**：
`libs/version-tables/reachability/neoforge.json`。它回答三件事，一件也不多：

1. **缺哪张表**：neoforge 编号 → Minecraft 版本（`needed` 段）。
2. **从哪能拿到**：官方通道逐条列出（`channels`），每条带 URL、期望内容、实际结果、时间。
3. **拿到后怎么自证**：`selfProof` 段给出文件名形态、manifest 必填字段、读前校验口径（sha256）。

`carried` 段是**现数**出来的：扫所有版本档案（随 jar 发布的 `src/main/resources/.../profiles/*.json`
与数据目录 `libs/version-tables/profiles/*.json`），把 `loaderVersionLines` 里 `loader=neoforge` 的每一行
抄进来，并给每条写 `basis`：

- `sourced:<channel url>#sha256=<hex>` —— 只在该通道**这次探通了**且真的按它核对过时才能写；
- `unverified:<一句原因>` —— 现在这批就是这一档：数字在档案里，但我们没有可复算的来源。

本条目的直接后果：谁要在档案里加一行 neoforge 编号，必须同时重跑本脚本，否则
`NeoForgeCorrespondenceProvenanceTest` 会红——「编一个看起来对的数字」在流程上就不再是零成本的。

用法
====
    python tools/version-table/probe-neoforge.py                      # 探测 + 写台账
    python tools/version-table/probe-neoforge.py --dry-run            # 只打印，不写文件
    python tools/version-table/probe-neoforge.py --timeout 20         # 单通道超时（默认 10 秒）
    python tools/version-table/probe-neoforge.py --out <路径>          # 写到别处

退出码：0 = 台账已写出（或 --dry-run 打印完）；2 = 官方通道**现在可达**（台账不再是「不可达」，
需要用 `selfProof` 的字段把表补上，本脚本不替你编数字）；1 = 输入坏了。

刻意不做的事
------------
- 不解析版本号大小：`21.1` 与 `26.1` 不是同一套编号，任何「按号比」的实现当天就会错。
- 不在通道不可达时猜「大概是 1.21.1 吧」：那正是这份台账要挡掉的形态。
- 不写本机绝对路径与主机名：台账要能随仓发布，`probe.from` 只记操作系统与超时。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import platform
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

FORMAT_VERSION = 1

# 官方通道：这张表**只能**从这几处来。顺序即优先次序（清单 → 清单里点名的 installer）。
#
# `check` 是**内容**判据，不是状态码判据：`200 OK` 而正文里一条可用的行都没有，是「这条通道没有内容」，
# 不是「我们取到了」。本仓反复栽在同一处（见 AGENTS「查不到 ≠ 不存在」），所以这里把它做成一个值。
AUTHORITATIVE = [
    {
        "id": "maven-metadata",
        "url": "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml",
        "expect": "<version> 列表：每个已发布的 neoforge 版本各一行",
        "role": "authoritative",
        "check": "maven-metadata",
    },
    {
        "id": "installer-version-json",
        "url": "https://maven.neoforged.net/releases/net/neoforged/neoforge/<version>/neoforge-<version>-installer.jar",
        "expect": "installer 里的 version.json#inheritsFrom：这个 neoforge 版本继承哪个 Minecraft 版本",
        "role": "authoritative",
        "requires": "maven-metadata",
        "check": "not-probed",
    },
    {
        "id": "github-releases",
        "url": "https://api.github.com/repos/neoforged/NeoForge/releases",
        "expect": "发布页的 tag 与正文里的 MC 版本（与 maven 互为佐证）",
        "role": "authoritative-mirror",
        "check": "github-releases",
    },
]

# 对照通道：与本次题材无关、但**必须探通**的一条。它把两种「取不到」分开：
# 「这台机器没有网」与「这几个官方域名取不到」——前者要修网络，后者要换通道或等。
CONTROL = {
    "id": "control-fabric-maven",
    "url": "https://maven.fabricmc.net/net/fabricmc/fabric-loader/maven-metadata.xml",
    "expect": "对照：这条通说明网络本身是通的",
    "role": "control",
    "check": "maven-metadata",
}

# 内容判据：返回 200 之后还要问「正文里有可用的一行吗」。判据只认结构，不认措辞。
CONTENT_CHECKS = {
    "maven-metadata": {
        "marker": "<version>",
        "explain": "正文里 <version> 至少一条",
    },
    "github-releases": {
        "marker": "\"tag_name\"",
        "explain": "正文里至少一个带 tag_name 的发布条目",
    },
}

PROFILE_DIRS = [
    "src/main/resources/dev/unimute/version/profiles",
    "libs/version-tables/profiles",
]

DEFAULT_OUT = "libs/version-tables/reachability/neoforge.json"

UNSOURCED_REASON = (
    "官方通道本次没有取到内容（见 channels 逐条），这一行在档案里但没有可复算的来源；"
    "按「无来源」如实记录，不声称它是核对过的——补来源的唯一办法是探通官方通道后重跑本脚本"
)


def utc_now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def probe(url: str, timeout: float, check: str) -> dict[str, Any]:
    """探一条通道：返回结果字典。**不抛**：取不到是这条通道的一个结果，不是脚本的失败。

    四档结果，分开写清楚（折成一个布尔就再也分不出来了）：

    - `reachable`：200 **且**正文里有关键结构（见 CONTENT_CHECKS）；
    - `reachable-but-empty`：200 但正文里一条可用的行都没有——通道在、内容不在；
    - `unreachable`：连不上、超时、或非 200；
    - `not-probed`：这一条自己没探过（依赖通道不可达，无从构造 URL）。
    """
    request = urllib.request.Request(url, headers={"User-Agent": "unimute-version-table-probe/1"})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            body = response.read()
            result: dict[str, Any] = {
                "http.status": response.status,
                "bytes": len(body),
                "sha256": hashlib.sha256(body).hexdigest(),
            }
            check_spec = CONTENT_CHECKS.get(check)
            if check_spec is None:
                result["result"] = "reachable"
                return result
            marker = check_spec["marker"].encode("utf-8")
            if marker in body:
                result["result"] = "reachable"
            else:
                result["result"] = "reachable-but-empty"
                result["content.check"] = (
                    f"正文里找不到 {check_spec['marker']}：{check_spec['explain']}——"
                    "通道在，内容不在，不能算取到"
                )
            return result
    except urllib.error.HTTPError as error:
        return {"result": "unreachable", "http.status": error.code, "error": f"HTTP {error.code} {error.reason}"}
    except urllib.error.URLError as error:
        return {"result": "unreachable", "error": f"URLError: {error.reason}"}
    except Exception as error:  # 超时在有的平台上不包在 URLError 里
        return {"result": "unreachable", "error": f"{type(error).__name__}: {error}"}


def profile_files(root: Path) -> list[Path]:
    found: list[Path] = []
    for relative in PROFILE_DIRS:
        directory = root / relative
        if directory.is_dir():
            found.extend(sorted(directory.glob("*.json")))
    return found


def carried_rows(root: Path) -> list[dict[str, Any]]:
    """从所有版本档案里现数 neoforge 的版本线。**只抄不判**：数字来自档案，本人不补一条。"""
    rows: list[dict[str, Any]] = []
    for path in profile_files(root):
        try:
            document = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as error:
            raise SystemExit(f"档案读不出来：{path}：{error}")
        if not isinstance(document, dict):
            raise SystemExit(f"档案不是一个 JSON 对象：{path}")
        for entry in document.get("loaderVersionLines") or []:
            if not isinstance(entry, dict) or entry.get("loader") != "neoforge":
                continue
            for line in entry.get("knownLines") or []:
                rows.append(
                    {
                        "source": path.relative_to(root).as_posix(),
                        "loader": "neoforge",
                        "line": str(line.get("line")),
                        "minecraftVersion": str(line.get("minecraftVersion")),
                    }
                )
    rows.sort(key=lambda row: (row["line"], row["minecraftVersion"], row["source"]))
    return rows


def loader_version_rows(root: Path) -> list[dict[str, Any]]:
    """`loader-versions.json` 里已登记的 neoforge 行（应当为零：那一条链只收官方能证明的行）。"""
    path = root / "libs/version-tables/loader-versions.json"
    if not path.is_file():
        return []
    document = json.loads(path.read_text(encoding="utf-8"))
    rows: list[dict[str, Any]] = []
    for version, entry in sorted((document.get("versions") or {}).items()):
        if isinstance(entry, dict) and entry.get("neoforge"):
            rows.append({"version": version, "neoforge": entry["neoforge"]})
    return rows


def build_ledger(root: Path, timeout: float) -> tuple[dict[str, Any], bool]:
    channels: list[dict[str, Any]] = []
    by_id: dict[str, dict[str, Any]] = {}
    for channel in AUTHORITATIVE:
        needs = channel.get("requires")
        if needs and by_id.get(needs, {}).get("result") != "reachable":
            # 依赖通道不可达时没有版本号可填进 URL：这是「无从探」，不是「探过但失败」。
            result: dict[str, Any] = {
                "result": "not-probed",
                "error": f"依赖的通道 {needs} 不可达：没有版本号可填进 URL",
            }
        else:
            result = probe(channel["url"], timeout, channel["check"])
        entry = {**channel, **result, "at": utc_now()}
        by_id[channel["id"]] = entry
        channels.append(entry)
    control = probe(CONTROL["url"], timeout, CONTROL["check"])
    channels.append({**CONTROL, **control, "at": utc_now()})

    usable = [c for c in channels if c["role"].startswith("authoritative") and c["result"] == "reachable"]
    empty = [c for c in channels if c["role"].startswith("authoritative") and c["result"] == "reachable-but-empty"]
    if usable:
        verdict = "reachable" if len(usable) == len(AUTHORITATIVE) else "partial"
    else:
        verdict = "unreachable"

    control_result = control["result"]
    if verdict == "unreachable":
        basis = "没有一条官方通道取到内容（见 channels 逐条的 result）"
        if empty:
            basis += "；其中 " + "、".join(c["id"] for c in empty) + " 是 200 但正文里没有可用行（通道在、内容不在）"
        basis += "；对照通道 " + control_result + (
            " —— 所以这不是「这台机器没有网」" if control_result == "reachable"
            else " —— 网络本身也不稳，先查网络再谈通道"
        )
    else:
        basis = "至少一条官方通道取到了内容：可以按 selfProof 补表，补完重跑本脚本把 basis 换成 sourced:"

    ledger: dict[str, Any] = {
        "formatVersion": FORMAT_VERSION,
        "loader": "neoforge",
        "subject": "neoforge 编号 ↔ Minecraft 版本 对照表（加载器身份求值要用的那一张）",
        "why": (
            "模组声明的依赖区间常是加载器版本（[21.1,)），相容性判定要拿一个 Minecraft 版本去比；"
            "这张表就是两套编号之间唯一的对照。取不到就不填——编一条比缺一条更贵"
        ),
        "probe": {
            "at": utc_now(),
            "os": f"{platform.system().lower()}-{platform.machine().lower()}",
            "timeout.seconds": timeout,
            "tool": "tools/version-table/probe-neoforge.py",
            # 生成这份台账的**那份脚本**的指纹：改了探针却没重跑，读的人拿到的就是两代说法。
            # 用例按它核对，所以「手改台账」与「改了脚本忘了重跑」都会红。
            "tool.sha256": hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
            "note": (
                "通道结果与探它的机器和网络有关：换一台机器要重跑本脚本，"
                "**不许**拿这份台账当作「官方通道永久不可达」的结论"
            ),
        },
        "channels": channels,
        "verdict": verdict,
        "verdict.basis": basis,
        "needed": {
            "keys": ["line", "minecraftVersion"],
            "must.cover": sorted({row["line"] for row in carried_rows(root)})
            or ["1.20.1", "1.20.2", "1.20.4", "1.20.6", "1.21", "1.21.1"],
            "assertions": [
                "mapped > 0：至少一条 line→minecraftVersion 是从发布物里读出来的，不是按编号顺推的",
                "每条都带 source.url 与 source.sha256：没有指纹的行不进表",
            ],
        },
        "selfProof": {
            "file.name": "neoforge-lines-<sha8>.tsv（<sha8> = 内容 sha256 的前 8 位，内容寻址，不用「最新版」）",
            "manifest": [
                "sha256：表内容（未压缩）的 SHA-256，与文件名那 8 位同源",
                "source.url：哪一条通道（必须出现在本台账 channels 里且 result=reachable）",
                "source.http.status / source.bytes / source.fetched.at：取件当时的事实",
                "source.upstream.sha256：被读的那份发布物（metadata 或 installer）字节的 sha256",
                "generator / generator.sha256：谁生成的、那份字节的指纹",
                "rows / rows.mapped：总行数与其中真正读到 inheritsFrom 的行数（两者都要 >0）",
            ],
            "before.read": (
                "读表前核 sha256 与 manifest；不符按 XV_TABLE_FINGERPRINT_MISMATCH 拒，"
                "条目缺 provenance 按 XV_TABLE_REJECTED 拒——与 libs/maps 的表同一口径"
            ),
            "how.to.fill": [
                "1. 探通 maven-metadata → 拿到版本清单",
                "2. 对每个要收的线，取该线下的最高版本 installer jar",
                "3. 读 jar 内 version.json#inheritsFrom → 那一行 line→minecraftVersion 才算读到",
                "4. 记 installer 的 sha256 与 fetched.at，写进 manifest",
                "5. 重跑本脚本：可达时它会把 carried 的 basis 换成 sourced: 并退出码 2 提醒补表",
            ],
        },
        "carried": [],
        "carried.rule": (
            "由本脚本从 profiles/*.json 现数，**不手写**；basis 只能是 "
            "`sourced:<channels[].url>#sha256=<hex>`（要求该通道本次 result=reachable）"
            "或 `unverified:<一句原因>`"
        ),
    }

    carried = carried_rows(root)
    for row in carried:
        row["basis"] = f"unverified:{UNSOURCED_REASON}"
    ledger["carried"] = carried
    ledger["carried.summary"] = {
        "rows": len(carried),
        "sourced": sum(1 for row in carried if row["basis"].startswith("sourced:")),
        "unverified": sum(1 for row in carried if row["basis"].startswith("unverified:")),
    }
    registered = loader_version_rows(root)
    ledger["loader-versions.rows"] = len(registered)
    if registered and verdict != "reachable":
        # 这一格的自相矛盾必须当场说出来：两边只能有一边说真话。
        ledger["contradiction"] = (
            f"loader-versions.json 里有 {len(registered)} 条 neoforge 行，而本台账 verdict={verdict}："
            "要么补来源，要么删行"
        )
    return ledger, verdict == "reachable"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="NeoForge 对照表可达性台账（只记取到什么、不写对照数字）")
    parser.add_argument("--out", default=DEFAULT_OUT, help=f"台账路径（默认 {DEFAULT_OUT}）")
    parser.add_argument("--timeout", type=float, default=10.0, help="单通道超时秒数（默认 10）")
    parser.add_argument("--dry-run", action="store_true", help="只打印到 stdout，不写文件")
    args = parser.parse_args(argv)

    root = Path(os.environ.get("UNIMUTE_REPO_ROOT", ".")).resolve()
    if not (root / "contracts").is_dir():
        print(f"找不到仓库根（{root} 下没有 contracts/）：用 UNIMUTE_REPO_ROOT 指定", file=sys.stderr)
        return 1

    ledger, reachable = build_ledger(root, args.timeout)
    text = json.dumps(ledger, ensure_ascii=False, indent=2) + "\n"
    if args.dry_run:
        print(text)
    else:
        out = root / args.out
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(text, encoding="utf-8", newline="\n")
        print(f"ledger={out.relative_to(root).as_posix()}")
        print(f"verdict={ledger['verdict']}")
        print(f"carried={ledger['carried.summary']['rows']}"
              f" sourced={ledger['carried.summary']['sourced']}"
              f" unverified={ledger['carried.summary']['unverified']}")
        for channel in ledger["channels"]:
            detail = channel.get("http.status") or channel.get("error") or ""
            print(f"  channel {channel['id']} role={channel['role']} result={channel['result']} {detail}")

    if reachable:
        print(
            "官方通道现在可达了：台账不能再写「不可达」。请按 selfProof.how.to.fill 把表补出来，"
            "再把本脚本重跑一遍（carried 的 basis 会换成 sourced:）。",
            file=sys.stderr,
        )
        return 2
    if ledger.get("contradiction"):
        print(ledger["contradiction"], file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
