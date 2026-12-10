package org.gmautostop.hitchlogmp.console.ui.logs

import mui.material.Alert
import mui.material.Box
import mui.material.CircularProgress
import mui.material.Paper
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
import org.gmautostop.hitchlogmp.console.logs.LogListItem
import org.gmautostop.hitchlogmp.console.logs.LogListState
import org.gmautostop.hitchlogmp.console.logs.LogListStore
import org.gmautostop.hitchlogmp.console.ui.useFlow
import react.FC
import react.Key
import react.Props
import web.cssom.Display
import web.cssom.JustifyContent
import web.cssom.px

/** Read-only list of the signed-in user's chronicles. */
val LogsScreen = FC {
    val store = inject<LogListStore>()
    val state = useFlow(store, LogListState.Loading as LogListState) { store.observe() }

    Typography {
        variant = TypographyVariant.h5
        component = react.dom.html.ReactHTML.h1
        sx { marginBottom = 16.px }
        +Strings.logsTitle
    }

    when (state) {
        LogListState.Loading -> Box {
            sx {
                display = Display.flex
                justifyContent = JustifyContent.center
                padding = 32.px
            }
            CircularProgress { ariaLabel = Strings.loading }
        }

        LogListState.Empty -> Typography {
            variant = TypographyVariant.body1
            +Strings.logsEmpty
        }

        is LogListState.Error -> Alert {
            severity = "error".unsafeCast<mui.system.Union>()
            +Strings.logListError(state.error)
        }

        is LogListState.Loaded -> LogTable { items = state.items }
    }
}

private external interface LogTableProps : Props {
    var items: List<LogListItem>
}

private val LogTable = FC<LogTableProps> { props ->
    TableContainer {
        component = Paper
        Table {
            TableHead {
                TableRow {
                    TableCell { +Strings.columnName }
                    TableCell { +Strings.columnDate }
                    TableCell { +Strings.columnTeam }
                }
            }
            TableBody {
                props.items.forEach { item ->
                    TableRow {
                        key = Key(item.id)
                        TableCell { +item.name.ifBlank { Strings.untitledLog } }
                        TableCell { +item.date }
                        TableCell { +(item.team ?: Strings.noValue) }
                    }
                }
            }
        }
    }
}
