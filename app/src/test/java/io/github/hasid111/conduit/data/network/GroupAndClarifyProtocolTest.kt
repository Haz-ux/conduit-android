package io.github.hasid111.conduit.data.network

import io.github.hasid111.conduit.data.repository.ConduitRepository
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupAndClarifyProtocolTest {

    @Test
    fun `detects group capabilities support accurately`() {
        val full = ConduitJson.decodeFromString<GroupsCapabilitiesDto>(
            """{"methods":["groups.list","groups.create","groups.state","groups.send","groups.log","groups.stop"]}"""
        )
        assertTrue(full.isSupported)

        val partial = ConduitJson.decodeFromString<GroupsCapabilitiesDto>(
            """{"methods":["groups.list","groups.state"]}"""
        )
        assertFalse(partial.isSupported)
    }

    @Test
    fun `parses multi-question classic clarify request with pre-locked answers`() {
        val params = ConduitJson.parseToJsonElement(
            """
            {
              "session_id": "s-99",
              "questions": [
                {"qid": "q1", "question": "Pick database", "choices": ["Postgres", "SQLite"], "multi_select": false},
                {"qid": "q2", "question": "Pick features", "choices": ["Auth", "Search", "Sync"], "multi_select": true}
              ],
              "answers": {
                "q1": "Postgres"
              }
            }
            """.trimIndent()
        ).jsonObject

        val questions = ConduitRepository.parseClassicClarifyQuestions(params)
        assertEquals(2, questions.size)
        assertEquals("q1", questions[0].qid)
        assertEquals("Postgres", questions[0].lockedAnswer)
        assertFalse(questions[0].multiSelect)

        assertEquals("q2", questions[1].qid)
        assertNull(questions[1].lockedAnswer)
        assertTrue(questions[1].multiSelect)
        assertEquals(listOf("Auth", "Search", "Sync"), questions[1].choices)
    }

    @Test
    fun `parses conduit_push waiting response with nested decision questions`() {
        val raw = """
            {
              "ok": true,
              "card_answers": true,
              "waiting": [
                {
                  "id": "w-1",
                  "kind": "question",
                  "session_ids": ["sess-1"],
                  "title": "Build plan",
                  "summary": "Choose target",
                  "decision": {
                    "kind": "clarify",
                    "request_id": "req-77",
                    "questions": [
                      {"qid": "0", "question": "Target SDK?", "choices": ["35", "36"], "multi_select": false}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = ConduitJson.decodeFromString<WaitingListResponse>(raw)
        assertTrue(parsed.ok)
        assertEquals(1, parsed.waiting.size)
        assertEquals("req-77", parsed.waiting[0].decision?.requestId)
        assertEquals("Target SDK?", parsed.waiting[0].decision?.questions?.firstOrNull()?.question)
    }
}
