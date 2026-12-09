package app.form.ui.admin

import androidx.compose.ui.graphics.vector.ImageVector
import app.form.model.BackupConflictMode
import app.form.model.CanonicalScan
import app.form.model.PhoneNormalizer
import app.form.model.ScanRepository
import app.form.model.UserProfile
import app.form.power.DeviceOwnerProvisionOutcome
import app.form.power.DeviceOwnerProvisionResult
import app.form.power.LockTaskStatus
import app.form.power.PowerTier
import app.form.ui.kit.FormIcons

enum class AdminTab(
    val labelTh: String,
    val labelEn: String,
    val icon: ImageVector,
) {
    CLOUD("คลาวด์", "Cloud", FormIcons.Cloud),
    DATA("ข้อมูล", "Data", FormIcons.Database),
    UNITS("หน่วยวัด", "Units", FormIcons.Tune),
    LANG("ภาษา", "Language", FormIcons.Language),
    AUDIO("เสียง", "Audio", FormIcons.VolumeUp),
    PRINT("พิมพ์", "Print", FormIcons.Print),
    RESET("รีเซ็ต", "Reset", FormIcons.Reset),
    DEVICE("อุปกรณ์", "Device", FormIcons.Device),
}

/**
 * OS/Activity-level intents only (SAF pickers, USB permission dialog, Android Settings,
 * LEKA app launch, navigation, host audio preview, and display power tier actions).
 * All business & hardware operations live in [app.form.admin.AdminController].
 */
data class AdminHostIntents(
    val onClearLastCrash: () -> Unit,
    val onRequestUsbPermission: () -> Unit,
    val onSwitchToForm: suspend () -> String,
    val onSwitchToLeka: () -> Unit,
    val onLaunchBackupExport: (String?) -> Unit,
    val onLaunchBackupImport: (String, BackupConflictMode) -> Unit,
    val onOpenAndroidSettings: () -> Unit,
    val onOpenHardwareHarness: () -> Unit,
    val onExitToKiosk: () -> Unit,
    val onExitToAndroid: () -> Unit = {},
    val onPreviewAudioVolume: (Int) -> Unit = {},
    val onTestAudioPulse: suspend (Boolean) -> Unit = {},
    val onForcePowerTier: (PowerTier, String) -> Unit = { _, _ -> },
    val onWakeDisplay: (String) -> Unit = {},
    val onRequestDeviceOwner: suspend () -> DeviceOwnerProvisionResult = {
        DeviceOwnerProvisionResult(DeviceOwnerProvisionOutcome.NO_ROOT)
    },
    val onRefreshLockTaskStatus: () -> LockTaskStatus = { LockTaskStatus() },
)

data class AdminScanRow(
    val scan: CanonicalScan,
    val phoneNormalized: String,
    val phoneMasked: String,
)

object AdminDataHelper {
    suspend fun loadRecentRows(
        repository: ScanRepository,
        query: String,
        limit: Int = 100,
    ): Pair<List<AdminScanRow>, List<UserProfile>> {
        val (recentScans, users) = repository.listRecentScansWithUsers(limit = limit, query = query)
        val usersById = users.associateBy { it.userUuid }
        val normalizedQuery = query.trim().filter { it.isDigit() || it.isLetter() }
        val rows = recentScans
            .sortedByDescending { it.measuredAtEpochMs }
            .asSequence()
            .mapNotNull { scan ->
                val user = usersById[scan.userUuid]
                val phone = user?.phoneNormalized ?: "Guest"
                val masked = if (user != null) PhoneNormalizer.mask(phone) else "Guest"
                val uuidAlnum = scan.scanUuid.filter { it.isDigit() || it.isLetter() }
                if (normalizedQuery.isNotEmpty() &&
                    !phone.contains(normalizedQuery, ignoreCase = true) &&
                    !uuidAlnum.contains(normalizedQuery, ignoreCase = true) &&
                    !scan.scanUuid.contains(query.trim(), ignoreCase = true)
                ) {
                    null
                } else {
                    AdminScanRow(
                        scan = scan,
                        phoneNormalized = phone,
                        phoneMasked = masked,
                    )
                }
            }
            .take(limit)
            .toList()
        return rows to users
    }
}
