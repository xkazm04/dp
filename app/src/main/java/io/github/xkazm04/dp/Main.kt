package io.github.xkazm04.dp

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Immersion
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.PlacementContext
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

/** The SDK's name for the DefaultWindowContainer, which holds the sheet. Seen in the SDK's log, not documented. */
const val SHEET_ID = "Default"

private val SHEET_W = 1280.dp
private val SHEET_H = 800.dp
/** The table window: large enough that the glass rooms read from where the window opens, beside the sheet. */
private val TABLE_SIZE = 1500.dp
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
            placement = { besideSheet(this, Placement.Orientation.Right) },
        ) {
            PicoTheme { LightTable(Modifier.windowConstraints(width = TABLE_SIZE, height = TABLE_SIZE, depth = TABLE_SIZE), span = 1.35f) }
        }

        WindowContainer(
            id = CARD_ID,
            resizeType = ContainerResizeType.ContentSize,
            defaultSize = WindowContainerSize(width = CARD_W, height = CARD_H),
            form = Form.Planar,
            placement = { besideSheet(this, Placement.Orientation.Left) },
        ) {
            PicoTheme { DecisionCard(Modifier.windowConstraints(width = CARD_W, height = CARD_H)) }
        }

        Stage(id = STAGE_ID, immersion = Immersion(default = 100, min = 0, max = 100)) {
            PicoTheme { Standup() }
        }
    }

/**
 * Opens a window next to the site sheet instead of on top of it. The sheet is the open container that is neither the
 * table nor the card; with no sheet open, the system places the window.
 */
private fun besideSheet(ctx: PlacementContext, side: Placement.Orientation): Placement =
    ctx.containers.firstOrNull { it.id != TABLE_ID && it.id != CARD_ID }
        ?.let { Placement.placement(it, side) }
        ?: Placement.none()
