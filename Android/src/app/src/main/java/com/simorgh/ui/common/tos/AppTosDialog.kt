package com.simorgh.ui.common.tos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.simorgh.R
import com.simorgh.ui.common.MarkdownText

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.util.Locale


/** A composable for Terms of Service dialog, shown once when app is launched. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTosDialog(onTosAccepted: () -> Unit, viewingMode: Boolean = false) {
  val context = LocalContext.current
  var tosContent by remember { mutableStateOf("") }

  LaunchedEffect(Unit) {
    try {
      val jsonString = context.assets.open("tos.json").bufferedReader().use { it.readText() }
      val jsonObject = JSONObject(jsonString)
      val lang = Locale.getDefault().language
      tosContent = if (jsonObject.has(lang)) {
        jsonObject.getString(lang)
      } else {
        jsonObject.getString("en")
      }
    } catch (e: Exception) {
      tosContent = "Error loading terms."
    }
  }

  Dialog(
    properties = DialogProperties(dismissOnBackPress = viewingMode, dismissOnClickOutside = viewingMode, usePlatformDefaultWidth = false),
    onDismissRequest = { if (viewingMode) onTosAccepted() },
  ) {
    Card(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .border(2.dp, getCartoonOutlineColor(), RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
      Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        // Title.
        Text(
          stringResource(R.string.settings_dialog_tos_title),
          modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
          textAlign = TextAlign.Center
        )

        Column(modifier = Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false).padding(top = 16.dp)) {
          // Short content.
          MarkdownText(
            tosContent,
            smallFontSize = true,
            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        // Accept button.
        Box(modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp), contentAlignment = Alignment.Center) {
            Button(
              onClick = onTosAccepted,
              shape = CircleShape,
              border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
              Text(
                stringResource(
                  if (viewingMode) R.string.close
                  else R.string.tos_dialog_accept_and_continue_button_label
                ),
                fontWeight = FontWeight.Bold
              )
            }
        }
      }
    }
  }
}


