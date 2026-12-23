#!/usr/bin/env python3
"""合层面扫描器的自检：四类各一条「真冲突必须报」+ 一条「不冲突必须放行」+ 一条「给不出见证降级」。

不读 jar，只喂合成的声称。用途：改判据时先跑它，红了就是改坏了规则，与语料无关。

用法：python selftest.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scan45 as S

FAILED = []


def check(name, condition, detail=''):
    if condition:
        print('ok   ', name)
    else:
        print('FAIL ', name, detail)
        FAILED.append(name)


def at_rule(artifact, access, final, descriptor=''):
    return {'artifact': artifact, 'source': 'META-INF/accesstransformer.cfg', 'line': 1,
            'raw': access + ' ' + artifact, 'access': access, 'final': final,
            'target': 'net.minecraft.world.item.Item', 'member': 'm_1_',
            'descriptor': descriptor, 'kind': 'METHOD' if descriptor else 'FIELD'}


def mixin_claim(artifact, kind, at_kind='', at_target='', ordinal=-1, priority=1000,
                method='m_1_()V', target='net.minecraft.class_1'):
    return {'artifact': artifact, 'mixin': 'x/Mixin', 'target': target,
            'mixin_method': 'handler()V', 'kind': kind, 'method': method,
            'method_stem': 'm_1_', 'at_kind': at_kind, 'at_target': at_target,
            'ordinal': ordinal, 'extra': '', 'config': 'x.mixins.json', 'priority': priority}


def main():
    # 1 AT：+f 与 -f 方向相反 → 冲突
    conflicts, unresolved, _ = S.merge_at([
        at_rule('a.jar', 'public', 'REMOVE', '()V'),
        at_rule('b.jar', 'public', 'ADD', '()V')])
    check('AT 相反 final 必须报', len(conflicts) == 1 and conflicts[0]['kind'] == 'FINAL_CONFLICT',
          conflicts)
    # 1b AT：public 与 public-f 只是放宽幅度不同 → 取宽，放行
    conflicts, _, passes = S.merge_at([
        at_rule('a.jar', 'public', 'KEEP', '()V'),
        at_rule('b.jar', 'protected', 'REMOVE', '()V')])
    check('AT 不同放宽幅度必须放行', not conflicts and passes == 1, (conflicts, passes))

    # 2 Mixin：同一替换型注入点两家 → 冲突
    mod_ids = {'a.jar': 'a', 'b.jar': 'b'}
    conflicts, _, _, _, _ = S.merge_mixins([
        mixin_claim('a.jar', 'REDIRECT', 'INVOKE', 'Lnet/minecraft/class_2;m()V'),
        mixin_claim('b.jar', 'REDIRECT', 'INVOKE', 'Lnet/minecraft/class_2;m()V')], mod_ids)
    check('Mixin 同一替换点必须报', len(conflicts) == 1 and conflicts[0]['kind'] == 'POINT_TAKEOVER',
          conflicts)
    # 2b Mixin：同一可叠加注入点两家 → 放行并留痕
    conflicts, _, stacked, _, _ = S.merge_mixins([
        mixin_claim('a.jar', 'INJECT', 'HEAD', ''),
        mixin_claim('b.jar', 'INJECT', 'HEAD', '')], mod_ids)
    check('Mixin 可叠加点必须放行', not conflicts and stacked == 1, (conflicts, stacked))
    # 2c Mixin：优先级不同 → 让位而不是冲突
    conflicts, _, _, _, resolved = S.merge_mixins([
        mixin_claim('a.jar', 'OVERWRITE', priority=1200),
        mixin_claim('b.jar', 'OVERWRITE', priority=900)], mod_ids)
    check('Mixin 优先级不同必须放行并记录让位', not conflicts and len(resolved) == 1,
          (conflicts, resolved))

    # 3 资源：同 modId 的两件制品不算合并冲突；不同 modId 的同名路径必须报
    conflicts, _, _, _, _ = S.merge_resources(
        {'a.jar': {'assets/minecraft/tex.png': ('assets', 'minecraft')},
         'b.jar': {'assets/minecraft/tex.png': ('assets', 'minecraft')}},
        {'a.jar': 'alpha', 'b.jar': 'beta'})
    check('资源 不同模组同名路径必须报', len(conflicts) == 1, conflicts)
    conflicts, _, _, _, _ = S.merge_resources(
        {'a.jar': {'assets/alpha/tex.png': ('assets', 'alpha')},
         'b.jar': {'assets/alpha/tex.png': ('assets', 'alpha')}},
        {'a.jar': 'alpha', 'b.jar': 'alpha'})
    check('资源 同模组两版本必须放行', not conflicts, conflicts)
    conflicts, _, _, _, _ = S.merge_resources(
        {'a.jar': {'assets/alpha/lang/en_us.json': ('assets', 'alpha')},
         'b.jar': {'assets/alpha/lang/en_us.json': ('assets', 'alpha')}},
        {'a.jar': 'alpha', 'b.jar': 'beta'})
    check('资源 语言文件按并集放行', not conflicts, conflicts)

    # 4 依赖：区间无公共版本是冲突判据；有公共版本的放行；读不懂是未判（我方债）
    check('依赖 区间不相交即为冲突判据',
          not S.ranges_overlap('[1.0,1.2)', '[1.5,)'))
    check('依赖 区间相交则不是冲突判据',
          S.ranges_overlap('[1.0,)', '[1.2,1.5)'))
    deps = [
        {'artifact': 'a.jar', 'owner': 'alpha', 'owner_version': '1', 'dep': 'lib',
         'range': '[1.0,1.2)', 'kind': 'depends'},
        {'artifact': 'b.jar', 'owner': 'beta', 'owner_version': '1', 'dep': 'lib',
         'range': '[1.1,)', 'kind': 'depends'}]
    conflicts, _, _ = S.merge_dependencies(deps, {'lib': '1.1'})
    check('依赖 有共同版本必须放行', not conflicts, conflicts)
    broken = [{'artifact': 'a.jar', 'owner': 'alpha', 'owner_version': '1', 'dep': 'lib',
               'range': '>=banana', 'kind': 'depends'}]
    _, unresolved, _ = S.merge_dependencies(broken, {'lib': '1.1'})
    check('依赖 读不懂必须未判（降级为我方）', len(unresolved) == 1, unresolved)

    # 5 区间求值：上游两种写法都要认
    check('区间 Maven 开区间成立', S.satisfy(['[1,)'], '1.20.1'))
    check('区间 Fabric 并列式成立', S.satisfy(['>=1.20.1', '<1.21'], '1.20.1')
          and not S.satisfy(['>=1.20.1', '<1.21'], '1.21.1'))
    check('区间 尾部预发布标记可读', S.satisfy(['>=1.20.1-'], '1.20.1'))

    print()
    if FAILED:
        print('FAILED: ' + ', '.join(FAILED))
        raise SystemExit(1)
    print('all checks passed')


if __name__ == '__main__':
    main()
