/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * La chiave delle password server nell'Android Keystore: non lascia mai il
 * Keystore, nel DB finisce solo il blob cifrato. La cifratura vera e propria,
 * e la regola «leggere non crea mai una chiave», stanno in CifrarioPassword.
 */
package org.openusenet.reader.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class KeystoreCipher : CifrarioPassword(DepositoAndroid)

private object DepositoAndroid : DepositoChiave {

    // Invariato dalla v0.8: cambiarlo renderebbe illeggibili tutte le password.
    private const val ALIAS = "openusenet.server.pw"

    override fun esistente(): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey(ALIAS, null) as? SecretKey
    }

    override fun crea(): SecretKey {
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return kg.generateKey()
    }

    override fun perduta(e: Exception): Boolean =
        e is UnrecoverableKeyException || e is KeyPermanentlyInvalidatedException
}
