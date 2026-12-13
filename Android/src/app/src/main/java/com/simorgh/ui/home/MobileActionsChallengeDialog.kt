package com.simorgh.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.R
import com.simorgh.ui.common.buildTrackableUrlAnnotatedString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileActionsChallengeDialog(
  onDismiss: () -> Unit,
  onLoadModel: () -> Unit,
  onSendEmail: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val guideUrl = "https://simorgh.app/docs/mobile-actions"

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(text = "🏆", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
      Text(
        text = stringResource(R.string.mobile_actions_challenge_title),
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = stringResource(R.string.mobile_actions_challenge_subtitle),
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.mobile_actions_challenge_description),
        style = MaterialTheme.typography.bodyMedium,
      )
      Spacer(modifier = Modifier.height(24.dp))
      Text(
        text = stringResource(R.string.mobile_actions_challenge_instructions_title),
        fontWeight = FontWeight.Bold,
      )
      val instructions = buildAnnotatedString {
        append("1. ")
        withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) { append("On your computer") }
        append(", open ")
        append(buildTrackableUrlAnnotatedString(url = guideUrl, linkText = "this guide"))
        append(
          "\n2. Follow the instructions to fine tune the model and convert it to .litertlm format."
        )
        append("\n3. Transfer the file to this phone.")
        append("\n4. Tap ")
        withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) { append("Load Model") }
        append(" below to unlock the demo.")
      }
      Text(
        text = instructions,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
      )
      Spacer(modifier = Modifier.height(16.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = onSendEmail) {
          Text(stringResource(R.string.mobile_actions_challenge_email_colab))
        }
        Button(onClick = onLoadModel) {
          Text(stringResource(R.string.mobile_actions_challenge_load_model))
        }
      }
    }
  }
}



