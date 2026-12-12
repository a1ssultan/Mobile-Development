package kz.example.splitbill.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kz.example.splitbill.FakeProfileRemote
import kz.example.splitbill.FakeUserDao
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.AuthUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryTest {
    private val ali = AuthState.Authenticated(AuthUser("A", "ali@mail.kz", "Али", 111))
    private val dana = AuthState.Authenticated(AuthUser("B", "dana@mail.kz", null, 222))
    private val session = MutableStateFlow<AuthState>(ali)
    private val remote = FakeProfileRemote()
    private val repository = ProfileRepository(remote, FakeUserDao(), session) { 999 }

    @Test fun remoteProfileIsCached() = runTest {
        remote.documents["A"] = ProfileDto("Имя с сервера", "ali@mail.kz", 111)
        repository.refresh()
        val profile = repository.profile.first()!!
        assertEquals("Имя с сервера", profile.displayName)
        assertEquals(999, profile.syncedAt)
    }

    @Test fun missingDocumentIsCreatedAfterInterruptedRegistration() = runTest {
        remote.failure = ProfileException("offline")
        assertTrue(runCatching { repository.refresh() }.exceptionOrNull() is ProfileException)
        assertNull(repository.profile.first())

        remote.failure = null
        repository.refresh()
        assertEquals(ProfileDto("Али", "ali@mail.kz", 111), remote.documents["A"])
        assertEquals("Али", repository.profile.first()?.displayName)
    }

    @Test fun failedUpdateChangesNothing() = runTest {
        repository.refresh()
        remote.failure = ProfileException("offline")
        assertTrue(runCatching { repository.updateName("Новое") }.isFailure)
        assertEquals("Али", repository.profile.first()?.displayName)

        remote.failure = null
        repository.updateName("Новое")
        assertEquals("Новое", remote.documents["A"]?.displayName)
        assertEquals("Новое", repository.profile.first()?.displayName)
    }

    @Test fun anotherAccountDoesNotSeeTheCachedProfile() = runTest {
        repository.refresh()
        session.value = dana
        assertNull(repository.profile.first())
        repository.refresh()
        assertEquals("dana", repository.profile.first()?.displayName)
        session.value = ali
        assertEquals("Али", repository.profile.first()?.displayName)
    }

    @Test fun guestIsRejected() = runTest {
        session.value = AuthState.Guest
        assertNull(repository.profile.first())
        assertTrue(runCatching { repository.refresh() }.exceptionOrNull() is AuthRequiredException)
        assertTrue(runCatching { repository.updateName("X") }.exceptionOrNull() is AuthRequiredException)
    }
}
