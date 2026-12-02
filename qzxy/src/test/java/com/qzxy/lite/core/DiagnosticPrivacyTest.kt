package com.qzxy.lite.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DiagnosticPrivacyTest {
    @Test fun arbitraryMessagesNeverRetainSyntheticSecrets() {
        val secrets = listOf("tok_SYNTHETIC_9", "user_98765", "account_87654", "project_76543", "13812345678")
        val payload = "token=" + secrets[0] + " userId=" + secrets[1] + " accountId=" + secrets[2] + " projectId=" + secrets[3] + " phone=" + secrets[4]
        for (prefix in listOf("", "bind ", "open FAILED ", "failed ")) {
            val result = DiagnosticPrivacy.event(payload, prefix + payload)
            secrets.forEach { assertFalse(result.contains(it)) }
            assertFalse(result.contains("token="))
        }
    }

    @Test fun hostileTagsAndMessagesUseOnlyFixedLabels() {
        assertEquals("tag=event event=recorded", DiagnosticPrivacy.event("AUTH tok_SECRET", "error=arbitrary server body"))
        assertEquals("tag=bath event=bind", DiagnosticPrivacy.event("bath", "bind label=tok_SECRET sn=12345"))
    }

    @Test fun encodedUrlsJsonNumericAndFormValuesAreSuppressed() {
        val inputs = listOf(
            "https://example.invalid/account/private?token=%74%6f%6b%5fSECRET#phone=13812345678",
            "{\"UsErId\":123456,\"ACCOUNTID\":876543,\"projectId\":987654,\"token\":\"tok_SECRET\"}",
            "phone=13812345678&userId=123456&unknownField=tok_SECRET",
            "AUTHORIZATION: Bearer tok_SECRET\nthrowable: server private response"
        )
        inputs.forEach {
            assertEquals("[content omitted]", DiagnosticPrivacy.redact(it))
            assertEquals("tag=event event=recorded", DiagnosticPrivacy.event(it, it))
        }
    }

    @Test fun httpAllowsOnlyBoundedTransportMetadata() {
        assertEquals("method=POST code=200 durationMs=15", DiagnosticPrivacy.http("post", 200, 15))
        assertEquals("method=OTHER code=0 durationMs=0", DiagnosticPrivacy.http("tok_SECRET?userId=123456", 999999, -1))
        assertEquals("method=GET code=0 durationMs=86400000", DiagnosticPrivacy.http("GET", null, Long.MAX_VALUE))
    }
}
