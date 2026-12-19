package io.nekoclient.app.vpn

import io.nekoclient.app.model.CoreType
import io.nekoclient.app.model.ProxyProfile
import io.nekoclient.app.model.TrafficSnapshot
import io.nekoclient.app.model.VpnState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VpnStatusInfo(
    val state: VpnState = VpnState.DISCONNECTED,
    val activeProfile: ProxyProfile? = null,
    val activeCore: CoreType = CoreType.SING_BOX,
    val errorMessage: String? = null,
    val connectedSinceMillis: Long = 0L,
    val liveUrlPingMs: Int = -1
)

object VpnRuntimeState {
    private val _status = MutableStateFlow(VpnStatusInfo())
    val status: StateFlow<VpnStatusInfo> = _status.asStateFlow()

    private val _traffic = MutableStateFlow(TrafficSnapshot())
    val traffic: StateFlow<TrafficSnapshot> = _traffic.asStateFlow()

    fun updateStatus(transform: (VpnStatusInfo) -> VpnStatusInfo) {
        _status.update(transform)
    }

    fun updateTraffic(snapshot: TrafficSnapshot) {
        _traffic.value = snapshot
    }

    fun resetTraffic() {
        _traffic.value = TrafficSnapshot()
    }
}
