package org.gmautostop.hitchlogmp.console.ui.publicrace

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.flow.flowOf
import mui.material.Box
import mui.material.CircularProgress
import mui.material.Link
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.publicRaceStore
import org.gmautostop.hitchlogmp.console.publicrace.PublicRaceState
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.domain.logic.groupInfo
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpointsForLegend
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import react.FC
import react.Props
import react.useEffect
import web.cssom.AlignItems
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.JustifyContent
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.cssom.vh
import web.cssom.Padding
import web.cssom.Flex
import web.cssom.Gap
import web.cssom.Border
import web.cssom.GridTemplateColumns
import web.dom.document
import kotlin.time.Instant

external interface PublicRaceScreenProps : Props { var raceId: String }

/** Anonymous page backed only by the publicRaces/{raceId} snapshot document. */
val PublicRaceScreen = FC<PublicRaceScreenProps> { props ->
    val state = useFlow(props.raceId, PublicRaceState.Loading) { publicRaceStore().observe(props.raceId) }
    val desktop = useIsDesktop()
    val snapshot = (state as? PublicRaceState.Loaded)?.snapshot
    useEffect(snapshot?.race?.name) {
        document.title = snapshot?.race?.name?.takeIf { it.isNotBlank() } ?: Strings.publicPageTitle
    }

    when (state) {
        PublicRaceState.Loading -> Box {
            sx { minHeight = 100.vh; display = Display.flex; alignItems = AlignItems.center; justifyContent = JustifyContent.center }
            CircularProgress { ariaLabel = Strings.loading }
        }
        PublicRaceState.Missing -> PublicPageMessage { message = Strings.publicRaceNotFound }
        is PublicRaceState.Error -> PublicPageMessage { message = Strings.publicRaceLoadError }
        is PublicRaceState.Loaded -> PublicRaceContent { this.snapshot = snapshot!!; this.desktop = desktop }
    }
}

private val PublicPageMessage = FC<PublicPageMessageProps> { props ->
    Box {
        sx { minHeight = 100.vh; display = Display.flex; flexDirection = FlexDirection.column; backgroundColor = Color("#F8F9FF") }
        Box {
            sx { backgroundColor = Color("#1A3A8F"); color = Color("#fff"); padding = 16.px }
            Typography { sx { fontSize = 13.px; opacity = number(0.9) }; +Strings.publicBrand }
        }
        Box {
            sx { flex = number(1.0); display = Display.flex; alignItems = AlignItems.center; justifyContent = JustifyContent.center; padding = 24.px; textAlign = web.cssom.TextAlign.center }
            Typography { sx { fontSize = 20.px }; +props.message }
        }
    }
}

external interface PublicPageMessageProps : Props { var message: String }

