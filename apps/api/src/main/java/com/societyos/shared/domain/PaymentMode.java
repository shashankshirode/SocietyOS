package com.societyos.shared.domain;

/**
 * Supported payment channels for maintenance bills, facility bookings, and receipts.
 */
public enum PaymentMode {
    UPI,
    NEFT,
    IMPS,
    RTGS,
    CARD,
    CASH,
    CHEQUE,
    ONLINE,
    RAZORPAY,
    BANK_TRANSFER
}
