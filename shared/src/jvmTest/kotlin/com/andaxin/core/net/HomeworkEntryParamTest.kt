package com.andaxin.core.net

import kotlin.test.Test
import kotlin.test.assertEquals

class HomeworkEntryParamTest {
    @Test fun normalQueryTakesFirstDuplicate() {
        assertEquals("b", homeworkEntryParam("https://h/p?a=b&c=d&a=second", "a"))
    }
    @Test fun fragmentRouteQueryIsSupported() {
        assertEquals("v", homeworkEntryParam("https://h/p#/route?k=v", "k"))
        assertEquals("1", homeworkEntryParam("https://h/p#/route?k=v&x=1", "x"))
    }
    @Test fun hashQuestionQueryAndEncoding() {
        assertEquals("a b", homeworkEntryParam("https://h/p#?k=a+b", "k"))
        assertEquals("中文", homeworkEntryParam("https://h/p#/r?k=%E4%B8%AD%E6%96%87", "k"))
    }
    @Test fun ordinaryQueryPrecedesFragmentQuery() {
        assertEquals("first", homeworkEntryParam("https://h/p?k=first#/r?k=second", "k"))
    }
    @Test fun shapeKeepsHostPathFragmentAndOnlyKeys() {
        assertEquals("h/p?keys=jtzy#/r?keys=schoolId,cwId", homeworkEntryShape("https://h/p?jtzy=secret#/r?schoolId=x&cwId=y"))
    }
}