package staticcheck.sc010.violating;

import staticcheck.sc010.other.PublicType;

/** 反例：本包也有同名类型（遮蔽），这里 import 的是另一个包的 PublicType，裸名却只能指到本包那一个。 */
class BareUse {

    private PublicType field; // expect: SC010
}
