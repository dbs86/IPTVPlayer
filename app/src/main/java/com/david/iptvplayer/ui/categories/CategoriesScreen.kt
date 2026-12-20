package com.david.iptvplayer.ui.categories

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.david.iptvplayer.data.Category
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.data.XtreamRepository
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.PinDialog
import com.david.iptvplayer.ui.common.Pill
import com.david.iptvplayer.ui.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val repo: XtreamRepository,
    private val userStore: UserStore,
) : ViewModel() {
    private val _lists = MutableStateFlow<Map<String, List<Category>>?>(null)
    val lists: StateFlow<Map<String, List<Category>>?> = _lists.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val hidden: StateFlow<Set<String>> =
        userStore.hiddenCategories.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val locked: StateFlow<Set<String>> =
        userStore.lockedCategories.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val pin: StateFlow<String?> =
        userStore.pin.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            try {
                _lists.value = mapOf(
                    "live" to repo.liveCategories(),
                    "movie" to repo.movieCategories(),
                    "series" to repo.seriesCategories(),
                )
            } catch (e: Exception) {
                _error.value = "Couldn't load the category lists."
            }
        }
    }

    fun setMode(key: String, mode: Int) {
        viewModelScope.launch { userStore.setCategoryMode(key, mode) }
    }

    fun setPin(value: String?) {
        viewModelScope.launch { userStore.setPin(value) }
    }
}

private sealed interface PinStep {
    data object Create : PinStep
    data class Confirm(val first: String) : PinStep
    data object VerifyChange : PinStep
    data object VerifyRemove : PinStep
}

private val Sections = listOf("live" to "Live TV", "movie" to "Movies", "series" to "TV Shows")

/**
 * Choose which categories show. Click a category to cycle: Shown, Hidden, and (once a PIN is
 * set) Locked, which needs the PIN to open.
 */
@Composable
fun CategoriesScreen(vm: CategoriesViewModel = hiltViewModel()) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()
    val pin by vm.pin.collectAsStateWithLifecycle()
    var section by remember { mutableStateOf("live") }
    var step by remember { mutableStateOf<PinStep?>(null) }

    when (val s = step) {
        PinStep.Create -> PinDialog(
            title = "Choose a PIN",
            subtitle = "4 digits",
            onEntered = { step = PinStep.Confirm(it); null },
            onDismiss = { step = null },
        )

        is PinStep.Confirm -> PinDialog(
            title = "Enter it again",
            onEntered = {
                if (it == s.first) {
                    vm.setPin(it)
                    step = null
                    null
                } else {
                    step = PinStep.Create
                    "Those didn't match. Start again."
                }
            },
            onDismiss = { step = null },
        )

        PinStep.VerifyChange -> PinDialog(
            title = "Current PIN",
            onEntered = { if (it == pin) { step = PinStep.Create; null } else "Wrong PIN" },
            onDismiss = { step = null },
        )

        PinStep.VerifyRemove -> PinDialog(
            title = "Current PIN",
            subtitle = "Removing it unlocks everything.",
            onEntered = { if (it == pin) { vm.setPin(null); step = null; null } else "Wrong PIN" },
            onDismiss = { step = null },
        )

        null -> Unit
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 42.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Manage categories", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "Click a category to switch it between shown and hidden" +
                if (pin != null) " and locked." else ". Set a PIN to also lock categories.",
            fontSize = 13.sp,
            color = Palette.Muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Sections.forEach { (id, label) ->
                Pill(text = label, selected = section == id, onClick = { section = id })
            }
            Spacer(Modifier.weight(1f))
            if (pin == null) {
                Pill(text = "Set a PIN", selected = false, onClick = { step = PinStep.Create })
            } else {
                Pill(text = "Change PIN", selected = false, onClick = { step = PinStep.VerifyChange })
                Pill(text = "Remove PIN", selected = false, onClick = { step = PinStep.VerifyRemove })
            }
        }

        val categories = lists?.get(section)
        when {
            error != null -> Text(error.orEmpty(), color = Palette.Live)
            categories == null -> CircularProgressIndicator(color = Palette.Accent)
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(categories) { category ->
                    val key = "$section:${category.id}"
                    val mode = when {
                        key in hidden -> 1
                        key in locked && pin != null -> 2
                        else -> 0
                    }
                    FocusableSurface(
                        onClick = {
                            val next = when (mode) {
                                0 -> 1
                                1 -> if (pin != null) 2 else 0
                                else -> 0
                            }
                            vm.setMode(key, next)
                        },
                        focusScale = 1.01f,
                        shape = rounded(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = category.name,
                                modifier = Modifier.weight(1f),
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (mode == 1) Palette.Muted else Palette.Text,
                            )
                            Text(
                                text = when (mode) {
                                    1 -> "Hidden"
                                    2 -> "🔒 Locked"
                                    else -> "Shown"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (mode == 0) Palette.Accent else Palette.Soft,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(40.dp)) }
            }
        }
    }
}
