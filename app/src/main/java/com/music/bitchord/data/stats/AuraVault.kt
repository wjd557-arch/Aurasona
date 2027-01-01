package com.music.bitchord.data.stats
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom

internal object AuraVault {
    private val header = "Aurasona01".toByteArray()
    private fun transform(mode:Int, data:ByteArray, pass:String, salt:ByteArray, nonce:ByteArray):ByteArray {
        val spec = PBEKeySpec(pass.toCharArray(),salt,600000,256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
                  finally { spec.clearPassword() }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
            cipher.updateAAD(header)
            cipher.doFinal(data)
        } finally { key.fill(0) }
    }
    fun seal(data:ByteArray,pass:String):ByteArray {
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val nonce = ByteArray(12).also { rng.nextBytes(it) }
        return header + salt + nonce + transform(Cipher.ENCRYPT_MODE,data,pass,salt,nonce)
    }
    fun open(data:ByteArray,pass:String):ByteArray {
        val n=header.size
        require(data.size>=n+44 && data.copyOfRange(0,n).contentEquals(header))
        return transform(Cipher.DECRYPT_MODE,data.copyOfRange(n+28,data.size),pass,
            data.copyOfRange(n,n+16),data.copyOfRange(n+16,n+28))
    }
}
