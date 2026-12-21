import { Stack, useRouter } from 'expo-router';
import React, { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { WordCardView } from '@/components/WordCardView';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { previewIntervals, type SrsRating } from '@/domain/srs';
import { getActionColor } from '@/theme/colors';

export default function ReviewHubScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const {
    dueSrsWords,
    reviewListWords,
    stuckWords,
    favoriteWords,
    studiedWords,
    rateSrsCard,
    toggleFavorite,
    toggleStuck,
  } = useAppData();

  const [srsOpen, setSrsOpen] = useState(false);
  const [revealed, setRevealed] = useState(false);

  const reviewColor = getActionColor('REVIEW', palette.isDark);
  const generalColor = getActionColor('GENERAL_REVIEW', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);
  const stuckColor = getActionColor('STUCK', palette.isDark);
  const favColor = getActionColor('FAVORITE', palette.isDark);
  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const examColor = getActionColor('EXAM', palette.isDark);

  const currentDue = dueSrsWords[0] ?? null;

  const handleRate = async (rating: SrsRating) => {
    if (!currentDue) return;
    setRevealed(false);
    await rateSrsCard(currentDue.id, rating);
  };

  if (srsOpen) {
    const intervals = currentDue ? previewIntervals(currentDue.progress) : null;
    return (
      <>
        <Stack.Screen options={{ title: 'SM-2 Aralıklı Tekrar' }} />
        <ScrollView
          contentContainerStyle={styles.container}
          style={{ flex: 1, backgroundColor: palette.background }}
        >
          <View style={styles.rowBetween}>
            <Text style={[styles.sectionHeader, { color: palette.textMuted }]}>
              Kalan Kart: {dueSrsWords.length}
            </Text>
            <Pressable onPress={() => setSrsOpen(false)}>
              <Text style={[styles.closeLink, { color: palette.primary }]}>Merkeze Dön</Text>
            </Pressable>
          </View>

          {!currentDue ? (
            <View
              style={[
                styles.emptyCard,
                { backgroundColor: palette.surface, borderColor: palette.border },
              ]}
            >
              <Text style={styles.emptyEmoji}>✅</Text>
              <Text style={[styles.emptyTitle, { color: palette.text }]}>
                Bugünkü SM-2 tekrarların tamamlandı!
              </Text>
              <Text style={[styles.emptyDesc, { color: palette.textMuted }]}>
                Zamanı gelen başka kart yok. Yeni çalışma veya Genel Tekrar ile devam edebilirsin.
              </Text>
              <Pressable
                onPress={() => setSrsOpen(false)}
                style={[styles.primaryBtn, { backgroundColor: studyColor.container }]}
              >
                <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>
                  Tekrar Merkezine Dön
                </Text>
              </Pressable>
            </View>
          ) : (
            <>
              <WordCardView
                word={currentDue}
                hideMeaning={!revealed}
                onToggleFavorite={() => void toggleFavorite(currentDue.id)}
                onToggleStuck={() => void toggleStuck(currentDue.id)}
              />

              {!revealed ? (
                <Pressable
                  onPress={() => setRevealed(true)}
                  style={[styles.primaryBtn, { backgroundColor: reviewColor.container }]}
                >
                  <Text style={[styles.primaryBtnText, { color: reviewColor.content }]}>
                    Anlamı ve Örneği Göster
                  </Text>
                </Pressable>
              ) : (
                <View style={styles.ratingBox}>
                  <Text style={[styles.ratingPrompt, { color: palette.textMuted }]}>
                    Bu kelimeyi ne kadar kolay hatırladın?
                  </Text>
                  <View style={styles.ratingRow}>
                    <RatingBtn
                      label="Tekrar"
                      sub={intervals?.again ?? '1 gün'}
                      bg={wrongColor.container}
                      fg={wrongColor.content}
                      onPress={() => void handleRate('again')}
                    />
                    <RatingBtn
                      label="Zor"
                      sub={intervals?.hard ?? '3 gün'}
                      bg={examColor.container}
                      fg={examColor.content}
                      onPress={() => void handleRate('hard')}
                    />
                    <RatingBtn
                      label="İyi"
                      sub={intervals?.good ?? '6 gün'}
                      bg={studyColor.container}
                      fg={studyColor.content}
                      onPress={() => void handleRate('good')}
                    />
                    <RatingBtn
                      label="Kolay"
                      sub={intervals?.easy ?? '8 gün'}
                      bg={reviewColor.container}
                      fg={reviewColor.content}
                      onPress={() => void handleRate('easy')}
                    />
                  </View>
                </View>
              )}
            </>
          )}
        </ScrollView>
      </>
    );
  }

  return (
    <>
      <Stack.Screen options={{ title: 'Tekrar Merkezi' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        {/* SM-2 Aralıklı Tekrar Kartı */}
        <View
          style={[
            styles.srsCard,
            { backgroundColor: palette.surface, borderColor: reviewColor.container },
          ]}
        >
          <Text style={[styles.srsTitle, { color: palette.text }]}>
            SM-2 Aralıklı Tekrar (Flashcard)
          </Text>
          <Text style={[styles.srsDesc, { color: palette.textMuted }]}>
            {dueSrsWords.length > 0
              ? `Bugün zamanı gelen ${dueSrsWords.length} kelime var. Kartı çevirip hatırlama zorluğuna göre puanla.`
              : 'Zamanı gelen tekrar kartın yok. Yeni kelime çalıştıkça tekrar takvimi burada birikir.'}
          </Text>
          <Pressable
            disabled={dueSrsWords.length === 0}
            onPress={() => {
              setRevealed(false);
              setSrsOpen(true);
            }}
            style={[
              styles.primaryBtn,
              {
                backgroundColor: reviewColor.container,
                opacity: dueSrsWords.length === 0 ? 0.45 : 1,
              },
            ]}
          >
            <Text style={[styles.primaryBtnText, { color: reviewColor.content }]}>
              {dueSrsWords.length > 0
                ? `Aralıklı Tekrarı Başlat (${dueSrsWords.length} kart)`
                : 'Bugün İçin Tekrar Kartı Yok'}
            </Text>
          </Pressable>
        </View>

        {/* Liste Bazlı Quiz Tekrarları */}
        <ActionRow
          title={`Yanlış Cevap Tekrarları (${reviewListWords.length})`}
          subtitle={
            reviewListWords.length > 0
              ? 'Quizlerde yanlış yaptığın kelimeler doğru bilinene kadar burada kalır.'
              : 'Yanlış listende şu an kelime yok.'
          }
          bg={wrongColor.container}
          fg={wrongColor.content}
          disabled={reviewListWords.length === 0}
          onPress={() => router.push({ pathname: '/session', params: { kind: 'REVIEW_LIST' } })}
        />

        <ActionRow
          title={`Takılan Kelimeler (${stuckWords.length})`}
          subtitle={
            stuckWords.length > 0
              ? 'Kartlarda ⚑ ile işaretlediğin kelimelerle quiz yap.'
              : 'Henüz takılan olarak işaretlediğin kelime yok.'
          }
          bg={stuckColor.container}
          fg={stuckColor.content}
          disabled={stuckWords.length === 0}
          onPress={() => router.push({ pathname: '/session', params: { kind: 'STUCK_LIST' } })}
        />

        <ActionRow
          title={`Favoriler (${favoriteWords.length})`}
          subtitle={
            favoriteWords.length > 0
              ? '★ ile kaydettiğin kelimeleri tekrar et.'
              : 'Henüz favori eklediğin kelime yok.'
          }
          bg={favColor.container}
          fg={favColor.content}
          disabled={favoriteWords.length === 0}
          onPress={() => router.push({ pathname: '/session', params: { kind: 'FAVORITE_LIST' } })}
        />

        {/* Genel Tekrar */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            Genel Tekrar ({studiedWords.length} çalışılmış kelime)
          </Text>
          <Text style={[styles.cardDesc, { color: palette.textMuted }]}>
            {studiedWords.length > 0
              ? 'Yanlış listendekilere öncelik vererek karışık türde sorular üretir.'
              : 'Genel Tekrar için önce en az 1 kelime çalışmalısın.'}
          </Text>
          <View style={styles.chipRow}>
            {[10, 20, 30].map((n) => (
              <Pressable
                key={n}
                disabled={studiedWords.length === 0}
                onPress={() =>
                  router.push({
                    pathname: '/session',
                    params: { kind: 'GENERAL_REVIEW', limit: String(n) },
                  })
                }
                style={[
                  styles.chipBtn,
                  {
                    backgroundColor: generalColor.container,
                    opacity: studiedWords.length === 0 ? 0.45 : 1,
                  },
                ]}
              >
                <Text style={[styles.chipBtnText, { color: generalColor.content }]}>
                  {n} Kelime
                </Text>
              </Pressable>
            ))}
          </View>
        </View>
      </ScrollView>
    </>
  );
}

function ActionRow({
  title,
  subtitle,
  bg,
  fg,
  disabled,
  onPress,
}: {
  title: string;
  subtitle: string;
  bg: string;
  fg: string;
  disabled: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      disabled={disabled}
      onPress={onPress}
      style={[styles.actionRow, { backgroundColor: bg, opacity: disabled ? 0.45 : 1 }]}
    >
      <Text style={[styles.actionTitle, { color: fg }]}>{title}</Text>
      <Text style={[styles.actionSub, { color: fg }]}>{subtitle}</Text>
    </Pressable>
  );
}

function RatingBtn({
  label,
  sub,
  bg,
  fg,
  onPress,
}: {
  label: string;
  sub: string;
  bg: string;
  fg: string;
  onPress: () => void;
}) {
  return (
    <Pressable onPress={onPress} style={[styles.ratingBtn, { backgroundColor: bg }]}>
      <Text style={[styles.ratingLabel, { color: fg }]}>{label}</Text>
      <Text style={[styles.ratingSub, { color: fg }]}>{sub}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 12 },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  sectionHeader: { fontSize: 13, fontWeight: '700' },
  closeLink: { fontSize: 14, fontWeight: '700' },
  srsCard: { borderWidth: 1.5, borderRadius: 16, padding: 16, gap: 10 },
  srsTitle: { fontSize: 17, fontWeight: '800' },
  srsDesc: { fontSize: 13, lineHeight: 19 },
  card: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 10 },
  cardTitle: { fontSize: 16, fontWeight: '700' },
  cardDesc: { fontSize: 13, lineHeight: 19 },
  chipRow: { flexDirection: 'row', gap: 8 },
  chipBtn: { flex: 1, borderRadius: 10, paddingVertical: 11, alignItems: 'center' },
  chipBtnText: { fontSize: 13, fontWeight: '700' },
  actionRow: { borderRadius: 14, padding: 15, gap: 4 },
  actionTitle: { fontSize: 16, fontWeight: '700' },
  actionSub: { fontSize: 12, opacity: 0.92, lineHeight: 17 },
  primaryBtn: { borderRadius: 12, paddingVertical: 14, alignItems: 'center' },
  primaryBtnText: { fontSize: 15, fontWeight: '700' },
  emptyCard: {
    borderWidth: 1,
    borderRadius: 18,
    padding: 22,
    alignItems: 'center',
    gap: 12,
  },
  emptyEmoji: { fontSize: 40 },
  emptyTitle: { fontSize: 18, fontWeight: '800', textAlign: 'center' },
  emptyDesc: { fontSize: 13, textAlign: 'center', lineHeight: 19 },
  ratingBox: { gap: 10 },
  ratingPrompt: { fontSize: 13, fontWeight: '600', textAlign: 'center' },
  ratingRow: { flexDirection: 'row', gap: 8 },
  ratingBtn: {
    flex: 1,
    borderRadius: 12,
    paddingVertical: 12,
    alignItems: 'center',
    gap: 2,
  },
  ratingLabel: { fontSize: 14, fontWeight: '800' },
  ratingSub: { fontSize: 11, opacity: 0.9 },
});
