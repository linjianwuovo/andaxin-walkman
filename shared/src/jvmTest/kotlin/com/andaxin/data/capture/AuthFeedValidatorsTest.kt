package com.andaxin.data.capture

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 短信登录两把尺子：手机号 11 位、1 开头、第二位 3-9、全数字；短信码 6 位数字。 */
class AuthFeedValidatorsTest {

    @Test
    fun phoneAcceptsRealShapes() {
        assertTrue(AuthFeed.isValidPhoneNumber("13812345678"))
        assertTrue(AuthFeed.isValidPhoneNumber("13012345678"))
        assertTrue(AuthFeed.isValidPhoneNumber("13912345678"))
        assertTrue(AuthFeed.isValidPhoneNumber("15812345678"))
    }

    @Test
    fun phoneRejectsWrongLengthAndPrefix() {
        assertFalse(AuthFeed.isValidPhoneNumber(""))
        assertFalse(AuthFeed.isValidPhoneNumber("1381234567"))
        assertFalse(AuthFeed.isValidPhoneNumber("138123456789"))
        assertFalse(AuthFeed.isValidPhoneNumber("23812345678"))
        assertFalse(AuthFeed.isValidPhoneNumber("12812345678"))
    }

    @Test
    fun phoneRejectsNonDigits() {
        assertFalse(AuthFeed.isValidPhoneNumber("1381234567a"))
        assertFalse(AuthFeed.isValidPhoneNumber("+8613812345678"))
        assertFalse(AuthFeed.isValidPhoneNumber("138 1234 567"))
    }

    @Test
    fun codeIsSixDigitsOnly() {
        assertTrue(AuthFeed.isValidVerificationCode("123456"))
        assertTrue(AuthFeed.isValidVerificationCode("000000"))
        assertFalse(AuthFeed.isValidVerificationCode("12345"))
        assertFalse(AuthFeed.isValidVerificationCode("1234567"))
        assertFalse(AuthFeed.isValidVerificationCode("12345a"))
        assertFalse(AuthFeed.isValidVerificationCode(""))
    }
}
