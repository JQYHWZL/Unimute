#!/usr/bin/env python3
"""绝对路径闸：产品代码里不许出现盘符、POSIX 绝对路径，或拿 user.home/user.dir 拼开发机目录；
脚本里的绝对路径必须能被同名环境变量覆盖。

为什么要有它
------------
「写绝对路径」不是风格问题，是**发行件在别人机器上必然崩**的根因族：`C:\\...` 在自己机器上永远存在，
在别人机器上是空指针；`~/.capy/work/...` 是开发机的工具目录，玩家机器上凭空造一格；
而从工作目录向上找 `contracts/` 更是把「进程的 cwd 就是仓库根」当成了前提。

同一个坑有两种落地方式，都必须拦：
  1. **写成字面量**：`Path.of("D:/Minecraft/meta")`、`List.of("/usr/bin/open", ...)`；
  2. **从环境拼出来**：`Path.of(System.getProperty("user.home"), ".capy", "work", ...)`——
     它看起来「可移植」，但拼进去的那几段是开发机的目录结构，一样是硬编码。
  反过来，`Path.of(System.getProperty("user.home"), ".unimute", "cache", ...)` 是**合法**形态：
  用户目录下属于我们自己的那一格。判据是「拼进去的段是不是开发机独有的」，因此这一档只报
  `.capy` / `host-jar` / `Minecraft` / `src/main` 这类段，不报 `~/.unimute`。

判据（产品代码 = `src/main/java/**`；注释与 javadoc 不算——那里出现机器路径是**证据**，不是依赖）
------------------------------------------------------------------------------------------------
- ERROR 1：字符串字面量里出现 `[盘符]:` 形式的路径前缀（`C:/`、`D:\\`）；
- ERROR 2：字符串字面量里出现 POSIX 绝对路径前缀（`/c/`、`/home/`、`/Users/`、`/tmp/`、`/usr/`、
  `/opt/`、`/var/`、`/root/`、`/mnt/`）；
- ERROR 3：代码里用 `user.home` / `user.dir` 拼开发机目录（见上）；
- WARN：代码里出现「仓库相对」的数据路径（`contracts/`、`rules/`、`libs/`、`schema/`、`preflight/`）——
  这些本身合法（必须由 `dev.unimute.paths.ShippedData` / `RepositoryRoot` 解析），列出来是为了让清单不过期。

脚本（`scripts/**`、`tools/**`）另有一条判据：**绝对路径必须能被同名环境变量覆盖**，
即可机判的 `${名字:-默认值}` 形态。历史债登记在 baseline 里，闸门只报**新增**的——
一次把几十处旧债变成红线，结果一定是有人把闸关掉，而不是有人去改那几十处。

判之前先按语言把**注释与文档串**抹成空格（行号不变）：`#` 注释（shell / python / powershell，
只认行首或空白之后的 `#`，`${VAR#prefix}` 是参数展开不是注释）、python 的三引号文档串、
powershell 的 `<# … #>`、JS 的 `//` 与 `/* … */`。这些位置写机器路径是**说明与证据**
（「此前是 D:/…」「POSIX 形态举例」），算进红只会逼人去加白名单或删证据。
**反向要求同样硬**：代码里的绝对路径一条都不许漏，`tests/check-no-hardcoded-paths-test.sh`
里有反例钉着（python 文档串放行、同一份文件里的 `LIB = "D:/…"` 必须红）。

白名单
------
`scripts/guards/no-hardcoded-paths.allowlist.json`：每条 `{file, reason}`。理由必须写清
「为什么这一处不能改」，而不是「暂时先放过去」。白名单只按文件，不按行——按行会在下一次编辑后静默失效。

用法
----
    python scripts/guards/check-no-hardcoded-paths.py                 # 默认扫 src/main/java
    python scripts/guards/check-no-hardcoded-paths.py <根> [<根>…]    # 自测用它指向临时目录
    python scripts/guards/check-no-hardcoded-paths.py --no-allowlist  # 忽略白名单（自测反例用）
    python scripts/guards/check-no-hardcoded-paths.py --write-scripts-baseline  # 重算脚本历史债清单

退出码：0 干净；1 命中；2 环境错（根不存在、白名单读不出来）。
"""

