package org.gmautostop.hitchlogmp.console.ui.participants

import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonColor
import mui.material.ButtonVariant
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Table
import mui.material.TableBody
import mui.material.TableCell
import mui.material.TableContainer
import mui.material.TableHead
import mui.material.TableRow
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.participantsStore
import org.gmautostop.hitchlogmp.console.participants.AccountStatus
import org.gmautostop.hitchlogmp.console.participants.ParticipantsContent
import org.gmautostop.hitchlogmp.console.participants.ParticipantsDialog
import org.gmautostop.hitchlogmp.console.participants.ParticipantsStore
import org.gmautostop.hitchlogmp.console.participants.ParticipantRow
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.PlusIcon
import org.gmautostop.hitchlogmp.console.ui.RaceNavigation
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.zone
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.console.races.formatDate
import react.FC
import react.Key
import react.Props
import react.create
import react.dom.svg.StrokeLinecap
import react.dom.svg.StrokeLinejoin
import react.useEffect
import react.useMemo
import react.dom.svg.ReactSVG.path
import react.dom.svg.ReactSVG.svg
import web.cssom.AlignItems
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.JustifyContent
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.cssom.TextAlign

external interface ParticipantsScreenProps : ConsoleScreenProps {
    var raceId: String
}

/** Participants screen (design: Participants; phone: m-Participants). */
val ParticipantsScreen = FC<ParticipantsScreenProps> { props ->
    val scope: CoroutineScope = useMemo(props.raceId, props.userId) { MainScope() }
    val store: ParticipantsStore = useMemo(scope) { participantsStore(props.raceId, props.userId, scope) }
    useEffect(scope) {
        try {
            awaitCancellation()
        } finally {
            scope.cancel()
        }
    }
    val state = useStateFlow(store.state)
    val desktop = useIsDesktop()
    val view = (state.content as? ParticipantsContent.Loaded)
    val race = useFlow(props.raceId, Response.Loading<Race>()) { store.raceFlow }

    ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = Strings.participants
        mobileSubtitle = view?.let { Strings.participantsSubtitle((race as? Response.Success)?.data?.name, it.rows.size) }
        navigationLabel = Strings.raceSectionsLabel
        mobileMenu = true
        navigation = (race as? Response.Success<Race>)?.data?.let { r ->
            RaceNavigation.create {
                raceId = r.id
                number = r.displayNumber
                showChronicles = r.isArbiter(props.userId)
                showPublicPage = r.publicPage
                name = r.name.trim()
                caption = listOfNotNull(r.startAt?.formatDate(r.zone()), Strings.phase(effectiveStatus(r, kotlin.time.Clock.System.now()))).joinToString(" · ")
                currentRoute = ConsoleRoute.Participants(r.id)
            }
        }
    if (state.dialog !is ParticipantsDialog.CrewNew && state.dialog !is ParticipantsDialog.CrewAccounts) state.error?.let { error ->
        Alert {
            severity = "error".unsafeCast<mui.system.Union>()
            onClose = { store.dismissError() }
            sx { position = web.cssom.Position.fixed; bottom = 24.px; zIndex = integer(1500) }
            +Strings.consoleError(error)
        }
    }

    Box {
        sx { display = Display.flex; alignItems = AlignItems.center; justifyContent = JustifyContent.spaceBetween; gap = 12.px; flexWrap = FlexWrap.wrap; if (desktop) marginBottom = 24.px }
        if (desktop) Typography { variant = TypographyVariant.h5; +Strings.participants }
        Box {
            sx { display = Display.flex; alignItems = AlignItems.center; gap = 8.px }
            if (view?.canPublish == true && view.participantsPublishedAt == null) {
                Button {
                    variant = ButtonVariant.outlined
                    disabled = state.busy
                    onClick = { store.openPublish() }
                    +Strings.publishList
                }
            }
            if (desktop) {
                Button {
                    variant = ButtonVariant.contained
                    disabled = state.busy
                    onClick = { store.openCrewNew() }
                    startIcon = PlusIcon.create()
                    +Strings.addCrew
                }
            }
        }
    }

    when (val content = state.content) {
        ParticipantsContent.Loading -> ContentLoader()
        is ParticipantsContent.Error -> Alert {
            severity = "error".unsafeCast<mui.system.Union>()
            onClose = { store.dismissError() }
            +Strings.consoleError(content.error)
        }
        is ParticipantsContent.Empty -> EmptyState { this.canPublish = content.canPublish }
        is ParticipantsContent.Loaded -> if (desktop) {
            ParticipantsTable {
                this.rows = content.rows
                this.store = store
                this.desktop = true
                this.canPublish = content.canPublish
                this.publishedAt = content.participantsPublishedAt
            }
        } else {
            ParticipantsCards {
                this.rows = content.rows
                this.store = store
                this.canPublish = content.canPublish
                this.publishedAt = content.participantsPublishedAt
            }
        }
    }

    if (!desktop) {
        Button {
            variant = ButtonVariant.contained
            disabled = state.busy
            startIcon = PlusIcon.create()
            onClick = { store.openCrewNew() }
            sx {
                position = "fixed".unsafeCast<web.cssom.Position>()
                right = 16.px
                bottom = 16.px
                borderRadius = 24.px
                zIndex = 10.unsafeCast<web.cssom.ZIndex>()
            }
            +Strings.crewFabLabel
        }
    }
    }

    ParticipantsDialogs {
        this.store = store
        this.state = state
        this.desktop = desktop
    }
}

