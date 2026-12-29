package com.example.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.core.ContactMatch

object ContactResolver {

    fun findContacts(context: Context, query: String): List<ContactMatch> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }

        val cleanedQuery = query.trim().lowercase()
        if (cleanedQuery.isBlank()) return emptyList()

        val results = mutableListOf<ContactMatch>()
        val seenNumbers = mutableSetOf<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
        )
        val selection = "LOWER(${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME}) LIKE ?"
        val selectionArgs = arrayOf("%$cleanedQuery%")

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)

                while (cursor.moveToNext() && results.size < 6) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val number = if (numberCol >= 0) cursor.getString(numberCol).orEmpty().trim() else ""
                    val normalizedNum = number.replace(Regex("[^+0-9]"), "")
                    if (name.isBlank() || normalizedNum.isBlank() || normalizedNum in seenNumbers) continue
                    seenNumbers.add(normalizedNum)
                    val typeInt = if (typeCol >= 0) cursor.getInt(typeCol) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        typeInt,
                        "Mobile",
                    ).toString()
                    results.add(ContactMatch(displayName = name, phoneNumber = number, typeLabel = typeLabel))
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }

        return results
    }
}
