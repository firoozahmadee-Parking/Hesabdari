package com.firoozahmadee.hesabdari.data

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object EncryptedBackup {
    private val magic = "HESABDARI1".toByteArray(Charsets.US_ASCII)
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12
    private const val ITERATIONS = 210_000

    fun encrypt(plainText: String, password: CharArray): ByteArray {
        require(password.size >= 8) { "رمز پشتیبان باید دست‌کم ۸ نویسه باشد." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val iv = ByteArray(IV_SIZE).also(random::nextBytes)
        val key = derive(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return ByteBuffer.allocate(magic.size + SALT_SIZE + IV_SIZE + encrypted.size)
            .put(magic).put(salt).put(iv).put(encrypted).array()
    }

    fun decrypt(file: ByteArray, password: CharArray): String {
        val minimum = magic.size + SALT_SIZE + IV_SIZE + 16
        require(file.size >= minimum) { "فایل پشتیبان ناقص یا نامعتبر است." }
        require(file.copyOfRange(0, magic.size).contentEquals(magic)) { "این فایل، پشتیبان حسابداری آسان نیست." }
        val buffer = ByteBuffer.wrap(file)
        buffer.position(magic.size)
        val salt = ByteArray(SALT_SIZE).also(buffer::get)
        val iv = ByteArray(IV_SIZE).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, derive(password, salt), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private fun derive(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
