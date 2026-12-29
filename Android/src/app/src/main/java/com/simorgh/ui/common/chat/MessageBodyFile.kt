package com.simorgh.ui.common.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MessageBodyFile(message: ChatMessageFile) {
    Row(
        modifier = Modifier
            .padding(8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val icon = if (isPdfMimeType(message.mimeType)) Icons.Rounded.PictureAsPdf else Icons.Rounded.Article
        val tint = if (isPdfMimeType(message.mimeType)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = tint
        )
        
        Column {
            Text(
                text = message.fileName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = fileTypeLabel(message.mimeType),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
    }
}

internal fun fileTypeLabel(mimeType: String): String {
    return if (isPdfMimeType(mimeType)) "PDF Document" else "Text Document"
}

internal fun isPdfMimeType(mimeType: String): Boolean {
    return mimeType == "application/pdf"
}
