package org.gmautostop.hitchlogmp.console.ui.publicrace

import kotlinx.coroutines.flow.map
import mui.material.Box
import mui.material.CircularProgress
import mui.material.Link
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.chronicles.formatChronicleTime
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.di.publicRaceStore
import org.gmautostop.hitchlogmp.console.publicrace.PublicChronicleRead
import org.gmautostop.hitchlogmp.console.publicrace.PublicChroniclesStore
import org.gmautostop.hitchlogmp.console.publicrace.PublicRaceState
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.ui.BackIcon
import org.gmautostop.hitchlogmp.console.ui.chronicles.toLabel
import org.gmautostop.hitchlogmp.console.ui.chronicles.toRussianLongDate
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.repository.PublishedChronicle
import react.FC
import react.Props
import react.useMemo
import react.dom.aria.AriaCurrent
import web.cssom.AlignItems
import web.cssom.Border
import web.cssom.Color
import web.cssom.Display
import web.cssom.Flex
import web.cssom.GridTemplateColumns
import web.cssom.JustifyContent
import web.cssom.MarginLeft
import web.cssom.MarginRight
import web.cssom.Padding
import web.cssom.WhiteSpace
import web.cssom.integer
import web.cssom.px
import web.cssom.vh

external interface PublicChronicleScreenProps : Props {
    var raceId: String
    var participantId: String
}

internal val PublicChronicleScreen = FC<PublicChronicleScreenProps> { props ->
    val raceState = useFlow(props.raceId, PublicRaceState.Loading) { publicRaceStore().observe(props.raceId) }
    val store = useMemo(props.raceId) { PublicChroniclesStore(inject()) }
    val route = ConsoleRoute.PublicChronicle(props.raceId, props.participantId)
    val selected = useChronicle(route, store)
    val desktop = useIsDesktop()
    val snapshot = (raceState as? PublicRaceState.Loaded)?.snapshot
    when {
        raceState == PublicRaceState.Loading || selected == PublicChronicleRead.Loading -> PublicChronicleLoader()
        snapshot == null -> PublicPageMessage { message = Strings.publicRaceNotFound }
        selected is PublicChronicleRead.Found -> Box {
            sx { minHeight = 100.vh; backgroundColor = Color("#F8F9FF") }
            Box {
                sx {
                    minHeight = 56.px; display = Display.flex; alignItems = AlignItems.center
                    gap = 8.px; padding = "0 8px".unsafeCast<Padding>()
                    backgroundColor = Color("#1A3A8F"); color = Color("#fff")
                }
                Link {
                    href = ConsoleRoute.toHash(ConsoleRoute.PublicRace(props.raceId, showChronicles = true))
                    ariaLabel = Strings.publicRaceBack
                    sx {
                        color = Color("#fff"); width = 48.px; height = 48.px
                        display = Display.flex; alignItems = AlignItems.center; justifyContent = JustifyContent.center
                    }
                    BackIcon { size = 22.0 }
                }
                Typography {
                    sx { fontWeight = integer(500); fontSize = 18.px }
                    +listOfNotNull(Strings.chronicleHeaderPrefix, snapshot.race.displayNumber?.toString()).joinToString(" · ")
                }
            }
            Box {
                sx {
                    maxWidth = 1080.px
                    marginLeft = "auto".unsafeCast<MarginLeft>(); marginRight = "auto".unsafeCast<MarginRight>()
                }
                PublicCrewHeading {
                    raceNumber = selected.chronicle.raceNumber; crewNames = selected.chronicle.crewNames
                    stacked = !desktop
                }
                PublicChronicleRecords {
                    chronicle = selected.chronicle; this.snapshot = snapshot; this.desktop = desktop; preview = false
                }
            }
        }
        else -> PublicPageMessage { message = Strings.noChronicleTitle }
    }
}

internal external interface PublicChroniclesSectionProps : Props {
    var snapshot: PublicRaceSnapshot
    var participants: List<PublicParticipant>
    var desktop: Boolean
}

