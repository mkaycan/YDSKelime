import * as Speech from 'expo-speech';
import { useCallback, useState } from 'react';
import { Platform } from 'react-native';

export function cleanTextForSpeech(text: string): string {
  return text
    .replace(/sth\./g, 'something')
    .replace(/\s*\([^)]*\)/g, '')
    .replace(/\//g, ' or ')
    .replace(/…/g, ' ')
    .trim();
}

export function useSpeaker() {
  const [speaking, setSpeaking] = useState(false);

  const stop = useCallback(() => {
    if (Platform.OS === 'web') {
      if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
        window.speechSynthesis.cancel();
      }
    } else {
      Speech.stop();
    }
    setSpeaking(false);
  }, []);

  const speak = useCallback((rawText: string) => {
    const cleaned = cleanTextForSpeech(rawText);
    if (!cleaned) return;

    if (Platform.OS === 'web') {
      if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
      try {
        window.speechSynthesis.cancel();
        const utterance = new SpeechSynthesisUtterance(cleaned);
        utterance.lang = 'en-US';
        utterance.rate = 0.95;
        const voices = window.speechSynthesis.getVoices();
        const enVoice =
          voices.find((v) => v.lang.toLowerCase().startsWith('en-us')) ??
          voices.find((v) => v.lang.toLowerCase().startsWith('en'));
        if (enVoice) utterance.voice = enVoice;
        utterance.onstart = () => setSpeaking(true);
        utterance.onend = () => setSpeaking(false);
        utterance.onerror = () => setSpeaking(false);
        window.speechSynthesis.speak(utterance);
      } catch {
        setSpeaking(false);
      }
      return;
    }

    Speech.stop();
    setSpeaking(true);
    Speech.speak(cleaned, {
      language: 'en-US',
      rate: 0.95,
      onDone: () => setSpeaking(false),
      onStopped: () => setSpeaking(false),
      onError: () => setSpeaking(false),
    });
  }, []);

  return { speak, stop, speaking };
}
