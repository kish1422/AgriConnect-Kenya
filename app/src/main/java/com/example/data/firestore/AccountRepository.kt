package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.FirestoreCollections
import com.example.data.auth.BOOTSTRAP_ADMIN_EMAILS
import com.example.domain.model.BuyerType
import com.example.domain.util.KenyaFormatters
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AccountRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in or create an account before continuing.")

    fun isVerifiedBootstrapAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        val email = user.email?.trim()?.lowercase() ?: return false
        return user.isEmailVerified && email in BOOTSTRAP_ADMIN_EMAILS
    }

    /**
     * Checks server-side admin access:
     * 1) Verified bootstrap owner email, OR
     * 2) Document existence in server-only /admins/{uid} (clients can never write there).
     */
    fun observeIsAdmin(userId: String): Flow<Boolean> = flow {
        if (userId.isBlank()) {
            emit(false)
            return@flow
        }
        if (isVerifiedBootstrapAdmin()) {
            emit(true)
            return@flow
        }
        val path = "${FirestoreCollections.ADMINS}/$userId"
        emitAll(
            db.collection(FirestoreCollections.ADMINS).document(userId)
                .snapshots()
                .map { snapshot -> snapshot.exists() }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(false)
                }
        )
    }

    fun observeUserAccount(userId: String): Flow<UserAccountDoc?> =
        db.collection(FirestoreCollections.USER_ACCOUNTS).document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserAccountDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }

    fun observeFarmerProfile(userId: String): Flow<FarmerProfileDoc?> =
        db.collection(FirestoreCollections.FARMER_PROFILES).document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(FarmerProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }

    fun observeBuyerProfile(userId: String): Flow<BuyerProfileDoc?> =
        db.collection(FirestoreCollections.BUYER_PROFILES).document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(BuyerProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }

    // Admin-only collections (rules strictly deny non-admin list access)
    fun observeAllFarmerProfilesForAdmin(): Flow<List<FarmerProfileDoc>> =
        db.collection(FirestoreCollections.FARMER_PROFILES)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmerProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<FarmerProfileDoc> {
                            when (it.approvalStatus) {
                                FarmerApprovalStatus.PENDING -> 0
                                FarmerApprovalStatus.REJECTED -> 1
                                FarmerApprovalStatus.APPROVED -> 2
                            }
                        }.thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
            }

    fun observeAllBuyerProfilesForAdmin(): Flow<List<BuyerProfileDoc>> =
        db.collection(FirestoreCollections.BUYER_PROFILES)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BuyerProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeAllUserAccountsForAdmin(): Flow<List<UserAccountDoc>> =
        db.collection(FirestoreCollections.USER_ACCOUNTS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserAccountDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }

    suspend fun registerRole(
        role: SelectableRole,
        displayName: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "${FirestoreCollections.USER_ACCOUNTS}/$uid"
        return try {
            val user = auth.currentUser ?: error("Please sign in or create an account first.")
            val email = user.email?.trim().orEmpty()
            require(email.isNotBlank()) { "Your account must provide an email address." }
            val safeName = displayName.trim().ifBlank {
                user.displayName?.trim().orEmpty().ifBlank { email.substringBefore("@") }
            }.take(100)
            require(safeName.length >= 2) { "Display name must be at least 2 characters." }

            val payload = mapOf(
                "userId" to user.uid,
                "role" to role.name,
                "email" to email,
                "displayName" to safeName,
                "emailVerified" to user.isEmailVerified,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection(FirestoreCollections.USER_ACCOUNTS).document(user.uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveFarmerProfile(
        existing: FarmerProfileDoc?,
        fullName: String,
        phoneInput: String,
        county: String,
        farmName: String,
        farmSizeAcres: Double,
        primaryProduce: String,
        idDocumentRef: String?,
        farmPhotoRef: String?,
        idDocumentStatus: DocumentUploadStatus,
        farmPhotoStatus: DocumentUploadStatus,
        phoneVerifiedFromAuth: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "${FirestoreCollections.FARMER_PROFILES}/$uid"
        return try {
            val user = auth.currentUser ?: error("Please sign in or create an account first.")
            val email = user.email?.trim().orEmpty()
            require(email.isNotBlank()) { "Your account must include an email address to save your profile." }
            val normalizedPhone = KenyaFormatters.normalizeKenyanPhoneToE164(phoneInput)
                ?: return Result.failure(IllegalArgumentException("Enter a valid Kenyan phone number (07XX, 01XX, or +254...)."))
            val cleanName = fullName.trim()
            require(cleanName.length in 2..100) { "Full name must be between 2 and 100 characters." }
            val cleanCounty = county.trim()
            require(cleanCounty in KenyaFormatters.kenyanCounties) { "Please select a valid Kenyan county." }
            val cleanFarm = farmName.trim()
            require(cleanFarm.length in 2..100) { "Farm name must be between 2 and 100 characters." }
            require(farmSizeAcres > 0.0 && farmSizeAcres <= 100000.0) { "Farm size must be greater than 0 acres." }
            val cleanProduce = primaryProduce.trim()
            require(cleanProduce.length in 2..120) { "Enter your main produce (at least 2 characters)." }

            val tokenVerifiedPhoneMatches = phoneVerifiedFromAuth && user.phoneNumber == normalizedPhone
            val safePhoneVerified = tokenVerifiedPhoneMatches ||
                (existing != null && existing.phoneVerified && existing.phoneE164 == normalizedPhone)

            val docRef = db.collection(FirestoreCollections.FARMER_PROFILES).document(user.uid)
            if (existing == null) {
                // Create strictly as PENDING with no admin review fields
                val createPayload = mapOf<String, Any?>(
                    "userId" to user.uid,
                    "fullName" to cleanName,
                    "email" to email,
                    "phoneE164" to normalizedPhone,
                    "county" to cleanCounty,
                    "farmName" to cleanFarm,
                    "farmSizeAcres" to farmSizeAcres,
                    "primaryProduce" to cleanProduce,
                    "idDocumentRef" to idDocumentRef?.trim()?.take(300)?.ifBlank { null },
                    "farmPhotoRef" to farmPhotoRef?.trim()?.take(300)?.ifBlank { null },
                    "idDocumentStatus" to idDocumentStatus.name,
                    "farmPhotoStatus" to farmPhotoStatus.name,
                    "emailVerified" to user.isEmailVerified,
                    "phoneVerified" to safePhoneVerified,
                    "verificationStatus" to FarmerApprovalStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            } else {
                require(existing.approvalStatus != FarmerApprovalStatus.APPROVED) {
                    "Your account is already verified and approved."
                }
                val updatePayload = mutableMapOf<String, Any>(
                    "fullName" to cleanName,
                    "phoneE164" to normalizedPhone,
                    "county" to cleanCounty,
                    "farmName" to cleanFarm,
                    "farmSizeAcres" to farmSizeAcres,
                    "primaryProduce" to cleanProduce,
                    "idDocumentStatus" to idDocumentStatus.name,
                    "farmPhotoStatus" to farmPhotoStatus.name,
                    "emailVerified" to user.isEmailVerified,
                    "phoneVerified" to safePhoneVerified,
                    "verificationStatus" to FarmerApprovalStatus.PENDING.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                idDocumentRef?.trim()?.take(300)?.takeIf { it.isNotBlank() }?.let {
                    updatePayload["idDocumentRef"] = it
                }
                farmPhotoRef?.trim()?.take(300)?.takeIf { it.isNotBlank() }?.let {
                    updatePayload["farmPhotoRef"] = it
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existing == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBuyerProfile(
        existing: BuyerProfileDoc?,
        fullName: String,
        organizationName: String?,
        buyerType: BuyerType,
        phoneInput: String,
        county: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "${FirestoreCollections.BUYER_PROFILES}/$uid"
        return try {
            val user = auth.currentUser ?: error("Please sign in or create an account first.")
            val email = user.email?.trim().orEmpty()
            require(email.isNotBlank()) { "Your account must include an email address to save your profile." }
            val normalizedPhone = KenyaFormatters.normalizeKenyanPhoneToE164(phoneInput)
                ?: return Result.failure(IllegalArgumentException("Enter a valid Kenyan phone number (07XX, 01XX, or +254...)."))
            val cleanName = fullName.trim()
            require(cleanName.length in 2..100) { "Full name must be between 2 and 100 characters." }
            val cleanCounty = county.trim()
            require(cleanCounty in KenyaFormatters.kenyanCounties) { "Please select a valid Kenyan county." }
            val cleanOrg = organizationName?.trim()?.take(120)?.ifBlank { null }

            val docRef = db.collection(FirestoreCollections.BUYER_PROFILES).document(user.uid)
            if (existing == null) {
                val createPayload = mapOf<String, Any?>(
                    "userId" to user.uid,
                    "fullName" to cleanName,
                    "organizationName" to cleanOrg,
                    "buyerType" to buyerType.name,
                    "email" to email,
                    "phoneE164" to normalizedPhone,
                    "county" to cleanCounty,
                    "emailVerified" to user.isEmailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "fullName" to cleanName,
                    "buyerType" to buyerType.name,
                    "phoneE164" to normalizedPhone,
                    "county" to cleanCounty,
                    "emailVerified" to user.isEmailVerified,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanOrg != null) {
                    updatePayload["organizationName"] = cleanOrg
                } else {
                    updatePayload["organizationName"] = FieldValue.delete()
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existing == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewFarmerApplication(
        farmerUid: String,
        newStatus: FarmerApprovalStatus,
        rejectionReason: String?,
    ): Result<Unit> {
        val path = "${FirestoreCollections.FARMER_PROFILES}/$farmerUid"
        return try {
            val adminUid = requireUserId()
            require(farmerUid.isNotBlank()) { "Farmer ID is missing." }
            val cleanReason = rejectionReason?.trim()?.take(500)
            if (newStatus == FarmerApprovalStatus.REJECTED) {
                require(!cleanReason.isNullOrBlank() && cleanReason.length >= 3) {
                    "Please enter a clear reason before rejecting this application."
                }
            }
            val payload = mutableMapOf<String, Any?>(
                "verificationStatus" to newStatus.name,
                "rejectionReason" to if (newStatus == FarmerApprovalStatus.REJECTED) cleanReason else null,
                "reviewedByAdminUid" to adminUid,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection(FirestoreCollections.FARMER_PROFILES).document(farmerUid)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setBuyerPayAfterDelivery(
        buyerUid: String,
        allowed: Boolean,
    ): Result<Unit> {
        val path = "${FirestoreCollections.BUYER_PROFILES}/$buyerUid"
        return try {
            requireUserId()
            require(buyerUid.isNotBlank()) { "Buyer ID is missing." }
            db.collection(FirestoreCollections.BUYER_PROFILES).document(buyerUid)
                .update(
                    mapOf(
                        "allowPayAfterDelivery" to allowed,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBuyerCompanyBankDetails(
        bankName: String,
        accountName: String,
        accountNumber: String,
        branch: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "${FirestoreCollections.BUYER_PROFILES}/$uid"
        return try {
            val user = auth.currentUser ?: error("Please sign in first.")
            val cleanBank = bankName.trim().take(100)
            val cleanAcctName = accountName.trim().take(100)
            val cleanAcctNum = accountNumber.trim().take(60)
            val cleanBranch = branch.trim().take(80)
            require(cleanBank.length >= 2 && cleanAcctNum.length >= 4) {
                "Enter a valid bank name and account number."
            }
            db.collection(FirestoreCollections.BUYER_PROFILES).document(user.uid)
                .update(
                    mapOf(
                        "companyBankName" to cleanBank,
                        "companyBankAccountName" to cleanAcctName.ifBlank { user.displayName.orEmpty().ifBlank { "Company Account" } },
                        "companyBankAccountNumber" to cleanAcctNum,
                        "companyBankBranch" to cleanBranch.ifBlank { "Main Branch" },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
