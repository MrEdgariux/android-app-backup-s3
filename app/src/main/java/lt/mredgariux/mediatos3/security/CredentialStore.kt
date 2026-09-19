package lt.mredgariux.mediatos3.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import lt.mredgariux.mediatos3.domain.model.Credentials

@Singleton
class CredentialStore @Inject constructor(@ApplicationContext context: Context) {
    private val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    private val prefs = EncryptedSharedPreferences.create(
        context, "s3_credentials", masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun save(credentials: Credentials) {
        prefs.edit().putString("access", credentials.accessKey).putString("secret", credentials.secretKey).apply()
    }

    fun load(): Credentials = Credentials(prefs.getString("access", "").orEmpty(), prefs.getString("secret", "").orEmpty())
    fun clear() = prefs.edit().clear().apply()
}
