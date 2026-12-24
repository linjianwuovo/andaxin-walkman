package com.andaxin.data.capture

import kotlin.test.Test
import kotlin.test.assertEquals

/** 辅导员电话来自 getSpecialService.do，不是 queryStudentStatus.do 的 lxfs。 */
class CounselorPhoneTest {
    @Test
    fun specialServiceUsesOfficialSixFieldsAndRawName() {
        assertEquals(
            listOf(
                "access_token" to "token-value",
                "_userCode" to "20260001",
                "userId" to "20260001",
                "_userType" to "1",
                "_userName" to "张三",
                "appId" to School.APP_ID,
            ),
            counselorSpecialServiceFields("token-value", "20260001", "张三"),
        )
    }

    @Test
    fun picksExactCounselorEntryInfoName() {
        val entries = listOf(
            "安全求助" to "保卫处 0551-1234567",
            "辅导员" to " 13800001111 ",
            "医护求助" to "校医院 0551-7654321",
        )
        assertEquals("13800001111", counselorPhoneFromSpecial(entries))
    }

    @Test
    fun picksHomepageContactCounselorLabel() {
        assertEquals("13800004444", counselorPhoneFromSpecial(listOf("联系辅导员" to "13800004444")))
    }

    @Test
    fun ignoresAssistantAndNonExactLabels() {
        val entries = listOf("辅导员助理" to "13800002222", "学生辅导员" to "13800003333")
        assertEquals("", counselorPhoneFromSpecial(entries))
    }

    @Test
    fun httpTargetIsNotAPhoneNumber() {
        assertEquals("", counselorPhoneFromSpecial(listOf("辅导员" to "https://example.edu/fdy")))
    }

    @Test
    fun missingOrBlankReturnsEmptySoUiHidesRow() {
        assertEquals("", counselorPhoneFromSpecial(emptyList()))
        assertEquals("", counselorPhoneFromSpecial(listOf("辅导员" to "   ")))
    }
}
