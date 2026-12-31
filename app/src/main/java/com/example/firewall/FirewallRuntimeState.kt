package com.example.firewall

import com.example.model.FirewallDiagnostics
import com.example.model.FirewallState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process runtime state published strictly by FireLishVpnService.
 * Guarantees the UI never reports Active unless the TUN fd is open
 * and the packet loop is actually operational.
 */
object FirewallRuntimeState {
  private val _state = MutableStateFlow<FirewallState>(FirewallState.Off)
  val state: StateFlow<FirewallState> = _state.asStateFlow()

  private val _diagnostics = MutableStateFlow(FirewallDiagnostics())
  val diagnostics: StateFlow<FirewallDiagnostics> = _diagnostics.asStateFlow()

  fun updateState(newState: FirewallState) {
    _state.value = newState
  }

  fun updateDiagnostics(newDiagnostics: FirewallDiagnostics) {
    _diagnostics.value = newDiagnostics
  }

  fun resetToOff() {
    _state.value = FirewallState.Off
    _diagnostics.value = FirewallDiagnostics()
  }
}
