package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MimeTypeTest {
    @Test
    fun `module scripts and wasm get the types browsers require`() {
        assertEquals("text/javascript", mimeTypeOf("app.mjs").type)
        assertEquals("application/wasm", mimeTypeOf("module.WASM").type)
        assertEquals("text/html", mimeTypeOf("index.html").type)
        assertEquals("utf-8", mimeTypeOf("index.html").charset)
    }

    @Test
    fun `binary files carry no charset and unknown types are opaque`() {
        assertNull(mimeTypeOf("logo.png").charset)
        assertEquals("application/octet-stream", mimeTypeOf("blob.xyz").type)
        assertEquals("application/octet-stream", mimeTypeOf("noextension").type)
    }
}
