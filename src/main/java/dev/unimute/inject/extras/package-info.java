/**
 * MixinExtras 注入器的落地：七族注解（{@code @WrapOperation}、{@code @ModifyExpressionValue}、
 * {@code @WrapWithCondition} v1/v2、{@code @ModifyReturnValue}、{@code @WrapMethod}、
 * {@code @ModifyReceiver}）的解析、落点定位、字节码改写、记录表记录与带码拒绝。
 *
 * <h2>入口只有一个</h2>
 *
 * <p>{@link dev.unimute.inject.extras.ExtrasStage#install} 吃注入引擎的产物、返回新的产物。
 * 接入点是 {@code InjectionEngine#run} 收尾那一行（一处接入，只加一行）。本包不改
 * {@code inject/**} 的任何既有文件：另一条线正在改按槽定位的 {@code @ModifyVariable}，
 * 而解析器接口（{@code InjectionAnnotationParser}）、{@code ParseContext}、{@code MixinScanner}
 * 都是包内可见的，从这里挂进去必须动那些文件。
 *
 * <h2>每族支持到哪一步</h2>
 *
 * <table border="1">
 *   <caption>支持矩阵（写在这里而不是散在代码里）</caption>
 *   <tr><th>注解</th><th>落点</th><th>字节码改写</th></tr>
 *   <tr><td>{@code @WrapOperation}</td>
 *       <td>INVOKE / FIELD / CONSTANT；另可直接写 {@code @Constant} 判别式</td>
 *       <td>是（建 {@code Operation} + 合成桥 + 倒序写调用点）</td></tr>
 *   <tr><td>{@code @ModifyExpressionValue}</td><td>INVOKE / FIELD / CONSTANT</td>
 *       <td>是（栈顶值过处理器）</td></tr>
 *   <tr><td>{@code @ModifyReturnValue}</td><td>RETURN / TAIL</td><td>是（同上一段指令）</td></tr>
 *   <tr><td>{@code @WrapWithCondition} v1/v2</td><td>INVOKE / FIELD</td>
 *       <td>是（处理器返回 false 时整条跳过）</td></tr>
 *   <tr><td>{@code @WrapMethod}</td><td>整方法</td><td>是（原名位置换成包装方法，原体改名）</td></tr>
 *   <tr><td>{@code @ModifyReceiver}</td><td>INVOKE（含接收者的调用）/ FIELD</td>
 *       <td>是（接收者换成处理器返回值，其余实参原样压回）</td></tr>
 *   <tr><td>{@code @ModifyArgs}（Mixin 本家）</td><td>INVOKE</td>
 *       <td>是（生成 {@code Args} 子类载体，整组实参交给处理器）</td></tr>
 * </table>
 *
 * <p><b>slice 与 {@code @At.desc} 口径（自研契约）</b>：单数嵌套 {@code slice = @Slice(id=..., from=..., to=...)}
 * 已承载并复用自研 {@code InstructionRange.resolve} 求闭区间窗口（{@code from} 缺省 {@code HEAD}、{@code to} 缺省 {@code TAIL}，
 * 端点求值失败带码 {@code REFUSED} 绝不退化全方法）；{@code @At.slice="id"} 仅当与本条 slice 显式 {@code id} 相等时放行。
 * 上游多条切片的 {@code slice = {@Slice(...), ...}} 数组（含空数组）按自研契约仍拒绝（{@code SLICE_ARRAY_UNSUPPORTED}）。
 * MixinExtras 族注入点的 {@code @At.desc}（限 {@code INVOKE}/{@code FIELD}，支持 {@code owner/value/ret/args} 显式筛选与 {@code ordinal}）
 * 已承载；{@code @Desc} 的 {@code min/max} 量词、非 {@code "at"} 的 {@code id} 动态选择器引用、端点上的 {@code desc} 仍带码拒绝。
 * 注意：普通注入骨架 {@code AtReader} 对非空 {@code desc} 尚未实现（不在本包口径内）。
 *
 * <p><b>其它还没承载的形态</b>（带码拒绝，一行一条，不静默）：{@code @At("NEW")} 与
 * {@code invokedynamic} 的落点（{@code KIND_UNSUPPORTED}）、slice 端点 {@code shift} 与 {@code :ALL} 说明符、
 * 处理器末尾的 sugar 形参（{@code @Local}/{@code @Share}，{@code HANDLER_SHAPE_UNSUPPORTED}）。
 * 这些拒绝都写「我们的缺口」，因为声明本身是上游合法写法。
 *
 * <h2>上游依据（哪一条语义是从哪儿抄的）</h2>
 *
 * <ul>
 *   <li>{@code @WrapOperation} 的处理器签名 = <b>被包指令的全部有效实参 + {@code Operation}</b>，末尾可选
 *       目标方法形参：上游 wiki《WrapOperation》的「Handler Methods」表逐行如此（非静态调用含接收者、
 *       写字段含新值、静态调用没有接收者）。</li>
 *   <li>{@code Operation} 自 0.3.22 起是 {@code @FunctionalInterface R call(Object... args)}
 *       （上游 {@code injector/wrapoperation/Operation.java}），所以调用点用
 *       {@code LambdaMetafactory} 生成，实参按 {@code Object[]} 传进去——见上游
 *       {@code utils/OperationUtils#makeOperation}。</li>
 *   <li>{@code @ModifyExpressionValue} 在落点指令<b>之后</b>插「值过处理器」；{@code @ModifyReturnValue}
 *       在 {@code *RETURN} <b>之前</b>插同一段（上游两个 Injector 的 {@code injectValueModifier} /
 *       {@code injectReturnValueModifier} 逐条可比），宽值用 {@code DUP_X2}+{@code POP}、窄值用
 *       {@code SWAP} 把 {@code this} 换到值前面。</li>
 *   <li>{@code ordinal} 缺省 -1 = <b>全部匹配</b>；{@code require} 缺省 -1（用配置值，配置缺省 0 =
 *       fail-soft）。这两条上游写在注解 javadoc 与 {@code MixinConfig#defaultRequireValue} 里。</li>
 * </ul>
 *
 * <h2>三种结局</h2>
 *
 * <p>{@code APPLIED}（写了几处、落在第几条指令）/ {@code SKIPPED}（命中 0 处且计数允许，detail 里明写
 * 「命中 0 处」）/ {@code REFUSED}（带码 + 人话）。没有第四种：<b>静默少做不合法</b>。
 */
package dev.unimute.inject.extras;
