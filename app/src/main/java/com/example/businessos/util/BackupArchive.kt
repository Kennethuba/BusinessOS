package com.example.businessos.util

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * One backup file holding the database and the pictures, optionally locked with a password.
 * A locked file is: 8 marker bytes, 16 bytes of salt, 12 of IV, then the zip under AES-256-GCM.
 */
object BackupArchive {

    const val DATABASE = "database.db"
    val PICTURE_FOLDERS = listOf("logos", "stock_images")

    private val LOCKED = "BOSLOCK1".toByteArray()

    fun isLocked(data: ByteArray) = data.size > LOCKED.size && data.copyOfRange(0, LOCKED.size).contentEquals(LOCKED)
    fun isZip(data: ByteArray) = data.size > 4 && data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte()

    private fun key(password: String, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, 120_000, 256)).encoded, "AES"
    )

    /** [filesDir] is the app's private folder, where the pictures live. A blank password leaves the file unlocked. */
    fun pack(database: File, filesDir: File, password: String): ByteArray {
        val zipped = ByteArrayOutputStream()
        ZipOutputStream(zipped).use { zip ->
            fun add(name: String, file: File) {
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            add(DATABASE, database)
            for (folder in PICTURE_FOLDERS) {
                File(filesDir, folder).listFiles()?.filter { it.isFile }?.forEach { add("$folder/${it.name}", it) }
            }
        }
        if (password.isEmpty()) return zipped.toByteArray()
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return LOCKED + salt + iv + cipher.doFinal(zipped.toByteArray())
    }

    /** The zip inside a locked file, or null when the password is wrong or the file was changed. */
    fun unlock(data: ByteArray, password: String): ByteArray? = runCatching {
        val salt = data.copyOfRange(8, 24)
        val iv = data.copyOfRange(24, 36)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        cipher.doFinal(data, 36, data.size - 36)
    }.getOrNull()

    /** Unpacks into [into]. Only the database and plain picture names are written, so a crafted file cannot reach elsewhere. */
    fun unpack(zipBytes: ByteArray, into: File) {
        val picture = Regex("^(${PICTURE_FOLDERS.joinToString("|")})/[^/\\\\]+$")
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (name != DATABASE && !(picture.matches(name) && !name.endsWith("/..") && !name.endsWith("/."))) continue
                val out = File(into, name)
                out.parentFile?.mkdirs()
                out.outputStream().use { zip.copyTo(it) }
            }
        }
    }
}
