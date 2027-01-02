package com.andaxin.data.capture

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoticeImageUrlsTest {
    @Test fun absoluteAndRelativeServerArraysAreShown() {
        assertEquals(
            listOf(
                "https://www.aiit.edu.cn/uploads/cover.jpg",
                "https://images.example.edu/body.png",
            ),
            noticeImageUrls(
                JSONArray()
                    .put("/uploads/cover.jpg")
                    .put("https://images.example.edu/body.png")
                    .put("/uploads/cover.jpg"),
                "",
            ),
        )
    }

    @Test fun encodedAndCommaSeparatedStringListsAreAccepted() {
        assertEquals(
            listOf("https://www.aiit.edu.cn/uploads/a.jpg", "https://www.aiit.edu.cn/uploads/b.jpg"),
            noticeImageUrls("[\"/uploads/a.jpg\",\"/uploads/b.jpg\"]", ""),
        )
        assertEquals(
            listOf("https://www.aiit.edu.cn/uploads/a.jpg", "https://www.aiit.edu.cn/uploads/b.jpg"),
            noticeImageUrls(" /uploads/a.jpg, /uploads/b.jpg ", ""),
        )
    }

    @Test fun htmlFallbackAcceptsQuotedUnquotedAndProtocolRelativeImgSources() {
        assertEquals(
            listOf(
                "https://www.aiit.edu.cn/uploads/one.jpg?x=1&y=2",
                "https://www.aiit.edu.cn/uploads/two.jpg",
                "https://cdn.example.edu/three.jpg",
            ),
            noticeImageUrls(
                null,
                """<IMG alt='a' SRC = '/uploads/one.jpg?x=1&amp;y=2'><img src=/uploads/two.jpg/><img src=//cdn.example.edu/three.jpg>""",
            ),
        )
    }

    @Test fun onlyHttpAndHttpsUrlsAreReturned() {
        assertEquals("https://www.aiit.edu.cn/uploads/photo.jpg", normalizeNoticeImageUrl("/uploads/photo.jpg"))
        assertNull(normalizeNoticeImageUrl("javascript:alert(1)"))
        assertNull(normalizeNoticeImageUrl("data:image/png;base64,abc"))
        assertEquals(emptyList<String>(), noticeImageUrls(null, "<img src='data:image/png;base64,abc'>"))
    }

    @Test fun coverUsesTheFirstUsableImageFieldAndFallsBackToTheListedUrl() {
        assertEquals(
            "https://www.aiit.edu.cn/uploads/cover.jpg",
            noticeCoverUrl(
                listOf("/uploads/cover.jpg", "/uploads/secondary.jpg", "/uploads/third.jpg"),
                JSONArray().put("/uploads/body.png"),
            ),
        )
        assertEquals(
            "https://www.aiit.edu.cn/uploads/secondary.jpg",
            noticeCoverUrl(
                listOf("", "/uploads/secondary.jpg", "/uploads/third.jpg"),
                JSONArray().put("/uploads/body.png"),
            ),
        )
        assertEquals(
            "https://www.aiit.edu.cn/uploads/third.jpg",
            noticeCoverUrl(
                listOf("javascript:ignored", "", "/uploads/third.jpg"),
                JSONArray().put("/uploads/body.png"),
            ),
        )
        assertEquals(
            "https://www.aiit.edu.cn/uploads/body.png",
            noticeCoverUrl(listOf("javascript:ignored", ""), JSONArray().put("/uploads/body.png")),
        )
        assertNull(
            noticeCoverUrl(listOf("javascript:ignored", ""), null),
        )
    }

    @Test fun jsonNullImageFieldsDoNotMaskAValidUrlListCover() {
        val item = JSONObject("""{"image1":null,"image2":"","image3":null,"urlList":["/uploads/real-cover.jpg"]}""")

        assertEquals(emptyList<String>(), noticeImageFields(item))
        assertEquals(
            "https://www.aiit.edu.cn/uploads/real-cover.jpg",
            noticeCoverUrl(noticeImageFields(item), item.opt("urlList")),
        )
    }

    @Test fun nullAndUndefinedStringsAreNotTreatedAsRelativeImagePaths() {
        assertNull(normalizeNoticeImageUrl("null"))
        assertNull(normalizeNoticeImageUrl("undefined"))
        assertEquals(
            listOf("https://www.aiit.edu.cn/uploads/valid.jpg"),
            noticeImageUrls("null, undefined, /uploads/valid.jpg", ""),
        )
    }

    @Test fun emptyJsonUrlListFallsBackToImagesEmbeddedInTheBody() {
        assertEquals(
            listOf("https://www.aiit.edu.cn/uploads/body-image.png"),
            noticeImageUrls("[]", "<p>正文<img src='/uploads/body-image.png'></p>"),
        )
    }

    @Test fun htmlImagesAreMergedWhenUrlListContainsOnlySomeBodyImages() {
        assertEquals(
            listOf(
                "https://www.aiit.edu.cn/uploads/listed.jpg",
                "https://www.aiit.edu.cn/uploads/embedded.jpg",
            ),
            noticeImageUrls(
                JSONArray().put("/uploads/listed.jpg"),
                "<p>正文<img src='/uploads/embedded.jpg'><img src='/uploads/listed.jpg'></p>",
            ),
        )
    }
}