private val PublicRaceContent = FC<PublicRaceContentProps> { props ->
    val s = props.snapshot
    val desktop = props.desktop
    val mapFile = s.race.legend.mapFile?.takeIf { it.isNotBlank() }
    val mapFileUrl = useFlow(mapFile, null as String?) {
        mapFile?.let { path -> publicRaceStore().observeMapFileUrl(path) } ?: flowOf(null)
    }
    val race = s.race
    val start = race.startAt
    val finish = race.controlEndsAt
    val timeZone = runCatching { TimeZone.of(race.timeZone) }.getOrElse { TimeZone.of("Europe/Moscow") }
    Box {
        sx { minHeight = 100.vh; backgroundColor = Color("#F8F9FF"); color = Color("rgba(0,0,0,.87)") }
        Box {
            sx { backgroundColor = Color("#1A3A8F"); color = Color("#fff"); padding = (if (desktop) "20px 24px 32px" else "16px").unsafeCast<Padding>() }
            Box { sx { maxWidth = 1080.px; marginLeft = "auto".unsafeCast<web.cssom.MarginLeft>(); marginRight = "auto".unsafeCast<web.cssom.MarginRight>() }; Typography { sx { fontSize = 14.px; opacity = number(0.9); marginBottom = 20.px }; +Strings.publicBrand } }
            Box {
                sx { maxWidth = 1080.px; marginLeft = "auto".unsafeCast<web.cssom.MarginLeft>(); marginRight = "auto".unsafeCast<web.cssom.MarginRight>(); display = Display.flex; alignItems = AlignItems.flexEnd; flexWrap = FlexWrap.wrap; gap = (if (desktop) "16px 32px" else "8px").unsafeCast<Gap>() }
                race.number?.let { Typography { sx { color = Color("#FFCC00"); fontSize = (if (desktop) 88 else 48).px; lineHeight = number(0.9); fontWeight = integer(700) }; +it.toString() } }
                Box {
                    sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 6.px; flex = "1 1 300px".unsafeCast<Flex>() }
                    Typography { sx { fontSize = (if (desktop) 32 else 22).px; fontWeight = integer(500); lineHeight = number(1.2) }; +"${Strings.publicRaceHeading} · ${kindLabel(race.kind)}" }
                    Typography { sx { fontSize = (if (desktop) 16 else 14).px; opacity = number(0.9) };
                        +listOfNotNull(dateRange(start, finish, timeZone), start?.let { "${Strings.publicStartPrefix} ${formatTime(it, timeZone)}" }, race.legend.startPlace.takeIf { it.isNotBlank() }, finishDescription(s).takeIf { it.isNotBlank() }).joinToString(" · ")
                    }
                }
            }
        }
        Box { sx { position = web.cssom.Position.sticky; top = 0.px; zIndex = integer(2); backgroundColor = Color("#fff"); borderBottom = "1px solid rgba(0,0,0,.12)".unsafeCast<Border>() }; Box {
            sx { maxWidth = 1080.px; marginLeft = "auto".unsafeCast<web.cssom.MarginLeft>(); marginRight = "auto".unsafeCast<web.cssom.MarginRight>(); display = Display.flex; overflowX = "auto".unsafeCast<web.cssom.Overflow>() }
            listOf(Strings.legendTitle to "#legend", Strings.publicParticipants to "#people", Strings.arbiters to "#arb").forEach { (label, href) ->
                Link { this.href = href; underline = "none".unsafeCast<mui.material.LinkUnderline>(); sx { minHeight = 48.px; padding = "12px 16px".unsafeCast<Padding>(); display = Display.flex; alignItems = AlignItems.center; color = Color("#1A3A8F"); fontSize = 14.px; fontWeight = integer(500); whiteSpace = web.cssom.WhiteSpace.nowrap }; +label }
            }
        } }
        Box { sx { maxWidth = 1080.px; marginLeft = "auto".unsafeCast<web.cssom.MarginLeft>(); marginRight = "auto".unsafeCast<web.cssom.MarginRight>(); padding = (if (desktop) "0 24px 64px" else "0 16px 40px").unsafeCast<Padding>() }
            Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 16.px; padding = (if (desktop) "40px 0 8px" else "28px 0 4px").unsafeCast<Padding>() }; Typography { sx { fontSize = (if (desktop) 20 else 22).px }; +Strings.legendTitle }; LegendCard { snapshot = s; this.desktop = desktop; this.mapFileUrl = mapFileUrl }
            }
            Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 16.px; padding = (if (desktop) "40px 0 8px" else "28px 0 4px").unsafeCast<Padding>() }; Typography { sx { fontSize = (if (desktop) 20 else 22).px }; +Strings.publicParticipants }; ParticipantsCard { snapshot = s; this.desktop = desktop }
            }
            Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 16.px; padding = (if (desktop) "40px 0 8px" else "28px 0 4px").unsafeCast<Padding>() }; Typography { sx { fontSize = (if (desktop) 20 else 22).px }; +Strings.arbiters }; ArbitersCard { snapshot = s; this.desktop = desktop }
            }
        }
    }
}

external interface PublicRaceContentProps : Props { var snapshot: PublicRaceSnapshot; var desktop: Boolean }

