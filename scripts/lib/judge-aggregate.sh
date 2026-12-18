#!/usr/bin/env bash
# 判定面读数的聚合逻辑：**只有这一份**。
#
# 为什么抽出来：分片跑时 `judge-corpus.sh` 每片各写自己的 summary，最后由 `judge-merge.sh`
# 从**合并后**的那一份重算 codes/table。两边若各写一份聚合逻辑，同一个码会在几片里各计一次，
# 计数翻倍而报表完全看不出来；抽成一份 lib、两边 `source`，就无法各算各的。
#
# 本文件只定义函数，不执行任何副作用；调用方负责给 summary 路径与输出目录。

summarize() { # $1 summary.tsv $2 标题
  local summary=$1 title=$2
  awk -F'\t' -v title="$title" 'NR>1 { total++; klass[$2]++ }
    END {
      printf "%s\n", title
      printf "口径：**只判不装载**（plan 阶段），PLAN_OK 不可与验收（装载）的 PASS 比较；\n"
      printf "      PLAN_OK 只给全量欠账 gaps=0 的干净件（注入面没评估过的行记 NOT_MEASURED）；\n"
      printf "      PLAN_PARTIAL（gaps>0）记 REFUSED（我方债），不进分子；\n"
      printf "      REFUSED_MOD_* = 四类非我方问题（模组冲突 / 重名 / 重复模组 / 不正常依赖）；\n"
      printf "      NOT_RUN = stdout 里没有判决行，记「没跑起来」，不是「被拒绝」；\n"
      printf "      NOT_MEASURED = 判决 PASS 但注入面没评估（整批更早阶段被拒）：全量欠账没算过，不进分子。\n"
      printf "total=%d\n", total
      split("PLAN_OK PLAN_PARTIAL REFUSED_OURS REFUSED_MOD_CONFLICT REFUSED_MOD_DEPENDENCY REFUSED_MOD_DEFECT NOT_RUN NOT_MEASURED", order, " ")
      for (i in order) printf "  %-24s %d\n", order[i], klass[order[i]]
    }' "$summary"
}

# 干净件的**名字**要单列：只看「PLAN_OK 3」，没人能回答「哪三件」。判据是 gaps=0，
# 而 gaps 是会随喂表口径变化的（喂了目标命名空间之后，有的件才第一次被看出带债），
# 所以名单必须逐发可见，别让「件数」替人做判断。
plan_ok_names() { # $1 summary.tsv $2 标签
  local summary=$1 label=$2 count
  count=$(awk -F'\t' 'NR>1 && $2=="PLAN_OK"' "$summary" | wc -l | tr -d ' ')
  echo "PLAN_OK 件（$label，$count 件，判据 gaps=0，仅计划阶段）："
  if [ "$count" = 0 ]; then
    echo "  （0 件：本次这一栏没有零缺口件）"
  else
    awk -F'\t' 'NR>1 && $2=="PLAN_OK" { printf "  %s\n", $1 }' "$summary"
  fi
}

aggregate_codes() { # $1 summary.tsv $2 codes.tsv
  awk -F'\t' 'NR>1 { key=$5; if (key=="") key="(none:" $2 ")"; bucket=$4; if (bucket=="") bucket="-"; c[key"\t"bucket]++; files[key"\t"bucket]=files[key"\t"bucket]","$1 }
    END { print "code\tbucket\tcount\tartifacts"; for (k in c) { n=split(k,parts,"\t"); printf "%s\t%s\t%d\t%s\n", parts[1], parts[2], c[k], substr(files[k],2) } }' \
    "$1" | { read -r header; echo "$header"; sort -t$'\t' -k3,3nr; } > "$2"
}
