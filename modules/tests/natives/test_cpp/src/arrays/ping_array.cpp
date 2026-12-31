#include <nativekt.hpp>

namespace tests {
    KArray<std::uint16_t> ping_char_array(KArray<std::uint16_t> arg) {
        return arg;
    }

    KArray<std::uint16_t> ping_char_array_empty(KArray<std::uint16_t> arg) {
        return arg;
    }

    KOptional<KArray<std::uint16_t>> ping_char_array_n(KOptional<KArray<std::uint16_t>> arg) {
        return arg;
    }

    KArray<bool> ping_boolean_array(KArray<bool> arg) {
        return arg;
    }

    KArray<std::int8_t> ping_byte_array(KArray<std::int8_t> arg) {
        return arg;
    }

    KArray<std::uint8_t> ping_ubyte_array(KArray<std::uint8_t> arg) {
        return arg;
    }

    KArray<std::int16_t> ping_short_array(KArray<std::int16_t> arg) {
        return arg;
    }

    KArray<std::uint16_t> ping_ushort_array(KArray<std::uint16_t> arg) {
        return arg;
    }

    KArray<std::int32_t> ping_int_array(KArray<std::int32_t> arg) {
        return arg;
    }

    KArray<std::uint32_t> ping_uint_array(KArray<std::uint32_t> arg) {
        return arg;
    }

    KArray<std::int64_t> ping_long_array(KArray<std::int64_t> arg) {
        return arg;
    }

    KArray<std::uint64_t> ping_ulong_array(KArray<std::uint64_t> arg) {
        return arg;
    }

    KArray<float> ping_float_array(KArray<float> arg) {
        return arg;
    }

    KArray<double> ping_double_array(KArray<double> arg) {
        return arg;
    }

    KArray<KString> ping_string_array(KArray<KString> arg) {
        return arg;
    }

    KArray<KOptional<KString>> ping_string_array_n(KArray<KOptional<KString>> arg) {
        return arg;
    }

    KArray<MyEnum> ping_enum_array(KArray<MyEnum> arg) {
        return arg;
    }

    KArray<MyDictionary> ping_dictionary_array(KArray<MyDictionary> arg) {
        return arg;
    }

    KArray<KOptional<MyDictionary>> ping_dictionary_array_n(KArray<KOptional<MyDictionary>> arg) {
        return arg;
    }

    KArray<std::shared_ptr<IMyInterface>> ping_interface_array(KArray<std::shared_ptr<IMyInterface>> arg) {
        return arg;
    }

    KArray<KOptional<std::shared_ptr<IMyInterface>>> ping_interface_array_n(KArray<KOptional<std::shared_ptr<IMyInterface>>> arg) {
        return arg;
    }
}

