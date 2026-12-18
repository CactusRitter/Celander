package com.celander.app.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.celander.app.R
import com.ce.kit.ui.settings.BackupController
import com.ce.kit.ui.settings.BackupOps
import com.ce.kit.ui.settings.BackupSection
import com.ce.kit.ui.settings.BackupTexts
import com.ce.kit.ui.settings.ChoiceChip
import com.ce.kit.ui.settings.rememberBackupController as rememberKitBackupController

// The page, the dialogs and the controller are common (CeKit ui/settings/BackupUi.kt); here only what is Celander's.

private const val SETTINGS = "settings"
private const val DATA = "data"

private val sections = listOf(
    BackupSection(SETTINGS, R.string.backup_restore_settings),
    BackupSection(DATA, R.string.backup_restore_data),
)

private val texts = BackupTexts(
    title = R.string.backup,
    summary = R.string.backup_summary,
    create = R.string.backup_create,
    import = R.string.backup_import,
    working = R.string.backup_working,
    createTitle = R.string.backup_create_title,
    createConfirm = R.string.backup_create_confirm,
    restoreTitle = R.string.backup_restore_title,
    restoreConfirm = R.string.backup_restore_confirm,
    notThisApp = R.string.backup_not_celander,
    tooNew = R.string.backup_too_new,
    failed = R.string.backup_failed,
)

private class CelanderBackupOps(private val backup: Backup, private val resources: android.content.res.Resources) : BackupOps {
    override suspend fun inspect(uri: Uri): Set<String> {
        val c = backup.inspect(uri)
        return setOfNotNull(SETTINGS.takeIf { c.settings }, DATA.takeIf { c.data })
    }

    override suspend fun export(uri: Uri, chosen: Set<String>): String {
        backup.export(uri, SETTINGS in chosen, DATA in chosen)
        return resources.getString(R.string.backup_exported_settings)
    }

    override suspend fun import(uri: Uri, chosen: Set<String>): String {
        val r = backup.import(uri, SETTINGS in chosen, DATA in chosen)
        return listOfNotNull(
            resources.getString(R.string.backup_imported_settings).takeIf { r.settingsRestored },
            r.data?.let { resources.getString(R.string.backup_imported_data, it.events, it.tasks, it.skipped) },
        ).joinToString(" ")
    }

    override fun fileName(chosen: Set<String>, date: String) = resources.getString(R.string.backup_file_settings, date)
}

/** The controller keeps the [Backup] too, for the calendar-file import that only Celander has. */
@Composable
internal fun rememberBackupController(backup: Backup): CelanderBackup {
    val resources = LocalResources.current
    val controller = rememberKitBackupController(remember(backup) { CelanderBackupOps(backup, resources) }, sections, texts)
    return remember(controller) { CelanderBackup(controller, backup, resources) }
}

internal class CelanderBackup(val controller: BackupController, private val backup: Backup, private val resources: android.content.res.Resources) {
    val modalOpen get() = controller.modalOpen

    fun importIcs(uri: Uri) = controller.run {
        val r = backup.importIcs(uri)
        resources.getString(R.string.backup_imported_data, r.events, r.tasks, r.skipped)
    }
}

@Composable
internal fun BackupPage(backup: CelanderBackup) {
    com.ce.kit.ui.settings.BackupPage(backup.controller) { enabled ->
        val icsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) backup.importIcs(uri)
        }
        ChoiceChip(stringResource(R.string.backup_import_ics), selected = false, enabled = enabled) { icsLauncher.launch(arrayOf("*/*")) }
    }
}

@Composable
internal fun BackupDialogs(backup: CelanderBackup) = com.ce.kit.ui.settings.BackupDialogs(backup.controller)
