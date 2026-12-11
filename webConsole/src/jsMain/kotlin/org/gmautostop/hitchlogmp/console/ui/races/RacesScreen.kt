package org.gmautostop.hitchlogmp.console.ui.races

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonVariant
import mui.material.Chip
import mui.material.ChipColor
import mui.material.ChipVariant
import mui.material.Fab
import mui.material.FabColor
import mui.material.FabVariant
import mui.material.Link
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
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.races.RaceFilter
import org.gmautostop.hitchlogmp.console.races.RaceListItem
import org.gmautostop.hitchlogmp.console.races.RaceListState
import org.gmautostop.hitchlogmp.console.races.RaceListStore
import org.gmautostop.hitchlogmp.console.races.filteredBy
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.routing.Router
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.PlusIcon
import org.gmautostop.hitchlogmp.console.ui.RaceStatusChip
import org.gmautostop.hitchlogmp.console.ui.RacesNavigation
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import react.FC
import react.Key
import react.Props
import react.ReactNode
import react.create
import react.dom.html.ReactHTML.div
import web.cssom.AlignItems
import web.cssom.Color
import web.cssom.Cursor
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.JustifyContent
import web.cssom.Position
import web.cssom.TextDecoration
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.cssom.rgb

/**
 * Races the user manages (design: Main, RacesEmpty; phone: m-Races, m-RacesEmpty).
 * «Новая гонка» — only for organizers (only they may create races, firestore.rules).
 */
val RacesScreen = FC<ConsoleScreenProps> { props ->
    val store = inject<RaceListStore>()
    val desktop = useIsDesktop()
    val state = useFlow(store, RaceListState.Loading as RaceListState) { store.observe() }
    val filter = useStateFlow(store.filter)

    ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = Strings.racesTitle
        mobileSubtitle = null
        navigation = RacesNavigation.create()
        navigationLabel = Strings.sectionsLabel
        mobileMenu = false

        Box {
            sx { display = Display.flex; flexDirection = FlexDirection.column; gap = if (desktop) 24.px else 12.px }

            if (desktop) {
                Box {
                    sx { display = Display.flex; flexWrap = FlexWrap.wrap; alignItems = AlignItems.center; gap = 16.px }
                    Typography {
                        variant = TypographyVariant.h5
                        component = react.dom.html.ReactHTML.h1
                        sx { flexGrow = number(1.0); fontWeight = integer(400) }
                        +Strings.racesTitle
                    }
                    if (props.isOrganizer) {
                        Button {
                            variant = ButtonVariant.contained
                            startIcon = PlusIcon.create()
                            onClick = { store.openNewRace() }
                            +Strings.newRace
                        }
                    }
                }
            }

            when (state) {
                RaceListState.Loading -> ContentLoader()
                is RaceListState.Error -> Alert {
                    severity = "error".unsafeCast<mui.system.Union>()
                    +Strings.consoleError(state.error)
                }
                is RaceListState.Loaded -> {
                    // Desktop design hides the filter when there are no races at all; the phone keeps it.
                    if (!desktop || state.items.isNotEmpty()) {
                        FilterChips {
                            this.desktop = desktop
                            selected = filter
                            onSelect = store::setFilter
                        }
                    }
                    if (desktop) {
                        val items = state.items.filteredBy(filter)
                        if (items.isEmpty()) EmptyRaces() else RaceTable { this.items = items }
                    } else {
                        MobileRaceList {
                            items = state.items
                            archiveOnly = filter == RaceFilter.ARCHIVE
                        }
                    }
                }
            }

            if (desktop) {
                Typography {
                    sx { fontSize = 12.px; color = rgb(0, 0, 0, 0.6) }
                    +Strings.racesFootnote
                }
            }
        }

        if (!desktop && props.isOrganizer) {
            Fab {
                variant = FabVariant.extended
                color = FabColor.primary
                onClick = { store.openNewRace() }
                sx {
                    position = Position.fixed
                    right = 16.px
                    bottom = 24.px
                    gap = 8.px
                }
                PlusIcon { size = 20.0 }
                +Strings.newRace
            }
        }
    }

    NewRaceDialog()
}

private external interface FilterChipsProps : Props {
    var desktop: Boolean
    var selected: RaceFilter
    var onSelect: (RaceFilter) -> Unit
}

/** Desktop: Все / Активные / Архив; phone: Активные / Архив («Все» looks like «Активные» there). */
private val FilterChips = FC<FilterChipsProps> { props ->
    val options = if (props.desktop) {
        listOf(RaceFilter.ALL to Strings.filterAll, RaceFilter.ACTIVE to Strings.filterActive, RaceFilter.ARCHIVE to Strings.filterArchive)
    } else {
        listOf(RaceFilter.ACTIVE to Strings.filterActive, RaceFilter.ARCHIVE to Strings.filterArchive)
    }
    val selected = if (!props.desktop && props.selected == RaceFilter.ALL) RaceFilter.ACTIVE else props.selected
    Box {
        role = react.dom.aria.AriaRole.group
        ariaLabel = Strings.filterLabel
        sx { display = Display.flex; flexWrap = FlexWrap.wrap; gap = 8.px }
        options.forEach { (value, text) ->
            Chip {
                key = Key(value.name)
                label = ReactNode(text)
                clickable = true
                color = if (value == selected) ChipColor.primary else ChipColor.default
                variant = if (value == selected) ChipVariant.filled else ChipVariant.outlined
                ariaPressed = if (value == selected) react.dom.aria.AriaPressed.`true` else react.dom.aria.AriaPressed.`false`
                onClick = { props.onSelect(value) }
            }
        }
    }
}

