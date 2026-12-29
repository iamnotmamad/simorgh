package com.simorgh.ui.modelmanager

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.simorgh.proto.ImportedModel
import com.simorgh.ui.common.modelitem.ModelItem
import com.simorgh.ui.common.tos.TosViewModel

private val SimorghOrange = Color(0xFFFF6D00)


internal fun getLocalizedTag(tag: String, isRtl: Boolean): String {
    if (!isRtl) {
        return tag.replace("_", " ")
            .split(" ")
            .joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
    }
    return when (tag.lowercase()) {
        "lightweight" -> "سبک"
        "heavyweight" -> "سنگین"
        "coding" -> "کدنویسی"
        "multilingual" -> "چند زبانه"
        "translation" -> "ترجمه"
        "vision" -> "بینایی"
        "audio" -> "شنوایی"
        "tool_use" -> "ابزار محور"
        else -> tag
    }
}

fun getTagPastelColor(tag: String): Color {
    val t = tag.lowercase()
    return when {
        t.contains("lightweight") || t.contains("سبک") -> Color(0xFFE3F2FD)
        t.contains("heavyweight") || t.contains("سنگین") -> Color(0xFFF3E5F5)
        t.contains("coding") || t.contains("کدنویسی") -> Color(0xFFE8F5E9)
        t.contains("multilingual") || t.contains("چند زبانه") -> Color(0xFFFFF3E0)
        t.contains("vision") || t.contains("بینایی") -> Color(0xFFE0F2F1)
        t.contains("audio") || t.contains("شنوایی") -> Color(0xFFFCE4EC)
        t.contains("translation") || t.contains("ترجمه") -> Color(0xFFFFFDE7)
        t.contains("tool_use") || t.contains("ابزار محور") -> Color(0xFFEFEBE9)
        else -> Color(0xFFF5F5F5)
    }
}

