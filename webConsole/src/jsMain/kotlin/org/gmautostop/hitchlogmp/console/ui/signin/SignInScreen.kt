package org.gmautostop.hitchlogmp.console.ui.signin

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonVariant
import mui.material.CircularProgress
import mui.material.Divider
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Stack
import mui.material.Typography
import mui.material.styles.TypographyVariant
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
import react.useMemo
import react.dom.html.ReactHTML.form
import react.dom.html.ReactHTML.span
import web.cssom.TextAlign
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

val SignInScreen = FC {
    val store = useMemo(Unit) { inject<SignInStore>() }
    val state = useStateFlow(store.state)
    val formError = state.error
    val desktop = useIsDesktop()

    val emailError = formError == SignInError.EmptyEmail || formError == SignInError.InvalidEmail ||
        formError == SignInError.EmailTaken
    val passwordError = formError == SignInError.EmptyPassword || formError == SignInError.WeakPassword
    val mismatch = formError == SignInError.PasswordMismatch
    val nameError = formError == SignInError.EmptyName
    val switchMode = react.dom.html.ReactHTML.button.create {
        type = ButtonType.button
        disabled = state.inProgress
        onClick = { event ->
            event.preventDefault()
            store.toggleRegistration()
        }
        +(if (state.registering) Strings.signIn else Strings.createAccount)
    }

    PlainTopBar { userLabel = null }
    Box {
        component = react.dom.html.ReactHTML.main
        sx {
            display = Display.flex
            alignItems = if (desktop) AlignItems.center else AlignItems.flexStart
            justifyContent = JustifyContent.center
            minHeight = (if (desktop) "calc(100vh - 64px)" else "calc(100vh - 56px)").unsafeCast<Length>()
            padding = (if (desktop) "24px" else "24px 16px").unsafeCast<web.cssom.Padding>()
        }
        Paper {
            variant = if (desktop) PaperVariant.outlined else PaperVariant.elevation
            elevation = 0
            sx {
                width = 100.pct
                if (desktop) maxWidth = if (state.registering) 440.px else 400.px
                asDynamic()["& .MuiTypography-root, & .MuiButton-root, & .MuiDivider-root, & .MuiInputBase-root, & .MuiInputLabel-root, & .MuiFormHelperText-root"] =
                    js("""({fontFamily: '"Roboto Variable", Roboto, sans-serif'})""")
                if (desktop) padding = "32px 24px".unsafeCast<web.cssom.Padding>()
                asDynamic()["& button[type=button]:not(.MuiButtonBase-root)"] = js("""({
                    background: 'none', border: 0, padding: 0, font: 'inherit', color: '#1A3A8F',
                    textDecoration: 'underline', cursor: 'pointer'
                })""")
                asDynamic()["& .MuiOutlinedInput-root"] = js("""({
                    background: '#fff', '&.Mui-disabled': { background: 'rgba(0,0,0,.04)' },
                    '&.Mui-error fieldset': { borderWidth: 2 }
                })""")
                if (!desktop) backgroundColor = "transparent".unsafeCast<web.cssom.Color>()
            }
            form {
                // A separate form per mode, so password managers do not treat registration as the sign-in form.
                key = react.Key(if (state.registering) "register" else "sign-in")
                noValidate = true
                onSubmit = { event ->
                    event.preventDefault()
                    store.submit()
                }
                Stack {
                    sx {
                        gap = 20.px
                        alignItems = AlignItems.center
                        textAlign = TextAlign.center
                    }
                    if (desktop || !state.registering) LogoIcon { size = 56.0 }
                    Typography {
                        variant = TypographyVariant.h5
                        component = react.dom.html.ReactHTML.h1
                        sx { fontWeight = integer(400) }
                        +(if (state.registering) Strings.registrationTitle else Strings.signInTitle)
                    }
                    Button {
                        type = ButtonType.button
                        variant = ButtonVariant.outlined
                        fullWidth = true
                        startIcon = GoogleIcon.create()
                        disabled = state.inProgress
                        onClick = { store.signInWithGoogle() }
                        sx { minHeight = 44.px }
                        +(if (state.registering) Strings.continueWithGoogle else Strings.signInWithGoogle)
                    }
                    Divider {
                        sx {
                            if (!state.registering) width = 100.pct
                            fontSize = 14.px
                            asDynamic().lineHeight = "normal"
                            asDynamic().color = "text.secondary"
                        }
                        +Strings.signInOr
                    }
                    Stack {
                        sx {
                            gap = 20.px
                            paddingTop = 4.px
                            width = 100.pct
                            textAlign = TextAlign.left
                        }
                        if (state.registering) {
                            StoreTextField {
                                asDynamic().InputLabelProps = js("({ shrink: true })")
                                label = ReactNode(Strings.nameLabel)
                                name = "name"
                                autoComplete = "name"
                                fullWidth = true
                                value = state.name
                                error = nameError
                                helperText = if (nameError) span.create {
                                    asDynamic().role = "alert"
                                    +Strings.nameRequired
                                } else ReactNode(Strings.nameHint)
                                disabled = state.inProgress
                                onTextChange { store.onNameChange(it) }
                            }
                        }
                        StoreTextField {
                            asDynamic().InputLabelProps = js("({ shrink: true })")
                            label = ReactNode(Strings.email)
                            type = InputType.email
                            name = "email"
                            autoComplete = if (state.registering) "email" else "username"
                            fullWidth = true
                            value = state.email
                            error = emailError
                            if (emailError) helperText = span.create {
                                asDynamic().role = "alert"
                                +Strings.signInError(checkNotNull(formError))
                                if (formError == SignInError.EmailTaken) {
                                    +" "
                                    +switchMode
                                }
                            }
                            disabled = state.inProgress
                            onTextChange { store.onEmailChange(it) }
                        }
                        StoreTextField {
                            asDynamic().InputLabelProps = js("({ shrink: true })")
                            label = ReactNode(Strings.password)
                            type = InputType.password
                            name = "password"
                            autoComplete = if (state.registering) "new-password" else "current-password"
                            fullWidth = true
                            value = state.password
                            error = passwordError
                            if (passwordError) helperText = ReactNode(Strings.signInError(checkNotNull(formError)))
                            else if (state.registering) helperText = ReactNode(Strings.passwordHint)
                            disabled = state.inProgress
                            onTextChange { store.onPasswordChange(it) }
                        }
                        if (state.registering) {
                            StoreTextField {
                                asDynamic().InputLabelProps = js("({ shrink: true })")
                                label = ReactNode(Strings.confirmPassword)
                                type = InputType.password
                                name = "confirmation"
                                autoComplete = "new-password"
                                fullWidth = true
                                value = state.confirmation
                                error = mismatch
                                if (mismatch) helperText = ReactNode(Strings.signInError(SignInError.PasswordMismatch))
                                disabled = state.inProgress
                                onTextChange { store.onConfirmationChange(it) }
                            }
                        }
                    }
                    if (formError != null && !emailError && !passwordError && !mismatch && !nameError) {
                        Alert {
                            severity = "error".unsafeCast<mui.system.Union>()
                            sx { textAlign = TextAlign.left }
                            +(if (state.registering && formError == SignInError.Network) Strings.registrationNetworkError
                            else Strings.signInError(formError))
                        }
                    }
                    Button {
                        type = ButtonType.submit
                        sx { minHeight = 44.px }
                        if (state.registering && state.inProgress) {
                            startIcon = CircularProgress.create {
                                asDynamic().size = 18
                                asDynamic().color = "inherit"
                            }
                        }
                        variant = ButtonVariant.contained
                        fullWidth = true
                        disabled = state.inProgress
                        +(when {
                            state.registering && state.inProgress -> Strings.registering
                            state.registering -> Strings.createAccount
                            state.inProgress -> Strings.signingIn
                            else -> Strings.signIn
                        })
                    }
                    if (state.registering) {
                        Typography {
                            sx {
                                fontSize = 12.px
                                asDynamic().lineHeight = 1.43
                                asDynamic().color = "text.secondary"
                            }
                            +Strings.registrationHint
                        }
                    }
                }
            }
            Typography {
                sx {
                    marginTop = 20.px
                    textAlign = TextAlign.center
                    fontSize = 14.px
                    asDynamic().color = "text.secondary"
                }
                +(if (state.registering) Strings.haveAccount else Strings.noAccount)
                +" "
                +switchMode
            }
        }
    }
}
