#!/usr/bin/env python3
"""45 件真实制品的合层面扫描：四类冲突（AT / Mixin / 资源 / 依赖闭包）。

纯 Python 标准库，只读 jar，不起 JVM。规则与 `docs/merge-layer.md` 一一对应。
输出：
  - counts.json    四类的命中数 / 放行数 / 未判数
  - conflicts.tsv  每条冲突：类别、双方、对象、见证
  - unresolved.tsv 每条「判不了」：这是我们自己的债，不是模组的
用法：python scan45.py [语料目录] [输出目录]
"""
import io
import json
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import classfile

CORPUS = os.path.expanduser('~/.capy/work/corpus1201')

# 我们答的身份版本（与 contracts 的版本表同一口径，见 docs/merge-layer.md §4）
IDENTITY = {
    'minecraft': '1.20.1',
    'forge': '47.4.28',
    'neoforge': '47.1.0',
    'fabricloader': '0.15.0',
    'fabric': '0.92.12',
    'java': '17',
}

# 每件制品自带的描述符：它们各自属于「自己那个包」，不参与跨制品合并。
PER_ARTIFACT = {
    'pack.mcmeta', 'fabric.mod.json', 'META-INF/mods.toml', 'META-INF/neoforge.mods.toml',
    'META-INF/MANIFEST.MF', 'assets/.mcassetsroot', 'pack.png',
}

# 共享命名空间：这些 ns 下的同名路径是多资源合并（标签、常见约定），不是覆盖。
SHARED_NS = {'c', 'forge', 'neoforge', 'minecraft', 'fabric', 'fabric-api', 'common'}
# 只有约定命名空间下的同名路径按并集对待；assets/minecraft/** 这类是资源覆盖（单资源查询）。
CONVENTION_NS = {'c', 'forge', 'neoforge', 'common'}

TAKEOVER_KINDS = {'REDIRECT', 'MODIFYCONSTANT', 'MODIFYARG', 'MODIFYARGS', 'MODIFYVARIABLE'}
STACKED_KINDS = {'INJECT', 'MODIFYRETURNVALUE', 'MODIFYRECEIVER', 'WRAPOPERATION', 'WRAPWITHCONDITION'}
EXCLUSIVE_KINDS = {'OVERWRITE'}


def open_jar(data):
    return zipfile.ZipFile(io.BytesIO(data))


def entries(jar):
    return [(info.filename, info) for info in jar.infolist() if not info.is_dir()]


def walk_artifacts(path, name):
    with open(path, 'rb') as fh:
        data = fh.read()
    yield from walk_artifacts_blob(open_jar(data), name, 0)


def walk_artifacts_blob(jar, name, depth):
    """嵌套 jar 各算一件制品（与 NestedModules 同一口径）。"""
    yield name, jar
    if depth >= 2:
        return
    for entry, info in entries(jar):
        if not entry.lower().endswith('.jar'):
            continue
        try:
            nested = open_jar(jar.read(entry))
        except Exception:
            continue
        yield from walk_artifacts_blob(nested, name + '!/' + entry, depth + 1)


# ---------------------------------------------------------------- 版本区间
#
# 口径：Forge 用 Maven 区间（[1.20,1.21) / [1,) / [1.0]），Fabric 用谓词（>= / > / <= / < / = /
# ~ / ^ / x 通配 / 空格并列 / || 取或）。两种都是**上游原有语义**，我们只负责求值，不发明语法。

def parse_version(text):
    parts = []
    for chunk in re.split(r'[._+-]', text.strip()):
        if not chunk:
            continue
        if chunk.isdigit():
            parts.append((1, int(chunk), ''))
        else:
            parts.append((0, 0, chunk))
    return tuple(parts)


def cmp_version(left, right):
    a, b = parse_version(left), parse_version(right)
    for x, y in zip(a, b):
        if x != y:
            return -1 if x < y else 1
    if len(a) == len(b):
        return 0
    return -1 if len(a) < len(b) else 1


class Unparseable(Exception):
    pass


