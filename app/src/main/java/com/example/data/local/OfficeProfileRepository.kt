package com.example.data.local

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.officeDataStore by preferencesDataStore(name = "office_profile_prefs")

data class OfficeProfile(
    val officeName: String = "",
    val engineerName: String = "",
    val licenseNumber: String = "",
    val phone: String = "",
    val address: String = "",
    val emailOrWebsite: String = "",
    val logoPath: String = "",
) {
    val isConfigured: Boolean
        get() = officeName.isNotBlank() || engineerName.isNotBlank() || logoPath.isNotBlank()
}

class OfficeProfileRepository(private val context: Context) {

    private object Keys {
        val OFFICE_NAME = stringPreferencesKey("office_name")
        val ENGINEER_NAME = stringPreferencesKey("engineer_name")
        val LICENSE_NUMBER = stringPreferencesKey("license_number")
        val PHONE = stringPreferencesKey("phone")
        val ADDRESS = stringPreferencesKey("address")
        val EMAIL_OR_WEBSITE = stringPreferencesKey("email_or_website")
        val LOGO_PATH = stringPreferencesKey("logo_path")
    }

    val officeProfileFlow: Flow<OfficeProfile> = context.officeDataStore.data.map { prefs ->
        OfficeProfile(
            officeName = prefs[Keys.OFFICE_NAME].orEmpty(),
            engineerName = prefs[Keys.ENGINEER_NAME].orEmpty(),
            licenseNumber = prefs[Keys.LICENSE_NUMBER].orEmpty(),
            phone = prefs[Keys.PHONE].orEmpty(),
            address = prefs[Keys.ADDRESS].orEmpty(),
            emailOrWebsite = prefs[Keys.EMAIL_OR_WEBSITE].orEmpty(),
            logoPath = prefs[Keys.LOGO_PATH].orEmpty(),
        )
    }

    suspend fun saveProfile(profile: OfficeProfile) {
        context.officeDataStore.edit { prefs ->
            prefs[Keys.OFFICE_NAME] = profile.officeName.trim()
            prefs[Keys.ENGINEER_NAME] = profile.engineerName.trim()
            prefs[Keys.LICENSE_NUMBER] = profile.licenseNumber.trim()
            prefs[Keys.PHONE] = profile.phone.trim()
            prefs[Keys.ADDRESS] = profile.address.trim()
            prefs[Keys.EMAIL_OR_WEBSITE] = profile.emailOrWebsite.trim()
            prefs[Keys.LOGO_PATH] = profile.logoPath
        }
    }

    /** Copies the Photo Picker logo into internal storage so it persists after URI grant expiry. */
    suspend fun importLogoFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val ext = if (mime.contains("png")) "png" else "jpg"
            val oldFiles = context.filesDir.listFiles { file -> file.name.startsWith("office_logo_") }
            val dest = File(context.filesDir, "office_logo_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null

            oldFiles?.forEach { if (it.absolutePath != dest.absolutePath) it.delete() }
            dest.absolutePath
        }.getOrNull()
    }

    suspend fun deleteLogoFile(path: String) = withContext(Dispatchers.IO) {
        if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
    }
}
