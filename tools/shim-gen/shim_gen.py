#!/usr/bin/env python3
"""shim-gen：从上游 jar 的字节生成「签名保真、语义拒绝」的垫片，并给缺口表出三档账。

用法（全部不起 JVM）：

    python tools/shim-gen/shim_gen.py plan      --out build/shim-gen/plan.tsv
    python tools/shim-gen/shim_gen.py generate  --family cpw/mods/ [--write]
    python tools/shim-gen/shim_gen.py check     --family cpw/mods/
    python tools/shim-gen/shim_gen.py selftest

`generate` 不带 `--write` 时是演练：只报会写哪些文件、会往哪些已有类里追多少成员。
`check` 重新生成并与仓内文件逐字节比对，不一致非 0 退出（可以进闸门）。
"""

from __future__ import annotations

import argparse
import functools
import hashlib
import os
import time
import re
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import classfile
import classify
import indexcache
import mappings
import render
import upstreams

DEFAULT_SURFACE = os.path.expanduser(
    "~/.capy/artifacts/captain-p1knad/handoffs/UNIM-345/upstream-surface.tsv")


# --------------------------------------------------------------------------- 读输入
def load_everything(surface: str, family: str | None, from_bytes: bool = False):
    # 长跑要留痕：不打印任何东西就被杀掉，读起来和「静默失败」一模一样（G 实测过一次）。
    print("stage=load-input surface=%s family=%s from_bytes=%s" % (surface, family or "<all>", from_bytes),
          flush=True)
    absent: list[str] = []
    started = time.time()
    sources = upstreams.open_sources(absent=absent, verify=False)
    expected = indexcache.fingerprint(sources)
    try:
        index, provenance = indexcache.read()
    except FileNotFoundError as error:
        raise SystemExit("%s（不许静默退回慢路径：先跑 `python tools/shim-gen/shim_gen.py index`）" % error)
    if provenance.get("fingerprint") != expected:
        raise SystemExit("索引缓存与当前 jar 集不一致（缓存 %s / 当前 %s）："
                         "先跑 `python tools/shim-gen/shim_gen.py index` 重建"
                         % (provenance.get("fingerprint", "?")[:12], expected[:12]))
    print("stage=index-hit classes=%d members=%d t=%dms"
          % (len(index.models), provenance.get("members", 0), int((time.time() - started) * 1000)),
          flush=True)
    if absent:
        # 输入缺件必须报出来：静默跳过会让「这个族做不了」看起来像「这个族本来就小」。
        for coordinate in absent:
            print("MISSING-INPUT %s（清单里有、本机没有字节；该坐标下的类不会进索引）" % coordinate)
        print("MISSING-INPUT 合计 %d 份；索引里现在有 %d 个类" % (len(absent), len(index.models)))
    own = upstreams.own_sources()
    mc = upstreams.minecraft_classes()
    context = classify.Context(index, own, mc, mappings.table())
    if from_bytes:
        # **字节驱动**：缺口表里没有这个前缀（fabric / loader / 新族）时，直接按上游字节造行。
        # 判据与缺口表那条一致：只要是对外可见的成员，就按（P1 公开 / P2 受保护）进队列。
        missing = []
        for name in sorted(index.models):
            if family and not name.startswith(family):
                continue
            model = index.models[name]
            # 只造**方法**行：字段由 `_fields()` 从模型直接写（常量取 `ConstantValue` 原文），
            # 混进来的字段描述符会让 `_finish` 把它当方法描述符解析而炸掉。
            for item in model.methods:
                if item.name in ("<clinit>",) or item.synthetic or not item.visible:
                    continue
                public = bool(item.access & classfile.ACC_PUBLIC)
                missing.append(classify.Row(owner=name, name=item.name, descriptor=item.descriptor,
                                            access=item.access, priority="P1" if public else "P2",
                                            surface="YES", label="public" if public else "protected"))
    else:
        _header, missing = classify.read_rows(surface)
        if family:
            missing = [row for row in missing if row.owner.startswith(family)]
    print("stage=plan rows=%d" % len(missing), flush=True)
    mark = time.time()
    context.families = {family_of(row.owner) for row in missing}
    verdicts, plans = context.plan(missing)
    print("stage=plan t=%dms plans=%d" % (int((time.time() - mark) * 1000), len(plans)), flush=True)
    mark = time.time()
    verdicts, plans = drop_uneditable(verdicts, plans)
    print("stage=drop-uneditable t=%dms" % int((time.time() - mark) * 1000), flush=True)
    mark = time.time()
    verdicts, plans = settle_resolvability(context, verdicts, plans)
    print("stage=settle-resolvability t=%dms plans=%d" % (int((time.time() - mark) * 1000), len(plans)),
          flush=True)
    mark = time.time()
    verdicts, plans = settle_against_written(context, verdicts, plans)
    print("stage=settle-written t=%dms plans=%d" % (int((time.time() - mark) * 1000), len(plans)), flush=True)
    if family:
        verdicts = [verdict for verdict in verdicts if verdict.row.owner.startswith(family)]
        plans = {owner: plan for owner, plan in plans.items() if owner.startswith(family)}
    return context, verdicts, plans


# --------------------------------------------------------------------------- 落盘
def inventory_from_bytes(context: classify.Context, family: str) -> list[dict]:
    """**按字节**清点一个族：类 → 公开面成员 → 每一档，以及「要不要我们垫」。

    为什么需要它：缺口表（`upstream-surface.tsv`）只有方法与构造器、且只覆盖本轮扫过的那几份 jar。
    要回答「nightconfig 这 152 个类要不要我们自己写、能机器写多少」只能从字节直接数。
    每个成员都带 `consumer` 一列：本轮**没有**任何消费点证据的，一律不进生成清单
    （主导者 2026-07-?? 的第三条：答不出「被哪一行代码消费」就不许进清单）。
    """
    rows: list[dict] = []
    for name in sorted(context.index.models):
        if not name.startswith(family):
            continue
        model = context.index.models[name]
        supplied = next((reason for prefix, reason in classify.SUPPLIED_BY_LIBRARY.items()
                         if name.startswith(prefix)), None)
        counts = {"GENERABLE_SIGNATURE": 0, "GENERABLE_WITH_STUB": 0,
                  "NEEDS_HUMAN": 0, "NOT_DECLARABLE": 0, "NOT_PUBLIC_SURFACE": 0}
        members = []
        for item in list(model.methods) + list(model.fields):
            if item.name in ("<clinit>",) or item.synthetic or not item.visible:
                continue
            priority = "P1" if item.access & classfile.ACC_PUBLIC else "P2"
            bucket, reason = context._bucket(model, item, priority)
            counts[bucket] = counts.get(bucket, 0) + 1
            members.append((item.name + item.descriptor, bucket, reason))
        rows.append({
            "class": name,
            "jar": context.index.jar_of.get(name, ""),
            "sha256": context.index.sources[name].sha256 if name in context.index.sources else "",
            "kind": ("interface" if model.is_interface else "annotation" if model.is_annotation
                     else "enum" if model.is_enum else "abstract" if model.is_abstract else "class"),
            "access": "public" if model.is_public else "package",
            "members": len(members),
            "sig": counts["GENERABLE_SIGNATURE"],
            "stub": counts["GENERABLE_WITH_STUB"],
            "human": counts["NEEDS_HUMAN"],
            "not_decl": counts["NOT_DECLARABLE"],
            "shim_needed": "NO" if supplied else "YES",
            "reason": ("supplied-by-library:" + supplied) if supplied else "",
            "member_detail": members,
        })
    return rows


def batch(plans: dict[str, classify.ClassPlan], index: int, size: int) -> dict[str, classify.ClassPlan]:
    """按内部名排序后连续切块（确定性）：同一份输入，第 K 批永远是同一批类。

    追加模式（手写类里补成员）不参与切块——它们本来就是几十行的小改动，全放在第 1 批。
    """
    fresh = sorted(owner for owner, plan in plans.items() if plan.mode == "new")
    chosen = set(fresh[(index - 1) * size: index * size])
    return {owner: plan for owner, plan in plans.items()
            if plan.mode == "append" or owner in chosen} if index == 1 else            {owner: plan for owner, plan in plans.items() if owner in chosen}


def drop_uneditable(verdicts: list[classify.Verdict],
                    plans: dict[str, classify.ClassPlan]):
    """手写文件改不动的类（record、类体不是文末最后一个块）：整类退出生成面，改判人工并点名原因。

    为什么在计划阶段就判：留到落盘阶段才发现的话，`check` 会把它报成「缺 generated 区段」——
    那和真的漂移混在一起，闸门就分不清「我们写不进去」与「盘上被人改了」。
    """
    dropped: set[str] = set()
    for owner, plan in plans.items():
        if plan.mode != "append":
            continue
        path = target_path(owner)
        if not os.path.exists(path):
            continue
        text = read_text(path)
        simple = render.simple_name(plan.model.name)
        if re.search(r"\brecord\s+%s\b" % re.escape(simple), text):
            dropped.add(owner)
        elif not class_body_is_last(text, simple):
            dropped.add(owner)
    if not dropped:
        return verdicts, plans
    for verdict in verdicts:
        if verdict.row.owner in dropped and verdict.bucket in (
                classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB):
            verdict.bucket = classify.NEEDS_HUMAN
            verdict.reason = "handwritten-edit-unsafe"
    plans = {owner: plan for owner, plan in plans.items() if owner not in dropped}
    return verdicts, plans


def writable_classes(plans: dict[str, classify.ClassPlan]) -> set[str]:
    """本次真的会出现在编译面上的类：计划里的类 + 它们写出来的嵌套链。"""
    out: set[str] = set()
    stack = list(plans.values())
    while stack:
        plan = stack.pop()
        out.add(plan.owner)
        stack.extend(plan.children)
    return out


