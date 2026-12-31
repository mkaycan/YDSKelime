package com.ydskelime.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.TranslationViewMode
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.data.sync.SyncUiState
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.SessionMode
import com.ydskelime.app.domain.WordKeys
import com.ydskelime.app.domain.WordType
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.reminder.Reminders
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.LocalAnimationsOn
import com.ydskelime.app.ui.theme.enterScreen
import com.ydskelime.app.ui.theme.exitScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

object Routes {
    const val HOME = "home"
    const val WORDS_HUB = "wordsHub"
    const val PROFILE_HUB = "profileHub"
    const val SESSION = "session/{kind}?limit={limit}&study={study}&type={type}&group={group}"
    const val REVIEW_HUB = "reviewHub"
    const val REVIEW = "review/{tab}"
    const val EXAMS_HUB = "examsHub"
    const val YDS_EXAM = "ydsExam/{size}?recycle={recycle}&replay={replay}&resume={resume}"
    const val YDS_REVIEW = "ydsReview/{examId}"
    const val BY_TYPE = "byType"
    const val WORD = "word/{id}"
    const val GENERAL = "general"
    const val TYPING = "typing"
    const val SENTENCE_COMPLETION = "sentenceCompletion"
    const val WORD_FORM = "wordForm?id={id}"
    const val MY_STUDIES = "myStudies"
    const val CREATE_STUDY = "createStudy"
    const val FIND = "find"
    const val REMINDER_QUESTION = "reminderQuestion"
    const val GRAMMAR = "grammar"
    const val GRAMMAR_DETAIL = "grammar/{id}"
    const val GRAMMAR_QUIZ = "grammarQuiz/{category}?topicId={topicId}"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val AUTH = "auth"

    fun session(
        kind: QuizKind,
        limit: Int? = null,
        study: Long? = null,
        type: WordType? = null,
        group: Int? = null,
    ) = "session/${kind.name}?limit=${limit ?: -1}&study=${study ?: -1L}&type=${type?.code.orEmpty()}&group=${group ?: -1}"
    fun review(tab: ReviewTab) = "review/${tab.name}"
    fun ydsExam(size: YdsExamSize, recycle: Boolean = false, replayExamId: Long? = null, resume: Boolean = false) =
        "ydsExam/${size.name}?recycle=$recycle&replay=${replayExamId ?: -1L}&resume=$resume"
    fun ydsReview(examId: Long) = "ydsReview/$examId"
    fun word(id: Int) = "word/$id"
    fun wordForm(id: Int? = null) = "wordForm?id=${id ?: -1}"
    fun grammarDetail(id: String) = "grammar/$id"
    fun grammarQuiz(category: String, topicId: String? = null) =
        "grammarQuiz/${Uri.encode(category)}?topicId=${Uri.encode(topicId.orEmpty())}"
}

@Composable
fun AppNav(repo: Repository, settings: SettingsStore, cloudSync: CloudSyncManager? = null) {
    val translationView by remember(settings) { settings.translationView }
        .collectAsState(TranslationViewMode.INTERLINEAR, Dispatchers.Main.immediate)
    CompositionLocalProvider(
        LocalSpeaker provides rememberSpeaker(),
        LocalTranslationView provides translationView,
    ) { AppNavHost(repo, settings, cloudSync) }
}

