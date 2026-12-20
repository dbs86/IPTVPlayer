package com.david.iptvplayer.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.*
import com.david.iptvplayer.data.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class IptvUiState(
    val restoring:Boolean=true,val connecting:Boolean=false,val session:XtreamSession?=null,val error:String?=null,
    val catalogue:Catalogue=Catalogue(),val loading:Boolean=false,val catalogueError:String?=null,
    val guide:Map<String,List<Programme>> = emptyMap(),val guideLoading:Boolean=false,val guideReady:Boolean=false,
    val settings:UserSettings=UserSettings(),val settingsReady:Boolean=false
)
@HiltViewModel
class IptvViewModel @Inject constructor(val repository:XtreamRepository,private val sessionStore:SessionStore,private val userStore:UserStore):ViewModel() {
    private val _state=MutableStateFlow(IptvUiState())
    val state=_state.asStateFlow()
    private var restoreJob:Job?=null
    private var catalogueJob:Job?=null
    private var guideJob:Job?=null
    init {
        viewModelScope.launch {
            userStore.settings.catch { emit(UserSettings()) }.collect { settings -> _state.update { it.copy(settings=settings,settingsReady=true) } }
        }
        restoreJob=viewModelScope.launch {
            val saved=runCatching { sessionStore.credentials.first() }.getOrNull()
            if(saved==null) _state.update { it.copy(restoring=false) }
            else {
                val cache=repository.cachedCatalogue(saved)
                if(cache!=null) {
                    _state.update { it.copy(restoring=false,session=XtreamSession(saved,AccountInfo("Checking…","Unknown",0,0,saved.server)),catalogue=cache) }
                    refresh()
                    try {
                        val account=repository.authenticate(saved)
                        _state.update { if(it.session?.credentials==saved) it.copy(session=XtreamSession(saved,account)) else it }
                        if(_state.value.session?.credentials==saved) sessionStore.save(saved)
                    } catch(e:CancellationException) { throw e } catch(_:Exception) { _state.update { if(it.session?.credentials==saved) it.copy(session=XtreamSession(saved,AccountInfo("Could not verify","Unknown",0,0,saved.server))) else it } }
                } else connect(saved.server,saved.username,saved.password)
            }
        }
    }
    fun connect(server:String,username:String,password:String) {
        if(_state.value.connecting) return
        viewModelScope.launch {
            _state.update { it.copy(connecting=true,restoring=false,error=null) }
            try {
                val c=XtreamCredentials(repository.normaliseServer(server),username.trim(),password)
                val account=repository.authenticate(c)
                sessionStore.save(c)
                val cached=repository.cachedCatalogue(c) ?: Catalogue()
                _state.update { it.copy(connecting=false,session=XtreamSession(c,account),catalogue=cached) }
                refresh()
            } catch(e:CancellationException) { throw e } catch(e:Exception) {
                _state.update { it.copy(connecting=false,error=if(e is IllegalArgumentException) e.message else "Could not connect. Check provider address, login and network.") }
            }
        }
    }
    fun refresh() {
        val c=_state.value.session?.credentials ?: return
        if(catalogueJob?.isActive==true) return
        catalogueJob=viewModelScope.launch {
            _state.update { it.copy(loading=true,catalogueError=null) }
            val err=try {
                repository.refreshCatalogue(c,_state.value.catalogue) { cat -> _state.update { if(it.session?.credentials==c) it.copy(catalogue=cat) else it }; withContext(Dispatchers.Main) { startGuide() } }
            } catch(e:CancellationException) { throw e } catch(_:Exception) { "Unable to refresh catalogue." }
            _state.update { if(it.session?.credentials==c) it.copy(loading=false,catalogueError=err) else it }
            if(_state.value.session?.credentials==c) startGuide()
        }
        startGuide()
    }
    fun startGuide() {
        val c=_state.value.session?.credentials ?: return
        if(guideJob?.isActive==true || _state.value.catalogue.liveChannels.isEmpty()) return
        guideJob=viewModelScope.launch {
            while(isActive && _state.value.session?.credentials==c) {
                _state.update { it.copy(guideLoading=true) }
                val guide=try { repository.guide(c,_state.value.catalogue.liveChannels) } catch(e:CancellationException) { throw e } catch(_:Exception) { emptyMap() }
                _state.update { if(it.session?.credentials==c) it.copy(guide=guide,guideReady=true,guideLoading=false) else it }
                delay(3*60*60*1000L)
            }
        }
    }
    fun logout() { viewModelScope.launch {
        restoreJob?.cancel();catalogueJob?.cancel();guideJob?.cancel();catalogueJob=null;guideJob=null
        sessionStore.clear();userStore.clearAccount()
        _state.update { IptvUiState(restoring=false,settings=it.settings,settingsReady=true) }
    } }
    fun clearError() { _state.update { it.copy(error=null) } }
    fun favourite(id:String) { viewModelScope.launch { userStore.toggle(id) } }
    fun hide(id:String) { viewModelScope.launch { userStore.toggleHidden(id) } }
    fun watched(id:String) { viewModelScope.launch { userStore.watched(id) } }
    fun progress(entry:ResumeEntry) { viewModelScope.launch { userStore.progress(entry) } }
    fun appearance(a:Appearance) { _state.update { it.copy(settings=it.settings.copy(appearance=a)) };viewModelScope.launch { userStore.setAppearance(a) } }
}