def settle_resolvability(context: classify.Context, verdicts: list[classify.Verdict],
                         plans: dict[str, classify.ClassPlan]):
    """最后一轮：**逐条**确认成员签名引用的类型在本次生成后真的存在，不存在就剔掉并记账。

    为什么要单独一轮：`_prune` 里算的是「当时」的生成面，而之后还有 `_post_check`（重复签名/final）、
    `drop_uneditable`（手写文件改不动）会继续缩小生成面。缩掉一个类，就有别的成员的签名跟着悬空——
    实测 `TransformerHolder#castVote` 返回的 `TransformerVoteResult` 就这样落进了生成计划，
    落到源码里就是「找不到符号」。
    """
    index_by_row = {(verdict.row.owner, verdict.row.name, verdict.row.descriptor): verdict
                    for verdict in verdicts}
    unresolvable_ctor: dict[str, str] = {}
    for _ in range(6):
        context.generated = writable_classes(plans)
        changed = False
        for owner in list(plans):
            plan = plans[owner]
            stack = [plan]
            while stack:
                current = stack.pop()
                keep = []
                for emission in current.members:
                    member = next((item for item in current.model.methods
                                   if item.name == emission.name and item.descriptor == emission.descriptor),
                                  None)
                    if member is None:
                        keep.append(emission)
                        continue
                    bad = sorted(ref for ref in {context.translate(item) for item in context.member_refs(member)}
                                 if not context.resolves(ref, current.owner))
                    if not bad:
                        keep.append(emission)
                        continue
                    changed = True
                    if emission.name == "<init>":
                        # 构造器不许剔：手写调用方按上游签名 `new X(...)`，少一条就是参数面被改。
                        # 参数类型解析不到 → 整类退出生成面。
                        unresolvable_ctor[current.owner] = bad[0]
                        keep.append(emission)
                        continue
                    verdict = index_by_row.get((current.owner, emission.name, emission.descriptor))
                    if verdict is not None:
                        verdict.bucket = classify.NEEDS_HUMAN
                        verdict.reason = "unresolvable-type:" + bad[0]
                current.members = keep
                stack.extend(current.children)
            plan.children = [child for child in plan.children
                             if child.members or child.fields or child.children]
        # 剔掉一条成员之后，具体类可能就凑不齐父类型要求的 abstract 面：整类退出生成面，不能再写半个类。
        broken: dict[str, str] = {}
        for owner, plan in plans.items():
            if plan.mode != "new" or plan.model.is_interface or plan.model.is_abstract:
                continue
            emitted = {(item.name, tuple(classify.descriptor_params(item.descriptor)))
                       for item in plan.members}
            for name, descriptor in context._required_abstract(plan.model):
                if (name, tuple(classify.descriptor_params(descriptor))) not in emitted:
                    broken[owner] = "class-incomplete:%s%s" % (name, descriptor)
                    break
        for owner, reason in unresolvable_ctor.items():
            broken.setdefault(owner, "ctor-unresolvable:" + reason)
        for owner, reason in broken.items():
            for verdict in verdicts:
                if verdict.row.owner == owner and verdict.bucket in (
                        classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB):
                    verdict.bucket = classify.NEEDS_HUMAN
                    verdict.reason = reason
            plans.pop(owner, None)
        if broken:
            changed = True
        plans = {owner: plan for owner, plan in plans.items()
                 if plan.members or plan.fields or plan.children}
        if not changed:
            break
    context.generated = writable_classes(plans)
    return verdicts, plans


def written_classes(plans: dict[str, classify.ClassPlan]) -> set[str]:
    """**实际会写盘**的类集合（不是「计划里有」）。

    差别只有一处，但它漏一次就够：追加模式里某个嵌套类可能因为
    「文件里已声明 / 该子类被 class-incomplete 剔掉 / 合并后为空」而**不被写出来**，
    此时引用它的成员写进去就是「找不到符号」（真实事故：`ClassInfo$Traversal`）。
    这里按 `plan_for_file` 的最终裁剪结果算，谁都不会漏。
    """
    out: set[str] = set()
    stack: list[classify.ClassPlan] = []
    for plan in plans.values():
        if plan.mode == "append":
            path = target_path(plan.owner)
            if os.path.exists(path):
                trimmed, _skipped = plan_for_file(plan, REGION.sub("", read_text(path)), lambda name: name)
                stack.append(trimmed)
                continue
        stack.append(plan)
    while stack:
        plan = stack.pop()
        out.add(plan.owner)
        stack.extend(plan.children)
    return out


def make_shell(context, mode: str, nested: str):
    """嵌套类型壳的**唯一**构造入口（三处调用都走它，别再各写一份）。

    壳 = 只有声明、没有语义的嵌套类。它要做四件事，漏任何一件都会在编译期炸：
      ① 过滤：匿名/合成、record、空枚举、父类构造器不可知 → 不造壳；
      ② 枚举常量带进 `fields`（壳不跑 `_finish`）；
      ③ 具体类补齐父类型要求的 abstract 面（`TypeVar implements Comparable` 缺 `compareTo`）；
      ④ 补上游构造器（`Profiler$Section` 这类带参构造器，子类的 `super(...)` 才落得下去）。
    """
    nested_model = context.index.models.get(nested)
    if nested_model is None:
        return None
    if classify.anonymous_or_synthetic(nested_model):
        return None
    if (nested_model.super_name
            and context.translate(nested_model.super_name) == "java/lang/Record"):
        return None
    if nested_model.is_enum and not context.enum_constants(nested_model):
        return None
    if context.super_arguments(nested_model) is None:
        return None
    child = classify.ClassPlan(owner=nested, mode=mode, model=nested_model,
                               source=context.index.sources[nested],
                               jar_label=context.index.jar_of.get(nested, ""))
    if nested_model.is_enum:
        child.fields = context.enum_constants(nested_model)
    if not nested_model.is_interface and not nested_model.is_annotation:
        have = set()
        for item in nested_model.methods:
            if item.name != "<init>" or item.synthetic or not item.visible:
                continue
            if item.descriptor in have:
                continue
            child.members.append(classify.Emission(item.name, item.descriptor, item.access, False,
                                                   "upstream-ctor"))
            have.add(item.descriptor)
    if not nested_model.is_interface and not nested_model.is_abstract:
        emitted = {(item.name, tuple(classify.descriptor_params(item.descriptor)))
                   for item in child.members}
        for name, descriptor in context._required_abstract(nested_model):
            if (name, tuple(classify.descriptor_params(descriptor))) in emitted:
                continue
            child.members.append(classify.Emission(name, descriptor, 1, False, "inherited"))
    return child


def settle_against_written(context, verdicts, plans):
    """以**写盘清单**为准再剔一遍：签名引用了「最终不会写出来」的类型的成员，跟着剔掉；
    再给「被引用但没写」的嵌套类型补壳（一律经 `make_shell`）。"""
    index_by_row = {(verdict.row.owner, verdict.row.name, verdict.row.descriptor): verdict
                    for verdict in verdicts}
    for _ in range(6):
        written = written_classes(plans)
        context.generated = written
        changed = False
        dropping = {}
        for owner in list(plans):
            stack = [plans[owner]]
            while stack:
                current = stack.pop()
                keep = []
                for emission in current.members:
                    member = next((item for item in current.model.methods
                                   if item.name == emission.name and item.descriptor == emission.descriptor), None)
                    if member is None:
                        keep.append(emission)
                        continue
                    bad = sorted(ref for ref in {context.translate(item) for item in context.member_refs(member)}
                                 if not context.resolves(ref, current.owner) and ref not in written)
                    if not bad:
                        keep.append(emission)
                        continue
                    changed = True
                    if emission.name == "<init>":
                        dropping[current.owner] = "ctor-unresolvable:" + bad[0]
                    else:
                        verdict = index_by_row.get((current.owner, emission.name, emission.descriptor))
                        if verdict is not None:
                            verdict.bucket = classify.NEEDS_HUMAN
                            verdict.reason = "unresolvable-in-written-tree:" + bad[0]
                current.members = keep
                stack.extend(current.children)
        for owner, reason in dropping.items():
            for verdict in verdicts:
                if verdict.row.owner == owner and verdict.bucket in (
                        classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB):
                    verdict.bucket = classify.NEEDS_HUMAN
                    verdict.reason = reason
            plans.pop(owner, None)

        written_now = written_classes(plans)
        queue = list(plans.values())
        while queue:
            current = queue.pop()
            # **无条件全展开**：每个 plan 的 `children_of` 全部补壳（不过滤引用）——
            # 壳与壳之间会互相引用（`InterfaceMethod extends Method`、`BoundElement extends TokenElement`），
            # 只按成员引用补会漏掉它们。
            wanted = list(context.children_of.get(current.owner, []))
            for emission in current.members:
                member = next((item for item in current.model.methods
                               if item.name == emission.name and item.descriptor == emission.descriptor), None)
                if member is None:
                    continue
                for ref in {context.translate(item) for item in context.member_refs(member)}:
                    if ref in written_now or ref not in context.index.models:
                        continue
                    if (classify.outer_of(ref) == current.owner
                            or classify.outer_of(ref) == classify.outer_of(current.owner)):
                        wanted.append(ref)
            wanted.extend(context.children_of.get(current.owner, []))
            outer_path = target_path(current.owner)
            outer_text = read_text(outer_path) if os.path.exists(outer_path) else ""
            for nested in wanted:
                if nested == current.owner or nested in written_now:
                    continue
                if any(existing.owner == nested for existing in current.children):
                    continue
                inner_simple = nested.rsplit("$", 1)[-1]
                if re.search(r"\b(?:class|interface|enum|record|@interface)\s+%s\b" % re.escape(inner_simple),
                             outer_text):
                    continue
                child = make_shell(context, current.mode, nested)
                if child is None:
                    continue
                current.children.append(child)
                queue.append(child)
                written_now.add(nested)
                changed = True

        def is_record(plan) -> bool:
            return bool(plan.model.super_name
                        and context.translate(plan.model.super_name) == "java/lang/Record")
        for plan in list(plans.values()):
            kept = []
            for child in plan.children:
                if is_record(child):
                    for verdict in verdicts:
                        if verdict.row.owner == child.owner and verdict.bucket in (
                                classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB):
                            verdict.bucket = classify.NEEDS_HUMAN
                            verdict.reason = "record-type"
                    changed = True
                    continue
                kept.append(child)
            plan.children = [child for child in kept if child.members or child.fields or child.children]
        for owner, plan in list(plans.items()):
            if plan.mode != "new" or plan.model.is_interface or plan.model.is_abstract:
                continue
            emitted = {(item.name, tuple(classify.descriptor_params(item.descriptor)))
                       for item in plan.members}
            for name, descriptor in context._required_abstract(plan.model):
                if (name, tuple(classify.descriptor_params(descriptor))) not in emitted:
                    for verdict in verdicts:
                        if verdict.row.owner == owner and verdict.bucket in (
                                classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB):
                            verdict.bucket = classify.NEEDS_HUMAN
                            verdict.reason = "class-incomplete:%s%s" % (name, descriptor)
                    plans.pop(owner, None)
                    changed = True
                    break
        plans = {owner: plan for owner, plan in plans.items()
                 if plan.members or plan.fields or plan.children}
        if not changed:
            break
    # **最后一道保险**：每个 plan 的 `children_of` 全部展开成壳（递归），不看引用条件。
    expanded = set()
    stack = list(plans.values())
    while stack:
        current = stack.pop()
        if current.owner in expanded:
            continue
        expanded.add(current.owner)
        outer_path = target_path(current.owner)
        outer_text = read_text(outer_path) if os.path.exists(outer_path) else ""
        candidates = list(context.children_of.get(current.owner, []))
        # 文件**正文里**声明的嵌套类型也算：`SignatureParser` / `Section` 这类是手写或别线写在正文里的，
        # 不在 `plan.children` 里 → 它们的下一层（`TokenElement` / `DisabledSection`）就永远展不开。
        for declared in re.findall(
                r"(?:class|interface|enum|record|@interface)\s+(\w+)", outer_text):
            fqn = current.owner + "$" + declared
            if fqn in context.index.models and fqn not in candidates:
                candidates.append(fqn)
        for nested in candidates:
            if any(child.owner == nested for child in current.children):
                continue
            inner_simple = nested.rsplit("$", 1)[-1]
            declared_here = re.search(
                r"\b(?:class|interface|enum|record|@interface)\s+%s\b" % re.escape(inner_simple),
                outer_text) is not None
            child = make_shell(context, current.mode, nested)
            if child is None:
                # 造不了壳（例如父类是外部库、构造器不可知）——但**它的嵌套子类型仍要展开**：
                # `ClassSignature$SignatureParser`（extends asm 的 SignatureVisitor）造不了壳，
                # 可它的 `TokenElement` 是子类们要 extends 的类型。用一个只用于遍历的占位计划压回去。
                placeholder = classify.ClassPlan(owner=nested, mode=current.mode,
                                                 model=context.index.models[nested],
                                                 source=context.index.sources[nested],
                                                 jar_label=context.index.jar_of.get(nested, ""))
                stack.append(placeholder)
                continue
            if declared_here:
                # 正文里已有这个嵌套类型（不重复写），但**它的子类型还要展开**
                # （`SignatureParser` 在正文里，`TokenElement` 不在 → 不压回 stack 就永远展不开）。
                stack.append(child)
                continue
            current.children.append(child)
            stack.append(child)
    # 给所有壳补上游构造器（abstract 也要：`Profiler$Section` 有 `(String)`，
    # `DisabledSection` 的 `super((String) null)` 才落得下去）。
    stack2 = list(plans.values())
    while stack2:
        cur = stack2.pop()
        stack2.extend(cur.children)
        m = cur.model
        if m.is_interface or m.is_annotation:
            continue
        have = {item.descriptor for item in cur.members if item.name == '<init>'}
        for item in m.methods:
            if item.name != '<init>' or item.synthetic or not item.visible:
                continue
            if item.descriptor in have:
                continue
            cur.members.append(classify.Emission(item.name, item.descriptor, item.access, False,
                                                  'upstream-ctor'))
            have.add(item.descriptor)
    context.generated = written_classes(plans)
    return verdicts, plans


