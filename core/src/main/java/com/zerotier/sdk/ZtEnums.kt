/*
 * KokaZero — unofficial ZeroTier client for Android and Android TV.
 *
 * The constants below mirror the C ABI in ZeroTierOne.h (see the
 * com.zerotier.sdk JNI wrapper shipped with ZeroTier One, MPL-2.0).
 */
package com.zerotier.sdk

enum class ResultCode(val id: Int) {
    RESULT_OK(0),
    RESULT_OK_IGNORED(1),
    RESULT_FATAL_ERROR_OUT_OF_MEMORY(100),
    RESULT_FATAL_ERROR_DATA_STORE_FAILED(101),
    RESULT_FATAL_ERROR_INTERNAL(102),
    RESULT_ERROR_NETWORK_NOT_FOUND(1000),
    RESULT_ERROR_UNSUPPORTED_OPERATION(1001),
    RESULT_ERROR_BAD_PARAMETER(1002),
    ;

    val isFatal: Boolean
        get() = id in 100..999

    companion object {
        @JvmStatic
        fun fromInt(id: Int): ResultCode = entries.firstOrNull { it.id == id } ?: RESULT_FATAL_ERROR_INTERNAL
    }
}

enum class Event(val id: Int) {
    EVENT_UP(0),
    EVENT_OFFLINE(1),
    EVENT_ONLINE(2),
    EVENT_DOWN(3),
    EVENT_FATAL_ERROR_IDENTITY_COLLISION(4),
    EVENT_TRACE(5),
    EVENT_USER_MESSAGE(6),
    EVENT_REMOTE_TRACE(7),
    ;

    companion object {
        @JvmStatic
        fun fromInt(id: Int): Event = entries.firstOrNull { it.id == id } ?: EVENT_USER_MESSAGE
    }
}

enum class VirtualNetworkStatus(val id: Int) {
    NETWORK_STATUS_REQUESTING_CONFIGURATION(0),
    NETWORK_STATUS_OK(1),
    NETWORK_STATUS_ACCESS_DENIED(2),
    NETWORK_STATUS_NOT_FOUND(3),
    NETWORK_STATUS_PORT_ERROR(4),
    NETWORK_STATUS_CLIENT_TOO_OLD(5),
    NETWORK_STATUS_AUTHENTICATION_REQUIRED(6),
    ;

    companion object {
        @JvmStatic
        fun fromInt(id: Int): VirtualNetworkStatus =
            entries.firstOrNull { it.id == id } ?: NETWORK_STATUS_REQUESTING_CONFIGURATION
    }
}

enum class VirtualNetworkType(val id: Int) {
    NETWORK_TYPE_PRIVATE(0),
    NETWORK_TYPE_PUBLIC(1),
    ;

    companion object {
        @JvmStatic
        fun fromInt(id: Int): VirtualNetworkType = entries.firstOrNull { it.id == id } ?: NETWORK_TYPE_PRIVATE
    }
}

enum class PeerRole(val id: Int) {
    PEER_ROLE_LEAF(0),
    PEER_ROLE_MOON(1),
    PEER_ROLE_PLANET(2),
    ;

    companion object {
        @JvmStatic
        fun fromInt(id: Int): PeerRole = entries.firstOrNull { it.id == id } ?: PEER_ROLE_LEAF
    }
}

enum class VirtualNetworkConfigOperation(val id: Int) {
    VIRTUAL_NETWORK_CONFIG_OPERATION_UP(1),
    VIRTUAL_NETWORK_CONFIG_OPERATION_CONFIG_UPDATE(2),
    VIRTUAL_NETWORK_CONFIG_OPERATION_DOWN(3),
    VIRTUAL_NETWORK_CONFIG_OPERATION_DESTROY(4),
    ;

    companion object {
        @JvmStatic
        fun fromInt(id: Int): VirtualNetworkConfigOperation =
            entries.firstOrNull { it.id == id } ?: VIRTUAL_NETWORK_CONFIG_OPERATION_CONFIG_UPDATE
    }
}
