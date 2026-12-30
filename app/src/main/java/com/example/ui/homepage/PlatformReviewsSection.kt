package com.example.ui.homepage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.ReviewDoc
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun PlatformReviewsSection(
    reviews: List<ReviewDoc>,
    isSignedIn: Boolean,
    defaultAuthorName: String = "",
    onSubmitReview: (authorName: String, authorRole: String, rating: Int, comment: String) -> Unit,
    onOpenSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformReviews = remember(reviews) { reviews.filter { it.type == "PLATFORM" } }
    var showForm by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf("BUYER") }
    var stars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag("platform_reviews_section"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Farmer & Buyer Reviews (${platformReviews.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Real experiences from Kenyan farmers and buyers on AgriConnect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = { if (isSignedIn) showForm = !showForm else onOpenSignIn() },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_review_form_button"),
                ) {
                    Text(if (!isSignedIn) "Sign in to Review" else if (showForm) "Close" else "Write Review")
                }
            }

            if (showForm && isSignedIn) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("BUYER" to "I'm a Buyer", "FARMER" to "I'm a Farmer").forEach { (key, label) ->
                                FilterChip(
                                    selected = role == key,
                                    onClick = { role = key },
                                    label = { Text(label) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            (1..5).forEach { s ->
                                TextButton(
                                    onClick = { stars = s },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        if (s <= stars) "★" else "☆",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (s <= stars) DemoAmberText else MaterialTheme.colorScheme.outline,
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = comment,
                            onValueChange = { comment = it },
                            label = { Text("Share your experience with AgriConnect") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("platform_review_input"),
                        )
                        Button(
                            enabled = comment.trim().length >= 5,
                            onClick = {
                                onSubmitReview(defaultAuthorName, role, stars, comment.trim())
                                comment = ""
                                stars = 5
                                showForm = false
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_platform_review_button"),
                        ) {
                            Text("Post Review")
                        }
                    }
                }
            }

            if (platformReviews.isEmpty()) {
                Text(
                    "No platform reviews yet. Be the first farmer or buyer to share your feedback!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                platformReviews.take(6).forEach { rev ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${rev.authorName} • ${rev.authorRole}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (rev.authorRole == "FARMER") FreshGreen else MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "★".repeat(rev.rating.coerceIn(1, 5)) + "☆".repeat((5 - rev.rating).coerceIn(0, 4)),
                                style = MaterialTheme.typography.labelLarge,
                                color = DemoAmberText,
                            )
                        }
                        Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