@Composable
private fun AppNavHost(repo: Repository, settings: SettingsStore, cloudSync: CloudSyncManager?) {
    val syncState by (cloudSync?.uiState?.collectAsState(SyncUiState(), Dispatchers.Main.immediate)
        ?: remember { androidx.compose.runtime.mutableStateOf(SyncUiState(sessionMode = SessionMode.AUTHENTICATED)) })
    val isGuest = cloudSync != null && syncState.isGuest
    val guestQuota = syncState.guestQuota

    // Zorunlu Giriş Kapısı (Auth Gate): Oturum veya Misafir seçimi yoksa ana ekrana kesinlikle geçilmez.
    if (cloudSync != null && syncState.sessionMode == SessionMode.UNAUTHENTICATED) {
        AuthScreen(
            sync = cloudSync,
            mandatory = true,
            onAuthenticated = {},
            onContinueGuest = { cloudSync.enterGuestMode() },
        )
        return
    }

    val animate = LocalAnimationsOn.current
    val context = LocalContext.current.applicationContext
    val reminders = remember { Reminders(context, settings) }
    val nav = rememberNavController()
    val goHome: () -> Unit = { nav.popBackStack(Routes.HOME, inclusive = false) }
    val goBack: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    val openProfile: () -> Unit = { nav.navigate(Routes.PROFILE_HUB) { launchSingleTop = true } }
    val openAuth: () -> Unit = { if (cloudSync != null) nav.navigate(Routes.AUTH) { launchSingleTop = true } }
    val openCard: (Int) -> Unit = { id ->
        val curId = nav.currentBackStackEntry?.arguments?.getInt("id")
        if (nav.currentBackStackEntry?.destination?.route != Routes.WORD || curId != id) {
            nav.navigate(Routes.word(id))
        }
    }
    val openGrammar: (String?) -> Unit = { topicId ->
        if (topicId != null) {
            val curTopic = nav.currentBackStackEntry?.arguments?.getString("id")
            if (nav.currentBackStackEntry?.destination?.route != Routes.GRAMMAR_DETAIL || curTopic != topicId) {
                nav.navigate(Routes.grammarDetail(topicId))
            }
        } else {
            nav.navigate(Routes.GRAMMAR) { launchSingleTop = true }
        }
    }
    val openGrammarQuiz: (String) -> Unit = { category ->
        nav.navigate(Routes.grammarQuiz(category))
    }
    val openGrammarSectionQuiz: (String, String) -> Unit = { category, topicId ->
        nav.navigate(Routes.grammarQuiz(category, topicId))
    }
    fun start(
        kind: QuizKind,
        limit: Int? = null,
        study: Long? = null,
        type: WordType? = null,
        group: Int? = null,
    ) {
        if (isGuest) {
            val blocked = when (kind) {
                QuizKind.STUDY, QuizKind.USER_STUDY, QuizKind.TYPE_STUDY ->
                    guestQuota.isExhausted(GuestQuotaCategory.WORD_STUDY)
                QuizKind.SENTENCE_COMPLETION ->
                    guestQuota.isExhausted(GuestQuotaCategory.SENTENCE_COMPLETION)
                QuizKind.TYPING_EXAM ->
                    guestQuota.isExhausted(GuestQuotaCategory.WRITING_LISTENING)
                else -> false
            }
            if (blocked) {
                openAuth()
                return
            }
        }
        nav.navigate(Routes.session(kind, limit, study, type, group)) { popUpTo(Routes.HOME) }
    }

    // Saat sorusu: ilk açılışta ve sıfırlamadan sonra, ana ekrana gelindiğinde (misafir modda kapalı).
    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route
    val atHome = currentRoute == Routes.HOME
    LaunchedEffect(atHome, isGuest) {
        if (atHome && !isGuest) withContext(Dispatchers.Main) {
            settings.reminderAsked.first { asked -> !asked }
            nav.navigate(Routes.REMINDER_QUESTION) { launchSingleTop = true }
        }
    }

    Scaffold(
        bottomBar = {
            if (currentRoute in MainTab.ROUTES) {
                YdsBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { tab ->
                        nav.navigate(tab.route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPad ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(bottom = innerPad.calculateBottomPadding()),
            enterTransition = { enterScreen(animate) },
            exitTransition = { exitScreen(animate) },
        ) {
            composable(Routes.HOME) {
                val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(repo, settings) } })
                HomeScreen(
                    vm = vm,
                    onStart = { start(it) },
                    onStartMandatoryExam = { size -> nav.navigate(Routes.ydsExam(size, recycle = true)) },
                    onStartGrammarStudy = { topicId -> openGrammar(topicId) },
                    onOpenWord = openCard,
                    onReviewHub = { nav.navigate(Routes.REVIEW_HUB) },
                    onByType = { nav.navigate(Routes.BY_TYPE) },
                    onMyStudies = { nav.navigate(Routes.MY_STUDIES) },
                    onExams = { nav.navigate(Routes.EXAMS_HUB) },
                    onGrammar = { nav.navigate(Routes.GRAMMAR) },
                    onStats = { nav.navigate(Routes.STATS) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onProfile = openProfile,
                    isGuest = isGuest,
                    guestQuota = guestQuota,
                    onOpenAuth = openAuth,
                )
            }
            composable(Routes.WORDS_HUB) {
                WordsHubScreen(
                    repo = repo,
                    onStartStudy = { start(it) },
                    onStartMandatoryExam = { size -> nav.navigate(Routes.ydsExam(size, recycle = true)) },
                    onOpenReviewHub = { nav.navigate(Routes.REVIEW_HUB) },
                    onOpenByType = { nav.navigate(Routes.BY_TYPE) },
                    onOpenMyStudies = { nav.navigate(Routes.MY_STUDIES) },
                    onOpenGeneralReview = { nav.navigate(Routes.GENERAL) },
                    onOpenFind = { nav.navigate(Routes.FIND) },
                    onOpenAddWord = { if (isGuest) openAuth() else nav.navigate(Routes.wordForm()) },
                    onOpenProfile = openProfile,
                    isGuest = isGuest,
                    guestQuota = guestQuota,
                    onOpenAuth = openAuth,
                )
            }
            composable(Routes.PROFILE_HUB) {
                ProfileHubScreen(
                    repo = repo,
                    settings = settings,
                    cloudSync = cloudSync,
                    onBack = goBack,
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenReviewHub = { nav.navigate(Routes.REVIEW_HUB) },
                    onOpenAuth = openAuth,
                )
            }
        composable(
            Routes.SESSION,
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("limit") { type = NavType.IntType; defaultValue = -1 },
                navArgument("study") { type = NavType.LongType; defaultValue = -1L },
                navArgument("type") { type = NavType.StringType; defaultValue = "" },
                navArgument("group") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) { entry ->
            val kind = QuizKind.valueOf(entry.arguments?.getString("kind") ?: QuizKind.STUDY.name)
            val limit = entry.arguments?.getInt("limit")?.takeIf { it > 0 }
            val study = entry.arguments?.getLong("study")?.takeIf { it > 0 }
            val wordType = entry.arguments?.getString("type")?.let(WordType::fromCode)
            val group = entry.arguments?.getInt("group")?.takeIf { it >= 0 }
            val vm: SessionViewModel = viewModel(
                factory = viewModelFactory { initializer { SessionViewModel(repo, kind, limit, study, wordType, group) } },
            )
            SessionScreen(
                repo, vm, onHome = goHome, onStart = { start(it) },
                onContinue = {
                    if (kind == QuizKind.TYPE_STUDY && wordType != null) start(QuizKind.TYPE_STUDY, type = wordType)
                    else start(QuizKind.USER_STUDY, study = study)
                },
                onOpenCard = openCard,
                onOpenGrammar = openGrammar,
                onStartMandatoryExam = { size -> nav.navigate(Routes.ydsExam(size, recycle = true)) },
            )
        }
        composable(Routes.REVIEW_HUB) {
            ReviewHubScreen(
                repo, onBack = goBack, onStart = { start(it) },
                onGeneralReview = { nav.navigate(Routes.GENERAL) },
                onReviewTab = { nav.navigate(Routes.review(it)) },
            )
        }
        composable(Routes.REVIEW, arguments = listOf(navArgument("tab") { type = NavType.StringType })) { entry ->
            val tab = ReviewTab.valueOf(entry.arguments?.getString("tab") ?: ReviewTab.STUCK.name)
            ReviewScreen(repo, tab, onBack = goBack, onStart = { start(it) }, onOpenCard = openCard)
        }
        composable(Routes.EXAMS_HUB) {
            ExamsHubScreen(
                repo = repo,
                onBack = goBack,
                onStartYdsExam = { size, recycle ->
                    if (isGuest && !guestQuota.canTakeYdsExam(size)) openAuth()
                    else nav.navigate(Routes.ydsExam(size, recycle = recycle))
                },
                onResumeYdsDraft = {
                    nav.navigate(Routes.ydsExam(YdsExamSize.MINI, resume = true))
                },
                onReviewYdsExam = { id -> nav.navigate(Routes.ydsReview(id)) },
                onReplayYdsExam = { id ->
                    if (isGuest && guestQuota.isExhausted(GuestQuotaCategory.MINI_EXAM)) openAuth()
                    else nav.navigate(Routes.ydsExam(YdsExamSize.MINI, replayExamId = id))
                },
                onSentenceCompletion = {
                    if (isGuest && guestQuota.isExhausted(GuestQuotaCategory.SENTENCE_COMPLETION)) openAuth()
                    else nav.navigate(Routes.SENTENCE_COMPLETION)
                },
                onTypingExam = {
                    if (isGuest && guestQuota.isExhausted(GuestQuotaCategory.WRITING_LISTENING)) openAuth()
                    else nav.navigate(Routes.TYPING)
                },
                onRetakeGroup = { start(QuizKind.STUDY_RETAKE, group = it) },
                onRetakeUserStudy = { start(QuizKind.STUDY_RETAKE, study = it) },
                onOpenProfile = openProfile,
                isGuest = isGuest,
                guestQuota = guestQuota,
                onOpenAuth = openAuth,
            )
        }
        composable(
            Routes.YDS_EXAM,
            arguments = listOf(
                navArgument("size") { type = NavType.StringType },
                navArgument("recycle") { type = NavType.BoolType; defaultValue = false },
                navArgument("replay") { type = NavType.LongType; defaultValue = -1L },
                navArgument("resume") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val size = YdsExamSize.fromName(entry.arguments?.getString("size"))
            val recycle = entry.arguments?.getBoolean("recycle") ?: false
            val replay = entry.arguments?.getLong("replay")?.takeIf { it > 0L }
            val resume = entry.arguments?.getBoolean("resume") ?: false
            val vm: YdsExamViewModel = viewModel(
                factory = viewModelFactory { initializer { YdsExamViewModel(repo, size, recycle, replay, resume) } },
            )
            YdsExamScreen(
                vm = vm,
                onDone = goBack,
                onReviewExam = { id ->
                    nav.navigate(Routes.ydsReview(id)) {
                        popUpTo(Routes.EXAMS_HUB)
                    }
                },
                onOpenCard = openCard,
                onOpenGrammar = openGrammar,
            )
        }
        composable(
            Routes.YDS_REVIEW,
            arguments = listOf(navArgument("examId") { type = NavType.LongType }),
        ) { entry ->
            val examId = entry.arguments?.getLong("examId") ?: -1L
            val vm: YdsExamReviewViewModel = viewModel(
                factory = viewModelFactory { initializer { YdsExamReviewViewModel(repo, examId) } },
            )
            YdsExamReviewScreen(
                vm = vm,
                onBack = goBack,
                onReplay = { id ->
                    nav.navigate(Routes.ydsExam(YdsExamSize.MINI, replayExamId = id)) {
                        popUpTo(Routes.EXAMS_HUB)
                    }
                },
                onOpenCard = openCard,
                onOpenGrammar = openGrammar,
            )
        }
        composable(Routes.BY_TYPE) {
            WordTypeStudyScreen(
                repo, onBack = goBack,
                onStartType = { start(QuizKind.TYPE_STUDY, type = it) },
                onStartGate = { start(it) },
                onOpenCard = openCard,
                onStartMandatoryExam = { size -> nav.navigate(Routes.ydsExam(size, recycle = true)) },
                isGuest = isGuest,
                guestQuota = guestQuota,
                onOpenAuth = openAuth,
            )
        }
        composable(Routes.WORD, arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
            WordCardScreen(
                repo,
                entry.arguments?.getInt("id") ?: 0,
                onBack = goBack,
                onOpenGrammar = openGrammar,
                onOpenWord = openCard,
            )
        }
        composable(Routes.GENERAL) {
            CountPickerScreen(
                repo, "Genel Tekrar", "Çalıştığın tüm kelimelerden karışık türde sorular gelir.",
                ActionColor.GENERAL_REVIEW, onBack = goBack, onStart = { start(QuizKind.GENERAL_REVIEW, it) },
            )
        }
        composable(Routes.TYPING) {
            CountPickerScreen(
                repo, "Yazma Sınavı", "Türkçesi verilen ya da seslendirilen kelimenin İngilizcesini yazarsın.",
                ActionColor.EXAM, onBack = goBack, onStart = { start(QuizKind.TYPING_EXAM, it) },
            )
        }
        composable(Routes.SENTENCE_COMPLETION) {
            CountPickerScreen(
                repo,
                "Cümle Tamamlama Sınavı",
                "Çalıştığın kelimelerin örnek cümlelerindeki boşluklara uygun kelimeyi seçersin.",
                ActionColor.GENERAL_REVIEW,
                onBack = goBack,
                onStart = { start(QuizKind.SENTENCE_COMPLETION, it) },
                eligibleCount = {
                    withContext(Dispatchers.Default) {
                        repo.studiedWords().count { WordKeys.rangeOf(it.exampleEn, it.answerForm) != null }
                    }
                },
            )
        }
        composable(
            Routes.WORD_FORM,
            arguments = listOf(navArgument("id") { type = NavType.IntType; defaultValue = -1 }),
        ) { entry ->
            val id = entry.arguments?.getInt("id")?.takeIf { it > 0 }
            val vm: WordFormViewModel = viewModel(
                factory = viewModelFactory { initializer { WordFormViewModel(repo, id) } },
            )
            AddWordScreen(vm, onBack = goBack, onEdit = { nav.navigate(Routes.wordForm(it)) }, onOpenCard = openCard)
        }
        composable(Routes.MY_STUDIES) {
            MyStudiesScreen(
                repo, onBack = goBack,
                onCreate = { nav.navigate(Routes.CREATE_STUDY) },
                onStudy = { start(QuizKind.USER_STUDY, study = it) },
                onStart = { start(it) },
                onStartMandatoryExam = { size -> nav.navigate(Routes.ydsExam(size, recycle = true)) },
            )
        }
        composable(Routes.CREATE_STUDY) { CreateStudyScreen(repo, onBack = goBack) }
        composable(Routes.FIND) {
            FindScreen(repo, onBack = goBack, onOpenCard = openCard, onStudy = { start(QuizKind.USER_STUDY, study = it) })
        }
        composable(Routes.REMINDER_QUESTION) { ReminderQuestionScreen(reminders, onDone = goBack) }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                repo, settings, reminders, onBack = goBack, onReset = goHome,
                onFind = { nav.navigate(Routes.FIND) },
                onAddWord = { nav.navigate(Routes.wordForm()) },
                cloudSync = cloudSync,
                onOpenAuth = { nav.navigate(Routes.AUTH) },
                onOpenProfile = openProfile,
            )
        }
        composable(Routes.AUTH) {
            if (cloudSync != null) {
                AuthScreen(
                    sync = cloudSync,
                    mandatory = false,
                    onBack = goBack,
                    onAuthenticated = goBack,
                    onContinueGuest = {
                        cloudSync.enterGuestMode()
                        goHome()
                    },
                )
            }
        }
        composable(Routes.GRAMMAR) {
            GrammarListScreen(
                repo = repo,
                onBack = goBack,
                onOpenTopic = { id -> openGrammar(id) },
                onStartCategoryQuiz = openGrammarQuiz,
                onOpenProfile = openProfile,
                isGuest = isGuest,
                guestQuota = guestQuota,
                onOpenAuth = openAuth,
            )
        }
        composable(
            Routes.GRAMMAR_DETAIL,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString("id") ?: ""
            GrammarDetailScreen(
                repo = repo,
                topicId = id,
                onBack = goBack,
                onOpenTopic = { nextId ->
                    nav.navigate(Routes.grammarDetail(nextId)) {
                        popUpTo(Routes.GRAMMAR_DETAIL) { inclusive = true }
                    }
                },
                onStartCategoryQuiz = openGrammarQuiz,
                onStartSectionQuiz = openGrammarSectionQuiz,
                isGuest = isGuest,
                guestQuota = guestQuota,
                onOpenAuth = openAuth,
            )
        }
        composable(
            Routes.GRAMMAR_QUIZ,
            arguments = listOf(
                navArgument("category") { type = NavType.StringType },
                navArgument("topicId") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val category = Uri.decode(entry.arguments?.getString("category") ?: "")
            val preferredTopicId = Uri.decode(entry.arguments?.getString("topicId") ?: "").ifBlank { null }
            val vm: GrammarQuizViewModel = viewModel(
                factory = viewModelFactory { initializer { GrammarQuizViewModel(repo, category, preferredTopicId) } },
            )
            GrammarQuizScreen(
                vm = vm,
                onDone = goBack,
                onOpenTopic = { topicId -> openGrammar(topicId) },
            )
        }
        composable(Routes.STATS) { StatsScreen(repo, onBack = goBack) }
    }
    }
}