class Constraint:
    """一条合取项：下界/上界（任一侧可空），或「前缀匹配」（1.20.x 这类通配）。"""

    __slots__ = ('lo', 'lo_incl', 'hi', 'hi_incl', 'prefix')

    def __init__(self, lo=None, lo_incl=False, hi=None, hi_incl=False, prefix=None):
        self.lo, self.lo_incl, self.hi, self.hi_incl, self.prefix = lo, lo_incl, hi, hi_incl, prefix

    def contains(self, version):
        if self.prefix is not None:
            return version == self.prefix.rstrip('.') or version.startswith(self.prefix)
        if self.lo is not None:
            order = cmp_version(version, self.lo)
            if order < 0 or (order == 0 and not self.lo_incl):
                return False
        if self.hi is not None:
            order = cmp_version(version, self.hi)
            if order > 0 or (order == 0 and not self.hi_incl):
                return False
        return True

    def intersect(self, other):
        lo, lo_incl = self.lo, self.lo_incl
        if other.lo is not None:
            if lo is None:
                lo, lo_incl = other.lo, other.lo_incl
            else:
                order = cmp_version(other.lo, lo)
                if order > 0:
                    lo, lo_incl = other.lo, other.lo_incl
                elif order == 0:
                    lo_incl = lo_incl and other.lo_incl
        hi, hi_incl = self.hi, self.hi_incl
        if other.hi is not None:
            if hi is None:
                hi, hi_incl = other.hi, other.hi_incl
            else:
                order = cmp_version(other.hi, hi)
                if order < 0:
                    hi, hi_incl = other.hi, other.hi_incl
                elif order == 0:
                    hi_incl = hi_incl and other.hi_incl
        if lo is not None and hi is not None:
            order = cmp_version(lo, hi)
            if order > 0 or (order == 0 and not (lo_incl and hi_incl)):
                return None
        return Constraint(lo=lo, lo_incl=lo_incl, hi=hi, hi_incl=hi_incl)

    def text(self):
        if self.prefix is not None:
            return self.prefix + 'x'
        return ('[' if self.lo_incl else '(') + (self.lo or '') + ',' + (self.hi or '')             + (']' if self.hi_incl else ')')


def parse_term(token):
    match = re.match(r'^(>=|<=|>|<|=|~|\^)?(.*)$', token)
    operator, version = match.group(1) or '=', match.group(2).strip()
    if version.endswith('-'):
        version = version[:-1]
    if not version:
        raise Unparseable(token)
    if re.fullmatch(r'[xX*]|[0-9][0-9A-Za-z._+-]*[xX*]', version):
        prefix = version.rstrip('xX*').rstrip('.')
        return Constraint(prefix=(prefix + '.') if prefix else None) if prefix else Constraint()
    if not re.match(r'^[0-9]', version):
        raise Unparseable(token)
    if operator == '>=':
        return Constraint(lo=version, lo_incl=True)
    if operator == '>':
        return Constraint(lo=version)
    if operator == '<=':
        return Constraint(hi=version, hi_incl=True)
    if operator == '<':
        return Constraint(hi=version)
    if operator == '=':
        return Constraint(lo=version, lo_incl=True, hi=version, hi_incl=True)
    if operator in ('~', '^'):
        segments = version.split('.')
        if operator == '^':
            boundary = [str(int(segments[0]) + 1)]
        elif len(segments) >= 3:
            boundary = segments[:-2] + [str(int(segments[-2]) + 1)]
        else:
            boundary = [str(int(segments[0]) + 1)]
        return Constraint(lo=version, lo_incl=True, hi='.'.join(boundary))
    raise Unparseable(token)


def parse_range(text):
    """一条区间表达式 → 合取项清单；读不懂抛 Unparseable。`*` 与空串是「无约束」。"""
    text = (text or '').strip()
    if not text or text == '*':
        return []
    if text[0] in '[(':
        if text[-1] not in '])':
            raise Unparseable(text)
        body = text[1:-1]
        if ',' not in body:
            if text[0] == '[' and text[-1] == ']' and body.strip():
                version = body.strip()
                return [Constraint(lo=version, lo_incl=True, hi=version, hi_incl=True)]
            raise Unparseable(text)
        lo, hi = body.split(',', 1)
        return [Constraint(lo=lo.strip() or None, lo_incl=text[0] == '[',
                           hi=hi.strip() or None, hi_incl=text[-1] == ']')]
    return [parse_term(token) for token in text.split() if token]


def split_disjunction(text):
    return [part for part in (piece.strip() for piece in text.split('||')) if part]


def satisfy(ranges, version):
    """合取：ranges 里每一条都要成立（每条内部是合取项清单）。"""
    for text in ranges:
        terms = parse_range(text)
        if not all(term.contains(version) for term in terms):
            return False
    return True


