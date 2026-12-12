package kz.example.splitbill.data.remote.firebase

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Source
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kz.example.splitbill.data.ProfileDto
import kz.example.splitbill.data.ProfileException
import kz.example.splitbill.data.ProfileRemoteDataSource
import java.util.Date

/**
 * User profiles in Cloud Firestore: the document users/{uid}. firestore.rules allow only its owner to read and write it.
 * Offline access is provided by Room, so here we always want the real answer of the server:
 * reads use Source.SERVER, and writes use transactions, which (unlike set/update) fail offline instead of waiting forever.
 */
class FirestoreProfileDataSource(private val firestore: FirebaseFirestore?) : ProfileRemoteDataSource {

    override suspend fun load(uid: String): ProfileDto? = call { db ->
        db.collection(USERS).document(uid).get(Source.SERVER).await().takeIf { it.exists() }?.toDto()
    }

    override suspend fun createIfMissing(uid: String, profile: ProfileDto): ProfileDto = call { db ->
        val document = db.collection(USERS).document(uid)
        db.runTransaction { transaction ->
            val existing = transaction.get(document)
            if (existing.exists()) existing.toDto()
            else {
                transaction.set(
                    document,
                    mapOf(
                        NAME to profile.displayName,
                        EMAIL to profile.email,
                        CREATED_AT to (profile.createdAt?.let { Timestamp(Date(it)) } ?: Timestamp.now()),
                        UPDATED_AT to FieldValue.serverTimestamp()
                    )
                )
                profile
            }
        }.await()
    }

    override suspend fun updateName(uid: String, name: String) {
        call { db ->
            val document = db.collection(USERS).document(uid)
            db.runTransaction { it.update(document, NAME, name, UPDATED_AT, FieldValue.serverTimestamp()) }.await()
        }
    }

    private fun DocumentSnapshot.toDto() = ProfileDto(
        displayName = getString(NAME).orEmpty(),
        email = getString(EMAIL).orEmpty(),
        createdAt = getTimestamp(CREATED_AT)?.toDate()?.time
    )

    private suspend fun <T> call(block: suspend (FirebaseFirestore) -> T): T {
        val db = firestore ?: throw ProfileException("Firebase не настроен: добавьте google-services.json (см. README)")
        return try {
            withTimeout(TIMEOUT) { block(db) }
        } catch (e: TimeoutCancellationException) {
            throw ProfileException("Сервер не ответил вовремя. Проверьте сеть и попробуйте ещё раз.", e)
        } catch (e: FirebaseFirestoreException) {
            throw ProfileException(
                when (e.code) {
                    Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED -> "Нет подключения к серверу. Проверьте интернет."
                    Code.PERMISSION_DENIED, Code.UNAUTHENTICATED -> "Нет доступа к профилю. Выйдите из аккаунта и войдите снова."
                    Code.NOT_FOUND -> "База Firestore или профиль не найдены."
                    else -> "Не удалось получить профиль. Попробуйте ещё раз."
                }, e
            )
        }
    }

    private companion object {
        const val TIMEOUT = 15_000L
        const val USERS = "users"
        const val NAME = "displayName"
        const val EMAIL = "email"
        const val CREATED_AT = "createdAt"
        const val UPDATED_AT = "updatedAt"
    }
}