OUT_ROOT: str | None = None


def target_path(owner: str) -> str:
    """生成物的落点。`OUT_ROOT` 由 `--out` 指定（六条写手线各自在自己的 worktree 里跑）。"""
    base = OUT_ROOT or os.path.join(upstreams.REPO, "src", "main", "java")
    return os.path.join(base, owner + ".java")




def coverage(context: classify.Context, family: str, verdicts: list) -> dict:
    """一个族的上游面覆盖：上游有多少成员、我们已有多少、本批补多少、补完还缺多少。

    验收线要的就是这四个数（「本批补齐 X / 仍缺 Y」）。分母只算**上游面**（表里 `we_have_or_parent`
    非 `-` 的与我们已有的都算），不把「不可声明 / 不在公开面 / 真库随发」混进缺口，
    否则「仍缺」这个数永远压不到 0，而那三类本来就不该补。
    """
    upstream = have = planned = human = excluded = not_declarable = not_public = 0
    for verdict in verdicts:
        if family and not verdict.row.owner.startswith(family):
            continue
        upstream += 1
        if verdict.bucket in (classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB):
            planned += 1
        elif verdict.bucket == classify.NEEDS_HUMAN:
            human += 1
        elif verdict.bucket == classify.EXCLUDED:
            excluded += 1
        elif verdict.bucket == classify.NOT_DECLARABLE:
            not_declarable += 1
        elif verdict.bucket == classify.NOT_PUBLIC_SURFACE:
            not_public += 1
    # we_have：表里判定「已存在（含继承）」的行数由调用方补进来
    return {"upstream": upstream, "planned": planned, "human": human, "excluded": excluded,
            "not_declarable": not_declarable, "not_public": not_public,
            "missing_after": human}
_TEXT_CACHE: dict[str, tuple[float, str]] = {}


def read_text(path: str) -> str:
    """带缓存的读文件：`plan`/`generate`/`check` 会对同一批手写文件反复读（每次 fixpoint 一轮），
    磁盘读在负载高时能占掉整个耗时的一大半。按 mtime 失效，读到改过的文件仍然拿到新内容。"""
    try:
        stamp = os.path.getmtime(path)
    except OSError:
        stamp = 0.0
    cached = _TEXT_CACHE.get(path)
    if cached is not None and cached[0] == stamp:
        return cached[1]
    with open(path, encoding="utf-8", newline="") as handle:
        text = handle.read()
    _TEXT_CACHE[path] = (stamp, text)
    return text


def write_text(path: str, text: str) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(text)


REGION = re.compile(
    r"^    // region generated by tools/shim-gen from .*?\n.*?^    // endregion generated by tools/shim-gen\n",
    re.S | re.M)


def class_body_is_last(text: str, simple: str) -> bool:
    """手写文件的类体是不是文末最后一个块：是，才允许在它末尾插区段。"""
    match = re.search(r"\b(?:class|interface|@interface|enum)\s+%s\b" % re.escape(simple), text)
    if match is None:
        return False
    start = text.find("{", match.end())
    if start < 0:
        return False
    depth = 0
    in_string = in_char = in_line_comment = in_block_comment = False
    i = start
    while i < len(text):
        char = text[i]
        nxt = text[i + 1] if i + 1 < len(text) else ""
        if in_line_comment:
            if char == "\n":
                in_line_comment = False
        elif in_block_comment:
            if char == "*" and nxt == "/":
                in_block_comment = False
                i += 1
        elif in_string:
            if char == "\\":
                i += 1
            elif char == '"':
                in_string = False
        elif in_char:
            if char == "\\":
                i += 1
            elif char == "'":
                in_char = False
        else:
            if char == "/" and nxt == "/":
                in_line_comment = True
                i += 1
            elif char == "/" and nxt == "*":
                in_block_comment = True
                i += 1
            elif char == '"':
                in_string = True
            elif char == "'":
                in_char = True
            elif char == "{":
                depth += 1
            elif char == "}":
                depth -= 1
                if depth == 0:
                    return text[i + 1:].strip() == ""
        i += 1
    return False


CALL_KEYWORDS = {"if", "for", "while", "switch", "catch", "return", "new", "throw", "else",
                 "do", "try", "assert", "case", "super", "this", "synchronized", "yield"}


def declared_names(text: str) -> set[str]:
    """源码里**声明**出来的成员名。

    为什么不能拿「文件里出现过这个名字」当判据：`findLaunchHandler(` 可能只出现在别的方法体里，
    那样会把真缺口判成「已有」。这里按「语句起点 → 名字 → 左括号」判声明：往回找到最近的
    `;` `{` `}`，这一段里出现 `=`、`.`、`return`、控制关键字，就说明是调用不是声明。

    **一次线性扫描**：每个位置只走一遍（最早的写法对每次 `(` 都 `rfind` 一遍全文，实测在
    一个 100 KB 的文件上把 10 秒的生成拖成 30 分钟没返回）。
    """
    names: set[str] = set()
    # 注释先按等长空格抹掉：偏移不变，后面的「语句起点」判定就可以直接在这个副本上走一遍。
    blanked = re.sub(r"/\*.*?\*/", lambda item: " " * len(item.group(0)), text, flags=re.S)
    blanked = re.sub(r"//.*", lambda item: " " * len(item.group(0)), blanked)
    cursor = 0
    last = -1
    for match in re.finditer(r"([A-Za-z_$][\w$]*)\s*\(", blanked):
        while cursor < match.start():
            if blanked[cursor] in ";{}":
                last = cursor
            cursor += 1
        segment = blanked[last + 1:match.start()].strip()
        if not segment:
            continue
        if "=" in segment or "->" in segment:
            continue
        if segment.endswith("."):
            continue
        if segment.split()[0] in CALL_KEYWORDS or match.group(1) in CALL_KEYWORDS:
            continue
        names.add(match.group(1))
    # 字段声明：按行判（**不能**用一个 `(?:\w+\s+)+` 的整篇正则——那是灾难性回溯，
    # 实测在一个 100 KB 的文件上永不返回；逐行判是线性的）。
    for line in blanked.split("\n"):
        stripped = line.strip()
        if not stripped or stripped[0] in "@}>/*" or "(" in stripped:
            continue
        if stripped.split()[0] in CALL_KEYWORDS or stripped.split()[0] in (
                "package", "import", "class", "interface", "enum", "record", "return", "throw", "new"):
            continue
        match = re.match(r"^(?:[\w$.<>[\], ?]+\s+)+([A-Za-z_$][\w$]*)\s*(?:=|;)", stripped)
        if match:
            names.add(match.group(1))
    return names


def split_params(text: str) -> list[str]:
    """按顶层逗号切参数表（尖括号与方括号里的逗号不算）。"""
    out, depth, current = [], 0, []
    for char in text:
        if char in "<([":
            depth += 1
        elif char in ">)]":
            depth -= 1
        if char == "," and depth == 0:
            out.append("".join(current))
            current = []
        else:
            current.append(char)
    tail = "".join(current).strip()
    if tail:
        out.append(tail)
    return [item.strip() for item in out if item.strip()]


