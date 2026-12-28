package com.vortex800.dash.transport

/** Observable connection lifecycle used by Compose and later dashboard phases. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object InitializingVPW : ConnectionState
    data class Connected(
        val transportName: String,
        val protocolName: String = "SAE J1850 VPW / GM Class 2",
    ) : ConnectionState
    data class Error(val message: String) : ConnectionState
}
