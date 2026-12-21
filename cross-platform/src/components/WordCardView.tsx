import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useAppTheme } from '@/context/ThemeContext';
import { formatIntervalTr, srsStateLabelTr } from '@/domain/srs';
import { normalizeWord } from '@/domain/typingRules';
import { wordTypeLabel, type WordWithProgress } from '@/domain/types';
import { useSpeaker } from '@/lib/speaker';
import { getActionColor } from '@/theme/colors';

interface WordCardViewProps {
  word: WordWithProgress;
  onToggleFavorite?: () => void;
  onToggleStuck?: () => void;
  hideMeaning?: boolean;
}

/**
 * Mevcut Android WordCard.kt bileşeninin Web + iOS + Android karşılığı:
 * - Emoji, İngilizce kelime, TTS seslendirme düğmesi, telaffuz ve sözcük türü rozeti
 * - Favori ve Takılan işaretleme düğmeleri
 * - Türkçe anlam, örnek cümle (EN + TR)
 * - "Satır Altı Bire Bir Dizilim (İnterlineer)" kutucukları (hedef kelime vurgulu)
 * - Dilbilgisi notu ve Edat/Bağlaç kullanım gerekçesi kutusu
 */
export function WordCardView({
  word,
  onToggleFavorite,
  onToggleStuck,
  hideMeaning = false,
}: WordCardViewProps) {
  const { palette } = useAppTheme();
  const { speak } = useSpeaker();
  const favColor = getActionColor('FAVORITE', palette.isDark);
  const stuckColor = getActionColor('STUCK', palette.isDark);

  const posLabel = wordTypeLabel(word.partOfSpeech);
  const targetNorm = normalizeWord(word.answerForm || word.word);
  const wordNorm = normalizeWord(word.word);

  const isTargetChunk = (enChunk: string) => {
    const c = normalizeWord(enChunk).replace(/[.,!?;:"'()]/g, '');
    if (!c) return false;
    return c === targetNorm || c === wordNorm || c.includes(targetNorm);
  };

  return (
    <View
      style={[
        styles.card,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
    >
      {/* Üst başlık: Emoji + Kelime + Ses + Favori/Takılan */}
      <View style={styles.topRow}>
        <View style={styles.wordBlock}>
          <View style={styles.wordLine}>
            {word.emoji ? <Text style={styles.emoji}>{word.emoji}</Text> : null}
            <Text style={[styles.wordText, { color: palette.text }]}>{word.word}</Text>
          </View>
          {word.pronunciation ? (
            <Text style={[styles.pronunciation, { color: palette.textMuted }]}>
              /{word.pronunciation}/
            </Text>
          ) : null}
        </View>

        <View style={styles.iconActions}>
          <Pressable
            onPress={() => speak(word.word)}
            accessibilityLabel="Kelimeyi seslendir"
            style={[
              styles.iconBtn,
              { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
            ]}
          >
            <Text style={styles.iconEmoji}>🔊</Text>
          </Pressable>

          {onToggleFavorite && (
            <Pressable
              onPress={onToggleFavorite}
              accessibilityLabel="Favorilere ekle veya çıkar"
              style={[
                styles.iconBtn,
                {
                  backgroundColor: word.progress.isFavorite
                    ? favColor.container
                    : palette.surfaceVariant,
                  borderColor: word.progress.isFavorite ? favColor.container : palette.border,
                },
              ]}
            >
              <Text
                style={[
                  styles.iconEmoji,
                  { color: word.progress.isFavorite ? favColor.content : palette.text },
                ]}
              >
                {word.progress.isFavorite ? '★' : '☆'}
              </Text>
            </Pressable>
          )}

          {onToggleStuck && (
            <Pressable
              onPress={onToggleStuck}
              accessibilityLabel="Takılanlara ekle veya çıkar"
              style={[
                styles.iconBtn,
                {
                  backgroundColor: word.progress.isStuck
                    ? stuckColor.container
                    : palette.surfaceVariant,
                  borderColor: word.progress.isStuck ? stuckColor.container : palette.border,
                },
              ]}
            >
              <Text
                style={[
                  styles.iconEmoji,
                  { color: word.progress.isStuck ? stuckColor.content : palette.text },
                ]}
              >
                ⚑
              </Text>
            </Pressable>
          )}
        </View>
      </View>

      {/* Rozetler: Sözcük türü + Sıklık + SRS durumu */}
      <View style={styles.badgeRow}>
        {posLabel ? (
          <View style={[styles.pill, { backgroundColor: palette.surfaceVariant }]}>
            <Text style={[styles.pillText, { color: palette.textMuted }]}>{posLabel}</Text>
          </View>
        ) : null}
        {word.frequencyRank > 0 ? (
          <View style={[styles.pill, { backgroundColor: palette.surfaceVariant }]}>
            <Text style={[styles.pillText, { color: palette.textMuted }]}>
              Sıklık #{word.frequencyRank}
            </Text>
          </View>
        ) : null}
        <View style={[styles.pill, { backgroundColor: palette.highlightBg }]}>
          <Text style={[styles.pillText, { color: palette.highlightBorder }]}>
            {srsStateLabelTr(word.progress.srsState)}
            {word.progress.intervalDays > 0
              ? ` • ${formatIntervalTr(word.progress.intervalDays)}`
              : ''}
          </Text>
        </View>
      </View>

      {hideMeaning ? (
        <View
          style={[
            styles.hiddenHint,
            { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.hiddenHintText, { color: palette.textMuted }]}>
            Anlamı ve örnek cümleyi görmek için kartı çevir.
          </Text>
        </View>
      ) : (
        <>
          {/* Türkçe Karşılık */}
          <View
            style={[
              styles.meaningBox,
              { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.meaningText, { color: palette.text }]}>{word.turkish}</Text>
          </View>

          {/* Örnek Cümle */}
          {word.exampleEn ? (
            <View style={styles.section}>
              <View style={styles.sectionHeader}>
                <Text style={[styles.sectionTitle, { color: palette.textMuted }]}>
                  Örnek Cümle
                </Text>
                <Pressable onPress={() => speak(word.exampleEn)}>
                  <Text style={[styles.listenLink, { color: palette.primary }]}>🔊 Dinle</Text>
                </Pressable>
              </View>
              <Text style={[styles.exampleEn, { color: palette.text }]}>{word.exampleEn}</Text>
              {word.exampleTr ? (
                <Text style={[styles.exampleTr, { color: palette.textMuted }]}>
                  {word.exampleTr}
                </Text>
              ) : null}
            </View>
          ) : null}

          {/* Satır Altı Bire Bir Dizilim (İnterlineer) */}
          {word.exampleGlosses.length > 0 ? (
            <View style={styles.section}>
              <Text style={[styles.sectionTitle, { color: palette.textMuted }]}>
                Satır Altı Bire Bir Dizilim (İnterlineer)
              </Text>
              <View style={styles.glossFlow}>
                {word.exampleGlosses.map(([en, tr], idx) => {
                  const highlight = isTargetChunk(en);
                  return (
                    <View
                      key={`${idx}-${en}`}
                      style={[
                        styles.glossChip,
                        {
                          backgroundColor: highlight
                            ? palette.highlightBg
                            : palette.surfaceVariant,
                          borderColor: highlight ? palette.highlightBorder : palette.border,
                          borderWidth: highlight ? 1.5 : 1,
                        },
                      ]}
                    >
                      <Text
                        style={[
                          styles.glossEn,
                          {
                            color: highlight ? palette.highlightBorder : palette.text,
                            fontWeight: highlight ? '800' : '600',
                          },
                        ]}
                      >
                        {en}
                      </Text>
                      <Text style={[styles.glossTr, { color: palette.textMuted }]}>{tr}</Text>
                    </View>
                  );
                })}
              </View>
            </View>
          ) : null}

          {/* Dilbilgisi Kutusu */}
          {word.grammarNote ? (
            <View
              style={[
                styles.noteBox,
                { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
              ]}
            >
              <Text style={[styles.noteTitle, { color: palette.text }]}>Dilbilgisi</Text>
              <Text style={[styles.noteBody, { color: palette.textMuted }]}>
                {word.grammarNote}
              </Text>
            </View>
          ) : null}

          {/* Edat / Bağlaç Kullanım Gerekçesi Kutusu */}
          {word.usageFunction || word.usageReason ? (
            <View
              style={[
                styles.noteBox,
                { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
              ]}
            >
              <Text style={[styles.noteTitle, { color: palette.highlightBorder }]}>
                {word.partOfSpeech === 'conj' ? 'Bağlaç Kullanımı' : 'Edat / Geçiş Kullanımı'}
              </Text>
              {word.usageFunction ? (
                <Text style={[styles.noteBody, { color: palette.text }]}>
                  <Text style={styles.bold}>Kullanım durumu: </Text>
                  {word.usageFunction}
                </Text>
              ) : null}
              {word.usageReason ? (
                <Text style={[styles.noteBody, { color: palette.text }]}>
                  <Text style={styles.bold}>Tercih edilme gerekçesi: </Text>
                  {word.usageReason}
                </Text>
              ) : null}
            </View>
          ) : null}
        </>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    borderWidth: 1,
    borderRadius: 18,
    padding: 18,
    gap: 14,
  },
  topRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 10,
  },
  wordBlock: { flex: 1, gap: 3 },
  wordLine: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: 8,
  },
  emoji: { fontSize: 26 },
  wordText: { fontSize: 26, fontWeight: '800', letterSpacing: -0.3 },
  pronunciation: { fontSize: 14, fontStyle: 'italic' },
  iconActions: { flexDirection: 'row', gap: 6 },
  iconBtn: {
    width: 38,
    height: 38,
    borderRadius: 10,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  iconEmoji: { fontSize: 18 },
  badgeRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  pill: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
  },
  pillText: { fontSize: 12, fontWeight: '600' },
  hiddenHint: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 20,
    alignItems: 'center',
  },
  hiddenHintText: { fontSize: 14, textAlign: 'center' },
  meaningBox: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 14,
  },
  meaningText: { fontSize: 18, fontWeight: '700', lineHeight: 24 },
  section: { gap: 6 },
  sectionHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  sectionTitle: {
    fontSize: 12,
    fontWeight: '700',
    textTransform: 'uppercase',
    letterSpacing: 0.5,
  },
  listenLink: { fontSize: 13, fontWeight: '700' },
  exampleEn: { fontSize: 15, lineHeight: 22, fontWeight: '500' },
  exampleTr: { fontSize: 14, lineHeight: 20 },
  glossFlow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  glossChip: {
    borderRadius: 10,
    paddingHorizontal: 9,
    paddingVertical: 6,
    gap: 2,
  },
  glossEn: { fontSize: 13 },
  glossTr: { fontSize: 11 },
  noteBox: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 12,
    gap: 4,
  },
  noteTitle: { fontSize: 13, fontWeight: '700' },
  noteBody: { fontSize: 13, lineHeight: 19 },
  bold: { fontWeight: '700' },
});
