#!/usr/bin/env python3
"""外部输入的**唯一**定位点（Python 侧）：显式参数 → 环境变量 → 仓库内生成物 → 带码失败。

为什么只能有一处
----------------
`tools/**` 里曾有八处把「本机的语料/库树/jar」写成 argparse 的 `default=`：`D:/Minecraft/meta/libraries`、
`~/.capy/work/libs1201/...`、`~/.capy/work/dist-out/4647b884/...`。它们的共同点是**看起来像配置**：
命令行没给就静默用上，于是这台机器上一切正常，别的机器上失败点落在「文件不存在」——读起来像那份
输入坏了，不像默认值里藏了一台机器的目录。四处各写一份「取不到怎么办」，失败措辞也各不一样，
报表聚合时对不上同一个码。

判据（三档，缺一档就往下走，最后一档是**抛**）
--------------------------------------------
1. `explicit`：命令行显式给了就是它，**给错也报它**（不回落——回落会让「指错了」看起来像「没指」）；
2. 环境变量：变量名写进拒绝行，方便读到的人照样指过去；
3. `repo_local`：仓库内生成物的相对路径（`build/mojang-inputs/libraries` 这类，按内容/按版本由脚本产出）；
4. 都没有 → `MissingInput`，报 `INPUT_MISSING` + 变量名 + 取法。

「带码失败」是本模块存在的理由：缺输入不是环境不适用，是这个工具**没有输入可算**。
拿一个空目录继续跑，产出的是「这件制品什么都不引用」——那与「我们漏看了」在报表上长得一样。

自测：`python3 tools/shared/inputs.py --self-test`（4 条正反例，退出码 0 = 通过）
"""

from __future__ import annotations

import os
import pathlib
import sys

CODE = "INPUT_MISSING"


class MissingInput(RuntimeError):
    """缺输入：带码拒绝，不是「环境不适用」。"""


def _reject(name: str, why: str, how: str, tried: list[str]) -> "MissingInput":
    return MissingInput(
        f"{CODE}: {why}；输入名 {name}；取法 {how}；试过 {'、'.join(tried) if tried else '（没有可试的档）'}")


def resolve(name: str, how: str, *, explicit=None, env: str | None = None,
            repo_local=None, repo_root=None, kind: str = "directory") -> pathlib.Path:
    """按三档定位一份输入，返回**存在的**那个路径。

    :param name:    人读的输入名（同时用于拒绝行）
    :param how:     怎么给这份输入（写进拒绝行；必须是能照做的一句话）
    :param explicit: 命令行给的路径（给了就是它）
    :param env:     环境变量名
    :param repo_local: 仓库内生成物的相对路径，配上 repo_root 求绝对路径
    :param repo_root: 仓库根；不给则用 `.`
    :param kind:    ``directory`` 或 ``file``
    """
    tried: list[str] = []

    def ok(path: pathlib.Path) -> bool:
        return path.is_dir() if kind == "directory" else path.is_file()

    if explicit:
        candidate = pathlib.Path(explicit).expanduser().resolve()
        tried.append(f"explicit={candidate}")
        if not ok(candidate):
            raise _reject(name, f"命令行给的路径不是{'目录' if kind == 'directory' else '文件'}（{candidate}）",
                          how, tried)
        return candidate

    if env:
        raw = os.environ.get(env, "")
        if raw.strip():
            candidate = pathlib.Path(raw).expanduser().resolve()
            tried.append(f"{env}={candidate}")
            if not ok(candidate):
                raise _reject(name, f"环境变量指到的不是{'目录' if kind == 'directory' else '文件'}（{candidate}）",
                              how, tried)
            return candidate
        tried.append(f"{env}=（未设置）")

    if repo_local:
        candidate = (pathlib.Path(repo_root or ".") / repo_local).resolve()
        tried.append(f"repo-local={candidate}")
        if ok(candidate):
            return candidate

    raise _reject(name, "这份外部输入不存在", how, tried)


def require_env(name: str, how: str) -> str:
    """只要一个环境变量的**值**（不是路径）：没设就带码失败。"""
    raw = os.environ.get(name, "")
    if not raw.strip():
        raise _reject(name, "这个环境变量没设", how, [f"{name}=（未设置）"])
    return raw


