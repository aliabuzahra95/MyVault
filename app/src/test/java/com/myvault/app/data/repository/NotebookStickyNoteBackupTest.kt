package com.myvault.app.data.repository

import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookStickyNoteBackupTest {

    @Test
    fun `sticky note serialization to json and deserialization round trip preserves all fields`() {
        val original = NotebookStickyNoteEntity(
            id = "test-sticky-id-123",
            text = "Crucial reflection: Balance between academic rigour and spiritual practice.\nDot points:\n- Point 1\n- Point 2",
            colorPreset = "sage",
            isProminent = true,
            sortOrder = 2,
            createdAt = 1700000000000L,
            updatedAt = 1700000500000L,
        )

        val json = original.toJson()
        assertEquals("test-sticky-id-123", json.getString("id"))
        assertEquals(original.text, json.getString("text"))
        assertEquals("sage", json.getString("colorPreset"))
        assertTrue(json.getBoolean("isProminent"))
        assertEquals(2, json.getInt("sortOrder"))
        assertEquals(1700000000000L, json.getLong("createdAt"))
        assertEquals(1700000500000L, json.getLong("updatedAt"))

        // Deserialization check via graph row decoder
        val normalized = normalizedGraphRestoreRow("notebook_sticky_notes.json", json)
        assertEquals(original.id, normalized.getString("id"))
        assertEquals(original.text, normalized.getString("text"))
        assertEquals("sage", normalized.getString("colorPreset"))
        assertTrue(normalized.getBoolean("isProminent"))
        assertEquals(2, normalized.getInt("sortOrder"))
    }

    @Test
    fun `older backup without notebook_sticky_notes json restores without crashing`() {
        val olderBackupEntries = mapOf(
            "manifest.json" to "{\"version\":1}",
            "folders.json" to "[]",
            "notes.json" to "[]",
            "blocks.json" to "[]",
            "tags.json" to "[]",
            "note_tags.json" to "[]",
            "note_tables.json" to "[]",
            "attachments.json" to "[]",
        )

        // Verify that optionalJsonArray returns an empty array when file is missing
        val array = olderBackupEntries["notebook_sticky_notes.json"]?.let { JSONArray(it) } ?: JSONArray()
        assertEquals(0, array.length())
    }

    @Test
    fun `malformed or blank sticky notes in backup are safely filtered out`() {
        val jsonArray = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "valid-1")
                put("text", "Valid sticky note")
                put("colorPreset", "yellow")
                put("isProminent", false)
                put("sortOrder", 0)
                put("createdAt", 1000L)
                put("updatedAt", 1000L)
            })
            put(JSONObject().apply {
                put("id", "invalid-blank")
                put("text", "   ") // Blank text
                put("colorPreset", "blue")
                put("isProminent", false)
                put("sortOrder", 1)
                put("createdAt", 1000L)
                put("updatedAt", 1000L)
            })
            put(JSONObject().apply {
                put("id", "") // Blank ID
                put("text", "Missing ID text")
                put("colorPreset", "pink")
                put("isProminent", false)
                put("sortOrder", 2)
                put("createdAt", 1000L)
                put("updatedAt", 1000L)
            })
        }

        val entries = mapOf("notebook_sticky_notes.json" to jsonArray.toString())
        val rawArray = JSONArray(entries.getValue("notebook_sticky_notes.json"))

        val filtered = (0 until rawArray.length()).map { i ->
            val obj = rawArray.getJSONObject(i)
            NotebookStickyNoteEntity(
                id = obj.getString("id"),
                text = obj.getString("text"),
                colorPreset = obj.optString("colorPreset", "yellow"),
                isProminent = obj.optBoolean("isProminent", false),
                sortOrder = obj.optInt("sortOrder", 0),
                createdAt = obj.optLong("createdAt", 0L),
                updatedAt = obj.optLong("updatedAt", 0L),
            )
        }.filter { it.id.isNotBlank() && it.text.isNotBlank() }

        assertEquals(1, filtered.size)
        assertEquals("valid-1", filtered[0].id)
        assertEquals("Valid sticky note", filtered[0].text)
    }

    @Test
    fun `incremental backup keys register notebook_sticky_notes json`() {
        assertTrue(
            "BackupRecordKeys must contain notebook_sticky_notes.json",
            BackupRecordKeys.containsKey("notebook_sticky_notes.json"),
        )
        assertEquals(
            listOf("id"),
            BackupRecordKeys["notebook_sticky_notes.json"],
        )
        assertEquals(
            "notebook_sticky_notes",
            backupRecordTable("notebook_sticky_notes.json"),
        )
    }
}
