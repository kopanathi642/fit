package com.kopanathi.fitx.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable fun H(
    text: String,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = Ink.Ice,
    modifier: Modifier = Modifier,
    align: TextAlign? = null
) = Text(text, modifier, color, style = style, textAlign = align)

@Composable fun P(
    text: String,
    color: Color = Ink.Fog,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    lines: Int = Int.MAX_VALUE
) = Text(text, modifier, color, style = style, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable fun Gap(d: Int) = Spacer(Modifier.size(d.dp))

/** A see-through panel. */
@Composable fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = Cut,
    color: Color = Ink.Glass,
    line: Color = Ink.Line,
    pad: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = Column(
    modifier.clip(
        shape
    ).background(
        color
    ).border(
        BorderStroke(1.dp, line),
        shape
    ).then(
        if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    ).padding(pad),
    content = content
)

@Composable fun Go(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Ink.Lime,
    enabled: Boolean = true,
    onClick: () -> Unit
) = Row(
    modifier.clip(
        CutButton
    ).background(
        if (enabled) color else Ink.Raise
    ).clickable(
        enabled = enabled,
        role = Role.Button,
        onClick = onClick
    ).defaultMinSize(minHeight = 54.dp).padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.Center,
    Alignment.CenterVertically
) {
    val c = if (enabled) Ink.Night else Ink.Dim
    if (icon != null) {
        Icon(icon, null, Modifier.size(20.dp), c)
        Gap(8)
    }
    Text(text, color = c, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

@Composable fun Quiet(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Ink.Ice,
    enabled: Boolean = true,
    onClick: () -> Unit
) = Row(
    modifier.clip(
        CutButton
    ).background(
        Ink.Glass
    ).border(
        1.dp,
        if (enabled) color.copy(alpha = .32f) else Ink.Line,
        CutButton
    ).clickable(
        enabled = enabled,
        role = Role.Button,
        onClick = onClick
    ).defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    Arrangement.Center,
    Alignment.CenterVertically
) {
    val c = if (enabled) color else Ink.Dim
    if (icon != null) {
        Icon(icon, null, Modifier.size(18.dp), c)
        Gap(8)
    }
    Text(text, color = c, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}

@Composable fun Tap(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = Ink.Ice,
    back: Color = Ink.Glass,
    onClick: () -> Unit
) = Box(
    modifier.size(
        48.dp
    ).clip(
        CutSmall
    ).background(back).border(1.dp, Ink.Line, CutSmall).clickable(role = Role.Button, onClick = onClick).semantics {
        contentDescription = label
    },
    Alignment.Center
) { Icon(icon, null, Modifier.size(22.dp), color) }

@Composable fun Pick(text: String, on: Boolean, modifier: Modifier = Modifier, color: Color = Ink.Lime, onClick: () -> Unit) = Box(
    modifier.clip(
        CutSmall
    ).background(
        if (on) color.copy(alpha = .18f) else Ink.Glass
    ).border(
        1.dp,
        if (on) color else Ink.Line,
        CutSmall
    ).clickable(role = Role.Checkbox, onClick = onClick).semantics {
        selected = on
        stateDescription = if (on) "Selected" else "Not selected"
    }.defaultMinSize(minHeight = 44.dp).padding(horizontal = 14.dp, vertical = 10.dp),
    Alignment.Center
) {
    Text(
        text,
        color = if (on) color else Ink.Ice,
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Flow(modifier: Modifier = Modifier, content: @Composable () -> Unit) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    content()
}

@Composable fun Top(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    end: @Composable RowScope.() -> Unit = {
    }
) = Row(
    modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    if (onBack != null) {
        Tap(Icons.Back, "Back", onClick = onBack)
        Gap(12)
    }
    H(title, modifier = Modifier.weight(1f))
    end()
}

@Composable fun Ring(
    part: Float,
    size: Dp,
    color: Color = Ink.Lime,
    width: Dp = 8.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {
    }
) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), tween(450), label = "ring")
    Box(modifier.size(size), Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = width.toPx()
            val o = Offset(s / 2, s / 2)
            val z = Size(this.size.width - s, this.size.height - s)
            drawArc(Color.White.copy(alpha = .10f), -90f, 360f, false, o, z, style = Stroke(s))
            if (p > 0) drawArc(color, -90f, 360f * p, false, o, z, style = Stroke(s, cap = StrokeCap.Butt))
        }
        content()
    }
}

@Composable fun Bar(part: Float, modifier: Modifier = Modifier, color: Color = Ink.Lime, height: Dp = 6.dp) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), tween(450), label = "bar")
    Canvas(modifier.fillMaxWidth().height(height)) {
        drawRoundRect(Color.White.copy(alpha = .10f), cornerRadius = CornerRadius(2f))
        if (p > 0) drawRoundRect(color, size = Size(size.width * p, size.height), cornerRadius = CornerRadius(2f))
    }
}

