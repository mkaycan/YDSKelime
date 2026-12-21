export type PartOfSpeech = '' | 'noun' | 'verb' | 'adj' | 'adv' | 'prep' | 'conj' | 'phrasal';
export type DeckType = 'system_pool' | 'part_of_speech' | 'custom' | 'imported';
export type SrsState = 'new' | 'learning' | 'review' | 'relearning' | 'mastered';
export type ThemeMode = 'LIGHT' | 'DARK' | 'SYSTEM';

export interface DeckRow {
  id: number;
  user_id: string | null;
  slug: string | null;
  name: string;
  description: string;
  deck_type: DeckType;
  part_of_speech: PartOfSpeech;
  color_key: string;
  icon: string;
  is_system: boolean;
  is_public: boolean;
  sort_order: number;
  tags: string[];
  metadata: Record<string, unknown>;
  schema_version: number;
  created_at: string;
  updated_at: string;
  deleted_at: string | null;
}

export interface CardRow {
  id: number;
  user_id: string | null;
  deck_id: number | null;
  source_word_id: number | null;
  is_system: boolean;
  word: string;
  word_normalized: string;
  turkish: string;
  pronunciation: string;
  part_of_speech: PartOfSpeech;
  frequency_rank: number;
  example_en: string;
  example_tr: string;
  answer_form: string;
  example_glosses: [string, string][];
  grammar_note: string;
  usage_function: string;
  usage_reason: string;
  emoji: string | null;
  image_url: string | null;
  audio_url: string | null;
  difficulty_level: number | null;
  needs_review: boolean;
  tags: string[];
  metadata: Record<string, unknown>;
  schema_version: number;
  created_at: string;
  updated_at: string;
  deleted_at: string | null;
}

export interface UserProgressRow {
  id: number;
  user_id: string;
  card_id: number;
  group_index: number;
  position: number;
  studied: boolean;
  in_review_list: boolean;
  is_favorite: boolean;
  is_stuck: boolean;
  times_correct: number;
  times_wrong: number;
  srs_state: SrsState;
  ease_factor: number;
  interval_days: number;
  repetitions: number;
  lapses: number;
  next_review_at: string | null;
  last_reviewed_at: string | null;
  personal_note: string;
  metadata: Record<string, unknown>;
  schema_version: number;
  created_at: string;
  updated_at: string;
}

export interface UserStateRow {
  user_id: string;
  next_group: number;
  studies_since_review: number;
  pending_groups: number[];
  pending_user_card_ids: number[];
  completed_studies: number;
  total_answered: number;
  total_correct: number;
  group_count: number;
  content_version: number;
  last_daily_review: string | null;
  theme: ThemeMode;
  study_size: 10 | 15 | 20 | 25 | 30;
  reminder_times: string[];
  reminders_on: boolean;
  reminder_asked: boolean;
  recent_exam_card_ids: number[];
  recent_yds_items: string[];
  display_name: string;
  daily_goal: number;
  streak_days: number;
  longest_streak: number;
  last_study_date: string | null;
  xp_points: number;
  metadata: Record<string, unknown>;
  schema_version: number;
  created_at: string;
  updated_at: string;
}
