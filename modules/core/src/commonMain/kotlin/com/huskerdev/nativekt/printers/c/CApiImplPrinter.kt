package com.huskerdev.nativekt.printers.c

import com.huskerdev.nativekt.*
import com.huskerdev.nativekt.printers.kotlin.toKotlinType
import com.huskerdev.nativekt.utils.*
import com.huskerdev.stdlibx.fs.SyncPath
import com.huskerdev.webidl.*
import com.huskerdev.webidl.resolver.*

private const val EXPORT_MACRO = "NKT_NAME"

private fun NativeModuleContext.exportedC(name: String, isInternal: Boolean = true) =
    "$EXPORT_MACRO(${mangle(name, isInternal = isInternal)}, ${jsMangle[name]})"

class CApiImplPrinter(
    val context: NativeModuleContext,
    target: SyncPath,
    val includePath: String = "nativekt.h"
) {
    init {
        target.parent!!.createDirectories()
        target.writeString(buildString {
            printHeader()
            printStdLib()
            printBoxedPrimitives()
            printStructs()
            printCallbacks()
            printFunctions()

            append("\n#undef $EXPORT_MACRO")
        })
    }

    private fun StringBuilder.printHeader() {
        append("""
            #include "$includePath"
            
            #ifndef $EXPORT_MACRO
                #if defined(__EMSCRIPTEN__)
                    #define $EXPORT_MACRO(full_name, short_name) short_name
                #else
                    #define $EXPORT_MACRO(full_name, short_name) full_name
                #endif
            #endif
            
        """.trimIndent())
        if(context.needsAllocFunctions) appendLine("""
            
            void* ${context.exportedC("alloc")}(size_t size) {
                return size <= 0 ? NULL : malloc(size);
            }
            void ${context.exportedC("dealloc")}(void* ptr, size_t size __attribute__((unused))) {
                if(ptr != NULL) free(ptr);
            }
        """.trimIndent())
    }

    private fun StringBuilder.printStdLib() {
        if(context.callbacks.isNotEmpty() || context.interfaces.isNotEmpty()) {
            printLabel("RefCounted")
            append("""
                
                typedef struct RC__Abstract {
                    void* clone;
                    void* free;
                    void (* _Nonnull free_pointed)(void* _Nonnull);
                    void* pointed;
                    int32_t refs;
                } RC__Abstract;
    
                static void* _rc_clone(void* self) {
                    ((RC__Abstract*) self)->refs++;
                    return self;
                }
    
                static void _rc_free(void* self) {
                    RC__Abstract* _self = (RC__Abstract*) self;
                    if (self != NULL && --_self->refs == 0) {
                        _self->free_pointed(_self->pointed);
                        free(_self);
                    }
                }
                
            """.trimIndent())

            context.interfaces.forEach { inter ->
                val name = inter.cname
                val lower = inter.name.lowercase()
                append("""
                    
                    RC_$name* rc_${lower}_new(void* ptr) {
                        RC_$name* result = malloc(sizeof(RC_$name));
                        *result = (RC_$name) {
                            .clone = (RC_$name* (*)(RC_$name*)) _rc_clone,
                            .free = (void (*)(RC_$name*)) _rc_free,
                            .free_pointed = _interface_${lower}_free,
                            .pointed = ptr, 
                            .refs = 1
                        };
                        return result;
                    }
                    
                """.trimIndent())
            }

            context.callbacks.forEach { inter ->
                val name = inter.cname
                val lower = inter.name.lowercase()
                append("""
                    
                    RC_$name* rc_${lower}_new($name* ptr) {
                        RC_$name* result = malloc(sizeof(RC_$name));
                        *result = (RC_$name) {
                            .clone = (RC_$name* (*)(RC_$name*)) _rc_clone,
                            .free = (void (*)(RC_$name*)) _rc_free,
                            .free_pointed = ${lower}_free,
                            .pointed = ptr, 
                            .refs = 1
                        };
                        return result;
                    }
                    
                """.trimIndent())
            }
        }

        if(context.hasString) {
            printLabel("String")
            append("""
                    
                // String
                
                KString* _k_string_new(const char* data, _KStringNewArgs args) {
                    const int32_t size = args.size != -1 ? args.size : (data == NULL ? 0 : strlen(data));
                    const char* actual_data = data;
                    if (args.make_copy) {
                        if(size > 0) {
                            actual_data = (const char*) malloc(size);
                            memcpy((void*) actual_data, data, size);
                        } else actual_data = NULL;
                    }
                    KString* result = (KString*) malloc(sizeof(KString));
                    *result = (KString) { k_string_clone, k_string_free, actual_data, size };
                    return result;
                }
                
                KString* k_string_clone(const KString* of) {
                    return k_string_new((const char*) of->data, .size = of->size, .make_copy = true);
                }
                
                int32_t k_string_length(const KString* _Nonnull self) {
                    if(self->size == 0) 
                        return 0;
                    const char* s = self->data;
                    size_t count = 0;
                    while (*s) {
                        if ((*s & 0xC0) != 0x80)
                            count++;
                        s++;
                    }
                    return count;
                }
                
                void k_string_free(KString* self) {
                    if(self == NULL) return;
                    if(self->data != NULL)
                        free((void*) self->data);
                    free((void*) self);
                }
                
            """.trimIndent())
            if(context.hasStringToNative) append("""
                
                KString* ${context.exportedC("string_new")}(const char* data, const int32_t size, bool make_copy) {
                    return k_string_new(data, .size = size, .make_copy = make_copy);
                }
            """.trimIndent())
            if(context.hasStringToKotlin) append("""
                
                const char* ${context.exportedC("string_data")}(const KString* self) {
                    return self->data;
                }
                size_t ${context.exportedC("string_size")}(const KString* self) {
                    return self->size;
                }
            """.trimIndent())
            append("""
                
                void ${context.exportedC("string_free")}(KString* self) {
                    k_string_free(self);
                }
            """.trimIndent())
            append("\n")
        }

        if(context.hasPrimitiveArray) {
            printLabel("Primitive arrays")
            listOf(
                Triple(Triple("Char", "uint16_t", "int32_t"),
                    context.hasCharArrayToNative,
                    context.hasCharArrayToKotlin),
                Triple(Triple("Boolean", "bool", "int32_t"),
                    context.hasBooleanArrayToNative,
                    context.hasBooleanArrayToKotlin),
                Triple(Triple("Byte", "int8_t", "int32_t"),
                    context.hasByteArrayToNative || context.hasUByteArrayToNative,
                    context.hasByteArrayToKotlin || context.hasUByteArrayToKotlin),
                Triple(Triple("UByte", "uint8_t", "int32_t"),
                    context.hasUByteArrayToNative,
                    context.hasUByteArrayToKotlin),
                Triple(Triple("Short", "int16_t", "int32_t"),
                    context.hasShortArrayToNative || context.hasUShortArrayToNative,
                    context.hasShortArrayToKotlin || context.hasUShortArrayToKotlin),
                Triple(Triple("UShort", "uint16_t", "int32_t"),
                    context.hasUShortArrayToNative,
                    context.hasUShortArrayToKotlin),
                Triple(Triple("Int", "int32_t", "int32_t"),
                    context.hasIntArrayToNative || context.hasEnumArrayToNative || context.hasUIntArrayToNative,
                    context.hasIntArrayToKotlin || context.hasEnumArrayToKotlin || context.hasUIntArrayToKotlin),
                Triple(Triple("UInt", "uint32_t", "int32_t"),
                    context.hasUIntArrayToNative,
                    context.hasUIntArrayToKotlin),
                Triple(Triple("Long", "int64_t", "int64_t"),
                    context.hasLongArrayToNative || context.hasULongArrayToNative,
                    context.hasLongArrayToKotlin || context.hasULongArrayToKotlin),
                Triple(Triple("ULong", "uint64_t", "int64_t"),
                    context.hasULongArrayToNative,
                    context.hasULongArrayToKotlin),
                Triple(Triple("Float", "float", "double"),
                    context.hasFloatArrayToNative,
                    context.hasFloatArrayToKotlin),
                Triple(Triple("Double", "double", "double"),
                    context.hasDoubleArrayToNative,
                    context.hasDoubleArrayToKotlin),
            ).forEach { (desc, hasToNativeCast, hasToKotlinCast) ->
                if(!hasToNativeCast && !hasToKotlinCast)
                    return@forEach

                val name = "K${desc.first}Array"
                val type = desc.second
                val varargType = desc.third
                val funcName = "k_${desc.first.lowercase()}_array"
                val lowerName = name.lowercase().drop(1)

                append("""
                    
                    // $name
                    
                    $name* ${funcName}_new(const $type* elements, const int32_t length, bool make_copy) {
                        $name* result = ($name*) malloc(sizeof($name));
                        const $type* actual_elements = elements;
                        if (make_copy) {
                            if(length != 0) {
                                size_t size = sizeof($type) * length;
                                actual_elements = (const $type*) malloc(size);
                                memcpy((void*) actual_elements, (void*) elements, size);
                            } else actual_elements = NULL;
                        }
                        *result = ($name) { ${funcName}_clone, ${funcName}_free, actual_elements, length };
                        return result;
                    }
                    
                    $name* ${funcName}_of_n(const int n, ...) {
                        va_list args;
                        va_start(args, n);
                        $type* elements = n == 0 ? NULL : ($type*) malloc(n * sizeof($type));
                        for (int i = 0; i < n; i++)
                            elements[i] = ($type) va_arg(args, $varargType);
                        va_end(args);
                        return ${funcName}_new((const $type*) elements, (int32_t) n, false);
                    }
                    
                    $name* ${funcName}_clone(const $name* of) {
                        if(of == NULL) return NULL;
                        return ${funcName}_new(of->elements, of->length, true);
                    }
                    
                    void ${funcName}_free($name* self) {
                        if(self == NULL) return;
                        if(self->elements != NULL)
                            free((void*) self->elements);
                        free((void*) self);
                    }
                    
                """.trimIndent())

                // Skip for unsigned types
                if(desc.first in setOf("UByte", "UShort", "UInt", "ULong"))
                    return@forEach

                if(hasToNativeCast) append("""
                    
                    $name* ${context.exportedC("${lowerName}_new")}(const $type* elements, const int32_t length, const bool make_copy) {
                        return ${funcName}_new(elements, length, make_copy);
                    }
                """.trimIndent())
                if(hasToKotlinCast) append("""
                    
                    const $type* ${context.exportedC("${lowerName}_elements")}(const $name* self) {
                        return self->elements;
                    }
                    int32_t ${context.exportedC("${lowerName}_length")}(const $name* self) {
                        return self->length;
                    }
                """.trimIndent())
                appendLine("""
                    
                    void ${context.exportedC("${lowerName}_free")}($name* self) {
                        ${funcName}_free(self);
                    }
                """.trimIndent())
            }
        }

        if(context.hasObjectArrays || context.hasPrimitiveNullableArray || context.hasEnumNullableArray) {
            printLabel("Object array")
            append("""
                
                typedef struct ArrayElement ArrayElement;
                struct ArrayElement {
                    void* _Nullable (* _Nullable clone)(ArrayElement* _Nullable);
                    void (* _Nullable free)(ArrayElement* _Nullable);
                };
                
                KArray* k_array_with_capacity(const int32_t capacity) {
                    KArray* result = (KArray*) malloc(sizeof(KArray));
                    void* elements = capacity == 0 ? NULL : malloc(capacity * sizeof(void*));
                    *result = (KArray) { k_array_clone, k_array_free, elements, 0, capacity };
                    return result;
                }
                
                KArray* k_array_new(const void** elements, const int32_t length) {
                    KArray* result = (KArray*) malloc(sizeof(KArray));
                    *result = (KArray) { k_array_clone, k_array_free, elements, length, length };
                    return result;
                }
                
                KArray* k_array_of_n(const int n, ...) {
                    va_list args;
                    va_start(args, n);
                    void** elements = n == 0 ? NULL : (void**) malloc(n * sizeof(void*));
                    for (int i = 0; i < n; i++)
                        elements[i] = (void*) va_arg(args, void*);
                    va_end(args);
                    return k_array_new((const void**) elements, (int32_t) n);
                }
                
                void k_array_push(KArray* _Nullable self, const void* element) {
                    if(self == NULL) return;
                    if (self->length >= self->capacity) {
                        self->capacity = self->capacity == 0 ? 4 : self->capacity * 2;
                        self->elements = realloc(self->elements, self->capacity * sizeof(void*));
                    }
                    self->elements[self->length++] = element;
                }
                
                KArray* k_array_clone(const KArray* _Nullable self) {
                    if(self == NULL) return NULL;
                    const int32_t size = self->length * sizeof(void*);
                    void** elements = size == 0 ? NULL : malloc(size);
                    for (int i = 0; i < self->length; i++) {
                        ArrayElement* element = (ArrayElement*) self->elements[i];
                        elements[i] = element == NULL ? NULL : element->clone(element);
                    }
                    return k_array_new((const void**) elements, self->length);
                }
                
                void k_array_free(KArray* _Nullable self) {
                    if(self == NULL) return;
                    const void** elements = self->elements;
                    for (int i = 0; i < self->length; i++) {
                        ArrayElement* element = (ArrayElement*) elements[i];
                        if(element == NULL) continue;
                        element->free(element);
                    }
                    if(elements != NULL)
                        free((void*) elements);
                    free((void*) self);
                }
                
                #define IMPL_OBJECT_ARRAY(T, FUNC_NEW, FUNC_LENGTH, FUNC_PUSH, FUNC_GET, FUNC_FREE) \
                KArray* FUNC_NEW(int32_t capacity, bool ne __attribute__((unused))) {          \
                    return k_array_with_capacity(capacity);                                     \
                }                                                                              \
                int32_t FUNC_LENGTH(KArray* self, bool ne __attribute__((unused))) {           \
                    return ((KArray*) self)->length;                                           \
                }                                                                              \
                void FUNC_PUSH(KArray* self, void* element, bool ne __attribute__((unused))) { \
                    k_array_push((KArray*) self, element);                                      \
                }                                                                              \
                T* FUNC_GET(KArray* self, int32_t index, bool ne __attribute__((unused))) {    \
                    return (void*) ((KArray*) self)->elements[index];                          \
                }                                                                              \
                void FUNC_FREE(KArray* self, bool ne __attribute__((unused))) {                \
                    k_array_free((KArray*) self);                                               \
                }
                
            """.trimIndent())

            buildList {
                context.castedDictionaries.mapTo(this) {
                    Triple(it.cname, it.cname.lowercase(), it in context.usedObjectArray)
                }
                context.castedInterfaces.mapTo(this) {
                    Triple("void", it.cname.lowercase(), it in context.usedObjectArray)
                }
                add(Triple("KString", "string", context.hasStringArray))
                add(Triple("uint16_t", "char", context.hasCharNullableArray))
                add(Triple("int8_t", "boolean", context.hasBooleanNullableArray))
                add(Triple("int8_t", "byte", context.hasByteNullableArray || context.hasUByteNullableArray))
                add(Triple("int16_t", "short", context.hasShortNullableArray || context.hasUShortNullableArray))
                add(Triple("int32_t", "int", context.hasIntNullableArray || context.hasUIntNullableArray || context.hasEnumNullableArray))
                add(Triple("int64_t", "long", context.hasLongNullableArray || context.hasULongNullableArray))
                add(Triple("float", "float", context.hasFloatNullableArray))
                add(Triple("double", "double", context.hasDoubleNullableArray))
            }.filter { it.third }.joinTo(this, separator = "") { (type, name, _) ->
                """
        
                    IMPL_OBJECT_ARRAY($type,
                        ${context.exportedC("array_${name}_new")},
                        ${context.exportedC("array_${name}_length")},
                        ${context.exportedC("array_${name}_push")},
                        ${context.exportedC("array_${name}_get")},
                        ${context.exportedC("array_${name}_free")}
                    )
                """.trimIndent()
            }
            append("\n")
        }
    }

    private fun StringBuilder.printBoxedPrimitives() {
        printLabel("Boxed primitives")

        appendLine("""
            
            #define IMPL_BOXED_PRIMITIVE(T, NAME, FUNC_NEW, FUNC_FREE, FUNC_CLONE, FUNC_NEW_EXPORT, FUNC_GET_EXPORT) \
            static NAME* FUNC_CLONE(NAME* self);                    \
            static void FUNC_FREE(NAME* self);                      \
            NAME* FUNC_NEW(T value) {                               \
                NAME* result = (NAME*) malloc(sizeof(NAME));        \
                *result = (NAME) { FUNC_CLONE, FUNC_FREE, value };  \
                return result;                                      \
            }                                                       \
            static NAME* FUNC_CLONE(NAME* self) {                   \
                return self == NULL ? NULL : FUNC_NEW(self->value); \
            }                                                       \
            static void FUNC_FREE(NAME* self) {                     \
                if(self != NULL) free((void*) self);                \
            }                                                       \
            NAME* FUNC_NEW_EXPORT(T value) {                        \
                return FUNC_NEW(value);                             \
            }                                                       \
            T FUNC_GET_EXPORT(NAME* self, bool _free) {             \
                T value = self->value;                              \
                if(_free) FUNC_FREE(self);                          \
                return value;                                       \
            }
        """.trimIndent())

        listOf(
            Triple("uint16_t", "char", context.hasCharNullable),
            Triple("int8_t", "boolean", context.hasBooleanNullable),
            Triple("int8_t", "byte", context.hasByteNullable || context.hasUByteNullable),
            Triple("int16_t", "short", context.hasShortNullable || context.hasUShortNullable),
            Triple("int32_t", "int", context.hasIntNullable || context.hasUIntNullable || context.hasEnumNullable),
            Triple("int64_t", "long", context.hasLongNullable || context.hasULongNullable),
            Triple("float", "float", context.hasFloatNullable),
            Triple("double", "double", context.hasDoubleNullable)
        ).forEach { (type, name, hasCast) ->
            if(!hasCast) return@forEach
            appendLine("""
                IMPL_BOXED_PRIMITIVE(
                    $type, Boxed${name.uppercaseFirstChar()}, 
                    boxed_${name}_new, _boxed_${name}_free, boxed_${name}_clone, 
                    ${context.exportedC("${name}_new")},
                    ${context.exportedC("${name}_get")}
                )
            """.trimIndent())
        }
    }

    private fun StringBuilder.printStructs() {
        if(context.dictionaries.isEmpty())
            return
        printLabel("Struct functions")

        context.dictionaries.forEach { dictionary ->
            val name = dictionary.cname
            val fields = context.allFields[dictionary]!!

            val argNames = fields.map { it.cname }
            val args = fields.map {
                "${it.type.toCType(printNullable = true)} ${it.cname}"
            }

            val fieldsClone = fields.joinToString { field ->
                cloneFuncFor(field.type, "self->${field.cname}")
            }
            val fieldsFree = fields.mapNotNull { field ->
                freeFuncFor(context, field.type, "self->${field.cname}")
            }

            val funcNew = context.exportedC(dictionary.subCFunc("new"))
            val funcFree = context.exportedC(dictionary.subCFunc("free"))

            append("""
                
                $name* ${name}_clone(const $name* self) {
                    if(self == NULL) return NULL;
                    return ${name}_new($fieldsClone);
                }
                
                $name* ${name}_new(${args.joinToString()}) {
                    $name* result = ($name*) malloc(sizeof($name));
                    *result = ($name) { ${listOf("${name}_clone", "${name}_free", *argNames.toTypedArray()).joinToString()} };
                    return result;
                }
            
                void ${name}_free($name* self) {
                    if (self == NULL) return;
            """.trimIndent())
            fieldsFree.joinTo(this, separator = "") { "\n\t$it;" }
            append("""
        
                    free((void*) self);
                }
                
            """.trimIndent())

            if(dictionary in context.toNativeDeclaration) append("""
                
                $name* $funcNew(${args.joinToString()}) {
                    return ${name}_new(${argNames.joinToString()});
                }
            """.trimIndent())
            if(dictionary in context.castedDeclarations) append("""
                
                void $funcFree($name* self) {
                    ${name}_free(self);
                }
            """.trimIndent())
            if(dictionary in context.toKotlinDeclaration) {
                fields.forEach { field ->
                    val type = field.type.toCType(printNullable = true)
                    val func = context.exportedC(dictionary.subFieldCFunc(field))
                    append("""
                        
                        $type $func(const $name* self) {
                            return (($name*) self)->${field.cname};
                        }
                    """.trimIndent())
                }
            }
        }
    }

    private fun StringBuilder.printCallbacks() {
        if(context.callbacks.isEmpty())
            return
        printLabel("Callbacks")

        append("""
            
            #define KCallbackImpl(Name, Lower, FUNC_NEW, FUNC_ID, FUNC_FREE, FuncHeader) \
            RC_##Name* FUNC_NEW(                                                \
                const size_t id,                                                \
                const int32_t hash_code,                                        \
                void* invoke,                                                   \
                void* equals,                                                   \
                void *free                                                      \
            ) {                                                                 \
                Name* callback = (Name*) malloc(sizeof(Name));                  \
            	*callback = (Name) { id, hash_code, invoke, equals, free };     \
            	return rc_##Lower##_new(callback);                              \
            }                                                                   \
            size_t FUNC_ID(RC_##Name* _self) {                                  \
                return _self->pointed->id;                                      \
            }                                                                   \
            void FUNC_FREE(RC_##Name* _self) {                                  \
                _self->free(_self);                                             \
            }                                                                   \
            FuncHeader
            
            
        """.trimIndent())

        context.callbacks.forEach { callback ->
            val name = callback.cname
            val lower = callback.name.camelCase().lowercase()
            append("KCallbackImpl(")
            append("\n\t$name, $lower,")
            append("\n\t${context.exportedC("${lower}_new")},")
            append("\n\t${context.exportedC("${lower}_id")},")
            append("\n\t${context.exportedC("${lower}_free")},")

            // func
            append("\n\t${callback.type.toCType()} ${lower}_invoke")
            buildList {
                add("RC_$name* self")
                callback.args.mapTo(this) {
                    "${it.type.toCType()} ${it.cname}"
                }
            }.joinTo(this, prefix = "(", postfix = ") {")
            append("\n\t\t")
            if(!callback.type.isVoid())
                append("return ")
            append("self->pointed->invoke(")
            buildList {
                add("self->pointed->id")
                callback.args.mapTo(this) { it.cname }
            }.joinTo(this)
            append(");\n\t}\n)\n")
        }
    }

    private fun StringBuilder.printFunctions() {
        if(context.allOperations.isEmpty())
            return

        printLabel("Functions")
        context.allOperations.forEach { function ->
            val critical = function.isCritical()
            val name = function.cname
            val mangledName = context.exportedC(function.cname, isInternal = false)
            val type = if(!function.isInterfaceOperationAddress())
                function.type.toCType(printNullable = true)
            else "intptr_t"

            val args = function.args.joinToString {
                val name = it.cname
                when {
                    critical && it.type.isString() ->
                        "const char* _Nullable $name, int32_t _${name}_size"
                    critical && it.type.isArray() ->
                        "const ${it.type.arrayTypeOrNull()!!.toCType()}* _Nullable $name, int32_t _${name}_length"
                    else -> "${it.type.toCType(printNullable = true)} ${it.cname}"
                }
            }.ifEmpty { "void" }

            val argNames = function.args.map {
                val name = it.cname
                when {
                    it.type.isRawInterface() ->
                        "$name->pointed"
                    critical && it.type.isString() ->
                        if(it.type.isNullable) "_${name}_size == -1 ? NULL : &(KString){ k_string_clone, k_string_free, $name, _${name}_size }"
                        else "&(KString){ k_string_clone, k_string_free, $name, _${name}_size }"
                    critical && it.type.isArray() -> {
                        val type = it.type.toCType(ptr = false)
                        val lower = "k_${it.type.arrayTypeOrNull()!!.toKotlinType(enumAsInt = true).lowercase()}_array"
                        val cast = when {
                            it.type.isEnumArray() -> "(const int32_t*) "
                            else -> ""
                        }
                        if (it.type.isNullable) "_${name}_length == -1 ? NULL : &($type){ ${lower}_clone, ${lower}_free, $cast$name, _${name}_length }"
                        else "&($type){ ${lower}_clone, ${lower}_free, $cast$name, _${name}_length }"
                    }
                    else -> name
                }
            }

            // Print

            var call = "$name(${argNames.joinToString()});"

            call = when {
                function.isInterfaceOperationConstructor() ->
                    "rc_${function.interfaceName().lowercase()}_new(${call.dropLast(1)});"
                function.isInterfaceOperationFree() ->
                    "if(_self != NULL) _self->free(_self);"
                function.isInterfaceOperationClone() ->
                    "_self == NULL ? NULL : _self->clone(_self);"
                function.isInterfaceOperationAddress() ->
                    "(intptr_t) _self->pointed;"
                else -> call
            }

            append("\n$type $mangledName($args) {")
            append("\n\t")
            if(!function.type.isVoid())
                append("return ")
            append(call)
            append("\n}")
        }
        append("\n")
    }

    private fun cloneFuncFor(
        type: ResolvedIdlType,
        content: String
    ): String = when {
        type.isArray() -> type.arrayType { type ->
            when {
                type.isPrimitive() -> "k_${type.toKotlinType().lowercase()}_array_clone($content)"
                type.isEnum() -> "k_int_array_clone($content)"
                else -> "k_array_clone($content)"
            }
        }
        type.isPrimitive(isNullable = true) -> "boxed_${type.toKotlinType(printNullable = false, ignoreUnsigned = true).lowercase()}_clone($content)"
        type.isEnum(isNullable = true) -> "boxed_int_clone($content)"
        type.isCallback() -> "$content->clone($content)"
        type.isString() -> "k_string_clone($content)"
        type.isDictionary() -> "${type.declaration.cname}_clone($content)"
        type.isInterface() ->
            context.exportedC((type.declaration as ResolvedIdlInterface)
                .toOperations()
                .first { it.isInterfaceOperationClone() }
                .cname, isInternal = false) + "($content)"
        else -> content
    }
}