def conjunction_overlaps(left_terms, right_terms):
    """两组合取项是否有公共版本。通配前缀判不了粒度，按「可能重叠」保守处理。"""
    if any(term.prefix is not None for term in left_terms + right_terms):
        return True
    current = Constraint()
    for term in left_terms + right_terms:
        current = current.intersect(term)
        if current is None:
            return False
    return True


def ranges_overlap(left_range, right_range):
    """两个区间表达式（含 || 析取）是否有公共版本。"""
    for left in split_disjunction(left_range):
        left_terms = parse_range(left)
        for right in split_disjunction(right_range):
            if conjunction_overlaps(left_terms, parse_range(right)):
                return True
    return False


def constraint_text(terms):
    if not terms:
        return '*'
    return ' '.join(term.text() for term in terms)


# ---------------------------------------------------------------- AT

RANK = {'private': 0, 'default': 1, 'protected': 2, 'public': 3}


def at_rules(artifact, jar):
    out = []
    for entry, info in entries(jar):
        if not entry.lower().endswith('accesstransformer.cfg'):
            continue
        try:
            text = jar.read(entry).decode('utf-8', 'replace')
        except Exception:
            continue
        for number, raw in enumerate(text.splitlines(), 1):
            line = raw.split('#', 1)[0].strip()
            if not line:
                continue
            parts = line.split()
            if len(parts) < 2:
                out.append({'artifact': artifact, 'source': entry, 'line': number,
                            'raw': raw.strip(), 'defect': 'SHORT_LINE'})
                continue
            access = parts[0]
            final = 'KEEP'
            if access.endswith('-f'):
                final, access = 'REMOVE', access[:-2]
            elif access.endswith('+f'):
                final, access = 'ADD', access[:-2]
            if access not in RANK:
                out.append({'artifact': artifact, 'source': entry, 'line': number,
                            'raw': raw.strip(), 'defect': 'BAD_ACCESS'})
                continue
            target = parts[1].replace('/', '.')
            member, descriptor = '', ''
            if len(parts) > 2:
                member = parts[2]
                if '(' in member:
                    member, rest = member.split('(', 1)
                    descriptor = '(' + rest
                elif ':' in member:
                    member, descriptor = member.split(':', 1)
            kind = 'CLASS' if not member else ('METHOD' if descriptor.startswith('(') else 'FIELD')
            out.append({'artifact': artifact, 'source': entry, 'line': number, 'raw': raw.strip(),
                        'access': access, 'final': final, 'target': target, 'member': member,
                        'descriptor': descriptor, 'kind': kind})
    return out


def first_origin(rules):
    rule = sorted(rules, key=lambda r: (r['artifact'], r['source'], r['line']))[0]
    return rule['artifact'] + '!' + rule['source'] + ':' + str(rule['line']) + ' ' + rule['raw']


def merge_at(rules):
    conflicts, unresolved, passes = [], [], 0
    groups = {}
    for rule in rules:
        if 'defect' in rule:
            unresolved.append({'subject': 'AT', 'artifact': rule['artifact'],
                               'target': rule['raw'], 'why': 'AT 行不成形（' + rule['defect'] + '）'})
            continue
        groups.setdefault((rule['target'], rule['member'], rule['kind']), []).append(rule)
    for (target, member, kind), group in groups.items():
        descriptors = {rule['descriptor'] for rule in group}
        if kind == 'METHOD' and '' in descriptors:
            artifacts = sorted({rule['artifact'] for rule in group})
            if len(artifacts) > 1:
                unresolved.append({'subject': 'AT', 'artifact': ','.join(artifacts),
                                   'target': target + '#' + member,
                                   'why': '方法规则缺描述符且来源不止一件（同名重载分不开）'})
            continue
        finals = {rule['final'] for rule in group} - {'KEEP'}
        origins = sorted({rule['artifact'] for rule in group})
        if 'ADD' in finals and 'REMOVE' in finals:
            add = [r for r in group if r['final'] == 'ADD']
            remove = [r for r in group if r['final'] == 'REMOVE']
            conflicts.append({
                'subject': 'AT', 'kind': 'FINAL_CONFLICT',
                'artifact_a': ','.join(sorted({r['artifact'] for r in add})),
                'artifact_b': ','.join(sorted({r['artifact'] for r in remove})),
                'target': target + ('#' + member + (descriptors - {''}).pop() if member and descriptors - {''} else ''),
                'witness': ('同一目标 final 方向相反：+f by '
                            + ','.join(sorted({r['artifact'] for r in add})) + ' / -f by '
                            + ','.join(sorted({r['artifact'] for r in remove}))
                            + '；单来源子集各自不冲突，两件同时在场才冲突。原文：'
                            + first_origin(add) + ' | ' + first_origin(remove)),
                'source_a': first_origin(add), 'source_b': first_origin(remove),
            })
        elif len(origins) > 1:
            passes += 1
    return conflicts, unresolved, passes


