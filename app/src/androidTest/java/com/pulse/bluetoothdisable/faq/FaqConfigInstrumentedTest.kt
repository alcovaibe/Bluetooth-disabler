package com.pulse.bluetoothdisable.faq

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FaqConfigInstrumentedTest {
    private val config = """{"schemaVersion":1,"revision":2,"enabled":true,"questions":[
        {"id":"a","visible":true,"ru":{"question":"Вопрос","answer":"Ответ"},
         "en":{"question":"Question","answer":"Answer"}},
        {"id":"b","visible":false,"ru":{"question":"Скрытый","answer":"Ответ"},
         "en":{"question":"Hidden","answer":"Answer"}}]}"""

    @Test fun localizedVisibleEntriesOnly() {
        val ru = parseFaqConfig(JSONObject(config), "ru")!!
        assertEquals(1, ru.size)
        assertEquals("Вопрос", ru.single().question)
        assertEquals("a", ru.single().id)
        assertEquals("Answer", parseFaqConfig(JSONObject(config), "en")!!.single().answer)
    }

    @Test fun disabledReturnsNoQuestions() {
        assertNull(parseFaqConfig(JSONObject(config).put("enabled", false), "ru"))
    }

    @Test fun enabledEmptyListIsValid() {
        assertEquals(emptyList<Any>(), parseFaqConfig(JSONObject(config).put("questions", org.json.JSONArray()), "ru"))
    }

    @Test fun invalidFlagIsRejected() {
        assertTrue(runCatching { parseFaqConfig(JSONObject(config).put("enabled", "true"), "ru") }.isFailure)
    }

    @Test fun duplicateIdsAreRejected() {
        val json = JSONObject(config)
        val questions = json.getJSONArray("questions")
        questions.put(questions.getJSONObject(0))
        assertTrue(runCatching { parseFaqConfig(json, "ru") }.isFailure)
    }
}
