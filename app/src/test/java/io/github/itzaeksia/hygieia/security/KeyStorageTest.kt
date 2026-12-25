package io.github.itzaeksia.hygieia.security

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyStorageTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun passphraseIsCreatedOnceAndReloaded() {
        val dir = temp.newFolder("keys")
        val wrapper = SoftwareKeyWrapper()
        val first = DatabaseKeyStore(dir, wrapper).getOrCreate()
        val second = DatabaseKeyStore(dir, wrapper).getOrCreate()
        assertEquals(DatabaseKeyStore.PASSPHRASE_SIZE, first.size)
        assertContentEquals(first, second)
    }

    @Test
    fun passphraseIsNeverStoredInTheClear() {
        val dir = temp.newFolder("keys")
        val passphrase = DatabaseKeyStore(dir, SoftwareKeyWrapper()).getOrCreate()
        val stored = File(dir, DatabaseKeyStore.FILE_NAME).readBytes()
        assertFalse(stored.toList().windowed(passphrase.size).any { it == passphrase.toList() })
    }

    @Test
    fun differentMasterKeyCannotUnwrap() {
        val dir = temp.newFolder("keys")
        DatabaseKeyStore(dir, SoftwareKeyWrapper()).getOrCreate()
        assertFailsWith<KeyUnavailableException> { DatabaseKeyStore(dir, SoftwareKeyWrapper()).getOrCreate() }
    }

    @Test
    fun corruptedKeyFileIsReportedNotReplaced() {
        val dir = temp.newFolder("keys")
        val wrapper = SoftwareKeyWrapper()
        DatabaseKeyStore(dir, wrapper).getOrCreate()
        File(dir, DatabaseKeyStore.FILE_NAME).writeBytes(ByteArray(5))
        assertFailsWith<KeyUnavailableException> { DatabaseKeyStore(dir, wrapper).getOrCreate() }
        assertEquals(5, File(dir, DatabaseKeyStore.FILE_NAME).length(), "must not silently overwrite")
    }

    @Test
    fun destroyShredsKeyMaterial() {
        val dir = temp.newFolder("keys")
        val wrapper = SoftwareKeyWrapper()
        val store = DatabaseKeyStore(dir, wrapper)
        val wrapped = wrapper.wrap(ByteArray(32))
        store.getOrCreate()
        store.destroy()
        assertFalse(store.exists())
        assertFailsWith<KeyUnavailableException> { wrapper.unwrap(wrapped) }
    }
}