# ---------------------------------------------------------------- Mixin

def annotation_name(annotation):
    return annotation['type'].rsplit('/', 1)[-1].rstrip(';')


def array_values(value):
    if value is None:
        return []
    return value[1] if value[0] == 'array' else [value]


def string_of(value):
    return value[1] if value is not None and value[0] == 'string' else ''


def int_of(value):
    return value[2] if value is not None and value[0] == 'const' else -1


def target_classes(class_ann):
    out = []
    for name in ('value', 'targets'):
        for item in array_values(class_ann['values'].get(name)):
            if item[0] == 'class':
                out.append(item[1].lstrip('L').rstrip(';').replace('/', '.'))
            elif item[0] == 'string':
                out.append(item[1].replace('/', '.'))
    return out


def method_name(method_text):
    text = method_text
    if text.startswith('L') and ';' in text:
        text = text.split(';', 1)[1]
    for index, char in enumerate(text):
        if char in '([:':
            return text[:index]
    return text


def mixin_claims(artifact, jar):
    claims, unparsed = [], []
    configs = [entry for entry, _ in entries(jar)
               if entry.lower().endswith('.mixins.json') or entry.lower().endswith('.mixin.json')]
    for config in configs:
        try:
            document = json.loads(jar.read(config))
        except Exception as error:
            unparsed.append({'subject': 'MIXIN', 'artifact': artifact, 'target': config,
                             'why': 'mixin 配置不是合法 JSON: %s' % error})
            continue
        package = document.get('package', '')
        for section in ('mixins', 'client', 'server'):
            for class_name in document.get(section) or []:
                path = (package + '.' + class_name).replace('.', '/') + '.class'
                try:
                    parsed = classfile.ClassFile(jar.read(path))
                except KeyError:
                    unparsed.append({'subject': 'MIXIN', 'artifact': artifact, 'target': path,
                                     'why': '配置点名的 mixin 类不在制品里（%s）' % config})
                    continue
                except Exception as error:
                    unparsed.append({'subject': 'MIXIN', 'artifact': artifact, 'target': path,
                                     'why': 'class 解析失败: %s' % error})
                    continue
                mixin_ann = next((a for a in parsed.annotations if annotation_name(a) == 'Mixin'), None)
                if mixin_ann is None:
                    unparsed.append({'subject': 'MIXIN', 'artifact': artifact, 'target': path,
                                     'why': 'mixin 类缺 @Mixin 注解'})
                    continue
                priority = int_of(mixin_ann['values'].get('priority'))
                if priority < -1:
                    priority = 1000
                if priority == -1:
                    priority = 1000
                targets = target_classes(mixin_ann)
                if not targets:
                    unparsed.append({'subject': 'MIXIN', 'artifact': artifact, 'target': path,
                                     'why': '@Mixin 没有可解析的 value/targets'})
                    continue
                for method in parsed.methods:
                    for annotation in method['annotations']:
                        name = annotation_name(annotation).upper()
                        if name not in TAKEOVER_KINDS and name not in STACKED_KINDS \
                                and name not in EXCLUSIVE_KINDS:
                            continue
                        values = annotation['values']
                        at_kind, at_target, ordinal, extra = '', '', -1, ''
                        at = values.get('at')
                        if at is not None:
                            at_ann = array_values(at)[0]
                            if at_ann[0] == 'annotation':
                                at_values = at_ann[1]['values']
                                at_kind = string_of(at_values.get('value'))
                                at_target = string_of(at_values.get('target'))
                                ordinal = int_of(at_values.get('ordinal'))
                        if name == 'MODIFYVARIABLE':
                            extra = 'index=%s name=%s ordinal=%s' % (
                                int_of(values.get('index')), string_of(values.get('name')),
                                int_of(values.get('ordinal')))
                        elif name in ('MODIFYARG', 'MODIFYARGS'):
                            extra = 'index=%s' % int_of(values.get('index'))
                        methods = [string_of(item) for item in array_values(values.get('method'))]
                        for target in targets:
                            for method_text in methods or ['']:
                                claims.append({
                                    'artifact': artifact, 'mixin': path, 'target': target,
                                    'mixin_method': method['name'] + method['desc'],
                                    'kind': name, 'method': method_text,
                                    'method_stem': method_name(method_text),
                                    'at_kind': at_kind, 'at_target': at_target,
                                    'ordinal': ordinal, 'extra': extra, 'config': config,
                                    'priority': priority,
                                })
    return claims, unparsed


