package app.aaps.settingsstore.kusi

import android.security.KeyStoreException
import android.security.keystore.UserNotAuthenticatedException
import app.aaps.core.interfaces.sharedPreferences.SealedDataUnreadableException
import app.aaps.settingsstore.AndroidStorage
import app.aaps.settingsstore.KeystoreStoreCipher
import app.aaps.settingsstore.MemoryKeys
import app.aaps.shared.impl.sharedPreferences.StoreUnreadableException
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.io.File
import java.security.InvalidKeyException
import java.security.ProviderException
import javax.crypto.SecretKey

/**
 * KUSI: tests for the Keystore-failure split of upstream 75098c6fa7 (ported in track upstream-fixes), which came
 * without one.
 *
 * On a phone, using the store's key while the Keystore fails makes `Cipher.init` throw an [InvalidKeyException] with
 * the Keystore's own [KeyStoreException] among its causes, or a [UserNotAuthenticatedException] (itself an
 * [InvalidKeyException]) while the Keystore is locked. That can pass, so it is tried again and then passed on. It must
 * never be reported as "the store does not open with the key" ([StoreUnreadableException]): only that report offers
 * "Start fresh", and Start fresh deletes the only key of the settings and the pod state.
 *
 * A JVM test has no Keystore. [FailingKey] makes the JVM's own AES-GCM fail in the same way: `Cipher.init` reads the
 * key's bytes, and reading them throws what the Keystore would. The Android Keystore exceptions have no public
 * constructor in the SDK jar, so they are mocks; a mock is an instance of its class, which is all the check looks at.
 */
class KusiKeystoreFailureTest {

    @TempDir lateinit var dir: File

    /** A key the cipher cannot use: every `Cipher.init` with it throws [failure]. */
    private class FailingKey(private val failure: Exception) : SecretKey {

        var uses = 0

        override fun getAlgorithm() = "AES"
        override fun getFormat() = "RAW"
        override fun getEncoded(): ByteArray {
            uses++
            throw failure
        }
    }

    /** The keys of [real], except that a read gets [key]. */
    private class KeysWith(private val key: SecretKey, private val real: MemoryKeys) : KeystoreStoreCipher.Keys by real {

        override fun load(): SecretKey = key
    }

    /**
     * A mock of an Android Keystore exception that a failure report can print. A mock's constructor never runs, so
     * without these two its stack trace and its suppressed list are null, and Truth and Gradle then fail with a
     * NullPointerException of their own instead of reporting the real failure.
     */
    private inline fun <reified T : Throwable> androidException(): T = mock {
        on { stackTrace } doReturn emptyArray()
        on { suppressed } doReturn emptyArray()
    }

    private fun keystoreFailure() = InvalidKeyException("Keystore operation failed", androidException<KeyStoreException>())

    private fun sealedWith(keys: MemoryKeys) = KeystoreStoreCipher(keys).encrypt(byteArrayOf(1, 2, 3))

    private fun openWith(keys: KeystoreStoreCipher.Keys) =
        AndroidStorage.openWith(AndroidStorage.Setup(File(dir, "store"), keys, File(dir, "old.xml"), { emptyMap<String, Any>() }))

    private val storeFile get() = File(dir, "store/preferences.store")

    @Test
    fun `a Keystore failure while the key is used is tried three times and passed on, not unreadable`() {
        val keys = MemoryKeys()
        val sealed = sealedWith(keys)
        val key = FailingKey(keystoreFailure())

        val thrown = assertThrows<InvalidKeyException> { KeystoreStoreCipher(KeysWith(key, keys)).decrypt(sealed) }

        assertThat(thrown.cause).isInstanceOf(KeyStoreException::class.java)
        assertThat(key.uses).isEqualTo(3)
    }

    @Test
    fun `a Keystore failure deeper in the causes counts too`() {
        val keys = MemoryKeys()
        val sealed = sealedWith(keys)
        val key = FailingKey(InvalidKeyException("init failed", ProviderException("keystore", androidException<KeyStoreException>())))

        assertThrows<InvalidKeyException> { KeystoreStoreCipher(KeysWith(key, keys)).decrypt(sealed) }

        assertThat(key.uses).isEqualTo(3)
    }

    @Test
    fun `a locked Keystore is a Keystore failure, not unreadable`() {
        val keys = MemoryKeys()
        val sealed = sealedWith(keys)
        val key = FailingKey(androidException<UserNotAuthenticatedException>())

        val thrown = assertThrows<InvalidKeyException> { KeystoreStoreCipher(KeysWith(key, keys)).decrypt(sealed) }

        assertThat(thrown).isInstanceOf(UserNotAuthenticatedException::class.java)
        assertThat(key.uses).isEqualTo(3)
    }

    @Test
    fun `a key the cipher refuses for another reason is unreadable at once`() {
        val keys = MemoryKeys()
        val sealed = sealedWith(keys)
        val key = FailingKey(InvalidKeyException("Unsupported key"))

        assertThrows<SealedDataUnreadableException> { KeystoreStoreCipher(KeysWith(key, keys)).decrypt(sealed) }

        assertThat(key.uses).isEqualTo(1)
    }

    @Test
    fun `a Keystore failure at the start is no unreadable store, and the file and the key stay`() {
        val keys = MemoryKeys()
        openWith(keys).run {
            store.edit(commit = true) { putString("a", "1") }
            close()
        }
        val before = storeFile.readBytes()
        val realKey = keys.key

        val opened = openWith(KeysWith(FailingKey(keystoreFailure()), keys))
        try {
            // So the start screen does not offer Start fresh (SettingsUnreadableActivity).
            assertThat(opened.failure).isNotNull()
            assertThat(opened.failure).isNotInstanceOf(StoreUnreadableException::class.java)
            assertThat(opened.store.getAll()).isEmpty()
        } finally {
            opened.close()
        }
        assertThat(storeFile.readBytes()).isEqualTo(before)
        assertThat(keys.key).isSameInstanceAs(realKey)

        // Once the Keystore answers again, the same file opens with the same key.
        val again = openWith(keys)
        try {
            assertThat(again.failure).isNull()
            assertThat(again.store.getString("a", "")).isEqualTo("1")
        } finally {
            again.close()
        }
    }

    @Test
    fun `a key the cipher refuses at the start is an unreadable store, the one case for Start fresh`() {
        val keys = MemoryKeys()
        openWith(keys).run {
            store.edit(commit = true) { putString("a", "1") }
            close()
        }

        val opened = openWith(KeysWith(FailingKey(InvalidKeyException("Unsupported key")), keys))
        try {
            assertThat(opened.failure).isInstanceOf(StoreUnreadableException::class.java)
        } finally {
            opened.close()
        }
    }
}
