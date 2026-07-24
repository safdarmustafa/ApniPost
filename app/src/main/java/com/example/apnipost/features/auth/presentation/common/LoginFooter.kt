package com.example.apnipost.features.auth.presentation.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.apnipost.R
import com.example.apnipost.core.theme.ApniPostTheme
import com.example.apnipost.core.theme.AuthLink
import com.example.apnipost.core.theme.AuthTextMuted

private const val TermsTag = "terms"
private const val PrivacyTag = "privacy"

/**
 * Center-aligned footer with Terms of Service and Privacy Policy links.
 *
 * Stateless — link clicks are forwarded to the parent via callbacks.
 */
@Composable
fun LoginFooter(
    onTermsClick: () -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = AuthTextMuted,
    linkColor: Color = AuthLink,
) {
    val preface = stringResource(R.string.login_footer_preface)
    val terms = stringResource(R.string.login_footer_terms)
    val connector = stringResource(R.string.login_footer_connector)
    val privacy = stringResource(R.string.login_footer_privacy)

    val linkStyle = SpanStyle(
        color = linkColor,
        textDecoration = TextDecoration.Underline,
    )

    val annotatedText = buildAnnotatedString {
        append(preface)
        append(" ")

        withLink(
            LinkAnnotation.Clickable(
                tag = TermsTag,
                styles = TextLinkStyles(style = linkStyle),
                linkInteractionListener = { onTermsClick() },
            ),
        ) {
            append(terms)
        }

        append(" ")
        append(connector)
        append(" ")

        withLink(
            LinkAnnotation.Clickable(
                tag = PrivacyTag,
                styles = TextLinkStyles(style = linkStyle),
                linkInteractionListener = { onPrivacyPolicyClick() },
            ),
        ) {
            append(privacy)
        }
    }

    Text(
        text = annotatedText,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .padding(horizontal = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = textColor,
        textAlign = TextAlign.Center,
    )
}

@Preview(showBackground = true)
@Composable
private fun LoginFooterPreview() {
    ApniPostTheme {
        LoginFooter(
            onTermsClick = {},
            onPrivacyPolicyClick = {},
        )
    }
}