private external interface ParticipantsCardsProps : Props {
    var rows: List<ParticipantRow>
    var store: ParticipantsStore
    var canPublish: Boolean
    var publishedAt: String?
}

/** Phone card layout (design: m-Participants). */
private val ParticipantsCards = FC<ParticipantsCardsProps> { props ->
    val busy = props.store.isBusy
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            width = "100vw".unsafeCast<web.cssom.Width>()
            maxWidth = "100vw".unsafeCast<web.cssom.MaxWidth>()
            minWidth = 0.px
            margin = "-16px".unsafeCast<web.cssom.Margin>()
        }
        props.publishedAt?.let { publishedAt ->
            if (props.canPublish) {
                Box {
                    sx {
                        display = Display.flex
                        alignItems = AlignItems.center
                        gap = 8.px
                        padding = "4px 4px 4px 16px".unsafeCast<web.cssom.Padding>()
                        backgroundColor = Color("#FFF0A0")
                        color = Color("#1A1400")
                        fontSize = 14.px
                    }
                    svgWarning()
                    Typography { sx { flexGrow = number(1.0); fontSize = 14.px }; +Strings.listChangedAt(publishedAt) }
                    Button {
                        variant = ButtonVariant.text
                        color = ButtonColor.inherit
                        disabled = busy
                        onClick = { props.store.openPublish() }
                        +Strings.publishAgain
                    }
                }
            } else {
                Box {
                    sx {
                        display = Display.flex
                        alignItems = AlignItems.center
                        gap = 8.px
                        padding = "10px 16px".unsafeCast<web.cssom.Padding>()
                        backgroundColor = Color("#D9E2FF")
                        color = Color("#001258")
                        fontSize = 14.px
                    }
                    svgCheck()
                    Typography { +Strings.listPublishedAt(publishedAt) }
                }
            }
        }
        Box {
            sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px; padding = "12px 12px 88px".unsafeCast<web.cssom.Padding>(); width = "100%".unsafeCast<web.cssom.Width>(); minWidth = 0.px }
            props.rows.forEach { row ->
                Paper {
                key = Key(row.id)
                variant = PaperVariant.outlined
                onClick = { props.store.openCrewAccounts(row) }
                sx {
                        width = "calc(100vw - 24px)".unsafeCast<web.cssom.Width>()
                        maxWidth = "calc(100vw - 24px)".unsafeCast<web.cssom.MaxWidth>()
                    minWidth = 0.px
                    padding = "12px 16px".unsafeCast<web.cssom.Padding>()
                    borderRadius = 4.px
                    backgroundColor = Color("#FFFFFF")
                    cursor = "pointer".unsafeCast<web.cssom.Cursor>()
                }
                Box {
                    sx { display = Display.flex; alignItems = AlignItems.center; gap = 8.px; marginBottom = 6.px; minWidth = 0.px }
                    Typography {
                        sx { fontSize = 18.px; fontWeight = integer(700); color = Color("#1A3A8F") }
                        +"${Strings.columnNumber}${row.number ?: "—"}"
                    }
                    Box { sx { flexGrow = number(1.0) } }
                    Typography {
                        sx { fontSize = 13.px; color = Color("rgba(0,0,0,0.6)"); textAlign = TextAlign.right }
                        +"${categoryLabel(row.category)} · ${if (row.chronicleMode == ChronicleMode.PAPER) Strings.chroniclePaper else Strings.chronicleHitchLog}"
                    }
                }
                CrewCardMember { role = Strings.leader; member = row.leader }
                row.follower?.let { member -> CrewCardMember { role = Strings.follower; this.member = member } }
                row.additionalFollowers.forEach { member -> CrewCardMember { role = Strings.follower; this.member = member } }
                }
            }
        }
    }
}

