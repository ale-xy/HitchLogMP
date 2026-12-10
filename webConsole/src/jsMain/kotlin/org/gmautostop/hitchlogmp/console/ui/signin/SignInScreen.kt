package org.gmautostop.hitchlogmp.console.ui.signin

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonVariant
import mui.material.Divider
import mui.material.Paper
import mui.material.Stack
import mui.material.TextField
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.responsive
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.session.SignInError
import org.gmautostop.hitchlogmp.console.session.SignInStore
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import react.FC
import react.ReactNode
import react.dom.html.ReactHTML.form
import web.cssom.AlignItems
import web.cssom.Display
import web.cssom.JustifyContent
import web.cssom.pct
import web.cssom.px
import web.cssom.vh
import web.html.ButtonType
import web.html.button
import web.html.HTMLInputElement
import web.html.InputType
import web.html.email
import web.html.password
import web.html.submit
import mui.material.StandardTextFieldProps
import react.dom.events.ChangeEvent

/** Sign-in with Google (popup) or email/password: the same accounts as in the app. */
val SignInScreen = FC {
    val store = inject<SignInStore>()
    val state = useStateFlow(store.state)
    val formError = state.error

    Box {
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            justifyContent = JustifyContent.center
            minHeight = 100.vh
            padding = 16.px
        }
        Paper {
            sx {
                width = 100.pct
                maxWidth = 400.px
                padding = 24.px
            }
            form {
                noValidate = true
                onSubmit = { event ->
                    event.preventDefault()
                    store.submit()
                }
                Stack {
                    spacing = responsive(2)
                    Typography {
                        variant = TypographyVariant.h5
                        component = react.dom.html.ReactHTML.h1
                        +Strings.signInTitle
                    }
                    Typography {
                        variant = TypographyVariant.body2
                        +Strings.signInHint
                    }
                    Button {
                        type = ButtonType.button
                        variant = ButtonVariant.outlined
                        fullWidth = true
                        disabled = state.inProgress
                        onClick = { store.signInWithGoogle() }
                        +Strings.signInWithGoogle
                    }
                    Divider {
                        Typography {
                            variant = TypographyVariant.body2
                            +Strings.signInOr
                        }
                    }
                    TextField {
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
                    TextField {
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

/**
 * `onChange` of an outlined TextField: the wrappers declare it on the variant props
 * ([StandardTextFieldProps] etc.), not on the common `TextFieldProps`.
 */
private fun mui.material.TextFieldProps.onTextChange(handler: (String) -> Unit) {
    unsafeCast<StandardTextFieldProps>().onChange = { event: ChangeEvent<*, *> ->
        handler(event.target.unsafeCast<HTMLInputElement>().value)
    }
}