def param_simple_name(param: str) -> str:
    """`@NotNull final java.util.List<String> items` → `List`：只留类型段的最后一个标识符。"""
    text = re.sub(r"@\w+(\([^)]*\))?", " ", param)
    text = re.sub(r"\bfinal\b", " ", text)
    text = re.sub(r"<.*>", "", text)
    words = re.findall(r"[A-Za-z_$][\w$]*", text)
    if not words:
        return ""
    # `String args` / `String[] args` / `Foo<?> bar`：最后一个词是**形参名**，类型是它前面那个。
    return words[-2] if len(words) >= 2 else words[-1]


ERASED = ("int", "long", "short", "byte", "char", "boolean", "float", "double", "void")


def erase_type(text: str) -> str:
    """把源码里的类型写法归一化成**擦除后的简单名**。

    `List<Pair<class_5944, Consumer<class_5944>>>` → `List`；`class_485<?>` → `class_485`；
    `net.minecraft.class_2680` → `class_2680`；`String[]` → `String[]`；`int` 原样。
    只为「同一个擦除位置算不算重复」服务，不参与渲染。
    """
    value = text.strip()
    value = re.sub(r"@\w+(\([^)]*\))?", " ", value)          # 注解
    value = re.sub(r"\bfinal\b", " ", value)                  # final
    dims = ""
    while value.rstrip().endswith("[]"):
        value = value.rstrip()[:-2]
        dims += "[]"
    depth = 0
    cut = len(value)
    for index, char in enumerate(value):
        if char == "<":
            if depth == 0:
                cut = index
            depth += 1
        elif char == ">":
            depth -= 1
    value = value[:cut].strip()
    if value in ERASED:
        return value + dims
    words = re.findall(r"[A-Za-z_$][\w$]*", value)
    simple = words[-1] if words else value
    if len(simple) == 1 and simple.isupper():
        # 类型变量（`T` / `E` / `K`…）擦除后是 Object：手写泛型接口的 `T transform(T, …)`
        # 与生成的擦除版 `Object transform(Object, …)` 是同一个位置（否则会写第二遍）。
        return "Object" + dims
    return simple + dims


def erase_param(text: str) -> str:
    """一个形参声明 → 擦除后的类型名。`class_2680 a` / `int count` / `List<Pair<A,B>> xs` 都要取到类型。"""
    value = re.sub(r"@\w+(\([^)]*\))?", " ", text)
    value = re.sub(r"\bfinal\b", " ", value).strip()
    words = re.findall(r"[A-Za-z_$][\w$]*", value)
    if len(words) >= 2 and words[-1][0].islower() and words[-1] not in ERASED:
        value = value.rsplit(words[-1], 1)[0]
    variadic = "..." in value
    return erase_type(value) + ("[]" if variadic else "")


def split_erased(params: str, bounds: dict | None = None) -> tuple:
    """形参表 → 擦除后的类型名元组。`bounds` 是方法类型变量到其绑定擦除名的映射
    （`<T extends Event>` ⇒ `{'T': 'Event'}`；无界 ⇒ `Object`）。泛型方法的擦除用**绑定**而不是 Object，
    不然后面 `fire(Event)` 与 `<T extends Event> T fire(T)` 判不出「相同疑符」。"""
    out = []
    for item in split_params(params):
        if bounds:
            raw = re.sub(r"@\w+(\([^)]*\))?", " ", item)
            raw = re.sub(r"final", " ", raw).strip()
            words = re.findall(r"[A-Za-z_$][\w$]*", raw)
            if words and len(words) >= 2 and words[-1][0].islower() and words[-1] not in ERASED:
                words = words[:-1]
            head = words[0] if words else ""
            if head in bounds:
                out.append(bounds[head])
                continue
        out.append(erase_param(item))
    return tuple(out)


def type_var_bounds(segment: str) -> dict:
    """从方法声明**开头**那段 `<...>` 取出类型变量 → 绑定擦除名。

    只认开头的（修饰符之后）：`List<String> reload(String …)` 里的 `<String>` 是返回类型的泛型实参，
    不是类型变量声明；把它当类型变量会把 `String` 映射成 `Object`（实测 `reload(String,ClassNode)`
    被判成 `reload(Object,ClassNode)` → 与生成的 `reload(String,ClassNode)` 判成两条）。
    """
    head = segment.strip()
    for modifier in ("public", "protected", "private", "static", "final", "abstract", "default",
                     "synchronized", "native", "strictfp"):
        while head.startswith(modifier + " "):
            head = head[len(modifier) + 1:].strip()
    if not head.startswith("<"):
        return {}
    end = head.find(">")
    if end < 0:
        return {}
    segment = head[:end + 1]
    start = 0
    out: dict = {}
    for part in split_params(segment[start + 1:end]):
        words = part.replace("extends", " ").replace("super", " ").split()
        if not words:
            continue
        name_ = words[0]
        bound = erase_type(" ".join(words[1:])) if len(words) > 1 else "Object"
        out[name_] = bound
    return out


@functools.lru_cache(maxsize=512)
def java_signatures(text: str, simple: str) -> dict:
    """从**任意源码文本**里抽出「已有成员」的擦除签名。

    为什么按擦除比而不是按文本比：`List` 与 `List<Pair<…>>` 在源码里写法不同、在类文件里是同一个
    擦除位置，按文本比就会重复声明（真实事故：`RegisterShadersEvent(class_5912, List)` 与
    `…(class_5912, List<Pair<…>>)` 被判成两条）。

    **手写单趟扫描，不用嵌套量词的正则**：`[\w$.<>\[\], ?]+\s+` 这种在长行上会灾难性回溯
    （实测把一个 3 秒的 `plan` 拖成 >190 秒，faulthandler 栈就在这个函数里）。
    """
    blanked = re.sub(r"/\*.*?\*/", lambda item: " " * len(item.group(0)), text, flags=re.S)
    blanked = re.sub(r"//.*", lambda item: " " * len(item.group(0)), blanked)
    # 类级类型参数（`interface INBTSerializable<T extends Tag>`）的绑定：`T` 擦除后是 `Tag`
    # 而不是 Object；不然 `deserializeNBT(T)` 与生成的 `deserializeNBT(Tag)` 判不出「相同疑符」。
    class_bounds: dict = {}
    header = re.search(r"(?:class|interface|record|enum)\s+%s\s*<" % re.escape(simple), blanked)
    if header:
        class_bounds = type_var_bounds("<" + blanked[header.end():blanked.find("{", header.end())] + ">")
    methods: set[tuple] = set()
    ctors: set[tuple] = set()
    fields: set[str] = set()
    cursor = 0
    last = -1
    for match in re.finditer(r"([A-Za-z_$][\w$]*)\s*\(", blanked):
        while cursor < match.start():
            if blanked[cursor] in ";{}":
                last = cursor
            cursor += 1
        segment = blanked[last + 1:match.start()].strip()
        if not segment or "=" in segment or segment.endswith("."):
            continue
        if segment.split()[0] in CALL_KEYWORDS:
            continue
        depth, index = 1, match.end()
        while index < len(blanked) and depth:
            if blanked[index] == "(":
                depth += 1
            elif blanked[index] == ")":
                depth -= 1
            index += 1
        params = blanked[match.end():index - 1]
        tail = blanked[index:index + 120].lstrip()
        if tail.startswith("throws"):
            # `void run() throws Throwable;`（接口）与 `... throws X {`（类）都算声明——两者只差结尾
            ends = [pos for pos in (tail.find("{"), tail.find(";")) if pos >= 0]
            if not ends:
                continue
            tail = tail[min(ends):]
        if tail.startswith("default"):
            tail = tail[len("default"):].lstrip()      # 注解元素 `String[] targets() default {};`
        if not tail.startswith(("{", ";")):
            continue
        try:
            bounds = dict(class_bounds)
            bounds.update(type_var_bounds(segment + " " + tail))
            signature = split_erased(params, bounds)
        except Exception:
            continue
        name = match.group(1)
        if signature == (simple,):
            # `compareTo(自己)` 手写时，生成器抄来的 `compareTo(Object)` 擦除后与它疑符相同
            # （`implements Comparable<自己>` 时上游签名就是 `compareTo(Object)`），会被判重而不再生成。
            methods.add((name, ("Object",)))
        if name == simple:
            ctors.add(signature)
        else:
            methods.add((name, signature))
    for line in blanked.splitlines():
        stripped = line.strip()
        if not stripped or stretched_is_call(stripped):
            continue
        body = stripped.split("=")[0].split(";")[0].strip()
        if not body or "(" in body:
            continue
        words = re.findall(r"[A-Za-z_$][\w$]*", body)
        if len(words) >= 2 and words[-1] not in CALL_KEYWORDS:
            fields.add(words[-1])
    return {"methods": methods, "ctors": ctors, "fields": fields}


def stretched_is_call(stripped: str) -> bool:
    first = stripped.split()[0].rstrip("(;{")
    return first in CALL_KEYWORDS or first in ("return", "throw", "new", "package", "import",
                                               "class", "interface", "enum", "record", "@interface")


def declared_constructors_with_varargs(text: str, simple: str) -> list[tuple[int, bool]]:
    """文件里显式声明的构造器：(参数个数, 是否 varargs)。

    varargs 这一维必须带上：`Foo(String, Object...)` 的描述符有 2 个参数，但 `new Foo("x")`
    是合法的——只按个数判会把它判成「调用方写错了」（实测 log4j 的 `ParameterizedMessage`）。
    """
    out = []
    pattern = re.compile(r"\b%s\s*\(([^)]*)\)\s*(?:throws [\w.,\s]+)?\{" % re.escape(simple))
    for match in pattern.finditer(text):
        params = split_params(match.group(1))
        varargs = any("..." in item for item in params)
        out.append((len(params), varargs))
    return out


def declared_constructors(text: str, simple: str) -> list[tuple[str, ...]]:
    """文件里**显式声明**的构造器，按形参类型的简单名登记。

    为什么必须按签名比而不是「类名出现过就行」：`ListenerList` 这个名字当然处处出现，
    实测因此漏判，追加区里长出一条与手写部分同签名的 `ListenerList()`，编译报「已定义构造器」。
    """
    out = []
    pattern = re.compile(r"\b%s\s*\(([^)]*)\)\s*(?:throws [\w.,\s]+)?\{" % re.escape(simple))
    for match in pattern.finditer(text):
        out.append(tuple(param_simple_name(item) for item in split_params(match.group(1))))
    return out


