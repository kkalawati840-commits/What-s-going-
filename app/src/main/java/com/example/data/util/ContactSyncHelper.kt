package com.example.data.util

import android.content.Context
import android.provider.ContactsContract
import com.example.data.crypto.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HashedDeviceContact(
    val displayName: String,
    val phoneHash: String
)

/**
 * Privacy-preserving contact synchronization: normalizes device phone numbers and
 * computes SHA-256 hashes locally. Raw phone numbers never leave the device.
 */
object ContactSyncHelper {
    suspend fun readHashedContacts(context: Context, maxContacts: Int = 80): List<HashedDeviceContact> =
        withContext(Dispatchers.IO) {
            val results = mutableMapOf<String, HashedDeviceContact>()
            runCatching {
                val cursor = context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
                )
                cursor?.use { c ->
                    val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (c.moveToNext() && results.size < maxContacts) {
                        val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
                        val num = if (numIdx >= 0) c.getString(numIdx).orEmpty() else ""
                        val hash = CryptoManager.hashPhoneSha256(num) ?: continue
                        if (!results.containsKey(hash)) {
                            results[hash] = HashedDeviceContact(
                                displayName = name.ifBlank { "Contact" },
                                phoneHash = hash
                            )
                        }
                    }
                }
            }
            results.values.toList()
        }
}
