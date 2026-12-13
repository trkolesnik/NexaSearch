package com.example.manager

import android.net.Uri
import com.example.data.db.CredentialDao
import com.example.data.db.SavedCredentialEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class DecryptedCredential(
    val id: Long,
    val host: String,
    val originUrl: String,
    val username: String,
    val password: String,
    val updatedAt: Long
)

class PasswordManager(
    private val credentialDao: CredentialDao,
    private val cryptoHelper: PasswordCryptoHelper
) {
    val credentialsFlow: Flow<List<SavedCredentialEntity>> = credentialDao.observeAll()

    suspend fun saveOrUpdate(
        hostOrUrl: String,
        originUrl: String,
        username: String,
        plainPassword: String
    ): Long = withContext(Dispatchers.IO) {
        val normalizedHost = normalizeHost(hostOrUrl)
        val cleanUser = username.trim()
        val encrypted = cryptoHelper.encrypt(plainPassword)
        val existing = credentialDao.findExact(normalizedHost, cleanUser)
        val entity = if (existing != null) {
            existing.copy(
                originUrl = originUrl.ifBlank { existing.originUrl },
                encryptedPassword = encrypted,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            SavedCredentialEntity(
                host = normalizedHost,
                originUrl = originUrl.ifBlank { "https://$normalizedHost" },
                username = cleanUser,
                encryptedPassword = encrypted,
                updatedAt = System.currentTimeMillis()
            )
        }
        credentialDao.upsert(entity)
    }

    suspend fun updateById(
        id: Long,
        hostOrUrl: String,
        username: String,
        plainPassword: String
    ) = withContext(Dispatchers.IO) {
        val existing = credentialDao.getById(id) ?: return@withContext
        val normalizedHost = normalizeHost(hostOrUrl)
        val encrypted = cryptoHelper.encrypt(plainPassword)
        credentialDao.upsert(
            existing.copy(
                host = normalizedHost,
                originUrl = "https://$normalizedHost",
                username = username.trim(),
                encryptedPassword = encrypted,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun findMatchingForUrl(url: String): List<DecryptedCredential> = withContext(Dispatchers.IO) {
        val host = normalizeHost(url)
        if (host.isBlank()) return@withContext emptyList()
        val all = credentialDao.getAllOnce()
        all.filter { entity ->
            hostsMatch(pageHost = host, savedHost = entity.host)
        }.mapNotNull { entity ->
            val plain = cryptoHelper.decrypt(entity.encryptedPassword) ?: return@mapNotNull null
            DecryptedCredential(
                id = entity.id,
                host = entity.host,
                originUrl = entity.originUrl,
                username = entity.username,
                password = plain,
                updatedAt = entity.updatedAt
            )
        }
    }

    suspend fun findExactDecrypted(urlOrHost: String, username: String): DecryptedCredential? = withContext(Dispatchers.IO) {
        val host = normalizeHost(urlOrHost)
        if (host.isBlank()) return@withContext null
        val entity = credentialDao.findExact(host, username.trim()) ?: return@withContext null
        val plain = cryptoHelper.decrypt(entity.encryptedPassword) ?: return@withContext null
        DecryptedCredential(
            id = entity.id,
            host = entity.host,
            originUrl = entity.originUrl,
            username = entity.username,
            password = plain,
            updatedAt = entity.updatedAt
        )
    }

    suspend fun getDecryptedById(id: Long): DecryptedCredential? = withContext(Dispatchers.IO) {
        val entity = credentialDao.getById(id) ?: return@withContext null
        val plain = cryptoHelper.decrypt(entity.encryptedPassword) ?: return@withContext null
        DecryptedCredential(
            id = entity.id,
            host = entity.host,
            originUrl = entity.originUrl,
            username = entity.username,
            password = plain,
            updatedAt = entity.updatedAt
        )
    }

    fun decrypt(entity: SavedCredentialEntity): String =
        cryptoHelper.decrypt(entity.encryptedPassword).orEmpty()

    suspend fun deleteById(id: Long) = withContext(Dispatchers.IO) {
        credentialDao.deleteById(id)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        credentialDao.clearAll()
    }

    fun normalizeHost(hostOrUrl: String): String {
        val trimmed = hostOrUrl.trim().lowercase()
        if (trimmed.isBlank()) return ""
        val rawHost = if (trimmed.contains("://")) {
            runCatching { Uri.parse(trimmed).host }.getOrNull().orEmpty()
        } else {
            trimmed.substringBefore('/').substringBefore(':')
        }
        return rawHost.removePrefix("www.").trim()
    }

    fun hostsMatch(pageHost: String, savedHost: String): Boolean {
        val cleanPage = normalizeHost(pageHost)
        val cleanSaved = normalizeHost(savedHost)
        if (cleanPage.isBlank() || cleanSaved.isBlank()) return false
        if (cleanPage == cleanSaved) return true
        // Match subdomains safely (e.g., auth.github.com <-> github.com)
        return cleanPage.endsWith(".$cleanSaved") || cleanSaved.endsWith(".$cleanPage")
    }
}
