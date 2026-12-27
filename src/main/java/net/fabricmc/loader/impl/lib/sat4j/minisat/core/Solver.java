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

    public net.fabricmc.loader.impl.lib.sat4j.specs.Constr propagate() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#propagate()Lnet/fabricmc/loader/impl/lib/sat4j/specs/Constr;");
    }

    public void reset() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/minisat/core/Solver#reset()V");
    }

    public void setDataStructureFactory(net.fabricmc.loader.impl.lib.sat4j.minisat.core.DataStructureFactory a0) {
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
}
