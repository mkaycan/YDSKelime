import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { WordCardView } from '@/components/WordCardView';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import {
  isTypedQuestion,
  MULTIPLE_CHOICE_TYPES,
  QuizGenerator,
  QuizRun,
  TYPED_TYPES,
} from '@/domain/quizGenerator';
import { letterCount, maskAnswer, MAX_HINTS_FOR_LEARNED } from '@/domain/typingRules';
import type { Question, QuizKind, WordWithProgress } from '@/domain/types';
import { useSpeaker } from '@/lib/speaker';
import { getActionColor } from '@/theme/colors';
import type { PartOfSpeech } from '@/types/database';

type Phase = 'CARDS' | 'QUIZ' | 'DONE';

const KIND_TITLES: Record<QuizKind, string> = {
  STUDY: 'Yeni Çalışma',
  TYPE_STUDY: 'Türüne Göre Çalışma',
  USER_STUDY: 'Benim Çalışmam',
  STUDY_RETAKE: 'Çalışma Sınavı Tekrarı',
  DAILY_REVIEW: 'Günlük Hızlı Tekrar',
  MANDATORY_REVIEW: 'Zorunlu Tekrar',
  REVIEW_LIST: 'Yanlış Cevap Tekrarları',
  STUCK_LIST: 'Takılan Kelimeler',
  FAVORITE_LIST: 'Favoriler',
  GENERAL_REVIEW: 'Genel Tekrar',
  TYPING_EXAM: 'Yazma Sınavı',
};

