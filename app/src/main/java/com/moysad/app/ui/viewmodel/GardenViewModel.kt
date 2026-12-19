package com.moysad.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moysad.app.data.repository.AuthRepository
import com.moysad.app.data.repository.GardenRepository
import com.moysad.app.domain.model.Field
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class GardenUiState(
    val fields: List<Field> = emptyList(),
    val selectedFieldId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isCloudConnected: Boolean = false
) {
    val selectedField: Field?
        get() = fields.firstOrNull { it.id == selectedFieldId }

    val canCreateMoreFields: Boolean
        get() = fields.size < Field.MAX_FIELDS_LITE
}

class GardenViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val gardenRepository: GardenRepository = GardenRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        GardenUiState(
            isCloudConnected = gardenRepository.isCloudAvailable && authRepository.currentUserId != null
        )
    )
    val uiState: StateFlow<GardenUiState> = _uiState.asStateFlow()

    init {
        loadFieldsIfSignedIn()
    }

    fun loadFieldsIfSignedIn() {
        val uid = authRepository.currentUserId ?: return
        if (!gardenRepository.isCloudAvailable) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isCloudConnected = true) }
            gardenRepository.getFields(uid)
                .onSuccess { fields ->
                    _uiState.update { state ->
                        state.copy(
                            fields = fields,
                            selectedFieldId = state.selectedFieldId ?: fields.firstOrNull()?.id,
                            isLoading = false
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = error.message)
                    }
                }
        }
    }

    fun createField(name: String, areaHectares: Double?, treeCount: Int?) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Введите название поля.") }
            return
        }
        if (!_uiState.value.canCreateMoreFields) {
            _uiState.update {
                it.copy(errorMessage = "В версии Lite можно создать максимум ${Field.MAX_FIELDS_LITE} полей.")
            }
            return
        }

        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                val newField = Field(
                    name = trimmedName,
                    areaHectares = areaHectares,
                    treeCount = treeCount
                )
                gardenRepository.saveField(uid, newField)
                    .onSuccess { saved ->
                        _uiState.update { state ->
                            state.copy(
                                fields = state.fields + saved,
                                selectedFieldId = saved.id,
                                isLoading = false
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isLoading = false, errorMessage = error.message)
                        }
                    }
            }
        } else {
            // Локальный режим до подключения google-services.json
            val localField = Field(
                id = UUID.randomUUID().toString(),
                name = trimmedName,
                areaHectares = areaHectares,
                treeCount = treeCount
            )
            _uiState.update { state ->
                state.copy(
                    fields = state.fields + localField,
                    selectedFieldId = localField.id,
                    errorMessage = null
                )
            }
        }
    }

    fun selectField(fieldId: String) {
        _uiState.update { it.copy(selectedFieldId = fieldId) }
    }

    fun deleteField(fieldId: String) {
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch {
                gardenRepository.deleteField(uid, fieldId)
                    .onSuccess {
                        removeFieldLocally(fieldId)
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(errorMessage = error.message) }
                    }
            }
        } else {
            removeFieldLocally(fieldId)
        }
    }

    private fun removeFieldLocally(fieldId: String) {
        _uiState.update { state ->
            val updated = state.fields.filterNot { it.id == fieldId }
            val nextSelected = if (state.selectedFieldId == fieldId) {
                updated.firstOrNull()?.id
            } else {
                state.selectedFieldId
            }
            state.copy(fields = updated, selectedFieldId = nextSelected)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