private val EmptyRaces = FC {
    Paper {
        variant = PaperVariant.outlined
        sx {
            padding = "48px 24px".unsafeCast<web.cssom.Padding>()
            display = Display.flex
            justifyContent = JustifyContent.center
        }
        Typography {
            sx { fontSize = 18.px; fontWeight = integer(500) }
            +Strings.racesEmpty
        }
    }
}

private external interface RaceTableProps : Props {
    var items: List<RaceListItem>
}

/** Desktop table. Columns «Итоги» and «Участники» of the design come with stages 3–4 and task 2.4. */
private val RaceTable = FC<RaceTableProps> { props ->
    val router = inject<Router>()
    TableContainer {
        component = Paper
        asDynamic().variant = "outlined"
        Table {
            TableHead {
                TableRow {
                    TableCell { +Strings.columnRace }
                    TableCell { +Strings.columnStart }
                    TableCell { +Strings.columnStatus }
                    TableCell { +Strings.columnArbiter }
                }
            }
            TableBody {
                props.items.forEach { item ->
                    val route = ConsoleRoute.RaceSettings(item.id)
                    TableRow {
                        key = Key(item.id)
                        hover = true
                        sx { cursor = Cursor.pointer }
                        onClick = { router.navigate(route) }
                        TableCell {
                            Link {
                                href = ConsoleRoute.toHash(route)
                                underline = "none".unsafeCast<mui.material.LinkUnderline>()
                                sx { fontSize = 16.px; fontWeight = integer(500) }
                                +Strings.raceTitle(item.number, item.name)
                            }
                            if (item.number != null && item.name.isNotEmpty()) {
                                div {
                                    Typography {
                                        sx { fontSize = 12.px; color = rgb(0, 0, 0, 0.6); marginTop = 2.px }
                                        +item.name
                                    }
                                }
                            }
                        }
                        TableCell {
                            sx { whiteSpace = web.cssom.WhiteSpace.nowrap }
                            +(item.start ?: Strings.noValue)
                        }
                        TableCell { RaceStatusChip { phase = item.phase } }
                        TableCell { +(item.arbiters.joinToString(", ").ifEmpty { Strings.noValue }) }
                    }
                }
            }
        }
    }
}

private external interface MobileRaceListProps : Props {
    var items: List<RaceListItem>
    var archiveOnly: Boolean
}

/** Phone: cards of active races and archived ones in one line below (m-Races); «Архив» — cards of archived. */
private val MobileRaceList = FC<MobileRaceListProps> { props ->
    val cards = props.items.filter { it.archived == props.archiveOnly }
    val archived = if (props.archiveOnly) emptyList() else props.items.filter { it.archived }
    if (cards.isEmpty() && archived.isEmpty()) {
        EmptyRaces()
        return@FC
    }
    Box {
        sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 12.px }
        cards.forEach { item -> RaceCard { key = Key(item.id); this.item = item } }
        if (archived.isNotEmpty()) {
            Typography {
                sx { fontSize = 12.px; color = Color("#44464F"); padding = "8px 4px 0".unsafeCast<web.cssom.Padding>() }
                +Strings.archiveLine(archived.map { item ->
                    listOfNotNull(Strings.raceTitle(item.number, item.name), item.startDate).joinToString(" · ")
                })
            }
        }
    }
}

private external interface RaceCardProps : Props {
    var item: RaceListItem
}

private val RaceCard = FC<RaceCardProps> { props ->
    val item = props.item
    Paper {
        variant = PaperVariant.outlined
        component = react.dom.html.ReactHTML.a
        asDynamic().href = ConsoleRoute.toHash(ConsoleRoute.RaceSettings(item.id))
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 6.px
            padding = 16.px
            textDecoration = "none".unsafeCast<TextDecoration>()
            color = "inherit".unsafeCast<Color>()
        }
        Typography {
            sx { fontSize = 17.px; fontWeight = integer(500) }
            +Strings.raceTitle(item.number, item.name)
        }
        Typography {
            sx { fontSize = 13.px; color = Color("#44464F") }
            +listOfNotNull(
                item.name.takeIf { item.number != null && it.isNotEmpty() },
                item.startDate ?: Strings.dateNotSet,
            ).joinToString(" · ")
        }
        Box { RaceStatusChip { phase = item.phase } }
    }
}
