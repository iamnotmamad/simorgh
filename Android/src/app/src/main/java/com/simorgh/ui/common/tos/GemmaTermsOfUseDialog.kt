package com.simorgh.ui.common.tos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.simorgh.R
import com.simorgh.ui.common.buildTrackableUrlAnnotatedString


/** A composable for Gemma Terms of Use dialog, shown once before a Gemma model is downloaded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GemmaTermsOfUseDialog(
  onTosAccepted: () -> Unit,
  onCancel: () -> Unit = {},
  viewingMode: Boolean = false,
) {
  Dialog(
    onDismissRequest = onCancel,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .border(2.dp, getCartoonOutlineColor(), RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
      Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
        // Title.
        Text(
          stringResource(R.string.tos_dialog_title_gemma),
          modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
          textAlign = TextAlign.Center
        )

        Column(modifier = Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false).padding(top = 16.dp)) {
          Text(
            buildAnnotatedString {
              append("Gemma models on the Simorgh app are governed by the ")
              append(
                buildTrackableUrlAnnotatedString(
                  url = "https://simorgh.app/terms",
                  linkText = "Gemma Terms of Service",
                )
              )
              append(". Please review these terms and ensure you agree before continuing.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically
        ) {
          // Cancel button.
          if (!viewingMode) {
            TextButton(onClick = onCancel) { 
                Text(stringResource(R.string.cancel), fontWeight = FontWeight.Bold) 
            }
            Spacer(modifier = Modifier.width(16.dp))
          }

          // Accept button.
          Button(
            onClick = onTosAccepted,
            shape = CircleShape,
            border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
          ) {
            Text(
              stringResource(
                if (viewingMode) R.string.close
                else R.string.tos_dialog_agree_and_continue_button_label
              ),
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }
}
