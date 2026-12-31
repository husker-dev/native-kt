#include <nativekt.hpp>

namespace tests {
    bool critical_primitives(
        const std::uint16_t a1, const bool a2,
        const std::int8_t a3, const std::uint8_t a4,
        const std::int16_t a5, const std::uint16_t a6,
        const std::int32_t a7, const std::uint32_t a8,
        const std::int64_t a9, const std::uint64_t a10,
        const float a11, const double a12
    ) {
        return a1 == 'a' &&
            a2 == true &&
            a3 == 1 &&
            a4 == 255u &&
            a5 == 3 &&
            a6 == 65535u &&
            a7 == 5 &&
            a8 == 4294967295u &&
            a9 == 7 &&
            a10 == 18446744073709551615u &&
            a11 == 1.0f &&
            a12 == 2.0;
    }

    bool critical_enum(const MyEnum a1) {
        return a1 == CASE1;
    }

    bool critical_string(const KString& a1) {
        return std::string(a1.get_data(), a1.get_size()) == "test string";
    }

    bool critical_string_empty(const KString& a1) {
        return a1.get_size() == 0;
    }

    bool critical_string_n(const KOptional<KString>& a1) {
        return a1.is_none();
    }

    bool critical_interface(const std::shared_ptr<IMyInterface> a1) {
        return a1->test();
    }

    bool critical_interface_n(const KOptional<std::shared_ptr<IMyInterface>> a1) {
        return a1.is_none();
    }

    bool critical_primitives_array(
        const KArray<std::uint16_t>& a1, const KArray<bool>& a2,
        const KArray<std::int8_t>& a3, const KArray<std::uint8_t>& a4,
        const KArray<std::int16_t>& a5, const KArray<std::uint16_t>& a6,
        const KArray<std::int32_t>& a7,  const KArray<std::uint32_t>& a8,
        const KArray<std::int64_t>& a9, const KArray<std::uint64_t>& a10,
        const KArray<float>& a11, const KArray<double>& a12
    ) {
        return a1.get_length() == 2 &&
                a1[0] == 'a' &&
                a1[1] == 'b' &&
                a2.get_length() == 2 &&
                a2[0] == true &&
                a2[1] == false &&
                a3.get_length() == 2 &&
                a3[0] == 1 &&
                a3[1] == 2 &&
                a4.get_length() == 2 &&
                a4[0] == 1 &&
                a4[1] == 255u &&
                a5.get_length() == 2 &&
                a5[0] == 1 &&
                a5[1] == 2 &&
                a6.get_length() == 2 &&
                a6[0] == 1 &&
                a6[1] == 65535u &&
                a7.get_length() == 2 &&
                a7[0] == 1 &&
                a7[1] == 2 &&
                a8.get_length() == 2 &&
                a8[0] == 1 &&
                a8[1] == 4294967295u &&
                a9.get_length() == 2 &&
                a9[0] == 1 &&
                a9[1] == 2 &&
                a10.get_length() == 2 &&
                a10[0] == 1 &&
                a10[1] == 18446744073709551615u &&
                a11.get_length() == 2 &&
                a11[0] == 1.1f &&
                a11[1] == 2.2f &&
                a12.get_length() == 2 &&
                a12[0] == 1.1 &&
                a12[1] == 2.2;
    }

    bool critical_primitives_array_empty(
        const KArray<std::uint16_t>& a1, const KArray<bool>& a2,
        const KArray<std::int8_t>& a3, const KArray<std::uint8_t>& a4,
        const KArray<std::int16_t>& a5, const KArray<std::uint16_t>& a6,
        const KArray<std::int32_t>& a7,  const KArray<std::uint32_t>& a8,
        const KArray<std::int64_t>& a9, const KArray<std::uint64_t>& a10,
        const KArray<float>& a11, const KArray<double>& a12
    ) {
        return a1.get_length() == 0 &&
                a2.get_length() == 0 &&
                a3.get_length() == 0 &&
                a4.get_length() == 0 &&
                a5.get_length() == 0 &&
                a6.get_length() == 0 &&
                a7.get_length() == 0 &&
                a8.get_length() == 0 &&
                a9.get_length() == 0 &&
                a10.get_length() == 0 &&
                a11.get_length() == 0 &&
                a12.get_length() == 0;
    }

    bool critical_primitives_array_n(
        const KOptional<KArray<std::uint16_t>>& a1, const KOptional<KArray<bool>>& a2,
        const KOptional<KArray<std::int8_t>>& a3, const KOptional<KArray<std::uint8_t>>& a4,
        const KOptional<KArray<std::int16_t>>& a5, const KOptional<KArray<std::uint16_t>>& a6,
        const KOptional<KArray<std::int32_t>>& a7, const KOptional<KArray<std::uint32_t>>& a8,
        const KOptional<KArray<std::int64_t>>& a9, const KOptional<KArray<std::uint64_t>>& a10,
        const KOptional<KArray<float>>& a11, const KOptional<KArray<double>>& a12
    ) {
        return a1.is_none() && a2.is_none() &&
            a3.is_none() && a4.is_none() &&
            a5.is_none() && a6.is_none() &&
            a7.is_none() && a8.is_none() &&
            a9.is_none() && a10.is_none() &&
            a11.is_none() && a12.is_none();
    }

    bool critical_enum_array(const KArray<MyEnum>& a1) {
        return a1.get_length() == 2 &&
               a1[0] == CASE1 &&
               a1[1] == CASE2;
    }

    bool critical_enum_array_empty(const KArray<MyEnum>& a1) {
        return a1.get_length() == 0;
    }

    bool critical_enum_array_n(const KOptional<KArray<MyEnum>>& a1) {
        return a1.is_none();
    }

    std::uint16_t critical_return_char() {
        return 'a';
    }

    bool critical_return_boolean() {
        return true;
    }

    std::int8_t critical_return_byte() {
        return 1;
    }

    std::uint8_t critical_return_ubyte() {
        return 255u;
    }

    std::int16_t critical_return_short() {
        return 1;
    }

    std::uint16_t critical_return_ushort() {
        return 65535u;
    }

    std::int32_t critical_return_int() {
        return 1;
    }

    std::uint32_t critical_return_uint() {
        return 4294967295u;
    }

    std::int64_t critical_return_long() {
        return 1;
    }

    std::uint64_t critical_return_ulong() {
        return 18446744073709551615u;
    }

    float critical_return_float() {
        return 1.0f;
    }

    double critical_return_double() {
        return 1.0;
    }

    MyEnum critical_return_enum() {
        return CASE1;
    }

    std::shared_ptr<IMyInterface> critical_return_interface() {
        return std::shared_ptr<IMyInterface>(IMyInterface::_create());
    }
}