def merge_mixins(claims, mod_ids):
    conflicts, unresolved, duplicate, resolved = [], [], [], []
    stacked_claims = {}
    exclusive, points = {}, {}
    for claim in claims:
        if claim['kind'] in EXCLUSIVE_KINDS:
            exclusive.setdefault((claim['target'], claim['mixin_method']), []).append(claim)
            continue
        if not claim['method']:
            continue
        if claim['kind'] in TAKEOVER_KINDS:
            key = (claim['target'], claim['method'], claim['at_kind'], claim['at_target'],
                   claim['ordinal'], claim['extra'])
            points.setdefault(key, []).append(claim)
        elif claim['kind'] in STACKED_KINDS:
            stacked_claims.setdefault((claim['target'], claim['method'], claim['at_kind'],
                                       claim['at_target'], claim['ordinal']), []).append(claim)
    def same_mod(artifacts):
        ids = {mod_ids.get(artifact, '') for artifact in artifacts} - {''}
        return len(ids) == 1

    for key, group in exclusive.items():
        artifacts = sorted({claim['artifact'] for claim in group})
        if len(artifacts) < 2:
            continue
        if same_mod(artifacts):
            duplicate.append(key[0] + '#' + key[1] + ' (' + ','.join(artifacts) + ')')
            continue
        top = max(claim.get('priority', 1000) for claim in group)
        winners = sorted({claim['artifact'] for claim in group if claim.get('priority', 1000) == top})
        if len(winners) < 2:
            resolved.append('%s#%s 优先级 %d 由 %s 生效，%s 按上游语义让位'
                            % (key[0], key[1], top, winners[0],
                               ','.join(a for a in artifacts if a not in winners)))
            continue
        conflicts.append({
            'subject': 'MIXIN', 'kind': 'OVERWRITE_COLLISION',
            'artifact_a': artifacts[0], 'artifact_b': ','.join(artifacts[1:]),
            'target': key[0] + '#' + key[1],
            'witness': ('同一目标方法被 %d 件制品各自 @Overwrite：%s；单件各自可落地，'
                        '两件同时在场时只可能有一份方法体生效'
                        % (len(artifacts), '；'.join(claim['artifact'] + ' ' + claim['mixin']
                                                    for claim in group[:4]))),
            'source_a': group[0]['mixin'], 'source_b': group[-1]['mixin'],
        })
    for key, group in points.items():
        artifacts = sorted({claim['artifact'] for claim in group})
        if len(artifacts) < 2:
            continue
        if same_mod(artifacts):
            duplicate.append('%s#%s @%s ordinal=%s (%s)' % (key[0], key[1], key[2], key[4],
                                                            ','.join(artifacts)))
            continue
        kinds = sorted({claim['kind'] for claim in group})
        conflicts.append({
            'subject': 'MIXIN', 'kind': 'POINT_TAKEOVER',
            'artifact_a': artifacts[0], 'artifact_b': ','.join(artifacts[1:]),
            'target': '%s#%s @%s(%s) ordinal=%s' % (key[0], key[1], key[2], key[3] or '-', key[4]),
            'witness': ('同一注入点被 %d 件制品的 %s 同时占用：%s。该 ordinal 只指向一处指令，'
                        '替换型注入只能生效一条，其余静默落空'
                        % (len(artifacts), ','.join(kinds),
                           '；'.join(claim['artifact'] + ' ' + claim['mixin'] + '(' + claim['mixin_method'] + ')'
                                     for claim in group[:4]))),
            'source_a': group[0]['mixin'], 'source_b': group[-1]['mixin'],
        })
    stacked = sum(1 for group in stacked_claims.values()
                  if len({claim['artifact'] for claim in group}) > 1)
    return conflicts, unresolved, stacked, duplicate, resolved


# ---------------------------------------------------------------- 资源

def resource_paths(jar):
    out = {}
    for entry, info in entries(jar):
        if entry in PER_ARTIFACT:
            if entry == 'pack.mcmeta':
                out[entry] = ('PACK_META', '')
            continue
        if entry.startswith('assets/') or entry.startswith('data/'):
            parts = entry.split('/')
            out[entry] = (parts[0], parts[1] if len(parts) > 2 else '')
    return out


