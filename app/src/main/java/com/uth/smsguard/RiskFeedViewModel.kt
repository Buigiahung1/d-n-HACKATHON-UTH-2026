package com.uth.smsguard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.uth.smsguard.kim.CaseSummary
import com.uth.smsguard.kim.InboxEntry
import com.uth.smsguard.kim.JobStatus
import java.util.concurrent.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RiskFeedViewModel(application: Application) : AndroidViewModel(application) {
    private val services = (application as SmsGuardApplication).kimServices
    private val mutableError = MutableStateFlow<String?>(null)
    val error = mutableError.asStateFlow()

    val inbox = services.observeInbox().catch {
        mutableError.value = "Không thể đọc cảnh báo."
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<InboxEntry>(),
    )
    val history = services.observeHistory().catch {
        mutableError.value = "Không thể đọc lịch sử."
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<CaseSummary>(),
    )
    val jobs = services.observeJobs().catch {
        mutableError.value = "Không thể đọc trạng thái xử lý."
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<JobStatus>(),
    )

    fun markSeen(caseId: String) {
        viewModelScope.launch {
            try {
                services.markInboxSeen(caseId)
                mutableError.value = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableError.value = "Không thể cập nhật cảnh báo."
            }
        }
    }

    fun retryFailedJob(eventKey: String) {
        viewModelScope.launch {
            try {
                if (!services.retryFailedJob(eventKey)) {
                    mutableError.value = "Tác vụ đã hết hạn hoặc không thể thử lại."
                } else {
                    mutableError.value = null
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableError.value = "Không thể lập lịch thử lại."
            }
        }
    }

    fun deleteAll() {
        viewModelScope.launch {
            try {
                services.deleteAll()
                mutableError.value = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableError.value = "Không thể xóa toàn bộ dữ liệu kiểm tra."
            }
        }
    }
}
