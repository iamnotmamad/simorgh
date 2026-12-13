package com.simorgh

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.simorgh.ui.home.AutoRatingPrompt
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.navigation.SimorghNavHost

/** Top level composable representing the main screen of the application. */
@Composable
fun SimorghApp(
  navController: NavHostController = rememberNavController(),
  modelManagerViewModel: ModelManagerViewModel,
) {
  val context = LocalContext.current
  AutoRatingPrompt(context = context)
  SimorghNavHost(navController = navController, modelManagerViewModel = modelManagerViewModel)
}