import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ALLOWLIST = os.path.join(HERE, "no-hardcoded-paths.allowlist.json")
BASELINE = os.path.join(HERE, "no-hardcoded-paths.scripts-baseline.txt")

DRIVE = re.compile(r"(?<![A-Za-z0-9_)\]])[A-Za-z]:[\\/]")
POSIX = re.compile(r"(?<![\w./-])/(?:c|home|Users|tmp|usr|opt|var|root|mnt)(?:/|\b)")
ENV_HOME = re.compile(r"System\.getProperty\(\s*\"(?:user\.home|user\.dir)\"")
PATH_BUILDER = re.compile(r"Path\.of\(|Paths\.get\(|new\s+File\(")
REPO_RELATIVE = re.compile(r"\"(?:contracts|rules|libs|schema|preflight)/")

# 开发机独有的目录段：用户目录下属于自己的一格（~/.unimute、~/.minecraft）是合法形态，
# 拼进这些段就是「把某一台机器的目录结构写进了产品」。
DEV_OWNED = re.compile(r"\.capy|Minecraft|/work/|src/main")

SCRIPT_ROOTS = ["scripts", "tools"]
SCRIPT_SUFFIXES = (".sh", ".py", ".ps1", ".bat", ".cmd", ".mjs")
OVERRIDABLE = re.compile(r"\$\{[A-Za-z_][A-Za-z0-9_]*:-")
SCRIPT_ABS = re.compile(r"(?<![A-Za-z0-9_)\]])[A-Za-z]:[\\/]|(?<![\w./-])/(?:c|home|Users|usr|opt|var|root|mnt)(?:/|\b)")


def strip_to_code(source):
    """把注释抹成空格、保留字符串字面量原文，返回 [(行号, 代码原文, 整行原文)]。

    只做闸门需要的那一点词法：注释（`//`、`/* */`）、字符串（含 `\\"` 转义）、字符字面量。
    注释被抹成空格而不是删掉，行号才对得上——一条报错指错行，比不报还坏。
    """
    out = []
    i = 0
    line = 1
    n = len(source)
    code_line = []
    text_line = []

    def flush():
        if code_line:
            out.append((line, "".join(code_line), "".join(text_line)))

    while i < n:
        ch = source[i]
        if ch == "\n":
            flush()
            code_line, text_line = [], []
            line += 1
            i += 1
            continue
        if ch == "/" and i + 1 < n and source[i + 1] == "/":
            while i < n and source[i] != "\n":
                code_line.append(" ")
                text_line.append(source[i])
                i += 1
            continue
        if ch == "/" and i + 1 < n and source[i + 1] == "*":
            while i < n and not (source[i] == "*" and i + 1 < n and source[i + 1] == "/"):
                if source[i] == "\n":
                    flush()
                    code_line, text_line = [], []
                    line += 1
                else:
                    code_line.append(" ")
                    text_line.append(source[i])
                i += 1
            i = min(i + 2, n)
            continue
        if ch in "\"'":
            quote = ch
            code_line.append(ch)
            text_line.append(ch)
            i += 1
            while i < n:
                current = source[i]
                if current == "\\" and i + 1 < n:
                    code_line.append(current)
                    code_line.append(source[i + 1])
                    text_line.append(current)
                    text_line.append(source[i + 1])
                    i += 2
                    continue
                code_line.append(current)
                text_line.append(current)
                if current == quote:
                    i += 1
                    break
                if current == "\n":
                    line += 1
                    code_line = [current]
                    text_line = [current]
                i += 1
            continue
        code_line.append(ch)
        text_line.append(ch)
        i += 1
    flush()
    return out


