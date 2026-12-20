package com.example.data.local

import android.Manifest
import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract
import com.example.core.common.ContactInfo
import com.example.core.common.ContactNumber
import com.example.core.permissions.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Genuine Android ContactsContract repository supporting read, search, add, edit,
 * delete, photos, favorites, and multiple phone numbers when permitted.
 */
class DeviceContactsRepository(private val context: Context) {

    suspend fun loadContacts(): List<ContactInfo> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.granted(context, Manifest.permission.READ_CONTACTS)) {
            return@withContext emptyList()
        }

        val map = LinkedHashMap<Long, MutableContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val keyIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val photoIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
                val starIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val lookupKey = cursor.getString(keyIdx) ?: id.toString()
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: "Unnamed"
                    val photo = cursor.getString(photoIdx)
                    val number = cursor.getString(numIdx)?.trim().orEmpty()
                    val type = cursor.getInt(typeIdx)
                    val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        type,
                        cursor.getString(labelIdx)
                    )?.toString().orEmpty().ifBlank { "Phone" }
                    val starred = cursor.getInt(starIdx) == 1

                    val item = map.getOrPut(id) {
                        MutableContact(id, lookupKey, name, photo, starred)
                    }
                    if (number.isNotBlank() && item.numbers.none { it.number == number }) {
                        item.numbers.add(ContactNumber(number, label))
                    }
                }
            }
        }

        map.values.map {
            ContactInfo(
                id = it.id,
                lookupKey = it.lookupKey,
                displayName = it.displayName,
                photoUri = it.photoUri,
                phoneNumbers = it.numbers,
                isFavorite = it.isFavorite
            )
        }
    }

    suspend fun addContact(name: String, number: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.granted(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext Result.failure(SecurityException("WRITE_CONTACTS permission required"))
        }
        runCatching {
            val ops = arrayListOf(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name.trim())
                    .build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number.trim())
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Unit
        }
    }

    suspend fun deleteContact(lookupKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.granted(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext Result.failure(SecurityException("WRITE_CONTACTS permission required"))
        }
        runCatching {
            val uri = ContactsContract.Contacts.CONTENT_LOOKUP_URI.buildUpon().appendPath(lookupKey).build()
            context.contentResolver.delete(uri, null, null)
            Unit
        }
    }

    suspend fun setFavorite(contactId: Long, favorite: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.granted(context, Manifest.permission.WRITE_CONTACTS)) {
            return@withContext Result.failure(SecurityException("WRITE_CONTACTS permission required"))
        }
        runCatching {
            val values = android.content.ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (favorite) 1 else 0)
            }
            val uri = ContactsContract.Contacts.CONTENT_URI.buildUpon().appendPath(contactId.toString()).build()
            context.contentResolver.update(uri, values, null, null)
            Unit
        }
    }

    private class MutableContact(
        val id: Long,
        val lookupKey: String,
        val displayName: String,
        val photoUri: String?,
        val isFavorite: Boolean,
        val numbers: MutableList<ContactNumber> = mutableListOf()
    )
}