internal fun getLocalizedSortOrder(order: String, isRtl: Boolean): String {
    if (!isRtl) return order
    return when (order) {
        "Default" -> "پیش‌فرض"
        "A-Z" -> "الفبا (صعودی)"
        "Z-A" -> "الفبا (نزولی)"
        "Size" -> "حجم فایل"
        else -> order
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalModelManager(
  viewModel: ModelManagerViewModel,
  navigateUp: () -> Unit,
  onModelSelected: (Task, Model) -> Unit,
  onBenchmarkClicked: (Model) -> Unit,
  modifier: Modifier = Modifier,
  tosViewModel: TosViewModel? = null,
  initialTab: Int = 0,
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsState()
  var searchQuery by remember { mutableStateOf("") }
  var sortOrder by remember { mutableStateOf("Default") }
  var currentTab by remember { mutableIntStateOf(initialTab) }
  val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
  
  val allModels = remember(uiState.tasks, uiState.modelImportingUpdateTrigger) { viewModel.getAllModels() }
  
  val downloadedModels = remember(allModels, uiState.modelDownloadStatus, uiState.modelImportingUpdateTrigger) {
      allModels.filter { model ->
          uiState.modelDownloadStatus[model.name]?.status == com.simorgh.data.ModelDownloadStatusType.SUCCEEDED
      }
  }

  var showSortMenu by remember { mutableStateOf(false) }
  var showFilterPopup by remember { mutableStateOf(false) }
  var selectedTags by remember { mutableStateOf(setOf<String>()) }

  val displayModels = remember(allModels, downloadedModels, searchQuery, currentTab, sortOrder, selectedTags, uiState.modelImportingUpdateTrigger) {
      val baseList = if (currentTab == 0) downloadedModels else allModels
      // Trim like every other search in the app (skills, MCP, featured skills,
      // chat history, logs): a pasted " gemma " or a stray leading space
      // matched nothing here and showed the empty state for existing models.
      val trimmedQuery = searchQuery.trim()
      baseList.filter { model ->
          val matchesQuery = model.displayName.contains(trimmedQuery, ignoreCase = true) || model.name.contains(trimmedQuery, ignoreCase = true)
          val matchesTags = selectedTags.isEmpty() || model.tags.any { it in selectedTags }
          val isImported = model.imported
          val matchesTab = if (currentTab == 1) !isImported else true
          matchesQuery && matchesTags && matchesTab
      }.let { filtered ->
          when (sortOrder) {
              "A-Z" -> filtered.sortedBy { it.displayName.ifEmpty { it.name } }
              "Z-A" -> filtered.sortedByDescending { it.displayName.ifEmpty { it.name } }
              "Size" -> filtered.sortedByDescending { it.sizeInBytes }
              else -> filtered.sortedWith(compareByDescending<Model> { uiState.modelDownloadStatus[it.name]?.status == com.simorgh.data.ModelDownloadStatusType.SUCCEEDED }
                  .thenBy { it.displayName.ifEmpty { it.name } }
              )
          }
      }
  }

  var showImportMenu by remember { mutableStateOf(false) }
  var showHuggingFaceUrlDialog by remember { mutableStateOf(false) }
  
  LaunchedEffect(currentTab) {
      showImportMenu = false
  }
  var showImportDialog by remember { mutableStateOf(false) }
  var showImportingDialog by remember { mutableStateOf(false) }
  var importUri by remember { mutableStateOf<Uri?>(null) }
  var importedModelInfo by remember { mutableStateOf<ImportedModel?>(null) }
  
  val localFileLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      val fileName = getFileNameFromUri(context, uri) ?: ""
      if (fileName.lowercase().endsWith(".litertlm") || fileName.lowercase().endsWith(".task")) {
        importUri = uri
        showImportDialog = true
      } else {
        android.widget.Toast.makeText(context, if(isRtl) "لطفاً یک فایل با پسوند .litertlm یا .task انتخاب کنید" else "Please select a .litertlm or .task file", android.widget.Toast.LENGTH_LONG).show()
      }
    }
  }

  BackHandler { navigateUp() }

  Scaffold(
    modifier = modifier.background(MaterialTheme.colorScheme.background),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      Column(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
        CenterAlignedTopAppBar(
          colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
          ),
          title = {
            Text(if (currentTab == 0) (if(isRtl) "مدل‌های من" else "My Models") else (if(isRtl) "فروشگاه مدل" else "Model Store"), fontWeight = FontWeight.Black)
          },
          navigationIcon = {
            IconButton(onClick = { navigateUp() }) {
              Icon(if(isRtl) Icons.Rounded.ArrowForward else Icons.Rounded.ArrowBack, null)
            }
          }
        )
        SearchBar(
            query = searchQuery, 
            onQueryChange = { searchQuery = it },
            onSortClicked = { showSortMenu = true },
            onFilterClicked = { showFilterPopup = true },
            isRtl = isRtl,
            sortMenu = {
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
                    modifier = Modifier.width(200.dp)
                ) {
                    listOf("Default", "A-Z", "Z-A", "Size").forEachIndexed { index, order ->
                        DropdownMenuItem(
                            text = { 
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                                    val icon = when(order) {
                                        "A-Z" -> Icons.Rounded.SortByAlpha
                                        "Z-A" -> Icons.Rounded.SortByAlpha
                                        "Size" -> Icons.Rounded.Storage
                                        else -> Icons.Rounded.Sort
                                    }
                                    Icon(icon, null, modifier = Modifier.size(20.dp).align(Alignment.CenterVertically), tint = if (sortOrder == order) SimorghOrange else MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        getLocalizedSortOrder(order, isRtl), 
                                        fontWeight = if (sortOrder == order) FontWeight.ExtraBold else FontWeight.Bold,
                                        color = if (sortOrder == order) SimorghOrange else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            onClick = {
                                sortOrder = order
                                showSortMenu = false
                            }
                        )
                        if (index < 3) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = getCartoonOutlineColor().copy(alpha = 0.1f))
                        }
                    }
                }
            }
        )
        
        TabRow(
            selectedTabIndex = currentTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = SimorghOrange,
            divider = {},
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[currentTab]),
                    color = SimorghOrange
                )
            }
        ) {
            Tab(selected = currentTab == 0, onClick = { currentTab = 0 }) {
                Text(if(isRtl) "دانلود شده" else "Downloaded", modifier = Modifier.padding(16.dp), fontWeight = FontWeight.Bold)
            }
            Tab(selected = currentTab == 1, onClick = { currentTab = 1 }) {
                Text(if(isRtl) "فروشگاه" else "Store", modifier = Modifier.padding(16.dp), fontWeight = FontWeight.Bold)
            }
        }
      }
    },
    floatingActionButton = {
      AnimatedVisibility(
        visible = currentTab == 0,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut()
      ) {
        FloatingActionButton(
          onClick = { showImportMenu = !showImportMenu },
          containerColor = SimorghOrange,
          contentColor = Color.White,
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier
            .navigationBarsPadding()
            .border(1.5.dp, getCartoonOutlineColor(), RoundedCornerShape(20.dp))
        ) {
          Icon(if (showImportMenu) Icons.Rounded.Close else Icons.Rounded.Add, null)
        }
      }
    }
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
        if (displayModels.isEmpty()) {
            EmptyState(currentTab, isRtl) { currentTab = 1 }
        } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(16.dp),
              contentPadding = PaddingValues(top = 16.dp, bottom = innerPadding.calculateBottomPadding() + 80.dp)
            ) {
              items(displayModels, key = { "${it.imported}:${it.name}" }) { model ->
                val task = uiState.tasks.find { t -> t.models.any { m -> m.name == model.name } }
                ModelItem(
                  model = model,
                  task = task,
                  modelManagerViewModel = viewModel,
                  onModelClicked = {
                    if (task != null) onModelSelected(task, model)
                  },
                  onBenchmarkClicked = { onBenchmarkClicked(model) },
                  showBenchmarkButton = true,
                  downloadStatus = uiState.modelDownloadStatus[model.name],
                  tosViewModel = tosViewModel,
                  defaultExpanded = true
                )
              }
            }
        }

        if (showImportMenu) {
            Box(modifier = Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showImportMenu = false })
            Column(
                modifier = Modifier
                  .align(Alignment.BottomEnd)
                  .navigationBarsPadding()
                  .padding(bottom = 128.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.End
            ) {
                AnimatedVisibility(visible = showImportMenu, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.End) {
                        ImportOptionItem(if(isRtl) "دانلود مدل جدید" else "Download New Model", Icons.Rounded.CloudDownload, onClick = { currentTab = 1; showImportMenu = false })
                        ImportOptionItem(if(isRtl) "وارد کردن از Hugging Face" else "Import from Hugging Face", Icons.Rounded.Link, onClick = { 
                          showHuggingFaceUrlDialog = true
                          showImportMenu = false 
                        })
                        ImportOptionItem(if(isRtl) "وارد کردن فایل محلی" else "Import Local File", Icons.Rounded.FileOpen, onClick = { 
                          localFileLauncher.launch(arrayOf("application/octet-stream"))
                          showImportMenu = false 
                        })
                    }
                }
            }
        }

        if (showFilterPopup) {
            val availableTags = remember(allModels) { allModels.flatMap { it.tags }.distinct().sorted() }
            FiltersPopup(
                onDismiss = { showFilterPopup = false },
                availableTags = availableTags,
                selectedTags = selectedTags,
                onTagToggle = { tag ->
                    selectedTags = if (selectedTags.contains(tag)) selectedTags - tag else selectedTags + tag
                },
                isRtl = isRtl
            )
        }
        
        if (showHuggingFaceUrlDialog) {
            var url by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showHuggingFaceUrlDialog = false },
                title = { Text(if(isRtl) "وارد کردن از Hugging Face" else "Import from Hugging Face", fontWeight = FontWeight.Black) },
                text = {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SimorghOrange)
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            // Validate like the local-file picker does: any
                            // non-empty text used to be accepted, so a typo
                            // without a scheme (or a repo page URL) opened
                            // the import dialog for a nameless/non-model
                            // file and only failed much later, if at all.
                            val parsed = Uri.parse(url.trim())
                            val fileName = parsed.lastPathSegment ?: ""
                            val isModelUrl =
                                (parsed.scheme == "http" || parsed.scheme == "https") &&
                                    !parsed.host.isNullOrEmpty() &&
                                    (fileName.lowercase().endsWith(".litertlm") ||
                                        fileName.lowercase().endsWith(".task"))
                            if (isModelUrl) {
                                importUri = parsed
                                showImportDialog = true
                                showHuggingFaceUrlDialog = false
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    if (isRtl) "لطفاً یک لینک مستقیم http(s) به فایل .litertlm یا .task وارد کنید"
                                    else "Please enter a direct http(s) link to a .litertlm or .task file",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if(isRtl) "ادامه" else "Continue")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showHuggingFaceUrlDialog = false }) {
                        Text(if(isRtl) "انصراف" else "Cancel")
                    }
                },
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.border(1.5.dp, getCartoonOutlineColor(), RoundedCornerShape(28.dp))
            )
        }
        
        val currentUri = importUri
        if (showImportDialog && currentUri != null) {
            ModelImportDialog(
                uri = currentUri,
                onDismiss = { showImportDialog = false },
                onDone = { model ->
                    importedModelInfo = model
                    showImportDialog = false
                    showImportingDialog = true
                }
            )
        }
        
        val currentImportInfo = importedModelInfo
        if (showImportingDialog && currentUri != null && currentImportInfo != null) {
            ModelImportingDialog(
                uri = currentUri,
                info = currentImportInfo,
                onDismiss = { showImportingDialog = false },
                onDone = { model ->
                    showImportingDialog = false
                    viewModel.addImportedLlmModel(model)
                }
            )
        }
    }
  }
}

