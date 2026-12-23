# 历史残留：7 条 `capy-ai` 尾注（2026-12-23 主导者裁定）

`scripts/check-commit-trailers.sh` 有一条判据：提交正文里出现 `Co-authored-by: … capy-ai` 就是红——
除非该提交**精确出现在本文件的机器可读段**里。

## 为什么留着不清理

2026-12-23 主导者裁定「先不改写历史」，理由三条（原文归纳）：

1. 当天已经改写过两次历史，**每次改写都要重算冻结链边界**，而那条边界是我们唯一的审计骨架；
   第三次改写的成本明显高于收益。
2. 当时有七条写手线同时往 `main` 推，改写会让所有人立刻非快进，等于把整队停一小时。
3. 这 7 条只在「`before` 解析不到 → 全历史模式」里才会被点到；**普通 push 走区间扫描，是绿的**。

改写排到一个安静窗口再做；届时主导者会提前通知全队停手。

## 规矩（不是「放行尾注」，是「不再对既成事实重复报警」）

- 闸门对这些 sha **精确匹配**，命中时印 `TRAILER_CHECK kind=legacy-trailer sha=… line=…`，
  计入摘要的 `legacy=N`，**不计入 `trailers=`，不导致失败**。
- **其余任何提交命中尾注仍然红。** 新增一行到下面这段，必须由主导者批（它就是豁免名单，
  写进去等于永久放行该提交）。
- 清单本身也要能被复核：每条都写 sha、日期、当时的提交标题，照着 `git show <sha>` 能对回原文。

## 机器可读段（闸门只认这一段；每行第一个 40 位 sha）

<!-- legacy-trailers:begin -->
0a47e6ba631a76955ffdea1884e67eae1adc6d7b 2026-12-22 fix(boot): --version 走三态，缺席哨兵不再进标题与品牌串（审②A5）
3c5f83b5ae04bfd7e9c5b5a0f4211b0555bae905 2026-12-22 fix(boot): 非法路径那一档只构造证据，去掉 refuseUnparsable 这个名字（审②A4）
a266a9587171dc503d9a9717f7230cbc2aa80226 2026-12-22 fix(boot): 删掉零调用的 holdOnSplash 并改掉指向它的注释（审②A3）
b784ceea69c9ecba1e64055fb21c3868380fbff4 2026-12-22 fix(boot): run 不再声明它抛不出来的 IOException（审②A1）
bd3aff284c0a6165cd534a42c45c5a97a8ecf71f 2026-12-22 fix(boot): 兜底证据里「在哪一段抛的」改成由调用点给事实（审②A2）
e61f7eb2de41fff4be73a190bf2fbe48b65a8795 2026-12-22 test(boot): 给 --unimute-selfcheck 补七行事实与退出码的用例（T5-06）
f199c36c8d44ae3caa496a197e2d063a5f1c7811 2026-12-22 fix(boot): ENTRYPOINT_PENDING_MISMATCH 走崩溃档，不许冒充「模组被拒」（D14）
<!-- legacy-trailers:end -->

## 复现（2026-12-23 本机）

```bash
bash scripts/check-commit-trailers.sh "<一个不存在的 sha>" "$(git rev-parse HEAD)"
# TRAILER_CHECK kind=base-unresolved base=… fallback=full-history
# TRAILER_CHECK kind=legacy-trailer sha=0a47e6ba6… line=Co-authored-by: capy-ai[bot] <…>
# … 共 7 行 …
# TRAILER_CHECK range=FULL..<head> commits=4841 trailers=0 legacy=7 result=OK
```

`trailers=0 legacy=7`：这 7 条被**点名看见**，但不再算失败；`legacy=` 与 `trailers=` 分开计数，
所以「有没有新的尾注」在摘要里仍然一眼可判。
