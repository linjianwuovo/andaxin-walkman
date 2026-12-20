package com.andaxin.data.capture

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSecondClassEnvelopeTest {

    @Test fun successEnvelopePassesThrough() {
        val root = JSONObject("""{"flag":true,"msg":"查询成功","data":{"totalCredit":"0.05"}}""")
        assertSame(root, root.requireSuccessEnvelope())
        assertEquals("0.05", root.optJSONObject("data")?.optString("totalCredit"))
    }

    @Test fun falseFlagFailsWithServerMsg() {
        val e = assertThrows(IllegalStateException::class.java) {
            JSONObject("""{"flag":false,"msg":"非法访问"}""").requireSuccessEnvelope()
        }
        assertEquals("非法访问", e.message)
    }

    @Test fun falseFlagWithoutMsgFallsBack() {
        val e = assertThrows(IllegalStateException::class.java) {
            JSONObject("""{"flag":false}""").requireSuccessEnvelope()
        }
        assertTrue(e.message!!.contains("第二课堂没通过"))
    }

    @Test fun missingFlagFails() {
        val e = assertThrows(IllegalStateException::class.java) {
            JSONObject("""{"data":{}}""").requireSuccessEnvelope()
        }
        assertTrue(e.message!!.contains("不认识的信封"))
    }

    @Test fun nonBooleanFlagFails() {
        val e = assertThrows(IllegalStateException::class.java) {
            JSONObject("""{"flag":"true","data":{}}""").requireSuccessEnvelope()
        }
        assertTrue(e.message!!.contains("不认识的信封"))
    }

    @Test fun nullFlagFails() {
        val e = assertThrows(IllegalStateException::class.java) {
            JSONObject("""{"flag":null,"data":{}}""").requireSuccessEnvelope()
        }
        assertTrue(e.message!!.contains("不认识的信封"))
    }
}
