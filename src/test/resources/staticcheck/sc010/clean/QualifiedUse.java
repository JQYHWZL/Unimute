package staticcheck.sc010.clean;

/** 正向 2：全限定名（MappingProfile 那四处就是这种写法），不判。 */
class QualifiedUse {

    private staticcheck.sc010.other.PublicType field;

    private staticcheck.sc010.other.PublicType[] array;
}
