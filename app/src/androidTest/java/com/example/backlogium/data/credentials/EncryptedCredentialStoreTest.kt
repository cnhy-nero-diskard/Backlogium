package com.example.backlogium.data.credentials

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedCredentialStoreTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun clearStoredCloudCredentials() = runBlocking {
        EncryptedCredentialStore(context).clearCloudCredentials()
        EncryptedCredentialStore(context).clearJevKey()
    }

    @Test
    fun cloudCredentialFileDoesNotContainRawTokenAndDisplayIsMasked() = runBlocking {
        val store = EncryptedCredentialStore(context)
        val endpoint = "https://reader.example.com/read"
        val token = "test-cloud-reader-token"
        store.clearCloudCredentials()
        store.writeCloudCredentials(endpoint, token)

        assertEquals(CloudCredentials(endpoint, token), store.readCloudCredentials())
        val file = context.filesDir.resolve("datastore/credentials.preferences_pb")
        assertTrue("DataStore should create its file under filesDir", file.exists())
        assertFalse(String(file.readBytes(), Charsets.UTF_8).contains(token))
        assertEquals("\u2022".repeat(token.length - 4) + token.takeLast(4), maskCredential(token))
    }

    @Test
    fun jevKeyIsEncryptedReplacedAndClearedWithoutTouchingOtherCredentials() = runBlocking {
        val store = EncryptedCredentialStore(context)
        store.writeCloudCredentials("https://reader.example.com/read", "test-cloud-reader-token")
        store.writeJevKey("first-typesafe-key")
        store.writeJevKey("second-typesafe-key")

        assertEquals("second-typesafe-key", EncryptedCredentialStore(context).readJevKey())
        val file = context.filesDir.resolve("datastore/credentials.preferences_pb")
        assertFalse(String(file.readBytes(), Charsets.UTF_8).contains("typesafe-key"))

        store.clearJevKey()
        assertNull(store.readJevKey())
        assertEquals("test-cloud-reader-token", store.readCloudCredentials()?.token)
    }
}
