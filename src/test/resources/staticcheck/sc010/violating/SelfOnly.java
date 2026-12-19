package staticcheck.sc010.violating;

/** 正向：本包有同名类型、但本文件没 import 另一个包的同名类——裸名只能指本包那一个，不判。 */
class SelfOnly {

    private PublicType field;

    static SelfOnly of() {
        return new SelfOnly();
    }
}
