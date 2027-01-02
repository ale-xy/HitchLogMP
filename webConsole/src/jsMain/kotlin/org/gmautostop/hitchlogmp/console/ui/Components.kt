package org.gmautostop.hitchlogmp.console.ui

import mui.material.AppBar
import mui.material.AppBarPosition
import mui.material.Box
import mui.material.Button
import mui.material.ButtonColor
import mui.material.Chip
import mui.material.IconButton
import mui.material.IconButtonColor
import mui.material.StandardTextFieldProps
import mui.material.TextField
import mui.material.TextFieldProps
import mui.material.Toolbar
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import react.FC
import react.Props
import react.ReactNode
import react.dom.events.ChangeEvent
import react.useLayoutEffect
import react.useState
import web.cssom.Border
import web.cssom.Color
import web.cssom.LineStyle
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.html.HTMLInputElement

/**
 * `onChange` of an outlined TextField: the wrappers declare it on the variant props
 * ([StandardTextFieldProps] etc.), not on the common `TextFieldProps`.
 */
fun TextFieldProps.onTextChange(handler: (String) -> Unit) {
    unsafeCast<StandardTextFieldProps>().onChange = { event: ChangeEvent<*, *> ->
        handler(event.target.unsafeCast<HTMLInputElement>().value)
    }
}

// A combined StateFlow emits after React has finished the change event. Echo the
// edit synchronously so React never restores stale text and moves the caret.
internal fun useDraftText(value: String): Pair<String, (String) -> Unit> {
    val (text, setText) = useState(value)
    useLayoutEffect(value) { setText(value) }
    return text to { setText(it) }
}

internal val StoreTextField = FC<TextFieldProps> { props ->
    val (text, setText) = useDraftText(props.value as String)
    val notify = props.unsafeCast<StandardTextFieldProps>().onChange
    TextField {
        +props
        value = text
        unsafeCast<StandardTextFieldProps>().onChange = { event ->
            setText(event.target.unsafeCast<HTMLInputElement>().value)
            notify?.invoke(event)
        }
    }
}

/** `onBlur` of a TextField (same reason as [onTextChange]). */
fun TextFieldProps.onLeave(handler: () -> Unit) {
    unsafeCast<StandardTextFieldProps>().onBlur = { handler() }
}

external interface RaceStatusChipProps : Props {
    var phase: RacePhase
}

/** Status of a race (design: Main `.chip` — draft grey, judging yellow, closed outlined). */
val RaceStatusChip = FC<RaceStatusChipProps> { props ->
    Chip {
        label = ReactNode(Strings.phase(props.phase))
        size = mui.material.Size.small
        sx {
            fontSize = 13.px
            when (props.phase) {
                RacePhase.DRAFT -> {
                    backgroundColor = Color("#E4E5F0")
                    color = Color("#44464F")
                }
                RacePhase.JUDGING -> {
                    backgroundColor = Color("#FFF0A0")
                    color = Color("#1A1400")
                }
                RacePhase.CLOSED, RacePhase.CANCELLING, RacePhase.CANCELLED -> {
                    backgroundColor = Color("#fff")
                    color = Color("#44464F")
                    border = Border(1.px, LineStyle.solid, Color("#C4C5D0"))
                }
                // Not in the design's examples: the primary container colour of the same palette.
                RacePhase.PUBLISHED, RacePhase.RUNNING -> {
                    backgroundColor = Color("#D9E2FF")
                    color = Color("#001258")
                }
            }
        }
    }
}

external interface MobileDialogBarProps : Props {
    var title: String
    var actionLabel: String
    var actionEnabled: Boolean
    var onClose: () -> Unit
    var onAction: () -> Unit
}

/** Top bar of a full-screen phone dialog (design: m-NewRace, m-AddArbiter): ✕, title, action. */
val MobileDialogBar = FC<MobileDialogBarProps> { props ->
    AppBar {
        position = AppBarPosition.static
        Toolbar {
            sx { gap = 4.px; paddingLeft = 4.px; paddingRight = 4.px }
            IconButton {
                color = IconButtonColor.inherit
                ariaLabel = Strings.menuClose
                onClick = { props.onClose() }
                CloseIcon()
            }
            Typography {
                component = react.dom.html.ReactHTML.h2
                sx { flexGrow = number(1.0); fontSize = 18.px; fontWeight = integer(500) }
                +props.title
            }
            Button {
                color = ButtonColor.inherit
                disabled = !props.actionEnabled
                onClick = { props.onAction() }
                +props.actionLabel
            }
        }
    }
}

/** Caption above a control without a floating label (design: `.k`). */
external interface FieldCaptionProps : Props {
    var text: String
}

val FieldCaption = FC<FieldCaptionProps> { props ->
    Box {
        sx {
            fontSize = 12.px
            color = web.cssom.rgb(0, 0, 0, 0.6)
            marginBottom = 4.px
        }
        +props.text
    }
}
