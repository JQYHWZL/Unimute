package net.fabricmc.loader.impl.lib.sat4j.pb.core;

public abstract class PBSolver extends net.fabricmc.loader.impl.lib.sat4j.minisat.core.Solver implements net.fabricmc.loader.impl.lib.sat4j.pb.IPBSolverService, net.fabricmc.loader.impl.lib.sat4j.pb.core.IPBCDCLSolver {
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addAtLeast(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, net.fabricmc.loader.impl.lib.sat4j.specs.IVec a1, java.math.BigInteger a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#addAtLeast(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVec;Ljava/math/BigInteger;)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }

    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addAtMost(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, net.fabricmc.loader.impl.lib.sat4j.specs.IVec a1, java.math.BigInteger a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#addAtMost(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVec;Ljava/math/BigInteger;)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }

    public net.fabricmc.loader.impl.lib.sat4j.pb.ObjectiveFunction getObjectiveFunction() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#getObjectiveFunction()Lnet/fabricmc/loader/impl/lib/sat4j/pb/ObjectiveFunction;");
    }

    public void setObjectiveFunction(net.fabricmc.loader.impl.lib.sat4j.pb.ObjectiveFunction a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#setObjectiveFunction(Lnet/fabricmc/loader/impl/lib/sat4j/pb/ObjectiveFunction;)V");
    }
    public final net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearnedConstraintsDeletionStrategy objectiveFunctionBased;
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addAtLeast(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#addAtLeast(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;I)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addAtMost(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#addAtMost(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;I)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }
    public net.fabricmc.loader.impl.lib.sat4j.specs.IConstr addPseudoBoolean(net.fabricmc.loader.impl.lib.sat4j.specs.IVecInt a0, net.fabricmc.loader.impl.lib.sat4j.specs.IVec a1, boolean a2, java.math.BigInteger a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#addPseudoBoolean(Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVecInt;Lnet/fabricmc/loader/impl/lib/sat4j/specs/IVec;ZLjava/math/BigInteger;)Lnet/fabricmc/loader/impl/lib/sat4j/specs/IConstr;");
    }
    public int[] primeImplicant() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#primeImplicant()[I");
    }
    public PBSolver(net.fabricmc.loader.impl.lib.sat4j.minisat.core.LearningStrategy a0, net.fabricmc.loader.impl.lib.sat4j.pb.core.PBDataStructureFactory a1, net.fabricmc.loader.impl.lib.sat4j.minisat.core.IOrder a2, net.fabricmc.loader.impl.lib.sat4j.minisat.core.RestartStrategy a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/sat4j/pb/core/PBSolver#<init>(Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/LearningStrategy;Lnet/fabricmc/loader/impl/lib/sat4j/pb/core/PBDataStructureFactory;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/IOrder;Lnet/fabricmc/loader/impl/lib/sat4j/minisat/core/RestartStrategy;)V");
    }

    public PBSolver() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor PBSolver#<init>()V");
    }
}
