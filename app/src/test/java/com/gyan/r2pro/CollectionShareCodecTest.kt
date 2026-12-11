package com.gyan.r2pro

import com.gyan.r2pro.data.CollectionShareCodec
import com.gyan.r2pro.data.TitleCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class CollectionShareCodecTest {

    @Test
    fun roundTrip_preservesNameOwnerAndDistinctTitleIds() {
        val collection = TitleCollection(
            id = "col-1",
            name = "Weekend \"Anime\"\nPicks",
            titleIds = listOf("neon-ronin", "moonfall", "neon-ronin"),
            createdAt = 123L
        )

        val code = CollectionShareCodec.encode(collection, "gyan")
        val decoded = CollectionShareCodec.decode(code)

        assertTrue(code.startsWith("R2PRO-COLLECTION-v1:"))
        assertEquals(
            Triple("Weekend \"Anime\"\nPicks", "gyan", listOf("neon-ronin", "moonfall")),
            decoded
        )
    }

    @Test
    fun decode_extractsCodeFromSharedMessageText() {
        val code = CollectionShareCodec.encode(
            TitleCollection("col-2", "Shared", listOf("a", "b"), 1L),
            "friend"
        )

        val decoded = CollectionShareCodec.decode("Try this collection: $code")

        assertEquals(Triple("Shared", "friend", listOf("a", "b")), decoded)
    }

    @Test
    fun decode_rejectsMissingPrefixAndMalformedBase64() {
        assertNull(CollectionShareCodec.decode("not-a-collection-code"))
        assertNull(CollectionShareCodec.decode("R2PRO-COLLECTION-v1:%%%"))
        assertNull(CollectionShareCodec.decode(""))
    }

    @Test
    fun decode_rejectsWrongAppOrVersion() {
        assertNull(CollectionShareCodec.decode(codeFor(
            """{"app":"OTHER","v":1,"name":"X","owner":"o","titles":["a"]}"""
        )))
        assertNull(CollectionShareCodec.decode(codeFor(
            """{"app":"R2PRO","v":2,"name":"X","owner":"o","titles":["a"]}"""
        )))
    }

    @Test
    fun decode_rejectsBlankNameEmptyTitlesAndTrailingJson() {
        assertNull(CollectionShareCodec.decode(codeFor(
            """{"app":"R2PRO","v":1,"name":" ","owner":"o","titles":["a"]}"""
        )))
        assertNull(CollectionShareCodec.decode(codeFor(
            """{"app":"R2PRO","v":1,"name":"X","owner":"o","titles":[]}"""
        )))
        assertNull(CollectionShareCodec.decode(codeFor(
            """{"app":"R2PRO","v":1,"name":"X","owner":"o","titles":["a"]}junk"""
        )))
    }

    private fun codeFor(json: String): String =
        "R2PRO-COLLECTION-v1:" + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(json.toByteArray(Charsets.UTF_8))
}