def string_bodies(code_line):
    """一行代码里的字符串字面量（含定界符，便于报错时原样贴出）。"""
    return re.findall(r'"(?:[^"\\]|\\.)*"', code_line)


# ---------------------------------------------------------------- 脚本：注释与文档串
# 判据之前先把「不是可执行路径」的部分抹成空格（行号保持不变）：
#   * `#` 注释（shell / python / powershell）；shell 里只认「行首或空白之后」的 `#`——
#     `${VAR#prefix}` 是参数展开，不是注释；
#   * python 的三引号文档串（模块/类/函数头那段说明），以及 powershell 的 `<# … #>` 块；
#   * JS 的 `//` 与 `/* … */`。
# 为什么必须区分：这些位置写机器路径是**说明与证据**（「此前是 D:/…」「POSIX 形态举例」），
# 把它们算进红，人只会去做两件事之一——加白名单关掉整条规则，或者删掉证据。两种都更糟。
# 反向要求同样硬：**代码里的**绝对路径一条都不许因此漏掉，
# `tests/check-no-hardcoded-paths-test.sh` 里有专门的反例钉这一条（写死在代码里必须红）。
DOCSTRING_SUFFIXES = (".py",)
HASH_COMMENT_SUFFIXES = (".sh", ".bash", ".bat", ".cmd", ".ps1")
SLASH_COMMENT_SUFFIXES = (".mjs", ".js")

_PY_TRIPLE = ('"""', "'''")


def script_code_lines(name, text):
    """按语言抹掉注释与文档串，返回与原文行号一一对应的代码行。"""
    if name.endswith(DOCSTRING_SUFFIXES):
        return _strip_python(text)
    if name.endswith(SLASH_COMMENT_SUFFIXES):
        return _strip_slash(text)
    if name.endswith(HASH_COMMENT_SUFFIXES):
        return _strip_hash(text)
    return text.split("\n")


def _strip_hash(text):
    """`#` 注释（shell 类）与 powershell 的 `<# … #>` 块。`${VAR#x}` 保持原样。"""
    out, in_block = [], False
    for line in text.split("\n"):
        chars, index, n = list(line), 0, len(line)
        while index < n:
            if in_block:
                if line.startswith("#>", index):
                    in_block = False
                    chars[index] = chars[index + 1] = " "
                    index += 2
                    continue
                chars[index] = " "
                index += 1
                continue
            if line.startswith("<#", index):
                in_block = True
                chars[index] = chars[index + 1] = " "
                index += 2
                continue
            if line[index] == "#" and (index == 0 or line[index - 1] in " \t;&|("):
                for rest in range(index, n):
                    chars[rest] = " "
                break
            index += 1
        out.append("".join(chars))
    return out


def _strip_slash(text):
    """`//` 与 `/* … */` 注释（JS）。行号保持不变。"""
    out, in_block = [], False
    for line in text.split("\n"):
        chars, index, n = list(line), 0, len(line)
        while index < n:
            if in_block:
                if line.startswith("*/", index):
                    in_block = False
                    chars[index] = chars[index + 1] = " "
                    index += 2
                else:
                    chars[index] = " "
                    index += 1
                continue
            if line.startswith("/*", index):
                in_block = True
                chars[index] = chars[index + 1] = " "
                index += 2
                continue
            if line.startswith("//", index):
                for rest in range(index, n):
                    chars[rest] = " "
                break
            index += 1
        out.append("".join(chars))
    return out