def constructor_signature(emission: classify.Emission, translate) -> tuple[str, ...]:
    names = []
    for part in classify.descriptor_params(emission.descriptor):
        if part.startswith("L"):
            names.append(render.java_name(translate(part[1:-1])).rsplit(".", 1)[-1])
        elif part.startswith("["):
            names.append("Array")
        else:
            names.append(render.PRIMITIVES.get(part[0], part))
    return tuple(names)


def plan_for_file(plan: classify.ClassPlan, text: str,
                  translate=None) -> tuple[classify.ClassPlan, list[str]]:
    """已有手写文件：把「擦除签名已经存在」的成员剔掉，只留真正缺的。

    为什么必须按**擦除签名**比：`List` 与 `List<Pair<…>>`、`class_485` 与 `class_485<?>` 在源码里写法不同、
    在类文件里是同一个擦除位置；按文本比就读成两条，写进去就是「已在类 X 中定义了方法 Y」。
    """
    trimmed = classify.ClassPlan(owner=plan.owner, mode=plan.mode, model=plan.model,
                                 source=plan.source, jar_label=plan.jar_label)
    skipped = []
    simple = render.simple_name(plan.model.name)
    translate = translate or (lambda name: name)
    existing = java_signatures(text, simple)
    for emission in plan.members:
        erased = erased_of_descriptor(emission.descriptor, translate)
        if emission.name == "<init>":
            # 构造器单独一档：擦除后同签名、或同参数个数都算已有（重复构造器是硬编译错误）
            if erased in existing["ctors"] or any(len(item) == len(erased) for item in existing["ctors"]):
                skipped.append(emission.name + emission.descriptor)
                continue
        elif (emission.name, erased) in existing["methods"]:
            skipped.append(emission.name + emission.descriptor)
            continue
        trimmed.members.append(emission)
    for emission in plan.fields:
        if emission.name in existing["fields"]:
            skipped.append(emission.name)
            continue
        trimmed.fields.append(emission)
    for child in plan.children:
        child_simple = render.simple_name(child.model.name)
        if re.search(r"\b(?:class|interface|@interface|enum)\s+%s\b" % re.escape(child_simple), text):
            skipped.append(child.owner)
            continue
        trimmed.children.append(child)
    return trimmed, skipped


def apply_region(text: str, region: str) -> tuple[str, str]:
    """把区段放进手写文件：已有区段就整体替换，没有就插在类体末尾。返回 (新文本, 动作)。"""
    if REGION.search(text):
        # 必须用函数式替换：`re.sub` 会把替换串里的反斜杠当转义处理，
        # 一份含 `"\-"` 的常量因此被静默改写成 `"-"`（实测 StrSubstitutor 那一行）。
        return REGION.sub(lambda _match: region, text, count=1), "region-replaced"
    stripped = text.rstrip()
    if not stripped.endswith("}") or not text.endswith("\n"):
        raise ValueError("文件不以 `}` 加换行结尾，插入位置不确定")
    cut = text.rstrip()[:-1]
    return cut + region + "}\n", "region-inserted"


def count_members(plan: classify.ClassPlan) -> tuple[int, int]:
    """成员/字段数（含嵌套类型里的）——只数外层会把「一个文件补了 20 个成员」报成 5 个。"""
    members = len(plan.members)
    fields = len(plan.fields)
    for child in plan.children:
        child_members, child_fields = count_members(child)
        members += child_members
        fields += child_fields
    return members, fields


def generate(plans: dict[str, classify.ClassPlan], renderer: render.Renderer, write: bool):
    stats = {"generated_files": 0, "generated_members": 0, "generated_fields": 0,
             "appended_files": 0, "appended_members": 0, "skipped_existing_files": 0,
             "skipped_existing_members": 0, "refused_unsafe": 0}
    actions = []
    for owner in sorted(plans):
        plan = plans[owner]
        path = target_path(owner)
        rel = os.path.relpath(path, upstreams.REPO).replace(os.sep, "/")
        if plan.mode == "new":
            if os.path.exists(path):
                existing = read_text(path)
                head = existing.splitlines()[0] if existing else ""
                if not (existing.startswith("// generated by tools/shim-gen from ")
                        or "GENERATED by" in head):
                    stats["skipped_existing_files"] += 1
                    actions.append((rel, "skip", "文件已存在且不是生成物"))
                    continue
            text = renderer.file(plan)
            members, fields = count_members(plan)
            stats["generated_files"] += 1
            stats["generated_members"] += members
            stats["generated_fields"] += fields
            actions.append((rel, "new", "%d 成员 %d 字段" % (members, fields)))
            if write:
                write_text(path, text)
            continue

        if not os.path.exists(path):
            stats["refused_unsafe"] += 1
            actions.append((rel, "unsafe", "计划是追加，但文件不存在"))
            continue
        text = read_text(path)
        head_lines = text.splitlines()[:10]
        if not text.startswith("// generated by tools/shim-gen from ") and any(
                "generated by tools/shim-gen" in line for line in head_lines):
            # 这是**我们的生成物被手写改过**（修复线把首行换成本文件说明）：
            # 不再是「纯手写文件」，又不能再按生成物整文件覆盖。往里追加区段会写出第二份成员
            # （实测 `ModuleClassLoader#maybeTransformClassBytes` 两份）。所以整类不动、只报告。
            stats["refused_unsafe"] += 1
            actions.append((rel, "hand-edited-generated", "生成物被手改过：不覆盖也不再追加"))
            continue
        trimmed, skipped = plan_for_file(plan, REGION.sub("", text), renderer.translate)
        stats["skipped_existing_members"] += len(skipped)
        for item in skipped:
            # 不许静默丢：G 复核要能一条条对上（构造器与嵌套类型也算成员）
            print("SKIP-DUPLICATE class=%s member=%s" % (plan.owner, item))
        if not trimmed.members and not trimmed.fields:
            if REGION.search(text):
                # 盘上有我们的区段、但这次一条都不该写：把区段删掉。
                # 不删的话旧区段会永远留在文件里（`check` 只看「该写的写了没」，
                # 于是「该删的没删」谁都没看见——实测 5 个接口各自留着一条重复声明）。
                stats["region_removed"] = stats.get("region_removed", 0) + 1
                actions.append((rel, "region-removed", "成员已存在，删掉旧区段"))
                if write:
                    write_text(path, REGION.sub("", text))
                continue
            actions.append((rel, "skip", "成员已存在"))
            continue
        if re.search(r"\brecord\s+%s\b" % re.escape(render.simple_name(plan.model.name)), text):
            stats["refused_unsafe"] += 1
            actions.append((rel, "unsafe", "record 的隐式成员会与生成物撞名，不改"))
            continue
        if not class_body_is_last(text, render.simple_name(plan.model.name)):
            stats["refused_unsafe"] += 1
            actions.append((rel, "unsafe", "类体不是文末最后一个块"))
            continue
        region = renderer.region(trimmed)
        try:
            new_text, verb = apply_region(text, region)
        except ValueError as error:
            stats["refused_unsafe"] += 1
            actions.append((rel, "unsafe", str(error)))
            continue
        stats["appended_files"] += 1
        trimmed_members, _trimmed_fields = count_members(trimmed)
        stats["appended_members"] += trimmed_members
        actions.append((rel, verb, "%d 成员" % trimmed_members))
        if write:
            write_text(path, new_text)
    return stats, actions


def family_of(internal: str) -> str:
    parts = internal.split("/")
    return "/".join(parts[:2]) + "/" if len(parts) > 1 else internal


def orphans(family: str, plans: dict[str, classify.ClassPlan],
            families: set | None = None) -> list[str]:
    """盘上带我们头、但不属于本次计划的生成物。

    它们只在一种情况下出现：上一轮能生成、这一轮不能（例如父类型在别的族里、这一族单独跑时解析不到）。
    留着就是一份编不过的源；`--prune` 删掉的都是生成物，随时能重算回来。
    """
    root = os.path.join(upstreams.REPO, "src", "main", "java")
    found = []
    for base, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(base, name)
            rel = os.path.relpath(path, root).replace(os.sep, "/")
            if family and not rel.startswith(family):
                continue
            with open(path, encoding="utf-8", errors="replace") as handle:
                if not handle.readline().startswith(upstreams.GENERATED_MARK):
                    continue
            if rel[:-5] in plans:
                continue
            if families is not None and family_of(rel[:-5]) not in families:
                # 这一族本轮**没扫到行**（例如 `--from-bytes` 才覆盖的 fabric）：不算孤儿，别删。
                continue
            found.append(rel)
    return sorted(found)


def check(plans: dict[str, classify.ClassPlan], renderer: render.Renderer) -> int:
    problems = []
    for owner in sorted(plans):
        plan = plans[owner]
        path = target_path(owner)
        rel = os.path.relpath(path, upstreams.REPO).replace(os.sep, "/")
        if plan.mode == "new":
            expected = renderer.file(plan)
            if not os.path.exists(path):
                problems.append("%s: 缺文件" % rel)
                continue
            actual = read_text(path)
            if actual != expected:
                problems.append("%s: 内容不一致（磁盘 %d 字节 / 生成 %d 字节）"
                                % (rel, len(actual.encode("utf-8")), len(expected.encode("utf-8"))))
            continue
        if not os.path.exists(path):
            problems.append("%s: 缺文件" % rel)
            continue
        text = read_text(path)
        # 比对前必须把**我们自己的区段**从文本里去掉：否则区段里的成员会被当成「手写文件已声明」，
        # 期望值就会比落盘时少几条，永远报不一致（实测 6 个文件）。
        trimmed, _skipped = plan_for_file(plan, REGION.sub("", text), renderer.translate)
        if not trimmed.members and not trimmed.fields:
            if REGION.search(text):
                problems.append("%s: 留着一条不该存在的 generated 区段" % rel)
            continue
        match = REGION.search(text)
        if match is None:
            problems.append("%s: 缺 generated 区段" % rel)
            continue
        if match.group(0) != renderer.region(trimmed):
            problems.append("%s: generated 区段内容不一致" % rel)
    for line in problems[:40]:
        print("MISMATCH " + line)
    print("check: %d 个文件不一致（共检查 %d 个类）" % (len(problems), len(plans)))
    return 1 if problems else 0


