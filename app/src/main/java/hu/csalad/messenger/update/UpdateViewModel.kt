package hu.csalad.messenger.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.csalad.messenger.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class ReadyToInstall(val info: UpdateInfo, val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updater = AppUpdater(application)
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()
    private var job: Job? = null

    init {
        // A fejlesztői változat más aláírású, azt nem lehet a kiadottal frissíteni
        if (!BuildConfig.DEBUG && BuildConfig.GITHUB_REPO.isNotEmpty()) check(isManual = false)
    }

    fun checkManually() = check(isManual = true)

    /** Az induláskori keresés csak akkor szól, ha van új verzió. */
    private fun check(isManual: Boolean) {
        if (isManual) mutableState.value = UpdateState.Checking
        start(showErrors = isManual) {
            val latest = updater.fetchLatest()
            if (latest.versionCode > BuildConfig.VERSION_CODE) {
                mutableState.value = UpdateState.Available(latest)
            } else if (isManual) {
                mutableState.value = UpdateState.UpToDate
            }
        }
    }

    fun download(info: UpdateInfo) {
        mutableState.value = UpdateState.Downloading(info, 0f)
        start(showErrors = true) {
            val apk = updater.download(info) { progress ->
                // Megszakítás után a régi letöltés már ne írja felül az állapotot
                mutableState.compareAndSet(
                    mutableState.value as? UpdateState.Downloading ?: return@download,
                    UpdateState.Downloading(info, progress)
                )
            }
            mutableState.value = UpdateState.ReadyToInstall(info, apk)
            updater.install(apk)
        }
    }

    fun install(apk: File) = start(showErrors = true) { updater.install(apk) }

    fun dismiss() {
        job?.cancel()
        mutableState.value = UpdateState.Idle
    }

    private fun start(showErrors: Boolean, block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (showErrors) mutableState.value = UpdateState.Failed(describe(e))
            }
        }
    }

    private fun describe(error: Exception): String = when (error) {
        is UnknownHostException -> "Nincs internetkapcsolat."
        is SocketTimeoutException -> "A kapcsolat megszakadt, próbáld újra."
        else -> error.message ?: "Ismeretlen hiba."
    }
}
