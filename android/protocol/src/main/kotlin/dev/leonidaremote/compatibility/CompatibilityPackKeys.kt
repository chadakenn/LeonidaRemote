package dev.leonidaremote.compatibility

import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec

/** APK-pinned trust anchors. A downloaded pack can never supply its own trusted key. */
object CompatibilityPackKeys {
    fun trusted(): Map<String, PublicKey> {
        val bytes = requireNotNull(javaClass.getResourceAsStream("/compatibility/maintainer-2026-public.der"))
            .use { it.readBytesBounded(4096) }
        return mapOf("maintainer-2026" to KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(bytes)))
    }
}
