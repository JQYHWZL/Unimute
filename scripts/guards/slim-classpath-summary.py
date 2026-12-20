#!/usr/bin/env python3
"""把「含 jar」与「不含 jar」两次 JUnit 结果并成一张对照表。

判据只有三条，都是为了让两张表可比：

1. **按用例名对齐**，不按条数：条数相同但红的用例换了位置，是两条不同的结论；
2. **四种迁移都列出来**：绿→红（被环境遮住的缺陷）、红→绿（剔除才暴露的怪形态）、绿→绿、红→红；
3. **分母写清**：两次各自跑了多少条、跳过多少条，缺一边就写「未取到」，不许用一边的条数顶两边的。

用法：
  python scripts/guards/slim-classpath-summary.py --with build/test-results/test \
      --without build/test-results-slim/test --out reports/slim-classpath.md --json slim.json
退出码：0 产出了对照表 / 2 用法错 / 3 有一边的结果读不到（**不静默跳过**）。
"""
import argparse
import glob
import json
import os
import sys
import xml.etree.ElementTree as ElementTree


def read_results(directory):
    """{用例全名: ok|failed|skipped}。读不到任何一份 XML 就报错——「没跑」与「全绿」必须分开。"""
    results = {}
    files = sorted(glob.glob(os.path.join(directory, "**", "TEST-*.xml"), recursive=True))
    if not files:
        return None
    for path in files:
        try:
            tree = ElementTree.parse(path)
        except ElementTree.ParseError:
            continue
        for case in tree.getroot().iter("testcase"):
            name = "%s.%s" % (case.get("classname") or "?", case.get("name") or "?")
            if case.find("failure") is not None or case.find("error") is not None:
                results[name] = "failed"
            elif case.find("skipped") is not None:
                results[name] = "skipped"
            else:
                results[name] = "ok"
    return results


def count(results):
    if results is None:
        return {"total": None, "ok": None, "failed": None, "skipped": None}
    return {
        "total": len(results),
        "ok": sum(1 for value in results.values() if value == "ok"),
        "failed": sum(1 for value in results.values() if value == "failed"),
        "skipped": sum(1 for value in results.values() if value == "skipped"),
    }


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("--with", dest="with_jar", required=True)
    parser.add_argument("--without", dest="without_jar", required=True)
    parser.add_argument("--out")
    parser.add_argument("--json")
    parser.add_argument("--suite", default="")
    parser.add_argument("--stripped", type=int, default=None,
                        help="这一轮实际剔掉的 jar 件数（init script 的 SLIM_CLASSPATH removed=）")
    args = parser.parse_args(argv)

    with_jar = read_results(args.with_jar)
    without_jar = read_results(args.without_jar)
    if with_jar is None or without_jar is None:
        missing = args.with_jar if with_jar is None else args.without_jar
        print("SLIM_SUMMARY_FAILED kind=results-missing dir=%s（没跑起来 ≠ 全绿）" % missing)
        return 3

    names = sorted(set(with_jar) | set(without_jar))
    rows = []
    for name in names:
        left = with_jar.get(name, "absent")
        right = without_jar.get(name, "absent")
        if left == right:
            kind = "same"
        elif left == "ok" and right == "failed":
            kind = "masked-by-jar"
        elif left == "failed" and right == "ok":
            kind = "only-fails-with-jar"
        elif right == "absent":
            # 不含 jar 那次**这条用例根本没跑**（典型：JUnit 引擎在初始化阶段就 NoClassDefFoundError，
            # 整批用例一条都没起来）。它不是绿、也不是红，必须单独一栏——否则「0 条被遮住」会被读成
            # 「这里没有靠 classpath 兜底的地方」，而真相是这一轮压根没测到。
            kind = "absent-without"
        elif left == "absent":
            kind = "absent-with"
        else:
            kind = "changed"
        rows.append({"test": name, "withJar": left, "withoutJar": right, "kind": kind})

    payload = {
        "suite": args.suite,
        "stripped": args.stripped,
        "withJar": count(with_jar),
        "withoutJar": count(without_jar),
        "rows": rows,
        "maskedByJar": [row["test"] for row in rows if row["kind"] == "masked-by-jar"],
        "absentWithoutJar": [row["test"] for row in rows if row["kind"] == "absent-without"],
    }

    lines = ["## 含 jar / 不含 jar 两组读数", ""]
    if args.suite:
        lines += ["- 跑的范围：`%s`" % args.suite, ""]
    if args.stripped is not None:
        note = ("（0 件 = 这次「不含 jar 的读数」与含 jar 那次是**同一个 classpath**，两组相同不构成结论）"
                if args.stripped == 0 else "")
        lines += ["- 本轮剔除件数：**%d**%s" % (args.stripped, note), ""]
    lines += [
        "| 口径 | 含 jar | 不含 jar |",
        "| --- | --- | --- |",
        "| 用例数 | %s | %s |" % (payload["withJar"]["total"], payload["withoutJar"]["total"]),
        "| 绿 | %s | %s |" % (payload["withJar"]["ok"], payload["withoutJar"]["ok"]),
        "| 红 | %s | %s |" % (payload["withJar"]["failed"], payload["withoutJar"]["failed"]),
        "| 跳过 | %s | %s |" % (payload["withJar"]["skipped"], payload["withoutJar"]["skipped"]),
        "",
    ]
    masked = payload["maskedByJar"]
    absent = [row["test"] for row in rows if row["kind"] == "absent-without"]
    lines += ["### 被环境遮住的用例（含 jar 绿 → 不含 jar 红）：%d 条" % len(masked), ""]
    if masked:
        lines += ["| 用例 |", "| --- |"]
        lines += ["| `%s` |" % name for name in masked]
    elif absent:
        lines += ["（0 条绿→红；但**不含 jar 那次有 %d 条用例根本没跑起来**，所以这一轮不构成"
                  "「没有靠 classpath 兜底」的结论——见下表。）" % len(absent)]
    else:
        lines += ["（0 条：这一轮剔除没有改变任何用例的结论——那本身也是一条结论，说明这段时间没有靠 classpath 兜底的地方。）"]
    lines += [""]
    moved = [row for row in rows if row["kind"] not in ("same", "masked-by-jar")]
    if moved:
        lines += ["### 其它迁移", "", "| 用例 | 含 jar | 不含 jar | 形态 |", "| --- | --- | --- | --- |"]
        lines += ["| `%s` | %s | %s | %s |" % (row["test"], row["withJar"], row["withoutJar"], row["kind"])
                  for row in moved]
        lines += [""]

    body = "\n".join(lines)
    if args.out:
        os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
        with open(args.out, "w", encoding="utf-8") as handle:
            handle.write(body + "\n")
    if args.json:
        os.makedirs(os.path.dirname(os.path.abspath(args.json)), exist_ok=True)
        with open(args.json, "w", encoding="utf-8") as handle:
            json.dump(payload, handle, ensure_ascii=False, indent=1)
    print(body)
    print("SLIM_SUMMARY with=%s without=%s masked=%d absent_without=%d"
          % (payload["withJar"]["total"], payload["withoutJar"]["total"], len(masked), len(absent)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
