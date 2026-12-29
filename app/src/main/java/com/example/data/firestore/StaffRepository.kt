package com.example.data.firestore

import com.example.data.FirestoreCollections
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Super Admin / CEO staff assignment & duty-locked access repository.
 * Firestore rules enforce that ONLY Super Admin/CEO can create/update/list staff_members.
 * Staff members can only read their own single staff_members/{uid} document.
 */
class StaffRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in or create an account first.")

    fun observeMyStaffMember(uid: String): Flow<StaffMemberDoc?> =
        db.collection(FirestoreCollections.STAFF_MEMBERS).document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(StaffMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(null)
            }

    // Super Admin / CEO only
    fun observeAllStaffMembers(): Flow<List<StaffMemberDoc>> =
        db.collection(FirestoreCollections.STAFF_MEMBERS)
            .snapshots()
            .map { snap ->
                snap.toObjects(StaffMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<StaffMemberDoc> { it.active }.thenBy { it.displayName.lowercase() })
            }

    // Super Admin / CEO only — lets CEO pick any signed-in user to appoint as staff
    fun observeAllUserAccounts(): Flow<List<UserAccountDoc>> =
        db.collection(FirestoreCollections.USER_ACCOUNTS)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserAccountDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.displayName.lowercase() }
            }

    suspend fun appointOrUpdateStaff(
        staffUid: String,
        email: String,
        displayName: String,
        jobTitle: String,
        duties: Set<StaffDuty>,
        active: Boolean,
        isExisting: Boolean,
    ): Result<Unit> {
        val cleanUid = staffUid.trim()
        val path = "${FirestoreCollections.STAFF_MEMBERS}/$cleanUid"
        return try {
            val ceoUid = requireUid()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]{4,128}$"))) {
                "Enter a valid Firebase User UID (from the signed-in user list or Firebase Console)."
            }
            val cleanEmail = email.trim().lowercase().take(120)
            require(cleanEmail.contains("@") && cleanEmail.contains(".")) {
                "Enter a valid staff email address."
            }
            val cleanName = displayName.trim().take(100)
            require(cleanName.length >= 2) { "Enter the staff member's full name." }
            val cleanTitle = jobTitle.trim().take(80).ifBlank { "Operations Staff" }

            val docRef = db.collection(FirestoreCollections.STAFF_MEMBERS).document(cleanUid)
            val dutyList = duties.map { it.name }.sorted()

            if (isExisting) {
                docRef.update(
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "jobTitle" to cleanTitle,
                        "duties" to dutyList,
                        "active" to active,
                        "assignedBySuperAdminUid" to ceoUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to cleanUid,
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "jobTitle" to cleanTitle,
                        "duties" to dutyList,
                        "active" to active,
                        "assignedBySuperAdminUid" to ceoUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Record audit trail for duty changes
            db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).document()
                .set(
                    mapOf(
                        "actionType" to "STAFF_DUTY_UPDATE",
                        "targetId" to cleanUid,
                        "summary" to "Updated staff $cleanName ($cleanTitle): active=$active, duties=${if (dutyList.isEmpty()) "NONE" else dutyList.joinToString()}",
                        "actorUid" to ceoUid,
                        "createdAtMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setStaffActive(
        staff: StaffMemberDoc,
        active: Boolean,
    ): Result<Unit> {
        val targetUid = staff.uid.ifBlank { staff.id }
        val path = "${FirestoreCollections.STAFF_MEMBERS}/$targetUid"
        return try {
            val ceoUid = requireUid()
            db.collection(FirestoreCollections.STAFF_MEMBERS).document(targetUid)
                .update(
                    mapOf(
                        "active" to active,
                        "assignedBySuperAdminUid" to ceoUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).document()
                .set(
                    mapOf(
                        "actionType" to if (active) "STAFF_ACTIVATED" else "STAFF_SUSPENDED",
                        "targetId" to targetUid,
                        "summary" to "${if (active) "Activated" else "Suspended"} staff member ${staff.displayName} (${staff.email}).",
                        "actorUid" to ceoUid,
                        "createdAtMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
