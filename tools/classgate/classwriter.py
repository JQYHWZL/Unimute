#!/usr/bin/env python3
"""最小的类文件写出器：**只给自检用**。

自检要的是「判据在两条方向上都响」：一条能抓到缺类、一条对干净的制品不吭声。
那就必须能手工造出「只引用一个类」的制品字节——没有这一步，自检只能拿真语料跑，
而真语料的结果是「上一次是什么样」，不是判据本身对不对。
"""

from __future__ import annotations


def build(name: str, class_refs: list[str] | tuple[str, ...] = (),
          descriptor_refs: list[str] | tuple[str, ...] = (),
          super_name: str = "java/lang/Object") -> bytes:
    """造一个类：`class name extends java/lang/Object`。

    * `class_refs`：写进常量池的 `Class` 项（等价于代码里 `new` / `checkcast` / `类常量`）；
    * `descriptor_refs`：写进字段描述符（等价于「签名里带这个类型」——只出现在描述符里的引用
      也必须能被抓到，否则 `descriptor` 那一档的证据就是瞎的）。
    """
    pool: list[bytes] = []       # 每个元素是一条常量池项（已编码）
    utf8_index: dict[str, int] = {}
    class_index: dict[str, int] = {}

    def utf8(text: str) -> int:
        if text in utf8_index:
            return utf8_index[text]
        encoded = text.encode("utf-8")
        pool.append(b"\x01" + len(encoded).to_bytes(2, "big") + encoded)
        utf8_index[text] = len(pool)
        return len(pool)

    def clazz(internal: str) -> int:
        if internal in class_index:
            return class_index[internal]
        name_index = utf8(internal)
        pool.append(b"\x07" + name_index.to_bytes(2, "big"))
        class_index[internal] = len(pool)
        return len(pool)

    this_class = clazz(name)
    super_class = clazz(super_name)
    for ref in class_refs:
        clazz(ref)

    # <init>()V + Object.<init>
    method_name = utf8("<init>")
    method_desc = utf8("()V")
    object_init = clazz(super_name)
    pool.append(b"\x0c" + method_name.to_bytes(2, "big") + method_desc.to_bytes(2, "big"))  # NameAndType
    name_and_type = len(pool)
    pool.append(b"\x0a" + object_init.to_bytes(2, "big") + name_and_type.to_bytes(2, "big"))  # Methodref
    object_init_ref = len(pool)
    code_attribute_name = utf8("Code")

    fields = b""
    # 每个描述符引用一个字段：private final Lref; fN;
    field_count = 0
    for index, ref in enumerate(descriptor_refs):
        field_name = utf8("f%d" % index)
        field_desc = utf8("L%s;" % ref)
        fields += (b"\x00\x12"                       # ACC_PRIVATE | ACC_FINAL
                   + field_name.to_bytes(2, "big")
                   + field_desc.to_bytes(2, "big")
                   + b"\x00\x00")                    # 0 个属性
        field_count += 1

    code = bytes([0x2a, 0xb7, (object_init_ref >> 8) & 0xFF, object_init_ref & 0xFF, 0xb1])
    code_attr = (code_attribute_name.to_bytes(2, "big")
                 + (2 + 2 + 4 + len(code) + 2 + 2).to_bytes(4, "big")
                 + b"\x00\x01"                        # max_stack
                 + b"\x00\x01"                        # max_locals
                 + len(code).to_bytes(4, "big") + code
                 + b"\x00\x00")                       # exception_table_length

    method = (b"\x00\x01"                             # ACC_PUBLIC
              + method_name.to_bytes(2, "big")
              + method_desc.to_bytes(2, "big")
              + b"\x00\x01" + code_attr)              # 1 个属性

    out = bytearray()
    out += (0xCAFEBABE).to_bytes(4, "big")
    out += (0).to_bytes(2, "big") + (52).to_bytes(2, "big")   # minor / major（Java 8）
    out += (len(pool) + 1).to_bytes(2, "big")
    for entry in pool:
        out += entry
    out += (0x0021).to_bytes(2, "big")                # ACC_PUBLIC | ACC_SUPER
    out += this_class.to_bytes(2, "big") + super_class.to_bytes(2, "big")
    out += (0).to_bytes(2, "big")                     # interfaces
    out += field_count.to_bytes(2, "big") + fields
    out += (1).to_bytes(2, "big") + method
    out += (0).to_bytes(2, "big")                     # class attributes
    return bytes(out)
