package io.github.xkazm04.dp.data

import android.content.res.AssetManager
import io.github.xkazm04.dp.contract.bake.Bake
import io.github.xkazm04.dp.contract.morning.MorningDeck
import io.github.xkazm04.dp.contract.plan.Plan
import io.github.xkazm04.dp.contract.scan.ScanSnapshot
import kotlinx.serialization.json.Json

/**
 * The Kettle sample as the app ships it, committed under assets/kettle: the plan, the scan snapshot and the morning
 * deck, plus what tools/bake.mjs worked out from them (trouble, clearances, stages, lenses). The app reads these and
 * never evaluates a health, layout or trouble rule itself.
 */
class KettleBundle(val plan: Plan, val scan: ScanSnapshot, val morning: MorningDeck, val baked: Bake) {
    companion object {
        const val DIR = "kettle"
        val FILES = listOf("plan.json", "scan.json", "morning.json", "baked.json")

        /** Lenient on unknown keys, so a newer bundle still opens; the unit test reads the same files strictly. */
        val json = Json { ignoreUnknownKeys = true }

        fun parse(plan: String, scan: String, morning: String, baked: String, json: Json = this.json) =
            KettleBundle(
                plan = json.decodeFromString(Plan.serializer(), plan),
                scan = json.decodeFromString(ScanSnapshot.serializer(), scan),
                morning = json.decodeFromString(MorningDeck.serializer(), morning),
                baked = json.decodeFromString(Bake.serializer(), baked),
            )

        fun load(assets: AssetManager): KettleBundle {
            val read = { name: String -> assets.open("$DIR/$name").bufferedReader().use { it.readText() } }
            return parse(read("plan.json"), read("scan.json"), read("morning.json"), read("baked.json"))
        }
    }
}