/** Moves only while the coach is really speaking. */
@Composable fun Wave(on: Boolean, modifier: Modifier = Modifier, color: Color = Ink.Cyan) {
    val t = rememberInfiniteTransition(label = "wave")
    val x by t.animateFloat(
        0f,
        6.2832f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "x"
    )
    val k by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "k")
    Canvas(
        modifier.width(44.dp).height(22.dp).semantics {
            contentDescription = if (on) "The coach is speaking" else "The coach is quiet"
        }
    ) {
        val n = 7
        val w = size.width / (n * 2 - 1)
        for (i in 0 until n) {
            val a = .14f + k * .80f * (
                .35f + .65f * (
                    .5f + .5f * sin(
                        x * (1 + i % 3) + i * 1.3f
                    )
                    )
                ) * (1f - .35f * kotlin.math.abs(i - 3) / 3f)
            val h = size.height * a
            drawRoundRect(
                color.copy(alpha = .45f + .55f * k),
                Offset(i * 2 * w, (size.height - h) / 2),
                Size(w, h),
                CornerRadius(w / 2)
            )
        }
    }
}

@Composable fun Field(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    keys: KeyboardOptions = KeyboardOptions.Default,
    secret: Boolean = false,
    error: String? = null,
    end: (@Composable () -> Unit)? = null,
    onChange: (String) -> Unit
) = Column(modifier) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = {
            Text(label)
        }, singleLine = true, isError = error != null, keyboardOptions = keys, visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None, trailingIcon = end, shape = Soft, textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Ink.Deep,
            unfocusedContainerColor = Ink.Deep,
            errorContainerColor = Ink.Deep,
            focusedBorderColor = Ink.Lime,
            unfocusedBorderColor = Ink.Line,
            focusedLabelColor = Ink.Lime,
            unfocusedLabelColor = Ink.Fog,
            cursorColor = Ink.Lime
        )
    )
    if (error != null) P(error, Ink.Rose, MaterialTheme.typography.bodySmall, Modifier.padding(top = 4.dp))
}

@Composable fun Dial(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    show: String,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onDone: () -> Unit = {
    },
    onChange: (Float) -> Unit
) = Column(modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        P(label, Ink.Fog)
        H(show, MaterialTheme.typography.titleLarge)
    }
    Slider(
        value,
        onChange,
        Modifier.fillMaxWidth().semantics {
            contentDescription = "$label, $show"
        },
        valueRange = range,
        steps = steps,
        onValueChangeFinished = onDone,
        colors = SliderDefaults.colors(
            thumbColor = Ink.Lime,
            activeTrackColor = Ink.Lime,
            inactiveTrackColor = Ink.Raise,
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent
        )
    )
}

@Composable fun Toggle(title: String, text: String?, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().clickable(
        remember {
            MutableInteractionSource()
        },
        null,
        role = Role.Switch
    ) {
        onChange(!on)
    }.padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        H(title, MaterialTheme.typography.titleMedium)
        if (text != null) P(text, style = MaterialTheme.typography.bodySmall)
    }
    Switch(
        on,
        onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Ink.Night,
            checkedTrackColor = Ink.Lime,
            uncheckedThumbColor = Ink.Fog,
            uncheckedTrackColor = Ink.Raise,
            uncheckedBorderColor = Ink.Line
        )
    )
}

@Composable fun Line(
    title: String,
    text: String? = null,
    icon: ImageVector? = null,
    color: Color = Ink.Ice,
    end: String? = null,
    onClick: () -> Unit
) = Row(
    Modifier.fillMaxWidth().clickable(
        role = Role.Button,
        onClick = onClick
    ).heightIn(min = 56.dp).padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(22.dp), if (color == Ink.Ice) Ink.Fog else color)
        Gap(14)
    }
    Column(Modifier.weight(1f)) {
        H(title, MaterialTheme.typography.titleMedium, color)
        if (text != null) P(text, style = MaterialTheme.typography.bodySmall)
    }
    if (end != null) P(end, Ink.Lime, MaterialTheme.typography.bodySmall)
    Icon(Icons.Right, null, Modifier.size(20.dp), Ink.Dim)
}

@Composable fun Rule(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(Ink.Line))

@Composable fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = Ink.Ice) = Column(
    modifier
) {
    H(value, MaterialTheme.typography.headlineLarge, color)
    P(label, style = MaterialTheme.typography.bodySmall)
}

val Page = PaddingValues(horizontal = 16.dp)
