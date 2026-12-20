#!/usr/bin/env python3
"""把一次 `gradle test` 的失败用例打成一列稳定文本（`启用类#用例名`），供「摘除前后」精确比对。

用法：
    python3 scripts/collect-test-failures.py build/test-results/test > build/failures.txt

为什么要这个而不是从日志里 grep：
  · 日志里的行是 `ClassName > method(Path) FAILED`，类名不带包名、参数类型会被截断，同一个简单类名
    在不同包里会撞在一起——用那种键做集合差分，会把「新增失败」和「旧失败」判成同一条；
  · JUnit XML 里 `classname` 是全限定名、`name` 带参数类型，是这次真的跑过的那一条。

退出码：0 = 读到了结果（无论有没有失败）；3 = 一个 XML 都没有（这一发**没跑**，不是「零失败」）。
把「没跑」和「零失败」分开是硬要求：这两者在上一次事故里长得一模一样（classpath 写错，13 件全 exit=1）。
"""

import glob
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    directory = sys.argv[1] if len(sys.argv) > 1 else "build/test-results/test"
    files = sorted(glob.glob(directory + "/TEST-*.xml"))
    if not files:
        print(f"COLLECT_FAILURES_EMPTY dir={directory} xml=0 —— 这一发没跑，不是零失败", file=sys.stderr)
        return 3
    failures = []
    total = 0
    for path in files:
        try:
            tree = ET.parse(path)
        except ET.ParseError as broken:
            print(f"COLLECT_FAILURES_UNREADABLE file={path} reason={broken}", file=sys.stderr)
            return 3
        for case in tree.iter("testcase"):
            total += 1
            failed = case.find("failure") is not None or case.find("error") is not None
            if failed:
                failures.append(f"{case.get('classname')}#{case.get('name')}")
    for line in sorted(set(failures)):
        print(line)
    print(f"COLLECT_FAILURES xml={len(files)} cases={total} failed={len(set(failures))}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