@Composable
fun FiltersPopup(
    onDismiss: () -> Unit,
    availableTags: List<String>,
    selectedTags: Set<String>,
    onTagToggle: (String) -> Unit,
    isRtl: Boolean
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if(isRtl) "تایید" else "OK", color = SimorghOrange, fontWeight = FontWeight.Bold)
            }
        },
        title = {
            Text(if(isRtl) "فیلترها" else "Filters", fontWeight = FontWeight.Black)
        },
        modifier = Modifier.border(1.5.dp, getCartoonOutlineColor(), RoundedCornerShape(28.dp)),
        text = {
            Column {
                Text(if(isRtl) "تگ‌ها" else "Tags", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableTags.forEach { tag ->
                        val isSelected = selectedTags.contains(tag)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onTagToggle(tag) },
                            label = { Text(getLocalizedTag(tag, isRtl), fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SimorghOrange.copy(alpha = 0.2f),
                                selectedLabelColor = SimorghOrange,
                                selectedLeadingIconColor = SimorghOrange
                            ),
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            shape = RoundedCornerShape(12.dp),
                            border = FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected, borderColor = getCartoonOutlineColor(), selectedBorderColor = SimorghOrange, borderWidth = 1.dp, selectedBorderWidth = 2.dp)
                        )
                    }
                }
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
fun EmptyState(currentTab: Int, isRtl: Boolean, onGoToStore: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (currentTab == 0) (if(isRtl) "هنوز مدلی دانلود نکرده‌اید" else "No models downloaded yet") else (if(isRtl) "مدلی یافت نشد" else "No models found"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (currentTab == 0) {
            Button(onClick = onGoToStore, modifier = Modifier.padding(top = 16.dp)) {
                Text(if(isRtl) "مشاهده فروشگاه" else "View Store")
            }
        }
    }
}

