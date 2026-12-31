package com.example.data

import android.content.Context
import com.example.R
import com.example.crypto.EcPublicJwk
import com.example.crypto.LinkoCrypto
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.PrivateKey
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKey

class LinkoRepository(
    val db: FirebaseFirestore,
    private val appContext: Context
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        context.applicationContext
    )

    private val auth = Firebase.auth
    private val sharedKeyCache = ConcurrentHashMap<String, SecretKey>()

    fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing LINKO data.")

    fun currentUidOrNull(): String? = auth.currentUser?.uid

    fun ensureLocalKeyPair(): Pair<PrivateKey, EcPublicJwk> =
        LinkoCrypto.generateOrLoadIdentityKeyPair(appContext)

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getProfileOnce(uid: String): Result<UserProfile?> {
        val path = "users/$uid"
        return try {
            val snap = db.collection("users").document(uid).get().await()
            Result.success(
                if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun isHandleAvailable(rawHandle: String): Result<Boolean> {
        val handle = rawHandle.trim().lowercase().removePrefix("@")
        val path = "handles/$handle"
        return try {
            require(handle.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                "Handle must be 3–24 lowercase letters, numbers, or underscores."
            }
            val snap = db.collection("handles").document(handle).get().await()
            Result.success(!snap.exists() || snap.getString("uid") == currentUidOrNull())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createOrClaimProfile(
        rawHandle: String,
        displayName: String,
        bio: String,
        avatarColor: String,
        avatarBase64: String? = null,
        forcedLinkoId: String? = null
    ): Result<UserProfile> {
        val path = "users/${currentUidOrNull() ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val handle = rawHandle.trim().lowercase().removePrefix("@")
            require(handle.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                "Handle must be 3–24 lowercase letters, numbers, or underscores."
            }
            val cleanName = displayName.trim().take(50)
            require(cleanName.isNotEmpty()) { "Display name is required." }
            val cleanBio = bio.trim().take(160)
            val linkoId = forcedLinkoId ?: LinkoCrypto.generateLinkoId()

            // Verify handle not owned by someone else
            val existingHandle = db.collection("handles").document(handle).get().await()
            if (existingHandle.exists() && existingHandle.getString("uid") != uid) {
                return Result.failure(IllegalStateException("@$handle is already taken."))
            }

            val (_, pubJwk) = ensureLocalKeyPair()
            val batch = db.batch()

            val userMap = mutableMapOf<String, Any?>(
                "uid" to uid,
                "handle" to handle,
                "linkoId" to linkoId,
                "displayName" to cleanName,
                "bio" to cleanBio,
                "avatarColor" to avatarColor,
                "avatarBase64" to avatarBase64?.takeIf { it.isNotBlank() },
                "contactUids" to emptyList<String>(),
                "readReceiptsEnabled" to true,
                "typingIndicatorsEnabled" to true,
                "defaultTtl" to 5,
                "isOnline" to true,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "showLastSeen" to true,
                "blockedUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val handleMap = mapOf(
                "uid" to uid,
                "handle" to handle,
                "linkoId" to linkoId,
                "displayName" to cleanName,
                "avatarColor" to avatarColor,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val idMap = mapOf(
                "uid" to uid,
                "linkoId" to linkoId,
                "handle" to handle,
                "displayName" to cleanName,
                "avatarColor" to avatarColor,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val keyMap = mapOf(
                "uid" to uid,
                "kty" to pubJwk.kty,
                "crv" to pubJwk.crv,
                "x" to pubJwk.x,
                "y" to pubJwk.y,
                "algorithm" to pubJwk.algorithm,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            batch.set(db.collection("users").document(uid), userMap)
            batch.set(db.collection("handles").document(handle), handleMap)
            batch.set(db.collection("linkoIds").document(linkoId), idMap)
            batch.set(db.collection("publicKeys").document(uid), keyMap)
            batch.commit().await()

            Result.success(
                UserProfile(
                    id = uid,
                    uid = uid,
                    handle = handle,
                    linkoId = linkoId,
                    displayName = cleanName,
                    bio = cleanBio,
                    avatarColor = avatarColor,
                    avatarBase64 = avatarBase64
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishCurrentPublicKey(): Result<EcPublicJwk> {
        val path = "publicKeys/${currentUidOrNull() ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val (_, jwk) = ensureLocalKeyPair()
            db.collection("publicKeys").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "kty" to jwk.kty,
                    "crv" to jwk.crv,
                    "x" to jwk.x,
                    "y" to jwk.y,
                    "algorithm" to jwk.algorithm,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(jwk)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun getSharedAesKey(peerUid: String): SecretKey? {
        sharedKeyCache[peerUid]?.let { return it }
        return try {
            val (myPriv, _) = ensureLocalKeyPair()
            val snap = db.collection("publicKeys").document(peerUid).get().await()
            if (!snap.exists()) return null
            val doc = snap.toObject(PublicKeyDoc::class.java) ?: return null
            if (doc.x.isBlank() || doc.y.isBlank()) return null
            val jwk = EcPublicJwk(doc.kty, doc.crv, doc.x, doc.y, doc.algorithm)
            val key = LinkoCrypto.deriveSharedAesKey(myPriv, jwk)
            sharedKeyCache[peerUid] = key
            key
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "publicKeys/$peerUid")
            null
        }
    }

    fun clearSharedKeyCache() {
        sharedKeyCache.clear()
    }

    suspend fun updateProfile(
        current: UserProfile,
        displayName: String? = null,
        bio: String? = null,
        avatarColor: String? = null,
        avatarBase64: String? = current.avatarBase64,
        removeAvatar: Boolean = false,
        readReceiptsEnabled: Boolean? = null,
        typingIndicatorsEnabled: Boolean? = null,
        defaultTtl: Int? = null,
        contactUids: List<String>? = null,
        showLastSeen: Boolean? = null,
        blockedUids: List<String>? = null
    ): Result<Unit> {
        val path = "users/${current.uid}"
        return try {
            val uid = requireUserId()
            val newName = (displayName ?: current.displayName).trim().take(50).ifEmpty { current.displayName }
            val newBio = (bio ?: current.bio).trim().take(160)
            val newColor = avatarColor ?: current.avatarColor
            val updates = mutableMapOf<String, Any>(
                "displayName" to newName,
                "bio" to newBio,
                "avatarColor" to newColor,
                "readReceiptsEnabled" to (readReceiptsEnabled ?: current.readReceiptsEnabled),
                "typingIndicatorsEnabled" to (typingIndicatorsEnabled ?: current.typingIndicatorsEnabled),
                "defaultTtl" to (defaultTtl ?: current.defaultTtl).let { if (it in listOf(3, 5, 8)) it else 5 },
                "showLastSeen" to (showLastSeen ?: current.showLastSeen),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (removeAvatar) {
                updates["avatarBase64"] = FieldValue.delete()
            } else if (!avatarBase64.isNullOrBlank()) {
                updates["avatarBase64"] = avatarBase64
            }
            if (contactUids != null) {
                updates["contactUids"] = contactUids.distinct().take(200)
            }
            if (blockedUids != null) {
                updates["blockedUids"] = blockedUids.distinct().take(200)
            }

            val batch = db.batch()
            batch.update(db.collection("users").document(uid), updates)
            batch.update(
                db.collection("handles").document(current.handle),
                mapOf("displayName" to newName, "avatarColor" to newColor, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("linkoIds").document(current.linkoId),
                mapOf("displayName" to newName, "avatarColor" to newColor, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallerTune(tuneId: String): Result<Unit> {
        val clean = tuneId.trim().take(64).ifBlank { "classic_ringback" }
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "callerTuneId" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchUserCallerTuneId(targetUid: String): String {
        if (targetUid.isBlank()) return "classic_ringback"
        return runCatching {
            val snap = db.collection("users").document(targetUid).get().await()
            snap.getString("callerTuneId")?.takeIf { it.isNotBlank() } ?: "classic_ringback"
        }.getOrDefault("classic_ringback")
    }

    suspend fun uploadCustomCallerTune(
        title: String,
        audioBase64: String,
        mimeType: String,
        durationMs: Long
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80).ifBlank { "Custom Caller Tune" }
            val safeDur = durationMs.coerceIn(1_000L, 35_000L)
            val payload = mapOf(
                "uid" to uid,
                "title" to cleanTitle,
                "audioBase64" to audioBase64,
                "mimeType" to mimeType.take(40).ifBlank { "audio/mp4" },
                "durationMs" to safeDur,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("callerTunes").document(uid).set(payload).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "callerTuneId" to com.example.calls.LinkoToneCatalog.CALLER_TUNE_CUSTOM,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchPeerCallerTune(context: Context, targetUid: String): PeerCallerTune {
        if (targetUid.isBlank()) return PeerCallerTune("classic_ringback", "Classic Ringback", null)
        val tuneId = fetchUserCallerTuneId(targetUid)
        if (tuneId != com.example.calls.LinkoToneCatalog.CALLER_TUNE_CUSTOM) {
            val preset = com.example.calls.LinkoToneCatalog.findCallerTune(tuneId)
            return PeerCallerTune(preset.id, preset.title, null)
        }
        return runCatching {
            val snap = db.collection("callerTunes").document(targetUid).get().await()
            if (!snap.exists()) return PeerCallerTune("classic_ringback", "Classic Ringback", null)
            val title = snap.getString("title")?.takeIf { it.isNotBlank() } ?: "Custom Caller Tune"
            val b64 = snap.getString("audioBase64").orEmpty()
            val versionTag = (snap.getTimestamp("updatedAt")?.seconds ?: b64.hashCode().toLong()).toString()
            val cachedFile = com.example.calls.LinkoAudioClipper.saveCachedPeerCallerTune(
                context = context,
                peerUid = targetUid,
                versionTag = versionTag,
                base64 = b64
            )
            if (cachedFile != null) {
                PeerCallerTune(com.example.calls.LinkoToneCatalog.CALLER_TUNE_CUSTOM, title, cachedFile)
            } else {
                PeerCallerTune("classic_ringback", "Classic Ringback", null)
            }
        }.getOrDefault(PeerCallerTune("classic_ringback", "Classic Ringback", null))
    }

    suspend fun renameHandle(current: UserProfile, rawNewHandle: String): Result<String> {
        val path = "handles/${rawNewHandle.trim().lowercase().removePrefix("@")}"
        return try {
            val uid = requireUserId()
            val newHandle = rawNewHandle.trim().lowercase().removePrefix("@")
            require(newHandle.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                "Handle must be 3–24 lowercase letters, numbers, or underscores."
            }
            if (newHandle == current.handle) return Result.success(newHandle)

            val taken = db.collection("handles").document(newHandle).get().await()
            if (taken.exists() && taken.getString("uid") != uid) {
                return Result.failure(IllegalStateException("@$newHandle is already taken."))
            }

            val batch = db.batch()
            batch.set(
                db.collection("handles").document(newHandle),
                mapOf(
                    "uid" to uid,
                    "handle" to newHandle,
                    "linkoId" to current.linkoId,
                    "displayName" to current.displayName,
                    "avatarColor" to current.avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(db.collection("handles").document(current.handle))
            batch.update(
                db.collection("users").document(uid),
                mapOf("handle" to newHandle, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("linkoIds").document(current.linkoId),
                mapOf("handle" to newHandle, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(newHandle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupByQuery(rawQuery: String): Result<LookupResult?> {
        val query = rawQuery.trim()
        if (query.isBlank()) return Result.success(null)
        return try {
            val uid: String?
            val upper = query.uppercase()
            if (upper.matches(Regex("^LNK-[A-Z0-9]{4}-[A-Z0-9]{4}$"))) {
                val snap = db.collection("linkoIds").document(upper).get().await()
                uid = snap.getString("uid")
            } else {
                val handle = query.lowercase().removePrefix("@")
                if (!handle.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                    return Result.success(null)
                }
                val snap = db.collection("handles").document(handle).get().await()
                uid = snap.getString("uid")
            }
            if (uid.isNullOrBlank()) return Result.success(null)
            val userSnap = db.collection("users").document(uid).get().await()
            if (!userSnap.exists()) return Result.success(null)
            val profile = userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(null)
            Result.success(
                LookupResult(
                    uid = profile.uid.ifBlank { uid },
                    handle = profile.handle,
                    linkoId = profile.linkoId,
                    displayName = profile.displayName,
                    bio = profile.bio,
                    avatarColor = profile.avatarColor,
                    avatarBase64 = profile.avatarBase64
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "lookup/$query")
            Result.failure(e)
        }
    }

    suspend fun addContactUid(current: UserProfile, peerUid: String): Result<Unit> {
        if (peerUid == current.uid || current.contactUids.contains(peerUid)) return Result.success(Unit)
        return updateProfile(current = current, contactUids = current.contactUids + peerUid)
    }

    suspend fun fetchUserAvatarBase64(targetUid: String): String? {
        if (targetUid.isBlank()) return null
        return try {
            val snap = db.collection("users").document(targetUid).get().await()
            snap.getString("avatarBase64")?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setPresence(online: Boolean, showLastSeen: Boolean) {
        val uid = currentUidOrNull() ?: return
        try {
            val updates = mutableMapOf<String, Any>(
                "isOnline" to (online && showLastSeen),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(updates).await()
        } catch (_: Exception) {
        }
    }

    suspend fun fetchUserPresence(targetUid: String): PeerPresence? {
        if (targetUid.isBlank()) return null
        return try {
            val snap = db.collection("users").document(targetUid).get().await()
            if (!snap.exists()) return null
            PeerPresence(
                online = snap.getBoolean("isOnline") ?: false,
                lastSeenAt = snap.getTimestamp("lastSeenAt"),
                showLastSeen = snap.getBoolean("showLastSeen") ?: true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun observeUserPresence(targetUid: String): Flow<PeerPresence> = callbackFlow {
        if (targetUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val reg = db.collection("users").document(targetUid)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null && snap.exists()) {
                    trySend(
                        PeerPresence(
                            online = snap.getBoolean("isOnline") ?: false,
                            lastSeenAt = snap.getTimestamp("lastSeenAt"),
                            showLastSeen = snap.getBoolean("showLastSeen") ?: true
                        )
                    )
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun reportUser(targetUid: String, reason: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(300).ifBlank { "Inappropriate behavior" }
            db.collection("reports").document().set(
                mapOf(
                    "reporterUid" to uid,
                    "targetUid" to targetUid.take(128),
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    // --- Secret Backup Key & Account Recovery ---
    suspend fun registerSecretBackupKey(profile: UserProfile, oldKeyHash: String? = null): Result<String> {
        return try {
            val uid = requireUserId()
            val rawKey = LinkoCrypto.generateSecretBackupKey()
            val keyHash = LinkoCrypto.hashRecoveryKey(rawKey)
            val proofHash = LinkoCrypto.deriveProofHash(keyHash)

            val batch = db.batch()
            if (!oldKeyHash.isNullOrBlank() && oldKeyHash != keyHash) {
                batch.delete(db.collection("recoveryKeys").document(oldKeyHash))
            }
            batch.set(
                db.collection("recoveryKeys").document(keyHash),
                mapOf(
                    "uid" to uid,
                    "keyHash" to keyHash,
                    "handle" to profile.handle,
                    "linkoId" to profile.linkoId,
                    "displayName" to profile.displayName,
                    "avatarColor" to profile.avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("recoveryProofs").document(uid),
                mapOf(
                    "uid" to uid,
                    "proofHash" to proofHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(rawKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "recoveryKeys")
            Result.failure(e)
        }
    }

    suspend fun lookupRecoveryProfile(rawSecretKey: String): Result<RecoveryKeyDoc?> {
        val keyHash = LinkoCrypto.hashRecoveryKey(rawSecretKey)
        return try {
            val snap = db.collection("recoveryKeys").document(keyHash).get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(snap.toObject(RecoveryKeyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "recoveryKeys/$keyHash")
            Result.failure(e)
        }
    }

    suspend fun restoreProfileFromRecoveryKey(
        rawSecretKey: String,
        target: RecoveryKeyDoc,
        encryptedBackupFileContent: String? = null
    ): Result<UserProfile> {
        return try {
            val newUid = requireUserId()
            val keyHash = LinkoCrypto.hashRecoveryKey(rawSecretKey)
            val proofHash = LinkoCrypto.deriveProofHash(keyHash)
            val oldUid = target.uid

            // Optional .linko-backup file decryption to restore profile extras & E2EE keypair
            var restoredBio = ""
            var restoredAvatar: String? = null
            var restoredContacts: List<String> = emptyList()
            if (!encryptedBackupFileContent.isNullOrBlank()) {
                val decrypted = LinkoCrypto.decryptBackupPayload(encryptedBackupFileContent, rawSecretKey)
                    ?: return Result.failure(IllegalArgumentException("Backup file could not be decrypted with this key."))
                val root = JSONObject(decrypted)
                val pJson = root.optJSONObject("profile")
                if (pJson != null) {
                    restoredBio = pJson.optString("bio", "")
                    restoredAvatar = pJson.optString("avatarBase64", "").ifBlank { null }
                    val cArr = pJson.optJSONArray("contactUids")
                    if (cArr != null) {
                        restoredContacts = List(cArr.length()) { cArr.optString(it) }.filter { it.isNotBlank() }
                    }
                }
                val kJson = root.optJSONObject("e2eeKeyPair")
                if (kJson != null) {
                    val pkcs8 = kJson.optString("pkcs8Base64", "")
                    val x = kJson.optString("x", "")
                    val y = kJson.optString("y", "")
                    if (pkcs8.isNotBlank() && x.isNotBlank() && y.isNotBlank()) {
                        LinkoCrypto.importKeyPair(
                            appContext,
                            pkcs8,
                            EcPublicJwk(x = x, y = y)
                        )
                        clearSharedKeyCache()
                    }
                }
            }

            val (_, pubJwk) = ensureLocalKeyPair()
            val batch = db.batch()

            // If transferring from a different UID, prove key knowledge atomically
            if (oldUid != newUid) {
                batch.set(
                    db.collection("recoveryTransfers").document(oldUid),
                    mapOf(
                        "oldUid" to oldUid,
                        "newUid" to newUid,
                        "claimKeyHash" to keyHash,
                        "proofHash" to proofHash,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val userPayload = mutableMapOf<String, Any?>(
                "uid" to newUid,
                "handle" to target.handle,
                "linkoId" to target.linkoId,
                "displayName" to target.displayName,
                "bio" to restoredBio,
                "avatarColor" to target.avatarColor,
                "avatarBase64" to restoredAvatar,
                "contactUids" to restoredContacts,
                "readReceiptsEnabled" to true,
                "typingIndicatorsEnabled" to true,
                "defaultTtl" to 5,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            batch.set(db.collection("users").document(newUid), userPayload)
            batch.update(
                db.collection("handles").document(target.handle),
                mapOf(
                    "uid" to newUid,
                    "linkoId" to target.linkoId,
                    "displayName" to target.displayName,
                    "avatarColor" to target.avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("linkoIds").document(target.linkoId),
                mapOf(
                    "uid" to newUid,
                    "handle" to target.handle,
                    "displayName" to target.displayName,
                    "avatarColor" to target.avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("recoveryKeys").document(keyHash),
                mapOf(
                    "uid" to newUid,
                    "handle" to target.handle,
                    "linkoId" to target.linkoId,
                    "displayName" to target.displayName,
                    "avatarColor" to target.avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("recoveryProofs").document(newUid),
                mapOf(
                    "uid" to newUid,
                    "proofHash" to proofHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("publicKeys").document(newUid),
                mapOf(
                    "uid" to newUid,
                    "kty" to pubJwk.kty,
                    "crv" to pubJwk.crv,
                    "x" to pubJwk.x,
                    "y" to pubJwk.y,
                    "algorithm" to pubJwk.algorithm,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                UserProfile(
                    id = newUid,
                    uid = newUid,
                    handle = target.handle,
                    linkoId = target.linkoId,
                    displayName = target.displayName,
                    bio = restoredBio,
                    avatarColor = target.avatarColor,
                    avatarBase64 = restoredAvatar,
                    contactUids = restoredContacts
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "recoveryTransfers")
            Result.failure(e)
        }
    }

    fun buildExportJson(profile: UserProfile, conversations: List<Conversation>, includeKeyPair: Boolean): String {
        val root = JSONObject().apply {
            put("app", "LINKO")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("profile", JSONObject().apply {
                put("uid", profile.uid)
                put("handle", profile.handle)
                put("linkoId", profile.linkoId)
                put("displayName", profile.displayName)
                put("bio", profile.bio)
                put("avatarColor", profile.avatarColor)
                if (!profile.avatarBase64.isNullOrBlank()) put("avatarBase64", profile.avatarBase64)
                put("contactUids", JSONArray(profile.contactUids))
                put("readReceiptsEnabled", profile.readReceiptsEnabled)
                put("typingIndicatorsEnabled", profile.typingIndicatorsEnabled)
                put("defaultTtl", profile.defaultTtl)
            })
            put("conversations", JSONArray().apply {
                conversations.forEach { conv ->
                    put(JSONObject().apply {
                        put("id", conv.id)
                        put("type", conv.type)
                        put("title", conv.title)
                        put("description", conv.description)
                        put("memberUids", JSONArray(conv.memberUids))
                        put("lastPreview", conv.lastPreview)
                    })
                }
            })
            if (includeKeyPair) {
                val kp = LinkoCrypto.exportKeyPair(appContext)
                put("e2eeKeyPair", JSONObject().apply {
                    put("pkcs8Base64", kp.pkcs8Base64)
                    put("kty", kp.publicJwk.kty)
                    put("crv", kp.publicJwk.crv)
                    put("x", kp.publicJwk.x)
                    put("y", kp.publicJwk.y)
                })
            }
        }
        return root.toString(2)
    }

    suspend fun deleteAccountCompletely(profile: UserProfile): Result<Unit> {
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("users").document(uid))
            if (profile.handle.isNotBlank()) batch.delete(db.collection("handles").document(profile.handle))
            if (profile.linkoId.isNotBlank()) batch.delete(db.collection("linkoIds").document(profile.linkoId))
            batch.delete(db.collection("publicKeys").document(uid))
            batch.delete(db.collection("recoveryProofs").document(uid))
            batch.commit().await()
            LinkoCrypto.clearLocalKeys(appContext)
            clearSharedKeyCache()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${profile.uid}")
            Result.failure(e)
        }
    }
}
