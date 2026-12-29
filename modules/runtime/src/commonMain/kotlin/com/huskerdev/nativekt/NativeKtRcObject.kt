package com.huskerdev.nativekt

abstract class NativeKtRcObject(
    private val handle: Long,
    freeFunc: (Long) -> Unit
): AutoCloseable {

    val rcPtr: Long
        get() {
            check(!isClosed) { "Object is already closed" }
            return handle
        }

    val objPtr by lazy { _address() }

    protected val releaser = AtomicHandleReleaser(handle, freeFunc)

    val isClosed: Boolean by releaser::isReleased

    override fun close() =
        releaser.release()

    @Suppress("FunctionName")
    protected abstract fun _address(): Long

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        return objPtr == (other as NativeKtRcObject).objPtr
    }

    override fun hashCode(): Int =
        objPtr.hashCode()

    override fun toString(): String =
        "${this::class.simpleName}(objPtr=$objPtr, rcPtr=$rcPtr)"
}