package com.example.score

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.score.ui.history.HistoryScreen
import com.example.score.ui.round.CreateRoundScreen
import com.example.score.ui.scoreboard.ScoreAnalysisScreen
import com.example.score.ui.scoreboard.ScoreboardScreen
import com.example.score.ui.scoring.ScoringScreen
import com.example.score.ui.scoring.ScoringViewModel
import com.example.score.ui.settings.SettingsScreen
import com.example.score.ui.theme.ScoreTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scoringViewModel: ScoringViewModel = viewModel()
            val themeMode by scoringViewModel.themeMode.collectAsState()

            ScoreTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ArcheryAppNavigation(scoringViewModel = scoringViewModel)
                }
            }
        }
    }
}

@Composable
fun ArcheryAppNavigation(
    scoringViewModel: ScoringViewModel = viewModel()
) {
    val navController = rememberNavController()
    val fontScale by scoringViewModel.fontScale.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        if (BuildConfig.DEBUG) {
            scoringViewModel.debugImportZipOnEmulator(context)
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
            density = androidx.compose.ui.platform.LocalDensity.current.density,
            fontScale = fontScale
        )
    ) {
        NavHost(
            navController = navController,
            startDestination = "history"
        ) {
            composable("history") {
                HistoryScreen(
                    viewModel = scoringViewModel,
                    onNewRoundClick = {
                        navController.navigate("create_round")
                    },
                    onRoundClick = { roundId ->
                        navController.navigate("scoreboard/$roundId")
                    },
                    onSettingsClick = {
                        navController.navigate("settings")
                    }
                )
            }

            composable("settings") {
                SettingsScreen(
                    viewModel = scoringViewModel,
                    onBackClick = {
                        navController.popBackStack()
                    }
                )
            }

            composable("create_round") {
                CreateRoundScreen(
                    viewModel = scoringViewModel,
                    onStartScoring = { sessionId, title, dateMillis, distance, targetType, arrows, ends, games, bowType, roundTitles ->
                        if (sessionId != null) {
                            scoringViewModel.updateTrainingSession(
                                sessionId = sessionId,
                                title = title,
                                dateMillis = dateMillis,
                                distance = distance,
                                targetType = targetType,
                                arrowsPerEnd = arrows,
                                totalEnds = ends,
                                gameCount = games,
                                bowType = bowType,
                                roundTitles = roundTitles,
                                onUpdated = { firstRoundId ->
                                    scoringViewModel.editingSession = null
                                    scoringViewModel.loadRound(firstRoundId) {
                                        navController.navigate("history") {
                                            popUpTo("history") { inclusive = true }
                                        }
                                    }
                                }
                            )
                        } else {
                            scoringViewModel.createTrainingSession(
                                title = title,
                                dateMillis = dateMillis,
                                distance = distance,
                                targetType = targetType,
                                arrowsPerEnd = arrows,
                                totalEnds = ends,
                                gameCount = games,
                                bowType = bowType,
                                roundTitles = roundTitles,
                                onCreated = { firstRoundId ->
                                    scoringViewModel.loadRound(firstRoundId) {
                                        navController.navigate("scoring") {
                                            popUpTo("history")
                                        }
                                    }
                                }
                            )
                        }
                    },
                    onBackClick = {
                        scoringViewModel.editingSession = null
                        navController.popBackStack()
                    }
                )
            }

            composable("scoring") {
                ScoringScreen(
                    viewModel = scoringViewModel,
                    onOpenScoreboard = {
                        val currentRoundId = scoringViewModel.roundWithEnds.value?.round?.id ?: 0L
                        navController.navigate("scoreboard/$currentRoundId") {
                            popUpTo("scoring") { inclusive = true }
                        }
                    }
                )
            }

            composable("scoreboard/{roundId}") { backStackEntry ->
                val roundId = backStackEntry.arguments?.getString("roundId")?.toLongOrNull() ?: 0L

                LaunchedEffect(roundId) {
                    if (roundId > 0L && roundId != scoringViewModel.roundWithEnds.value?.round?.id) {
                        scoringViewModel.loadRound(roundId)
                    }
                }

                ScoreboardScreen(
                    viewModel = scoringViewModel,
                    onOpenAnalysis = {
                        navController.navigate("analysis/$roundId")
                    },
                    onBackToHistory = {
                        navController.navigate("history") {
                            popUpTo("history") { inclusive = true }
                        }
                    },
                    onEditEnd = { endIdx ->
                        navController.navigate("scoring")
                    }
                )
            }

            composable("analysis/{roundId}") {
                ScoreAnalysisScreen(
                    viewModel = scoringViewModel,
                    onBackClick = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}
