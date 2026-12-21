/**
 * 改写后字节的四类校验：帧可计算、局部变量表、异常表、成员索引。
 *
 * <p>入口只有一个：{@link dev.unimute.inject.verify.ByteVerifier#refuseInvalid}，装配主流程里就那一行调用。
 * 每一类交付前过一遍，坏变换当场带码带步拒绝，而不是拖到 {@code defineClass} 扔 {@code VerifyError}——
 * 那个错在日志里长得像模组崩溃，真相是我们的改写，而玩家只会看到游戏起不来。
 *
 * <h2>失败行是可 grep 的</h2>
 *
 * <p>一条失败必须带齐四样：码、步号、检查项、类与方法——
 * {@code INJECTION_OUTPUT_INVALID step=4 check=member-index class=com/example/Host detail=…}。
 * 四样缺一样，读日志的人下一步只能把改写前后两份字节都读出来人工比。
 *
 * <h2>步号是契约</h2>
 *
 * <p>步号写死在 {@link dev.unimute.inject.verify.VerifyCheck} 上（帧 1、局部变量表 2、异常表 3、
 * 成员索引 4），只许在末尾追加，不许改既有项的数：四个检查项不许互相顶替，而「第几步坏」正是
 * 这条记录表唯一的定位手段。
 *
 * <h2>判不了不是通过</h2>
 *
 * <p>类表里没有那个类型的字节时，这一项记 {@link dev.unimute.inject.verify.VerifyStep.Result#UNJUDGED}
 * 并计数、并打印：记成通过是撒谎，记成失败是把我们自己的视野缺口算成改写写坏了（本项目在这个形态上
 * 误判过四次，每次结论都指向模组，而模组是对的）。
 */
package dev.unimute.inject.verify;
