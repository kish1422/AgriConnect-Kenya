package com.example.data

/**
 * Canonical collection names matching /firestore.rules and /firebase-blueprint.json 1:1.
 * Security rules enforce these boundaries server-side, never by hiding screens alone.
 */
object FirestoreCollections {
    // Server-side-only admin registry (client writes unconditionally denied)
    const val ADMINS = "admins"

    // Minimal role assignment (FARMER or BUYER only on client create)
    const val USER_ACCOUNTS = "user_accounts"

    // Private farmer data (farmer owner + admin only; hidden from buyers)
    const val FARMER_PROFILES = "farmer_profiles"
    const val FARMER_SUBMISSIONS = "farmer_submissions"
    const val FARMER_PAYOUTS = "farmer_payouts"

    // Private buyer data (buyer owner + admin only; strictly hidden from farmers)
    const val BUYER_PROFILES = "buyer_profiles"
    const val BUYER_ORDERS = "buyer_orders"
    const val BUYER_NOTIFICATIONS = "buyer_notifications"
    const val BUYER_COMPLAINTS = "buyer_complaints"
    const val BUYER_FAVORITES = "buyer_favorites"

    // Payment ledger & immutable 7-year fiscal records (buyer owner + admin only; zero farmer access)
    const val PAYMENT_TRANSACTIONS = "payment_transactions"
    const val FISCAL_INVOICES = "fiscal_invoices"
    const val PAYMENT_RECEIPTS = "payment_receipts"
    const val CREDIT_NOTES = "credit_notes"
    const val ETIMS_LOGS = "etims_logs"

    // Public read-only catalog & non-secret company payment instructions (written ONLY by admin)
    const val PUBLIC_CATALOG = "public_catalog"
    const val PUBLIC_PAYMENT_CONFIG = "public_payment_config"

    // Strictly admin-only internal records
    const val ADMIN_BATCHES = "admin_batches"
    const val ADMIN_SETTINGS = "admin_settings"
    const val ADMIN_REPORT_SETTINGS = "admin_report_settings"
    const val ADMIN_AUDIT_LOGS = "admin_audit_logs"
    const val ADMIN_REPORTS = "admin_reports"
    const val ADMIN_EMAIL_QUEUE = "admin_email_queue"

    // Contact, Support & Extension Officer Escalations (owner + admin only)
    const val SUPPORT_TICKETS = "support_tickets"

    // Staff Duty Assignment & Duty-Locked Access (Super Admin/CEO manages; staff reads own doc)
    const val STAFF_MEMBERS = "staff_members"

    // Automated Bank Account Webhook / IPN Events (Server writes; Payments duty & Super Admin read/match)
    const val BANK_WEBHOOK_EVENTS = "bank_webhook_events"

    // Global LIVE vs DEMO mode switch (public read; Super Admin ONLY writes)
    const val PLATFORM_CONFIG = "platform_config"

    // Non-secret integration metadata & vault endpoint (Super Admin ONLY; zero plaintext secrets stored here!)
    const val INTEGRATION_CONFIGS = "integration_configs"

    // Per-farmer order allocations (5% commission, accept/refuse, settlement invoice)
    const val FARMER_ORDER_ALLOCATIONS = "farmer_order_allocations"

    // Forwarded M-Pesa confirmation messages & company cheque payment claims
    const val PAYMENT_CLAIMS = "payment_claims"

    // Email-first + toggleable SMS notification outbox
    const val NOTIFICATION_OUTBOX = "notification_outbox"

    // Admin-managed designated pickup outlets/shops
    const val PICKUP_OUTLETS = "pickup_outlets"

    // Public platform reviews & verified-buyer product ratings
    const val REVIEWS = "reviews"
}
