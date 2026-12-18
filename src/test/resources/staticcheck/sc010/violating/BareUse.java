package staticcheck.sc010.violating;

/** 反例：本包只写裸名 PublicType，既没有 import 也没有全限定名。 */
class BareUse {

    private PublicType field; // expect: SC010
}
