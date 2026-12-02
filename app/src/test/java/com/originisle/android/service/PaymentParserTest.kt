package com.originisle.android.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentParserTest {

    @Test
    fun incomingBankTransferPrioritizesSignedAmountOverBalance() {
        val info = NotificationCastListener.parsePaymentText(
            pkg = "com.VCB",
            title = "Vietcombank",
            text = "So du TK: 15,400,000 VND. Bien dong: +500,000 VND. ND: NGUYEN VAN A chuyen tien",
            big = "",
        )
        assertNotNull(info)
        assertEquals("+500,000 VND", info!!.amount)
        assertTrue(info.isIncoming)
    }

    @Test
    fun outgoingBankTransferDetectedAsOutgoing() {
        val info = NotificationCastListener.parsePaymentText(
            pkg = "vn.com.techcombank.bb.app",
            title = "Techcombank",
            text = "TK 1903xxx -150.000đ thanh toán Shopee",
            big = "",
        )
        assertNotNull(info)
        assertEquals("-150.000đ", info!!.amount)
        assertFalse(info.isIncoming)
    }

    @Test
    fun bankPromoNotificationRejected() {
        val info = NotificationCastListener.parsePaymentText(
            pkg = "com.mservice.momotransfer",
            title = "MoMo Ưu đãi",
            text = "Tặng ngay voucher giảm giá 50.000đ và gói vay tiêu dùng lãi suất 0%",
            big = "",
        )
        assertNull(info)
    }
}
