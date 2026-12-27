package app.strata.core.finance

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldenVectorsSmokeTest {
    @Test
    fun goldenScenariosFileIsReadableAndNonEmpty() {
        val candidates =
            listOf(
                File("../../../../packages/finance-core/test-vectors/golden-scenarios.json"),
                File("packages/finance-core/test-vectors/golden-scenarios.json")
            )
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("Expected golden-scenarios.json to exist", file != null)
        val root = Json.parseToJsonElement(file!!.readText()).jsonObject
        val hasContent =
            root.isNotEmpty() &&
                root.values.any { value ->
                    runCatching { value.jsonArray.isNotEmpty() }.getOrDefault(true)
                }
        assertTrue("Expected golden-scenarios.json to contain test vectors", hasContent)
    }
}