def resource_class(path):
    """按上游消费方式分档（docs/merge-layer.md §3）：合并 / 同 id 覆盖 / 单资源遮蔽。

    判据取自 1.20.1 的读法：标签走 `TagLoader#build`（listResources，多包并集）；
    `ClientLanguage` 合并所有包的 lang；其余 assets 走 `FallbackResourceManager#getResource`
    （单资源，包序末尾胜）；`RecipeManager`/`AdvancementManager` 走 listResources，
    同 id 进同一张表，先到的留、后到的被忽略并打一行日志。
    """
    parts = path.split('/')
    namespace = parts[1] if len(parts) > 2 else ''
    if '/tags/' in path:
        return 'MERGED_TAGS'
    if '/lang/' in path:
        return 'MERGED_LANG'
    if namespace in CONVENTION_NS:
        return 'MERGED_SHARED_NS'
    if path.startswith('data/'):
        return 'DUPLICATE_ID'
    return 'SHADOWED'


def merge_resources(by_artifact, mod_ids):
    providers = {}
    for artifact, paths in by_artifact.items():
        for path in paths:
            providers.setdefault(path, []).append(artifact)
    by_class, pack_meta, same_mod = {}, [], 0
    for path, artifacts in providers.items():
        artifacts = sorted(set(artifacts))
        if path == 'pack.mcmeta':
            pack_meta = artifacts
            continue
        if len(artifacts) < 2:
            continue
        ids = {mod_ids.get(artifact, '') for artifact in artifacts} - {''}
        if len(ids) == 1:
            same_mod += 1
            continue
        kind = resource_class(path)
        by_class.setdefault(kind, []).append({
            'subject': 'RESOURCE', 'kind': kind,
            'artifact_a': artifacts[0], 'artifact_b': ','.join(artifacts[1:]),
            'target': path,
            'witness': ('%s：同名路径被 %d 件制品提供（%s）'
                        % (kind, len(artifacts), ','.join(artifacts))),
            'source_a': path, 'source_b': path,
        })
    conflicts = by_class.get('SHADOWED', []) + by_class.get('DUPLICATE_ID', [])
    merged = len(by_class.get('MERGED_TAGS', [])) + len(by_class.get('MERGED_LANG', []))         + len(by_class.get('MERGED_SHARED_NS', []))
    counts = {kind: len(items) for kind, items in by_class.items()}
    return conflicts, counts, merged, pack_meta, same_mod


# ---------------------------------------------------------------- 依赖

def artifact_identity(jar):
    """(modId, version)；版本里的占位符（${file.jarVersion}）按「没声明」处理。"""
    fabric = read_json(jar, 'fabric.mod.json')
    if isinstance(fabric, dict) and fabric.get('id'):
        return fabric.get('id'), str(fabric.get('version', ''))
    for entry in ('META-INF/mods.toml', 'META-INF/neoforge.mods.toml'):
        try:
            text = jar.read(entry).decode('utf-8', 'replace')
        except Exception:
            continue
        head = text.split('[[mods]]')[-1] if '[[mods]]' in text else text
        match = MOD_ID_RE.search(head)
        if not match:
            continue
        found = VERSION_RE.search(head)
        version = found.group(1) if found else ''
        if '${' in version:
            version = ''
        return match.group(1), version
    return '', ''


def artifact_mod_id(jar):
    return artifact_identity(jar)[0]


def read_json(jar, entry):
    try:
        return json.loads(jar.read(entry))
    except Exception:
        return None


MOD_ID_RE = re.compile(r'^\s*modId\s*=\s*"([^"]+)"', re.M)
VERSION_RE = re.compile(r'^\s*version\s*=\s*"([^"]+)"', re.M)
BLOCK_RE = re.compile(r'\[\[dependencies(?:\.[^\]]*)?\]\](.*?)(?=\n\s*\[\[|\Z)', re.S)


