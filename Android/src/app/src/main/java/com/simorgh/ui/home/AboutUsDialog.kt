package com.simorgh.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.simorgh.R
import com.simorgh.ui.common.getCartoonOutlineColor

@Composable
fun AboutUsDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(R.string.about_us_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )

                Text(
                    stringResource(R.string.developer_group_label, stringResource(R.string.developer_group_name)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    stringResource(R.string.lead_developer_label, stringResource(R.string.lead_developer_name)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    stringResource(R.string.about_app_content),
                    style = MaterialTheme.typography.bodySmall
                )

                val context = LocalContext.current
                val email = stringResource(R.string.support_email)
                val packageName = context.packageName

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Support Email
                    Column(modifier = Modifier.clickable {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:$email")
                        }
                        runCatching { context.startActivity(intent) }
                    }) {
                        Text(
                            stringResource(R.string.support_label, email),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.support_message),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    // Market Intents
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$packageName"))) }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD1E4FF),
                                contentColor = Color(0xFF001D36)
                            )
                        ) {
                            Text(stringResource(R.string.view_in_market_label), style = MaterialTheme.typography.labelMedium)
                        }

                        Button(
                            onClick = {
                                // Use generic market intent for rating if possible, otherwise details
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$packageName"))) }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD1E4FF),
                                contentColor = Color(0xFF001D36)
                            )
                        ) {
                            Text(stringResource(R.string.rate_app_label), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, getCartoonOutlineColor())
                    ) {
                        Text(stringResource(R.string.close), fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}