export default function SessionScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{
    kind?: string;
    type?: string;
    limit?: string;
    study?: string;
    group?: string;
  }>();
  const { palette } = useAppTheme();
  const { speak } = useSpeaker();
  const {
    allWords,
    getNextStudyGroupWords,
    getNextTypeStudyWords,
    getNextUserStudyWords,
    getStudyRetakeWords,
    getMandatoryReviewWords,
    getDailyReviewWords,
    getGeneralReviewWords,
    reviewListWords,
    stuckWords,
    favoriteWords,
    toggleFavorite,
    toggleStuck,
    completeQuizSession,
    getWordById,
  } = useAppData();

  const kind = (params.kind as QuizKind) || 'STUDY';
  const wordType = (params.type as Exclude<PartOfSpeech, ''> | undefined) || undefined;
  const limit = Number(params.limit) > 0 ? Number(params.limit) : 20;
  const studyId = Number(params.study) > 0 ? Number(params.study) : undefined;
  const groupIdx = params.group !== undefined && Number(params.group) >= 0 ? Number(params.group) : undefined;
  const isStudyKind = kind === 'STUDY' || kind === 'TYPE_STUDY' || kind === 'USER_STUDY';

  // Oturum açılışında kelimeleri bir kez dondur (ilerleme güncellenince liste kaymasın)
  const sessionWordsRef = useRef<WordWithProgress[] | null>(null);
  if (sessionWordsRef.current === null) {
    switch (kind) {
      case 'STUDY':
        sessionWordsRef.current = getNextStudyGroupWords();
        break;
      case 'TYPE_STUDY':
        sessionWordsRef.current = wordType ? getNextTypeStudyWords(wordType) : [];
        break;
      case 'USER_STUDY':
        sessionWordsRef.current = studyId ? getNextUserStudyWords(studyId) : [];
        break;
      case 'STUDY_RETAKE':
        sessionWordsRef.current = getStudyRetakeWords({ groupIndex: groupIdx, studyId });
        break;
      case 'DAILY_REVIEW':
        sessionWordsRef.current = getDailyReviewWords();
        break;
      case 'MANDATORY_REVIEW':
        sessionWordsRef.current = getMandatoryReviewWords();
        break;
      case 'REVIEW_LIST':
        sessionWordsRef.current = reviewListWords;
        break;
      case 'STUCK_LIST':
        sessionWordsRef.current = stuckWords;
        break;
      case 'FAVORITE_LIST':
        sessionWordsRef.current = favoriteWords;
        break;
      case 'GENERAL_REVIEW':
      case 'TYPING_EXAM':
        sessionWordsRef.current = getGeneralReviewWords(limit);
        break;
    }
  }
  const sessionWords = sessionWordsRef.current;

  const generator = useMemo(() => new QuizGenerator(allWords), [allWords]);

  const quizRunRef = useRef<QuizRun | null>(null);
  if (quizRunRef.current === null && sessionWords.length > 0) {
    let initialQuestions: Question[] = [];
    if (isStudyKind || kind === 'STUDY_RETAKE') {
      initialQuestions = generator.questionsForStudy(sessionWords);
    } else if (kind === 'DAILY_REVIEW') {
      initialQuestions = sessionWords.map((w) => generator.randomQuestion(w, MULTIPLE_CHOICE_TYPES));
    } else if (kind === 'TYPING_EXAM') {
      initialQuestions = sessionWords.map((w) => generator.randomQuestion(w, TYPED_TYPES));
    } else {
      initialQuestions = sessionWords.map((w) => generator.randomQuestion(w));
    }

    const requeueWrong = kind === 'MANDATORY_REVIEW';
    quizRunRef.current = new QuizRun(
      initialQuestions,
      requeueWrong,
      requeueWrong
        ? (wid, lastType) => {
            const w = sessionWords.find((x) => x.id === wid) ?? sessionWords[0];
            return generator.randomQuestion(w, undefined, lastType);
          }
        : undefined,
    );
  }

  const [phase, setPhase] = useState<Phase>(isStudyKind ? 'CARDS' : 'QUIZ');
  const [cardIndex, setCardIndex] = useState(0);
  const [tick, setTick] = useState(0);
  const [selectedOption, setSelectedOption] = useState<number | null>(null);
  const [typedText, setTypedText] = useState('');
  const [hintsUsed, setHintsUsed] = useState(0);
  const [answeredFeedback, setAnsweredFeedback] = useState<{
    correct: boolean;
    message: string;
  } | null>(null);
  const [savingResult, setSavingResult] = useState(false);
  const savedRef = useRef(false);

  const run = quizRunRef.current;
  const currentQ = run?.current ?? null;

  // Dinle ve Yaz sorularında otomatik seslendir
  useEffect(() => {
    if (phase === 'QUIZ' && currentQ && currentQ.type === 'LISTENING' && !answeredFeedback) {
      const target = currentQ.accepted[0];
      if (target) speak(target);
    }
  }, [phase, currentQ, answeredFeedback, speak, tick]);

  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const examColor = getActionColor('EXAM', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  if (sessionWords.length === 0 || !run) {
    return (
      <>
        <Stack.Screen options={{ title: KIND_TITLES[kind] }} />
        <View style={[styles.emptyBox, { backgroundColor: palette.background }]}>
          <Text style={[styles.emptyTitle, { color: palette.text }]}>
            Bu oturum için kelime bulunamadı
          </Text>
          <Pressable
            onPress={() => router.replace('/')}
            style={[styles.primaryBtn, { backgroundColor: studyColor.container }]}
          >
            <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>
              Ana Ekrana Dön
            </Text>
          </Pressable>
        </View>
      </>
    );
  }

  const handleAnswerOption = (optionIdx: number) => {
    if (answeredFeedback || !currentQ) return;
    const ok = run.answer(optionIdx);
    setSelectedOption(optionIdx);
    const correctText = currentQ.options[currentQ.correctIndex];
    setAnsweredFeedback({
      correct: ok,
      message: ok ? 'Doğru!' : `Yanlış. Doğru cevap: ${correctText}`,
    });
    const w = getWordById(currentQ.wordId);
    if (w) speak(w.word);
  };

  const handleSubmitTyped = () => {
    if (answeredFeedback || !currentQ) return;
    const outcome = run.answerTyped(typedText, hintsUsed);
    const target = currentQ.accepted[0] ?? '';
    let message: string;
    if (outcome.learned) {
      message = `Doğru! (${target})`;
    } else if (outcome.spelledCorrectly && !outcome.learned) {
      message = `Doğru yazdın (${target}), ancak ${MAX_HINTS_FOR_LEARNED}'den fazla harf ipucu kullanıldığı için tekrar listesine eklendi.`;
    } else {
      message = `Yanlış. Doğru yazım: ${target}`;
    }
    setAnsweredFeedback({ correct: outcome.learned, message });
    if (target) speak(target);
  };

  const handleNextQuestion = async () => {
    run.next();
    setSelectedOption(null);
    setTypedText('');
    setHintsUsed(0);
    setAnsweredFeedback(null);

    if (run.isFinished) {
      setPhase('DONE');
      if (!savedRef.current) {
        savedRef.current = true;
        setSavingResult(true);
        await completeQuizSession({
          kind,
          wordIds: sessionWords.map((w) => w.id),
          answers: run.allAnswers,
          userStudyId: studyId,
        });
        setSavingResult(false);
      }
    } else {
      setTick((t) => t + 1);
    }
  };

  const activeWord = getWordById(sessionWords[cardIndex]?.id ?? -1) ?? sessionWords[cardIndex];

  return (
    <>
      <Stack.Screen options={{ title: KIND_TITLES[kind] }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
        keyboardShouldPersistTaps="handled"
      >
        {phase === 'CARDS' && activeWord && (
          <>
            <View style={styles.progressHeader}>
              <Text style={[styles.progressText, { color: palette.textMuted }]}>
                Kart {cardIndex + 1} / {sessionWords.length}
              </Text>
              <Text style={[styles.progressHint, { color: palette.primary }]}>
                Kartları bitirince 4 soruluk quiz başlar
              </Text>
            </View>

            <WordCardView
              word={activeWord}
              onToggleFavorite={() => void toggleFavorite(activeWord.id)}
              onToggleStuck={() => void toggleStuck(activeWord.id)}
            />

            <View style={styles.navRow}>
              <Pressable
                disabled={cardIndex === 0}
                onPress={() => setCardIndex((i) => Math.max(0, i - 1))}
                style={[
                  styles.navBtn,
                  {
                    backgroundColor: palette.surface,
                    borderColor: palette.border,
                    opacity: cardIndex === 0 ? 0.45 : 1,
                  },
                ]}
              >
                <Text style={[styles.navBtnText, { color: palette.text }]}>← Önceki</Text>
              </Pressable>

              {cardIndex < sessionWords.length - 1 ? (
                <Pressable
                  onPress={() => setCardIndex((i) => i + 1)}
                  style={[styles.navBtnPrimary, { backgroundColor: studyColor.container }]}
                >
                  <Text style={[styles.navBtnText, { color: studyColor.content }]}>Sonraki →</Text>
                </Pressable>
              ) : (
                <Pressable
                  onPress={() => setPhase('QUIZ')}
                  style={[styles.navBtnPrimary, { backgroundColor: examColor.container }]}
                >
                  <Text style={[styles.navBtnText, { color: examColor.content }]}>
                    Quize Başla →
                  </Text>
                </Pressable>
              )}
            </View>
          </>
        )}

        {phase === 'QUIZ' && currentQ && (
          <>
            <View style={styles.progressHeader}>
              <Text style={[styles.progressText, { color: palette.textMuted }]}>
                Soru {run.index + 1} / {run.total}
              </Text>
              <Text style={[styles.progressHint, { color: palette.textMuted }]}>
                ✓ {run.correctCount} • ✗ {run.wrongCount}
              </Text>
            </View>

            <View
              style={[
                styles.questionCard,
                { backgroundColor: palette.surface, borderColor: palette.border },
              ]}
            >
              <Text style={[styles.qTypeBadge, { color: palette.primary }]}>
                {currentQ.type === 'EN_TO_TR'
                  ? 'İngilizce → Türkçe'
                  : currentQ.type === 'TR_TO_EN'
                    ? 'Türkçe → İngilizce'
                    : currentQ.type === 'FILL_BLANK'
                      ? 'Cümlede Boşluk Doldurma'
                      : currentQ.type === 'LISTENING'
                        ? 'Dinle ve Yaz'
                        : 'Yazma Sorusu'}
              </Text>

              {currentQ.type === 'LISTENING' ? (
                <View style={styles.listenBox}>
                  <Pressable
                    onPress={() => speak(currentQ.accepted[0] ?? '')}
                    style={[styles.listenBtn, { backgroundColor: examColor.container }]}
                  >
                    <Text style={[styles.listenBtnText, { color: examColor.content }]}>
                      🔊 Kelimeyi Dinle
                    </Text>
                  </Pressable>
                  <Text style={[styles.listenHint, { color: palette.textMuted }]}>
                    Türkçe ipucu: {currentQ.prompt}
                  </Text>
                </View>
              ) : (
                <Text style={[styles.qPrompt, { color: palette.text }]}>{currentQ.prompt}</Text>
              )}

              {currentQ.type === 'TYPING' && (
                <Pressable
                  onPress={() => speak(currentQ.accepted[0] ?? '')}
                  style={styles.inlineSpeak}
                >
                  <Text style={[styles.listenLink, { color: palette.primary }]}>
                    🔊 Telaffuzu Dinle
                  </Text>
                </Pressable>
              )}
            </View>

            {/* Çoktan Seçmeli Şıklar */}
            {!isTypedQuestion(currentQ.type) ? (
              <View style={styles.optionsList}>
                {currentQ.options.map((opt, idx) => {
                  let bg = palette.surface;
                  let border = palette.border;
                  let textColor = palette.text;

                  if (answeredFeedback) {
                    if (idx === currentQ.correctIndex) {
                      bg = studyColor.container;
                      border = studyColor.container;
                      textColor = studyColor.content;
                    } else if (idx === selectedOption) {
                      bg = wrongColor.container;
                      border = wrongColor.container;
                      textColor = wrongColor.content;
                    }
                  }

                  return (
                    <Pressable
                      key={`${idx}-${opt}`}
                      disabled={Boolean(answeredFeedback)}
                      onPress={() => handleAnswerOption(idx)}
                      style={[styles.optionBtn, { backgroundColor: bg, borderColor: border }]}
                    >
                      <Text style={[styles.optionText, { color: textColor }]}>{opt}</Text>
                    </Pressable>
                  );
                })}
              </View>
            ) : (
              /* Yazma / Dinle ve Yaz Alanı */
              <View
                style={[
                  styles.typingBox,
                  { backgroundColor: palette.surface, borderColor: palette.border },
                ]}
              >
                <Text style={[styles.maskText, { color: palette.highlightBorder }]}>
                  {maskAnswer(currentQ.accepted[0] ?? '', hintsUsed)}
                </Text>

                <TextInput
                  value={typedText}
                  onChangeText={setTypedText}
                  placeholder="İngilizce kelimeyi yazın..."
                  placeholderTextColor={palette.textMuted}
                  autoCapitalize="none"
                  autoCorrect={false}
                  editable={!answeredFeedback}
                  onSubmitEditing={handleSubmitTyped}
                  style={[
                    styles.input,
                    {
                      color: palette.text,
                      backgroundColor: palette.surfaceVariant,
                      borderColor: palette.border,
                    },
                  ]}
                />

                {!answeredFeedback && (
                  <View style={styles.typingActions}>
                    <Pressable
                      disabled={hintsUsed >= letterCount(currentQ.accepted[0] ?? '')}
                      onPress={() => setHintsUsed((h) => h + 1)}
                      style={[
                        styles.hintBtn,
                        {
                          backgroundColor: palette.surfaceVariant,
                          borderColor: palette.border,
                        },
                      ]}
                    >
                      <Text style={[styles.hintBtnText, { color: palette.text }]}>
                        Harf İpucu ({hintsUsed}/{MAX_HINTS_FOR_LEARNED} ücretsiz)
                      </Text>
                    </Pressable>

                    <Pressable
                      onPress={handleSubmitTyped}
                      style={[styles.submitBtn, { backgroundColor: studyColor.container }]}
                    >
                      <Text style={[styles.submitBtnText, { color: studyColor.content }]}>
                        Kontrol Et
                      </Text>
                    </Pressable>
                  </View>
                )}
              </View>
            )}

            {/* Cevap Geri Bildirimi & Devam */}
            {answeredFeedback && (
              <View
                style={[
                  styles.feedbackCard,
                  {
                    backgroundColor: palette.surface,
                    borderColor: answeredFeedback.correct
                      ? palette.correctGreen
                      : wrongColor.container,
                  },
                ]}
              >
                <Text
                  style={[
                    styles.feedbackTitle,
                    {
                      color: answeredFeedback.correct
                        ? palette.correctGreen
                        : wrongColor.container,
                    },
                  ]}
                >
                  {answeredFeedback.message}
                </Text>
                {currentQ.note ? (
                  <Text style={[styles.feedbackNote, { color: palette.textMuted }]}>
                    Türkçe: {currentQ.note}
                  </Text>
                ) : null}

                <Pressable
                  onPress={handleNextQuestion}
                  style={[styles.primaryBtn, { backgroundColor: studyColor.container }]}
                >
                  <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>
                    {run.index + 1 < run.total ? 'Sonraki Soru →' : 'Sonuçları Gör →'}
                  </Text>
                </Pressable>
              </View>
            )}
          </>
        )}

        {phase === 'DONE' && (
          <View
            style={[
              styles.doneCard,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.doneEmoji]}>🎉</Text>
            <Text style={[styles.doneTitle, { color: palette.text }]}>
              {KIND_TITLES[kind]} Tamamlandı!
            </Text>
            <Text style={[styles.doneSubtitle, { color: palette.textMuted }]}>
              {savingResult
                ? 'İlerleme kaydediliyor...'
                : 'İlerlemen ve SM-2 tekrar zamanlaması güncellendi.'}
            </Text>

            <View style={styles.doneStats}>
              <View style={[styles.statTile, { backgroundColor: palette.surfaceVariant }]}>
                <Text style={[styles.statVal, { color: palette.correctGreen }]}>
                  {run.correctCount}
                </Text>
                <Text style={[styles.statLbl, { color: palette.textMuted }]}>Doğru</Text>
              </View>
              <View style={[styles.statTile, { backgroundColor: palette.surfaceVariant }]}>
                <Text style={[styles.statVal, { color: wrongColor.container }]}>
                  {run.wrongCount}
                </Text>
                <Text style={[styles.statLbl, { color: palette.textMuted }]}>Yanlış</Text>
              </View>
              <View style={[styles.statTile, { backgroundColor: palette.surfaceVariant }]}>
                <Text style={[styles.statVal, { color: palette.text }]}>
                  %{run.allAnswers.length > 0 ? Math.round((run.correctCount * 100) / run.allAnswers.length) : 0}
                </Text>
                <Text style={[styles.statLbl, { color: palette.textMuted }]}>Başarı</Text>
              </View>
            </View>

            {run.wrongWordIds.length > 0 && (
              <Text style={[styles.wrongNote, { color: palette.textMuted }]}>
                {run.wrongWordIds.length} kelime Yanlış Cevap Tekrarları listesinde önceliklendirildi.
              </Text>
            )}

            <Pressable
              onPress={() => router.replace('/')}
              style={[styles.primaryBtn, { backgroundColor: studyColor.container, width: '100%' }]}
            >
              <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>
                Ana Ekrana Dön
              </Text>
            </Pressable>
          </View>
        )}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  emptyBox: { flex: 1, padding: 24, alignItems: 'center', justifyContent: 'center', gap: 16 },
  emptyTitle: { fontSize: 18, fontWeight: '700', textAlign: 'center' },
  progressHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  progressText: { fontSize: 13, fontWeight: '700' },
  progressHint: { fontSize: 12, fontWeight: '600' },
  navRow: { flexDirection: 'row', gap: 10 },
  navBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
  },
  navBtnPrimary: {
    flex: 1.3,
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
  },
  navBtnText: { fontSize: 15, fontWeight: '700' },
  questionCard: {
    borderWidth: 1,
    borderRadius: 16,
    padding: 18,
    gap: 10,
  },
  qTypeBadge: {
    fontSize: 12,
    fontWeight: '800',
    textTransform: 'uppercase',
    letterSpacing: 0.6,
  },
  qPrompt: { fontSize: 21, fontWeight: '700', lineHeight: 29 },
  listenBox: { gap: 10, alignItems: 'flex-start' },
  listenBtn: { borderRadius: 12, paddingHorizontal: 18, paddingVertical: 12 },
  listenBtnText: { fontSize: 15, fontWeight: '700' },
  listenHint: { fontSize: 14 },
  inlineSpeak: { alignSelf: 'flex-start' },
  listenLink: { fontSize: 13, fontWeight: '700' },
  optionsList: { gap: 10 },
  optionBtn: {
    borderWidth: 1,
    borderRadius: 14,
    padding: 15,
  },
  optionText: { fontSize: 16, fontWeight: '600', lineHeight: 22 },
  typingBox: {
    borderWidth: 1,
    borderRadius: 16,
    padding: 16,
    gap: 12,
  },
  maskText: {
    fontSize: 20,
    fontWeight: '800',
    letterSpacing: 1.5,
    textAlign: 'center',
  },
  input: {
    borderWidth: 1,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 16,
  },
  typingActions: { flexDirection: 'row', gap: 10 },
  hintBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 10,
    paddingVertical: 12,
    alignItems: 'center',
  },
  hintBtnText: { fontSize: 12, fontWeight: '700' },
  submitBtn: {
    flex: 1,
    borderRadius: 10,
    paddingVertical: 12,
    alignItems: 'center',
  },
  submitBtnText: { fontSize: 14, fontWeight: '700' },
  feedbackCard: {
    borderWidth: 1.5,
    borderRadius: 14,
    padding: 16,
    gap: 10,
  },
  feedbackTitle: { fontSize: 15, fontWeight: '700', lineHeight: 21 },
  feedbackNote: { fontSize: 13, lineHeight: 19 },
  primaryBtn: {
    borderRadius: 12,
    paddingVertical: 14,
    paddingHorizontal: 20,
    alignItems: 'center',
  },
  primaryBtnText: { fontSize: 15, fontWeight: '700' },
  doneCard: {
    borderWidth: 1,
    borderRadius: 18,
    padding: 22,
    alignItems: 'center',
    gap: 14,
  },
  doneEmoji: { fontSize: 44 },
  doneTitle: { fontSize: 22, fontWeight: '800', textAlign: 'center' },
  doneSubtitle: { fontSize: 13, textAlign: 'center' },
  doneStats: { flexDirection: 'row', gap: 10, width: '100%' },
  statTile: { flex: 1, borderRadius: 12, padding: 14, alignItems: 'center', gap: 2 },
  statVal: { fontSize: 22, fontWeight: '800' },
  statLbl: { fontSize: 12, fontWeight: '600' },
  wrongNote: { fontSize: 13, textAlign: 'center', lineHeight: 19 },
});
