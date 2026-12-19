package staticcheck.sc010.violating;

/** 本包也声明了一个同名类型：裸名会指到它，而作者想用的多半是 other 包里那个——这正是要拦的歧义。 */
class PublicType {
}
