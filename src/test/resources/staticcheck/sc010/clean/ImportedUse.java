package staticcheck.sc010.clean;

import staticcheck.sc010.other.PublicType;

/** 正向 1：写了 import 就是明确指名，不判。 */
class ImportedUse {

    private PublicType field;
}
