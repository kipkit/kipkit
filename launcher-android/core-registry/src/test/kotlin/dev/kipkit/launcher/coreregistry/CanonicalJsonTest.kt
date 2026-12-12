package dev.kipkit.launcher.coreregistry

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class CanonicalJsonTest {
    private fun canonical(text: String): String = canonicalJson(Json.parseToJsonElement(text))

    @Test
    fun `sorts keys by UTF-16 code units and drops whitespace`() {
        assertEquals("""{"a":1,"b":[true,null,"x"],"é":2,"😀":3}""", canonical("""{ "😀": 3, "é": 2, "b": [ true, null, "x" ], "a": 1 }"""))
    }

    @Test
    fun `writes the same text for any key order and indentation`() {
        val pretty = "{\n  \"id\": \"a\",\n  \"author\": {\n    \"name\": \"n\",\n    \"url\": \"u\"\n  }\n}"
        val compact = """{"author":{"url":"u","name":"n"},"id":"a"}"""

        assertEquals(canonical(pretty), canonical(compact))
    }

    @Test
    fun `escapes only quotes, backslashes and control characters`() {
        assertEquals("\"a\\\"b\\\\c\\n\\u0001/é\"", canonical("\"a\\\"b\\\\c\\n\\u0001\\/\\u00e9\""))
    }

    @Test
    fun `writes integer-valued numbers without fraction or exponent`() {
        assertEquals("[1,100,0,-5]", canonical("[1.0, 1e2, -0, -5]"))
    }

    @Test
    fun `keeps array order and distinguishes values`() {
        assertNotEquals(canonical("[1,2]"), canonical("[2,1]"))
        assertNotEquals(canonical("""{"a":"1"}"""), canonical("""{"a":1}"""))
    }
}
