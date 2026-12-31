package com.compass.diary.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.diary.data.local.entity.ChecklistEntity
import com.compass.diary.data.repository.DiaryRepository
import com.compass.diary.util.AppSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ChecklistField { EXERCISE, WATER, FOOD, SAVING }

@HiltViewModel
class ChecklistViewModel @Inject constructor(
    private val repo: DiaryRepository,
    private val appSync: AppSyncManager
) : ViewModel() {

    fun checklistFor(dateKey: String) = repo.getChecklistForDate(dateKey)

    /** Reads the saved row first, so two quick taps on different boxes never undo each other. */
    fun set(dateKey: String, field: ChecklistField, value: Boolean) {
        viewModelScope.launch {
            val base = repo.getChecklistForDateOnce(dateKey) ?: ChecklistEntity(dateKey = dateKey)
            val changed = when (field) {
                ChecklistField.EXERCISE -> base.copy(exercise = value)
                ChecklistField.WATER    -> base.copy(water = value)
                ChecklistField.FOOD     -> base.copy(food = value)
                ChecklistField.SAVING   -> base.copy(saving = value)
            }
            repo.setChecklist(changed.copy(updatedAt = System.currentTimeMillis()))
            appSync.requestPush()
        }
    }
}
