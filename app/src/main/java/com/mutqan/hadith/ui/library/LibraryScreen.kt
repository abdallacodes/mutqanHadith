package com.mutqan.hadith.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.mutqan.hadith.ui.common.MARGIN_SEPARATOR
import com.mutqan.hadith.ui.common.MarginNote
import com.mutqan.hadith.ui.common.MarginLine
import com.mutqan.hadith.ui.common.MarginItem
import com.mutqan.hadith.ui.common.RubricHeading
import com.mutqan.hadith.ui.common.RubricHeadingStyle
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mutqan.hadith.R
import com.mutqan.hadith.data.entity.CatalogGroupEntity
import com.mutqan.hadith.domain.model.CollectionAccent
import com.mutqan.hadith.domain.usecase.HadithProgress
import com.mutqan.hadith.domain.usecase.LibraryGroup
import com.mutqan.hadith.domain.usecase.LibraryHadith
import com.mutqan.hadith.domain.usecase.LibraryPage
import com.mutqan.hadith.domain.usecase.LibraryStatus
import com.mutqan.hadith.ui.collections.AddToCollectionHost
import com.mutqan.hadith.ui.collections.CollectButton
import com.mutqan.hadith.ui.collections.CollectionEditorSheet
import com.mutqan.hadith.ui.collections.CollectionsSection
import com.mutqan.hadith.ui.collections.CollectionsViewModel
import com.mutqan.hadith.ui.collections.LibraryCollections
import com.mutqan.hadith.ui.collections.LibrarySection
import com.mutqan.hadith.ui.collections.LibrarySectionChips
import com.mutqan.hadith.ui.common.HadithCard
import com.mutqan.hadith.ui.common.InfoChip
import com.mutqan.hadith.ui.common.TakhrijNote
import com.mutqan.hadith.ui.common.MasteryRing
import com.mutqan.hadith.ui.common.MutqanTopBar
import com.mutqan.hadith.ui.common.UiState
import com.mutqan.hadith.ui.common.UiStateHost
import com.mutqan.hadith.ui.common.contentWidth
import com.mutqan.hadith.ui.theme.MutqanTheme
import kotlin.math.roundToInt

@StringRes
fun HadithProgress.labelRes(): Int = when (this) {
    HadithProgress.NEW -> R.string.progress_new
    HadithProgress.LEARNING -> R.string.progress_learning
    HadithProgress.MASTERED -> R.string.progress_mastered
}

/** The title of a book or section in the language of the app; the Arabic one when the catalog has none in English. */
@Composable
fun CatalogGroupEntity.displayTitle(): String {
    val english = LocalConfiguration.current.locales[0].language == "en"
    return if (english && titleEn.isNotBlank()) titleEn else title
}

@Composable
fun LibraryRoute(
    viewModel: LibraryViewModel,
    onClose: (() -> Unit)?,
    onOpenHadith: (Long) -> Unit,
    /** Personal collections; a library given none shows only the books. */
    collectionsViewModel: CollectionsViewModel? = null,
    onOpenCollection: (Long) -> Unit = {},
    /** The library and the progress are being brought up to date, so the pull-down shows its spinner. */
    refreshing: Boolean = false,
    /** The user pulled the list down: sync the progress now. */
    onRefresh: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val newHadithsBook by viewModel.newHadithsBook.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val section by viewModel.section.collectAsStateWithLifecycle()
    var filing by rememberSaveable { mutableStateOf<Long?>(null) }
    var naming by rememberSaveable { mutableStateOf(false) }

    var collections: LibraryCollections? = null
    if (collectionsViewModel != null) {
        val list by collectionsViewModel.list.collectAsStateWithLifecycle()
        val collected by collectionsViewModel.collected.collectAsStateWithLifecycle()
        val editor by collectionsViewModel.editor.collectAsStateWithLifecycle()
        collections = LibraryCollections(
            state = list,
            collected = collected,
            onCollect = { filing = it },
            onNew = { naming = true },
            onOpen = onOpenCollection,
        )
        filing?.let { hadithId -> AddToCollectionHost(hadithId, collectionsViewModel, onDismiss = { filing = null }) }
        if (naming) {
            CollectionEditorSheet(
                editing = false,
                initialTitle = "",
                // The next tone after the ones in use, as in the sheet, so collections tell apart without being asked.
                initialAccent = ((list as? UiState.Success)?.data?.size ?: 0) % CollectionAccent.COUNT,
                editor = editor,
                onSave = { title, accent -> collectionsViewModel.create(title, accent) { naming = false } },
                onEdited = collectionsViewModel::clearEditor,
                onDismiss = { naming = false; collectionsViewModel.clearEditor() },
            )
        }
    }
    LibraryScreen(
        state = state,
        query = query,
        onQueryChange = viewModel::onQueryChange,
        onOpenGroup = viewModel::onOpenGroup,
        onUp = { viewModel.onUp() },
        onRetry = viewModel::retry,
        onClose = onClose,
        onOpenHadith = onOpenHadith,
        collections = collections,
        section = section,
        onSelectSection = viewModel::onSelectSection,
        refreshing = refreshing,
        onRefresh = onRefresh,
        newHadithsBook = newHadithsBook,
        onTakeNewFrom = viewModel::takeNewHadithsFrom,
    )
}

