import type { Session, User } from '@supabase/supabase-js';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { getSupabaseClient, isSupabaseConfigured } from '@/lib/supabase';

export interface AuthActionResult {
  ok: boolean;
  message?: string;
  needsEmailConfirmation?: boolean;
}

interface AuthContextValue {
  session: Session | null;
  user: User | null;
  loading: boolean;
  isConfigured: boolean;
  signIn: (email: string, password: string) => Promise<AuthActionResult>;
  signUp: (email: string, password: string, displayName?: string) => Promise<AuthActionResult>;
  updatePassword: (newPassword: string) => Promise<AuthActionResult>;
  updateDisplayName: (displayName: string) => Promise<AuthActionResult>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function mapAuthError(rawMessage: string): string {
  const lower = rawMessage.toLowerCase();
  if (lower.includes('invalid login credentials')) {
    return 'E-posta adresi veya şifre hatalı.';
  }
  if (lower.includes('email not confirmed')) {
    return 'E-posta adresiniz henüz doğrulanmamış. Gelen kutunuzdaki onay bağlantısına tıklayın.';
  }
  if (lower.includes('user already registered') || lower.includes('already been registered')) {
    return 'Bu e-posta adresi ile zaten bir hesap bulunuyor.';
  }
  if (lower.includes('password should be at least')) {
    return 'Şifre en az 6 karakter olmalıdır.';
  }
  if (lower.includes('unable to validate email') || lower.includes('invalid email')) {
    return 'Lütfen geçerli bir e-posta adresi girin.';
  }
  if (lower.includes('new password should be different')) {
    return 'Yeni şifre mevcut şifrenizden farklı olmalıdır.';
  }
  if (lower.includes('rate limit') || lower.includes('too many requests')) {
    return 'Çok fazla deneme yapıldı. Lütfen biraz bekleyip tekrar deneyin.';
  }
  return rawMessage;
}

async function ensureUserStateExists(user: User): Promise<void> {
  const supabase = getSupabaseClient();
  if (!supabase) return;
  const displayName =
    typeof user.user_metadata?.display_name === 'string' ? user.user_metadata.display_name : '';
  await supabase.from('user_state').upsert(
    {
      user_id: user.id,
      display_name: displayName,
    },
    { onConflict: 'user_id', ignoreDuplicates: true },
  );
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);
  const [loading, setLoading] = useState<boolean>(isSupabaseConfigured);

  useEffect(() => {
    const supabase = getSupabaseClient();
    if (!supabase) {
      setLoading(false);
      return;
    }

    let mounted = true;
    supabase.auth
      .getSession()
      .then(({ data }) => {
        if (!mounted) return;
        setSession(data.session ?? null);
        setLoading(false);
        if (data.session?.user) {
          void ensureUserStateExists(data.session.user);
        }
      })
      .catch(() => {
        if (mounted) setLoading(false);
      });

    const { data: listener } = supabase.auth.onAuthStateChange((_event, nextSession) => {
      if (!mounted) return;
      setSession(nextSession);
      setLoading(false);
      if (nextSession?.user) {
        void ensureUserStateExists(nextSession.user);
      }
    });

    return () => {
      mounted = false;
      listener.subscription.unsubscribe();
    };
  }, []);

  const signIn = useCallback(async (email: string, password: string): Promise<AuthActionResult> => {
    const supabase = getSupabaseClient();
    if (!supabase) {
      return {
        ok: false,
        message: 'Supabase bağlantı bilgileri (.env) henüz tanımlanmadı.',
      };
    }

    const cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail || !cleanEmail.includes('@')) {
      return { ok: false, message: 'Lütfen geçerli bir e-posta adresi girin.' };
    }
    if (password.length < 6) {
      return { ok: false, message: 'Şifre en az 6 karakter olmalıdır.' };
    }

    const { data, error } = await supabase.auth.signInWithPassword({
      email: cleanEmail,
      password,
    });

    if (error) {
      return { ok: false, message: mapAuthError(error.message) };
    }
    if (data.user) {
      await ensureUserStateExists(data.user);
    }
    return { ok: true };
  }, []);

  const signUp = useCallback(
    async (email: string, password: string, displayName?: string): Promise<AuthActionResult> => {
      const supabase = getSupabaseClient();
      if (!supabase) {
        return {
          ok: false,
          message: 'Supabase bağlantı bilgileri (.env) henüz tanımlanmadı.',
        };
      }

      const cleanEmail = email.trim().toLowerCase();
      if (!cleanEmail || !cleanEmail.includes('@')) {
        return { ok: false, message: 'Lütfen geçerli bir e-posta adresi girin.' };
      }
      if (password.length < 6) {
        return { ok: false, message: 'Şifre en az 6 karakter olmalıdır.' };
      }

      const cleanName = displayName?.trim() ?? '';
      const { data, error } = await supabase.auth.signUp({
        email: cleanEmail,
        password,
        options: {
          data: { display_name: cleanName },
        },
      });

      if (error) {
        return { ok: false, message: mapAuthError(error.message) };
      }

      if (data.session && data.user) {
        await ensureUserStateExists(data.user);
        return { ok: true };
      }

      return {
        ok: true,
        needsEmailConfirmation: true,
        message:
          'Hesabınız oluşturuldu! E-posta adresinize gönderilen doğrulama bağlantısına tıkladıktan sonra giriş yapabilirsiniz.',
      };
    },
    [],
  );

  const updatePassword = useCallback(async (newPassword: string): Promise<AuthActionResult> => {
    const supabase = getSupabaseClient();
    if (!supabase) {
      return { ok: false, message: 'Supabase bağlantı bilgileri (.env) tanımlı değil.' };
    }
    if (newPassword.length < 6) {
      return { ok: false, message: 'Yeni şifre en az 6 karakter olmalıdır.' };
    }
    const { error } = await supabase.auth.updateUser({ password: newPassword });
    if (error) {
      return { ok: false, message: mapAuthError(error.message) };
    }
    return { ok: true, message: 'Şifreniz başarıyla güncellendi.' };
  }, []);

  const updateDisplayName = useCallback(
    async (displayName: string): Promise<AuthActionResult> => {
      const supabase = getSupabaseClient();
      if (!supabase || !session?.user) {
        return { ok: false, message: 'Güncelleme için aktif bir oturum gerekir.' };
      }
      const cleanName = displayName.trim();
      const { error } = await supabase.auth.updateUser({
        data: { display_name: cleanName },
      });
      if (error) {
        return { ok: false, message: mapAuthError(error.message) };
      }
      await supabase
        .from('user_state')
        .upsert({ user_id: session.user.id, display_name: cleanName }, { onConflict: 'user_id' });
      return { ok: true, message: 'Profil adınız güncellendi.' };
    },
    [session?.user],
  );

  const signOut = useCallback(async () => {
    const supabase = getSupabaseClient();
    if (!supabase) return;
    await supabase.auth.signOut();
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      session,
      user: session?.user ?? null,
      loading,
      isConfigured: isSupabaseConfigured,
      signIn,
      signUp,
      updatePassword,
      updateDisplayName,
      signOut,
    }),
    [session, loading, signIn, signUp, updatePassword, updateDisplayName, signOut],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth yalnızca AuthProvider içinde kullanılabilir.');
  }
  return ctx;
}