def parse_mods_toml(artifact, text):
    out = []
    owner = ''
    head = text.split('[[mods]]')[-1] if '[[mods]]' in text else text
    match = MOD_ID_RE.search(head) or MOD_ID_RE.search(text)
    if match:
        owner = match.group(1)
    for block in BLOCK_RE.findall(text):
        block = "\n".join(line.split("#", 1)[0] for line in block.splitlines())
        fields = {}
        for key in ('modId', 'mandatory', 'versionRange', 'type'):
            found = re.search(r'^\s*' + key + r'\s*=\s*(.+)$', block, re.M)
            if found:
                fields[key] = found.group(1).strip().strip('"')
        dep = fields.get('modId')
        if not dep:
            continue
        kind = 'depends' if fields.get('mandatory', 'true').lower() != 'false' else 'recommends'
        if 'INCOMPATIBLE' in fields.get('type', '').upper():
            kind = 'breaks'
        out.append({'artifact': artifact, 'owner': owner, 'owner_version': '',
                    'dep': dep, 'range': fields.get('versionRange', '*'), 'kind': kind})
    return out


def dependency_claims(artifact, jar):
    out = []
    fabric = read_json(jar, 'fabric.mod.json')
    if isinstance(fabric, dict):
        owner = fabric.get('id', artifact)
        version = fabric.get('version', '')
        for kind in ('depends', 'breaks', 'conflicts'):
            section = fabric.get(kind) or {}
            if not isinstance(section, dict):
                continue
            for dep, value in section.items():
                if isinstance(value, list):
                    value = ' || '.join(str(item) for item in value)
                out.append({'artifact': artifact, 'owner': owner, 'owner_version': version,
                            'dep': dep, 'range': str(value), 'kind': kind})
    for entry in ('META-INF/mods.toml', 'META-INF/neoforge.mods.toml'):
        try:
            text = jar.read(entry).decode('utf-8', 'replace')
        except KeyError:
            continue
        except Exception:
            continue
        out.extend(parse_mods_toml(artifact, text))
    return out


def split_disjunction(text):
    return [part.strip() for part in text.split('||') if part.strip()]


def merge_dependencies(claims, provided_versions):
    conflicts, unresolved, passes = [], [], 0
    requires = {}
    for claim in claims:
        if claim['kind'] != 'depends':
            continue
        try:
            for part in split_disjunction(claim['range']):
                parse_range(part)
            claim['terms'] = [parse_range(part) for part in split_disjunction(claim['range'])]
        except Unparseable:
            unresolved.append({'subject': 'DEPENDENCY', 'artifact': claim['artifact'],
                               'target': claim['owner'] + ' -> ' + claim['dep'],
                               'why': '版本区间读不懂：' + claim['range']})
            continue
        requires.setdefault(claim['dep'], []).append(claim)

    for dep, group in requires.items():
        candidates = []
        if dep in IDENTITY:
            candidates.append(IDENTITY[dep])
        if dep in provided_versions and provided_versions[dep] not in candidates:
            candidates.append(provided_versions[dep])
        if not candidates:
            continue

        def satisfied_by(subset, version):
            for claim in subset:
                if not any(all(term.contains(version) for term in conjuncts)
                           for conjuncts in claim['terms']):
                    return False
            return True

        def any_candidate(subset):
            return [version for version in candidates if satisfied_by(subset, version)]

        if any_candidate(group):
            if len({claim['artifact'] for claim in group}) > 1:
                passes += 1
            continue
        if not all(any_candidate([claim]) for claim in group):
            # 某一件单独就满足不了本批提供的版本：那是安装侧/它自己的事实，不是两件之间的冲突
            continue
        minimal = []
        for i in range(len(group)):
            for j in range(i + 1, len(group)):
                pair = [group[i], group[j]]
                if len({claim['artifact'] for claim in pair}) < 2:
                    continue
                if ranges_overlap(pair[0]['range'], pair[1]['range']):
                    continue
                minimal = pair
                break
            if minimal:
                break
        if not minimal:
            unresolved.append({'subject': 'DEPENDENCY',
                               'artifact': ','.join(sorted({claim['artifact'] for claim in group})),
                               'target': dep, 'why': '全体无解但没有两件单独成立的子集（缺见证）'})
            continue
        conflicts.append({
            'subject': 'DEPENDENCY', 'kind': 'RANGE_DISJOINT',
            'artifact_a': minimal[0]['artifact'], 'artifact_b': minimal[1]['artifact'],
            'target': dep + ' ∈ ' + ' ∩ '.join(claim['range'] for claim in minimal),
            'witness': ('%s 要 %s %s，%s 要 %s：两个区间没有公共版本，所以无论装哪个版本'
                        '都不可能同时满足；本批实际提供 %s（对前者%s、对后者%s）'
                        % (minimal[0]['artifact'], dep, minimal[0]['range'],
                           minimal[1]['artifact'], minimal[1]['range'], ','.join(candidates) or '(无)',
                           '满足' if any_candidate([minimal[0]]) else '不满足',
                           '满足' if any_candidate([minimal[1]]) else '不满足')),
            'source_a': minimal[0]['owner'], 'source_b': minimal[1]['owner'],
        })
    return conflicts, unresolved, passes


