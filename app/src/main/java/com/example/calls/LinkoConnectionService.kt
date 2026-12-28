package com.example.calls

import android.os.Build
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import androidx.annotation.RequiresApi

/**
 * Self-managed Android Telecom ConnectionService for OS-level call audio routing
 * and lockscreen call lifecycle integration.
 */
@RequiresApi(Build.VERSION_CODES.O)
class LinkoConnectionService : ConnectionService() {

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection = LinkoCallConnection().apply {
        setRinging()
        connectionProperties = Connection.PROPERTY_SELF_MANAGED
    }

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection = LinkoCallConnection().apply {
        setDialing()
        connectionProperties = Connection.PROPERTY_SELF_MANAGED
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private class LinkoCallConnection : Connection() {
    override fun onAnswer() {
        setActive()
    }

    override fun onReject() {
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
        destroy()
    }

    override fun onDisconnect() {
        setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
        destroy()
    }
}
