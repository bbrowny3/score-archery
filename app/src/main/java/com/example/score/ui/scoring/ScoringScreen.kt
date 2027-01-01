package com.example.score.ui.scoring

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.score.data.Round
import com.example.score.data.Shot
import com.example.score.data.TargetType
import com.example.score.ui.components.KeypadInput
import com.example.score.ui.components.TargetCanvas
import com.example.score.ui.components.getShotBadgeColor
import com.example.score.ui.components.getShotBadgeTextColor
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoringScreen(
    viewModel: ScoringViewModel,
    onOpenScoreboard: () -> Unit
) {
    val roundWithEnds by viewModel.roundWithEnds.collectAsState()
    val currentEndIndex by viewModel.currentEndIndex.collectAsState()
    val inputMode by viewModel.inputMode.collectAsState()
    val editingShotId by viewModel.editingShotId.collectAsState()
    val sessionRounds by viewModel.sessionRounds.collectAsState()
    val currentGameIndex by viewModel.currentGameIndex.collectAsState()
    val loupeMagnification by viewModel.loupeMagnification.collectAsState()

    val roundData = roundWithEnds?.round
    val currentRound = roundData ?: Round(sessionId = 0)
    val ends = roundWithEnds?.endsWithShots?.sortedBy { it.end.endNumber } ?: emptyList()
    val currentEndWithShots = ends.getOrNull(currentEndIndex)

    val totalGames = sessionRounds.size.coerceAtLeast(1)
    val isLastGame = (currentGameIndex >= totalGames - 1)
    val totalEnds = roundData?.totalEnds ?: 6
    val isLastEnd = (currentEndIndex >= totalEnds - 1)
    val arrowsPerEnd = roundData?.arrowsPerEnd ?: 6

    // Ensure shot numbers are strictly sequential 1, 2, 3... corresponding to their score sheet positions
    val currentShots = currentEndWithShots?.shots
        ?.sortedBy { it.shotNumber }
        ?.mapIndexed { index, shot -> shot.copy(shotNumber = index + 1) }
        ?: emptyList()

    // Calculate total scores using getScoreValue
    val allShots = ends.flatMap { it.shots }
    val totalScore = allShots.sumOf { it.getScoreValue(currentRound) }
    val totalShotsCount = allShots.size
    val averageScore = if (totalShotsCount > 0) totalScore.toFloat() / totalShotsCount else 0f
    val currentEndTotal = currentShots.sumOf { it.getScoreValue(currentRound) }

    val gameTitle = if (totalGames > 1) "${currentRound.roundTitle} (${currentRound.gameNumber}/$totalGames)" else ""
    val headerTitle = listOfNotNull(
        roundData?.distance ?: "70m",
        if (gameTitle.isNotEmpty()) gameTitle else null,
        "エンド ${currentEndIndex + 1} / $totalEnds"
    ).joinToString(" - ")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = headerTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                },
                actions = {
                    TextButton(onClick = onOpenScoreboard) {
                        Text(
                            text = "スコアカードに戻る",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Summary Header Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("エンド合計", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("$currentEndTotal 点", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("累計スコア", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("$totalScore 点", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("平均", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(String.format(Locale.JAPAN, "%.2f", averageScore), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Current End Shot Badges Card (Badges on top, Toggle & Delete at Bottom-Right)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Row 1: Raw Score Shot Badges centered across full width
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 1..arrowsPerEnd) {
                            val shot = currentShots.getOrNull(i - 1)
                            val isSelected = (shot?.id == editingShotId)
                            ShotBadge(
                                shot = shot,
                                round = currentRound,
                                targetType = roundData?.targetType ?: TargetType.WA_10_RING,
                                isSelected = isSelected,
                                onClick = {
                                    if (shot != null) {
                                        viewModel.selectShotToEdit(shot.id)
                                    }
                                }
                            )
                            if (i < arrowsPerEnd) Spacer(modifier = Modifier.width(6.dp))
                        }
                    }

                    // Row 2: Bottom-Right Controls (Input Mode Toggle & Delete Icon)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.toggleInputMode() },
                                modifier = Modifier.height(28.dp),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (inputMode == InputMode.TARGET_CANVAS) "テンキー" else "的画面",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            IconButton(
                                onClick = { viewModel.deleteLastShot() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Text("⌫", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Input View Area (Canvas vs Keypad)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (inputMode == InputMode.TARGET_CANVAS) {
                    TargetCanvas(
                        targetType = roundData?.targetType ?: TargetType.WA_10_RING,
                        arrowsPerEnd = arrowsPerEnd,
                        bowType = roundData?.bowType ?: "RC",
                        distance = roundData?.distance ?: "70m",
                        shots = currentShots,
                        loupeMagnification = loupeMagnification,
                        onShotAdded = { scoringRing, xRatio, yRatio ->
                            viewModel.addShot(scoringRing, xRatio, yRatio)
                        }
                    )
                } else {
                    KeypadInput(
                        targetType = roundData?.targetType ?: TargetType.WA_10_RING,
                        bowType = roundData?.bowType ?: "RC",
                        distance = roundData?.distance ?: "70m",
                        onScoreSelected = { scoringRing ->
                            viewModel.addShot(scoringRing)
                        },
                        onDeleteLastShot = {
                            viewModel.deleteLastShot()
                        }
                    )
                }
            }

            // Bottom Controls (Previous End / Next End / Next Round)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val prevButtonText = if (currentEndIndex == 0 && currentGameIndex > 0) "前ラウンドへ" else "前へ"
                OutlinedButton(
                    onClick = { viewModel.previousEnd() },
                    enabled = (currentEndIndex > 0 || currentGameIndex > 0)
                ) {
                    Text(prevButtonText)
                }

                Text(
                    text = "${currentEndIndex + 1} / $totalEnds エンド",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                Button(
                    onClick = {
                        if (!isLastEnd) {
                            viewModel.nextEnd()
                        } else if (!isLastGame) {
                            viewModel.nextGame()
                        } else {
                            onOpenScoreboard()
                        }
                    }
                ) {
                    val nextButtonText = when {
                        !isLastEnd -> "次へ"
                        !isLastGame -> "次ラウンドへ"
                        else -> "結果を見る"
                    }
                    Text(nextButtonText)
                }
            }
        }
    }
}

@Composable
private fun ShotBadge(
    shot: Shot?,
    round: Round,
    targetType: TargetType,
    isSelected: Boolean = false,
    onClick: () -> Unit = {}
) {
    val fontScale = LocalDensity.current.fontScale
    val badgeSize = (38 * fontScale).dp

    val scoreText = shot?.getScoreText(round) ?: "-"
    val bgColor = getShotBadgeColor(targetType, scoreText)
    val textColor = getShotBadgeTextColor(targetType, scoreText)

    Surface(
        modifier = Modifier
            .size(badgeSize)
            .then(
                if (isSelected) Modifier.border(2.dp, Color.Magenta, CircleShape) else Modifier
            )
            .clickable(enabled = (shot != null), onClick = onClick),
        shape = CircleShape,
        color = bgColor,
        shadowElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = scoreText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}