# ---------------------------------------------------------------- 主流程

def main():
    corpus = sys.argv[1] if len(sys.argv) > 1 else CORPUS
    outdir = sys.argv[2] if len(sys.argv) > 2 else os.path.join(
        os.path.dirname(os.path.abspath(__file__)), 'out')
    os.makedirs(outdir, exist_ok=True)
    jars = sorted(name for name in os.listdir(corpus) if name.lower().endswith('.jar'))
    at, claims, resources, deps = [], [], {}, []
    mod_ids = {}
    provided, unparsed = {}, []
    for name in jars:
        try:
            artifacts = list(walk_artifacts(os.path.join(corpus, name), name))
        except Exception as error:
            unparsed.append({'subject': 'ARTIFACT', 'artifact': name, 'target': '(jar)',
                             'why': '制品打不开: %s' % error})
            continue
        for artifact, jar in artifacts:
            try:
                mod_id, mod_version = artifact_identity(jar)
                mod_ids[artifact] = mod_id
                if mod_id and mod_version:
                    provided.setdefault(mod_id, mod_version)
                at.extend(at_rules(artifact, jar))
                nested_claims, nested_unparsed = mixin_claims(artifact, jar)
                claims.extend(nested_claims)
                unparsed.extend(nested_unparsed)
                resources[artifact] = resource_paths(jar)
                for claim in dependency_claims(artifact, jar):
                    deps.append(claim)
                    if claim['owner'] and claim['owner_version']:
                        provided.setdefault(claim['owner'], claim['owner_version'])
            except Exception as error:
                unparsed.append({'subject': 'ARTIFACT', 'artifact': artifact, 'target': '(scan)',
                                 'why': '扫描失败: %s' % error})

    at_conflicts, at_unresolved, at_passes = merge_at(at)
    mixin_conflicts, mixin_unparsed, mixin_stacked, mixin_duplicate, mixin_resolved =         merge_mixins(claims, mod_ids)
    resource_conflicts, resource_counts, resource_merged, pack_meta, resource_same_mod =         merge_resources(resources, mod_ids)
    dep_conflicts, dep_unresolved, dep_passes = merge_dependencies(deps, provided)

    conflicts = at_conflicts + mixin_conflicts + resource_conflicts + dep_conflicts
    with open(os.path.join(outdir, 'conflicts.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('subject\tkind\tartifact_a\tartifact_b\ttarget\twitness\n')
        for item in conflicts:
            fh.write('\t'.join(str(item[key]).replace('\t', ' ') for key in
                               ('subject', 'kind', 'artifact_a', 'artifact_b', 'target', 'witness')) + '\n')
    with open(os.path.join(outdir, 'unresolved.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('subject\tartifact\ttarget\twhy\n')
        for item in at_unresolved + mixin_unparsed + dep_unresolved + unparsed:
            fh.write('\t'.join(str(item.get(key, '')).replace('\t', ' ') for key in
                               ('subject', 'artifact', 'target', 'why')) + '\n')
    counts = {
        'artifacts': len(jars),
        'AT': {'conflicts': len(at_conflicts), 'passes': at_passes,
               'unresolved': len(at_unresolved),
               'rules': len([rule for rule in at if 'defect' not in rule])},
        'MIXIN': {'conflicts': len(mixin_conflicts), 'stacked_points': mixin_stacked,
                  'unresolved': len(mixin_unparsed), 'claims': len(claims),
                  'duplicate_module_points': len(mixin_duplicate),
                  'priority_resolved': len(mixin_resolved)},
        'RESOURCE': {'conflicts': len(resource_conflicts), 'merged_paths': resource_merged,
                     'by_kind': resource_counts, 'pack_meta_artifacts': len(pack_meta),
                     'same_mod_pairs': resource_same_mod},
        'DEPENDENCY': {'conflicts': len(dep_conflicts), 'passes': dep_passes,
                       'unresolved': len(dep_unresolved), 'claims': len(deps)},
    }
    with open(os.path.join(outdir, 'counts.json'), 'w', encoding='utf-8') as fh:
        json.dump(counts, fh, ensure_ascii=False, indent=2)
    print(json.dumps(counts, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