/**
 * The library: the books on a shelf, and a book or a section opened into its own sections and hadiths. A search stays
 * inside the group that is open. Back goes out of a search, then up one group, then leaves the library when it can.
 */
@Composable
fun LibraryScreen(
    state: UiState<LibraryPage>,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenGroup: (Long) -> Unit,
    /** One step back inside the library: out of a search, else up to the group above. */
    onUp: () -> Unit,
    onRetry: () -> Unit,
    /** Null when the library is a tab of its own, which has no page to go back to. */
    onClose: (() -> Unit)?,
    onOpenHadith: (Long) -> Unit,
    /** The user's collections, shown beside the books; null leaves the library as the books alone. */
    collections: LibraryCollections? = null,
    section: LibrarySection = LibrarySection.HADITHS,
    onSelectSection: (LibrarySection) -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    /** The book new hadiths are taken from; null for the first book of the shelf. */
    newHadithsBook: Long? = null,
    /** Makes the open book the one new hadiths are taken from; null hides the choice. */
    onTakeNewFrom: ((Long) -> Unit)? = null,
) {
    val open = (state as? UiState.Success)?.data?.open
    val inBooks = collections == null || section == LibrarySection.HADITHS
    // Inside a group, back is the library's own; at the shelf it is the caller's.
    BackHandler(enabled = inBooks && (open != null || query.isNotEmpty()), onBack = onUp)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MutqanTopBar(
                title = if (inBooks && open != null) open.displayTitle() else stringResource(R.string.library_title),
                onBack = if (inBooks && open != null) onUp else onClose,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.contentWidth().fillMaxSize()) {
                if (collections != null) LibrarySectionChips(section, collections.count, onSelectSection)
                if (collections != null && !inBooks) {
                    CollectionsSection(collections, Modifier.weight(1f).fillMaxWidth())
                } else {
                    // The shelf has no search: a search is always inside a book or a section.
                    if (open != null) SearchField(query, onQueryChange)
                    UiStateHost(state, onRetry, Modifier.weight(1f).fillMaxWidth()) { page ->
                        LibraryBody(page, onOpenGroup, onOpenHadith, collections, NewHadithsChoice(newHadithsBook, onTakeNewFrom))
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(stringResource(R.string.library_search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.library_search_clear))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    )
}

@Composable
private fun LibraryBody(
    page: LibraryPage,
    onOpenGroup: (Long) -> Unit,
    onOpenHadith: (Long) -> Unit,
    collections: LibraryCollections? = null,
    newFrom: NewHadithsChoice = NewHadithsChoice(null, null),
) {
    val atShelf = page.open == null
    // Each group keeps its own place in the list: a book opens at its top, and going back up finds the list where it
    // was left. A search's results open at their top.
    val places = remember { mutableMapOf<Long?, LazyListState>() }
    val searchPlace = remember(page.open?.id, page.searched) { LazyListState() }
    val place = if (page.isSearch) searchPlace else places.getOrPut(page.open?.id) { LazyListState() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = place,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        // Redesign: a list is lines on the page divided by hairlines, not a stack of cards.
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (page.hasHeader()) item(key = "header") { GroupHeader(page, newFrom) }
        if (page.groups.isNotEmpty()) {
            item(key = "groups-label") {
                SectionLabel(stringResource(if (atShelf) R.string.library_books_label else R.string.library_sections_label))
            }
            items(page.groups, key = { "group-${it.group.id}" }) { group ->
                GroupCard(group, onClick = { onOpenGroup(group.group.id) })
            }
        }
        when {
            atShelf -> Unit
            page.hadiths.isEmpty() && page.groups.isEmpty() -> item(key = "empty") { EmptyGroup(page) }
            else -> {
                if (page.hadiths.isNotEmpty() && page.groups.isNotEmpty()) {
                    item(key = "hadiths-label") { SectionLabel(stringResource(R.string.library_hadiths_label)) }
                }
                items(page.hadiths, key = { "hadith-${it.hadith.id}" }) { item ->
                    LibraryHadithCard(
                        item,
                        onClick = { onOpenHadith(item.hadith.id) },
                        trailing = collections?.let { c ->
                            { CollectButton(filed = item.hadith.id in c.collected, onClick = { c.onCollect(item.hadith.id) }) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    RubricHeading(text, Modifier.padding(top = 12.dp, bottom = 4.dp))
}

/**
 * What the open group is, above its contents: where it sits when it is a section of a section, and how far the user has
 * come through all of it, or how many hadiths the search matched.
 */
@Composable
private fun GroupHeader(page: LibraryPage, newFrom: NewHadithsChoice) {
    val above = page.trail.dropLast(1).map { it.displayTitle() }
    val book = page.open?.takeIf { it.parentId != null && !page.isSearch && newFrom.onTake != null }
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (above.isNotEmpty()) {
            Text(
                above.joinToString(" / "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (page.showsMatchCount()) {
            Text(
                pluralStringResource(R.plurals.hadith_count, page.hadiths.size, page.hadiths.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (page.showsProgress()) StatusChips(page.status, page.dueCount)
        if (book != null) NewHadithsRow(chosen = newFrom.isChosen(book, page), onTake = { newFrom.onTake?.invoke(book.id) })
    }
}

/** Which book new hadiths are taken from, and how to make it another. */
data class NewHadithsChoice(val bookId: Long?, val onTake: ((Long) -> Unit)?) {
    /** Whether [book] is the chosen one; with none chosen, the first book of the first collection is. */
    fun isChosen(book: CatalogGroupEntity, page: LibraryPage): Boolean =
        if (bookId != null) bookId == book.id else book.position == 1 && page.trail.firstOrNull()?.position == 1
}

@Composable
private fun NewHadithsRow(chosen: Boolean, onTake: () -> Unit) {
    if (chosen) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.library_new_comes_from_here),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    } else {
        OutlinedButton(onClick = onTake, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.library_new_from_here))
        }
    }
}

private fun LibraryPage.showsMatchCount() = isSearch && hadiths.isNotEmpty()

private fun LibraryPage.showsProgress() = !isSearch && status.total > 0

/** A group has something to say above its contents when it sits inside another, or has a count or a progress to show. */
private fun LibraryPage.hasHeader() = open != null && (trail.size > 1 || showsMatchCount() || showsProgress() || open?.parentId != null)

/** Redesign: where a group stands is one line of margin text; only "due" is in red ink. */
@Composable
private fun StatusChips(status: LibraryStatus, dueCount: Int) {
    val rubric = MutqanTheme.colors.rubric
    // A count of nothing says nothing: «قيد الحفظ: 0» on every row of an untouched shelf is noise (UI review P2-4).
    val parts = listOf(
        HadithProgress.NEW to status.unseen,
        HadithProgress.LEARNING to status.learning,
        HadithProgress.MASTERED to status.mastered,
    ).filter { (_, count) -> count > 0 }.map { (progress, count) ->
        stringResource(R.string.library_status_count, stringResource(progress.labelRes()), count)
    }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val due = if (dueCount > 0) stringResource(R.string.library_status_count, stringResource(R.string.badge_due), dueCount) else null
    MarginLine(parts.map { MarginItem(it, soft) } + listOfNotNull(due?.let { MarginItem(it, rubric, emphasis = true) }))
}

/** A book or a section on the list: its name, how much is in it and how far the user has come through all of it. */
@Composable
private fun GroupCard(group: LibraryGroup, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(
            Modifier.padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(group.group.displayTitle(), style = MaterialTheme.typography.titleLarge)
                // A collection without chains says so on the shelf (P0-3); the book new hadiths come from, and the
                // collection it is in, say that (P1-3).
                MarginNote(
                    listOfNotNull(
                        groupSize(group),
                        stringResource(R.string.text_only).takeIf { !group.group.hasChains && group.group.parentId == null },
                        stringResource(R.string.library_new_source_mark).takeIf { group.holdsNewHadiths },
                    ),
                )
                if (group.status.total > 0) StatusChips(group.status, group.dueCount)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MutqanTheme.colors.rubric)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** «42 hadiths», and «4 sections» too when it has any: the sections' own hadiths are among the count. */
@Composable
private fun groupSize(group: LibraryGroup): String {
    val hadiths = pluralStringResource(R.plurals.hadith_count, group.status.total, group.status.total)
    if (group.sectionCount == 0) return hadiths
    val sections = pluralStringResource(R.plurals.library_section_count, group.sectionCount, group.sectionCount)
    return stringResource(R.string.library_group_size, hadiths, sections)
}

/** A group with nothing to list: nothing is in it yet, or nothing in it matched the search. */
@Composable
private fun EmptyGroup(page: LibraryPage) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!page.isSearch) {
            Text(stringResource(R.string.library_group_empty), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        } else {
            Text(
                stringResource(R.string.library_no_results, page.searched.trim(), page.open?.displayTitle().orEmpty()),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.library_no_results_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * A hadith of the library or of a collection: its status (and «due» when it is), then its takhrij as a note. The recall
 * band is the reader's to show, labelled there; beside «Learning» on a list it read as a contradiction.
 */
@Composable
fun LibraryHadithCard(
    item: LibraryHadith,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Names the book on the card: for lists that can mix books, not inside a book, whose name is the screen's title. */
    showBook: Boolean = false,
    /** A control at the end of the header, e.g. the bookmark that files the hadith into a collection. */
    trailing: (@Composable () -> Unit)? = null,
) {
    val hadith = item.hadith
    HadithCard(
        number = hadith.hadithNumber,
        matn = hadith.matnWithTashkeel,
        modifier = modifier,
        onClick = onClick,
        title = hadith.sourceBook.takeIf { showBook && it.isNotBlank() },
        sahabi = hadith.sahabi,
        hadithId = hadith.id,
        trailing = trailing,
    ) {
        ProgressBadge(item.progress, item.metrics?.overallMastery)
        if (item.isDue) {
            // Redesign: "due" is said in red ink, not boxed.
            Text(stringResource(R.string.badge_due), style = MarginNoteStyle, fontWeight = FontWeight.Medium, color = MutqanTheme.colors.rubric)
        }
        if (hadith.takhrij.isNotBlank()) TakhrijNote(hadith.takhrij)
    }
}

/** Where the user stands with a hadith: New, Learning or Mastered, with the mastery ring once it is being learned. */
@Composable
fun ProgressBadge(progress: HadithProgress, mastery: Float?, modifier: Modifier = Modifier) {
    val colors = MutqanTheme.colors
    val color = when (progress) {
        HadithProgress.NEW -> MaterialTheme.colorScheme.outline
        HadithProgress.LEARNING -> colors.masteryMid
        HadithProgress.MASTERED -> colors.masteryHigh
    }
    // Redesign: a ring and margin text, no pill.
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (progress != HadithProgress.NEW) MasteryRing(progress = mastery ?: 0f, color = color, size = 16.dp, strokeWidth = 2.5.dp)
        // A status never breaks inside a word: the footer around it moves it to a new line instead.
        Text(
            stringResource(progress.labelRes()),
            style = MarginNoteStyle,
            fontWeight = FontWeight.Medium,
            color = if (progress == HadithProgress.NEW) MaterialTheme.colorScheme.onSurfaceVariant else color,
            maxLines = 1,
        )
        if (progress != HadithProgress.NEW && mastery != null) {
            Text(
                stringResource(R.string.mastery_percent, (mastery * 100).roundToInt()),
                style = MarginNoteStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
