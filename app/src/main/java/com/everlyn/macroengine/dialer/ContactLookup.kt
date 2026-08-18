package com.everlyn.macroengine.dialer

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

/**
 * Looks up a phone number against the device's Contacts. Requires
 * READ_CONTACTS -- if that permission isn't granted, this silently falls
 * back to null (caller shows the raw number instead), rather than crashing.
 */
object ContactLookup {

    fun resolveName(context: Context, phoneNumber: String?): String? {
        if (phoneNumber.isNullOrBlank()) return null

        val uri: Uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)

        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    if (nameIndex >= 0) cursor.getString(nameIndex) else null
                } else {
                    null
                }
            }
        } catch (e: SecurityException) {
            // READ_CONTACTS not granted -- caller falls back to showing the raw number.
            null
        }
    }
}