internal fun freeFuncFor(
    context: NativeModuleContext,
    type: ResolvedIdlType,
    content: String
): String? = when {
    type.isArray() -> type.arrayType { arrType ->
        when {
            arrType.isPrimitive() -> {
                val cast = if(arrType.isUnsigned())
                    "(${type.toCType(ignoreUnsigned = true)}) " else ""
                "${context.exportedC("${arrType.toKotlinType(ignoreUnsigned = true).lowercase()}array_free")}($cast$content)"
            }
            arrType.isEnum() -> "${context.exportedC("intarray_free")}($content)"
            else -> "${context.exportedC("array_${arrType.declaration.name.camelCase().lowercase()}_free")}($content, ${arrType.isNullable})"
        }
    }
    type.isPrimitive(isNullable = true) -> "_boxed_${type.toKotlinType(printNullable = false, ignoreUnsigned = true).lowercase()}_free($content)"
    type.isEnum(isNullable = true) -> "_boxed_int_free($content)"
    type.isCallback() -> "if($content != NULL) $content->free($content)"
    type.isDictionary() || type.isString() -> "${context.exportedC("${type.toKotlinType(printNullable = false).lowercase()}_free")}($content)"
    type.isInterface() -> context.exportedC((type.declaration as ResolvedIdlInterface)
        .toOperations()
        .first { it.isInterfaceOperationFree() }
        .cname, isInternal = false) + "($content)"
    else -> null
}