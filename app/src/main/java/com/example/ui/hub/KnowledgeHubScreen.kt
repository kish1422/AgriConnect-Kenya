package com.example.ui.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.hub.KnowledgeCategory
import com.example.domain.hub.KnowledgeHubData
import com.example.ui.account.HonestNoticeBox
import com.example.ui.theme.DemoAmberText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeHubScreen(
    viewModel: KnowledgeHubViewModel,
    currentUserId: String?,
    defaultUserName: String,
    initialTab: Int = 0,
    liveModeEnabled: Boolean = false,
    onOpenSignIn: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    LaunchedEffect(currentUserId) {
        viewModel.attachUser(currentUserId)
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(KnowledgeCategory.ALL) }
    var guidePage by remember(searchQuery, selectedCategory) { mutableIntStateOf(1) }
    var escalationQuery by remember { mutableStateOf<String?>(null) }

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val myTickets by viewModel.myTickets.collectAsStateWithLifecycle()
    val ticketsError by viewModel.ticketsError.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    val filteredArticles = remember(searchQuery, selectedCategory) {
        KnowledgeHubData.articles.filter { a ->
            val catMatch = selectedCategory == KnowledgeCategory.ALL || a.category == selectedCategory
            val q = searchQuery.trim().lowercase()
            val textMatch = q.isEmpty() ||
                a.title.lowercase().contains(q) ||
                a.summary.lowercase().contains(q) ||
                a.keyPoints.any { it.lowercase().contains(q) }
            catMatch && textMatch
        }
    }
    val visibleArticles = remember(filteredArticles, guidePage) {
        KnowledgeHubData.paginate(filteredArticles, guidePage, pageSize = 4)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Knowledge Hub & Help") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("hub_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Guides") },
                        icon = { Icon(Icons.Rounded.MenuBook, contentDescription = null) },
                        modifier = Modifier.testTag("hub_tab_guides"),
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Ask AI") },
                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        modifier = Modifier.testTag("hub_tab_ai"),
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Support") },
                        icon = { Icon(Icons.Rounded.SupportAgent, contentDescription = null) },
                        modifier = Modifier.testTag("hub_tab_support"),
                    )
                }

                when (selectedTab) {
                    0 -> {
                        HonestNoticeBox(
                            text = "GENERAL FARMING GUIDES — Educational best practices only. For serious crop disease or chemical decisions, contact a certified county extension officer.",
                            isWarning = false,
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search farming guides") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("hub_search_input"),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KnowledgeCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.label) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                        if (visibleArticles.isEmpty()) {
                            HonestNoticeBox(text = "No guides match your search. Try another keyword or ask the AI Assistant.", isWarning = false)
                        } else {
                            visibleArticles.forEach { article ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "${article.category.label} • ${article.readTimeMinutes} min read",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = article.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = article.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        article.keyPoints.forEach { pt ->
                                            Text("• $pt", style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (!article.safetyNote.isNullOrBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "Safety: ${article.safetyNote}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DemoAmberText,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                            if (visibleArticles.size < filteredArticles.size) {
                                OutlinedButton(
                                    onClick = { guidePage++ },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hub_load_more_guides"),
                                ) {
                                    Text("Load more guides (${visibleArticles.size} of ${filteredArticles.size})")
                                }
                            }
                        }
                    }

                    1 -> FarmingAssistantSection(
                        messages = messages,
                        assistantState = assistantState,
                        onAskQuestion = viewModel::askAssistant,
                        onEscalateToOfficer = { q ->
                            escalationQuery = q
                            selectedTab = 2
                        },
                    )

                    2 -> SupportContactSection(
                        isSignedIn = currentUserId != null,
                        defaultName = defaultUserName,
                        prefillEscalationQuery = escalationQuery,
                        myTickets = myTickets,
                        ticketsError = ticketsError,
                        isBusy = isBusy,
                        feedback = feedback,
                        onDismissFeedback = viewModel::clearFeedback,
                        onSignInPrompt = onOpenSignIn,
                        onSubmitTicket = { ownerName, ownerRole, phone, county, category, subject, message, aiQuery, onClear ->
                            viewModel.submitSupportTicket(ownerName, ownerRole, phone, county, category, subject, message, aiQuery) {
                                escalationQuery = null
                                onClear()
                            }
                        },
                    )
                }
            }
        }
    }
}