internal val PublicChroniclesSection = FC<PublicChroniclesSectionProps> { props ->
    val raceId = props.snapshot.raceId
    val store = useMemo(raceId) { PublicChroniclesStore(inject()) }
    val explicit = useStateFlow(store.selectedId)
    val selectedId = props.participants.firstOrNull { it.id == explicit }?.id ?: props.participants.first().id
    val detailRoute = ConsoleRoute.PublicChronicle(raceId, selectedId)
    val selected = useChronicle(detailRoute, store)
    val desktop = props.desktop

    Typography { sx { fontSize = (if (desktop) 20 else 22).px; marginBottom = 16.px }; +Strings.chronicles }
    Box {
        sx {
            if (desktop) {
                display = Display.grid
                gridTemplateColumns = "minmax(180px, 1fr) minmax(0, 2fr)".unsafeCast<GridTemplateColumns>()
                gap = 20.px
            }
        }
        Paper {
            variant = PaperVariant.outlined
            sx {
                if (desktop) border = "none".unsafeCast<Border>()
                backgroundColor = Color(if (desktop) "transparent" else "#fff")
            }
            props.participants.forEach { crew ->
                val active = crew.id == selectedId
                Link {
                    href = "#chron"
                    onClick = { event -> event.preventDefault(); store.select(crew.id) }
                    underline = "none".unsafeCast<mui.material.LinkUnderline>()
                    if (active) ariaCurrent = AriaCurrent.page
                    sx {
                        display = Display.flex; alignItems = AlignItems.center; gap = 14.px; minHeight = 50.px
                        padding = (if (desktop) "10px 14px" else "8px 14px").unsafeCast<Padding>()
                        backgroundColor = Color(if (active) "#F0F3FF" else "#fff"); color = Color("#1A1B20")
                        borderBottom = "1px solid #C4C5D0".unsafeCast<Border>()
                        if (desktop) {
                            marginBottom = 8.px; border = "1px solid #C4C5D0".unsafeCast<Border>(); borderRadius = 4.px
                        }
                    }
                    CrewNumber { raceNumber = crew.raceNumber }
                    Typography {
                        sx { whiteSpace = WhiteSpace.preLine; fontSize = 16.px }
                        +(listOf(crew.leaderName) + crew.followerNames).filter(String::isNotBlank).joinToString("\n")
                    }
                }
                if (!desktop && active) PublicChroniclePreview {
                    this.selected = selected; snapshot = props.snapshot; this.desktop = false; route = detailRoute
                }
            }
        }
        if (desktop) Paper {
            variant = PaperVariant.outlined
            PublicChroniclePreview {
                this.selected = selected; snapshot = props.snapshot; this.desktop = true; route = detailRoute
            }
        }
    }
}

private external interface ChroniclePreviewProps : Props {
    var selected: PublicChronicleRead
    var snapshot: PublicRaceSnapshot
    var desktop: Boolean
    var route: ConsoleRoute.PublicChronicle
}

private val PublicChroniclePreview = FC<ChroniclePreviewProps> { props ->
    when (val selected = props.selected) {
        PublicChronicleRead.Loading -> PublicChronicleLoader()
        PublicChronicleRead.Missing -> Typography { sx { padding = 14.px }; +Strings.noChronicleTitle }
        is PublicChronicleRead.Found -> {
            if (props.desktop) PublicCrewHeading {
                raceNumber = selected.chronicle.raceNumber
                crewNames = selected.chronicle.crewNames
                stacked = false
            }
            PublicChronicleRecords {
                chronicle = selected.chronicle
                snapshot = props.snapshot
                desktop = props.desktop
                preview = true
            }
            Box {
                sx { padding = (if (props.desktop) "14px 20px" else "12px 14px").unsafeCast<Padding>() }
                Link {
                    href = ConsoleRoute.toHash(props.route)
                    sx { fontWeight = integer(500) }
                    +Strings.publicFullChronicle
                }
            }
        }
    }
}

private val PublicChronicleLoader = FC<Props> {
    Box {
        sx { padding = 16.px; display = Display.flex; justifyContent = JustifyContent.center }
        CircularProgress { ariaLabel = Strings.loading }
    }
}

private external interface CrewNumberProps : Props { var raceNumber: Int? }
private val CrewNumber = FC<CrewNumberProps> { props ->
    Typography { sx { minWidth = 34.px; color = Color("#1A3A8F"); fontWeight = integer(700) }; +("№" + (props.raceNumber ?: "—")) }
}

private external interface PublicCrewHeadingProps : CrewNumberProps {
    var crewNames: List<String>
    var stacked: Boolean
}

private val PublicCrewHeading = FC<PublicCrewHeadingProps> { props ->
    Box {
        sx {
            padding = (if (props.stacked) "20px 16px 16px" else "16px 20px").unsafeCast<Padding>()
            if (!props.stacked) { display = Display.flex; alignItems = AlignItems.center; gap = 12.px }
            borderBottom = "1px solid #C4C5D0".unsafeCast<Border>()
        }
        CrewNumber { raceNumber = props.raceNumber }
        Typography {
            sx { fontSize = (if (props.stacked) 20 else 17).px; fontWeight = integer(500); whiteSpace = WhiteSpace.preLine }
            +props.crewNames.joinToString("\n")
        }
    }
}

