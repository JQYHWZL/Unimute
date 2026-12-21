#!/usr/bin/env python3
"""反证：`host-line.py` 必须把「没连上」与「这一版没有 intermediary」分开。

修前 `head_or_get()` 把两者都写成 `status=-1`，于是任何一次网络失败都会产出
`maven.fabricmc.net 没有这一版的 intermediary（HTTP -1）`——一句关于对端的事实，
而我们根本没问出答案（项目里标过的「查不到不等于不存在」）。

三段判据：
1. 连接一定失败（`127.0.0.1:1` 无人监听）→ `state=unreachable`，reason 里必须带「未验证」；
2. 服务器给出 404（把 `head_or_get` 换成桩）→ `state=absent`，那才是「真的没有」；
3. 校验和取不到时 `sha1.matches` 不许留 `True`（那是「比对通过」，而本次没比）。

    python tools/version-table/host-line_selftest.py     # 退出码 0 = 通过
"""
from __future__ import annotations

import importlib.util
import os
import sys
import tempfile
from pathlib import Path

HERE = os.path.dirname(os.path.abspath(__file__))
TOOL = os.path.join(HERE, "host-line.py")


def load_module():
    spec = importlib.util.spec_from_file_location("host_line_under_test", TOOL)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def main() -> int:
    host_line = load_module()
    failures: list[str] = []
    with tempfile.TemporaryDirectory(prefix="host-line-selftest-") as directory:
        original_maven = host_line.MAVEN
        original_head_or_get = host_line.head_or_get
        try:
            # 1) 连不上：端口 1 上没有服务，连接立刻被拒。
            host_line.MAVEN = "http://127.0.0.1:1/{v}/intermediary-{v}-v2.jar"
            try:
                record = host_line.intermediary("1.20.1", Path(directory), False)
            except Exception as exc:  # 修前这里会先炸在解包上——那也是红，说清楚是哪一步
                failures.append("第一步（连不上）就抛了 %s: %r" % (type(exc).__name__, exc))
                record = {"state": None, "reason": ""}
            if record.get("state") != "unreachable":
                failures.append("连不上时 state 是 %r，应为 'unreachable'（修前是 'absent'）"
                                % record["state"])
            if "未验证" not in record.get("reason", ""):
                failures.append("连不上时的 reason 必须说「未验证」，实际：%r" % record.get("reason"))
            if "没有这一版" in record.get("reason", ""):
                failures.append("连不上时不许断言「没有这一版」：%r" % record.get("reason"))

            # 2) 服务器明确说没有：这才能记 absent。
            host_line.MAVEN = original_maven
            host_line.head_or_get = lambda url, timeout=60: (404, b"", None)
            try:
                absent = host_line.intermediary("1.20.1", Path(directory), False)
            except Exception as exc:
                failures.append("第二步（404）抛了 %s: %r" % (type(exc).__name__, exc))
                absent = {"state": None, "reason": ""}
            if absent.get("state") != "absent":
                failures.append("404 时 state 是 %r，应为 'absent'" % absent["state"])
            if "没有这一版" not in absent.get("reason", ""):
                failures.append("404 的 reason 应说「没有这一版」：%r" % absent.get("reason"))

            # 3) 校验和取不到：matches 不许是 True。
            def body_ok_sha1_down(url, timeout=60):
                if url.endswith(".sha1"):
                    return -1, b"", "URLError: sha1 取不到（用例构造）"
                return 200, b"fake-jar-bytes", None

            host_line.head_or_get = body_ok_sha1_down
            try:
                partial = host_line.intermediary("1.20.1", Path(directory), False)
            except Exception as exc:
                failures.append("第三步（校验和缺失）抛了 %s: %r" % (type(exc).__name__, exc))
                partial = {}
            if partial.get("state") != "present":
                failures.append("jar 主体取到了，state 应为 'present'：%r" % partial.get("state"))
            if partial.get("sha1.matches"):
                failures.append("校验和没取到时 matches 不许为 True（那是「比对通过」）：%r"
                                % partial.get("sha1.matches"))
            if "未验证" not in str(partial.get("sha1.unverified", "")) and "没有做校验和比对" not in str(
                    partial.get("sha1.unverified", "")):
                failures.append("校验和没取到时要留下 unverified 说明：%r" % partial.get("sha1.unverified"))
        finally:
            host_line.MAVEN = original_maven
            host_line.head_or_get = original_head_or_get

    if failures:
        print("反证失败（%d 条）：" % len(failures))
        for failure in failures:
            print("  - " + failure)
        return 1
    print("host-line 反证通过：连不上 / 404 / 校验和缺失 三种形态分开")
    return 0


if __name__ == "__main__":
    sys.exit(main())
