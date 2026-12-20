package com.david.iptvplayer.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.data.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AuthState {
    data object Loading : AuthState
    data object LoggedOut : AuthState
    data object LoggedIn : AuthState
}

data class LoginUi(
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repo: XtreamRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val _login = MutableStateFlow(LoginUi())
    val login: StateFlow<LoginUi> = _login.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = if (repo.restoreSession()) AuthState.LoggedIn else AuthState.LoggedOut
        }
    }

    fun login(server: String, username: String, password: String) {
        if (_login.value.busy) return
        _login.value = LoginUi(busy = true)
        viewModelScope.launch {
            try {
                repo.login(server, username, password)
                _login.value = LoginUi()
                _state.value = AuthState.LoggedIn
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _login.value = LoginUi(error = e.userMessage())
            }
        }
    }

    fun loginM3u(url: String) {
        if (_login.value.busy) return
        _login.value = LoginUi(busy = true)
        viewModelScope.launch {
            try {
                repo.loginM3u(url)
                _login.value = LoginUi()
                _state.value = AuthState.LoggedIn
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _login.value = LoginUi(error = e.userMessage())
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repo.logout()
            _state.value = AuthState.LoggedOut
        }
    }
}
