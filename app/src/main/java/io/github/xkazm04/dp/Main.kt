package io.github.xkazm04.dp

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Immersion
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.WorldScale
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import io.github.xkazm04.dp.ui.card.DecisionCard
import io.github.xkazm04.dp.ui.sheet.SiteSheet
import io.github.xkazm04.dp.ui.standup.Standup
import io.github.xkazm04.dp.ui.table.LightTable

/** Container ids. The sheet is the default container; the others open from it. */
const val TABLE_ID = "light_table"
const val CARD_ID = "decision_card"
const val STAGE_ID = "standup"

private val SHEET_W = 1280.dp
private val SHEET_H = 800.dp
private val TABLE_SIZE = 1000.dp
private val CARD_W = 560.dp
private val CARD_H = 680.dp

/**
 * Three Shared Space containers that stay open together, and one stage entered on purpose:
 * the site sheet (planar), the light table (volumetric), the decision card (planar) and the stand-up (Full Space).
 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme { SiteSheet(Modifier.windowConstraints(minWidth = SHEET_W, minHeight = SHEET_H)) }
        }

        WindowContainer(
            id = TABLE_ID,
            resizeType = ContainerResizeType.ContentSize,
            defaultSize = WindowContainerSize(width = TABLE_SIZE, height = TABLE_SIZE, depth = TABLE_SIZE),
            form = Form.Volumetric,
            worldScale = WorldScale.Fixed,
            enableMaterialBackground = false,
        ) {
            PicoTheme { LightTable(Modifier.windowConstraints(width = TABLE_SIZE, height = TABLE_SIZE, depth = TABLE_SIZE)) }
        }

        WindowContainer(
            id = CARD_ID,
            resizeType = ContainerResizeType.ContentSize,
            defaultSize = WindowContainerSize(width = CARD_W, height = CARD_H),
            form = Form.Planar,
        ) {
            PicoTheme { DecisionCard(Modifier.windowConstraints(width = CARD_W, height = CARD_H)) }
        }

        Stage(id = STAGE_ID, immersion = Immersion(default = 100, min = 0, max = 100)) {
            PicoTheme { Standup() }
        }
    }
