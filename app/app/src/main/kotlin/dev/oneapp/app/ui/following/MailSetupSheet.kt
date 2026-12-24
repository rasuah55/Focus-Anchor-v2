package dev.oneapp.app.ui.following

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/** The set-up sheet. result = what the check said, once it has said something. */
data class MailSetupState(val address: String = "", val password: String = "", val result: String? = null) {
    /** The password never reaches a log or a status line through a printed state. */
    override fun toString(): String = "MailSetupState(address=$address, password=…, result=$result)"
}

sealed interface MailSetupEvent {
    data class Address(val text: String) : MailSetupEvent
    data class Password(val text: String) : MailSetupEvent {
        override fun toString(): String = "Password(…)"
    }
    /** The page in step 3, on my tap. */
    data object OpenPasswords : MailSetupEvent
    data class Check(val address: String, val password: String) : MailSetupEvent {
        /** The password never reaches a log or a status line through a printed event. */
        override fun toString(): String = "Check(address=$address, password=…)"
    }
    data object Close : MailSetupEvent
}

/** The four steps and the two fields: Address and App password, then Check it. Holds no logic. */
@Composable fun MailSetupSheet(state: MailSetupState, on: (MailSetupEvent) -> Unit) {
    Sheet(onDismiss = { on(MailSetupEvent.Close) }) {
        Text("Set up the mailbox", Modifier.padding(top = Look.space.s).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        Column(Modifier.padding(top = Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            Text("1. Make a new Gmail account. Use it for newsletters only.", style = Look.type.body, color = Look.colors.ink)
            Text("2. In that account, turn on 2-Step Verification.", style = Look.type.body, color = Look.colors.ink)
            val link = TextLinkStyles(SpanStyle(color = Look.colors.accent))
            Text(
                buildAnnotatedString {
                    append("3. Open ")
                    withLink(LinkAnnotation.Clickable("passwords", link) { on(MailSetupEvent.OpenPasswords) }) { append("myaccount.google.com/apppasswords") }
                    append(". Name it Mail. Copy the 16 letters.")
                },
                style = Look.type.body, color = Look.colors.ink,
            )
            Text("4. Paste them here.", style = Look.type.body, color = Look.colors.ink)
        }
        OutlinedTextField(
            value = state.address, onValueChange = { on(MailSetupEvent.Address(it)) }, modifier = Modifier.fillMaxWidth().padding(top = Look.space.l),
            label = { Text("Address") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            value = state.password, onValueChange = { on(MailSetupEvent.Password(it)) }, modifier = Modifier.fillMaxWidth().padding(top = Look.space.m),
            label = { Text("App password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { on(MailSetupEvent.Check(state.address, state.password)) }),
        )
        MainButton("Check it", { on(MailSetupEvent.Check(state.address, state.password)) }, Modifier.padding(top = Look.space.l))
        state.result?.let { Text(it, Modifier.padding(top = Look.space.l), style = Look.type.body, color = Look.colors.ink) }
    }
}