def _strip_python(text):
    """`#` 注释 + 三引号文档串（python），**逐行**处理所以行号天然对齐。

    普通（单行）字符串原样保留：代码里的 `Path.of("D:/…")` 就在普通字符串里，抹掉它等于关掉判据。
    只抹三引号串（那是文档）与 `#` 注释；字符串里的 `#` 不算注释。
    """
    out = []
    triple = None
    for line in text.split("\n"):
        chars = list(line)
        index, n = 0, len(chars)
        while index < n:
            if triple is not None:
                close = line.find(triple, index)
                if close < 0:
                    for rest in range(index, n):
                        chars[rest] = " "
                    index = n
                else:
                    for rest in range(index, close + 3):
                        chars[rest] = " "
                    index = close + 3
                    triple = None
                continue
            if line.startswith(_PY_TRIPLE[0], index) or line.startswith(_PY_TRIPLE[1], index):
                triple = line[index:index + 3]
                for rest in range(index, min(index + 3, n)):
                    chars[rest] = " "
                index += 3
                continue
            if line[index] == "#":
                for rest in range(index, n):
                    chars[rest] = " "
                break
            if line[index] in "\"'":
                quote = line[index]
                index += 1
                while index < n:
                    if line[index] == "\\":
                        index += 2
                        continue
                    if line[index] == quote:
                        index += 1
                        break
                    index += 1
                continue
            index += 1
        out.append("".join(chars))
    return out


def scan_scripts():
    """脚本里的绝对路径：允许存在，但必须能被同名环境变量覆盖（`${VAR:-默认值}`）。"""
    baseline = set()
    if os.path.isfile(BASELINE):
        with open(BASELINE, "r", encoding="utf-8") as fh:
            for line in fh:
                line = line.strip()
                if line and not line.startswith("#"):
                    baseline.add(line)
    hits = []
    for root in SCRIPT_ROOTS:
        if not os.path.isdir(root):
            continue
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if d not in ("build", ".gradle", "node_modules")]
            # 自测夹具里**必须**出现违规形态（否则这条闸没法自证），且它们不是可执行的流程脚本：
            # 把它们算进历史债会让 baseline 变成「闸门放过自己写坏的例子」。
            if os.path.relpath(dirpath).replace("\\", "/").endswith("scripts/guards/tests"):
                continue
            for name in sorted(filenames):
                if not name.endswith(SCRIPT_SUFFIXES):
                    continue
                path = os.path.join(dirpath, name)
                rel = os.path.relpath(path).replace("\\", "/")
                try:
                    with open(path, "r", encoding="utf-8", errors="replace") as fh:
                        lines = fh.readlines()
                except OSError:
                    continue
                # 判据看**代码行**（注释与文档串已按语言抹掉），报错行仍打原文，便于人核对。
                code_lines = script_code_lines(name, "".join(lines))
                for number, line in enumerate(lines, 1):
                    code = code_lines[number - 1] if number - 1 < len(code_lines) else ""
                    if not SCRIPT_ABS.search(code) or OVERRIDABLE.search(code):
                        continue
                    hits.append(("%s:%d" % (rel, number), rel, number, line.strip()[:200]))
    new = [hit for hit in hits if hit[0] not in baseline]
    return hits, new


