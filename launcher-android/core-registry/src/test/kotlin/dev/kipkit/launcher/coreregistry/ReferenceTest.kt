package dev.kipkit.launcher.coreregistry

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

private const val DEFAULT_REGISTRY = "https://default.example/"

class ReferenceTest {
    private fun parse(
        input: String,
        defaultRegistry: String? = null,
        developerMode: Boolean = false,
    ): RegistryResult<RegistryReference> = parseReference(input, defaultRegistry, developerMode)

    private fun failureCode(result: RegistryResult<RegistryReference>): RegistryErrorCode = (result as RegistryResult.Failure).code

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "https://apps.salex.dev/i/K7Q2XM|https://apps.salex.dev|K7Q2XM",
            "https://apps.salex.dev/i/K7Q2XM/|https://apps.salex.dev|K7Q2XM",
            "https://nas.my-tailnet.ts.net/kipkit/i/k7q-2xm|https://nas.my-tailnet.ts.net/kipkit|K7Q2XM",
            "kipkit://install?r=https%3A%2F%2Fapps.salex.dev&c=K7Q2XM|https://apps.salex.dev|K7Q2XM",
            "kipkit://install?r=https%3A%2F%2Fnas.tailnet.ts.net%2Fkipkit%2F&c=K7Q-2XM|https://nas.tailnet.ts.net/kipkit|K7Q2XM",
            "K7Q2XM@apps.salex.dev|https://apps.salex.dev|K7Q2XM",
            "K7Q-2XM@nas.tailnet.ts.net/kipkit|https://nas.tailnet.ts.net/kipkit|K7Q2XM",
            "k7q2xm@APPS.salex.dev|https://apps.salex.dev|K7Q2XM",
        ],
    )
    fun `resolves every accepted reference form`(
        input: String,
        base: String,
        code: String,
    ) {
        assertEquals(RegistryResult.Success(RegistryReference(base, code)), parse(input))
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "K7Q2XI|E_REF_INVALID",
            "K7Q2XU|E_REF_INVALID",
            "K7Q2X|E_REF_INVALID",
            "K7Q2XMM|E_REF_INVALID",
            "https://apps.salex.dev/K7Q2XM|E_REF_INVALID",
            "https://apps.salex.dev/i/|E_REF_INVALID",
            "https://user@apps.salex.dev/i/K7Q2XM|E_REF_INVALID",
            "kipkit://install?c=K7Q2XM|E_REF_INVALID",
            "kipkit://install?r=https%3A%2F%2Fapps.salex.dev|E_REF_INVALID",
            "kipkit://update?r=https%3A%2F%2Fapps.salex.dev&c=K7Q2XM|E_REF_INVALID",
            "K7Q2XM@|E_REF_INVALID",
            "K7Q2XM@user@apps.salex.dev|E_REF_INVALID",
            "K7Q2XM@apps.salex.dev/?x=1|E_REF_INVALID",
        ],
    )
    fun `rejects malformed references`(
        input: String,
        expected: RegistryErrorCode,
    ) {
        assertEquals(expected, failureCode(parse(input, DEFAULT_REGISTRY)))
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "http://apps.salex.dev/i/K7Q2XM",
            "http://127.0.0.1:8080/i/K7Q2XM",
            "kipkit://install?r=http%3A%2F%2Fapps.salex.dev&c=K7Q2XM",
        ],
    )
    fun `SEC-REG-01 rejects http registries outside developer mode`(input: String) {
        assertEquals(RegistryErrorCode.E_REGISTRY_INSECURE, failureCode(parse(input)))
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "http://localhost:8080/i/K7Q2XM",
            "http://192.168.1.20:8080/i/K7Q2XM",
            "http://apps.salex.dev/i/K7Q2XM",
        ],
    )
    fun `SEC-REG-01 rejects http registries other than 127_0_0_1 even in developer mode`(input: String) {
        assertEquals(RegistryErrorCode.E_REGISTRY_INSECURE, failureCode(parse(input, developerMode = true)))
    }

    @Test
    fun `SEC-REG-01 accepts http loopback registries in developer mode`() {
        val expected = RegistryResult.Success(RegistryReference("http://127.0.0.1:8080", "K7Q2XM"))

        assertEquals(expected, parse("http://127.0.0.1:8080/i/K7Q2XM", developerMode = true))
        assertEquals(expected, parse("kipkit://install?r=http%3A%2F%2F127.0.0.1%3A8080&c=K7Q2XM", developerMode = true))
    }

    @Test
    fun `SEC-REG-07 resolves a bare code only against the default registry`() {
        val expected = RegistryResult.Success(RegistryReference("https://default.example", "K7Q2XM"))

        assertEquals(expected, parse("k7q-2xm", DEFAULT_REGISTRY))
    }

    @Test
    fun `SEC-REG-07 rejects a bare code when there is no default registry`() {
        assertEquals(RegistryErrorCode.E_REF_INVALID, failureCode(parse("K7Q2XM")))
    }

    @Test
    fun `SEC-REG-07 does not let a bare code fall back to an insecure default registry`() {
        assertEquals(RegistryErrorCode.E_REGISTRY_INSECURE, failureCode(parse("K7Q2XM", "http://default.example")))
    }
}
