package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface PushOutcome {
    data object Synced : PushOutcome
    data class Conflict(val remoteOrder: FirestoreOrder) : PushOutcome
    data class Failure(val error: Throwable) : PushOutcome
}

class FirestoreSyncDataSource(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing with Firestore.")

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<FirestoreUserProfile> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val docPath = "users/$uid/profile/main"
        return try {
            val docRef = userRoot(uid).collection("profile").document("main")
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val role = if (email.equals("sumantri.wahana@gmail.com", ignoreCase = true)) {
                    UserRole.OWNER.name
                } else {
                    UserRole.STAF_DAPUR.name
                }
                val profile = FirestoreUserProfile(
                    id = "main",
                    userId = uid,
                    displayName = displayName.ifBlank { "Staff Dapur Bumbu Jawa" },
                    email = email,
                    role = role
                )
                docRef.set(profile.toCreateMap()).await()
                Result.success(profile)
            } else {
                val existing = snap.toObject(
                    FirestoreUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: FirestoreUserProfile(id = "main", userId = uid, displayName = displayName)
                Result.success(existing)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pushCustomer(customer: FirestoreCustomer): Result<Unit> {
        val uid = requireUserId()
        val docRef = userRoot(uid).collection("customers").document(customer.id)
        return try {
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(customer.toCreateMap(uid)).await()
            } else {
                docRef.update(customer.toUpdateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun pushMenuItem(item: FirestoreMenuItem): Result<Unit> {
        val uid = requireUserId()
        val docRef = userRoot(uid).collection("menuItems").document(item.id)
        return try {
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(item.toCreateMap(uid)).await()
            } else {
                docRef.update(item.toUpdateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun pushOrderOptimistic(
        order: FirestoreOrder,
        expectedBaseVersion: Long,
        forceOverwrite: Boolean = false
    ): PushOutcome {
        val uid = requireUserId()
        val docRef = userRoot(uid).collection("orders").document(order.id)
        return try {
            val outcome = db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    tx.set(docRef, order.toCreateMap(uid))
                    PushOutcome.Synced
                } else {
                    val remote = snapshot.toObject(
                        FirestoreOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val remoteVersion = remote?.version ?: 0L
                    if (!forceOverwrite && remote != null && remoteVersion > expectedBaseVersion) {
                        PushOutcome.Conflict(remote)
                    } else {
                        val bumpedOrder = order.copy(
                            version = maxOf(order.version, remoteVersion + 1L)
                        )
                        tx.update(docRef, bumpedOrder.toUpdateMap())
                        PushOutcome.Synced
                    }
                }
            }.await()
            outcome
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            PushOutcome.Failure(e)
        }
    }

    suspend fun pushPayment(payment: FirestorePayment): Result<Unit> {
        val uid = requireUserId()
        val docRef = userRoot(uid).collection("payments").document(payment.id)
        return try {
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                docRef.set(payment.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun pushAppSettings(settings: FirestoreAppSettings): Result<Unit> {
        val uid = requireUserId()
        val docRef = userRoot(uid).collection("appSettings").document(settings.id)
        return try {
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(settings.toCreateMap(uid)).await()
            } else {
                docRef.update(settings.toUpdateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchCustomers(): Result<List<FirestoreCustomer>> {
        val uid = requireUserId()
        val path = "users/$uid/customers"
        return try {
            val snap = userRoot(uid).collection("customers").get().await()
            Result.success(
                snap.toObjects(
                    FirestoreCustomer::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchMenuItems(): Result<List<FirestoreMenuItem>> {
        val uid = requireUserId()
        val path = "users/$uid/menuItems"
        return try {
            val snap = userRoot(uid).collection("menuItems").get().await()
            Result.success(
                snap.toObjects(
                    FirestoreMenuItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchOrders(): Result<List<FirestoreOrder>> {
        val uid = requireUserId()
        val path = "users/$uid/orders"
        return try {
            val snap = userRoot(uid).collection("orders").get().await()
            Result.success(
                snap.toObjects(
                    FirestoreOrder::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchPayments(): Result<List<FirestorePayment>> {
        val uid = requireUserId()
        val path = "users/$uid/payments"
        return try {
            val snap = userRoot(uid).collection("payments").get().await()
            Result.success(
                snap.toObjects(
                    FirestorePayment::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun pushStaffMember(staff: FirestoreStaffMember): Result<Unit> {
        val uid = requireUserId()
        val docRef = userRoot(uid).collection("staffMembers").document(staff.id)
        return try {
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(staff.toCreateMap(uid)).await()
            } else {
                docRef.update(staff.toUpdateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchStaffMembers(): Result<List<FirestoreStaffMember>> {
        val uid = requireUserId()
        val path = "users/$uid/staffMembers"
        return try {
            val snap = userRoot(uid).collection("staffMembers").get().await()
            Result.success(
                snap.toObjects(
                    FirestoreStaffMember::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeRemoteOrders(uid: String): Flow<List<FirestoreOrder>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required for snapshot listeners" }
        val path = "users/$uid/orders"
        emitAll(
            userRoot(uid).collection("orders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRemotePayments(uid: String): Flow<List<FirestorePayment>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required for snapshot listeners" }
        val path = "users/$uid/payments"
        emitAll(
            userRoot(uid).collection("payments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestorePayment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }
}