private external interface ChronicleRecordsProps : Props {
    var chronicle: PublishedChronicle
    var snapshot: PublicRaceSnapshot
    var desktop: Boolean
    var preview: Boolean
}

private val PublicChronicleRecords = FC<ChronicleRecordsProps> { props ->
    val records = if (props.preview) props.chronicle.records.take(if (props.desktop) 8 else 4) else props.chronicle.records
    val checkpointCodes = props.snapshot.checkpoints.associate { it.id to it.code }
    val participantNumbers = props.snapshot.participants.associate { it.id to it.raceNumber }
    records.groupBy { it.time.date }.forEach { (day, entries) ->
        Typography {
            sx {
                padding = (if (props.desktop) "8px 20px" else "8px 16px").unsafeCast<Padding>()
                backgroundColor = Color("#E9EDFA"); color = Color("#1A3A8F"); fontSize = 13.px; fontWeight = integer(500)
            }
            +day.toRussianLongDate()
        }
        entries.forEach { record ->
            val label = when (record.type) {
                HitchLogRecordType.CHECKPOINT -> listOfNotNull(record.type.toLabel(), checkpointCodes[record.checkpointId]).joinToString(" ")
                HitchLogRecordType.REST_ON, HitchLogRecordType.REST_OFF -> Strings.legendRestValue
                else -> record.type.toLabel()
            }
            val marks = record.marks.mapNotNull { mark ->
                val number = mark.participantId?.let(participantNumbers::get)?.toString() ?: mark.rawNumber
                val time = mark.time?.let { it.toString().take(5) }
                listOfNotNull(number?.let { "№$it" }, time).joinToString(" ").takeIf(String::isNotBlank)
            }
            val note = listOfNotNull(record.text.takeIf(String::isNotBlank),
                marks.takeIf(List<String>::isNotEmpty)?.let { "${Strings.publicMarks}: ${it.joinToString(", ")}" })
                .joinToString(" · ")
            Box {
                sx {
                    display = Display.grid
                    gridTemplateColumns = (if (props.desktop) "64px 106px minmax(0, 1fr)" else "48px minmax(0, 1fr)").unsafeCast<GridTemplateColumns>()
                    gap = 8.px; padding = (if (props.desktop) "10px 20px" else "10px 16px").unsafeCast<Padding>()
                    backgroundColor = Color("#fff"); borderBottom = "1px solid #E4E5F0".unsafeCast<Border>()
                }
                Typography { sx { fontWeight = integer(500); fontSize = 14.px }; +formatChronicleTime(record.time) }
                Box {
                    sx { display = Display.flex; gap = 6.px; alignItems = AlignItems.flexStart; flexWrap = web.cssom.FlexWrap.wrap }
                    val (background, color) = when (record.type) {
                        HitchLogRecordType.START, HitchLogRecordType.CHECKPOINT -> "#1A3A8F" to "#fff"
                        HitchLogRecordType.FINISH, HitchLogRecordType.LIFT -> "#FFCC00" to "#1A1400"
                        HitchLogRecordType.GET_OFF -> "#FFF0A0" to "#1A1400"
                        else -> "#E4E5F0" to "#44464F"
                    }
                    Typography {
                        sx {
                            padding = "3px 8px".unsafeCast<Padding>(); backgroundColor = Color(background); this.color = Color(color)
                            borderRadius = 4.px; fontSize = 12.px; fontWeight = integer(500); flex = "0 0 auto".unsafeCast<Flex>()
                        }
                        +label
                    }
                    if (!props.desktop && note.isNotBlank()) Typography { sx { fontSize = 14.px; whiteSpace = WhiteSpace.preLine }; +note }
                }
                if (props.desktop) Typography { sx { fontSize = 14.px; whiteSpace = WhiteSpace.preLine }; +note }
            }
        }
    }
}

private fun useChronicle(route: ConsoleRoute.PublicChronicle, store: PublicChroniclesStore): PublicChronicleRead {
    val loaded = useFlow(route, null as Pair<ConsoleRoute.PublicChronicle, PublicChronicleRead>?) {
        store.observeChronicle(route.raceId, route.participantId).map { route to it }
    }
    return loaded?.takeIf { it.first == route }?.second ?: PublicChronicleRead.Loading
}
