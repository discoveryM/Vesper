package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.InteractiveQuizData
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder

/**
 * Interactive MCQ Quiz & Flashcard Renderer (zero decorative emojis):
 * - Clickable option cards highlighting green for correct and red for incorrect
 * - 1-line explanation per answered question
 * - Live score counter ("Score: X / N") + Flashcards mode toggle
 */
@Composable
fun InteractiveQuizCard(
  quiz: InteractiveQuizData,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  val selectedAnswers = remember(quiz) { mutableStateMapOf<String, Int>() }
  var isFlashcardMode by remember(quiz) { mutableStateOf(false) }
  var flashcardIndex by remember(quiz) { mutableIntStateOf(0) }
  var flashcardFlipped by remember(quiz) { mutableStateOf(false) }

  val correctCount =
    quiz.questions.count { q -> selectedAnswers[q.id] == q.correctIndex }

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.capsuleBorder)
        .testTag("interactive_quiz_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
      // Header Row: Title + Live Score Counter + Reset
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = quiz.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (!quiz.sourceCitation.isNullOrBlank()) {
            Text(
              text = "Source: ${quiz.sourceCitation}",
              style = MaterialTheme.typography.labelSmall,
              color = tokens.accentSilverBlue,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.focusedBorder)
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("quiz_live_score"),
          ) {
            Text(
              text = "Score: $correctCount / ${quiz.questions.size}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = tokens.accentSilverBlue,
            )
          }
          IconButton(
            onClick = {
              selectedAnswers.clear()
              flashcardIndex = 0
              flashcardFlipped = false
            },
            modifier = Modifier.size(36.dp).testTag("quiz_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.quiz_reset),
              tint = tokens.textSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      // Mode Toggle: Quiz MCQ vs Flashcards
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
          Modifier
            .clip(CircleShape)
            .background(tokens.canvasBackground)
            .hairlineBorder(CircleShape, tokens.hairlineBorder)
            .padding(4.dp),
      ) {
        QuizTabPill(
          label = stringResource(R.string.quiz_tab_mcq),
          selected = !isFlashcardMode,
          testTag = "quiz_mode_mcq",
          onClick = { isFlashcardMode = false },
        )
        QuizTabPill(
          label = stringResource(R.string.quiz_tab_flashcards),
          selected = isFlashcardMode,
          testTag = "quiz_mode_flashcards",
          onClick = { isFlashcardMode = true },
        )
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      if (isFlashcardMode) {
        val currentQ = quiz.questions.getOrNull(flashcardIndex)
        if (currentQ != null) {
          val flashShape = RoundedCornerShape(16.dp)
          Surface(
            color = tokens.canvasBackground.copy(alpha = 0.8f),
            shape = flashShape,
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(flashShape)
                .hairlineBorder(flashShape, if (flashcardFlipped) tokens.statusGreen else tokens.capsuleBorder)
                .clickable(role = Role.Button) { flashcardFlipped = !flashcardFlipped }
                .padding(18.dp)
                .testTag("quiz_flashcard_surface"),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text =
                  if (flashcardFlipped) "ANSWER (${flashcardIndex + 1}/${quiz.questions.size})"
                  else "CARD ${flashcardIndex + 1} OF ${quiz.questions.size} • TAP TO FLIP",
                style = MaterialTheme.typography.labelSmall,
                color = if (flashcardFlipped) tokens.statusGreen else tokens.accentSilverBlue,
              )
              Text(
                text =
                  if (flashcardFlipped) currentQ.options.getOrElse(currentQ.correctIndex) { "" }
                  else currentQ.question,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = tokens.textPrimary,
              )
              if (flashcardFlipped) {
                Text(
                  text = currentQ.explanation,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                )
              }
            }
          }

          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            QuizTabPill(
              label = stringResource(R.string.quiz_prev_card),
              selected = false,
              testTag = "quiz_flashcard_prev",
              onClick = {
                flashcardIndex = if (flashcardIndex > 0) flashcardIndex - 1 else quiz.questions.lastIndex
                flashcardFlipped = false
              },
            )
            QuizTabPill(
              label = stringResource(R.string.quiz_next_card),
              selected = true,
              testTag = "quiz_flashcard_next",
              onClick = {
                flashcardIndex = (flashcardIndex + 1) % quiz.questions.size
                flashcardFlipped = false
              },
            )
          }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
          quiz.questions.forEachIndexed { qIdx, q ->
            val selectedOpt = selectedAnswers[q.id]
            val isAnswered = selectedOpt != null

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "${qIdx + 1}. ${q.question}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = tokens.textPrimary,
              )

              q.options.forEachIndexed { optIdx, optionText ->
                val isCorrectOption = optIdx == q.correctIndex
                val isPickedOption = selectedOpt == optIdx

                val borderColor =
                  when {
                    !isAnswered -> tokens.hairlineBorder
                    isCorrectOption -> tokens.statusGreen
                    isPickedOption -> Color(0xFFEF4444)
                    else -> tokens.hairlineBorder.copy(alpha = 0.45f)
                  }

                val bgColor =
                  when {
                    !isAnswered -> tokens.canvasBackground.copy(alpha = 0.65f)
                    isCorrectOption -> tokens.statusGreen.copy(alpha = 0.14f)
                    isPickedOption -> Color(0xFFEF4444).copy(alpha = 0.14f)
                    else -> tokens.canvasBackground.copy(alpha = 0.4f)
                  }

                val optShape = RoundedCornerShape(12.dp)
                val letter = ('A' + optIdx)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .minimumInteractiveComponentSize()
                      .clip(optShape)
                      .background(bgColor)
                      .hairlineBorder(optShape, borderColor, width = if (isAnswered && (isCorrectOption || isPickedOption)) 1.5.dp else 1.dp)
                      .clickable(enabled = !isAnswered, role = Role.Button) {
                        selectedAnswers[q.id] = optIdx
                      }
                      .padding(horizontal = 12.dp, vertical = 10.dp)
                      .testTag("quiz_q${qIdx}_opt${optIdx}"),
                ) {
                  Text(
                    text = "$letter.",
                    style = MaterialTheme.typography.labelMedium,
                    color =
                      when {
                        isAnswered && isCorrectOption -> tokens.statusGreen
                        isAnswered && isPickedOption -> Color(0xFFEF4444)
                        else -> tokens.accentSilverBlue
                      },
                  )
                  Text(
                    text = optionText,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f),
                  )
                  if (isAnswered && isCorrectOption) {
                    Icon(
                      imageVector = Icons.Outlined.CheckCircle,
                      contentDescription = "Correct",
                      tint = tokens.statusGreen,
                      modifier = Modifier.size(16.dp),
                    )
                  } else if (isAnswered && isPickedOption) {
                    Icon(
                      imageVector = Icons.Outlined.Close,
                      contentDescription = "Incorrect",
                      tint = Color(0xFFEF4444),
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }

              AnimatedVisibility(visible = isAnswered) {
                Text(
                  text = q.explanation,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (selectedOpt == q.correctIndex) tokens.statusGreen
                    else tokens.textSecondary,
                  modifier = Modifier.padding(horizontal = 4.dp),
                )
              }
            }

            if (qIdx < quiz.questions.lastIndex) {
              Spacer(modifier = Modifier.height(2.dp))
              HorizontalDivider(color = tokens.hairlineBorder.copy(alpha = 0.5f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuizTabPill(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(if (selected) tokens.userBubble else tokens.canvasBackground)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .testTag(testTag),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) tokens.accentSilverBlue else tokens.textSecondary,
    )
  }
}
