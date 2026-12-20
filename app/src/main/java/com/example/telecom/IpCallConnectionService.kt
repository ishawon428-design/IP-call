package com.example.telecom

import android.net.Uri
import android.os.Build
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import com.example.core.security.SecureLogger

/**
 * Self-managed Android Telecom ConnectionService that registers SIP/VoIP calls
 * with the OS so audio focus, Bluetooth routing, and call concurrency integrate cleanly.
 */
class IpCallConnectionService : ConnectionService() {

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest
    ): Connection {
        SecureLogger.i("ConnectionService", "Creating outgoing self-managed SIP connection")
        return createVoipConnection(request.address).apply {
            setDialing()
        }
    }

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest
    ): Connection {
        SecureLogger.i("ConnectionService", "Creating incoming self-managed SIP connection")
        return createVoipConnection(request.address).apply {
            setRinging()
        }
    }

    private fun createVoipConnection(address: Uri?): Connection {
        return object : Connection() {
            init {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    connectionProperties = PROPERTY_SELF_MANAGED
                }
                connectionCapabilities = CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD or CAPABILITY_MUTE
                if (address != null) {
                    setAddress(address, TelecomManager.PRESENTATION_ALLOWED)
                }
            }

            override fun onDisconnect() {
                setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
                destroy()
            }

            override fun onAbort() {
                setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
                destroy()
            }

            override fun onHold() {
                setOnHold()
            }

            override fun onUnhold() {
                setActive()
            }
        }
    }
}
