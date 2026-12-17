package com.vpspilot.feature.servers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.ServerListItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 服务器列表 ViewModel。
 */
@HiltViewModel
class ServersViewModel @Inject constructor(
    private val repository: ServerRepository
) : ViewModel() {

    private val _servers = MutableStateFlow<List<ServerListItem>>(emptyList())
    val servers: StateFlow<List<ServerListItem>> = _servers.asStateFlow()

    private val _selectedId = MutableStateFlow<Long?>(null)
    val selectedId: StateFlow<Long?> = _selectedId.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeServers().collect { list ->
                _servers.value = list
            }
        }
    }

    fun select(id: Long) {
        _selectedId.value = id
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching { repository.refreshAll() }
            _isRefreshing.value = false
        }
    }
}

/**
 * 服务器仓库（简化版，供 ViewModel 用）。
 */
interface ServerRepository {
    fun observeServers(): kotlinx.coroutines.flow.Flow<List<ServerListItem>>
    suspend fun refreshAll()
}
