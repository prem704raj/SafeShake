package com.premraj.safeshake.data

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.io.IOException
import kotlinx.coroutines.flow.catch
import com.premraj.safeshake.core.SafetyRuntime

class ContactRepository(context: Context) {
    private val dataStore = context.applicationContext.safeShakeDataStore

    val contacts: Flow<List<TrustedContact>> = dataStore.data.catch { error ->
        if (error !is IOException) throw error
        SafetyRuntime.message.value = "Contacts could not be read. Check phone storage and reopen SafeShake."
        emit(emptyPreferences())
    }.map { preferences ->
        decodeContacts(preferences[TRUSTED_CONTACTS].orEmpty())
    }

    suspend fun add(name: String, phone: String): Boolean {
        val cleanName = name.trim().ifBlank { "Trusted contact" }
        val cleanPhone = phone.trim()
        val phoneDigits = cleanPhone.filter(Char::isDigit)
        if (phoneDigits.length < MIN_PHONE_DIGITS) return false

        var added = false
        dataStore.edit { preferences ->
            val current = decodeContacts(preferences[TRUSTED_CONTACTS].orEmpty()).toMutableList()
            val normalizedPhone = phoneDigits.takeLast(12)
            val duplicate = current.any { it.phone.filter(Char::isDigit).takeLast(12) == normalizedPhone }
            if (duplicate || current.size >= MAX_CONTACTS) return@edit

            current += TrustedContact(
                id = UUID.randomUUID().toString(),
                name = cleanName.take(80),
                phone = cleanPhone.take(40),
            )
            preferences[TRUSTED_CONTACTS] = encodeContacts(current)
            added = true
        }
        return added
    }

    suspend fun remove(id: String) {
        dataStore.edit { preferences ->
            val remaining = decodeContacts(preferences[TRUSTED_CONTACTS].orEmpty()).filterNot { it.id == id }
            preferences[TRUSTED_CONTACTS] = encodeContacts(remaining)
        }
    }

    suspend fun makePrimary(id: String) {
        dataStore.edit { preferences ->
            val current = decodeContacts(preferences[TRUSTED_CONTACTS].orEmpty())
            val primary = current.firstOrNull { it.id == id } ?: return@edit
            preferences[TRUSTED_CONTACTS] = encodeContacts(listOf(primary) + current.filterNot { it.id == id })
        }
    }

    private fun encodeContacts(contacts: List<TrustedContact>): String = contacts.joinToString("\n") { contact ->
        listOf(contact.id, encode(contact.name), encode(contact.phone)).joinToString("~")
    }

    private fun decodeContacts(raw: String): List<TrustedContact> = raw.lineSequence()
        .filter(String::isNotBlank)
        .mapNotNull { line ->
            val parts = line.split('~')
            if (parts.size != 3) return@mapNotNull null
            runCatching {
                TrustedContact(
                    id = parts[0],
                    name = decode(parts[1]),
                    phone = decode(parts[2]),
                )
            }.getOrNull()
        }
        .take(MAX_CONTACTS)
        .toList()

    private fun encode(value: String): String = Base64.encodeToString(
        value.toByteArray(Charsets.UTF_8),
        Base64.NO_WRAP or Base64.URL_SAFE,
    )

    private fun decode(value: String): String = String(
        Base64.decode(value, Base64.NO_WRAP or Base64.URL_SAFE),
        Charsets.UTF_8,
    )

    companion object {
        const val MAX_CONTACTS = 5
        private const val MIN_PHONE_DIGITS = 7
        private val TRUSTED_CONTACTS = stringPreferencesKey("trusted_contacts")
    }
}