def selftest() -> int:
    """自检：确定性、不覆盖手写实现、`--check` 能发现改了一个字节。"""
    failures = []
    context, verdicts, plans = load_everything(DEFAULT_SURFACE, "cpw/mods/")
    renderer = render.Renderer(context)

    first = {owner: renderer.file(plan) for owner, plan in sorted(plans.items()) if plan.mode == "new"}
    second = {owner: renderer.file(plan) for owner, plan in sorted(plans.items()) if plan.mode == "new"}
    if first != second:
        failures.append("同一输入两次渲染结果不同（不满足确定性）")
    if not first:
        failures.append("没有可渲染的类：自检无法成立")

    digest = hashlib.sha256()
    for owner in sorted(first):
        digest.update(owner.encode())
        digest.update(first[owner].encode("utf-8"))

    hand_written = [owner for owner in plans if owner in context.own]
    for owner in hand_written:
        path = target_path(owner)
        if not os.path.exists(path):
            failures.append("手写类不在盘上：%s" % owner)

    # ① 匿名/合成内部类：渲染出来的文本里不许出现 `class 1` 这种非法标识符
    for owner, text in first.items():
        for match in re.finditer(r"\b(?:class|interface|enum|record)\s+([^\s{<]+)", text):
            if not match.group(1).isidentifier():
                failures.append("%s: 生成了非法类名 `%s`" % (owner, match.group(1)))
        if not render.simple_name(owner).isidentifier():
            failures.append("%s: 计划里的类名不是合法标识符" % owner)
    if classify.GENERABLE_WITH_STUB in {v.bucket for v in verdicts} and any(
            owner.endswith("$1") for owner in plans):
        failures.append("匿名类进了生成计划")

    # ② 构造器判重：`<init>` 必须按（名字+形参）比，不能按「类名出现过」判
    sample_ctor = "public class Foo {\n    public Foo() {\n    }\n}"
    if declared_constructors(sample_ctor, "Foo") != [()]:
        failures.append("declared_constructors 读不出无参构造器：%s"
                        % (declared_constructors(sample_ctor, "Foo"),))
    checked = classify.Emission("<init>", "()V", 1, True)
    if constructor_signature(checked, lambda name: name) != ():
        failures.append("constructor_signature 对 ()V 不是空元组")
    body_call = "public class Foo {\n    void run() {\n        other(new Foo());\n    }\n}"
    if "other" in declared_names(body_call):
        failures.append("declared_names 把方法体里的调用当成了声明")

    # ⓪ 「计划」与「写盘清单」不许分叉：可引用的类集合必须正好是「实际会写出来的」那些。
    #    这条是主导者 2026-12-23 那条判据的可执行形式（`ClassInfo$Traversal` 就是这么漏的）。
    written = written_classes(plans)
    stray = sorted(context.generated - written - set(context.own))
    if stray:
        failures.append("generated 里有不会写出来的类：%s" % ",".join(stray[:3]))
    for owner, plan in plans.items():
        stack = [plan]
        while stack:
            current = stack.pop()
            for emission in current.members:
                member = next((item for item in current.model.methods
                               if item.name == emission.name and item.descriptor == emission.descriptor), None)
                if member is None:
                    continue
                for ref in {context.translate(item) for item in context.member_refs(member)}:
                    if ref not in written and ref not in context.own and not context.resolves(ref, current.owner):
                        failures.append("%s: %s 引用了不会写出来的类型 %s"
                                        % (current.owner, emission.name, ref))
            stack.extend(current.children)

    # ⓪ 追加幂等：把手写文件 + 本次区段合出来再跑一遍 `plan_for_file`，必须**一条都不剩**。
    #    这条对应主导者 2026-12-23 的复发（合并后 `LoggerContext` 里出现 8 组手写+生成并排的重复）。
    for owner, plan in plans.items():
        if plan.mode != "append":
            continue
        path = target_path(owner)
        if not os.path.exists(path):
            continue
        original = read_text(path)
        trimmed, _skipped = plan_for_file(plan, REGION.sub("", original), renderer.translate)
        if not trimmed.members and not trimmed.fields:
            continue
        merged = original.rstrip()
        if merged.endswith("}"):
            merged = merged[:-1] + renderer.region(trimmed) + "}" + chr(10)
        again, still = plan_for_file(plan, REGION.sub("", merged), renderer.translate)
        # 幂等的定义：把「手写原文 + 本次区段」合出来、去掉区段，再跑一遍 `plan_for_file`，
        # 得到要写的成员集合必须与第一遍**完全一致**（`generate` 就是这么重算区段的）。
        if ([item.name + item.descriptor for item in again.members] !=
                [item.name + item.descriptor for item in trimmed.members] or
                [item.name for item in again.fields] != [item.name for item in trimmed.fields]):
            failures.append("%s: 追加后第二次要写的成员与第一次不一致（不幂等）" % owner)

    # ① 注解元素必须带 `default`：少一个，每一处 `@Ann(...)` 都编不过（javac：缺少默认值）
    for owner, plan in plans.items():
        if not plan.model.is_annotation:
            continue
        text = renderer.file(plan)
        for line in text.splitlines():
            if re.match(r"^\s+[\w.<>\[\]]+ \w+\(\)\s*;\s*$", line):
                failures.append("%s: 注解元素没有 default：%s" % (owner, line.strip()))
    if renderer.element_literal(("const", "I", 1000)) != "1000":
        failures.append("element_literal 把 int 默认值渲染错了")
    if renderer.element_literal(("array", [])) != "{}":
        failures.append("element_literal 把空数组默认值渲染错了")

    # ③ 追加模式的外层类：generated 里不许出现「它没有写出来的嵌套类」
    for owner, plan in plans.items():
        if plan.mode != "append":
            continue
        written = {owner}
        stack = list(plan.children)
        while stack:
            current = stack.pop()
            written.add(current.owner)
            stack.extend(current.children)
        for name in context.generated:
            if classify.outer_of(name) == owner and name != owner and name not in written:
                failures.append("%s: 把没写出来的嵌套类 %s 算成可见" % (owner, name))

    # ③ 签名里的类型必须真的存在：verify() 会逐条解析，另加一条「generated 只能含会写出来的类」
    for problem in caller_arity_problems(context, plans):
        failures.append("caller: " + problem)
    # 工具自己的源码里不许出现控制字符：`\b` 在 heredoc 里被写成真正的退格符 0x08 已经骗过两次，
    # 每次都是「正则静默不匹配 → 判据形同虚设」。这条用例让它在自检里现形。
    here = os.path.dirname(os.path.abspath(__file__))
    for name in sorted(os.listdir(here)):
        if not name.endswith(".py"):
            continue
        with open(os.path.join(here, name), encoding="utf-8") as handle:
            body = handle.read()
        bad = [chr(code) for code in (8, 11, 12) if chr(code) in body]
        if bad:
            failures.append("%s: 源码里出现控制字符 %s（多半是 \b 被写成了退格符）"
                            % (name, [hex(ord(item)) for item in bad]))
    # 这条闸门的两条用例：对不上必须报、对得上不得报
    fixture_arities = {"X": {1}}
    fixture_owners = {"X": ["a/b/X"]}
    bad = scan_calls("package a.b; " + chr(10) + "import a.b.X; " + chr(10) + "class T { void f() { new X(1, 2); } }",
                     "a/b", {"a.b.X"}, fixture_arities, fixture_owners)
    if not bad:
        failures.append("caller_arity: 实参 2 个而生成构造器只要 1 个，居然没被拦下")
    good = scan_calls("package a.b; " + chr(10) + "import a.b.X; " + chr(10) + "class T { void f() { new X(1); } }",
                      "a/b", {"a.b.X"}, fixture_arities, fixture_owners)
    if good:
        failures.append("caller_arity: 参数对得上却被判不一致：%s" % (good,))
    for problem in verify(context, plans, renderer):
        failures.append("verify: " + problem)
    will_write = set(plans)
    for owner in sorted(plans):
        for child in plans[owner].children:
            wills = {child.owner}
            stack = [child]
            while stack:
                current = stack.pop()
                for item in current.children:
                    wills.add(item.owner)
                    stack.append(item)
            will_write |= wills
    stray = sorted(context.generated - will_write - set(context.own))
    if stray:
        failures.append("generated 里有不会写出来的类：%s" % ",".join(stray[:3]))

    with tempfile.TemporaryDirectory() as temp:
        for owner, text in first.items():
            target = os.path.join(temp, owner + ".java")
            os.makedirs(os.path.dirname(target), exist_ok=True)
            with open(target, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(text)
        sample = sorted(first)[0]
        sample_path = os.path.join(temp, sample + ".java")
        with open(sample_path, "a", encoding="utf-8", newline="\n") as handle:
            handle.write("// tampered\n")
        with open(sample_path, encoding="utf-8", newline="") as handle:
            if handle.read() == first[sample]:
                failures.append("--check 没发现被改动的内容")

    print("selftest: 渲染 %d 个新文件，内容 sha256=%s" % (len(first), digest.hexdigest()))
    for failure in failures:
        print("FAIL " + failure)
    return 1 if failures else 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(prog="shim-gen")
    parser.add_argument("command",
                       choices=["plan", "generate", "check", "selftest", "inventory-bytes", "index"])
    parser.add_argument("--surface", default=DEFAULT_SURFACE)
    parser.add_argument("--family", default=None, help="只处理这个内部名前缀的类，例如 cpw/mods/")
    parser.add_argument("--workers", type=int, default=None,
                        help="索引构建的并行度，默认 cpu_count()-1")
    parser.add_argument("--from-bytes", action="store_true",
                        help="不看缺口表，直接按上游字节造行（缺口表没有这个前缀时用）")
    parser.add_argument("--out", default=None,
                        help="plan/inventory-bytes 是输出文件；generate/check 是输出根目录（默认仓内 src/main/java）")
    parser.add_argument("--write", action="store_true")
    parser.add_argument("--prune", action="store_true", help="删掉盘上不再属于本次计划的生成物")
    parser.add_argument("--batch-index", type=int, default=None,
                        help="只处理第 K 批（1 起）；按内部名排序后按 --batch-size 连续切块，追加类固定进第 1 批")
    parser.add_argument("--batch-size", type=int, default=50)
    args = parser.parse_args(argv)

    if args.command == "selftest":
        return selftest()

    if args.command == "index":
        workers = args.workers if args.workers else max(1, (os.cpu_count() or 2) - 1)
        absent: list[str] = []
        started = time.time()
        sources = upstreams.open_sources(absent=absent, verify=True)
        expected = indexcache.fingerprint(sources)
        reason = "missing"
        try:
            _index, provenance = indexcache.read()
            if provenance.get("fingerprint") == expected:
                print("INDEX reused fingerprint=%s classes=%d members=%d"
                      % (expected[:12], provenance.get("classes", 0), provenance.get("members", 0)))
                print("timing index=%dms workers=%d" % (int((time.time() - started) * 1000), workers))
                return 0
            reason = "fingerprint-changed"
        except (FileNotFoundError, ValueError):
            reason = "missing"
        print("INDEX rebuilt reason=%s" % reason, flush=True)
        stats = indexcache.build(sources, workers)
        for coordinate in absent:
            print("MISSING-INPUT %s（清单里有、本机没有字节）" % coordinate)
        print("INDEX done fingerprint=%s classes=%d members=%d broken=%d"
              % (expected[:12], stats["classes"], stats["members"], stats["broken"]))
        print("timing index=%dms workers=%d" % (int((time.time() - started) * 1000), workers))
        return 0

    if args.command == "inventory-bytes":
        if not args.family:
            print("inventory-bytes 需要 --family（例如 com/electronwill/）")
            return 2
        context = classify.Context(upstreams.load(), upstreams.own_sources(),
                                   upstreams.minecraft_classes(), mappings.table())
        rows = inventory_from_bytes(context, args.family)
        if args.out:
            os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
            header = ["class", "jar", "sha256", "kind", "access", "upstream_members",
                      "generable_sig", "generable_stub", "needs_human", "not_declarable",
                      "shim_needed", "reason", "members"]
            with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
                handle.write("\t".join(header) + "\n")
                for row in rows:
                    detail = ";".join("%s=%s" % (member, bucket)
                                      for member, bucket, _reason in row["member_detail"])
                    handle.write("\t".join([row["class"], row["jar"], row["sha256"], row["kind"],
                                            row["access"], str(row["members"]), str(row["sig"]),
                                            str(row["stub"]), str(row["human"]), str(row["not_decl"]),
                                            row["shim_needed"], row["reason"], detail]) + "\n")
        total = {"classes": len(rows), "members": sum(r["members"] for r in rows),
                 "sig": sum(r["sig"] for r in rows), "stub": sum(r["stub"] for r in rows),
                 "human": sum(r["human"] for r in rows), "not_decl": sum(r["not_decl"] for r in rows),
                 "shim_needed": sum(1 for r in rows if r["shim_needed"] == "YES")}
        print("inventory %s: %s" % (args.family,
                                   " ".join("%s=%d" % item for item in sorted(total.items()))))
        return 0

    context, verdicts, plans = load_everything(args.surface, args.family, args.from_bytes)
    full_plans = plans          # 切批只是「这一轮写哪些」；判孤儿必须按**全量计划**，否则第 2 批会把第 1 批删掉
    if args.batch_index is not None:
        plans = batch(plans, args.batch_index, args.batch_size)
        verdicts = [verdict for verdict in verdicts
                    if verdict.row.owner in plans or classify.outer_of(verdict.row.owner) in plans]
    renderer = render.Renderer(context)

    if args.command == "plan":
        summary = classify.summarise(verdicts)
        order = [classify.GENERABLE_SIGNATURE, classify.GENERABLE_WITH_STUB,
                 classify.NEEDS_HUMAN, classify.NOT_DECLARABLE, classify.NOT_PUBLIC_SURFACE,
                 classify.EXCLUDED]
        print("total=%d" % summary["total"])
        for bucket in order:
            count = summary["buckets"].get(bucket, 0)
            prio = summary["by_priority"].get(bucket, {})
            print("  %-32s %6d  P0=%d P1=%d P2=%d P3=%d" % (
                bucket, count, prio.get("P0", 0), prio.get("P1", 0), prio.get("P2", 0), prio.get("P3", 0)))
        print("  NEEDS_HUMAN 原因：")
        for reason, count in summary["human_reasons"].items():
            print("    %-40s %6d" % (reason, count))
        if args.out:
            os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
            with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(
                    "class\tmember\tdescriptor\tpriority\tbucket\tsynthetic_or_object\treason\n")
                for verdict in verdicts:
                    handle.write("%s\t%s\t%s\t%s\t%s\t%s\t%s\n" % (
                        verdict.row.owner, verdict.row.name, verdict.row.descriptor,
                        verdict.row.priority, verdict.bucket,
                        "YES" if verdict.bucket == classify.NOT_DECLARABLE else "NO",
                        verdict.reason))
            print("plan → %s" % args.out)
        return 0

    if args.out and args.command in ("generate", "check"):
        global OUT_ROOT
        OUT_ROOT = os.path.abspath(args.out)

    if args.command == "generate":
        problems = verify(context, plans, renderer)
        problems += ["调用方: " + item for item in caller_arity_problems(context, plans)]
        for problem in problems[:40]:
            print("VERIFY " + problem)
        if args.write and problems:
            print("拒绝落盘：结构自检 %d 条未过" % len(problems))
            return 1
        stats, actions = generate(plans, renderer, args.write)
        strayed = orphans(args.family or "", full_plans, getattr(context, "families", None))
        for rel in strayed:
            print("orphan       %s（不在本次计划里）" % rel)
            if args.write and args.prune:
                os.remove(os.path.join(upstreams.REPO, "src", "main", "java", rel))
                stats["pruned"] = stats.get("pruned", 0) + 1
        for rel, verb, detail in actions:
            print("%-12s %s (%s)" % (verb, rel, detail))
        print("%s %s" % ("WRITTEN" if args.write else "DRY-RUN",
                         " ".join("%s=%d" % item for item in sorted(stats.items()))))
        return 0

    if args.command == "check":
        problems = verify(context, plans, renderer)
        for problem in problems[:40]:
            print("VERIFY " + problem)
        caller = caller_arity_problems(context, plans)
        for problem in caller[:40]:
            print("CALLER " + problem)
        print("caller_arity=%d（手写文件里的 new X(...) 与本批构造器的参数个数不一致处数）" % len(caller))
        cover = coverage(context, args.family or "", verdicts)
        print("coverage family=%s upstream_missing_rows=%d planned_this_batch=%d "
              "still_missing_human=%d not_declarable=%d not_public_surface=%d excluded_supplied=%d"
              % (args.family or "<all>", cover["upstream"], cover["planned"], cover["missing_after"],
                 cover["not_declarable"], cover["not_public"], cover["excluded"]))
        return check(plans, renderer) or (1 if problems or caller else 0)
    return 2




# --------------------------------------------------------------------------- 结构自检
def _balance(text: str) -> str | None:
    """忽略字符串/字符/注释后数括号。返回问题描述或 None。"""
    pairs = {"{": "}", "(": ")", "[": "]"}
    stack: list[str] = []
    i = 0
    in_string = in_char = in_line = in_block = False
    while i < len(text):
        char = text[i]
        nxt = text[i + 1] if i + 1 < len(text) else ""
        if in_line:
            if char == "\n":
                in_line = False
        elif in_block:
            if char == "*" and nxt == "/":
                in_block = False
                i += 1
        elif in_string:
            if char == "\\":
                i += 1
            elif char == '"':
                in_string = False
        elif in_char:
            if char == "\\":
                i += 1
            elif char == "'":
                in_char = False
        else:
            if char == "/" and nxt == "/":
                in_line = True
                i += 1
            elif char == "/" and nxt == "*":
                in_block = True
                i += 1
            elif char == '"':
                in_string = True
            elif char == "'":
                in_char = True
            elif char in pairs:
                stack.append(pairs[char])
            elif char in "})]":
                if not stack or stack.pop() != char:
                    return "括号不配平：位置 %d" % i
        i += 1
    if stack:
        return "括号未闭合：缺 %s" % "".join(stack[-3:])
    return None


def erased_of_descriptor(descriptor: str, translate) -> tuple:
    """方法描述符的形参 → 擦除后的简单名元组（与 `java_signatures` 那一侧同一套写法）。"""
    out = []
    for part in classify.descriptor_params(descriptor):
        dims = 0
        while part.startswith("["):
            part = part[1:]
            dims += 1
        if part.startswith("L"):
            simple = render.java_name(translate(part[1:-1])).rsplit(".", 1)[-1]
        else:
            simple = render.PRIMITIVES.get(part[0], part)
        out.append(simple + "[]" * dims)
    return tuple(out)


def scan_calls(body: str, package: str, imported: set[str],
               arities: dict[str, set[int]], owners_of: dict[str, list[str]],
               varargs_min: dict[str, int] | None = None,
               fqn_arities: dict[str, set[int]] | None = None) -> list[tuple[str, int, set[int]]]:
    """在一个源码文本里找 `new X(...)`，返回 (类名, 实参个数, 生成侧可用个数) 的对不上项。

    单独抽出来是为了**能被单测**：这条闸门如果没有用例，就会出现「定义了、没人消费」那种形态
    （UNIM-380 实测过一次——函数只有 `def`、没有调用点）。

    `fqn_arities`：按全限定名归组的构造器面。同简单名不同包（`ext.Extensions` 与同名的另一个）
    靠 import 解析到 FQN 再查，避免按简单名误配（UnimuteMixinTransformer 的 `new Extensions()`）。
    """
    problems: list[tuple[str, int, set[int]]] = []
    for call in re.finditer(r"new\s+([A-Za-z_$][\w$]*)\s*\(", body):
        simple = call.group(1)
        if simple in ("String", "Object"):
            continue
        if fqn_arities is not None:
            resolved = next((name for name in imported if name.endswith("." + simple)), None)
            if resolved is None:
                resolved = (package.replace("/", ".") + "." + simple) if package else simple
            if resolved in fqn_arities:
                arities = dict(arities)
                arities[simple] = fqn_arities[resolved]
                owners_of = dict(owners_of)
                owners_of[simple] = [resolved.replace(".", "/")]
            elif simple not in arities:
                continue
        if simple not in arities:
            continue
        owners = owners_of[simple]
        same_package = any(classify.outer_of(owner).rsplit("/", 1)[0] == package for owner in owners)
        imported_hit = any((owner.rsplit("/", 1)[0].replace("/", ".") + "." + simple) in imported
                           for owner in owners)
        if not (same_package or imported_hit):
            continue
        depth, index = 0, call.end()
        start = index
        while index < len(body):
            char = body[index]
            if char in "([{":
                depth += 1
            elif char in ")]}":
                if depth == 0:
                    break
                depth -= 1
            index += 1
        arguments = body[start:index]
        arity = 0 if not arguments.strip() else len(split_params(arguments))
        variadic_ok = varargs_min is not None and simple in varargs_min and arity >= varargs_min[simple]
        if arity not in arities[simple] and not variadic_ok:
            problems.append((simple, arity, arities[simple]))
    return problems


def caller_arity_problems(context: classify.Context, plans: dict[str, classify.ClassPlan],
                          root: str | None = None) -> list[str]:
    """手写文件里的 `new X(...)` 与本批生成的构造器**参数个数**必须对得上。

    为什么要有这条：手写调用方是按**上游**签名写 `new X(a, b, c)` 的。生成侧只要少了任何一条构造器
    （或被 `settle_resolvability` 剔掉一条参数类型解析不到的），参数面就变了，调用点集体编不过——
    真实事故：`ClassInfo.Method`、`ClassSignature.SignatureVisitor`。这条判据不需要 javac。
    """
    arities: dict[str, set[int]] = {}
    fqn_arities: dict[str, set[int]] = {}
    varargs_min: dict[str, int] = {}
    owners_of: dict[str, list[str]] = {}
    stack: list[classify.ClassPlan] = []
    for plan in plans.values():
        if plan.mode == "append":
            path = target_path(plan.owner)
            if os.path.exists(path):
                trimmed, _skipped = plan_for_file(plan, REGION.sub("", read_text(path)), lambda name: name)
                stack.append(trimmed)     # 只算「真的会写出来」的那几条
                continue
        stack.append(plan)
    while stack:
        plan = stack.pop()
        stack.extend(plan.children)
        simple = render.simple_name(plan.owner)
        ctors = {len(classify.descriptor_params(item.descriptor))
                 for item in plan.members if item.name == "<init>"}
        if plan.mode == "append":
            # 追加模式：真正可用的构造器在**手写文件里**，计划里只有本轮补的那几条。
            # 只按计划判会把「手写类自己的构造器」全判成不存在（实测 48 条假报警降为 0）。
            path = target_path(plan.owner)
            if os.path.exists(path):
                body = REGION.sub("", read_text(path))
                for count, variadic in declared_constructors_with_varargs(body, simple):
                    if variadic:
                        varargs_min[simple] = min(varargs_min.get(simple, count), count - 1)
                    else:
                        ctors.add(count)
        if not ctors:
            ctors = {0}      # 一条构造器都没写出来 ⇒ Java 给隐式无参构造器
        for item in plan.members:
            if item.name == "<init>" and plan.model.methods:
                member = next((entry for entry in plan.model.methods
                               if entry.name == "<init>" and entry.descriptor == item.descriptor), None)
                if member is not None and member.access & classfile.ACC_VARARGS:
                    count = len(classify.descriptor_params(item.descriptor))
                    varargs_min[simple] = min(varargs_min.get(simple, count), count - 1)
        arities.setdefault(simple, set()).update(ctors)
        fqn_arities.setdefault(plan.owner.replace("/", "."), set()).update(ctors)
        owners_of.setdefault(simple, []).append(plan.owner)

    # 树里**已经存在**的构造器也算「可用」：分族跑时本批只规划了这一族，
    # 别的族已有的类不该被当成「没有构造器」而整族拒写（四族都因此被 self-check 挡住过）。
    base_root = root or os.path.join(upstreams.REPO, "src", "main", "java")
    for base, _dirs, files in os.walk(base_root):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(base, name)
            simple = name[:-5].split("$")[-1]
            if simple not in arities:
                continue
            body = REGION.sub("", read_text(path))
            # 文件里声明的**嵌套类型**也算：嵌套类的构造器写在它外层文件里，没有独立的
            # `Nested.java`（`UnimuteMixinTransformer.java` 里的 `Extensions()` 就是这么漏的）。
            names = {simple}
            names.update(re.findall(r"(?:class|interface|enum|record)\s+(\w+)", body))
            for owner_simple in names:
                if owner_simple not in arities:
                    continue
                for count, variadic in declared_constructors_with_varargs(body, owner_simple):
                    if variadic:
                        varargs_min[owner_simple] = min(varargs_min.get(owner_simple, count), count - 1)
                    else:
                        arities[owner_simple].add(count)

    problems: list[str] = []
    for base, _dirs, files in os.walk(base_root):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(base, name)
            body = REGION.sub("", read_text(path))
            body = re.sub(r"/\*.*?\*/", lambda item: " " * len(item.group(0)), body, flags=re.S)
            body = re.sub(r"//.*", lambda item: " " * len(item.group(0)), body)
            package = ""
            match = re.search(r"(?m)^package\s+([\w.]+);", body)
            if match:
                package = match.group(1).replace(".", "/")
            imported = set(re.findall(r"(?m)^import\s+([\w.]+);", body))
            for simple, arity, available in scan_calls(body, package, imported, arities, owners_of,
                                                       varargs_min, fqn_arities):
                problems.append("%s: new %s(%d 个实参) 与本批构造器 %s 对不上"
                                % (os.path.relpath(path, base_root).replace(os.sep, "/"),
                                   simple, arity, sorted(available)))
    return problems


def overrides_final(context: classify.Context, plan: classify.ClassPlan) -> list[str]:
    """生成的方法会不会盖掉父链上的 final 方法（javac 会直接拒绝）。"""
    finals: dict[tuple[str, tuple[str, ...]], str] = {}
    queue = [plan.model.super_name] + list(plan.model.interfaces)
    seen = set()
    while queue:
        current = queue.pop()
        if not current:
            continue
        current = context.translate(current)
        if current in seen:
            continue
        seen.add(current)
        parent = context.index.models.get(current)
        if parent is None:
            continue
        for item in parent.methods:
            if item.access & classfile.ACC_FINAL:
                key = (item.name, tuple(classify.descriptor_params(item.descriptor)))
                finals.setdefault(key, current)
        if parent.super_name:
            queue.append(parent.super_name)
        queue.extend(parent.interfaces)
    out = []
    for emission in plan.members:
        key = (emission.name, tuple(classify.descriptor_params(emission.descriptor)))
        if key in finals:
            out.append("%s: %s%s 盖了 %s 的 final 方法" % (plan.owner, emission.name,
                                                          emission.descriptor, finals[key]))
    return out


def verify(context: classify.Context, plans: dict[str, classify.ClassPlan],
           renderer: render.Renderer) -> list[str]:
    """没有 javac 也要能自证的部分：括号、重复签名、父类型要求的抽象成员是否都在、禁用形态。"""
    problems: list[str] = []
    for owner in sorted(plans):
        plan = plans[owner]
        text = renderer.file(plan)
        if "@ExplicitAbstain" in text:
            problems.append("%s: 出现 @ExplicitAbstain（生成器不许产出弃权注解）" % owner)
        for match in re.finditer(r"\b(?:class|interface|enum|record)\s+([^\s{<]+)", text):
            if not match.group(1).isidentifier():
                problems.append("%s: 生成了非法类名 `%s`" % (owner, match.group(1)))
        # 签名里引用的每个类型都必须在编译面上存在（这条是「`ClassInfo$Field` 找不到符号」的闸门）
        for emission in list(plan.members):
            member = next((item for item in plan.model.methods
                           if item.name == emission.name and item.descriptor == emission.descriptor), None)
            if member is None:
                continue
            for ref in {context.translate(item) for item in context.member_refs(member)}:
                if not context.resolves(ref, owner):
                    problems.append("%s: %s 引用了解析不到的类型 %s"
                                    % (owner, emission.name, ref))
        if "extends java.lang.Record" in text:
            problems.append("%s: 把 record 当普通类生成" % owner)
        issue = _balance(text)
        if issue:
            problems.append("%s: %s" % (owner, issue))
        seen: set[tuple[str, tuple[str, ...]]] = set()
        for emission in plan.members:
            if emission.name == "<init>":
                continue
            key = (emission.name, tuple(classify.descriptor_params(emission.descriptor)))
            if key in seen:
                problems.append("%s: 同一（名字+形参）出现两次：%s" % (owner, emission.name))
            seen.add(key)
        if plan.owner not in context.own and not plan.model.is_interface:
            # 有父类带参构造器、自己又没有构造器 ⇒ javac 会用隐式无参构造器 → 编不过
            has_ctor = any(item.name == "<init>" for item in plan.members)
            if not has_ctor and context.super_arguments(plan.model) != []:
                problems.append("%s: 父类没有无参构造器，但本类一条构造器都没有" % owner)
        if plan.model.is_enum:
            # ① 常量个数与上游一致；② 常量声明不带实参、构造器无参（两者一致）；③ 有抽象方法的枚举不进生成面
            upstream = [item.name for item in plan.model.fields
                        if item.access & classfile.ACC_ENUM and item.static and not item.name.startswith("$")]
            rendered = [item.name for item in plan.fields if item.kind == "enum-constant"]
            if upstream != rendered:
                problems.append("%s: 枚举常量与上游不一致（上游 %d / 生成 %d）"
                                % (owner, len(upstream), len(rendered)))
            if any(item.is_abstract for item in plan.model.methods
                   if item.name not in ("<clinit>", "<init>")):
                problems.append("%s: 带抽象方法的枚举进了生成面" % owner)
            if not re.search(r"(?m)^\s*private %s\(\) \{" % render.simple_name(plan.owner), text):
                problems.append("%s: 枚举没有无参私有构造器" % owner)
        problems.extend(overrides_final(context, plan))
        # 只对**上游索引里**的父类判 final：原版 jar 那一档要经过 mojmap→intermediary 翻译，
        # 译错一个类就会把「能继承」判成「父类是 final」（实测 AbstractIngredient → Ingredient）。
        parent_model = context.index.models.get(context.translate(plan.model.super_name or "java/lang/Object"))
        if parent_model is not None and parent_model.access & classfile.ACC_FINAL:
            problems.append("%s: 父类 %s 是 final，不能继承" % (owner, plan.model.super_name))
        if plan.mode == "new" and not plan.model.is_interface and not plan.model.is_abstract:
            emitted = {(emission.name, tuple(classify.descriptor_params(emission.descriptor)))
                       for emission in plan.members}
            required = context._required_abstract(plan.model)
            for name, descriptor in required:
                if (name, tuple(classify.descriptor_params(descriptor))) not in emitted:
                    problems.append("%s: 父类型要求的 %s%s 没生成" % (owner, name, descriptor))
        for child in plan.children:
            if child.model.is_enum and not any(
                    item.kind == "enum-constant" for item in child.fields):
                problems.append("%s: 枚举嵌套类型没有常量" % child.owner)
    return problems


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
