package com.wifiauditor.feature.simulation

import androidx.lifecycle.viewModelScope
import com.wifiauditor.core.security.SecurityProfile
import com.wifiauditor.core.simulation.DeauthAssessment
import com.wifiauditor.core.simulation.DeauthResilience
import com.wifiauditor.core.simulation.DictionaryAttackResult
import com.wifiauditor.core.simulation.DictionaryAttackSimulator
import com.wifiauditor.core.simulation.EvilTwinDetector
import com.wifiauditor.core.simulation.TwinAnalysis
import com.wifiauditor.core.simulation.WpaPmk
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.wifiauditor.data.repository.AuditRepository
import com.wifiauditor.data.wordlist.Wordlist
import com.wifiauditor.data.repository.NetworkInfoState
import com.wifiauditor.data.repository.WifiScanState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Arrays

data class DictionaryUiState(
    val running: Boolean = false,
    val phase: String? = null,
    val benchmarkPmkPerSecond: Double? = null,
    val result: DictionaryAttackResult? = null,
    val error: String? = null,
)

class SimulationViewModel(application: Application, private val repository: AuditRepository) : AndroidViewModel(application) {
    private val wordlist = Wordlist(application)
    val wifi: StateFlow<WifiScanState> = repository.wifi
    val network: StateFlow<NetworkInfoState> = repository.network

    private val _dictionary = MutableStateFlow(DictionaryUiState())
    val dictionary: StateFlow<DictionaryUiState> = _dictionary.asStateFlow()
    private var job: Job? = null

    fun connectedProfile(): SecurityProfile? = repository.connectedProfile()

    fun deauth(): DeauthAssessment = DeauthResilience.assess(connectedProfile())

    fun twins(): TwinAnalysis {
        val info = repository.network.value.info
        return EvilTwinDetector.analyze(repository.wifi.value.networks, info?.ssid, info?.bssid)
    }

    fun refreshData() {
        repository.refreshNetworkInfo()
        repository.scanWifi()
    }

    /**
     * Executa o ataque de dicionário simulado. O array recebido é zerado ao final;
     * o ViewModel guarda somente métricas, nunca a senha.
     */
    fun runDictionary(password: CharArray) {
        if (job?.isActive == true) { Arrays.fill(password, '\u0000'); return }
        job = viewModelScope.launch {
            try {
                _dictionary.value = DictionaryUiState(running = true, phase = "Medindo desempenho de PBKDF2-SHA1 (4096 iterações) neste aparelho…")
                val rate = withContext(Dispatchers.Default) { WpaPmk.benchmark(iterations = 30) }
                _dictionary.update { it.copy(benchmarkPmkPerSecond = rate, phase = "Testando candidatos do dicionário com regras de mutação…") }
                _dictionary.update { it.copy(phase = "Testando ${String.format(java.util.Locale.forLanguageTag("pt-BR"), "%,d", wordlist.count)} senhas vazadas e variações do dicionário…") }
                val result = withContext(Dispatchers.Default) {
                    DictionaryAttackSimulator.run(password, rate, wordlist.sequence(), wordlist.count) { !isActive }
                }
                _dictionary.update { it.copy(running = false, phase = null, result = result) }
            } catch (t: Throwable) {
                _dictionary.update { it.copy(running = false, phase = null, error = t.message ?: "Falha na simulação.") }
                if (t is kotlinx.coroutines.CancellationException) throw t
            } finally {
                Arrays.fill(password, '\u0000')
            }
        }
    }

    fun cancel() { job?.cancel(); _dictionary.update { it.copy(running = false, phase = null) } }

    override fun onCleared() { job?.cancel() }
}
