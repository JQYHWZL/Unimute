package net.fabricmc.loader.impl.lib.sat4j.minisat.core;

public abstract class Solver extends java.lang.Object implements net.fabricmc.loader.impl.lib.sat4j.minisat.core.ICDCL, net.fabricmc.loader.impl.lib.sat4j.specs.ISolverService {
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addClause(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#addClause(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }

    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addConstr(net.fabricmc.loader.impl.lib.sat4j.specs.Constr a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#addConstr(Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }

    public void analyze(net.fabricmc.loader.impl.lib.sat4j.specs.Constr a0, net.fabricmc.loader.impl.lib.sat4j.minisat.core.Pair a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#analyze(Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/Pair;)V");
    }

    public void claBumpActivity(net.fabricmc.loader.impl.lib.sat4j.specs.Constr a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#claBumpActivity(Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;)V");
    }

    public void clearLearntClauses() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#clearLearntClauses()V");
    }

    public net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt createBlockingClauseForCurrentModel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#createBlockingClauseForCurrentModel()Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;");
    }

    public net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt dimacs2internal(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#dimacs2internal(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;");
    }

    public void expireTimeout() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#expireTimeout()V");
    }

    public net.fabricmc.loader.impl.lib.sat4j.minisat.core.DataStructureFactory getDSFactory() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#getDSFactory()Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/DataStructureFactory;");
    }

    public java.lang.String getLogPrefix() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#getLogPrefix()Ljava/lang/String;");
    }

    public net.fabricmc.loader.impl.lib.sat4j.minisat.core.IOrder getOrder() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#getOrder()Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/IOrder;");
    }

    public void learn(net.fabricmc.loader.impl.lib.sat4j.specs.Constr a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#learn(Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;)V");
    }

    public void printLearntClausesInfos(java.io.PrintWriter a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#printLearntClausesInfos(Ljava/io/PrintWriter;Ljava/lang/String;)V");
    }

    public void printStat(java.io.PrintWriter a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#printStat(Ljava/io/PrintWriter;Ljava/lang/String;)V");
    }

    public final net.fabricmc.loader.impl.lib.sat4j.specs.Constr propagate() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#propagate()Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;");
    }

    public void reset() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#reset()V");
    }

    public final void setDataStructureFactory(net.fabricmc.loader.impl.lib.sat4j.minisat.core.DataStructureFactory a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setDataStructureFactory(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/DataStructureFactory;)V");
    }

    public void setLearnedConstraintsDeletionStrategy(net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setLearnedConstraintsDeletionStrategy(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/LearnedConstraintsDeletionStrategy;)V");
    }

    public void setLearningStrategy(net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearningStrategy a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setLearningStrategy(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/LearningStrategy;)V");
    }

    public void setRestartStrategy(net.fabricmc.loader.impl.lib.sat4j.minisat.core.RestartStrategy a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setRestartStrategy(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/RestartStrategy;)V");
    }

    public void setSimplifier(net.fabricmc.loader.impl.lib.sat4j.minisat.core.ISimplifier a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setSimplifier(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/ISimplifier;)V");
    }

    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#toString()Ljava/lang/String;");
    }

    public java.lang.String toString(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#toString(Ljava/lang/String;)Ljava/lang/String;");
    }

    public net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt unsatExplanation() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#unsatExplanation()Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;");
    }
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.ISimplifier EXPENSIVE_SIMPLIFICATION;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.ISimplifier EXPENSIVE_SIMPLIFICATION_WLONLY;
    public static final net.fabricmc.loader.impl.lib.sat4j.minisat.core.ISimplifier NO_SIMPLIFICATION = null;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.ISimplifier SIMPLE_SIMPLIFICATION;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy activity_based;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy activity_based_low_memory;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy age_based;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy lbd_based;
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy size_based;
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addAtLeast(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#addAtLeast(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;I)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addAtMost(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#addAtMost(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;I)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }
    public net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt analyzeFinalConflictInTermsOfAssumptions(net.fabricmc.loader.impl.lib.sat4j.specs.Constr a0, net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#analyzeFinalConflictInTermsOfAssumptions(Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;I)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;");
    }
    public boolean assume(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#assume(I)Z");
    }
    public int currentDecisionLevel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#currentDecisionLevel()I");
    }
    public final int decisionLevel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#decisionLevel()I");
    }
    public boolean enqueue(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#enqueue(I)Z");
    }
    public boolean enqueue(int a0, net.fabricmc.loader.impl.lib.sat4j.specs.Constr a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#enqueue(ILnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;)Z");
    }
    public int getPropagationLevel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#getPropagationLevel()I");
    }
    public boolean isSatisfiable() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#isSatisfiable()Z");
    }
    public boolean isSatisfiable(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#isSatisfiable(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;)Z");
    }
    public boolean isSatisfiable(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#isSatisfiable(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;Z)Z");
    }
    public boolean isSolverKeptHot() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#isSolverKeptHot()Z");
    }
    public boolean isVerbose() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#isVerbose()Z");
    }
    public int[] model() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#model()[I");
    }
    public boolean model(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#model(I)Z");
    }
    public int[] modelWithInternalVariables() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#modelWithInternalVariables()[I");
    }
    public int nVars() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#nVars()I");
    }
    public int nextFreeVarId(boolean a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#nextFreeVarId(Z)I");
    }
    public int[] primeImplicant() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#primeImplicant()[I");
    }
    public boolean primeImplicant(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#primeImplicant(I)Z");
    }
    public int realNumberOfVariables() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#realNumberOfVariables()I");
    }
    public boolean removeConstr(net.fabricmc.loader.impl.lib.sat4j.specs.IConstr a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#removeConstr(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;)Z");
    }
    public boolean removeSubsumedConstr(net.fabricmc.loader.impl.lib.sat4j.specs.IConstr a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#removeSubsumedConstr(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;)Z");
    }
    public void setNeedToReduceDB(boolean a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setNeedToReduceDB(Z)V");
    }
    public void setTimeout(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#setTimeout(I)V");
    }
    public boolean simplifyDB() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#simplifyDB()Z");
    }
    public void unset(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#unset(I)V");
    }
    public void varBumpActivity(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#varBumpActivity(I)V");
    }
    public Solver(net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearningStrategy a0, net.fabricmc.loader.impl.lib.sat4j.minisat.core.DataStructureFactory a1, net.fabricmc.loader.impl.lib.sat4j.minisat.core.IOrder a2, net.fabricmc.loader.impl.lib.sat4j.minisat.core.RestartStrategy a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#<init>(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/LearningStrategy;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/DataStructureFactory;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/IOrder;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/RestartStrategy;)V");
    }
    public Solver(net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearningStrategy a0, net.fabricmc.loader.impl.lib.sat4j.minisat.core.DataStructureFactory a1, net.fabricmc.loader.impl.lib.sat4j.minisat.core.SearchParams a2, net.fabricmc.loader.impl.lib.sat4j.minisat.core.IOrder a3, net.fabricmc.loader.impl.lib.sat4j.minisat.core.RestartStrategy a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#<init>(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/LearningStrategy;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/DataStructureFactory;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/SearchParams;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/IOrder;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/RestartStrategy;)V");
    }
    public Solver(net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearningStrategy a0, net.fabricmc.loader.impl.lib.sat4j.minisat.core.DataStructureFactory a1, net.fabricmc.loader.impl.lib.sat4j.minisat.core.SearchParams a2, net.fabricmc.loader.impl.lib.sat4j.minisat.core.IOrder a3, net.fabricmc.loader.impl.lib.sat4j.minisat.core.RestartStrategy a4, net.fabricmc.loader.impl.lib.sat4j.specs.ILogAble a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#<init>(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/LearningStrategy;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/DataStructureFactory;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/SearchParams;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/IOrder;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/RestartStrategy;Lnet/fabricmc/loader/impl/lib/sat4j/specs/ILogAble;)V");
    }

    public Solver() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor Solver#<init>()V");
    }
}
