package staticcheck.sc010.violating;

/** 反例：本包有同名类型 PublicType（遮蔽风险），这里写裸名，看不出要的是哪一个。 */
class BareUse {

    private PublicType field; // expect: SC010
}