private val LegendCard = FC<LegendCardProps> { props ->
    val s = props.snapshot
    val desktop = props.desktop
    val legend = s.race.legend
    val zone = runCatching { TimeZone.of(s.race.timeZone) }.getOrElse { TimeZone.of("Europe/Moscow") }
    Paper { variant = PaperVariant.outlined; sx { overflow = web.cssom.Overflow.hidden; backgroundColor = Color("#fff") }
        if (s.race.startAt != null || legend.startPlace.isNotBlank()) LegendRow { label = Strings.legendStart; value = listOfNotNull(s.race.startAt?.let { "${formatTime(it, zone)}, ${formatDate(it, zone)}" }, legend.startPlace.takeIf { it.isNotBlank() }, legend.startType.lowercase().takeIf { it.isNotBlank() }).joinToString(" · "); muted = false; this.desktop = desktop }
        val checkpoints = sortCheckpointsForLegend(s.checkpoints.filter { it.code != "Ф" })
        if (checkpoints.isNotEmpty()) {
            if (desktop) LegendRow { label = Strings.legendCheckpoints; value = Strings.publicCheckpointGroupHint; muted = true; this.desktop = true }
            else Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px; padding = "12px 14px 4px".unsafeCast<Padding>() }; Typography { sx { fontSize = 12.px; fontWeight = integer(500); color = Color("rgba(0,0,0,.6)") }; +Strings.legendCheckpoints }; Typography { sx { fontSize = 13.px; color = Color("rgba(0,0,0,.6)") }; +Strings.publicCheckpointGroupHint } }
            var priorGroup: Int? = null
            var priorFloating: Boolean? = null
            checkpoints.forEach { cp ->
                val info = cp.groupInfo()
                if (priorGroup != info.group || priorFloating != info.isFloating) {
                    if (!info.isFloating) GroupCaption { text = (if (info.isOrdered) Strings.publicOrderedGroup else Strings.publicAnyOrderGroup).replace("%d", info.group.toString()) }
                    else GroupCaption { text = Strings.publicFloatingCheckpoints }
                    priorGroup = info.group; priorFloating = info.isFloating
                }
                    CheckpointRow { checkpoint = cp; this.desktop = desktop }
            }
        }
        s.checkpoints.firstOrNull { it.code == "Ф" }?.let { cp -> LegendRow { label = Strings.legendFinish; value = cp.description; muted = false; this.desktop = desktop } }
        if (legend.closures.isNotEmpty()) LegendRow { label = Strings.legendClosures; value = legend.closures.joinToString("\n") { "• $it" } + legend.closuresNote.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty(); muted = false; this.desktop = desktop }
        legend.restMinutes?.let { minutes -> LegendRow { label = Strings.legendRestValue; value = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}" + legend.restParts?.let { parts -> "/$parts" }.orEmpty(); muted = false; this.desktop = desktop } }
        legend.controlTimeMinutes?.let { minutes -> LegendRow { label = Strings.legendControlTimePair; value = if (minutes % 60 == 0) Strings.publicControlTimeHours.replace("%d", (minutes / 60).toString()) else "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"; muted = false; this.desktop = desktop } }
        legend.safetyDeadline?.let { instant -> LegendRow { label = Strings.legendSafetyValue; value = "${formatTime(instant, zone)} ${formatDate(instant, zone)}"; muted = false; this.desktop = desktop } }
        if (legend.mapFile != null || legend.mapUrl != null) Box { sx { padding = 14.px; backgroundColor = Color("#F8F9FF"); display = Display.flex; flexWrap = FlexWrap.wrap; alignItems = AlignItems.center; gap = 20.px }
            props.mapFileUrl?.let { url -> Link { href = url; +Strings.publicMapFile } }
            legend.mapUrl?.let { url -> Link { href = url; +Strings.publicMapLink } }
        }
    }
}

private val ParticipantsCard = FC<PublicRaceSnapshotProps> { props ->
    val participants = props.snapshot.participants
    Paper { variant = PaperVariant.outlined; sx { overflow = web.cssom.Overflow.hidden; backgroundColor = Color("#fff") }
        if (participants.isEmpty()) Box { sx { padding = "32px 24px".unsafeCast<Padding>(); textAlign = web.cssom.TextAlign.center; color = Color("rgba(0,0,0,.6)"); fontSize = 16.px }; +Strings.publicListNotPublished }
        else participants.forEachIndexed { i, participant ->
            Box { sx { display = Display.flex; alignItems = AlignItems.center; gap = 14.px; minHeight = 56.px; padding = (if (props.desktop) "10px 20px" else "8px 14px").unsafeCast<Padding>(); borderBottom = (if (i == participants.lastIndex) "none" else "1px solid #E4E5F0").unsafeCast<Border>(); fontSize = (if (props.desktop) 18 else 17).px }
                Typography { sx { minWidth = 48.px; color = Color("#1A3A8F"); fontWeight = integer(700) }; +"№${participant.raceNumber ?: "—"}" }
                Typography { sx { whiteSpace = web.cssom.WhiteSpace.preLine }; +(listOf(participant.leaderName) + participant.followerNames).filter { it.isNotBlank() }.joinToString("\n") }
            }
        }
    }
}

private val ArbitersCard = FC<PublicRaceSnapshotProps> { props ->
    Paper { variant = PaperVariant.outlined; sx { overflow = web.cssom.Overflow.hidden; backgroundColor = Color("#fff") }
        props.snapshot.race.arbiters.forEachIndexed { i, arbiter ->
            Box { sx { display = Display.grid; gridTemplateColumns = (if (props.desktop) "minmax(160px, 240px) minmax(0,1fr)" else "minmax(0,1fr)").unsafeCast<GridTemplateColumns>(); gap = if (props.desktop) 16.px else 2.px; padding = (if (props.desktop) "14px 20px" else "12px 14px").unsafeCast<Padding>(); borderBottom = (if (i == props.snapshot.race.arbiters.lastIndex) "none" else "1px solid #E4E5F0").unsafeCast<Border>(); fontSize = 15.px }
                Typography { sx { fontWeight = integer(500) }; +arbiter.name }
                arbiter.contact?.takeIf { it.isNotBlank() }?.let { contact ->
                    if (contact.startsWith("http://") || contact.startsWith("https://") || contact.startsWith("tel:") || contact.startsWith("mailto:")) Link { href = contact; +contact.removePrefix("https://").removePrefix("http://") } else Typography { sx { color = Color("rgba(0,0,0,.6)") }; +contact }
                }
            }
        }
    }
}

