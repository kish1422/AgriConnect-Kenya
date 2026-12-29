package com.example.domain.model

import androidx.annotation.StringRes
import com.example.R

enum class UserRole {
    FARMER,
    BUYER,
    ADMIN,
}

enum class BuyerType {
    INDIVIDUAL,
    COMPANY,
    INSTITUTION,
    RESTAURANT,
    RETAILER,
    WHOLESALER,
    OTHER,
}

enum class FarmerVerificationStatus {
    PENDING_REVIEW,
    VERIFIED,
    NEEDS_INFO,
    SUSPENDED,
}

enum class SubmissionStatus {
    SUBMITTED,
    UNDER_REVIEW,
    ACCEPTED,
    REJECTED,
    PAID,
}

enum class OrderPaymentStatus {
    UNPAID,
    AWAITING_CONFIRMATION,
    CONFIRMED_BY_PROVIDER,
    CONFIRMED_BY_ADMIN,
}

enum class ProduceGrade(val label: String) {
    A("A"),
    B("B"),
    C("C"),
    STANDARD("Std"),
}

enum class ProduceCategory(@param:StringRes val labelResId: Int) {
    VEGETABLES(R.string.category_vegetables),
    FRUITS(R.string.category_fruits),
    CEREALS_AND_GRAINS(R.string.category_cereals_grains),
    TUBERS(R.string.category_tubers),
    POULTRY(R.string.category_poultry),
    DAIRY(R.string.category_dairy),
    LIVESTOCK(R.string.category_livestock),
    SEEDS_AND_SEEDLINGS(R.string.category_seeds_seedlings),
    INPUTS(R.string.category_inputs),
}
