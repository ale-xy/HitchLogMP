package org.gmautostop.hitchlogmp.console.ui.chronicles

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.Chip
import mui.material.Size
import mui.material.Dialog
import mui.material.DialogActions
import mui.material.DialogContent
import mui.material.DialogTitle
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.TextField
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.chronicles.ChroniclePublicationStore
import org.gmautostop.hitchlogmp.console.chronicles.ChroniclePublicationUi
import org.gmautostop.hitchlogmp.console.chronicles.PublicationDialog
import org.gmautostop.hitchlogmp.console.chronicles.PublicationFailure
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.timeFormat
import react.FC
import react.Props
import react.ReactNode
import web.html.InputType
import web.cssom.AlignItems
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.Padding
import web.cssom.integer
import web.cssom.px
import kotlin.time.Instant

internal external interface ChroniclePublicationStatusProps : Props {
    var state: ChroniclePublicationUi
    var store: ChroniclePublicationStore
    var timeZone: String
    var desktop: Boolean
}

internal val ChroniclePublicationStatus = FC<ChroniclePublicationStatusProps> { props ->
    val data = props.state.publication
    val zone = runCatching { TimeZone.of(props.timeZone) }.getOrElse { TimeZone.of(RACE_TIME_ZONE) }
    if (data != null) Paper {
        variant = PaperVariant.outlined
        ariaLabel = Strings.publicationLabel
        sx {
            padding = (if (props.desktop) "16px 20px" else "10px 16px").unsafeCast<Padding>()
            display = Display.flex; alignItems = AlignItems.center; flexWrap = FlexWrap.wrap
            gap = if (props.desktop) 16.px else 8.px
            marginBottom = 12.px
            if (!props.desktop) {
                marginTop = (-16).px; marginLeft = (-16).px; marginRight = (-16).px
                borderRadius = 0.px; backgroundColor = Color("#fff")
            }
        }
        Typography { sx { fontWeight = integer(500); fontSize = (if (props.desktop) 16 else 14).px }; +Strings.publicationLabel }
        Typography { sx { fontSize = (if (props.desktop) 18 else 14).px }; +((data.publishedAt ?: data.scheduledAt)?.formatIn(zone) ?: Strings.noValue) }
        if (data.publishedAt != null || data.scheduledAt != null) Chip {
            size = Size.small
            label = ReactNode(if (data.publishedAt != null) Strings.published else Strings.scheduled)
            sx {
                backgroundColor = Color(if (data.publishedAt != null) "#D9E2FF" else "#E4E5F0")
                color = Color(if (data.publishedAt != null) "#001258" else "#44464F")
            }
        }
        if (data.publishedAt == null) Button {
            onClick = { props.store.openSchedule(props.timeZone) }
            +Strings.changeTime
        }
    } else if (props.state.failure == PublicationFailure.LOAD) {
        Alert { severity = "error".unsafeCast<mui.system.Union>(); +Strings.publicationLoadError }
    }
}

internal external interface PublicationDialogProps : Props {
    var state: ChroniclePublicationUi
    var store: ChroniclePublicationStore
    var desktop: Boolean
}

internal val ChroniclePublicationDialog = FC<PublicationDialogProps> { props ->
    val state = props.state
    val dialog = state.dialog
    Dialog {
        open = dialog != null
        maxWidth = "xs"
        fullWidth = true
        onClose = { _, _ -> props.store.close() }
        when (dialog) {
            is PublicationDialog.Schedule -> {
                val form = dialog.form
                DialogTitle { +Strings.publicationTimeTitle }
                DialogContent {
                    Typography { sx { marginBottom = 16.px }; +Strings.publicationTimeDescription }
                    Box {
                        sx {
                            display = Display.flex; gap = 16.px
                            flexDirection = if (props.desktop) FlexDirection.row else FlexDirection.column
                        }
                        TextField {
                            type = "date".unsafeCast<InputType>()
                            label = ReactNode(Strings.publicationDateField)
                            asDynamic().InputLabelProps = js("({ shrink: true })")
                            fullWidth = true; value = form.date; disabled = state.busy
                            onTextChange(props.store::changeDate)
                        }
                        TextField {
                            type = "time".unsafeCast<InputType>()
                            label = ReactNode(if (form.zone.id == RACE_TIME_ZONE) Strings.publicationMoscowTime
                                else Strings.publicationTimeInZone(form.zone.id))
                            asDynamic().InputLabelProps = js("({ shrink: true })")
                            fullWidth = true; value = form.time; disabled = state.busy
                            onTextChange(props.store::changeTime)
                        }
                    }
                    state.publication?.calculatedAt?.let { calculated ->
                        Typography {
                            sx { marginTop = 16.px; fontSize = 14.px }
                            +"${Strings.publicationCalculated}: ${calculated.formatIn(form.zone)} (${Strings.publicationFormula})."
                        }
                    }
                    state.failure?.let { PublicationError { failure = it } }
                }
            }
            is PublicationDialog.Republish -> {
                DialogTitle { +Strings.publicationRepublishTitle(dialog.raceNumber) }
                DialogContent {
                    Typography { +Strings.publicationRepublishDescription }
                    state.failure?.let { PublicationError { failure = it } }
                }
            }
            null -> Unit
        }
        if (dialog != null) DialogActions {
            Button { disabled = state.busy; onClick = { props.store.close() }; +Strings.cancel }
            Button {
                disabled = state.busy
                onClick = { props.store.submit() }
                +(if (dialog is PublicationDialog.Schedule) Strings.save else Strings.republish)
            }
        }
    }
}

private external interface PublicationErrorProps : Props { var failure: PublicationFailure }
private val PublicationError = FC<PublicationErrorProps> { props ->
    Alert {
        severity = "error".unsafeCast<mui.system.Union>()
        sx { marginTop = 12.px }
        +when (props.failure) {
            PublicationFailure.LOAD -> Strings.publicationLoadError
            PublicationFailure.INVALID_DATE -> Strings.publicationInvalidDate
            PublicationFailure.TOO_EARLY -> Strings.publicationTooEarly
            PublicationFailure.SAVE -> Strings.publicationSaveError
            PublicationFailure.REPUBLISH -> Strings.publicationRepublishError
        }
    }
}

private fun Instant.formatIn(zone: TimeZone): String =
    toLocalDateTime(zone).let { "${dateFormat.format(it.date)}, ${timeFormat.format(it.time)}" }
