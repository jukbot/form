package app.form.admin

import app.form.model.BackupRestoreSummary

sealed interface BackupOpState {
    data object Idle : BackupOpState
    data class InProgress(val messageTh: String) : BackupOpState
    data class ExportSuccess(val recoveryKey: String, val users: Int, val scans: Int) : BackupOpState
    data class ImportSuccess(val summary: BackupRestoreSummary) : BackupOpState
    data class Error(val messageTh: String) : BackupOpState
}
