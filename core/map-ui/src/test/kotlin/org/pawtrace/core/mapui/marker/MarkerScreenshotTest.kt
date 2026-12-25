package org.pawtrace.core.mapui.marker

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.designsystem.component.PlaceIcons
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.mapui.content.markerStyle

/** The pictures of the map, without the map: MapLibre needs a real Android. */
class MarkerScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val coral = Color(0xFFE07A5F)
    private val navy = Color(0xFF3D5A80)
    private val states = Freshness.entries - Freshness.NO_DATA

    @Composable
    private fun Pictures(images: @Composable () -> List<MapImage>) {
        val paw = SubjectIcons.painter(SubjectIcons.PAW)
        val painter =
            MarkerPainter(
                LocalDensity.current,
                rememberTextMeasurer(),
                markerStyle(),
                listOfNotNull(paw).associateBy { SubjectIcons.PAW },
                PlaceIcons.all.associate { it.key to PlaceIcons.painter(it.key) },
            )
        FlowRow(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp)) {
            images().forEach { Image(painter.paint(it), contentDescription = it.id) }
        }
    }

    @Composable
    private fun subject(
        color: Color,
        iconKey: String,
        freshness: Freshness,
        isSelected: Boolean = false,
    ) = MapImage.OfSubject(PawTraceTheme.subjectColor(color), iconKey, "L", freshness, isSelected)

    @Test
    fun markers() =
        capture("markers") {
            Column {
                Pictures { states.map { subject(coral, SubjectIcons.INITIAL, it) } }
                Pictures { states.map { subject(navy, SubjectIcons.PAW, it) } }
                Pictures { states.map { subject(coral, SubjectIcons.INITIAL, it, isSelected = true) } }
                Pictures { states.map(MapImage::OfGroup) }
                Pictures { listOf(MapImage.OfUser(hasHeading = false), MapImage.OfUser(hasHeading = true)) }
            }
        }

    @Test
    fun places() =
        capture("places") {
            Pictures { PlaceIcons.all.map { MapImage.OfPlace(it.key) } + MapImage.OfPlace("newer") + MapImage.OfNode }
        }

    @Test
    fun names() =
        capture("names") {
            Pictures {
                listOf(
                    "Luna",
                    "Λούνα",
                    "لونا",
                    "ルナ 🐕",
                    "A name as long as a day in May",
                ).map(MapImage::OfName)
            }
        }
}