private external interface CrewCardMemberProps : Props {
    var role: String
    var member: org.gmautostop.hitchlogmp.console.participants.MemberView
}

private val CrewCardMember = FC<CrewCardMemberProps> { props ->
    val (status, statusColor) = accountStatusColors(props.member.accountStatus)
    Box {
        sx {
            display = Display.grid
            gridTemplateColumns = "72px minmax(0, 1fr)".unsafeCast<web.cssom.GridTemplateColumns>()
            gap = 8.px
            padding = "5px 0".unsafeCast<web.cssom.Padding>()
            alignItems = AlignItems.baseline
        }
        Typography {
            sx { fontSize = 11.px; fontWeight = integer(500); letterSpacing = "0.08em".unsafeCast<web.cssom.LetterSpacing>(); textTransform = "uppercase".unsafeCast<web.cssom.TextTransform>(); color = Color("rgba(0,0,0,0.6)") }
            +props.role
        }
        Box {
            Typography { sx { fontSize = 16.px }; +props.member.name.ifBlank { Strings.noValue } }
            Typography { sx { display = Display.block; marginTop = 1.px; fontSize = 12.px; color = Color(statusColor) }; +status }
        }
    }
}

// =========== Empty State ===========

private external interface EmptyStateProps : Props {
    var canPublish: Boolean
}

private val EmptyState = FC<EmptyStateProps> { props ->
    Box {
        sx {
            padding = "48px 24px".unsafeCast<web.cssom.Padding>()
            textAlign = TextAlign.center
            fontSize = 18.px
            fontWeight = integer(500)
        }
        +Strings.participantsEmpty
    }
}

// =========== Participants Table ===========

external interface ParticipantsTableProps : Props {
    var rows: List<ParticipantRow>
    var store: ParticipantsStore
    var desktop: Boolean
    var canPublish: Boolean
    var publishedAt: String?
}

private val ParticipantsTable = FC<ParticipantsTableProps> { props ->
    val rows = props.rows
    val store = props.store
    val busy = store.isBusy

    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = if (props.desktop) 24.px else 12.px
        }

        // Status banner
        val publishedAt = props.publishedAt
        val canPublish = props.canPublish
        if (publishedAt != null) {
            if (canPublish) {
                // Changed after publish
                Box {
                    sx {
                        display = Display.flex
                        flexWrap = FlexWrap.wrap
                        alignItems = AlignItems.center
                        gap = 12.px
                        padding = "6px 8px 6px 16px".unsafeCast<web.cssom.Padding>()
                        borderRadius = 4.px
                        backgroundColor = Color("#FFF0A0")
                        color = Color("#1A1400")
                        fontSize = 14.px
                    }
                    svgWarning()
                    Typography { sx { flexGrow = number(1.0); fontSize = 14.px }; +Strings.listChangedAt(publishedAt) }
                    Button {
                        variant = ButtonVariant.text
                        color = ButtonColor.inherit
                        disabled = busy
                        onClick = { store.openPublish() }
                        +Strings.publishAgain
                    }
                }
            } else {
                // Published
                Box {
                    sx {
                        display = Display.flex
                        flexWrap = FlexWrap.wrap
                        alignItems = AlignItems.center
                        gap = 12.px
                        padding = "12px 16px".unsafeCast<web.cssom.Padding>()
                        borderRadius = 4.px
                        backgroundColor = Color("#D9E2FF")
                        color = Color("#001258")
                        fontSize = 14.px
                    }
                    svgCheck()
                    Typography { sx { flexGrow = number(1.0); fontSize = 14.px }; +Strings.listPublishedAt(publishedAt) }
                }
            }
        }

        // Table
        Paper {
            variant = PaperVariant.outlined
            sx {
                width = "100%".unsafeCast<web.cssom.Width>()
                backgroundColor = Color("#FFFFFF")
                borderRadius = 4.px
                overflow = "hidden".unsafeCast<web.cssom.Overflow>()
            }
            TableContainer {
                Table {
                TableHead {
                    TableRow {
                        TableCell { sx { width = "8%".unsafeCast<web.cssom.Width>(); fontSize = 14.px; fontWeight = integer(500) }; +Strings.columnNumber }
                        TableCell { sx { width = "29%".unsafeCast<web.cssom.Width>(); fontSize = 14.px; fontWeight = integer(500) }; +Strings.leader }
                        TableCell { sx { width = "26%".unsafeCast<web.cssom.Width>(); fontSize = 14.px; fontWeight = integer(500) }; +Strings.follower }
                        TableCell { sx { fontSize = 14.px; fontWeight = integer(500) }; +Strings.category }
                        TableCell { sx { fontSize = 14.px; fontWeight = integer(500); textAlign = "right".unsafeCast<web.cssom.TextAlign>(); width = 120.px }; +"" }
                    }
                }
                TableBody {
                    rows.forEach { row ->
                        ParticipantRowItem {
                            key = Key(row.id)
                            this.row = row
                            this.store = store
                            this.desktop = props.desktop
                        }
                    }
                }
            }
            }
        }
    }
}

