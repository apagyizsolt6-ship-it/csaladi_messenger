package hu.csalad.messenger.call

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ANSWER = Color(0xFF22A447)
private val HANG_UP = Color(0xFFE5342B)
private val KNOB = 72.dp

/** Bejövő hívás: jobbra húzva felveszi, balra húzva elutasítja. */
@Composable
fun SwipeAnswer(onAnswer: () -> Unit, onDecline: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SwipeTrack(
            start = 0.5f,
            track = Brush.horizontalGradient(
                listOf(HANG_UP.copy(alpha = 0.75f), Color(0x22FFFFFF), ANSWER.copy(alpha = 0.75f))
            ),
            icon = Icons.Filled.Call,
            knobColor = { position -> if (position < 0.35f) HANG_UP else ANSWER },
            leftText = "‹‹ Lerakás",
            rightText = "Felvétel ››",
            description = "Húzd jobbra a felvételhez, balra az elutasításhoz",
            onLeft = onDecline,
            onRight = onAnswer
        )
        Text(
            "Húzd oldalra",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}

/** Folyó hívás: jobbra húzva leteszi. */
@Composable
fun SwipeHangUp(onHangUp: () -> Unit) {
    SwipeTrack(
        start = 0f,
        track = Brush.horizontalGradient(listOf(Color(0x33FFFFFF), HANG_UP.copy(alpha = 0.75f))),
        icon = Icons.Filled.CallEnd,
        knobColor = { HANG_UP },
        leftText = "",
        rightText = "Húzd a letételhez ››",
        description = "Letétel",
        onLeft = null,
        onRight = onHangUp
    )
}

@Composable
private fun SwipeTrack(
    start: Float,
    track: Brush,
    icon: ImageVector,
    knobColor: (Float) -> Color,
    leftText: String,
    rightText: String,
    description: String,
    onLeft: (() -> Unit)?,
    onRight: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var position by remember { mutableFloatStateOf(start) }

    BoxWithConstraints(
        modifier = Modifier
            .padding(bottom = 4.dp)
            .fillMaxWidth()
            .height(KNOB + 12.dp)
            .background(track, CircleShape)
            .padding(6.dp)
            .semantics {
                contentDescription = description
                // Képernyőolvasóval húzás nélkül is elérhető
                customActions = listOfNotNull(
                    CustomAccessibilityAction(if (onLeft == null) "Letétel" else "Felvétel") {
                        onRight()
                        true
                    },
                    onLeft?.let { action ->
                        CustomAccessibilityAction("Elutasítás") {
                            action()
                            true
                        }
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val room = with(LocalDensity.current) { (maxWidth - KNOB).toPx() }
        Text(
            leftText,
            color = Color.White,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp)
        )
        Text(
            rightText,
            color = Color.White,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp)
        )
        Box(
            modifier = Modifier
                .offset { IntOffset((position * room).roundToInt(), 0) }
                .size(KNOB)
                .background(knobColor(position), CircleShape)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        if (room > 0) position = (position + delta / room).coerceIn(0f, 1f)
                    },
                    onDragStopped = {
                        // Csak a majdnem végigvitt húzás számít, a véletlen érintés nem
                        when {
                            position > 0.85f -> onRight()
                            position < 0.15f && onLeft != null -> onLeft()
                        }
                        scope.launch { animate(position, start) { value, _ -> position = value } }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}