def require_tool(name: str, how: str, *, explicit=None, env: str | None = None) -> pathlib.Path:
    """一个可执行的 java（或别的原生程序）：显式 → 环境变量 → 抛。**不查 PATH**。

    查 PATH 会把「这台机器上碰巧有一份」当成输入已给——那正是本节要清掉的形态。
    """
    candidate = None
    if explicit:
        candidate = pathlib.Path(explicit).expanduser()
    elif env and os.environ.get(env, "").strip():
        candidate = pathlib.Path(os.environ[env]).expanduser()
    tried = [f"explicit={explicit}", f"{env}=（未设置）" if env else "env=无"]
    if candidate is None:
        raise _reject(name, "没有可执行文件", how, tried)
    resolved = candidate.resolve()
    tried.insert(0, f"explicit={resolved}")
    if not resolved.is_file():
        raise _reject(name, f"那里没有这个文件（{resolved}）", how, tried)
    if not os.access(resolved, os.X_OK):
        raise _reject(name, f"这个文件不可执行（{resolved}）", how, tried)
    return resolved


# ── 自测 ──────────────────────────────────────────────────────────────────────


def _self_test() -> int:
    import tempfile

    problems: list[str] = []

    def expect_missing(label: str, call) -> None:
        try:
            call()
        except MissingInput as failure:
            if CODE not in str(failure):
                problems.append(f"{label}: 拒绝行没有码 —— {failure}")
        else:
            problems.append(f"{label}: 应当抛 MissingInput，实际返回了值")

    with tempfile.TemporaryDirectory() as raw:
        root = pathlib.Path(raw)
        generated = root / "build" / "mojang-inputs" / "libraries"
        generated.mkdir(parents=True)
        explicit_file = root / "libraries.txt"
        explicit_file.write_text("x", encoding="utf-8")

        # 1. 显式优先
        got = resolve("库目录", "示例", explicit=str(generated), env="UNIMUTE_SELFTEST_LIB",
                      repo_local="build/mojang-inputs/libraries", repo_root=root)
        if got != generated.resolve():
            problems.append("显式参数没有优先")
        # 2. 环境变量次之（清掉显式）
        os.environ["UNIMUTE_SELFTEST_LIB"] = str(generated)
        try:
            got = resolve("库目录", "示例", env="UNIMUTE_SELFTEST_LIB", repo_root=root)
            if got != generated.resolve():
                problems.append("环境变量没有被用上")
        finally:
            os.environ.pop("UNIMUTE_SELFTEST_LIB", None)
        # 3. 仓库内生成物（环境变量未设）
        got = resolve("库目录", "示例", env="UNIMUTE_SELFTEST_LIB",
                      repo_local="build/mojang-inputs/libraries", repo_root=root)
        if got != generated.resolve():
            problems.append("仓库内生成物没有被用上")
        # 4. 三档都没有 → 抛（不是返回一个不存在的路径）
        expect_missing("三档都没有", lambda: resolve(
            "库目录", "示例", env="UNIMUTE_SELFTEST_LIB", repo_root=root / "nowhere"))
        # 5. 显式指错（给了文件，要目录）→ 抛，且不回落生成物
        expect_missing("显式指错", lambda: resolve(
            "库目录", "示例", explicit=str(explicit_file), env="UNIMUTE_SELFTEST_LIB",
            repo_local="build/mojang-inputs/libraries", repo_root=root))
        # 6. require_env 未设 → 抛
        expect_missing("环境变量未设", lambda: require_env("UNIMUTE_SELFTEST_ABSENT", "示例"))

    for problem in problems:
        print("INPUTS_SELFTEST_FAILED " + problem)
    if problems:
        print(f"INPUTS_SELFTEST_FAILED n={len(problems)}")
        return 1
    print("INPUTS_SELFTEST ok")
    return 0


if __name__ == "__main__":
    if "--self-test" in sys.argv[1:]:
        sys.exit(_self_test())
    print("用法：python3 tools/shared/inputs.py --self-test", file=sys.stderr)
    sys.exit(2)