external interface PublicRaceSnapshotProps : Props { var snapshot: PublicRaceSnapshot; var desktop: Boolean }
external interface LegendCardProps : Props { var snapshot: PublicRaceSnapshot; var desktop: Boolean; var mapFileUrl: String? }

private val LegendRow = FC<LegendRowProps> { props ->
        Box { sx { display = Display.grid; gridTemplateColumns = (if (props.desktop) "120px minmax(0,1fr)" else "64px minmax(0,1fr)").unsafeCast<GridTemplateColumns>(); gap = if (props.desktop) 16.px else 12.px; padding = (if (props.desktop) "14px 20px" else "12px 14px").unsafeCast<Padding>(); borderBottom = "1px solid #E4E5F0".unsafeCast<Border>(); fontSize = (if (props.desktop) 15 else 14).px; lineHeight = number(1.45); whiteSpace = web.cssom.WhiteSpace.preLine }
        Typography { sx { fontSize = 13.px; fontWeight = integer(500); color = Color("rgba(0,0,0,.6)") }; +props.label }
        Typography { sx { color = if (props.muted) Color("rgba(0,0,0,.6)") else Color("rgba(0,0,0,.87)") }; +props.value }
    }
}
external interface LegendRowProps : Props { var label: String; var value: String; var muted: Boolean; var desktop: Boolean }

private val GroupCaption = FC<GroupCaptionProps> { props ->
    Box { sx { padding = "10px 20px".unsafeCast<Padding>(); backgroundColor = Color("#F8F9FF"); borderBottom = "1px solid #E4E5F0".unsafeCast<Border>(); fontSize = 12.px; fontWeight = integer(500); color = Color("rgba(0,0,0,.6)") }; +props.text }
}
external interface GroupCaptionProps : Props { var text: String }

private val CheckpointRow = FC<CheckpointProps> { props ->
    Box { sx { display = Display.flex; alignItems = AlignItems.flexStart; gap = if (props.desktop) 14.px else 12.px; padding = (if (props.desktop) "8px 20px 8px 156px" else "6px 14px 6px 90px").unsafeCast<Padding>(); fontSize = (if (props.desktop) 15 else 14).px; lineHeight = number(1.45) }
        Box { sx { display = Display.inlineFlex; alignItems = AlignItems.center; justifyContent = JustifyContent.center; minWidth = (if (props.desktop) 40 else 38).px; height = (if (props.desktop) 32 else 30).px; padding = "0 6px".unsafeCast<Padding>(); borderRadius = 4.px; backgroundColor = Color("#1A3A8F"); color = Color("#fff"); fontWeight = integer(700); fontSize = (if (props.desktop) 14 else 13).px; flexShrink = number(0.0) }; +props.checkpoint.code }
        Typography { +props.checkpoint.description }
    }
}
external interface CheckpointProps : Props { var checkpoint: Checkpoint; var desktop: Boolean }

private fun kindLabel(kind: RaceKind) = when (kind) { RaceKind.SOLO -> Strings.publicSoloKind; RaceKind.PAIR -> Strings.publicPairKind; RaceKind.TEAM -> Strings.publicTeamKind }
private fun finishDescription(snapshot: PublicRaceSnapshot) = snapshot.checkpoints.firstOrNull { it.code == "Ф" }?.description.orEmpty()
private fun formatTime(instant: Instant, zone: TimeZone): String { val dt = instant.toLocalDateTime(zone); return "${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}" }
private fun formatDate(instant: Instant, zone: TimeZone): String { val dt = instant.toLocalDateTime(zone); return "${dt.dayOfMonth.toString().padStart(2, '0')}.${dt.monthNumber.toString().padStart(2, '0')}.${dt.year}" }
private fun dateRange(start: Instant?, end: Instant?, zone: TimeZone): String {
    if (start == null) return end?.let { formatDate(it, zone) }.orEmpty()
    val a = start.toLocalDateTime(zone); val b = end?.toLocalDateTime(zone) ?: a
    val months = Strings.publicMonths.split(',')
    return when {
        a.year == b.year && a.monthNumber == b.monthNumber -> "${a.dayOfMonth}–${b.dayOfMonth} ${months[a.monthNumber - 1]} ${a.year}"
        a.year == b.year -> "${a.dayOfMonth} ${months[a.monthNumber - 1]} – ${b.dayOfMonth} ${months[b.monthNumber - 1]} ${a.year}"
        else -> "${a.dayOfMonth} ${months[a.monthNumber - 1]} ${a.year} – ${b.dayOfMonth} ${months[b.monthNumber - 1]} ${b.year}"
    }
}
