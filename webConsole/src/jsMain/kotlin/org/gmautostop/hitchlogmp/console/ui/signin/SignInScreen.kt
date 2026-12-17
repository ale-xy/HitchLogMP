package org.gmautostop.hitchlogmp.console.ui.signin

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonVariant
import mui.material.Divider
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Stack
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.responsive
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.session.SignInError
import org.gmautostop.hitchlogmp.console.session.SignInStore
import org.gmautostop.hitchlogmp.console.ui.GoogleIcon
import org.gmautostop.hitchlogmp.console.ui.LogoIcon
import org.gmautostop.hitchlogmp.console.ui.PlainTopBar
import org.gmautostop.hitchlogmp.console.ui.StoreTextField
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import react.FC
import react.ReactNode
import react.create
import react.dom.html.ReactHTML.form
import web.cssom.AlignItems
import web.cssom.Display
import web.cssom.JustifyContent
import web.cssom.Length
import web.cssom.integer
import web.cssom.pct
import web.cssom.px
import web.html.ButtonType
import web.html.InputType
import web.html.button
import web.html.email
import web.html.password
import web.html.submit

/**
 * Sign-in (design: Login, m-Login — top bar, card with the logo, «Вход в консоль», «Войти через Google»).
 * Email/password below the design's content stays: it is the sign-in method projects have today.
 */
val SignInScreen = FC {
    val store = inject<SignInStore>()
    val state = useStateFlow(store.state)
    val formError = state.error
    val desktop = useIsDesktop()

    PlainTopBar { userLabel = null }
    Box {
        component = react.dom.html.ReactHTML.main
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            justifyContent = JustifyContent.center
            minHeight = (if (desktop) "calc(100vh - 64px)" else "calc(100vh - 56px)").unsafeCast<Length>()
            padding = 24.px
        }
        Paper {
            variant = if (desktop) PaperVariant.outlined else PaperVariant.elevation
            elevation = 0
            sx {
                width = 100.pct
                maxWidth = 400.px
                padding = "32px 24px".unsafeCast<web.cssom.Padding>()
                if (!desktop) backgroundColor = "transparent".unsafeCast<web.cssom.Color>()
            }
            form {
                noValidate = true
                onSubmit = { event ->
                    event.preventDefault()
                    store.submit()
                }
                Stack {
                    spacing = responsive(3)
                    sx { alignItems = AlignItems.center; textAlign = "center".unsafeCast<web.cssom.TextAlign>() }
                    LogoIcon { size = 56.0 }
                    Typography {
                        variant = TypographyVariant.h5
                        component = react.dom.html.ReactHTML.h1
                        sx { fontWeight = integer(400) }
                        +Strings.signInTitle
                    }
                    Button {
                        type = ButtonType.button
                        variant = ButtonVariant.outlined
                        fullWidth = true
                        startIcon = GoogleIcon.create()
                        disabled = state.inProgress
                        onClick = { store.signInWithGoogle() }
                        sx { minHeight = 44.px }
                        +Strings.signInWithGoogle
                    }
                }
                Stack {
                    spacing = responsive(2)
                    sx { marginTop = 24.px }
                    Divider {
                        Typography {
                            variant = TypographyVariant.body2
                            +Strings.signInOr
                        }
                    }
                    StoreTextField {
                        label = ReactNode(Strings.email)
                        type = InputType.email
                        name = "email"
                        autoComplete = "username"
                        fullWidth = true
                        value = state.email
                        error = formError == SignInError.EmptyEmail || formError == SignInError.InvalidEmail
                        disabled = state.inProgress
                        onTextChange { store.onEmailChange(it) }
                    }
                    StoreTextField {
                        label = ReactNode(Strings.password)
                        type = InputType.password
                        name = "password"
                        autoComplete = "current-password"
                        fullWidth = true
                        value = state.password
                        error = formError == SignInError.EmptyPassword
                        disabled = state.inProgress
                        onTextChange { store.onPasswordChange(it) }
                    }
                    if (formError != null) {
                        Alert {
                            severity = "error".unsafeCast<mui.system.Union>()
                            +Strings.signInError(formError)
                        }
                    }
                    Button {
                        type = ButtonType.submit
                        variant = ButtonVariant.contained
                        fullWidth = true
                        disabled = state.inProgress
                        +(if (state.inProgress) Strings.signingIn else Strings.signIn)
                    }
                }
            }
        }
    }
}
