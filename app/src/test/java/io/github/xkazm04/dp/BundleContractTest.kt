package io.github.xkazm04.dp

import io.github.xkazm04.dp.data.KettleBundle
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled sample must read through the generated contract with no unknown key and no missing field. */
class BundleContractTest {
    private val strict = Json { ignoreUnknownKeys = false }

    @Test
    fun kettleReadsStrictly() {
        val b = loadKettle(strict)
        assertEquals(5, b.plan.wings.size)
        assertEquals(13, b.plan.rooms.size)
        assertEquals(29, b.plan.bays.size)
        assertEquals(133, b.plan.tiles.size)
        assertTrue("every tile reads every enabled lens", b.plan.tiles.all { it.health.keys == b.plan.lenses.toSet() })
        assertTrue("the morning deck holds decisions", b.morning.cards.any { it.decision != null })
    }

    @Test
    fun everyFileIsBundled() {
        KettleBundle.FILES.forEach { assertTrue("$it is missing", File(ASSETS, it).isFile) }
    }

    companion object {
        /** Gradle runs unit tests from the module directory. */
        val ASSETS = File("src/main/assets/${KettleBundle.DIR}")

        fun loadKettle(json: Json = KettleBundle.json): KettleBundle =
            KettleBundle.parse(File(ASSETS, "plan.json").readText(), File(ASSETS, "scan.json").readText(), File(ASSETS, "morning.json").readText(), json)
    }
}