@Composable
fun ImportOptionItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.2.dp, getCartoonOutlineColor(), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp))
        Icon(icon, null, tint = SimorghOrange)
    }
}

@Composable
fun SearchBar(
    query: String, 
    onQueryChange: (String) -> Unit,
    onSortClicked: () -> Unit,
    onFilterClicked: () -> Unit,
    isRtl: Boolean,
    sortMenu: @Composable () -> Unit = {}
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      modifier = Modifier.weight(1f),
      placeholder = { Text(if (isRtl) "جست و جوی مدل ..." else "Search model...") },
      leadingIcon = { Icon(Icons.Rounded.Search, null) },
      shape = RoundedCornerShape(20.dp),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SimorghOrange,
        unfocusedBorderColor = getCartoonOutlineColor()
      )
    )
    
    Spacer(modifier = Modifier.width(8.dp))
    
    Box {
        IconButton(
            onClick = onSortClicked,
            modifier = Modifier
                .size(48.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .border(1.2.dp, getCartoonOutlineColor(), RoundedCornerShape(16.dp))
        ) {
            Icon(Icons.Rounded.Sort, null, tint = SimorghOrange)
        }
        sortMenu()
    }

    Spacer(modifier = Modifier.width(8.dp))

    IconButton(
        onClick = onFilterClicked,
        modifier = Modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.2.dp, getCartoonOutlineColor(), RoundedCornerShape(16.dp))
    ) {
        Icon(Icons.Rounded.MoreVert, null, tint = SimorghOrange)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRow(horizontalArrangement: Arrangement.Horizontal, verticalArrangement: Arrangement.Vertical, modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier = modifier, horizontalArrangement = horizontalArrangement, verticalArrangement = verticalArrangement) {
        content()
    }
}

private fun getFileNameFromUri(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        // query() can throw when the grant was revoked or the provider died;
        // fall through to the path-based name instead of crashing (the caller
        // has no try/catch).
        val cursor =
            try {
                context.contentResolver.query(uri, null, null, null, null)
            } catch (e: Exception) {
                null
            }
        try {
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}
