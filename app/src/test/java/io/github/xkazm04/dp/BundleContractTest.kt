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
    fun bakeCoversThePlan() {
        val b = loadKettle(strict)
        assertEquals("General leads the lens bar", "general", b.baked.lenses.first().id)
        assertEquals("one manifest per plan lens", b.plan.lenses.toSet(), b.baked.lenses.drop(1).map { it.id }.toSet())
        assertEquals("every feature has a stage", b.plan.tiles.map { it.id }.toSet(), b.baked.features.keys)
        assertEquals("trouble for every lens", b.baked.lenses.map { it.id }.toSet(), b.baked.trouble.keys)
        b.baked.trouble.values.forEach { assertEquals("trouble for every room", b.plan.rooms.map { it.id }.toSet(), it.keys) }
        assertTrue("every deck decision has a clearance", b.morning.cards.mapNotNull { it.decision?.proposal }.all { it in b.baked.clears })
    }

    @Test
    fun bakeExplainsEveryTrouble() {
        val b = loadKettle(strict)
        b.baked.walk.forEach { (lens, ids) ->
            assertEquals("$lens walks exactly its trouble", b.baked.trouble[lens]!!.values.flatten().toSet(), ids.toSet())
            assertEquals("$lens replays exactly its trouble", ids.toSet(), b.baked.replay[lens]!!.toSet())
            ids.forEach { assertTrue("$it has no reading under $lens", b.baked.readings[it]?.get(lens)?.why?.isNotBlank() == true) }
        }
        assertTrue("Glim speaks after every verdict", b.morning.cards.mapNotNull { it.decision?.proposal }.all { it in b.baked.glim.decide })
        assertTrue("Glim speaks for every lens", b.baked.lenses.all { it.id in b.baked.glim.lens && it.id in b.baked.glim.scan })
        assertTrue("the tour has steps", b.baked.tour.isNotEmpty())
        b.baked.depends.forEach { (id, d) -> d.on.forEach { assertTrue("$it should list $id as needing it", id in b.baked.depends[it]!!.by) } }
    }

    @Test
    fun bakeKeepsThePastTheNightAndTheLedger() {
        val b = loadKettle(strict)
        val snaps = b.baked.history.snapshots
        assertTrue("there is a past", snaps.isNotEmpty())
        assertEquals("snapshots run newest first", snaps.map { it.date }.sortedDescending(), snaps.map { it.date })
        snaps.forEach { snap ->
            assertEquals("${snap.id} has trouble for every lens", b.baked.lenses.map { it.id }.toSet(), snap.trouble.keys)
            assertTrue("${snap.id} has a line for every lens", b.baked.lenses.all { it.id in snap.say })
        }
        assertEquals("the night runs in time order", b.baked.night.map { it.at }.sorted(), b.baked.night.map { it.at })
        assertEquals("the ledger holds every proposal", b.scan.proposals.map { it.id }.toSet(), b.baked.ledger.map { it.id }.toSet())
    }

    @Test
    fun everyFileIsBundled() {
        KettleBundle.FILES.forEach { assertTrue("$it is missing", File(ASSETS, it).isFile) }
    }

    companion object {
        /** Gradle runs unit tests from the module directory. */
        val ASSETS = File("src/main/assets/${KettleBundle.DIR}")

        fun loadKettle(json: Json = KettleBundle.json): KettleBundle =
            KettleBundle.parse(File(ASSETS, "plan.json").readText(), File(ASSETS, "scan.json").readText(), File(ASSETS, "morning.json").readText(), File(ASSETS, "baked.json").readText(), json)
    }
}