external interface ParticipantRowItemProps : Props {
    var row: ParticipantRow
    var store: ParticipantsStore
    var desktop: Boolean
}

private val ParticipantRowItem = FC<ParticipantRowItemProps> { props ->
    val row = props.row
    TableRow {
        TableCell {
            Typography {
                sx { fontSize = 22.px; fontWeight = integer(600); color = Color("#1A3A8F"); fontVariantNumeric = "tabular-nums".unsafeCast<web.cssom.FontVariantNumeric>() }
                +(row.number?.toString() ?: "—")
            }
        }
        MemberCell { member = row.leader }
        if (row.follower != null) {
            TableCell {
                Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px }
                    MemberSummary { member = row.follower!! }
                    row.additionalFollowers.forEach { member -> MemberSummary { this.member = member } }
                }
            }
        } else {
            TableCell { sx { color = Color("rgba(0,0,0,0.38)") }; +"—" }
        }
        TableCell {
            sx { verticalAlign = web.cssom.VerticalAlign.top }
            +categoryLabel(row.category)
        }
        TableCell {
            sx { textAlign = TextAlign.right }
            Button {
                variant = ButtonVariant.text
                onClick = { props.store.openCrewAccounts(row) }
                +Strings.editCrew
            }
        }
    }
}

private external interface MemberCellProps : Props {
    var member: org.gmautostop.hitchlogmp.console.participants.MemberView
}

private val MemberCell = FC<MemberCellProps> { props ->
    val m = props.member
    TableCell {
        MemberSummary { member = m }
    }
}

private val MemberSummary = FC<MemberCellProps> { props ->
    val m = props.member
    val (status, statusColor) = accountStatusColors(m.accountStatus)
    Box {
        sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 2.px }
        Typography { sx { fontWeight = integer(500); fontSize = 14.px }; +m.name.ifBlank { Strings.noValue } }
        Typography { sx { fontSize = 12.px; color = Color(statusColor) }; +status }
    }
}

private fun accountStatusColors(status: AccountStatus): Pair<String, String> =
    Strings.accountStatusLabel(status) to when (status) {
        AccountStatus.LINKED -> "#2E7D32"
        AccountStatus.NO_ACCOUNT -> "#8A5F00"
        AccountStatus.NOT_NEEDED -> "rgba(0,0,0,0.6)"
    }

private fun categoryLabel(cat: org.gmautostop.hitchlogmp.domain.model.race.CrewCategory): String = Strings.categoryLabel(cat)

// =========== SVG Icons ===========

private val svgWarning = FC {
    svg {
        width = 20.0
        height = 20.0
        viewBox = "0 0 24 24"
        fill = "none"
        stroke = "currentColor"
        strokeWidth = 2.0
        strokeLinecap = StrokeLinecap.round
        strokeLinejoin = StrokeLinejoin.round
        ariaHidden = true
        path { d = "M12 3l10 18H2zM12 10v5M12 18v.1" }
    }
}

private val svgCheck = FC {
    svg {
        width = 18.0
        height = 18.0
        viewBox = "0 0 24 24"
        fill = "none"
        stroke = "currentColor"
        strokeWidth = 2.0
        strokeLinecap = StrokeLinecap.round
        strokeLinejoin = StrokeLinejoin.round
        ariaHidden = true
        path { d = "M5 12l5 5 9-10" }
    }
}