def main(argv):
    use_allowlist = "--no-allowlist" not in argv
    write_baseline = "--write-scripts-baseline" in argv

    if write_baseline:
        hits, _ = scan_scripts()
        with open(BASELINE, "w", encoding="utf-8", newline="\n") as fh:
            fh.write("# 脚本里「绝对路径且没有 ${VAR:-…} 覆盖」的历史清单（新加的会被闸门拦下）。\n")
            for hit in sorted(hits):
                fh.write(hit[0] + "\n")
        print("PATH_HARDCODE scripts-baseline written entries=%d" % len(hits))
        return 0

    roots = [a for a in argv if not a.startswith("--")]
    if not roots:
        roots = [os.path.join(HERE, "..", "..", "src", "main", "java")]

    allowed = {}
    if use_allowlist:
        if not os.path.isfile(ALLOWLIST):
            print("PATH_HARDCODE usage-error 白名单不存在（%s）：缺了它闸门会误报，先补文件" % ALLOWLIST,
                  file=sys.stderr)
            return 2
        try:
            with open(ALLOWLIST, "r", encoding="utf-8") as fh:
                document = json.load(fh)
        except (OSError, ValueError) as broken:
            print("PATH_HARDCODE usage-error 白名单读不出来（%s）：%s" % (ALLOWLIST, broken), file=sys.stderr)
            return 2
        for entry in document.get("entries", []):
            allowed[entry["file"].replace("\\", "/")] = entry.get("reason", "")

    errors = []
    warnings = []
    scoped = []
    files = 0
    literals = 0
    for root in roots:
        if not os.path.exists(root):
            print("PATH_HARDCODE usage-error 根不存在（%s）" % root, file=sys.stderr)
            return 2
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if d not in ("build", ".gradle", "retired")]
            for name in sorted(filenames):
                if not name.endswith(".java"):
                    continue
                path = os.path.join(dirpath, name)
                files += 1
                rel = os.path.relpath(path).replace("\\", "/")
                try:
                    with open(path, "r", encoding="utf-8", errors="replace") as fh:
                        source = fh.read()
                except OSError as unreadable:
                    print("PATH_HARDCODE usage-error 读不出来 %s（%s）" % (path, unreadable), file=sys.stderr)
                    return 2
                for number, code, text in strip_to_code(source):
                    bodies = string_bodies(code)
                    literals += len(bodies)
                    hits = []
                    for body in bodies:
                        if DRIVE.search(body):
                            hits.append("盘符字面量")
                        elif POSIX.search(body):
                            hits.append("POSIX 绝对路径字面量")
                    if not hits and ENV_HOME.search(code) and PATH_BUILDER.search(code):
                        if DEV_OWNED.search(code):
                            hits.append("user.home/user.dir 拼开发机目录")
                        else:
                            scoped.append((rel, number, text.strip()[:200]))
                    if hits:
                        errors.append((rel, number, "+".join(dict.fromkeys(hits)), text.strip()[:200]))
                    elif REPO_RELATIVE.search(code):
                        warnings.append((rel, number, text.strip()[:200]))

    script_hits, script_new = scan_scripts()
    blockers = [e for e in errors if e[0] not in allowed]
    excused = [e for e in errors if e[0] in allowed]

    for rel, number, why, text in blockers:
        print("%s:%d: [%s] %s" % (rel, number, why, text))
    for key, rel, number, text in script_new:
        print("%s:%d: [脚本绝对路径不可覆盖] %s" % (rel, number, text))
    for rel, number, text in warnings:
        print("PATH_HARDCODE warn repo-relative %s:%d: %s" % (rel, number, text))
    for rel, number, text in scoped:
        print("PATH_HARDCODE ok user-scoped %s:%d: %s" % (rel, number, text))

    print("PATH_HARDCODE scope=product files=%d literals=%d errors=%d excused=%d warn=%d user-scoped=%d"
          % (files, literals, len(blockers), len(excused), len(warnings), len(scoped)))
    print("PATH_HARDCODE scope=scripts absolute=%d baseline=%d new=%d"
          % (len(script_hits), len(script_hits) - len(script_new), len(script_new)))

    if blockers:
        print("PATH_HARDCODE fail：产品代码里不许出现盘符、POSIX 绝对路径，或 user.home 拼开发机目录。"
              "路径只能来自参数、gameDir、类路径资源（dev.unimute.paths.ShippedData / RepositoryRoot）"
              "或临时目录；确实无法消除的，写进 %s 并写明理由。"
              % os.path.relpath(ALLOWLIST).replace("\\", "/"))
        return 1
    if script_new:
        print("PATH_HARDCODE fail：脚本里的绝对路径必须能被同名环境变量覆盖（写成 ${名字:-默认值}）；"
              "历史债登记在 %s。" % os.path.relpath(BASELINE).replace("\\", "/"))
        return 1
    print("PATH_HARDCODE ok")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
